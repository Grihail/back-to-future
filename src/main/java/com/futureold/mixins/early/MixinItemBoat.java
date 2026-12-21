package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBoat;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ItemModBoat;

/** The vanilla boat item places the mod's oak boat facing the player. */
@Mixin(ItemBoat.class)
public abstract class MixinItemBoat {

    @Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true)
    private void futureold$place(ItemStack stack, World world, EntityPlayer player,
        CallbackInfoReturnable<ItemStack> cir) {
        cir.setReturnValue(ItemModBoat.place((Item) (Object) this, stack, world, player, 0, false));
    }
}
