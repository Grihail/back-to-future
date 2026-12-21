package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.Compasses;

/** Lodestone compass on vanilla's compass item, and 26.3 enchanted books in chests. */
@Mixin(Item.class)
public abstract class MixinItem {

    @Inject(method = "onItemUse", at = @At("HEAD"), cancellable = true)
    private void futureold$lodestone(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this == Items.compass && Compasses.useOn(stack, player, world, x, y, z)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "onUpdate", at = @At("HEAD"))
    private void futureold$tracker(ItemStack stack, World world, Entity entity, int slot, boolean held,
        CallbackInfo ci) {
        if ((Object) this == Items.compass) {
            Compasses.tick(stack, world);
        }
    }

    @Inject(method = "getItemStackDisplayName", at = @At("HEAD"), cancellable = true)
    private void futureold$name(ItemStack stack, CallbackInfoReturnable<String> cir) {
        if ((Object) this == Items.compass) {
            String name = Compasses.name(stack);
            if (name != null) {
                cir.setReturnValue(name);
            }
        }
    }

    /** Chest enchanted books use 26.3's random loot enchantments, treasures included. */
    @Inject(method = "getChestGenBase", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$chestBook(net.minecraftforge.common.ChestGenHooks chest, java.util.Random random,
        net.minecraft.util.WeightedRandomChestContent original,
        CallbackInfoReturnable<net.minecraft.util.WeightedRandomChestContent> cir) {
        if ((Object) this instanceof net.minecraft.item.ItemEnchantedBook) {
            cir.setReturnValue(com.futureold.item.ModEnchantments.chestBook(chest, random, original));
        }
    }
}
