package com.futureold.entity.ai;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.futureold.compat.Height;

/** Ground navigation: walking paths to the target's surface. */
public class GroundPathNavigation extends PathNavigation {

    private boolean avoidSun;
    private boolean canPathToTargetsBelowSurface;

    public GroundPathNavigation(MobAi ai) {
        this(ai, new WalkNodeEvaluator());
    }

    /** A mob's own walker (createPathFinder of 26.3's: the creaking's HomeNodeEvaluator). */
    protected GroundPathNavigation(MobAi ai, WalkNodeEvaluator nodeEvaluator) {
        super(ai, nodeEvaluator);
    }

    @Override
    protected boolean canUpdatePath() {
        return this.mob.onGround || this.mob.isInWater()
            || this.mob.handleLavaMovement()
            || this.mob.ridingEntity != null;
    }

    @Override
    protected Vec3 getTempMobPos() {
        return Vec3.createVectorHelper(this.mob.posX, getSurfaceY(), this.mob.posZ);
    }

    /** Only into loaded chunks; to the surface there unless the mob may path below it. */
    @Override
    public Path createPath(int x, int y, int z, int reachRange) {
        if (!this.level.getChunkProvider()
            .chunkExists(x >> 4, z >> 4)) {
            return null;
        }
        if (!this.canPathToTargetsBelowSurface) {
            int[] pos = findSurfacePosition(x, y, z);
            x = pos[0];
            y = pos[1];
            z = pos[2];
        }
        return super.createPath(x, y, z, reachRange);
    }

    private int[] findSurfacePosition(int x, int y, int z) {
        if (this.level.isAirBlock(x, y, z)) {
            int floor = Height.scanFloor(this.level, y);
            int column = y - 1;
            while (column >= floor && this.level.isAirBlock(x, column, z)) {
                column--;
            }
            if (column >= floor) {
                return new int[] { x, column + 1, z };
            }
            int ceiling = Height.scanCeiling(this.level, y);
            column = y + 1;
            while (column <= ceiling && this.level.isAirBlock(x, column, z)) {
                column++;
            }
            y = column;
        }
        if (!RandomPos.isSolid(this.level, x, y, z)) {
            return new int[] { x, y, z };
        }
        int ceiling = Height.scanCeiling(this.level, y);
        int column = y + 1;
        while (column <= ceiling && RandomPos.isSolid(this.level, x, column, z)) {
            column++;
        }
        return new int[] { x, column, z };
    }

    @Override
    public Path createPath(Entity target, int reachRange) {
        return createPath(
            MathHelper.floor_double(target.posX),
            MathHelper.floor_double(target.posY),
            MathHelper.floor_double(target.posZ),
            reachRange);
    }

    private int getSurfaceY() {
        if (this.mob.isInWater() && canFloat()) {
            int x = MathHelper.floor_double(this.mob.posX);
            int z = MathHelper.floor_double(this.mob.posZ);
            int surface = MathHelper.floor_double(this.mob.posY);
            int steps = 0;
            while (RandomPos.isWater(this.level, x, surface, z)) {
                surface++;
                if (++steps > 16) {
                    return MathHelper.floor_double(this.mob.posY);
                }
            }
            return surface;
        }
        return MathHelper.floor_double(this.mob.posY + 0.5D);
    }

    /** A mob avoiding the sun, out of it, cuts its path where the sky shows. */
    @Override
    protected void trimPath() {
        super.trimPath();
        if (this.avoidSun) {
            if (this.level.canBlockSeeTheSky(
                MathHelper.floor_double(this.mob.posX),
                MathHelper.floor_double(this.mob.posY + 0.5D),
                MathHelper.floor_double(this.mob.posZ))) {
                return;
            }
            for (int i = 0; i < this.path.getNodeCount(); i++) {
                Node node = this.path.getNode(i);
                if (this.level.canBlockSeeTheSky(node.x, node.y, node.z)) {
                    this.path.truncateNodes(i);
                    return;
                }
            }
        }
    }

    public void setAvoidSun(boolean avoidSun) {
        this.avoidSun = avoidSun;
    }

    public void setCanWalkOverFences(boolean canWalkOverFences) {
        this.nodeEvaluator.canWalkOverFences = canWalkOverFences;
    }

    public void setCanPathToTargetsBelowSurface(boolean canPathToTargetsBelowSurface) {
        this.canPathToTargetsBelowSurface = canPathToTargetsBelowSurface;
    }
}
