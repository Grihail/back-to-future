package com.futureold.entity.ai;

import net.minecraft.util.Vec3;

/** Path navigation over land and through water. */
public class AmphibiousPathNavigation extends PathNavigation {

    public AmphibiousPathNavigation(MobAi ai) {
        this(ai, new AmphibiousNodeEvaluator(false));
    }

    protected AmphibiousPathNavigation(MobAi ai, AmphibiousNodeEvaluator nodeEvaluator) {
        super(ai, nodeEvaluator);
    }

    @Override
    protected boolean canUpdatePath() {
        return true;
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
        return (this.mob.isInWater() || this.mob.handleLavaMovement()) && isClearForMovementBetween(start, stop, false);
    }

    @Override
    public boolean isStableDestination(int x, int y, int z) {
        return !this.level.isAirBlock(x, y - 1, z);
    }

    @Override
    public void setCanFloat(boolean canFloat) {}
}
