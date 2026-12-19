package com.malorianxd.skinwalker.entity.goal;

import com.malorianxd.skinwalker.entity.SkinwalkerAttackType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.malorianxd.skinwalker.registry.ModSounds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Pursuit & claw-swipe combat goal for true form:
 * - Uses hunched bipedal stalk at longer range or calmly closing in.
 * - Drops onto all fours (quadruped gallop) when sprinting/chasing within 4.5 - 22 blocks or enraged below 50% HP.
 * - Executes dual-claw swipe (CLAW_SWIPE) dealing 14.0F + Bleeding + Slowness.
 */
public class SkinwalkerMeleeGoal extends Goal {
    private static final double MELEE_REACH_SQR = 12.96D; // ~3.6 blocks
    private static final int HIT_FRAME_TICK = 6;

    private final SkinwalkerEntity mob;
    private final double speedModifier;
    private int attackCooldown = 0;
    private int swipeTicks = 0;
    private boolean swipeActive = false;
    private boolean swipeHitDone = false;
    private int repathTicks = 0;
    private int growlCooldown = 0;

    public SkinwalkerMeleeGoal(SkinwalkerEntity mob, double speedModifier) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.mob.isDisguised() || this.mob.isRetreating() || this.mob.getTransformTicks() > 0 || this.mob.isPouncing()) {
            return false;
        }
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return !this.mob.isDisguised()
                && !this.mob.isRetreating()
                && this.mob.getTransformTicks() == 0
                && !this.mob.isPouncing()
                && this.mob.getTarget() != null
                && this.mob.getTarget().isAlive();
    }

    @Override
    public void start() {
        this.repathTicks = 0;
        this.swipeActive = false;
        this.swipeTicks = 0;
    }

    @Override
    public void stop() {
        this.swipeActive = false;
        this.swipeTicks = 0;
        this.mob.setQuadruped(false);
        this.mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            return;
        }

        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }
        if (this.growlCooldown > 0) {
            this.growlCooldown--;
        }

        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distSqr = this.mob.distanceToSqr(target);

        // Switch between heavy bipedal stalk and fast quadruped gallop
        boolean lowHealth = this.mob.getHealth() < this.mob.getMaxHealth() * 0.5F;
        boolean shouldGallop = (distSqr > 20.25D && distSqr < 484.0D) || (lowHealth && distSqr > MELEE_REACH_SQR);
        if (shouldGallop && !this.mob.isQuadruped() && this.growlCooldown <= 0) {
            this.mob.playSound(ModSounds.SKINWALKER_GROWL.get(), 1.0F, 0.88F + this.mob.getRandom().nextFloat() * 0.24F);
            this.mob.triggerRoar(18);
            this.growlCooldown = 110;
        }
        this.mob.setQuadruped(shouldGallop && !this.swipeActive);

        if (--this.repathTicks <= 0) {
            this.repathTicks = 4 + this.mob.getRandom().nextInt(4);
            this.mob.getNavigation().moveTo(target, shouldGallop ? this.speedModifier * 1.15D : this.speedModifier);
        }

        if (this.swipeActive) {
            this.swipeTicks++;
            if (!this.swipeHitDone && this.swipeTicks >= HIT_FRAME_TICK) {
                this.swipeHitDone = true;
                if (distSqr <= MELEE_REACH_SQR + 3.2D) {
                    this.mob.performClawSwipe(target);
                }
            }
            if (this.swipeTicks >= SkinwalkerEntity.CLAW_SWIPE_DURATION) {
                this.swipeActive = false;
                this.swipeTicks = 0;
            }
        } else if (distSqr <= MELEE_REACH_SQR && this.attackCooldown <= 0 && this.mob.hasLineOfSight(target)) {
            this.swipeActive = true;
            this.swipeTicks = 0;
            this.swipeHitDone = false;
            this.attackCooldown = 18;
            this.mob.setQuadruped(false);
            this.mob.startAttackAnimation(SkinwalkerAttackType.CLAW_SWIPE, SkinwalkerEntity.CLAW_SWIPE_DURATION);
        }
    }
}
