package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.RenderGlobal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ChunkFade;
import com.futureold.client.DarknessClient;
import com.futureold.client.TerrainShader;

/** Draws chunks with the terrain shader and fixes the sky's dark plane like 26.3. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobalFade {

    @Inject(method = "renderAllRenderLists", at = @At("HEAD"))
    private void futureold$terrainProgram(int pass, double partial, CallbackInfo ci) {
        TerrainShader.begin();
    }

    @Inject(method = "renderAllRenderLists", at = @At("RETURN"))
    private void futureold$terrainProgramEnd(int pass, double partial, CallbackInfo ci) {
        TerrainShader.end();
    }

    @Inject(method = "loadRenderers", at = @At("HEAD"))
    private void futureold$forgetSections(CallbackInfo ci) {
        if (!ChunkFade.angelica()) {
            ChunkFade.clear();
        }
    }

    /** Skips the sky while an effect like darkness blocks it. */
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void futureold$skyBlocked(float partial, CallbackInfo ci) {
        if (DarknessClient.skyBlocked()) {
            ci.cancel();
        }
    }

    /** Pushes the dark sky plane out of view while the eyes are above the horizon. */
    @ModifyVariable(method = "renderSky", at = @At("STORE"), ordinal = 0, require = 0)
    private double futureold$noBandAboveHorizon(double aboveHorizon) {
        return aboveHorizon >= 0.0D ? 1.0E7D : aboveHorizon;
    }
}
