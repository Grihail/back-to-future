package com.futureold.mixins.early;

import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityBrewingStand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ModItems;
import com.futureold.item.ModPotions;

/** Brewing of lingering potions with dragon's breath and of the mod's potions 1.7.10's bits can't hold. */
@Mixin(TileEntityBrewingStand.class)
public abstract class MixinTileEntityBrewingStand {

    @Shadow
    private ItemStack[] brewingItemStacks;

    private boolean futureold$breath() {
        return ModItems.is(this.brewingItemStacks[3], "dragon_breath");
    }

    /** A splash potion (vanilla's) in a slot. */
    private boolean futureold$splash(int slot) {
        ItemStack s = this.brewingItemStacks[slot];
        return s != null && s.getItem() == Items.potionitem && ItemPotion.isSplash(s.getItemDamage());
    }

    @Inject(method = "canBrew", at = @At("RETURN"), cancellable = true)
    private void futureold$canBrew(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && futureold$breath()) {
            for (int i = 0; i < 3; i++) {
                if (futureold$splash(i)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }

    @Inject(method = "brewPotions", at = @At("HEAD"), cancellable = true)
    private void futureold$brew(CallbackInfo ci) {
        if (!futureold$breath()) {
            return;
        }
        ci.cancel();
        if (net.minecraftforge.event.ForgeEventFactory.onPotionAttemptBreaw(this.brewingItemStacks)) {
            return;
        }
        boolean any = false;
        for (int i = 0; i < 3; i++) {
            if (futureold$splash(i)) {
                ItemStack lingering = ModItems.stack("lingering_potion", 1);
                lingering.setItemDamage(this.brewingItemStacks[i].getItemDamage());
                if (this.brewingItemStacks[i].hasTagCompound()) {
                    lingering.setTagCompound(
                        (net.minecraft.nbt.NBTTagCompound) this.brewingItemStacks[i].getTagCompound()
                            .copy());
                }
                this.brewingItemStacks[i] = lingering;
                any = true;
            }
        }
        if (!any) {
            return;
        }
        TileEntityBrewingStand self = (TileEntityBrewingStand) (Object) this;
        ItemStack bottle = new ItemStack(Items.glass_bottle);
        if (--this.brewingItemStacks[3].stackSize <= 0) {
            this.brewingItemStacks[3] = bottle;
        } else if (self.getWorldObj() != null) {
            net.minecraft.entity.item.EntityItem drop = new net.minecraft.entity.item.EntityItem(
                self.getWorldObj(),
                self.xCoord + 0.5D,
                self.yCoord + 0.5D,
                self.zCoord + 0.5D,
                bottle);
            self.getWorldObj()
                .spawnEntityInWorld(drop);
        }
        net.minecraftforge.event.ForgeEventFactory.onPotionBrewed(this.brewingItemStacks);
    }

    @Shadow
    private int func_145936_c(int damage, ItemStack ingredient) {
        return damage;
    }

    /** The custom recipe of a slot with the reagent, or null. */
    private ModPotions.Brew futureold$recipe(int slot) {
        return ModPotions.recipe(this.brewingItemStacks[slot], this.brewingItemStacks[3]);
    }

    /** Whether the stand has a slot of the mod's recipes or potions (else it is all vanilla's). */
    private boolean futureold$custom() {
        if (this.brewingItemStacks[3] == null || this.brewingItemStacks[3].stackSize <= 0 || futureold$breath()) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if (futureold$recipe(i) != null || ModPotions.customPotion(this.brewingItemStacks[i]) != null) {
                return true;
            }
        }
        return false;
    }

    /** Vanilla's new damage of a slot (canBrew's and brewPotions' tests), or -1 for none. */
    private int futureold$vanilla(int slot, boolean canBrew) {
        ItemStack s = this.brewingItemStacks[slot];
        ItemStack reagent = this.brewingItemStacks[3];
        if (s == null || !(s.getItem() instanceof ItemPotion) || ModPotions.customPotion(s) != null
            || !reagent.getItem()
                .isPotionIngredient(reagent)) {
            return -1;
        }
        int j = s.getItemDamage();
        int k = func_145936_c(j, reagent);
        java.util.List<?> list = Items.potionitem.getEffects(j);
        java.util.List<?> list1 = Items.potionitem.getEffects(k);
        if ((j <= 0 || list != list1) && (list == null || !list.equals(list1) && list1 != null)) {
            return j != k ? k : -1;
        }
        return !ItemPotion.isSplash(j) && ItemPotion.isSplash(k) ? k : -1;
    }

    @Inject(method = "canBrew", at = @At("HEAD"), cancellable = true)
    private void futureold$canBrewCustom(CallbackInfoReturnable<Boolean> cir) {
        if (!futureold$custom()) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            if (futureold$recipe(i) != null || futureold$vanilla(i, true) >= 0) {
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false);
    }

    @Inject(method = "brewPotions", at = @At("HEAD"), cancellable = true)
    private void futureold$brewCustom(CallbackInfo ci) {
        if (!futureold$custom()) {
            return;
        }
        ci.cancel();
        if (net.minecraftforge.event.ForgeEventFactory.onPotionAttemptBreaw(this.brewingItemStacks)) {
            return;
        }
        ItemStack reagent = this.brewingItemStacks[3];
        boolean any = false;
        for (int i = 0; i < 3; i++) {
            ModPotions.Brew b = futureold$recipe(i);
            int k = b == null ? futureold$vanilla(i, false) : -1;
            if (b != null) {
                this.brewingItemStacks[i] = ModPotions.brew(b, this.brewingItemStacks[i]);
                any = true;
            } else if (k >= 0) {
                this.brewingItemStacks[i].setItemDamage(k);
                any = true;
            }
        }
        if (!any) {
            return;
        }
        if (reagent.getItem()
            .hasContainerItem(reagent)) {
            this.brewingItemStacks[3] = reagent.getItem()
                .getContainerItem(reagent);
        } else if (--this.brewingItemStacks[3].stackSize <= 0) {
            this.brewingItemStacks[3] = null;
        }
        net.minecraftforge.event.ForgeEventFactory.onPotionBrewed(this.brewingItemStacks);
    }

    /** The mod's reagents go into the reagent slot (hoppers too). */
    @Inject(method = "isItemValidForSlot", at = @At("RETURN"), cancellable = true)
    private void futureold$reagent(int index, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (index == 3 && !cir.getReturnValueZ() && ModPotions.isReagent(stack)) {
            cir.setReturnValue(true);
        }
    }
}
