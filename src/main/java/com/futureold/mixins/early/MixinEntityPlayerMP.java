package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayerMP;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.Elytra;

/** Gliding keeps fall distance at 1, and moving up resets the fall. */
@Mixin(EntityPlayerMP.class)
public abstract class MixinEntityPlayerMP {

    @Inject(method = "handleFalling", at = @At("HEAD"))
    private void futureold$glideFall(double dy, boolean onGround, CallbackInfo ci) {
        Elytra.serverCheckFall((EntityPlayerMP) (Object) this, dy, onGround);
    }

    @Inject(method = "handleFalling", at = @At("RETURN"))
    private void futureold$movedUp(double dy, boolean onGround, CallbackInfo ci) {
        if (dy > 0.0D) {
            ((EntityPlayerMP) (Object) this).fallDistance = 0.0F;
        }
    }
}
