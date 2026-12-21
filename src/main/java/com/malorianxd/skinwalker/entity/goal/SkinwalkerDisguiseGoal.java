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
 * - Stealth stalking outside FOV: when disguised 12 - 36 blocks from the nearest player
 *   who is looking away (dot < 0.35), slowly approaches at 0.65 speed and stops at 10 - 14 blocks.
 * - Eye contact uncanny valley: when a player looks toward it (dot > 0.80) within 18 blocks
 *   with line of sight, freezes in place, locks eyes strictly onto the player's eye position,
 *   and reliably triggers a neck twitch + distorted mimic sound every 40 - 80 ticks.
 * - After re-disguising (peacefulTicks > 0 for 12s), gently wanders near the nearby herd
 *   and suppresses automatic proximity/stare reveal (direct attack still reveals it!).
 */
public class SkinwalkerDisguiseGoal extends Goal {
    private static final double STALK_MAX_RANGE = 36.0D;
    private static final double STALK_MIN_RANGE = 12.0D;
    private static final double STALK_STOP_MIN = 10.0D;
    private static final double STALK_STOP_MAX = 14.0D;
    private static final double STALK_OUT_OF_FOV_DOT = 0.35D;
    private static final double STALK_SPEED = 0.65D;

    private static final double STARE_RANGE = 24.0D;
    private static final double EYE_CONTACT_RANGE = 18.0D;
    private static final double EYE_CONTACT_DOT_THRESHOLD = 0.80D;
    private static final double STARE_DOT_THRESHOLD = 0.945D;

    private final SkinwalkerEntity mob;
    private int nextTwitchDelay = 50;
    private int nextMimicDelay = 95;
    private int nextEyeContactDelay = 45;
    private int nextHerdWanderDelay = 40;
    private int stalkRepathDelay = 0;
    private double stalkStopDist = 12.0D;
    private boolean isStalking = false;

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
        this.isStalking = false;
        this.stalkRepathDelay = 0;
        this.stalkStopDist = pickStalkStopDist();
        this.nextTwitchDelay = 40 + this.mob.getRandom().nextInt(55);
        this.nextMimicDelay = 80 + this.mob.getRandom().nextInt(100);
        this.nextEyeContactDelay = pickEyeContactDelay();
        this.nextHerdWanderDelay = 30 + this.mob.getRandom().nextInt(50);
    }

    @Override
    public void tick() {
        boolean peacefulWindow = this.mob.getPeacefulTicks() > 0;

        List<Player> nearbyPlayers = this.mob.level.getEntitiesOfClass(
                Player.class,
                this.mob.getBoundingBox().inflate(STALK_MAX_RANGE),
                p -> p.isAlive() && !p.isSpectator()
        );

        Player closest = null;
        double closestSqr = Double.MAX_VALUE;
        Player eyeContactPlayer = null;
        double eyeContactSqr = Double.MAX_VALUE;
        boolean anyoneStaring = false;
        Player staringPlayer = null;

        for (Player player : nearbyPlayers) {
            double dSqr = this.mob.distanceToSqr(player);
            if (dSqr < closestSqr) {
                closestSqr = dSqr;
                closest = player;
            }

            if (!peacefulWindow) {
                if (!player.isCreative() && dSqr < SkinwalkerEntity.REVEAL_PROXIMITY_SQR) {
                    this.mob.reveal(player);
                    return;
                }

                if (dSqr <= EYE_CONTACT_RANGE * EYE_CONTACT_RANGE && player.hasLineOfSight(this.mob)) {
                    double dot = computeViewDot(player);
                    if (dot > EYE_CONTACT_DOT_THRESHOLD && dSqr < eyeContactSqr) {
                        eyeContactSqr = dSqr;
                        eyeContactPlayer = player;
                    }
                    if (!player.isCreative() && dot > STARE_DOT_THRESHOLD) {
                        anyoneStaring = true;
                        staringPlayer = player;
                    }
                }
            }
        }

        if (peacefulWindow) {
            // Gently blend with the nearest herd animal during the 12-second cooldown
            this.isStalking = false;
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
            if (closest != null && closestSqr <= STARE_RANGE * STARE_RANGE) {
                this.mob.getLookControl().setLookAt(closest.getX(), closest.getEyeY(), closest.getZ(), 40.0F, 40.0F);
            }
            if (--this.nextTwitchDelay <= 0) {
                this.mob.triggerDisguiseTwitch();
                this.nextTwitchDelay = 70 + this.mob.getRandom().nextInt(90);
            }
            return;
        }

        // 2.2 Uncanny valley eye contact (dot > 0.80 within 18 blocks)
        if (eyeContactPlayer != null) {
            this.isStalking = false;
            this.mob.getNavigation().stop();
            this.mob.getLookControl().setLookAt(
                    eyeContactPlayer.getX(),
                    eyeContactPlayer.getEyeY(),
                    eyeContactPlayer.getZ(),
                    40.0F,
                    40.0F
            );

            if (anyoneStaring) {
                int ticks = this.mob.getStareTicks() + 1;
                this.mob.setStareTicks(ticks);
                if (ticks == 30) {
                    this.mob.triggerDisguiseTwitch();
                    this.mob.playDisguiseMimicSound();
                    this.nextEyeContactDelay = Math.max(this.nextEyeContactDelay, 40);
                }
                if (ticks >= SkinwalkerEntity.REVEAL_STARE_TICKS) {
                    this.mob.reveal(staringPlayer);
                    return;
                }
            } else if (this.mob.getStareTicks() > 0) {
                this.mob.setStareTicks(Math.max(0, this.mob.getStareTicks() - 2));
            }

            if (--this.nextEyeContactDelay <= 0) {
                this.mob.triggerDisguiseTwitch();
                this.mob.playDisguiseMimicSound();
                this.nextEyeContactDelay = pickEyeContactDelay();
            }
            return;
        }

        if (this.mob.getStareTicks() > 0) {
            this.mob.setStareTicks(Math.max(0, this.mob.getStareTicks() - 2));
        }

        // 2.1 Stealth stalking outside player FOV (12 - 36 blocks, dot < 0.35 -> stop at 10 - 14)
        boolean shouldStalk = false;
        if (closest != null) {
            double closestDist = Math.sqrt(closestSqr);
            double closestDot = computeViewDot(closest);
            if (closestDot < STALK_OUT_OF_FOV_DOT && closestDist <= STALK_MAX_RANGE) {
                if (!this.isStalking && closestDist >= STALK_MIN_RANGE) {
                    this.isStalking = true;
                    this.stalkStopDist = pickStalkStopDist();
                    this.stalkRepathDelay = 0;
                }
                if (this.isStalking && closestDist > this.stalkStopDist) {
                    shouldStalk = true;
                }
            }
        }

        if (shouldStalk && closest != null) {
            if (--this.stalkRepathDelay <= 0 || this.mob.getNavigation().isDone()) {
                this.stalkRepathDelay = 10;
                this.mob.getNavigation().moveTo(closest, STALK_SPEED);
            }
        } else {
            this.isStalking = false;
            this.mob.getNavigation().stop();
        }

        if (closest != null && closestSqr <= STARE_RANGE * STARE_RANGE) {
            this.mob.getLookControl().setLookAt(closest.getX(), closest.getEyeY(), closest.getZ(), 40.0F, 40.0F);
        }

        // Occasional unnatural neck snap with click while idling/stalking
        if (--this.nextTwitchDelay <= 0) {
            this.mob.triggerDisguiseTwitch();
            this.nextTwitchDelay = 50 + this.mob.getRandom().nextInt(80);
        }

        // Periodically emit a broken/warped animal call betraying its inhuman nature
        if (--this.nextMimicDelay <= 0) {
            this.mob.playDisguiseMimicSound();
            this.mob.triggerDisguiseTwitch();
            this.nextMimicDelay = 90 + this.mob.getRandom().nextInt(110);
        }
    }

    private double pickStalkStopDist() {
        return STALK_STOP_MIN + this.mob.getRandom().nextDouble() * (STALK_STOP_MAX - STALK_STOP_MIN);
    }

    private int pickEyeContactDelay() {
        return 40 + this.mob.getRandom().nextInt(41); // 40..80 ticks inclusive
    }

    private double computeViewDot(Player player) {
        Vec3 lookVec = player.getViewVector(1.0F).normalize();
        Vec3 targetCenter = new Vec3(this.mob.getX(), this.mob.getEyeY(), this.mob.getZ());
        Vec3 toMob = targetCenter.subtract(player.getEyePosition()).normalize();
        return lookVec.dot(toMob);
    }
}
