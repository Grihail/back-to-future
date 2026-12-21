package com.futureold.mixins.early.client.angelica;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.WorldFog;
import com.futureold.compat.angelica.FfpFog;
import com.gtnewhorizons.angelica.glsm.GLContextState;
import com.gtnewhorizons.angelica.glsm.ffp.FFPUniformBlock;
import com.gtnewhorizons.angelica.glsm.ffp.Uniforms;
import com.gtnewhorizons.angelica.glsm.states.FogState;

/** Passes 26.3's two fogs to Angelica's emulated pipeline uniforms. */
@Pseudo
@Mixin(value = Uniforms.class, remap = false)
public abstract class MixinAngelicaFfpFog {

    @Shadow
    private int fragmentGen;

    @Shadow
    private void putFloat(int offset, float v) {}

    @Unique
    private int futureold$version = -1;
    @Unique
    private boolean futureold$atmospheric;
    @Unique
    private final float[] futureold$params = new float[4];

    @Inject(method = "upload", at = @At("HEAD"))
    private void futureold$restage(GLContextState glCtx, CallbackInfo ci) {
        if (WorldFog.version != this.futureold$version || WorldFog.atmospheric != this.futureold$atmospheric) {
            this.futureold$version = WorldFog.version;
            this.futureold$atmospheric = WorldFog.atmospheric;
            // not the generation staged: upload stages the fragment's uniforms again
            this.fragmentGen = ~this.fragmentGen;
        }
    }

    @Inject(method = "stageFragment", at = @At("TAIL"))
    private void futureold$fog(GLContextState glCtx, CallbackInfo ci) {
        FogState fog = glCtx.fogState;
        if (fog.getFogMode() != GL11.GL_LINEAR) {
            return;
        }
        float[] p = this.futureold$params;
        int at = FFPUniformBlock.FOG_PARAMS;
        if (FfpFog.params(fog.getStart(), fog.getEnd(), p)) {
            putFloat(at, p[0]);
            putFloat(at + 4, p[1]);
        }
        putFloat(at + 8, p[2]);
        putFloat(at + 12, p[3]);
    }
}
