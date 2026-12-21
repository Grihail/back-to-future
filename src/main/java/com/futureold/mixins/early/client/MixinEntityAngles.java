package com.futureold.mixins.early.client;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Limits how far the mouse turns a rider in a boat. */
@Mixin(Entity.class)
public abstract class MixinEntityAngles {

    @Inject(method = "setAngles", at = @At("TAIL"))
    private void futureold$boatTurn(float yaw, float pitch, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.ridingEntity instanceof com.futureold.entity.EntityModBoat) {
            ((com.futureold.entity.EntityModBoat) self.ridingEntity).clampRider(self);
        } else if (self.ridingEntity instanceof com.futureold.entity.EntityBoatSeat
            && ((com.futureold.entity.EntityBoatSeat) self.ridingEntity).boat() != null) {
            ((com.futureold.entity.EntityBoatSeat) self.ridingEntity).boat()
                .clampRider(self);
        }
    }
}
