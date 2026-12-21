package com.futureold.entity.ai;

import net.minecraft.util.Vec3;

/** Path navigation for swimmers: water paths only, straight where clear. */
public class WaterBoundPathNavigation extends PathNavigation {

    public WaterBoundPathNavigation(MobAi ai) {
        super(ai, new SwimNodeEvaluator(false));
        this.nodeEvaluator.canPassDoors = false;
    }

    @Override
    protected boolean canUpdatePath() {
        return this.mob.isInWater() || this.mob.handleLavaMovement();
    }

    @Override
    protected Vec3 getTempMobPos() {
        return Vec3
            .createVectorHelper(this.mob.posX, this.mob.boundingBox.minY + this.mob.height * 0.5D, this.mob.posZ);
    }

    @Override
    protected double getGroundY(Vec3 target) {
        return target.yCoord;
    }

    @Override
    protected boolean canMoveDirectly(Vec3 start, Vec3 stop) {
        return isClearForMovementBetween(start, stop, false);
    }

    @Override
    public boolean isStableDestination(int x, int y, int z) {
        net.minecraft.block.Block b = this.level.getBlock(x, y, z);
        return !(b.isOpaqueCube() && b.renderAsNormalBlock());
    }

    @Override
    public void setCanFloat(boolean canFloat) {}

    @Override
    public float getMaxVerticalDistanceToWaypoint() {
        return 0.5F;
    }
}
