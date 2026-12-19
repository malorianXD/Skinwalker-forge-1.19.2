package com.malorianxd.skinwalker.entity;

import com.malorianxd.skinwalker.entity.goal.SkinwalkerDisguiseGoal;
import com.malorianxd.skinwalker.entity.goal.SkinwalkerMeleeGoal;
import com.malorianxd.skinwalker.entity.goal.SkinwalkerPounceGoal;
import com.malorianxd.skinwalker.entity.goal.SkinwalkerRetreatGoal;
import com.malorianxd.skinwalker.registry.ModEffects;
import com.malorianxd.skinwalker.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class SkinwalkerEntity extends Monster {
    public static final float TRUE_WIDTH = 0.95F;
    public static final float TRUE_HEIGHT = 2.9F;
    public static final EntityDimensions TRUE_DIMENSIONS = EntityDimensions.scalable(TRUE_WIDTH, TRUE_HEIGHT);
    public static final EntityDimensions DISGUISED_DIMENSIONS = EntityDimensions.scalable(0.75F, 0.95F);

    public static final int TRANSFORM_DURATION = 45;          // 2.25s two-phase transformation
    public static final int TRANSFORM_PHASE1_END = 18;        // Tick 18: shell shed! Ticks 19..45: stepped joint align
    public static final int TRANSFORM_ROAR_TICK = 40;         // Tick 40: jaw rips open with roar
    public static final int RETREAT_DURATION_TICKS = 600;     // 30s post-kill anti-camping retreat
    public static final int UNREACHABLE_RETREAT_TICKS = 260;  // 13s unable to reach/see target -> stealth retreat
    public static final int STEALTH_RETREAT_MAX_TICKS = 160;  // 8s escape before re-disguising
    public static final int POST_REDISGUISE_PEACEFUL_TICKS = 240; // 12s peaceful blending with herd
    public static final double MIMIC_SCAN_RADIUS = 28.0D;

    public static final int CLAW_SWIPE_DURATION = 14;
    public static final int POUNCE_WINDUP_TICKS = 8;
    public static final int POUNCE_DURATION = 24;
    public static final double REVEAL_PROXIMITY_DIST = 8.0D;
    public static final double REVEAL_PROXIMITY_SQR = REVEAL_PROXIMITY_DIST * REVEAL_PROXIMITY_DIST;
    public static final int REVEAL_STARE_TICKS = 60; // 3 seconds at 20 TPS

    private static final UUID QUADRUPED_SPEED_UUID = UUID.fromString("9c5d1d86-4f0b-4e92-a2c3-7d5b1f09b412");
    private static final AttributeModifier QUADRUPED_SPEED_MODIFIER = new AttributeModifier(
            QUADRUPED_SPEED_UUID,
            "Skinwalker quadruped gallop boost",
            0.32D,
            AttributeModifier.Operation.MULTIPLY_TOTAL
    );
    private static final UUID RETREAT_SPEED_UUID = UUID.fromString("3e2f7b14-6d0a-4a5b-8f1c-2b9a5e4d7011");
    private static final AttributeModifier RETREAT_SPEED_MODIFIER = new AttributeModifier(
            RETREAT_SPEED_UUID,
            "Skinwalker retreat speed boost",
            0.04D, // Raises base 0.34D -> exact 0.38D during retreat
            AttributeModifier.Operation.ADDITION
    );

    private static final EntityDataAccessor<Boolean> DATA_IS_DISGUISED =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_DISGUISE_TYPE =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DISGUISE_WOOL_COLOR =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_TRANSFORM_TICKS =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TYPE =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICKS =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_QUADRUPED =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_IS_POUNCING =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_IS_ROARING =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_DISGUISE_TWITCH =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_RETREATING =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.BOOLEAN);

    private int stareTicks = 0;
    private int pounceCooldown = 40;
    private int roarTicks = 0;
    private int retreatTicks = -1;
    private boolean stealthRetreat = false;
    private int stealthEscapeTicks = 0;
    private int unreachableTargetTicks = 0;
    private boolean hadRecentTarget = false;
    private int peacefulTicks = 0;
    @Nullable
    private Vec3 retreatOrigin = null;
    private boolean hasPendingRevealFlag = false;

    // Client-side interpolation state
    private float quadrupedBlend;
    private float quadrupedBlendO;
    private float jawOpen;
    private float jawOpenO;
    private int transformTicksO;
    private int attackTicksO;
    private float twitchAmount;
    private float twitchAmountO;

    public SkinwalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 45;
        this.maxUpStep = 1.1F;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 180.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.65D)
                .add(Attributes.ATTACK_KNOCKBACK, 1.15D)
                .add(Attributes.ARMOR, 4.0D);
    }

    public static boolean checkSkinwalkerSpawnRules(
            EntityType<SkinwalkerEntity> type,
            ServerLevelAccessor level,
            MobSpawnType spawnType,
            BlockPos pos,
            RandomSource random
    ) {
        return level.getDifficulty() != Difficulty.PEACEFUL
                && Monster.isDarkEnoughToSpawn(level, pos, random)
                && checkMobSpawnRules(type, level, spawnType, pos, random);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_IS_DISGUISED, false);
        this.entityData.define(DATA_DISGUISE_TYPE, DisguiseType.WOLF.getId());
        this.entityData.define(DATA_DISGUISE_WOOL_COLOR, DyeColor.WHITE.getId());
        this.entityData.define(DATA_TRANSFORM_TICKS, 0);
        this.entityData.define(DATA_ATTACK_TYPE, SkinwalkerAttackType.NONE.getId());
        this.entityData.define(DATA_ATTACK_TICKS, 0);
        this.entityData.define(DATA_IS_QUADRUPED, false);
        this.entityData.define(DATA_IS_POUNCING, false);
        this.entityData.define(DATA_IS_ROARING, false);
        this.entityData.define(DATA_DISGUISE_TWITCH, 0);
        this.entityData.define(DATA_IS_RETREATING, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SkinwalkerRetreatGoal(this));
        this.goalSelector.addGoal(2, new SkinwalkerDisguiseGoal(this));
        this.goalSelector.addGoal(3, new SkinwalkerPounceGoal(this));
        this.goalSelector.addGoal(4, new SkinwalkerMeleeGoal(this, 1.15D));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.58D) {
            @Override
            public boolean canUse() {
                return !SkinwalkerEntity.this.isDisguised()
                        && !SkinwalkerEntity.this.isRetreating()
                        && SkinwalkerEntity.this.getTransformTicks() == 0
                        && super.canUse();
            }
        });
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0F) {
            @Override
            public boolean canUse() {
                return !SkinwalkerEntity.this.isRetreating()
                        && SkinwalkerEntity.this.getTransformTicks() == 0
                        && super.canUse();
            }
        });
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !SkinwalkerEntity.this.isDisguised()
                        && !SkinwalkerEntity.this.isRetreating()
                        && SkinwalkerEntity.this.getTransformTicks() == 0
                        && super.canUse();
            }
        });

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return !SkinwalkerEntity.this.isRetreating()
                        && SkinwalkerEntity.this.getTransformTicks() == 0
                        && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !SkinwalkerEntity.this.isRetreating() && super.canContinueToUse();
            }
        });
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true) {
            @Override
            public boolean canUse() {
                return !SkinwalkerEntity.this.isDisguised()
                        && !SkinwalkerEntity.this.isRetreating()
                        && SkinwalkerEntity.this.getTransformTicks() == 0
                        && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !SkinwalkerEntity.this.isDisguised()
                        && !SkinwalkerEntity.this.isRetreating()
                        && super.canContinueToUse();
            }
        });
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(
            @NotNull ServerLevelAccessor level,
            @NotNull DifficultyInstance difficulty,
            @NotNull MobSpawnType reason,
            @Nullable SpawnGroupData spawnData,
            @Nullable CompoundTag dataTag
    ) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
        if (reason == MobSpawnType.SPAWN_EGG) {
            boolean disguised = dataTag != null && dataTag.getBoolean("Disguised");
            this.setDisguiseType(DisguiseType.random(level.getRandom()));
            this.setDisguised(disguised);
        } else if (reason == MobSpawnType.NATURAL
                || reason == MobSpawnType.CHUNK_GENERATION
                || reason == MobSpawnType.PATROL
                || reason == MobSpawnType.EVENT) {
            this.setDisguiseType(DisguiseType.random(level.getRandom()));
            this.setDisguised(true);
        }
        return data;
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_IS_DISGUISED.equals(key)) {
            this.refreshDimensions();
        }
    }

    @Override
    public @NotNull EntityDimensions getDimensions(@NotNull Pose pose) {
        return this.isDisguised() ? DISGUISED_DIMENSIONS : TRUE_DIMENSIONS;
    }

    @Override
    protected float getStandingEyeHeight(@NotNull Pose pose, @NotNull EntityDimensions dimensions) {
        return this.isDisguised() ? 0.65F : 2.52F;
    }

    @Override
    public void tick() {
        if (this.level.isClientSide) {
            this.transformTicksO = this.getTransformTicks();
            this.attackTicksO = this.getAttackTicks();
            this.quadrupedBlendO = this.quadrupedBlend;
            this.jawOpenO = this.jawOpen;
            this.twitchAmountO = this.twitchAmount;

            float quadTarget = this.isQuadruped() ? 1.0F : 0.0F;
            this.quadrupedBlend = Mth.lerp(0.2F, this.quadrupedBlend, quadTarget);

            float jawTarget = 0.14F;
            if (this.isRoaring()) {
                jawTarget = 0.94F;
            } else if (this.isPouncing()) {
                jawTarget = 0.80F;
            } else if (this.getAttackType() == SkinwalkerAttackType.CLAW_SWIPE && this.getAttackTicks() > 0) {
                jawTarget = 0.68F;
            } else if (this.isAggressive()) {
                jawTarget = 0.28F;
            }
            this.jawOpen = Mth.lerp(0.28F, this.jawOpen, jawTarget);

            float twitchTarget = this.getDisguiseTwitchTicks() > 0 ? 1.0F : 0.0F;
            this.twitchAmount = Mth.lerp(0.55F, this.twitchAmount, twitchTarget);
        }

        super.tick();

        if (!this.level.isClientSide) {
            tickServerState();
        } else {
            tickClientParticles();
        }
    }

    private void tickServerState() {
        if (this.hasPendingRevealFlag) {
            this.hasPendingRevealFlag = false;
            this.refreshDimensions();
        }

        if (this.pounceCooldown > 0) {
            this.pounceCooldown--;
        }

        if (this.peacefulTicks > 0) {
            this.peacefulTicks--;
        }

        int twitch = this.getDisguiseTwitchTicks();
        if (twitch > 0) {
            this.entityData.set(DATA_DISGUISE_TWITCH, twitch - 1);
        }

        if (this.roarTicks > 0) {
            this.roarTicks--;
            if (this.roarTicks == 0) {
                this.entityData.set(DATA_IS_ROARING, false);
            }
        }

        // --- Two-phase 45-tick transformation (mob stands completely still!) ---
        int tTicks = this.getTransformTicks();
        if (tTicks > 0) {
            int elapsed = TRANSFORM_DURATION - tTicks + 1; // 1..45
            this.getNavigation().stop();
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            this.entityData.set(DATA_TRANSFORM_TICKS, tTicks - 1);

            if (elapsed == TRANSFORM_PHASE1_END) {
                // Tick 18: SHELL SHED!
                this.level.playSound(
                        null, this.getX(), this.getY() + 1.4D, this.getZ(),
                        ModSounds.SKINWALKER_TRANSFORM.get(), SoundSource.HOSTILE,
                        1.65F, 0.94F + this.random.nextFloat() * 0.12F
                );
                spawnShellShedParticles();
            } else if (elapsed == 20 || elapsed == 25 || elapsed == 30 || elapsed == 35) {
                // Stepped joint calibration bone-snap clicks
                this.level.playSound(
                        null, this.getX(), this.getY() + 1.6D, this.getZ(),
                        ModSounds.SKINWALKER_DISGUISE_TWITCH.get(), SoundSource.HOSTILE,
                        1.05F, 0.85F + (elapsed - 20) * 0.015F
                );
                spawnBoneCrackBurst(6);
            } else if (elapsed == TRANSFORM_ROAR_TICK) {
                // Tick 40: jaw rips wide open with a low growl
                this.triggerRoar(16);
                this.level.playSound(
                        null, this.getX(), this.getY() + 2.0D, this.getZ(),
                        ModSounds.SKINWALKER_GROWL.get(), SoundSource.HOSTILE,
                        1.45F, 0.84F + this.random.nextFloat() * 0.12F
                );
            } else if (elapsed == TRANSFORM_DURATION) {
                // Tick 45: transformation finished, engage aggressive pursuit
                this.entityData.set(DATA_IS_ROARING, false);
                this.setAggressive(true);
            }
            updateSpeedModifiers();
            return;
        }

        // --- Post-kill anti-camping retreat (600 ticks -> discard) ---
        if (this.retreatTicks > 0 && !this.stealthRetreat) {
            this.retreatTicks--;
            this.setTarget(null);
            if (this.retreatTicks <= 80 && this.level instanceof ServerLevel serverLevel && this.retreatTicks % 4 == 0) {
                serverLevel.sendParticles(
                        ParticleTypes.LARGE_SMOKE,
                        this.getX(), this.getY() + 1.2D, this.getZ(),
                        4, 0.55D, 0.85D, 0.55D, 0.02D
                );
                serverLevel.sendParticles(
                        ParticleTypes.ASH,
                        this.getX(), this.getY() + 1.3D, this.getZ(),
                        6, 0.65D, 0.9D, 0.65D, 0.03D
                );
            }
            if (this.retreatTicks == 0) {
                if (this.level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(
                            ParticleTypes.LARGE_SMOKE,
                            this.getX(), this.getY() + 1.3D, this.getZ(),
                            24, 0.7D, 1.0D, 0.7D, 0.04D
                    );
                    serverLevel.sendParticles(
                            ParticleTypes.ASH,
                            this.getX(), this.getY() + 1.4D, this.getZ(),
                            28, 0.8D, 1.1D, 0.8D, 0.05D
                    );
                }
                this.discard();
                return;
            }
        }

        // --- Stealth retreat timer when hiding after losing unreachable target ---
        if (this.isRetreating() && this.stealthRetreat) {
            this.stealthEscapeTicks++;
        }

        // --- Track unreachable/lost target to trigger stealth retreat after 260 ticks (13s) ---
        if (!this.isDisguised() && !this.isRetreating() && !this.isNoAi()) {
            LivingEntity target = this.getTarget();
            if (target != null && target.isAlive()) {
                this.hadRecentTarget = true;
                double distSqr = this.distanceToSqr(target);
                boolean canSee = this.hasLineOfSight(target);
                boolean stuckPath = this.getNavigation().isDone() && distSqr > 16.0D;
                if (canSee && distSqr <= 25.0D && !stuckPath) {
                    this.unreachableTargetTicks = 0;
                } else if (!canSee || stuckPath || distSqr > 256.0D) {
                    this.unreachableTargetTicks++;
                }
            } else if (this.hadRecentTarget) {
                this.unreachableTargetTicks++;
            } else {
                this.unreachableTargetTicks = 0;
            }

            if (this.unreachableTargetTicks >= UNREACHABLE_RETREAT_TICKS) {
                this.startStealthRetreat();
            }
        }

        int atkTicks = this.getAttackTicks();
        if (atkTicks > 0) {
            this.entityData.set(DATA_ATTACK_TICKS, atkTicks - 1);
            if (atkTicks == 1) {
                this.entityData.set(DATA_ATTACK_TYPE, SkinwalkerAttackType.NONE.getId());
            }
        }

        updateSpeedModifiers();
    }

    private void tickClientParticles() {
        int tTicks = this.getTransformTicks();
        if (tTicks > 0) {
            int elapsed = TRANSFORM_DURATION - tTicks;
            if (elapsed < TRANSFORM_PHASE1_END) {
                if (this.random.nextFloat() < 0.75F) {
                    this.level.addParticle(
                            ParticleTypes.LARGE_SMOKE,
                            this.getX() + (this.random.nextDouble() - 0.5D) * 0.8D,
                            this.getY() + 0.2D + this.random.nextDouble() * 1.1D,
                            this.getZ() + (this.random.nextDouble() - 0.5D) * 0.8D,
                            0.0D, 0.03D, 0.0D
                    );
                }
            } else {
                this.level.addParticle(
                        ParticleTypes.ASH,
                        this.getX() + (this.random.nextDouble() - 0.5D) * 1.0D,
                        this.getY() + this.random.nextDouble() * 2.5D,
                        this.getZ() + (this.random.nextDouble() - 0.5D) * 1.0D,
                        0.0D, 0.04D, 0.0D
                );
            }
        } else if (this.isRetreating() && this.random.nextFloat() < 0.35F) {
            this.level.addParticle(
                    ParticleTypes.LARGE_SMOKE,
                    this.getX() + (this.random.nextDouble() - 0.5D) * 0.9D,
                    this.getY() + 0.4D + this.random.nextDouble() * 1.8D,
                    this.getZ() + (this.random.nextDouble() - 0.5D) * 0.9D,
                    0.0D, 0.02D, 0.0D
            );
        } else if (!this.isDisguised() && this.random.nextFloat() < 0.08F) {
            this.level.addParticle(
                    ParticleTypes.ASH,
                    this.getX() + (this.random.nextDouble() - 0.5D) * 0.8D,
                    this.getY() + 0.5D + this.random.nextDouble() * 1.9D,
                    this.getZ() + (this.random.nextDouble() - 0.5D) * 0.8D,
                    0.0D, 0.01D, 0.0D
            );
        }
    }

    private void updateSpeedModifiers() {
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean retreating = this.isRetreating() && this.getTransformTicks() == 0;
        boolean hasRetreatMod = speed.getModifier(RETREAT_SPEED_UUID) != null;
        if (retreating && !hasRetreatMod) {
            speed.addTransientModifier(RETREAT_SPEED_MODIFIER);
        } else if (!retreating && hasRetreatMod) {
            speed.removeModifier(RETREAT_SPEED_UUID);
        }

        boolean shouldGallopBoost = !this.isDisguised() && !retreating && this.isQuadruped() && this.getTransformTicks() == 0;
        boolean hasQuadMod = speed.getModifier(QUADRUPED_SPEED_UUID) != null;
        if (shouldGallopBoost && !hasQuadMod) {
            speed.addTransientModifier(QUADRUPED_SPEED_MODIFIER);
        } else if (!shouldGallopBoost && hasQuadMod) {
            speed.removeModifier(QUADRUPED_SPEED_UUID);
        }
    }

    /**
     * Breaks the animal disguise and begins the 45-tick (2.25s) staged transformation:
     * - Phase 1 (ticks 1-18): animal model vibrates, warps asymmetrically, stretches upward.
     * - Tick 18: shell sheds with skinwalker_transform + wool/feather/bonemeal/smoke burst.
     * - Phase 2 (ticks 19-45): true form joints snap into combat stance every 5 ticks
     *   with skinwalker_disguise_tick clicks, jaw opens roaring at tick 40, hunt begins at tick 45.
     */
    public void reveal(@Nullable LivingEntity triggerTarget) {
        if (!this.isDisguised()) {
            if (triggerTarget != null && triggerTarget.isAlive() && !this.isRetreating() && this.getTarget() == null) {
                this.setTarget(triggerTarget);
            }
            return;
        }

        this.setDisguised(false);
        this.entityData.set(DATA_TRANSFORM_TICKS, TRANSFORM_DURATION);
        this.entityData.set(DATA_IS_QUADRUPED, false);
        this.entityData.set(DATA_IS_ROARING, false);
        this.entityData.set(DATA_DISGUISE_TWITCH, 0);
        this.entityData.set(DATA_IS_RETREATING, false);
        this.stealthRetreat = false;
        this.retreatTicks = -1;
        this.peacefulTicks = 0;
        this.unreachableTargetTicks = 0;
        this.stareTicks = 0;
        this.setAggressive(false);
        this.getNavigation().stop();
        this.refreshDimensions();

        if (triggerTarget != null && triggerTarget.isAlive()) {
            this.setTarget(triggerTarget);
            this.hadRecentTarget = true;
            this.getLookControl().setLookAt(triggerTarget, 30.0F, 30.0F);
        }

        if (!this.level.isClientSide) {
            this.level.playSound(
                    null, this.getX(), this.getY() + 1.0D, this.getZ(),
                    ModSounds.SKINWALKER_DISGUISE_TWITCH.get(), SoundSource.HOSTILE,
                    1.0F, 0.80F
            );
        }
    }

    /**
     * Post-kill anti-camping retreat: flees into cover for 600 ticks (30s) and dissolves with discard().
     */
    public void startRetreatAfterKill(@Nullable LivingEntity victim) {
        if (this.isRetreating() && !this.stealthRetreat) {
            return;
        }
        this.retreatTicks = RETREAT_DURATION_TICKS;
        this.stealthRetreat = false;
        this.stealthEscapeTicks = 0;
        this.retreatOrigin = victim != null ? victim.position() : this.position();
        this.entityData.set(DATA_IS_RETREATING, true);
        if (this.isDisguised()) {
            this.setDisguised(false);
        }
        this.setTarget(null);
        this.hadRecentTarget = false;
        this.unreachableTargetTicks = 0;
        this.setAggressive(false);
        this.setQuadruped(true);
        this.setPouncing(false);
        this.updateSpeedModifiers();
        if (!this.level.isClientSide) {
            this.playSound(ModSounds.SKINWALKER_AMBIENT.get(), 1.25F, 0.88F + this.random.nextFloat() * 0.16F);
        }
    }

    /**
     * Stealth retreat triggered when the Skinwalker cannot reach or see its target for 260 ticks (13s).
     * Runs away on all fours at 0.38D toward cover out of player sight, then calls reDisguise().
     */
    public void startStealthRetreat() {
        if (this.isDisguised() || this.isRetreating()) {
            return;
        }
        this.stealthRetreat = true;
        this.stealthEscapeTicks = 0;
        this.retreatTicks = -1;
        this.retreatOrigin = this.position();
        this.entityData.set(DATA_IS_RETREATING, true);
        this.setTarget(null);
        this.hadRecentTarget = false;
        this.unreachableTargetTicks = 0;
        this.setAggressive(false);
        this.setQuadruped(true);
        this.setPouncing(false);
        this.updateSpeedModifiers();
        if (!this.level.isClientSide) {
            this.playSound(ModSounds.SKINWALKER_GROWL.get(), 0.72F, 0.78F);
        }
    }

    /**
     * Scans nearby passive herd animals (Sheep, Cow, Wolf, Pig, Fox) within 28.0 blocks,
     * copies the closest animal's species (and Sheep wool DyeColor!), or falls back to a
     * biome-appropriate disguise. Restores disguised state with 240 peaceful ticks (12s).
     */
    public void reDisguise() {
        Animal nearest = findNearestMimicAnimal(MIMIC_SCAN_RADIUS);
        reDisguise(nearest);
    }

    public void reDisguise(@Nullable Animal mimicTarget) {
        if (mimicTarget != null) {
            DisguiseType copied = getDisguiseTypeForAnimal(mimicTarget);
            this.setDisguiseType(copied != null ? copied : pickBiomeFallbackDisguise());
            if (mimicTarget instanceof Sheep sheep) {
                this.setDisguiseWoolColor(sheep.getColor());
            } else {
                this.setDisguiseWoolColor(DyeColor.WHITE);
            }
        } else {
            this.setDisguiseType(pickBiomeFallbackDisguise());
            this.setDisguiseWoolColor(DyeColor.WHITE);
        }

        this.setDisguised(true);
        this.entityData.set(DATA_IS_RETREATING, false);
        this.entityData.set(DATA_IS_QUADRUPED, false);
        this.entityData.set(DATA_IS_POUNCING, false);
        this.entityData.set(DATA_IS_ROARING, false);
        this.entityData.set(DATA_TRANSFORM_TICKS, 0);
        this.stealthRetreat = false;
        this.stealthEscapeTicks = 0;
        this.retreatTicks = -1;
        this.unreachableTargetTicks = 0;
        this.hadRecentTarget = false;
        this.stareTicks = 0;
        this.peacefulTicks = POST_REDISGUISE_PEACEFUL_TICKS;
        this.setTarget(null);
        this.setAggressive(false);
        this.updateSpeedModifiers();
        this.refreshDimensions();

        if (!this.level.isClientSide) {
            this.playSound(ModSounds.SKINWALKER_DISGUISE_TWITCH.get(), 0.55F, 0.85F);
        }
    }

    @Nullable
    public Animal findNearestMimicAnimal(double radius) {
        List<Animal> animals = this.level.getEntitiesOfClass(
                Animal.class,
                this.getBoundingBox().inflate(radius),
                a -> a.isAlive() && getDisguiseTypeForAnimal(a) != null
        );
        Animal closest = null;
        double closestSqr = Double.MAX_VALUE;
        for (Animal a : animals) {
            double d = this.distanceToSqr(a);
            if (d < closestSqr) {
                closestSqr = d;
                closest = a;
            }
        }
        return closest;
    }

    @Nullable
    public static DisguiseType getDisguiseTypeForAnimal(Animal animal) {
        if (animal instanceof Sheep) {
            return DisguiseType.SHEEP;
        }
        if (animal instanceof Cow) {
            return DisguiseType.COW;
        }
        if (animal instanceof Wolf) {
            return DisguiseType.WOLF;
        }
        if (animal instanceof Pig) {
            return DisguiseType.PIG;
        }
        if (animal instanceof Fox) {
            return DisguiseType.FOX;
        }
        return null;
    }

    private DisguiseType pickBiomeFallbackDisguise() {
        Holder<Biome> biome = this.level.getBiome(this.blockPosition());
        if (biome.is(Biomes.TAIGA)
                || biome.is(Biomes.OLD_GROWTH_PINE_TAIGA)
                || biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)
                || biome.is(Biomes.SNOWY_TAIGA)) {
            return this.random.nextBoolean() ? DisguiseType.WOLF : DisguiseType.FOX;
        }
        if (biome.is(Biomes.FOREST)
                || biome.is(Biomes.BIRCH_FOREST)
                || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)
                || biome.is(Biomes.DARK_FOREST)) {
            return DisguiseType.random(this.random);
        }
        return switch (this.random.nextInt(3)) {
            case 0 -> DisguiseType.SHEEP;
            case 1 -> DisguiseType.COW;
            default -> DisguiseType.PIG;
        };
    }

    private void spawnShellShedParticles() {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return;
        }
        Block woolBlock = woolBlockForColor(this.getDisguiseWoolColor());
        BlockState shellState = switch (this.getDisguiseType()) {
            case SHEEP -> woolBlock.defaultBlockState();
            case WOLF -> Blocks.LIGHT_GRAY_WOOL.defaultBlockState();
            case COW -> Blocks.BROWN_WOOL.defaultBlockState();
            case FOX -> Blocks.ORANGE_WOOL.defaultBlockState();
            case PIG -> Blocks.PINK_WOOL.defaultBlockState();
        };
        serverLevel.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, shellState),
                this.getX(), this.getY() + 1.25D, this.getZ(),
                32, 0.55D, 0.85D, 0.55D, 0.22D
        );
        serverLevel.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.FEATHER)),
                this.getX(), this.getY() + 1.35D, this.getZ(),
                14, 0.5D, 0.75D, 0.5D, 0.16D
        );
        serverLevel.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.LEATHER)),
                this.getX(), this.getY() + 1.15D, this.getZ(),
                14, 0.5D, 0.75D, 0.5D, 0.15D
        );
        serverLevel.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.BONE_MEAL)),
                this.getX(), this.getY() + 1.3D, this.getZ(),
                22, 0.55D, 0.85D, 0.55D, 0.14D
        );
        serverLevel.sendParticles(
                ParticleTypes.LARGE_SMOKE,
                this.getX(), this.getY() + 1.25D, this.getZ(),
                24, 0.6D, 0.9D, 0.6D, 0.04D
        );
    }

    private static Block woolBlockForColor(DyeColor color) {
        return switch (color) {
            case WHITE -> Blocks.WHITE_WOOL;
            case ORANGE -> Blocks.ORANGE_WOOL;
            case MAGENTA -> Blocks.MAGENTA_WOOL;
            case LIGHT_BLUE -> Blocks.LIGHT_BLUE_WOOL;
            case YELLOW -> Blocks.YELLOW_WOOL;
            case LIME -> Blocks.LIME_WOOL;
            case PINK -> Blocks.PINK_WOOL;
            case GRAY -> Blocks.GRAY_WOOL;
            case LIGHT_GRAY -> Blocks.LIGHT_GRAY_WOOL;
            case CYAN -> Blocks.CYAN_WOOL;
            case PURPLE -> Blocks.PURPLE_WOOL;
            case BLUE -> Blocks.BLUE_WOOL;
            case BROWN -> Blocks.BROWN_WOOL;
            case GREEN -> Blocks.GREEN_WOOL;
            case RED -> Blocks.RED_WOOL;
            case BLACK -> Blocks.BLACK_WOOL;
        };
    }

    public SoundEvent getMimicSound() {
        return switch (this.getDisguiseType()) {
            case WOLF -> ModSounds.SKINWALKER_MIMIC_WOLF.get();
            case SHEEP -> ModSounds.SKINWALKER_MIMIC_SHEEP.get();
            case COW -> ModSounds.SKINWALKER_MIMIC_COW.get();
            case FOX -> ModSounds.SKINWALKER_MIMIC_FOX.get();
            case PIG -> SoundEvents.PIG_AMBIENT;
        };
    }

    public void playDisguiseMimicSound() {
        if (!this.level.isClientSide && this.isDisguised()) {
            float pitch = this.getDisguiseType() == DisguiseType.PIG
                    ? 0.58F + this.random.nextFloat() * 0.12F
                    : 0.90F + this.random.nextFloat() * 0.18F;
            this.playSound(getMimicSound(), 0.92F, pitch);
        }
    }

    private void spawnBoneCrackBurst(int count) {
        if (this.level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()),
                    this.getX(), this.getY() + 1.2D, this.getZ(),
                    count, 0.42D, 0.75D, 0.42D, 0.10D
            );
            serverLevel.sendParticles(
                    ParticleTypes.ASH,
                    this.getX(), this.getY() + 1.5D, this.getZ(),
                    Math.max(4, count / 2), 0.55D, 0.85D, 0.55D, 0.04D
            );
        }
    }

    public boolean performClawSwipe(@NotNull LivingEntity target) {
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean hurt = target.hurt(DamageSource.mobAttack(this), damage);
        if (hurt) {
            this.unreachableTargetTicks = 0;
            target.addEffect(new MobEffectInstance(ModEffects.BLEEDING.get(), 100, 0), this);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), this);

            double dx = target.getX() - this.getX();
            double dz = target.getZ() - this.getZ();
            double dist = Math.max(0.01D, Math.hypot(dx, dz));
            target.knockback(0.55D, -dx / dist, -dz / dist);

            if (this.level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.CRIMSON_SPORE,
                        target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                        14, 0.35D, 0.35D, 0.35D, 0.05D
                );
            }
        }
        this.playSound(ModSounds.SKINWALKER_ATTACK.get(), 1.1F, 0.9F + this.random.nextFloat() * 0.2F);
        return hurt;
    }

    public boolean performPounceImpact(@NotNull LivingEntity target) {
        boolean hurt = target.hurt(DamageSource.mobAttack(this), 12.0F);
        if (hurt) {
            this.unreachableTargetTicks = 0;
            target.addEffect(new MobEffectInstance(ModEffects.BLEEDING.get(), 80, 0), this);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1), this);

            double dx = target.getX() - this.getX();
            double dz = target.getZ() - this.getZ();
            double dist = Math.max(0.01D, Math.hypot(dx, dz));
            target.knockback(0.85D, -dx / dist, -dz / dist);
        }
        this.playSound(ModSounds.SKINWALKER_ATTACK.get(), 1.25F, 0.78F);
        return hurt;
    }

    public void startAttackAnimation(SkinwalkerAttackType type, int durationTicks) {
        this.entityData.set(DATA_ATTACK_TYPE, type.getId());
        this.entityData.set(DATA_ATTACK_TICKS, durationTicks);
    }

    public void triggerDisguiseTwitch() {
        this.entityData.set(DATA_DISGUISE_TWITCH, 9);
        if (!this.level.isClientSide && this.random.nextFloat() < 0.65F) {
            this.playSound(ModSounds.SKINWALKER_DISGUISE_TWITCH.get(), 0.75F, 0.88F + this.random.nextFloat() * 0.26F);
        }
    }

    public void triggerRoar(int durationTicks) {
        this.roarTicks = Math.max(this.roarTicks, durationTicks);
        this.entityData.set(DATA_IS_ROARING, true);
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        boolean wasHurt = super.hurt(source, amount);
        if (wasHurt && !this.level.isClientSide && this.isDisguised()) {
            LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
            this.reveal(attacker);
        }
        return wasHurt;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !this.isPersistenceRequired();
    }

    @Override
    public int getMaxHeadXRot() {
        return 55;
    }

    @Override
    public int getMaxHeadYRot() {
        return 60;
    }

    // --- Sounds ---

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        if (this.isDisguised()) {
            return null;
        }
        return ModSounds.SKINWALKER_AMBIENT.get();
    }

    @Override
    protected @NotNull SoundEvent getHurtSound(@NotNull DamageSource source) {
        return ModSounds.SKINWALKER_HURT.get();
    }

    @Override
    protected @NotNull SoundEvent getDeathSound() {
        return ModSounds.SKINWALKER_DEATH.get();
    }

    @Override
    protected void playStepSound(@NotNull BlockPos pos, @NotNull BlockState state) {
        if (this.isDisguised()) {
            this.playSound(SoundEvents.WOLF_STEP, 0.15F, 0.9F);
        } else {
            this.playSound(ModSounds.SKINWALKER_STEP.get(), this.isQuadruped() ? 0.55F : 0.42F, 0.85F + this.random.nextFloat() * 0.25F);
        }
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Disguised", this.isDisguised());
        tag.putInt("DisguiseType", this.getDisguiseType().getId());
        tag.putInt("DisguiseWoolColor", this.getDisguiseWoolColor().getId());
        tag.putInt("TransformTicks", this.getTransformTicks());
        tag.putInt("PounceCooldown", this.pounceCooldown);
        tag.putInt("StareTicks", this.stareTicks);
        tag.putInt("RetreatTicks", this.retreatTicks);
        tag.putBoolean("StealthRetreat", this.stealthRetreat);
        tag.putInt("StealthEscapeTicks", this.stealthEscapeTicks);
        tag.putInt("UnreachableTargetTicks", this.unreachableTargetTicks);
        tag.putInt("PeacefulTicks", this.peacefulTicks);
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Disguised")) {
            this.setDisguised(tag.getBoolean("Disguised"));
        }
        if (tag.contains("DisguiseType")) {
            this.setDisguiseType(DisguiseType.byId(tag.getInt("DisguiseType")));
        }
        if (tag.contains("DisguiseWoolColor")) {
            this.setDisguiseWoolColor(DyeColor.byId(tag.getInt("DisguiseWoolColor")));
        }
        if (tag.contains("TransformTicks")) {
            this.entityData.set(DATA_TRANSFORM_TICKS, Math.max(0, tag.getInt("TransformTicks")));
        }
        this.pounceCooldown = tag.getInt("PounceCooldown");
        this.stareTicks = tag.getInt("StareTicks");
        if (tag.contains("RetreatTicks")) {
            this.retreatTicks = tag.getInt("RetreatTicks");
        }
        this.stealthRetreat = tag.getBoolean("StealthRetreat");
        this.stealthEscapeTicks = tag.getInt("StealthEscapeTicks");
        this.unreachableTargetTicks = tag.getInt("UnreachableTargetTicks");
        this.peacefulTicks = tag.getInt("PeacefulTicks");
        this.entityData.set(DATA_IS_RETREATING, this.stealthRetreat || this.retreatTicks > 0);
        this.hasPendingRevealFlag = true;
    }

    // --- Getters / Setters ---

    public boolean isDisguised() {
        return this.entityData.get(DATA_IS_DISGUISED);
    }

    public void setDisguised(boolean disguised) {
        this.entityData.set(DATA_IS_DISGUISED, disguised);
        this.refreshDimensions();
    }

    public DisguiseType getDisguiseType() {
        return DisguiseType.byId(this.entityData.get(DATA_DISGUISE_TYPE));
    }

    public void setDisguiseType(DisguiseType type) {
        this.entityData.set(DATA_DISGUISE_TYPE, type.getId());
    }

    public DyeColor getDisguiseWoolColor() {
        return DyeColor.byId(this.entityData.get(DATA_DISGUISE_WOOL_COLOR));
    }

    public void setDisguiseWoolColor(DyeColor color) {
        this.entityData.set(DATA_DISGUISE_WOOL_COLOR, color.getId());
    }

    public int getTransformTicks() {
        return this.entityData.get(DATA_TRANSFORM_TICKS);
    }

    public SkinwalkerAttackType getAttackType() {
        return SkinwalkerAttackType.byId(this.entityData.get(DATA_ATTACK_TYPE));
    }

    public int getAttackTicks() {
        return this.entityData.get(DATA_ATTACK_TICKS);
    }

    public boolean isQuadruped() {
        return this.entityData.get(DATA_IS_QUADRUPED);
    }

    public void setQuadruped(boolean quadruped) {
        this.entityData.set(DATA_IS_QUADRUPED, quadruped);
    }

    public boolean isPouncing() {
        return this.entityData.get(DATA_IS_POUNCING);
    }

    public void setPouncing(boolean pouncing) {
        this.entityData.set(DATA_IS_POUNCING, pouncing);
    }

    public boolean isRoaring() {
        return this.entityData.get(DATA_IS_ROARING);
    }

    public int getDisguiseTwitchTicks() {
        return this.entityData.get(DATA_DISGUISE_TWITCH);
    }

    public int getPounceCooldown() {
        return this.pounceCooldown;
    }

    public void setPounceCooldown(int ticks) {
        this.pounceCooldown = ticks;
    }

    public int getStareTicks() {
        return this.stareTicks;
    }

    public void setStareTicks(int ticks) {
        this.stareTicks = ticks;
    }

    public boolean isRetreating() {
        return this.entityData.get(DATA_IS_RETREATING);
    }

    public boolean isStealthRetreat() {
        return this.isRetreating() && this.stealthRetreat;
    }

    public int getStealthEscapeTicks() {
        return this.stealthEscapeTicks;
    }

    public int getRetreatTicks() {
        return this.retreatTicks;
    }

    public int getPeacefulTicks() {
        return this.peacefulTicks;
    }

    public void setPeacefulTicks(int ticks) {
        this.peacefulTicks = Math.max(0, ticks);
    }

    public int getUnreachableTargetTicks() {
        return this.unreachableTargetTicks;
    }

    @Nullable
    public Vec3 getRetreatOrigin() {
        return this.retreatOrigin;
    }

    // --- Client animation interpolation helpers ---

    public float getTransformProgress(float partialTick) {
        float ticks = Mth.lerp(partialTick, this.transformTicksO, this.getTransformTicks());
        if (ticks <= 0.0F) {
            return 1.0F;
        }
        return Mth.clamp(1.0F - (ticks / (float) TRANSFORM_DURATION), 0.0F, 1.0F);
    }

    public float getTransformElapsed(float partialTick) {
        float ticks = Mth.lerp(partialTick, this.transformTicksO, this.getTransformTicks());
        return Mth.clamp((float) TRANSFORM_DURATION - ticks, 0.0F, (float) TRANSFORM_DURATION);
    }

    public float getQuadrupedBlend(float partialTick) {
        return Mth.lerp(partialTick, this.quadrupedBlendO, this.quadrupedBlend);
    }

    public float getJawOpenAmount(float partialTick) {
        return Mth.lerp(partialTick, this.jawOpenO, this.jawOpen);
    }

    public float getTwitchAmount(float partialTick) {
        return Mth.lerp(partialTick, this.twitchAmountO, this.twitchAmount);
    }

    public float getAttackProgress(float partialTick) {
        SkinwalkerAttackType type = this.getAttackType();
        if (type == SkinwalkerAttackType.NONE) {
            return 0.0F;
        }
        int total = type == SkinwalkerAttackType.POUNCE ? POUNCE_DURATION : CLAW_SWIPE_DURATION;
        float ticks = Mth.lerp(partialTick, this.attackTicksO, this.getAttackTicks());
        return Mth.clamp(1.0F - (ticks / (float) total), 0.0F, 1.0F);
    }
}
