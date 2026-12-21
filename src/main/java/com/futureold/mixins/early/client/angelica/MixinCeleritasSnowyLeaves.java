package com.futureold.mixins.early.client.angelica;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.SnowyLeaves;
import com.gtnewhorizons.angelica.rendering.celeritas.BiomeVertexBlender;

/** Snowy leaves under Angelica: blends each vertex's foliage color toward white by the frost. */
@Pseudo
@Mixin(value = BiomeVertexBlender.class, remap = false)
public abstract class MixinCeleritasSnowyLeaves {

    @Shadow
    private int blockX;
    @Shadow
    private int blockY;
    @Shadow
    private int blockZ;

    @Inject(method = "sampleVertex", at = @At("RETURN"), cancellable = true, require = 0)
    private void futureold$snowyLeaves(double x, double y, double z, CallbackInfoReturnable<Integer> cir) {
        int frost = SnowyLeaves.renderingFrost(this.blockX, this.blockY, this.blockZ);
        if (frost > 0) {
            int c = cir.getReturnValueI();
            cir.setReturnValue(
                SnowyLeaves.renderingBright(this.blockX, this.blockY, this.blockZ) ? SnowyLeaves.blendBright(c, frost)
                    : SnowyLeaves.blend(c, frost));
        }
    }
}
