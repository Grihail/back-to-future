package com.futureold.mixins.early;

import net.minecraft.entity.player.InventoryPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.item.ModEnchantments;

/** Items with Curse of Vanishing vanish before the inventory drops, off hand too. */
@Mixin(InventoryPlayer.class)
public abstract class MixinInventoryPlayer {

    @Inject(method = "dropAllItems", at = @At("HEAD"))
    private void futureold$vanishing(CallbackInfo ci) {
        ModEnchantments.destroyVanishing((InventoryPlayer) (Object) this);
    }
}
