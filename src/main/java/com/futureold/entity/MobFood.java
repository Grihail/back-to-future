package com.futureold.entity;

import java.util.Random;

import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemSoup;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.item.ItemChorusFruit;
import com.futureold.item.ModItems;

/** A mob eating food: sounds, consume effects, vibration and leftovers like bowls. */
public final class MobFood {

    private MobFood() {}

    /** isConsumableFood: food that is eaten (FOOD and CONSUMABLE: 1.7.10's ItemFood). */
    public static boolean isFood(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemFood;
    }

    /** finishUsingItem: what the mob holds after eating one (none when nothing is left). */
    public static ItemStack eat(EntityLiving mob, ItemStack stack) {
        Random random = mob.getRNG();
        boolean drink = stack.getItemUseAction() == EnumAction.drink;
        boolean honey = ModItems.is(stack, "honey_bottle");
        String sound = honey ? FutureOld.MOD_ID + ":item.honey_bottle.drink" : drink ? "random.drink" : "random.eat";
        // Consumable.emitParticlesAndSounds
        if (drink) {
            mob.playSound(sound, 0.5F, 0.9F + random.nextFloat() * 0.1F);
        } else {
            mob.playSound(sound, random.nextBoolean() ? 0.5F : 1.0F, triangle(random, 1.0F, 0.2F));
        }
        // FoodProperties.onConsume: the consumable's sound, at the mob (NEUTRAL)
        mob.worldObj.playSoundEffect(mob.posX, mob.posY, mob.posZ, sound, 1.0F, triangle(random, 1.0F, 0.4F));
        if (!mob.worldObj.isRemote) {
            applyEffects(mob, stack, random);
        }
        Vibrations.emit(mob.worldObj, mob.posX, mob.posY, mob.posZ, 8, mob);
        ItemStack remainder = remainder(stack);
        stack.stackSize--;
        if (stack.stackSize > 0) {
            return stack;
        }
        return remainder;
    }

    /** RandomSource.triangle. */
    private static float triangle(Random random, float mode, float deviation) {
        return mode + deviation * (random.nextFloat() - random.nextFloat());
    }

    /** UseRemainder: the bowl of a soup or stew, the glass bottle of honey. */
    private static ItemStack remainder(ItemStack stack) {
        if (stack.getItem() instanceof ItemSoup) {
            return new ItemStack(Items.bowl);
        }
        if (ModItems.is(stack, "honey_bottle")) {
            return new ItemStack(Items.glass_bottle);
        }
        return null;
    }

    /** onConsumeEffects of 26.3's Consumables, and the suspicious stew's (SuspiciousStewEffects). */
    private static void applyEffects(EntityLiving mob, ItemStack stack, Random random) {
        if (stack.getItem() == Items.chicken) {
            chance(mob, random, 0.3F, new PotionEffect(Potion.hunger.id, 600, 0));
        } else if (stack.getItem() == Items.rotten_flesh) {
            chance(mob, random, 0.8F, new PotionEffect(Potion.hunger.id, 600, 0));
        } else if (stack.getItem() == Items.poisonous_potato) {
            chance(mob, random, 0.6F, new PotionEffect(Potion.poison.id, 100, 0));
        } else if (stack.getItem() == Items.spider_eye) {
            mob.addPotionEffect(new PotionEffect(Potion.poison.id, 100, 0));
        } else if (stack.getItem() == Items.fish && stack.getItemDamage() == 3) {
            mob.addPotionEffect(new PotionEffect(Potion.poison.id, 1200, 1));
            mob.addPotionEffect(new PotionEffect(Potion.hunger.id, 300, 2));
            mob.addPotionEffect(new PotionEffect(Potion.confusion.id, 300, 0));
        } else if (stack.getItem() == Items.golden_apple) {
            if (stack.getItemDamage() > 0) {
                mob.addPotionEffect(new PotionEffect(Potion.regeneration.id, 400, 1));
                mob.addPotionEffect(new PotionEffect(Potion.resistance.id, 6000, 0));
                mob.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 6000, 0));
                mob.addPotionEffect(new PotionEffect(Potion.field_76444_x.id, 2400, 3));
            } else {
                mob.addPotionEffect(new PotionEffect(Potion.regeneration.id, 100, 1));
                mob.addPotionEffect(new PotionEffect(Potion.field_76444_x.id, 2400, 0));
            }
        } else if (stack.getItem() instanceof ItemChorusFruit) {
            ItemChorusFruit.teleportRandomly(mob);
        } else if (ModItems.is(stack, "honey_bottle")) {
            mob.removePotionEffect(Potion.poison.id);
        } else if (ModItems.is(stack, "suspicious_stew") && stack.hasTagCompound()) {
            NBTTagList list = stack.getTagCompound()
                .getTagList("Effects", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                mob.addPotionEffect(new PotionEffect(t.getByte("EffectId") & 255, t.getInteger("EffectDuration"), 0));
            }
        }
    }

    /** ApplyStatusEffectsConsumeEffect with a probability. */
    private static void chance(EntityLiving mob, Random random, float probability, PotionEffect effect) {
        if (random.nextFloat() < probability) {
            mob.addPotionEffect(effect);
        }
    }
}
