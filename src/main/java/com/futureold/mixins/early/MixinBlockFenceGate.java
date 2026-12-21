package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fence gates need no block below and open or close only when their power changes. */
@Mixin(BlockFenceGate.class)
public abstract class MixinBlockFenceGate {

    @Inject(method = "canPlaceBlockAt", at = @At("HEAD"), cancellable = true)
    private void futureold$anywhere(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(
            world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z));
    }

    /** 26.3's FenceGateBlock.neighborChanged. */
    @Inject(method = "onNeighborBlockChange", at = @At("HEAD"), cancellable = true)
    private void futureold$powered(World world, int x, int y, int z, Block neighbor, CallbackInfo ci) {
        ci.cancel();
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        if (((meta & 8) != 0) == powered) {
            return;
        }
        int now = powered ? meta | 8 | 4 : meta & ~8 & ~4;
        world.setBlockMetadataWithNotify(x, y, z, now, 2);
        if (BlockFenceGate.isFenceGateOpen(meta) != powered) {
            world.playAuxSFXAtEntity((EntityPlayer) null, 1003, x, y, z, 0);
        }
    }
}
