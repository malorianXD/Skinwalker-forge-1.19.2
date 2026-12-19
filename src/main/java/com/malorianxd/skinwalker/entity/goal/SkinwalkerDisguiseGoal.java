package com.malorianxd.skinwalker.entity.goal;

import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Uncanny disguised animal behavior:
 * - Stands unnaturally still (does not graze, does not flee predators).
 * - Tracks the nearest player with an unblinking stare.
 * - Occasionally snaps/twitches its head with a subtle neck-crack sound.
 * - Calls reveal() if a survival/adventure player enters 8 blocks OR stares directly at it for > 3 seconds.
 */
public class SkinwalkerDisguiseGoal extends Goal {
    private static final double STARE_RANGE = 28.0D;
    private static final double STARE_DOT_THRESHOLD = 0.945D;

    private final SkinwalkerEntity mob;
    private int nextTwitchDelay = 55;

    public SkinwalkerDisguiseGoal(SkinwalkerEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.mob.isDisguised();
    }

    @Override
    public boolean canContinueToUse() {
        return this.mob.isDisguised();
    }

    @Override
    public void start() {
        this.mob.getNavigation().stop();
        this.mob.setTarget(null);
        this.nextTwitchDelay = 40 + this.mob.getRandom().nextInt(60);
    }

    @Override
    public void tick() {
        this.mob.getNavigation().stop();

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

            if (!player.isCreative()) {
                // Proximity trigger (< 8.0 blocks)
                if (dSqr < SkinwalkerEntity.REVEAL_PROXIMITY_SQR) {
                    this.mob.reveal(player);
                    return;
                }

                // Direct gaze trigger (> 3 seconds staring straight at it)
                if (isPlayerStaringAtMob(player)) {
                    anyoneStaring = true;
                    staringPlayer = player;
                }
            }
        }

        if (closest != null) {
            this.mob.getLookControl().setLookAt(closest, 16.0F, 18.0F);
        }

        if (anyoneStaring) {
            int ticks = this.mob.getStareTicks() + 1;
            this.mob.setStareTicks(ticks);
            // Twitch nervously if stared at halfway through
            if (ticks == 30) {
                this.mob.triggerDisguiseTwitch();
            }
            if (ticks >= SkinwalkerEntity.REVEAL_STARE_TICKS) {
                this.mob.reveal(staringPlayer);
                return;
            }
        } else if (this.mob.getStareTicks() > 0) {
            this.mob.setStareTicks(Math.max(0, this.mob.getStareTicks() - 2));
        }

        // Occasional unnatural head twitch even while unprovoked
        if (--this.nextTwitchDelay <= 0) {
            this.mob.triggerDisguiseTwitch();
            this.nextTwitchDelay = 55 + this.mob.getRandom().nextInt(95);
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
