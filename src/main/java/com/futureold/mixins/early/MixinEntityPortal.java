package com.futureold.mixins.early;

import java.util.List;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.PortalPassengers;

/** Vehicles go through portals with their passengers, who remount on the other side. */
@Mixin(Entity.class)
public abstract class MixinEntityPortal {

    @Unique
    private List<Entity> futureold$passengers;

    /** A vehicle with a player in front waits the player's portal time in a nether portal. */
    @Inject(method = "getMaxInPortalTime", at = @At("HEAD"), cancellable = true)
    private void futureold$riderPortalTime(CallbackInfoReturnable<Integer> cir) {
        Entity first = ((Entity) (Object) this).riddenByEntity;
        if (first instanceof net.minecraft.entity.player.EntityPlayer) {
            cir.setReturnValue(first.getMaxInPortalTime());
        }
    }

    /** getDimensionChangingDelay: a player's (10) while a player is its first passenger, else 300. */
    @Inject(method = "getPortalCooldown", at = @At("HEAD"), cancellable = true)
    private void futureold$riderCooldown(CallbackInfoReturnable<Integer> cir) {
        Entity first = ((Entity) (Object) this).riddenByEntity;
        if (first instanceof net.minecraft.entity.player.EntityPlayer) {
            cir.setReturnValue(first.getPortalCooldown());
        }
    }

    @Inject(method = "travelToDimension", at = @At("HEAD"), cancellable = true)
    private void futureold$eject(int dimension, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.worldObj.isRemote || self.isDead) {
            return;
        }
        if (!PortalPassengers.canTravel(self, dimension)) {
            ci.cancel();
            return;
        }
        PortalPassengers.startTravel(self);
        this.futureold$passengers = PortalPassengers.eject(self);
    }

    @Inject(method = "travelToDimension", at = @At("RETURN"))
    private void futureold$carry(int dimension, CallbackInfo ci) {
        PortalPassengers.endTravel((Entity) (Object) this);
        List<Entity> passengers = this.futureold$passengers;
        this.futureold$passengers = null;
        if (passengers != null && !passengers.isEmpty()) {
            PortalPassengers.carry((Entity) (Object) this, passengers, dimension);
        }
    }
}
