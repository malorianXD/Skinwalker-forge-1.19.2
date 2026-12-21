package com.malorianxd.skinwalker.spawn;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.effect.BleedingEffect;
import com.malorianxd.skinwalker.entity.DisguiseType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.malorianxd.skinwalker.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Atmospheric director spawner & multiplayer anti-camping lifecycle hook:
 * - Spawns disguised Skinwalkers in forests, taigas, plains, meadows, swamps, rivers,
 *   groves, and savannas (checked at spawn position so mobs can emerge from nearby woods),
 *   favoring dusk, night, rain, and fog with a 0.15F daytime chance.
 * - Spawns 16 - 32 blocks away from the player and outside direct line of sight.
 * - Discards lost disguised mobs farther than 54 blocks from any player to avoid cap=1 stalls.
 * - Triggers Skinwalker's 30-second anti-camping retreat when it kills a player
 *   (directly or via Bleeding effect).
 */
@Mod.EventBusSubscriber(modid = SkinwalkerMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SkinwalkerDirectorSpawner {
    public static final int CHECK_INTERVAL_TICKS = 100; // Every 5 seconds
    public static final double MIN_SPAWN_DIST = 16.0D;
    public static final double MAX_SPAWN_DIST = 32.0D;
    public static final double LOST_DISGUISED_CLEANUP_DIST = 54.0D;
    private static final double LOST_DISGUISED_CLEANUP_DIST_SQR = LOST_DISGUISED_CLEANUP_DIST * LOST_DISGUISED_CLEANUP_DIST;
    private static final int MIN_COOLDOWN_TICKS = 1200; // 60 seconds
    private static final int MAX_EXTRA_COOLDOWN_TICKS = 2400; // up to 180 seconds total
    private static final double VIEW_CONE_DOT_THRESHOLD = 0.35D;
    private static final int MAX_ATTEMPTS = 16;

    private static final Set<ResourceKey<Biome>> PREFERRED_BIOMES = Set.of(
            Biomes.FOREST,
            Biomes.TAIGA,
            Biomes.DARK_FOREST,
            Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.BIRCH_FOREST,
            Biomes.OLD_GROWTH_BIRCH_FOREST,
            Biomes.OLD_GROWTH_SPRUCE_TAIGA,
            Biomes.SNOWY_TAIGA,
            Biomes.FLOWER_FOREST,
            Biomes.WINDSWEPT_FOREST,
            Biomes.PLAINS,
            Biomes.SUNFLOWER_PLAINS,
            Biomes.MEADOW,
            Biomes.SWAMP,
            Biomes.MANGROVE_SWAMP,
            Biomes.RIVER,
            Biomes.GROVE,
            Biomes.SAVANNA
    );

    private static final Map<ResourceKey<Level>, Long> NEXT_SPAWN_TIME = new HashMap<>();

    private SkinwalkerDirectorSpawner() {
    }

    public static boolean isPreferredBiome(Holder<Biome> biomeHolder) {
        return PREFERRED_BIOMES.stream().anyMatch(biomeHolder::is);
    }

    public static boolean isPreferredBiomeKey(ResourceKey<Biome> key) {
        return PREFERRED_BIOMES.contains(key);
    }

    /**
     * Computes atmospheric spawn probability (0..0.65) for a given time-of-day (0..23999)
     * and weather state. Strongly favors twilight/dusk, night, and rain/fog.
     */
    public static float computeSpawnChanceForTime(long dayTime, boolean isRainingOrThundering) {
        long tod = Math.floorMod(dayTime, 24000L);
        float chance;
        if (tod >= 13500L && tod < 22500L) {
            chance = 0.45F; // Deep night
        } else if ((tod >= 11500L && tod < 13500L) || tod >= 22500L) {
            chance = 0.35F; // Dusk / dawn twilight
        } else {
            chance = 0.15F; // Daytime sighting (best for uncanny animal disguise)
        }
        if (isRainingOrThundering) {
            chance = Math.min(0.65F, chance + 0.35F); // Fog / storm boost
        }
        return chance;
    }

    /**
     * Returns true when a disguised, idle Skinwalker has been left farther than 54 blocks
     * from every alive player and should be discarded to avoid stalling the spawn cap.
     */
    public static boolean shouldCleanupLostMob(SkinwalkerEntity sw, double nearestPlayerDistSqr) {
        return sw.isDisguised()
                && sw.getTarget() == null
                && nearestPlayerDistSqr > LOST_DISGUISED_CLEANUP_DIST_SQR;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (serverLevel.dimension() != Level.OVERWORLD) {
            return;
        }
        long gameTime = serverLevel.getGameTime();
        if (gameTime % CHECK_INTERVAL_TICKS != 0L) {
            return;
        }
        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL
                || !serverLevel.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }

        ResourceKey<Level> dim = serverLevel.dimension();
        long nextAllowed = NEXT_SPAWN_TIME.getOrDefault(dim, 0L);
        if (gameTime < nextAllowed) {
            return;
        }

        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer player : serverLevel.players()) {
            if (player.isAlive() && !player.isSpectator() && !player.isCreative()) {
                candidates.add(player);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }

        RandomSource random = serverLevel.random;
        float spawnChance = computeSpawnChanceForTime(
                serverLevel.getDayTime(),
                serverLevel.isRaining() || serverLevel.isThundering()
        );
        if (random.nextFloat() > spawnChance) {
            return;
        }

        // Clean up lost disguised mobs far from players before checking the active cap
        List<SkinwalkerEntity> aliveSkinwalkers = new ArrayList<>(
                serverLevel.getEntities(ModEntities.SKINWALKER.get(), Entity::isAlive)
        );
        int activeCount = 0;
        for (SkinwalkerEntity sw : aliveSkinwalkers) {
            double nearestDistSqr = Double.MAX_VALUE;
            for (ServerPlayer player : serverLevel.players()) {
                if (player.isAlive() && !player.isSpectator()) {
                    double dSqr = sw.distanceToSqr(player);
                    if (dSqr < nearestDistSqr) {
                        nearestDistSqr = dSqr;
                    }
                }
            }
            if (shouldCleanupLostMob(sw, nearestDistSqr)) {
                sw.discard();
            } else {
                activeCount++;
            }
        }

        // Multiplayer cap: up to 1 per player nearby, maximum 3 active in Overworld
        int cap = Math.max(1, Math.min(3, candidates.size()));
        if (activeCount >= cap) {
            return;
        }

        ServerPlayer anchor = candidates.get(random.nextInt(candidates.size()));
        BlockPos spawnPos = findOutOfSightSpawnPos(serverLevel, anchor, random);
        if (spawnPos == null) {
            return;
        }

        SkinwalkerEntity skinwalker = ModEntities.SKINWALKER.get().create(serverLevel);
        if (skinwalker == null) {
            return;
        }

        skinwalker.moveTo(
                spawnPos.getX() + 0.5D,
                spawnPos.getY(),
                spawnPos.getZ() + 0.5D,
                random.nextFloat() * 360.0F,
                0.0F
        );
        skinwalker.finalizeSpawn(
                serverLevel,
                serverLevel.getCurrentDifficultyAt(spawnPos),
                MobSpawnType.EVENT,
                null,
                null
        );
        skinwalker.setDisguiseType(DisguiseType.random(random));
        skinwalker.setDisguised(true);

        if (serverLevel.addFreshEntity(skinwalker)) {
            NEXT_SPAWN_TIME.put(dim, gameTime + MIN_COOLDOWN_TICKS + random.nextInt(MAX_EXTRA_COOLDOWN_TICKS));
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player victim) || victim.level.isClientSide) {
            return;
        }
        SkinwalkerEntity killer = null;
        if (event.getSource().getEntity() instanceof SkinwalkerEntity sw) {
            killer = sw;
        } else if (event.getSource() == BleedingEffect.BLEED_DAMAGE
                && victim.getLastHurtByMob() instanceof SkinwalkerEntity sw) {
            killer = sw;
        }
        if (killer != null && killer.isAlive()) {
            killer.startRetreatAfterKill(victim);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            NEXT_SPAWN_TIME.remove(serverLevel.dimension());
        }
    }

    private static BlockPos findOutOfSightSpawnPos(ServerLevel level, ServerPlayer anchor, RandomSource random) {
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            double dist = MIN_SPAWN_DIST + random.nextDouble() * (MAX_SPAWN_DIST - MIN_SPAWN_DIST);
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int x = (int) Math.floor(anchor.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(anchor.getZ() + Math.sin(angle) * dist);

            BlockPos checkCol = new BlockPos(x, anchor.getBlockY(), z);
            if (!level.isLoaded(checkCol)) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y <= level.getMinBuildHeight() + 1 || y >= level.getMaxBuildHeight() - 3) {
                continue;
            }

            BlockPos spawnPos = new BlockPos(x, y, z);
            if (!isPreferredBiome(level.getBiome(spawnPos))) {
                continue;
            }
            BlockState below = level.getBlockState(spawnPos.below());
            if (!below.isSolidRender(level, spawnPos.below()) || !below.getFluidState().isEmpty()) {
                continue;
            }
            boolean passable = level.getBlockState(spawnPos).getCollisionShape(level, spawnPos).isEmpty()
                    && level.getBlockState(spawnPos.above()).getCollisionShape(level, spawnPos.above()).isEmpty();
            if (!passable) {
                continue;
            }

            // Ensure no other survival player is within MIN_SPAWN_DIST blocks or looking directly at the spot
            boolean validForAllPlayers = true;
            for (ServerPlayer player : level.players()) {
                if (!player.isAlive() || player.isSpectator()) {
                    continue;
                }
                if (player.distanceToSqr(spawnPos.getX() + 0.5D, spawnPos.getY() + 0.5D, spawnPos.getZ() + 0.5D) < MIN_SPAWN_DIST * MIN_SPAWN_DIST) {
                    validForAllPlayers = false;
                    break;
                }
                if (!isOutOfPlayerSight(level, player, spawnPos)) {
                    validForAllPlayers = false;
                    break;
                }
            }
            if (validForAllPlayers) {
                return spawnPos;
            }
        }
        return null;
    }

    private static boolean isOutOfPlayerSight(ServerLevel level, ServerPlayer player, BlockPos candidate) {
        Vec3 eye = player.getEyePosition();
        Vec3 target = new Vec3(candidate.getX() + 0.5D, candidate.getY() + 0.9D, candidate.getZ() + 0.5D);
        Vec3 toTarget = target.subtract(eye).normalize();
        double dot = player.getViewVector(1.0F).normalize().dot(toTarget);
        if (dot < VIEW_CONE_DOT_THRESHOLD) {
            return true; // Outside forward view cone (behind/beside player)
        }
        HitResult hit = level.clip(new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return hit.getType() != HitResult.Type.MISS;
    }
}
