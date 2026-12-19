package com.malorianxd.skinwalker.entity.goal;

import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Uncanny disguised animal behavior:
 * - Normally stands unnaturally still, tracking the nearest player within 24 blocks,
 *   periodically snapping its neck sideways and emitting broken animal mimic calls.
 * - After re-disguising (peacefulTicks > 0 for 12s), gently wanders near the nearby herd
 *   and suppresses automatic proximity/stare reveal (direct attack still reveals it!).
 */
public class SkinwalkerDisguiseGoal extends Goal {
    private static final double STARE_RANGE = 24.0D;
    private static final double STARE_DOT_THRESHOLD = 0.945D;

    private final SkinwalkerEntity mob;
    private int nextTwitchDelay = 50;
    private int nextMimicDelay = 95;
    private int nextHerdWanderDelay = 40;

    public SkinwalkerDisguiseGoal(SkinwalkerEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.mob.isDisguised() && !this.mob.isRetreating();
    }

    @Override
    public boolean canContinueToUse() {
        return this.mob.isDisguised() && !this.mob.isRetreating();
    }

    @Override
    public void start() {
        this.mob.getNavigation().stop();
        this.mob.setTarget(null);
        this.nextTwitchDelay = 40 + this.mob.getRandom().nextInt(55);
        this.nextMimicDelay = 80 + this.mob.getRandom().nextInt(100);
        this.nextHerdWanderDelay = 30 + this.mob.getRandom().nextInt(50);
    }

    @Override
    public void tick() {
        boolean peacefulWindow = this.mob.getPeacefulTicks() > 0;

        if (peacefulWindow) {
            // Gently blend with the nearest herd animal during the 12-second cooldown
            if (--this.nextHerdWanderDelay <= 0) {
                this.nextHerdWanderDelay = 50 + this.mob.getRandom().nextInt(60);
                Animal herdMate = this.mob.findNearestMimicAnimal(20.0D);
                if (herdMate != null && this.mob.distanceToSqr(herdMate) > 16.0D) {
                    this.mob.getNavigation().moveTo(herdMate, 0.52D);
                } else {
                    double ox = (this.mob.getRandom().nextDouble() - 0.5D) * 8.0D;
                    double oz = (this.mob.getRandom().nextDouble() - 0.5D) * 8.0D;
                    this.mob.getNavigation().moveTo(this.mob.getX() + ox, this.mob.getY(), this.mob.getZ() + oz, 0.45D);
                }
            }
        } else {
            this.mob.getNavigation().stop();
        }

        List<Player> nearbyPlayers = this.mob.level.getEntitiesOfClass(
                Player.class,
                this.mob.getBoundingBox().inflate(STARE_RANGE),
                p -> p.isAlive() && !p.isSpectator()
        );

        Player closest = null;
        double closestSqr = Double.MAX_VALUE;
        boolean anyoneStaring = false;
        Player staringPlayer = null;

        for (Player player : nearbyPlayers) {
            double dSqr = this.mob.distanceToSqr(player);
            if (dSqr < closestSqr) {
                closestSqr = dSqr;
                closest = player;
            }

            if (!peacefulWindow && !player.isCreative()) {
                if (dSqr < SkinwalkerEntity.REVEAL_PROXIMITY_SQR) {
                    this.mob.reveal(player);
                    return;
                }
                if (isPlayerStaringAtMob(player)) {
                    anyoneStaring = true;
                    staringPlayer = player;
                }
            }
        }

        if (closest != null) {
            this.mob.getLookControl().setLookAt(closest, 40.0F, 40.0F);
        }

        if (!peacefulWindow) {
            if (anyoneStaring) {
                int ticks = this.mob.getStareTicks() + 1;
                this.mob.setStareTicks(ticks);
                if (ticks == 30) {
                    this.mob.triggerDisguiseTwitch();
                    this.mob.playDisguiseMimicSound();
                }
                if (ticks >= SkinwalkerEntity.REVEAL_STARE_TICKS) {
                    this.mob.reveal(staringPlayer);
                    return;
                }
            } else if (this.mob.getStareTicks() > 0) {
                this.mob.setStareTicks(Math.max(0, this.mob.getStareTicks() - 2));
            }
        }

        // Occasional unnatural neck snap with click (even during peaceful herd wandering!)
        if (--this.nextTwitchDelay <= 0) {
            this.mob.triggerDisguiseTwitch();
            this.nextTwitchDelay = peacefulWindow
                    ? (70 + this.mob.getRandom().nextInt(90))
                    : (50 + this.mob.getRandom().nextInt(80));
        }

        // Periodically emit a broken/warped animal call betraying its inhuman nature
        if (!peacefulWindow && --this.nextMimicDelay <= 0) {
            this.mob.playDisguiseMimicSound();
            this.mob.triggerDisguiseTwitch();
            this.nextMimicDelay = 90 + this.mob.getRandom().nextInt(110);
        }
    }

    private boolean isPlayerStaringAtMob(Player player) {
        if (!player.hasLineOfSight(this.mob)) {
            return false;
        }
        Vec3 lookVec = player.getViewVector(1.0F).normalize();
        Vec3 targetCenter = new Vec3(this.mob.getX(), this.mob.getEyeY(), this.mob.getZ());
        Vec3 toMob = targetCenter.subtract(player.getEyePosition()).normalize();
        return lookVec.dot(toMob) > STARE_DOT_THRESHOLD;
    }
}
