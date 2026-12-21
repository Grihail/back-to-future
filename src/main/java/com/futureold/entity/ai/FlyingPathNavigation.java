package com.futureold.entity.ai;

import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Flying navigation: follows a path, cutting corners where it can see the next node. */
public class FlyingPathNavigation extends PathNavigation {

    public FlyingPathNavigation(MobAi ai) {
        super(ai, new FlyNodeEvaluator());
    }

    @Override
    protected boolean canMoveDirectly(Vec3 start, Vec3 stop) {
        return isClearForMovementBetween(start, stop, true);
    }

    /** Not while riding, unless it floats in a liquid. */
    @Override
    protected boolean canUpdatePath() {
        return canFloat() && (this.mob.isInWater() || this.mob.handleLavaMovement()) || this.mob.ridingEntity == null;
    }

    @Override
    protected Vec3 getTempMobPos() {
        return Vec3.createVectorHelper(this.mob.posX, this.mob.posY, this.mob.posZ);
    }

    @Override
    public void tick() {
        this.tick++;
        if (this.hasDelayedRecomputation) {
            recomputePath();
        }
        if (!isDone()) {
            if (canUpdatePath()) {
                followThePath();
            } else if (this.path != null && !this.path.isDone()) {
                Vec3 pos = this.path.getNextEntityPos(this.mob);
                if (MathHelper.floor_double(this.mob.posX) == MathHelper.floor_double(pos.xCoord)
                    && MathHelper.floor_double(this.mob.posY) == MathHelper.floor_double(pos.yCoord)
                    && MathHelper.floor_double(this.mob.posZ) == MathHelper.floor_double(pos.zCoord)) {
                    this.path.advance();
                }
            }
            if (!isDone()) {
                Vec3 target = this.path.getNextEntityPos(this.mob);
                this.ai.moveControl.setWantedPosition(target.xCoord, target.yCoord, target.zCoord, this.speedModifier);
            }
        }
    }

    /** A block the mob can stand on (mobs say otherwise). */
    @Override
    public boolean isStableDestination(int x, int y, int z) {
        return World.doesBlockHaveSolidTopSurface(this.level, x, y, z);
    }
}
