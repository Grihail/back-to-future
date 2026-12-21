package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.item.ItemSpear;
import com.futureold.network.SignNet;
import com.futureold.spectator.Spectators;

/** A spear in the main hand jabs with the attack key instead of hitting or digging. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    public EntityClientPlayerMP thePlayer;

    @Unique
    private long futureold$lastJab;

    @Unique
    private ItemStack futureold$spear() {
        ItemStack held = this.thePlayer == null ? null : this.thePlayer.getHeldItem();
        return held != null && held.getItem() instanceof ItemSpear ? held : null;
    }

    /** A spectator neither hits, uses nor picks, whichever key or button it is (26.3's isSpectator checks). */
    @Inject(
        method = { "func_147116_af", "func_147121_ag", "func_147112_ai" },
        at = @At("HEAD"),
        cancellable = true)
    private void futureold$spectatorTouchesNothing(CallbackInfo ci) {
        if (futureold$spectator()) {
            ci.cancel();
        }
    }

    @Unique
    private boolean futureold$spectator() {
        return this.thePlayer != null && Spectators.is(this.thePlayer);
    }

    @Inject(method = "func_147116_af", at = @At("HEAD"), cancellable = true)
    private void futureold$jab(CallbackInfo ci) {
        ItemStack spear = futureold$spear();
        if (spear == null) {
            return;
        }
        ci.cancel();
        long now = this.thePlayer.worldObj.getTotalWorldTime();
        if (now < this.futureold$lastJab) {
            // the last jab was in another world (its time further on): it no longer holds this one back
            this.futureold$lastJab = Long.MIN_VALUE / 2;
        }
        if (this.thePlayer.isUsingItem()
            || now - this.futureold$lastJab < ((ItemSpear) spear.getItem()).swingTicks(spear)) {
            return;
        }
        this.futureold$lastJab = now;
        this.thePlayer.swingItem();
        SignNet.stab();
    }

    @Inject(method = "func_147115_a", at = @At("HEAD"), cancellable = true)
    private void futureold$noDigging(boolean leftClick, CallbackInfo ci) {
        if (futureold$spear() != null || futureold$spectator()) {
            ci.cancel();
        }
    }
}
