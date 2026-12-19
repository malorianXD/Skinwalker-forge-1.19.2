package com.malorianxd.skinwalker.entity.goal;

import com.malorianxd.skinwalker.entity.SkinwalkerAttackType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.malorianxd.skinwalker.registry.ModSounds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Predatory pounce attack executed at 5 - 12 blocks distance:
 * - Phase 1 (windup, 8 ticks): crouches low on all fours, growls, locks onto target.
 * - Phase 2 (leap, 16 ticks): launches forcefully toward target and damages on impact.
 */
public class SkinwalkerPounceGoal extends Goal {
    private static final double MIN_POUNCE_DIST_SQR = 25.0D;  // 5 blocks
    private static final double MAX_POUNCE_DIST_SQR = 144.0D; // 12 blocks

    private final SkinwalkerEntity mob;
    private LivingEntity target;
    private int ticks;
    private boolean hasLeapt;
    private boolean hasHit;

    public SkinwalkerPounceGoal(SkinwalkerEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.mob.isDisguised() || this.mob.isRetreating() || this.mob.getTransformTicks() > 0 || this.mob.getPounceCooldown() > 0) {
            return false;
        }
        if (!this.mob.isOnGround() || this.mob.getAttackType() != SkinwalkerAttackType.NONE) {
            return false;
        }
        LivingEntity t = this.mob.getTarget();
        if (t == null || !t.isAlive()) {
            return false;
        }
        double distSqr = this.mob.distanceToSqr(t);
        return distSqr >= MIN_POUNCE_DIST_SQR && distSqr <= MAX_POUNCE_DIST_SQR && this.mob.hasLineOfSight(t);
    }

    @Override
    public boolean canContinueToUse() {
        return !this.mob.isDisguised()
                && !this.mob.isRetreating()
                && this.mob.getTransformTicks() == 0
                && this.target != null
                && this.target.isAlive()
                && this.ticks < SkinwalkerEntity.POUNCE_DURATION;
    }

    @Override
    public void start() {
        this.target = this.mob.getTarget();
        this.ticks = 0;
        this.hasLeapt = false;
        this.hasHit = false;
        this.mob.getNavigation().stop();
        this.mob.setQuadruped(true);
        this.mob.setPouncing(true);
        this.mob.triggerRoar(SkinwalkerEntity.POUNCE_DURATION);
        this.mob.startAttackAnimation(SkinwalkerAttackType.POUNCE, SkinwalkerEntity.POUNCE_DURATION);
        this.mob.playSound(ModSounds.SKINWALKER_GROWL.get(), 1.25F, 0.85F + this.mob.getRandom().nextFloat() * 0.2F);
    }

    @Override
    public void tick() {
        this.ticks++;
        if (this.target != null) {
            this.mob.getLookControl().setLookAt(this.target, 35.0F, 35.0F);
        }

        if (!this.hasLeapt) {
            // Crouch windup phase
            this.mob.setDeltaMovement(this.mob.getDeltaMovement().multiply(0.3D, 1.0D, 0.3D));
            if (this.ticks >= SkinwalkerEntity.POUNCE_WINDUP_TICKS && this.target != null) {
                this.hasLeapt = true;
                Vec3 dir = this.target.position().subtract(this.mob.position());
                double horizDist = Math.max(0.1D, Math.hypot(dir.x, dir.z));
                double speed = Math.min(1.42D, 0.92D + horizDist * 0.05D);
                this.mob.setDeltaMovement(
                        (dir.x / horizDist) * speed,
                        0.50D,
                        (dir.z / horizDist) * speed
                );
                this.mob.playSound(ModSounds.SKINWALKER_POUNCE.get(), 1.35F, 0.92F + this.mob.getRandom().nextFloat() * 0.16F);
            }
        } else {
            // Airborne impact detection
            if (!this.hasHit && this.target != null && this.mob.distanceToSqr(this.target) <= 6.25D) {
                this.hasHit = true;
                this.mob.performPounceImpact(this.target);
            }
            if (this.ticks > SkinwalkerEntity.POUNCE_WINDUP_TICKS + 4 && this.mob.isOnGround()) {
                this.ticks = SkinwalkerEntity.POUNCE_DURATION; // End cleanly upon landing
            }
        }
    }

    @Override
    public void stop() {
        this.mob.setPouncing(false);
        this.mob.setPounceCooldown(100 + this.mob.getRandom().nextInt(40));
        this.target = null;
    }
}
