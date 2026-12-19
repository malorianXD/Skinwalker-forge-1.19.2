package com.malorianxd.skinwalker.entity;

import com.malorianxd.skinwalker.entity.goal.SkinwalkerDisguiseGoal;
import com.malorianxd.skinwalker.entity.goal.SkinwalkerMeleeGoal;
import com.malorianxd.skinwalker.entity.goal.SkinwalkerPounceGoal;
import com.malorianxd.skinwalker.entity.goal.SkinwalkerRetreatGoal;
import com.malorianxd.skinwalker.registry.ModEffects;
import com.malorianxd.skinwalker.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class SkinwalkerEntity extends Monster {
    public static final float TRUE_WIDTH = 0.95F;
    public static final float TRUE_HEIGHT = 2.9F;
    public static final EntityDimensions TRUE_DIMENSIONS = EntityDimensions.scalable(TRUE_WIDTH, TRUE_HEIGHT);
    public static final EntityDimensions DISGUISED_DIMENSIONS = EntityDimensions.scalable(0.75F, 0.95F);

    public static final int TRANSFORM_DURATION = 24; // 1.2 seconds convulsive stretch
    public static final int RETREAT_DURATION_TICKS = 600; // 30 seconds anti-camping retreat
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

    private static final EntityDataAccessor<Boolean> DATA_IS_DISGUISED =
            SynchedEntityData.defineId(SkinwalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_DISGUISE_TYPE =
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
                return !SkinwalkerEntity.this.isRetreating() && super.canUse();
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
            // Spawn egg defaults to true form unless Shift-clicked (which sets Disguised=true in EntityTag)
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
            if (this.getTransformTicks() > 0 || this.isRoaring()) {
                jawTarget = 0.92F;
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

        if (this.retreatTicks > 0) {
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

        int tTicks = this.getTransformTicks();
        if (tTicks > 0) {
            this.getNavigation().stop();
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.2D, 1.0D, 0.2D));
            this.entityData.set(DATA_TRANSFORM_TICKS, tTicks - 1);
            if (tTicks % 4 == 0) {
                spawnBoneCrackBurst(10);
            }
            if (tTicks == 1) {
                this.entityData.set(DATA_IS_ROARING, false);
                this.setAggressive(true);
            }
        }

        int atkTicks = this.getAttackTicks();
        if (atkTicks > 0) {
            this.entityData.set(DATA_ATTACK_TICKS, atkTicks - 1);
            if (atkTicks == 1) {
                this.entityData.set(DATA_ATTACK_TYPE, SkinwalkerAttackType.NONE.getId());
            }
        }

        updateQuadrupedSpeedModifier();
    }

    private void tickClientParticles() {
        if (this.getTransformTicks() > 0) {
            for (int i = 0; i < 2; i++) {
                double px = this.getX() + (this.random.nextDouble() - 0.5D) * 1.0D;
                double py = this.getY() + this.random.nextDouble() * 2.6D;
                double pz = this.getZ() + (this.random.nextDouble() - 0.5D) * 1.0D;
                this.level.addParticle(ParticleTypes.ASH, px, py, pz, 0.0D, 0.05D, 0.0D);
            }
            if (this.random.nextFloat() < 0.85F) {
                double px = this.getX() + (this.random.nextDouble() - 0.5D) * 0.9D;
                double py = this.getY() + 0.3D + this.random.nextDouble() * 2.1D;
                double pz = this.getZ() + (this.random.nextDouble() - 0.5D) * 0.9D;
                this.level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0D, 0.03D, 0.0D);
            }
        } else if (this.isRetreating() && this.random.nextFloat() < 0.35F) {
            double px = this.getX() + (this.random.nextDouble() - 0.5D) * 0.9D;
            double py = this.getY() + 0.4D + this.random.nextDouble() * 1.8D;
            double pz = this.getZ() + (this.random.nextDouble() - 0.5D) * 0.9D;
            this.level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0D, 0.02D, 0.0D);
        } else if (!this.isDisguised() && this.random.nextFloat() < 0.08F) {
            double px = this.getX() + (this.random.nextDouble() - 0.5D) * 0.8D;
            double py = this.getY() + 0.5D + this.random.nextDouble() * 1.9D;
            double pz = this.getZ() + (this.random.nextDouble() - 0.5D) * 0.8D;
            this.level.addParticle(ParticleTypes.ASH, px, py, pz, 0.0D, 0.01D, 0.0D);
        }
    }

    private void updateQuadrupedSpeedModifier() {
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean shouldBoost = !this.isDisguised() && this.isQuadruped() && this.getTransformTicks() == 0;
        boolean hasModifier = speed.getModifier(QUADRUPED_SPEED_UUID) != null;
        if (shouldBoost && !hasModifier) {
            speed.addTransientModifier(QUADRUPED_SPEED_MODIFIER);
        } else if (!shouldBoost && hasModifier) {
            speed.removeModifier(QUADRUPED_SPEED_UUID);
        }
    }

    /**
     * Breaks the animal disguise and plays the 1-second (20-tick) bone-cracking transformation
     * into the towering 2.9-block true form.
     */
    public void reveal(@Nullable LivingEntity triggerTarget) {
        if (!this.isDisguised()) {
            if (triggerTarget != null && triggerTarget.isAlive() && this.getTarget() == null) {
                this.setTarget(triggerTarget);
            }
            return;
        }

        this.setDisguised(false);
        this.entityData.set(DATA_TRANSFORM_TICKS, TRANSFORM_DURATION);
        this.entityData.set(DATA_IS_QUADRUPED, false);
        this.entityData.set(DATA_IS_ROARING, true);
        this.entityData.set(DATA_DISGUISE_TWITCH, 0);
        this.roarTicks = TRANSFORM_DURATION + 10;
        this.stareTicks = 0;
        this.setAggressive(true);
        this.refreshDimensions();

        if (triggerTarget != null && triggerTarget.isAlive()) {
            this.setTarget(triggerTarget);
            this.getLookControl().setLookAt(triggerTarget, 30.0F, 30.0F);
        }

        if (!this.level.isClientSide) {
            this.level.playSound(
                    null,
                    this.getX(),
                    this.getY() + 1.4D,
                    this.getZ(),
                    ModSounds.SKINWALKER_TRANSFORM.get(),
                    SoundSource.HOSTILE,
                    1.6F,
                    0.94F + this.random.nextFloat() * 0.12F
            );
            spawnBoneCrackBurst(28);
            if (this.level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.LARGE_SMOKE,
                        this.getX(), this.getY() + 1.2D, this.getZ(),
                        22, 0.55D, 0.85D, 0.55D, 0.03D
                );
                serverLevel.sendParticles(
                        ParticleTypes.ASH,
                        this.getX(), this.getY() + 1.4D, this.getZ(),
                        26, 0.60D, 0.90D, 0.60D, 0.04D
                );
                serverLevel.sendParticles(
                        ParticleTypes.CRIMSON_SPORE,
                        this.getX(), this.getY() + 1.4D, this.getZ(),
                        14, 0.45D, 0.65D, 0.45D, 0.03D
                );
            }
        }
    }

    /**
     * Anti-camping mechanic: after killing a player, break off from the death site,
     * sprint into forest cover for 30 seconds (600 ticks), and dissolve into fog (discard()).
     */
    public void startRetreatAfterKill(@Nullable LivingEntity victim) {
        if (this.isRetreating()) {
            return;
        }
        this.retreatTicks = RETREAT_DURATION_TICKS;
        this.retreatOrigin = victim != null ? victim.position() : this.position();
        this.entityData.set(DATA_IS_RETREATING, true);
        if (this.isDisguised()) {
            this.setDisguised(false);
        }
        this.setTarget(null);
        this.setAggressive(false);
        this.setQuadruped(true);
        this.setPouncing(false);
        if (!this.level.isClientSide) {
            this.playSound(ModSounds.SKINWALKER_AMBIENT.get(), 1.25F, 0.88F + this.random.nextFloat() * 0.16F);
        }
    }

    public SoundEvent getMimicSound() {
        return switch (this.getDisguiseType()) {
            case WOLF -> ModSounds.SKINWALKER_MIMIC_WOLF.get();
            case SHEEP -> ModSounds.SKINWALKER_MIMIC_SHEEP.get();
            case COW -> ModSounds.SKINWALKER_MIMIC_COW.get();
            case FOX -> ModSounds.SKINWALKER_MIMIC_FOX.get();
        };
    }

    public void playDisguiseMimicSound() {
        if (!this.level.isClientSide && this.isDisguised()) {
            this.playSound(getMimicSound(), 0.92F, 0.90F + this.random.nextFloat() * 0.18F);
        }
    }

    private void spawnBoneCrackBurst(int count) {
        if (this.level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()),
                    this.getX(), this.getY() + 1.2D, this.getZ(),
                    count, 0.42D, 0.75D, 0.42D, 0.12D
            );
            serverLevel.sendParticles(
                    ParticleTypes.ASH,
                    this.getX(), this.getY() + 1.5D, this.getZ(),
                    Math.max(4, count / 2), 0.55D, 0.85D, 0.55D, 0.05D
            );
            serverLevel.sendParticles(
                    ParticleTypes.LARGE_SMOKE,
                    this.getX(), this.getY() + 1.2D, this.getZ(),
                    Math.max(3, count / 2), 0.5D, 0.75D, 0.5D, 0.02D
            );
        }
    }

    /**
     * Triggers a violent two-claw swipe hitting the target for 14.0F damage,
     * applying Bleeding and Slowness.
     */
    public boolean performClawSwipe(@NotNull LivingEntity target) {
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean hurt = target.hurt(DamageSource.mobAttack(this), damage);
        if (hurt) {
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

    /**
     * Performs the impact hit during a pounce leap.
     */
    public boolean performPounceImpact(@NotNull LivingEntity target) {
        boolean hurt = target.hurt(DamageSource.mobAttack(this), 12.0F);
        if (hurt) {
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
            return null; // Uncannily silent while pretending to be an animal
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
        tag.putInt("TransformTicks", this.getTransformTicks());
        tag.putInt("PounceCooldown", this.pounceCooldown);
        tag.putInt("StareTicks", this.stareTicks);
        tag.putInt("RetreatTicks", this.retreatTicks);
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
        if (tag.contains("TransformTicks")) {
            this.entityData.set(DATA_TRANSFORM_TICKS, Math.max(0, tag.getInt("TransformTicks")));
        }
        this.pounceCooldown = tag.getInt("PounceCooldown");
        this.stareTicks = tag.getInt("StareTicks");
        if (tag.contains("RetreatTicks")) {
            this.retreatTicks = tag.getInt("RetreatTicks");
            this.entityData.set(DATA_IS_RETREATING, this.retreatTicks > 0);
        }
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

    public int getRetreatTicks() {
        return this.retreatTicks;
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
