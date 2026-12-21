package com.futureold.mixins.early.client.waterlog;

import net.minecraft.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.waterlog.client.ClientIndex;

/** Draws waterlogged fluid in Beddium's chunk meshing. */
@Pseudo
@Mixin(targets = "com.ventooth.beddium.api.task.SimpleChunkBuilderMeshingTask", remap = false)
public abstract class MixinBeddiumWaterlog {

    @Inject(method = "getFluidBlock", at = @At("RETURN"), cancellable = true, require = 1)
    private void futureold$wlFluidBlock(int x, int y, int z, CallbackInfoReturnable<Block> cir) {
        if (cir.getReturnValue() == null) {
            Block fluid = ClientIndex.fluidBlockAt(x, y, z);
            if (fluid != null) {
                cir.setReturnValue(fluid);
            }
        }
    }
}
