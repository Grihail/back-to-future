package com.futureold.mixins.early;

import net.minecraft.entity.item.EntityMinecartHopper;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityHopper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.LootContainers;

/** Unpacks a container's loot table before a player's window opens on it. */
@Mixin(EntityPlayerMP.class)
public abstract class MixinEntityPlayerMPLoot {

    @Inject(method = "displayGUIChest", at = @At("HEAD"))
    private void futureold$unpackChest(IInventory inventory, CallbackInfo ci) {
        LootContainers.opened(inventory, (EntityPlayerMP) (Object) this);
    }

    @Inject(method = "func_146093_a", at = @At("HEAD"))
    private void futureold$unpackHopper(TileEntityHopper hopper, CallbackInfo ci) {
        LootContainers.opened(hopper, (EntityPlayerMP) (Object) this);
    }

    @Inject(method = "displayGUIHopperMinecart", at = @At("HEAD"))
    private void futureold$unpackHopperMinecart(EntityMinecartHopper cart, CallbackInfo ci) {
        LootContainers.opened(cart, (EntityPlayerMP) (Object) this);
    }

    @Inject(method = "func_146102_a", at = @At("HEAD"))
    private void futureold$unpackDispenser(TileEntityDispenser dispenser, CallbackInfo ci) {
        LootContainers.opened(dispenser, (EntityPlayerMP) (Object) this);
    }
}
