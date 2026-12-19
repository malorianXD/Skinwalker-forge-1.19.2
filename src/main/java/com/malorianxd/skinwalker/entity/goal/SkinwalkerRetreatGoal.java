package com.malorianxd.skinwalker.entity.goal;

import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Anti-camping retreat goal:
 * After killing a player, the Skinwalker abandons the death site and sprints on all fours
 * away from players into deep forest cover before dissolving into fog (discard()) at 600 ticks.
 */
public class SkinwalkerRetreatGoal extends Goal {
    private final SkinwalkerEntity mob;
    private int repathTicks = 0;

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
        this.mob.setTarget(null);
        this.mob.setQuadruped(true);
    }

    @Override
    public void tick() {
        this.mob.setTarget(null);
        this.mob.setQuadruped(true);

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
        double nx;
        double nz;
        if (horiz < 0.1D) {
            double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0D;
            nx = Math.cos(angle);
            nz = Math.sin(angle);
        } else {
            nx = dir.x / horiz;
            nz = dir.z / horiz;
        }

        // Slight organic veer so it weaves into trees instead of a robotic straight line
        double veer = (this.mob.getRandom().nextDouble() - 0.5D) * 0.65D;
        double vx = nx * Math.cos(veer) - nz * Math.sin(veer);
        double vz = nx * Math.sin(veer) + nz * Math.cos(veer);

        int tx = (int) Math.floor(this.mob.getX() + vx * 18.0D);
        int tz = (int) Math.floor(this.mob.getZ() + vz * 18.0D);
        int ty = this.mob.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
        BlockPos dest = new BlockPos(tx, ty, tz);
        this.mob.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, 1.32D);
    }
}
