package com.malorianxd.skinwalker.gametest;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.entity.DisguiseType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.malorianxd.skinwalker.games.Card;
import com.malorianxd.skinwalker.games.FarkleRules;
import com.malorianxd.skinwalker.games.GameType;
import com.malorianxd.skinwalker.games.PokerEvaluator;
import com.malorianxd.skinwalker.games.TableSession;
import com.malorianxd.skinwalker.registry.ModBlocks;
import com.malorianxd.skinwalker.registry.ModEffects;
import com.malorianxd.skinwalker.registry.ModEntities;
import com.malorianxd.skinwalker.registry.ModItems;
import com.malorianxd.skinwalker.registry.ModSounds;
import com.malorianxd.skinwalker.spawn.SkinwalkerDirectorSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SkinwalkerMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkinwalkerGameTests {
    private static final String EMPTY_TEMPLATE = "empty";
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void attributesAndTrueDimensions(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        check(helper, Math.abs(entity.getMaxHealth() - 180.0F) < 0.01F,
                "Expected 180.0 HP, got " + entity.getMaxHealth());
        check(helper, Math.abs(entity.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - 0.34D) < 0.001D,
                "Expected speed 0.34, got " + entity.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        check(helper, Math.abs(entity.getAttributeBaseValue(Attributes.FOLLOW_RANGE) - 48.0D) < 0.01D,
                "Expected follow range 48.0, got " + entity.getAttributeBaseValue(Attributes.FOLLOW_RANGE));
        check(helper, Math.abs(entity.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) - 14.0D) < 0.01D,
                "Expected attack damage 14.0, got " + entity.getAttributeBaseValue(Attributes.ATTACK_DAMAGE));
        float height = entity.getBbHeight();
        check(helper, height >= 2.7F && height <= 3.0F,
                "Expected true form height in [2.7, 3.0], got " + height);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker", timeoutTicks = 70)
    public static void disguiseAndRevealTransform(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        entity.setDisguiseType(DisguiseType.WOLF);
        entity.setDisguised(true);

        check(helper, entity.isDisguised(), "Skinwalker should be disguised");
        check(helper, entity.getDisguiseType() == DisguiseType.WOLF, "Disguise type should be WOLF");
        check(helper, entity.getBbHeight() < 1.2F,
                "Disguised hitbox height should be animal-sized, got " + entity.getBbHeight());

        entity.reveal(null);

        check(helper, !entity.isDisguised(), "Skinwalker must leave disguise on reveal()");
        check(helper, SkinwalkerEntity.TRANSFORM_DURATION == 45,
                "Expected TRANSFORM_DURATION=45, got " + SkinwalkerEntity.TRANSFORM_DURATION);
        check(helper, entity.getTransformTicks() == 45,
                "Expected transformTicks=45, got " + entity.getTransformTicks());
        check(helper, Math.abs(entity.getBbHeight() - SkinwalkerEntity.TRUE_HEIGHT) < 0.01F,
                "True form hitbox should restore immediately on reveal()");

        helper.runAfterDelay(50, () -> {
            check(helper, entity.getTransformTicks() == 0,
                    "Expected transformTicks to reach 0 after 50 ticks, got " + entity.getTransformTicks());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void revealWhenAttacked(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        entity.setDisguiseType(DisguiseType.SHEEP);
        entity.setDisguised(true);

        entity.hurt(DamageSource.GENERIC, 2.0F);
        check(helper, !entity.isDisguised(), "Damaging disguised Skinwalker must reveal it");
        check(helper, entity.getTransformTicks() > 0, "Expected transformTicks > 0 after reveal by damage");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void nbtPersistenceRoundtrip(GameTestHelper helper) {
        SkinwalkerEntity original = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        original.setNoAi(true);
        original.setDisguiseType(DisguiseType.FOX);
        original.setDisguised(true);

        CompoundTag tag = new CompoundTag();
        original.addAdditionalSaveData(tag);

        SkinwalkerEntity restored = ModEntities.SKINWALKER.get().create(helper.getLevel());
        check(helper, restored != null, "Could not create Skinwalker entity");
        restored.readAdditionalSaveData(tag);

        check(helper, restored.isDisguised(), "Restored entity should remain disguised");
        check(helper, restored.getDisguiseType() == DisguiseType.FOX, "Restored disguise type should be FOX");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void clawSwipeDealsDamageAndAppliesEffects(GameTestHelper helper) {
        SkinwalkerEntity skinwalker = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        skinwalker.setNoAi(true);
        Zombie victim = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.east());
        victim.setNoAi(true);
        float initialHp = victim.getHealth();

        boolean hit = skinwalker.performClawSwipe(victim);
        check(helper, hit, "Expected claw swipe to hit target");
        check(helper, victim.getHealth() < initialHp, "Expected target HP to drop after claw swipe");
        check(helper, victim.hasEffect(ModEffects.BLEEDING.get()), "Expected Bleeding effect on target");
        check(helper, victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Expected Slowness effect on target");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void registriesPresent(GameTestHelper helper) {
        check(helper, ModEntities.SKINWALKER.isPresent(), "SKINWALKER entity missing");
        check(helper, ModItems.SKINWALKER_SPAWN_EGG.isPresent(), "SKINWALKER_SPAWN_EGG item missing");
        check(helper, ModEffects.BLEEDING.isPresent(), "BLEEDING effect missing");
        check(helper, ModSounds.SKINWALKER_REVEAL.isPresent(), "SKINWALKER_REVEAL sound missing");
        check(helper, ModSounds.SKINWALKER_TRANSFORM.isPresent(), "SKINWALKER_TRANSFORM sound missing");
        check(helper, ModSounds.SKINWALKER_AMBIENT.isPresent(), "SKINWALKER_AMBIENT sound missing");
        check(helper, ModSounds.SKINWALKER_GROWL.isPresent(), "SKINWALKER_GROWL sound missing");
        check(helper, ModSounds.SKINWALKER_ATTACK.isPresent(), "SKINWALKER_ATTACK sound missing");
        check(helper, ModSounds.SKINWALKER_POUNCE.isPresent(), "SKINWALKER_POUNCE sound missing");
        check(helper, ModSounds.SKINWALKER_DISGUISE_TWITCH.isPresent(), "SKINWALKER_DISGUISE_TWITCH sound missing");
        check(helper, ModSounds.SKINWALKER_MIMIC_WOLF.isPresent(), "SKINWALKER_MIMIC_WOLF sound missing");
        check(helper, ModSounds.SKINWALKER_MIMIC_SHEEP.isPresent(), "SKINWALKER_MIMIC_SHEEP sound missing");
        check(helper, ModSounds.SKINWALKER_MIMIC_COW.isPresent(), "SKINWALKER_MIMIC_COW sound missing");
        check(helper, ModSounds.SKINWALKER_MIMIC_FOX.isPresent(), "SKINWALKER_MIMIC_FOX sound missing");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void mimicSoundsAndRetreatAntiCamping(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);

        entity.setDisguiseType(DisguiseType.WOLF);
        check(helper, entity.getMimicSound() == ModSounds.SKINWALKER_MIMIC_WOLF.get(), "Wolf mimic mismatch");
        entity.setDisguiseType(DisguiseType.SHEEP);
        check(helper, entity.getMimicSound() == ModSounds.SKINWALKER_MIMIC_SHEEP.get(), "Sheep mimic mismatch");
        entity.setDisguiseType(DisguiseType.COW);
        check(helper, entity.getMimicSound() == ModSounds.SKINWALKER_MIMIC_COW.get(), "Cow mimic mismatch");
        entity.setDisguiseType(DisguiseType.FOX);
        check(helper, entity.getMimicSound() == ModSounds.SKINWALKER_MIMIC_FOX.get(), "Fox mimic mismatch");

        entity.setDisguised(true);
        entity.startRetreatAfterKill(null);
        check(helper, entity.isRetreating(), "Skinwalker should enter retreating state after kill");
        check(helper, !entity.isDisguised(), "Retreating Skinwalker should leave disguise");
        check(helper, entity.getRetreatTicks() == SkinwalkerEntity.RETREAT_DURATION_TICKS,
                "Expected retreatTicks=600, got " + entity.getRetreatTicks());
        check(helper, entity.getTarget() == null, "Retreating Skinwalker must drop target");

        // Verify RetreatTicks persists through NBT and triggers discard() when timer expires
        CompoundTag tag = new CompoundTag();
        entity.addAdditionalSaveData(tag);
        check(helper, tag.getInt("RetreatTicks") == SkinwalkerEntity.RETREAT_DURATION_TICKS,
                "RetreatTicks should persist in NBT");

        tag.putInt("RetreatTicks", 2);
        entity.readAdditionalSaveData(tag);
        helper.runAfterDelay(5, () -> {
            check(helper, entity.isRemoved(), "Skinwalker should discard() once anti-camping retreat timer reaches 0");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void directorSpawnerBiomesAndTimeBias(GameTestHelper helper) {
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.FOREST), "FOREST missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.TAIGA), "TAIGA missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.DARK_FOREST), "DARK_FOREST missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.OLD_GROWTH_PINE_TAIGA), "OLD_GROWTH_PINE_TAIGA missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.BIRCH_FOREST), "BIRCH_FOREST missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.PLAINS), "PLAINS missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.SUNFLOWER_PLAINS), "SUNFLOWER_PLAINS missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.MEADOW), "MEADOW missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.SWAMP), "SWAMP missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.MANGROVE_SWAMP), "MANGROVE_SWAMP missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.RIVER), "RIVER missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.GROVE), "GROVE missing");
        check(helper, SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.SAVANNA), "SAVANNA missing");
        check(helper, !SkinwalkerDirectorSpawner.isPreferredBiomeKey(Biomes.DESERT), "DESERT should not be preferred");

        check(helper, Math.abs(SkinwalkerDirectorSpawner.MIN_SPAWN_DIST - 16.0D) < 0.001D,
                "Expected MIN_SPAWN_DIST=16.0, got " + SkinwalkerDirectorSpawner.MIN_SPAWN_DIST);
        check(helper, Math.abs(SkinwalkerDirectorSpawner.MAX_SPAWN_DIST - 32.0D) < 0.001D,
                "Expected MAX_SPAWN_DIST=32.0, got " + SkinwalkerDirectorSpawner.MAX_SPAWN_DIST);

        float middayClear = SkinwalkerDirectorSpawner.computeSpawnChanceForTime(6000L, false);
        float middayRain = SkinwalkerDirectorSpawner.computeSpawnChanceForTime(6000L, true);
        float dusk = SkinwalkerDirectorSpawner.computeSpawnChanceForTime(12500L, false);
        float night = SkinwalkerDirectorSpawner.computeSpawnChanceForTime(18000L, false);
        float nightStorm = SkinwalkerDirectorSpawner.computeSpawnChanceForTime(18000L, true);

        check(helper, Math.abs(middayClear - 0.15F) < 0.001F,
                "Expected clear daytime spawn chance 0.15F, got " + middayClear);
        check(helper, dusk > middayClear, "Dusk should spawn more often than clear midday");
        check(helper, night > dusk, "Night should spawn more often than dusk");
        check(helper, middayRain > middayClear, "Rain/fog should boost daytime spawn chance");
        check(helper, nightStorm >= night, "Stormy night should stay at or above clear night chance");

        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        entity.setDisguised(true);
        entity.setTarget(null);
        check(helper, !SkinwalkerDirectorSpawner.shouldCleanupLostMob(entity, 50.0D * 50.0D),
                "Should not cleanup disguised mob within 54 blocks");
        check(helper, SkinwalkerDirectorSpawner.shouldCleanupLostMob(entity, 55.0D * 55.0D),
                "Should cleanup lost disguised mob beyond 54 blocks");
        entity.setDisguised(false);
        check(helper, !SkinwalkerDirectorSpawner.shouldCleanupLostMob(entity, 80.0D * 80.0D),
                "Should not cleanup revealed true-form mob");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void stealthRetreatAndReDisguiseCopiesSheepColor(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);

        Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, CENTER.east(2));
        sheep.setNoAi(true);
        sheep.setColor(DyeColor.MAGENTA);

        entity.setDisguised(false);
        entity.startStealthRetreat();
        check(helper, entity.isRetreating(), "Should be retreating");
        check(helper, entity.isStealthRetreat(), "Should be in stealth retreat mode");
        check(helper, Math.abs(entity.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.38D) < 0.005D,
                "Expected retreat speed 0.38, got " + entity.getAttributeValue(Attributes.MOVEMENT_SPEED));

        entity.reDisguise();
        check(helper, entity.isDisguised(), "reDisguise() must restore disguised state");
        check(helper, !entity.isRetreating(), "reDisguise() must clear retreating flag");
        check(helper, entity.getDisguiseType() == DisguiseType.SHEEP,
                "Expected SHEEP disguise copied from nearby sheep, got " + entity.getDisguiseType());
        check(helper, entity.getDisguiseWoolColor() == DyeColor.MAGENTA,
                "Expected MAGENTA wool copied from sheep, got " + entity.getDisguiseWoolColor());
        check(helper, entity.getPeacefulTicks() == SkinwalkerEntity.POST_REDISGUISE_PEACEFUL_TICKS,
                "Expected 240 peaceful ticks, got " + entity.getPeacefulTicks());

        CompoundTag tag = new CompoundTag();
        entity.addAdditionalSaveData(tag);
        SkinwalkerEntity restored = ModEntities.SKINWALKER.get().create(helper.getLevel());
        check(helper, restored != null, "Could not allocate Skinwalker for NBT check");
        restored.readAdditionalSaveData(tag);
        check(helper, restored.getDisguiseWoolColor() == DyeColor.MAGENTA, "Wool color should persist in NBT");
        check(helper, restored.getPeacefulTicks() == 240, "PeacefulTicks should persist in NBT");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void pigDisguiseAndFallbackReDisguise(GameTestHelper helper) {
        check(helper, DisguiseType.byId(DisguiseType.PIG.getId()) == DisguiseType.PIG, "PIG disguise enum lookup failed");
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        entity.setDisguised(false);
        entity.reDisguise(null);
        check(helper, entity.isDisguised(), "Fallback reDisguise(null) must set disguised=true");
        check(helper, entity.getPeacefulTicks() == 240, "Fallback reDisguise(null) must grant 240 peaceful ticks");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void gameTableRegistriesAndRulesEngines(GameTestHelper helper) {
        check(helper, ModBlocks.GAME_TABLE.isPresent(), "GAME_TABLE block missing");
        check(helper, ModItems.GAME_TABLE.isPresent(), "GAME_TABLE item missing");

        // Poker evaluator rankings (Royal Flush > Straight Flush > Quads > Full House > Wheel Straight > Pair)
        var royal = PokerEvaluator.evaluateBest(List.of(
                Card.of(3, 8), Card.of(3, 9), Card.of(3, 10), Card.of(3, 11), Card.of(3, 12),
                Card.of(0, 0), Card.of(1, 3)));
        var sflush = PokerEvaluator.evaluateBest(List.of(
                Card.of(2, 3), Card.of(2, 4), Card.of(2, 5), Card.of(2, 6), Card.of(2, 7)));
        var quads = PokerEvaluator.evaluateBest(List.of(
                Card.of(0, 9), Card.of(1, 9), Card.of(2, 9), Card.of(3, 9), Card.of(0, 12)));
        var fullHouse = PokerEvaluator.evaluateBest(List.of(
                Card.of(0, 5), Card.of(1, 5), Card.of(2, 5), Card.of(0, 1), Card.of(1, 1)));
        var wheel = PokerEvaluator.evaluateBest(List.of(
                Card.of(0, 12), Card.of(1, 0), Card.of(2, 1), Card.of(3, 2), Card.of(0, 3)));
        var pair = PokerEvaluator.evaluateBest(List.of(
                Card.of(0, 7), Card.of(1, 7), Card.of(2, 0), Card.of(3, 4), Card.of(0, 9)));
        check(helper, royal.category == 9, "Expected royal flush category 9");
        check(helper, sflush.category == 8 && royal.compareTo(sflush) > 0, "Royal must beat straight flush");
        check(helper, quads.category == 7 && sflush.compareTo(quads) > 0, "Straight flush must beat quads");
        check(helper, fullHouse.category == 6 && quads.compareTo(fullHouse) > 0, "Quads must beat full house");
        check(helper, wheel.category == 4 && fullHouse.compareTo(wheel) > 0, "Wheel A-2-3-4-5 must be straight");
        check(helper, pair.category == 1 && wheel.compareTo(pair) > 0, "Straight must beat pair");

        // Farkle (KCD2) scoring rules
        check(helper, FarkleRules.scoreSelection(new int[]{1}).score == 100, "Single 1 should score 100");
        check(helper, FarkleRules.scoreSelection(new int[]{5}).score == 50, "Single 5 should score 50");
        check(helper, FarkleRules.scoreSelection(new int[]{1, 1, 1}).score == 1000, "Triple 1 should score 1000");
        check(helper, FarkleRules.scoreSelection(new int[]{4, 4, 4}).score == 400, "Triple 4 should score 400");
        check(helper, FarkleRules.scoreSelection(new int[]{1, 1, 1, 1}).score == 2000, "Quad 1 should score 2000");
        check(helper, FarkleRules.scoreSelection(new int[]{1, 2, 3, 4, 5, 6}).score == 1500, "1-6 straight should score 1500");
        check(helper, FarkleRules.scoreSelection(new int[]{1, 2, 3, 4, 5}).score == 500, "1-5 straight should score 500");
        check(helper, FarkleRules.scoreSelection(new int[]{2, 3, 4, 5, 6}).score == 750, "2-6 straight should score 750");
        check(helper, !FarkleRules.scoreSelection(new int[]{2}).valid, "Single 2 must be rejected");
        check(helper, !FarkleRules.hasAnyScoringDie(new int[]{2, 3, 4, 6, 2, 3}, 0), "2,3,4,6,2,3 must be Farkle");
        check(helper, FarkleRules.hasAnyScoringDie(new int[]{2, 3, 4, 6, 4, 4}, 0), "Triple 4 must not be Farkle");

        // Blackjack Ace handling
        check(helper, Card.blackjackTotal(List.of(Card.of(0, 12), Card.of(1, 12), Card.of(2, 7))) == 21,
                "A+A+9 should reduce cleanly to 21");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void tableSessionSoloAndMaxThreePlayers(GameTestHelper helper) {
        TableSession solo = new TableSession(new Random(42L));
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID p4 = UUID.randomUUID();

        check(helper, solo.joinPlayer(p1, "Alice"), "Player 1 should join");
        for (GameType gt : GameType.values()) {
            solo.handleAction(p1, "return_lobby", 0);
            solo.handleAction(p1, "select_game", gt.getId());
            solo.handleAction(p1, "start_game", 0);
            check(helper, solo.isInGame(), "Solo player must be able to start " + gt);
            CompoundTag snap = solo.buildSnapshotFor(p1);
            check(helper, snap.getBoolean("InGame"), "Snapshot must report InGame=true for " + gt);
            if (gt == GameType.POKER) {
                solo.handleAction(p1, "check_call", 0);
                solo.handleAction(p1, "raise", 0);
                solo.handleAction(p1, "check_call", 0);
                solo.handleAction(p1, "check_call", 0);
                check(helper, solo.buildSnapshotFor(p1).getInt("PokerStage") == 4, "Poker solo should reach showdown");
            } else if (gt == GameType.BLACKJACK) {
                solo.handleAction(p1, "stand", 0);
                check(helper, solo.buildSnapshotFor(p1).getBoolean("BjOver"), "BJ stand should finish solo round");
            } else if (gt == GameType.DURAK) {
                solo.handleAction(p1, "take", 0);
                check(helper, solo.buildSnapshotFor(p1).getList("Seats", Tag.TAG_COMPOUND).getCompound(0).getInt("HandCount") >= 6,
                        "Durak solo take should add card to hand");
            }
        }

        // Multiplayer max 3 human players & private hand filtering
        TableSession mp = new TableSession(new Random(7L));
        check(helper, mp.joinPlayer(p1, "P1"), "P1 join");
        check(helper, mp.joinPlayer(p2, "P2"), "P2 join");
        check(helper, mp.joinPlayer(p3, "P3"), "P3 join");
        check(helper, !mp.joinPlayer(p4, "P4"), "4th player must be rejected (max 3)");
        mp.handleAction(p1, "select_game", GameType.POKER.getId());
        mp.handleAction(p1, "start_game", 0);
        ListTag p1Seats = mp.buildSnapshotFor(p1).getList("Seats", Tag.TAG_COMPOUND);
        check(helper, p1Seats.getCompound(0).getIntArray("Hand").length == 2, "P1 should see own hole cards");
        check(helper, !p1Seats.getCompound(1).contains("Hand"), "P1 must NOT see P2 hole cards before showdown");
        helper.succeed();
    }
}
