package com.futureold.mixins.early.client.angelica;

import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.embeddedt.embeddium.impl.render.shader.ShaderLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.angelica.CeleritasShaders;

/** Turns on Celeritas's chunk fade for every pass with the mod's span. */
@Pseudo
@Mixin(value = TerrainRenderPass.class, remap = false)
public abstract class MixinCeleritasTerrainRenderPass {

    @Inject(method = "chunkFadeInDurationMs", at = @At("HEAD"), cancellable = true, require = 0)
    private void futureold$fadeSpan(CallbackInfoReturnable<Integer> cir) {
        if (!ShaderLoader.useLegacyGlsl()) {
            cir.setReturnValue(CeleritasShaders.FADE_SPAN_MS);
        }
    }
}
