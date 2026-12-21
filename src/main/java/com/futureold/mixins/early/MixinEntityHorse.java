package com.futureold.mixins.early;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;
import com.futureold.item.ItemModHorseArmor;

/** Undead horses can be leashed; copper and netherite horse armor works like vanilla's. */
@Mixin(EntityHorse.class)
public abstract class MixinEntityHorse {

    @Shadow
    @Final
    @Mutable
    private static String[] horseArmorTextures;
    @Shadow
    @Final
    @Mutable
    private static String[] field_110273_bx;
    @Shadow
    @Final
    @Mutable
    private static int[] armorValues;

    @Shadow
    public abstract boolean func_110259_cr();

    @Shadow
    public abstract boolean func_110253_bW();

    @Shadow
    public abstract void openGUI(EntityPlayer player);

    @Shadow
    public abstract void makeHorseRearWithSound();

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void futureold$copperTables(CallbackInfo ci) {
        int n = ItemModHorseArmor.COPPER + ItemModHorseArmor.MATERIALS.length;
        horseArmorTextures = java.util.Arrays.copyOf(horseArmorTextures, n);
        field_110273_bx = java.util.Arrays.copyOf(field_110273_bx, n);
        armorValues = java.util.Arrays.copyOf(armorValues, n);
        for (int i = 0; i < ItemModHorseArmor.MATERIALS.length; i++) {
            int index = ItemModHorseArmor.COPPER + i;
            // Leather is dyed: drawn over the horse by itself (MixinRenderHorse), not in its layered texture
            horseArmorTextures[index] = index == ItemModHorseArmor.LEATHER ? null
                : FutureOld.MOD_ID + ":textures/entity/horse/armor/" + ItemModHorseArmor.MATERIALS[i] + ".png";
            field_110273_bx[index] = ItemModHorseArmor.KEYS[i];
            armorValues[index] = ItemModHorseArmor.DEFENSE[i];
        }
    }

    /** The leather horse armor's color, for the clients (-1 none). */
    @Inject(method = "entityInit", at = @At("RETURN"))
    private void futureold$armorColorData(CallbackInfo ci) {
        ((EntityHorse) (Object) this).getDataWatcher()
            .addObject(ItemModHorseArmor.COLOR_DATA, Integer.valueOf(-1));
    }

    @Inject(method = "func_146086_d", at = @At("HEAD"))
    private void futureold$armorColor(ItemStack stack, CallbackInfo ci) {
        int color = stack != null && stack.getItem() instanceof ItemModHorseArmor
            ? ((ItemModHorseArmor) stack.getItem()).dyeColor(stack)
            : -1;
        ((EntityHorse) (Object) this).getDataWatcher()
            .updateObject(ItemModHorseArmor.COLOR_DATA, Integer.valueOf(color));
    }

    @Inject(method = "allowLeashing", at = @At("HEAD"), cancellable = true)
    private void futureold$undead(CallbackInfoReturnable<Boolean> cir) {
        EntityHorse horse = (EntityHorse) (Object) this;
        if (horse.func_110256_cu()) {
            cir.setReturnValue(
                !horse.getLeashed() && (horse.isTame() || !(horse.riddenByEntity instanceof EntityLiving)));
        }
    }

    /** Horse armor: what the armor slot takes and the save keeps. */
    @Inject(method = "func_146085_a", at = @At("HEAD"), cancellable = true)
    private static void futureold$isArmor(Item item, CallbackInfoReturnable<Boolean> cir) {
        if (item instanceof ItemModHorseArmor) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getHorseArmorIndex", at = @At("HEAD"), cancellable = true)
    private void futureold$armorIndex(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack != null && stack.getItem() instanceof ItemModHorseArmor) {
            cir.setReturnValue(((ItemModHorseArmor) stack.getItem()).index);
        }
    }

    @Shadow
    private net.minecraft.inventory.AnimalChest horseChest;

    @Shadow
    public abstract int func_110241_cb();

    /** Shears take off a horse's armor, else its saddle, unless ridden or sneaking. */
    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$shearEquipment(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        EntityHorse horse = (EntityHorse) (Object) this;
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null || held.getItem() != net.minecraft.init.Items.shears || horse.riddenByEntity != null
            || player.isSneaking()) {
            return;
        }
        for (int slot : new int[] { 1, 0 }) {
            ItemStack worn = this.horseChest.getStackInSlot(slot);
            if (worn == null || com.futureold.item.ModEnchantments.BINDING_CURSE != null
                && net.minecraft.enchantment.EnchantmentHelper
                    .getEnchantmentLevel(com.futureold.item.ModEnchantments.BINDING_CURSE.effectId, worn) > 0
                && !player.capabilities.isCreativeMode) {
                continue;
            }
            if (!horse.worldObj.isRemote) {
                held.damageItem(1, player);
                this.horseChest.setInventorySlotContents(slot, null);
                com.futureold.block.Vibrations.emit(horse.worldObj, horse.posX, horse.posY, horse.posZ, 6, player);
                horse.entityDropItem(worn.copy(), (float) horse.getMountedYOffset());
                horse.playSound(
                    FutureOld.MOD_ID + (slot == 1 ? ":item.horse_armor.unequip" : ":item.saddle.unequip"),
                    1.0F,
                    1.0F);
            }
            cir.setReturnValue(true);
            return;
        }
    }

    /** Plays the horse armor equip sound only when armor is put on. */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "onInventoryChanged",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/passive/EntityHorse;playSound(Ljava/lang/String;FF)V"))
    private void futureold$armorSound(EntityHorse horse, String name, float volume, float pitch) {
        if (!"mob.horse.armor".equals(name)) {
            horse.playSound(name, volume, pitch);
        } else if (func_110241_cb() != 0) {
            horse.playSound(name, 1.0F, pitch);
        }
    }

    /** interact's horse armor branch, past the earlier ones (spawn egg, untamed undead, sneaking, ridden). */
    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$interact(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        EntityHorse horse = (EntityHorse) (Object) this;
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null || !(held.getItem() instanceof ItemModHorseArmor)
            || !func_110259_cr()
            || (func_110253_bW() && horse.riddenByEntity != null)) {
            return;
        }
        if (!horse.isTame()) {
            makeHorseRearWithSound();
        } else {
            openGUI(player);
        }
        cir.setReturnValue(true);
    }

    /** AbstractHorse.dropEquipment: the chest's items with Curse of Vanishing are not dropped (item/ModEnchantments). */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "dropItemsInChest",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/inventory/AnimalChest;getStackInSlot(I)Lnet/minecraft/item/ItemStack;"))
    private ItemStack futureold$noVanishingDrop(net.minecraft.inventory.AnimalChest chest, int i) {
        ItemStack s = chest.getStackInSlot(i);
        return com.futureold.item.ModEnchantments.vanishes(s) ? null : s;
    }
}
