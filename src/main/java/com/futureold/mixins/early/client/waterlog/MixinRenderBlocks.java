package com.futureold.mixins.early.client.waterlog;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.waterlog.client.ClientIndex;
import com.futureold.waterlog.client.FluidView;
import com.futureold.waterlog.FluidKeys;

/** Fluids render against FluidView so waterlogged cells look like sources. */
@Mixin(RenderBlocks.class)
public abstract class MixinRenderBlocks {

    @Shadow
    public IBlockAccess blockAccess;

    @Unique
    private FluidView futureold$wlView;

    @Inject(method = "renderBlockByRenderType", at = @At("HEAD"), require = 1)
    private void futureold$wlWrapAccess(Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        IBlockAccess access = this.blockAccess;
        if (access == null || access instanceof FluidView || !FluidKeys.isFluidBlock(block) || ClientIndex.isEmpty()) {
            return;
        }
        if (this.futureold$wlView == null) {
            this.futureold$wlView = new FluidView();
        }
        this.blockAccess = this.futureold$wlView.wrap(access);
    }

    @Inject(method = "renderBlockByRenderType", at = @At("RETURN"), require = 1)
    private void futureold$wlUnwrapAccess(Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (this.blockAccess instanceof FluidView && this.blockAccess == this.futureold$wlView) {
            this.blockAccess = this.futureold$wlView.delegate();
        }
    }
}
