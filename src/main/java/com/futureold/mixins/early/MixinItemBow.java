package com.futureold.mixins.early;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.Arrows;

/** Bow uses any arrow (off hand first), shoots that arrow type, and Infinity only saves plain arrows. */
@Mixin(ItemBow.class)
public abstract class MixinItemBow {

    @Redirect(
        method = "onItemRightClick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/InventoryPlayer;hasItem(Lnet/minecraft/item/Item;)Z"))
    private boolean futureold$canDraw(InventoryPlayer inv, Item item) {
        return Arrows.findAmmo(inv.player) != null;
    }

    @Redirect(
        method = "onPlayerStoppedUsing",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/InventoryPlayer;hasItem(Lnet/minecraft/item/Item;)Z"))
    private boolean futureold$hasAmmo(InventoryPlayer inv, Item item) {
        return Arrows.findAmmo(inv.player) != null;
    }

    /** The spared flag: creative, or infinity on a plain arrow (not on tipped and spectral ones). */
    @ModifyVariable(method = "onPlayerStoppedUsing", at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private boolean futureold$spared(boolean flag, ItemStack bow, World world, EntityPlayer player, int left) {
        boolean infinity = EnchantmentHelper.getEnchantmentLevel(Enchantment.infinity.effectId, bow) > 0;
        return Arrows.spared(player, infinity, Arrows.findAmmo(player));
    }

    @Redirect(
        method = "onPlayerStoppedUsing",
        at = @At(
            value = "NEW",
            target = "(Lnet/minecraft/world/World;Lnet/minecraft/entity/EntityLivingBase;F)Lnet/minecraft/entity/projectile/EntityArrow;"))
    private EntityArrow futureold$arrow(World world, EntityLivingBase shooter, float velocity) {
        Arrows.Ammo ammo = shooter instanceof EntityPlayer ? Arrows.findAmmo((EntityPlayer) shooter) : null;
        return Arrows.create(world, shooter, velocity, ammo == null ? null : ammo.stack);
    }

    @Redirect(
        method = "onPlayerStoppedUsing",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/InventoryPlayer;consumeInventoryItem(Lnet/minecraft/item/Item;)Z"))
    private boolean futureold$useAmmo(InventoryPlayer inv, Item item) {
        Arrows.consume(inv.player, Arrows.findAmmo(inv.player));
        return true;
    }
}
