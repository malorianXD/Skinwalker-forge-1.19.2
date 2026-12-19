package com.malorianxd.skinwalker.entity.goal;

import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Dual-mode retreat goal:
 * 1) Post-kill anti-camping retreat (600 ticks): sprints away on all fours from the death site
 *    until dissolving into smoke via discard().
 * 2) Stealth retreat (after 260 ticks unreachable/lost target): picks cover 24-36 blocks away
 *    outside player view/LOS, sprints at 0.38D on all fours, then approaches the nearest herd
 *    within 28 blocks (6-10 blocks away) and calls reDisguise().
 */
public class SkinwalkerRetreatGoal extends Goal {
    private static final double MIN_COVER_DIST = 24.0D;
    private static final double MAX_COVER_DIST = 36.0D;
    private static final double VIEW_CONE_DOT = 0.35D;

    private final SkinwalkerEntity mob;
    private int repathTicks = 0;
    private BlockPos coverTarget = null;
    private Animal herdTarget = null;
    private boolean approachingHerd = false;

    public SkinwalkerRetreatGoal(SkinwalkerEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.mob.isRetreating();
    }

    @Override
    public boolean canContinueToUse() {
        return this.mob.isRetreating();
    }

    @Override
    public void start() {
        this.repathTicks = 0;
        this.coverTarget = null;
        this.herdTarget = null;
        this.approachingHerd = false;
        this.mob.setTarget(null);
        this.mob.setQuadruped(true);
    }

    @Override
    public void tick() {
        this.mob.setTarget(null);
        this.mob.setQuadruped(true);

        if (this.mob.isStealthRetreat()) {
            tickStealthRetreat();
        } else {
            tickPostKillRetreat();
        }
    }

    private void tickPostKillRetreat() {
        if (--this.repathTicks > 0) {
            return;
        }
        this.repathTicks = 20;

        Vec3 awayFrom = this.mob.getRetreatOrigin();
        Player nearest = this.mob.level.getNearestPlayer(this.mob, 48.0D);
        if (nearest != null) {
            awayFrom = nearest.position();
        }
        if (awayFrom == null) {
            double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0D;
            awayFrom = this.mob.position().add(-Math.cos(angle) * 16.0D, 0.0D, -Math.sin(angle) * 16.0D);
        }

        Vec3 dir = this.mob.position().subtract(awayFrom);
        double horiz = Math.hypot(dir.x, dir.z);
        double nx = horiz < 0.1D ? Math.cos(this.mob.getRandom().nextDouble() * Math.PI * 2.0D) : dir.x / horiz;
        double nz = horiz < 0.1D ? Math.sin(this.mob.getRandom().nextDouble() * Math.PI * 2.0D) : dir.z / horiz;
        double veer = (this.mob.getRandom().nextDouble() - 0.5D) * 0.65D;
        double vx = nx * Math.cos(veer) - nz * Math.sin(veer);
        double vz = nx * Math.sin(veer) + nz * Math.cos(veer);

        int tx = (int) Math.floor(this.mob.getX() + vx * 18.0D);
        int tz = (int) Math.floor(this.mob.getZ() + vz * 18.0D);
        int ty = this.mob.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
        this.mob.getNavigation().moveTo(tx + 0.5D, ty, tz + 0.5D, 1.0D);
    }

    private void tickStealthRetreat() {
        List<Player> players = this.mob.level.getEntitiesOfClass(
                Player.class,
                this.mob.getBoundingBox().inflate(48.0D),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
        );

        boolean hiddenFromAll = true;
        boolean inMeleeDanger = false;
        for (Player player : players) {
            double dSqr = this.mob.distanceToSqr(player);
            if (dSqr < 36.0D) {
                inMeleeDanger = true;
            }
            if (!isHiddenFromPlayer(player, this.mob.position().add(0.0D, 1.2D, 0.0D))) {
                hiddenFromAll = false;
            }
        }

        boolean timedOut = this.mob.getStealthEscapeTicks() >= SkinwalkerEntity.STEALTH_RETREAT_MAX_TICKS && !inMeleeDanger;

        // Stage B: once hidden (or 8s escaped), approach the nearest herd within 28 blocks to copy its form!
        if (this.approachingHerd || (hiddenFromAll && this.mob.getStealthEscapeTicks() >= 40) || timedOut) {
            this.approachingHerd = true;
            if (this.herdTarget == null || !this.herdTarget.isAlive()) {
                this.herdTarget = this.mob.findNearestMimicAnimal(SkinwalkerEntity.MIMIC_SCAN_RADIUS);
            }

            if (this.herdTarget == null) {
                // No animals nearby -> biome fallback disguise immediately
                this.mob.reDisguise(null);
                return;
            }

            double distSqr = this.mob.distanceToSqr(this.herdTarget);
            if (distSqr <= 100.0D || this.mob.getStealthEscapeTicks() >= SkinwalkerEntity.STEALTH_RETREAT_MAX_TICKS + 80) {
                // Close enough to the herd (<= 10 blocks) -> copy species & wool color!
                this.mob.reDisguise(this.herdTarget);
                return;
            }

            if (--this.repathTicks <= 0) {
                this.repathTicks = 12;
                this.mob.getNavigation().moveTo(this.herdTarget, 1.0D);
            }
            return;
        }

        // Stage A: sprint to a hidden cover spot 24-36 blocks away outside player LOS/view cone
        if (this.coverTarget == null || --this.repathTicks <= 0) {
            this.repathTicks = 25;
            if (this.coverTarget == null || this.mob.blockPosition().distSqr(this.coverTarget) < 16.0D) {
                this.coverTarget = findHiddenCoverPos(players);
            }
            if (this.coverTarget != null) {
                this.mob.getNavigation().moveTo(
                        this.coverTarget.getX() + 0.5D,
                        this.coverTarget.getY(),
                        this.coverTarget.getZ() + 0.5D,
                        1.0D
                );
            }
        }
    }

    private BlockPos findHiddenCoverPos(List<Player> players) {
        for (int i = 0; i < 16; i++) {
            double dist = MIN_COVER_DIST + this.mob.getRandom().nextDouble() * (MAX_COVER_DIST - MIN_COVER_DIST);
            double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0D;
            int tx = (int) Math.floor(this.mob.getX() + Math.cos(angle) * dist);
            int tz = (int) Math.floor(this.mob.getZ() + Math.sin(angle) * dist);
            int ty = this.mob.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            BlockPos pos = new BlockPos(tx, ty, tz);
            Vec3 center = new Vec3(tx + 0.5D, ty + 1.2D, tz + 0.5D);

            boolean valid = true;
            for (Player player : players) {
                if (player.distanceToSqr(center) < 256.0D || !isHiddenFromPlayer(player, center)) {
                    valid = false;
                    break;
                }
            }
            if (valid) {
                return pos;
            }
        }
        // Fallback: straight away from nearest player by 28 blocks
        double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0D;
        if (!players.isEmpty()) {
            Vec3 away = this.mob.position().subtract(players.get(0).position());
            angle = Math.atan2(away.z, away.x);
        }
        int tx = (int) Math.floor(this.mob.getX() + Math.cos(angle) * 28.0D);
        int tz = (int) Math.floor(this.mob.getZ() + Math.sin(angle) * 28.0D);
        int ty = this.mob.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
        return new BlockPos(tx, ty, tz);
    }

    private boolean isHiddenFromPlayer(Player player, Vec3 point) {
        Vec3 eye = player.getEyePosition();
        Vec3 toPoint = point.subtract(eye).normalize();
        double dot = player.getViewVector(1.0F).normalize().dot(toPoint);
        if (dot < VIEW_CONE_DOT) {
            return true;
        }
        HitResult hit = this.mob.level.clip(new ClipContext(eye, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return hit.getType() != HitResult.Type.MISS;
    }
}
