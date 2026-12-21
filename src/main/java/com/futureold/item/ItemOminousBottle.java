package com.futureold.item;

import java.util.List;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.Omens;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Ominous bottle: gives bad omen of its level (the damage) for 100 minutes. */
public class ItemOminousBottle extends Item {

    public static final int MAX_AMPLIFIER = 4;
    private static final int EFFECT_DURATION = 120000;

    public ItemOminousBottle() {
        setHasSubtypes(true);
        setMaxDamage(0);
    }

    /** The bottle's amplifier (0 to 4). */
    public static int amplifier(ItemStack stack) {
        return Math.max(0, Math.min(MAX_AMPLIFIER, stack.getItemDamage()));
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.drink;
    }

    /** Consumable.startConsuming: no food, so always. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        return stack;
    }

    /** Consumable.onConsume: the bad omen, the dispose sound (server), one used up (not in creative). */
    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            Omens.giveBadOmen(player, amplifier(stack));
            world.playSoundEffect(
                Math.floor(player.posX) + 0.5D,
                Math.floor(player.posY) + 0.5D,
                Math.floor(player.posZ) + 0.5D,
                FutureOld.MOD_ID + ":item.ominous_bottle.dispose",
                1.0F,
                1.0F);
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return stack;
    }

    /** generateOminousBottles: one of each level, 0 to 4. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        for (int i = 0; i <= MAX_AMPLIFIER; i++) {
            list.add(new ItemStack(item, 1, i));
        }
    }

    /** OminousBottleAmplifier.addToTooltip: the bad omen as a potion's line (PotionContents.addPotionTooltip). */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        Potion p = Omens.BAD_OMEN;
        if (p == null) {
            return;
        }
        PotionEffect e = new PotionEffect(p.id, EFFECT_DURATION, amplifier(stack));
        String s = StatCollector.translateToLocal(e.getEffectName())
            .trim();
        if (e.getAmplifier() > 0) {
            s += " " + StatCollector.translateToLocal("potion.potency." + e.getAmplifier())
                .trim();
        }
        s += " (" + Potion.getDurationString(e) + ")";
        lines.add(EnumChatFormatting.BLUE + s);
    }
}
