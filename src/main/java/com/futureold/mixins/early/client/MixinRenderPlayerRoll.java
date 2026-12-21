package com.futureold.mixins.early.client;

import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rolls a free-flying glider's body; runs after Modern Poses' pose. */
@Mixin(value = RenderPlayer.class, priority = 1500)
public abstract class MixinRenderPlayerRoll {

    @Inject(method = "rotateCorpse(Lnet/minecraft/client/entity/AbstractClientPlayer;FFF)V", at = @At("TAIL"))
    private void futureold$flightRoll(AbstractClientPlayer player, float age, float bodyYaw, float partial,
        CallbackInfo ci) {
        com.futureold.client.FlightRolls.rotateBody(player, partial);
    }
}
