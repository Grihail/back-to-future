package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.EndFlashes;

/** Draws the End flash after the sky faces. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobalEndFlash {

    @Shadow
    private Minecraft mc;

    @Inject(
        method = "renderSky",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glDepthMask(Z)V", ordinal = 1, remap = false),
        require = 1)
    private void futureold$endFlash(float partial, CallbackInfo ci) {
        if (EndFlashes.has(this.mc.theWorld)) {
            EndFlashes.renderSky(partial);
        }
    }
}
