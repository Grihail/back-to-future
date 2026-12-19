package com.futureold.mixins.early.client.angelica;

import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.embeddedt.embeddium.impl.render.shader.ShaderLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.angelica.CeleritasShaders;

/**
 * Celeritas's chunk fade from Angelica 2.2.56: on (USE_CHUNK_FADE_IN, the sections' progress in celeritas_ChunkFade)
 * when a pass's chunkFadeInDurationMs is above 0, which Angelica's passes never are. Every pass gets
 * {@link CeleritasShaders#FADE_SPAN_MS}, and the mod's patch of the vertex shader turns the progress into 26.3's fade
 * of client/ChunkFade's time. Not on old GL (GLSL 1.20): there the fade stays off, as CeleritasShaders does with the
 * older text. Angelica 2.2.35 has no such method: nothing to do.
 */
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
