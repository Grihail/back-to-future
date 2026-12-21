package com.futureold.mixins.early;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityPiston;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.BlockObserver;
import com.futureold.block.BlockSticky;

/** Moving slime bounces entities, moving honey carries them, and a landed observer fires. */
@Mixin(TileEntityPiston.class)
public abstract class MixinTileEntityPiston extends TileEntity {

    @Shadow
    private Block storedBlock;
    @Shadow
    private int storedMetadata;
    @Shadow
    private int storedOrientation;
    @Shadow
    private boolean extending;
    @Shadow
    private float progress;

    @Unique
    private boolean futureold$landed;

    /** Once the moved block is set down (the tile is gone): the observer's signal. */
    @Inject(method = { "updateEntity", "clearPistonTileEntity" }, at = @At("RETURN"))
    private void futureold$land(CallbackInfo ci) {
        if (this.futureold$landed || !isInvalid() || this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        this.futureold$landed = true;
        if (this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord) == this.storedBlock) {
            BlockObserver.landed(this.worldObj, this.xCoord, this.yCoord, this.zCoord, this.storedMetadata);
        }
    }

    @Inject(method = "updateEntity", at = @At("HEAD"))
    private void futureold$sticky(CallbackInfo ci) {
        if (!(this.storedBlock instanceof BlockSticky) || this.progress >= 1.0F || this.worldObj == null) {
            return;
        }
        float next = Math.min(1.0F, this.progress + 0.5F);
        double delta = next - this.progress;
        int f = this.storedOrientation;
        // Where the block is drawn now (vanilla's offsets), and the way it moves
        double off = this.extending ? this.progress - 1.0F : 1.0F - this.progress;
        int way = this.extending ? f : f ^ 1;
        double ox = Facing.offsetsXForSide[f] * off;
        double oy = Facing.offsetsYForSide[f] * off;
        double oz = Facing.offsetsZForSide[f] * off;
        double mx = Facing.offsetsXForSide[way];
        double my = Facing.offsetsYForSide[way];
        double mz = Facing.offsetsZForSide[way];
        double x = this.xCoord + ox;
        double y = this.yCoord + oy;
        double z = this.zCoord + oz;
        if (((BlockSticky) this.storedBlock).isHoney()) {
            if (my == 0) {
                AxisAlignedBB top = AxisAlignedBB
                    .getBoundingBox(x, y + 15.0D / 16, z, x + 1, y + 1.5000010000000001D, z + 1);
                for (Object o : (List<?>) this.worldObj.getEntitiesWithinAABBExcludingEntity(null, top)) {
                    Entity e = (Entity) o;
                    if (e.onGround && e.posX >= top.minX
                        && e.posX <= top.maxX
                        && e.posZ >= top.minZ
                        && e.posZ <= top.maxZ) {
                        e.moveEntity(delta * mx, 0.0D, delta * mz);
                    }
                }
            }
            return;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1)
            .addCoord(delta * mx, delta * my, delta * mz);
        for (Object o : (List<?>) this.worldObj.getEntitiesWithinAABBExcludingEntity(null, box)) {
            Entity e = (Entity) o;
            if (mx != 0) {
                e.motionX = mx;
            } else if (my != 0) {
                e.motionY = my;
            } else {
                e.motionZ = mz;
            }
        }
    }
}
