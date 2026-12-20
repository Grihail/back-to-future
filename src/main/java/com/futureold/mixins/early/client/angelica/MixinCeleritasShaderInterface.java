package com.futureold.mixins.early.client.angelica;

import org.embeddedt.embeddium.impl.gl.shader.ShaderBindingContext;
import org.embeddedt.embeddium.impl.gl.shader.uniform.GlUniformFloat;
import org.embeddedt.embeddium.impl.gl.shader.uniform.GlUniformFloat4v;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderEnvironment;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderOptions;
import org.embeddedt.embeddium.impl.render.chunk.shader.DefaultChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ChunkFade;
import com.futureold.client.WorldFog;

/**
 * The uniforms of the mod's patch of Angelica's terrain shader (compat/angelica/CeleritasShaders), set with the
 * program's state: the fade time, and 26.3's fog when it is the world's (client/WorldFog).
 */
@Pseudo
@Mixin(value = DefaultChunkShaderInterface.class, remap = false)
public abstract class MixinCeleritasShaderInterface {

    @Unique
    private GlUniformFloat futureold$fadeMs;
    @Unique
    private GlUniformFloat futureold$atmos;
    @Unique
    private GlUniformFloat4v futureold$fog;
    @Unique
    private final float[] futureold$fogValues = new float[4];

    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$bind(ShaderBindingContext context, ChunkShaderOptions options,
        ChunkShaderEnvironment environment, CallbackInfo ci) {
        this.futureold$fadeMs = context.bindUniformIfPresent("futureold_FadeMs", GlUniformFloat::new);
        this.futureold$atmos = context.bindUniformIfPresent("futureold_Atmos", GlUniformFloat::new);
        this.futureold$fog = context.bindUniformIfPresent("futureold_Fog", GlUniformFloat4v::new);
    }

    @Inject(method = "setupState", at = @At("RETURN"))
    private void futureold$set(TerrainRenderPass pass, CallbackInfo ci) {
        if (this.futureold$fadeMs != null) {
            this.futureold$fadeMs.setFloat(ChunkFade.fadeMs());
        }
        if (this.futureold$atmos != null) {
            this.futureold$atmos.setFloat(WorldFog.atmospheric ? 1.0F : 0.0F);
        }
        WorldFog.noteDrawn();
        if (this.futureold$fog != null) {
            this.futureold$fogValues[0] = WorldFog.envStart;
            this.futureold$fogValues[1] = WorldFog.envEnd;
            this.futureold$fogValues[2] = WorldFog.renderStart;
            this.futureold$fogValues[3] = WorldFog.renderEnd;
            this.futureold$fog.set(this.futureold$fogValues);
        }
    }
}
