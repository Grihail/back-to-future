package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Pistons;

/** Pistons push and pull as in 26.3, with slime and honey dragging their neighbors. */
@Mixin(BlockPistonBase.class)
public abstract class MixinBlockPistonBase {

    @Shadow
    @Final
    private boolean isSticky;

    @Shadow
    private boolean isIndirectlyPowered(World world, int x, int y, int z, int side) {
        return false;
    }

    @Inject(method = "canExtend", at = @At("HEAD"), cancellable = true)
    private static void futureold$canExtend(World world, int x, int y, int z, int side,
        CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(Pistons.canExtend(world, x, y, z, side));
    }

    @Inject(method = "tryExtend", at = @At("HEAD"), cancellable = true)
    private void futureold$extend(World world, int x, int y, int z, int side, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(Pistons.extend(world, x, y, z, side, this.isSticky));
    }

    /** The retraction (event 1), vanilla's checks first: still powered on the server, it stays out. */
    @Inject(method = "onBlockEventReceived", at = @At("HEAD"), cancellable = true)
    private void futureold$retract(World world, int x, int y, int z, int event, int side,
        CallbackInfoReturnable<Boolean> cir) {
        if (event != 1) {
            return;
        }
        if (!world.isRemote && isIndirectlyPowered(world, x, y, z, side)) {
            world.setBlockMetadataWithNotify(x, y, z, side | 8, 2);
            cir.setReturnValue(false);
            return;
        }
        Pistons.retract(world, x, y, z, side, (Block) (Object) this, this.isSticky);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            "tile.piston.in",
            0.5F,
            world.rand.nextFloat() * 0.15F + 0.6F);
        cir.setReturnValue(true);
    }
}
