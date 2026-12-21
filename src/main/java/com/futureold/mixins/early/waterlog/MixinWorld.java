package com.futureold.mixins.early.waterlog;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import com.futureold.waterlog.BlockHooks;
import com.futureold.waterlog.LiquidHooks;

/** Keeps the waterlog state in sync with block changes and wakes waterlogged blocks on neighbor changes. */
@Mixin(World.class)
public abstract class MixinWorld {

    @Shadow
    public boolean isRemote;

    @Shadow
    public abstract boolean setBlock(int x, int y, int z, Block block, int meta, int flags);

    @Inject(method = "setBlock(IIILnet/minecraft/block/Block;II)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void futureold$wlBeforeSetBlock(int x, int y, int z, Block block, int meta, int flags,
        CallbackInfoReturnable<Boolean> cir, @Share("futureold$wlKey") LocalIntRef key) {
        int result = BlockHooks.beforeSetBlock((World) (Object) this, x, y, z, block, meta);
        if (result != BlockHooks.KEEP && (result & BlockHooks.REPLACE) != 0) {
            key.set(BlockHooks.KEEP);
            Block source = BlockHooks.replacement(result);
            if (source != null) {
                cir.setReturnValue(this.setBlock(x, y, z, source, 0, flags));
            }
            return;
        }
        key.set(result);
    }

    @Inject(method = "setBlock(IIILnet/minecraft/block/Block;II)Z", at = @At("RETURN"), require = 1)
    private void futureold$wlAfterSetBlock(int x, int y, int z, Block block, int meta, int flags,
        CallbackInfoReturnable<Boolean> cir, @Share("futureold$wlKey") LocalIntRef key) {
        if (key.get() != BlockHooks.KEEP) {
            BlockHooks.afterSetBlock((World) (Object) this, x, y, z, block, key.get(), cir.getReturnValueZ());
        }
    }

    @Inject(method = "notifyBlockOfNeighborChange", at = @At("HEAD"), require = 1)
    private void futureold$wlNeighborChange(int x, int y, int z, Block neighbor, CallbackInfo ci) {
        if (!this.isRemote) {
            BlockHooks.onNeighborChange((World) (Object) this, x, y, z);
        }
    }

    /** Waterlogged cells count as liquid, so swimmers aren't thrown up next to them. */
    @Inject(method = "isAnyLiquid", at = @At("RETURN"), cancellable = true, require = 1)
    private void futureold$wlAnyLiquid(AxisAlignedBB box, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && LiquidHooks.boxTouchesWaterlogged((World) (Object) this, box)) {
            cir.setReturnValue(true);
        }
    }
}
