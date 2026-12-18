package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.menu.WorldIcons;

/** GameRenderer.tryTakeScreenshotIfNeeded: right after the world is drawn, the world's icon (client/menu/WorldIcons). */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererWorldIcon {

    @Inject(
        method = "updateCameraAndRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/EntityRenderer;renderWorld(FJ)V",
            shift = At.Shift.AFTER))
    private void futureold$worldIcon(float partial, CallbackInfo ci) {
        WorldIcons.afterWorld();
    }
}
