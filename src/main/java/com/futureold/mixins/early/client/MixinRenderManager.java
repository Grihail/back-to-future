package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.ChunkFade;
import com.futureold.client.RenderModBoat;

/** Boat passengers drawn by their boat; entities drawn once their section is 0.3 faded in. */
@Mixin(RenderManager.class)
public abstract class MixinRenderManager {

    @Inject(method = "renderEntityStatic", at = @At("HEAD"), cancellable = true)
    private void futureold$boatRiders(Entity entity, float partial, boolean silent,
        CallbackInfoReturnable<Boolean> cir) {
        if (!RenderModBoat.drawingRiders && RenderModBoat.inBoat(entity)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "renderEntitySimple", at = @At("HEAD"), cancellable = true)
    private void futureold$fading(Entity entity, float partial, CallbackInfoReturnable<Boolean> cir) {
        if (!ChunkFade.drawn(entity)) {
            cir.setReturnValue(false);
        }
    }
}
