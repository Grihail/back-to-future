package com.futureold.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;

import com.futureold.block.Vibrations;
import com.futureold.entity.OffhandMob;
import com.grihail.modernposes.api.ModernHands;

/** Totem of undying: saves a holder from death, clears effects and grants regeneration, absorption, fire resistance. */
public class ItemTotem extends Item {

    /** The mod's level event of entity event 35 (its data the entity's id). */
    public static final int TOTEM_EVENT = 3105;

    public ItemTotem() {
        setMaxStackSize(1);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    private static boolean isTotem(ItemStack s) {
        return s != null && s.getItem() instanceof ItemTotem;
    }

    /** checkTotemDeathProtection: whether a totem in a hand saved it (server). */
    public static boolean checkDeathProtection(EntityLivingBase e, DamageSource source) {
        if (source.canHarmInCreative()) {
            return false;
        }
        ItemStack used = null;
        // InteractionHand.values: the main hand, then the off hand
        ItemStack main = e.getHeldItem();
        if (isTotem(main)) {
            used = main.copy();
            shrinkMain(e, main);
        } else {
            ItemStack off = offhand(e);
            if (isTotem(off)) {
                used = off.copy();
                off.stackSize--;
                setOffhand(e, off.stackSize <= 0 ? null : off);
            }
        }
        if (used == null) {
            return false;
        }
        if (e instanceof EntityPlayer) {
            StatBase[] stats = StatList.objectUseStats;
            int id = Item.getIdFromItem(used.getItem());
            if (id >= 0 && id < stats.length && stats[id] != null) {
                ((EntityPlayer) e).addStat(stats[id], 1);
            }
            Vibrations.emit(e.worldObj, e.posX, e.boundingBox.minY, e.posZ, 3, e);
            com.futureold.advancement.Triggers.item((EntityPlayer) e, "used_totem", used);
        }
        e.setHealth(1.0F);
        // ClearAllStatusEffectsConsumeEffect, then ApplyStatusEffectsConsumeEffect
        e.clearActivePotions();
        e.addPotionEffect(new PotionEffect(Potion.regeneration.id, 900, 1));
        e.addPotionEffect(new PotionEffect(Potion.field_76444_x.id, 100, 1));
        e.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 800, 0));
        e.worldObj.playAuxSFXAtEntity(
            null,
            TOTEM_EVENT,
            (int) Math.floor(e.posX),
            (int) Math.floor(e.boundingBox.minY),
            (int) Math.floor(e.posZ),
            e.getEntityId());
        return true;
    }

    private static void shrinkMain(EntityLivingBase e, ItemStack main) {
        main.stackSize--;
        if (main.stackSize > 0) {
            return;
        }
        if (e instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) e;
            p.inventory.setInventorySlotContents(p.inventory.currentItem, null);
        } else {
            e.setCurrentItemOrArmor(0, null);
        }
    }

    private static ItemStack offhand(EntityLivingBase e) {
        if (e instanceof EntityPlayer) {
            return ModernHands.offhandEnabled() ? ModernHands.getOffhand((EntityPlayer) e) : null;
        }
        return e instanceof OffhandMob ? ((OffhandMob) e).getOffhand() : null;
    }

    private static void setOffhand(EntityLivingBase e, ItemStack stack) {
        if (e instanceof EntityPlayer) {
            ModernHands.setOffhand((EntityPlayer) e, stack);
        } else if (e instanceof OffhandMob) {
            ((OffhandMob) e).setOffhand(stack);
        }
    }
}
