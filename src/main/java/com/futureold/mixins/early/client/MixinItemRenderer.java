package com.futureold.mixins.early.client;

import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.ItemRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** First-person hand sway uses the partial-tick yaw, so it doesn't jerk while a boat turns. */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {

    @Redirect(
        method = "renderItemInFirstPerson",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/entity/EntityClientPlayerMP;rotationYaw:F",
            ordinal = 1))
    private float futureold$viewYaw(EntityClientPlayerMP player, float partial) {
        return player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * partial;
    }
}
