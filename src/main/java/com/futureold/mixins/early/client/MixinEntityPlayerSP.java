package com.futureold.mixins.early.client;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.Elytra;
import com.futureold.item.ItemSpear;

/** Jump in the air starts elytra gliding, checked after the creative flight toggle. */
@Mixin(EntityPlayerSP.class)
public abstract class MixinEntityPlayerSP {

    @Unique
    private boolean futureold$wasJumping;
    @Unique
    private boolean futureold$wasFlying;

    @Inject(method = "onLivingUpdate", at = @At("HEAD"))
    private void futureold$before(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        this.futureold$wasJumping = self.movementInput != null && self.movementInput.jump;
        this.futureold$wasFlying = self.capabilities.isFlying;
    }

    /** Applies Swift Sneak to the movement input. */
    @Inject(
        method = "onLivingUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/MovementInput;updatePlayerMoveState()V",
            shift = At.Shift.AFTER))
    private void futureold$swiftSneak(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        com.futureold.item.ModEnchantments.scaleSneakInput(self, self.movementInput);
    }

    /** A spear's charge does not slow its holder or stop sprinting. */
    @Redirect(
        method = "onLivingUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;isUsingItem()Z"))
    private boolean futureold$spearKeepsPace(EntityPlayerSP self) {
        if (!self.isUsingItem()) {
            return false;
        }
        ItemStack using = self.getItemInUse();
        return using == null || !(using.getItem() instanceof ItemSpear);
    }

    @Inject(
        method = "onLivingUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;isRidingHorse()Z"))
    private void futureold$glide(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        Elytra.clientJump(
            self,
            this.futureold$wasJumping,
            self.movementInput.jump,
            this.futureold$wasFlying != self.capabilities.isFlying);
    }

    /** A saddled nautilus or camel uses the horse jump bar for its dash. */
    @Inject(method = "isRidingHorse", at = @At("HEAD"), cancellable = true)
    private void futureold$nautilusJump(
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        net.minecraft.entity.Entity vehicle = ((EntityPlayerSP) (Object) this).ridingEntity;
        if (vehicle instanceof com.futureold.entity.EntityModNautilus
            && ((com.futureold.entity.EntityModNautilus) vehicle).canJump()) {
            cir.setReturnValue(true);
        }
        // a camel this player steers (getControlledVehicle), able to dash
        if (vehicle instanceof com.futureold.entity.EntityCamel
            && ((com.futureold.entity.EntityCamel) vehicle).getControllingPassenger() == (Object) this
            && ((com.futureold.entity.EntityCamel) vehicle).canJump()) {
            cir.setReturnValue(true);
        }
    }
}
