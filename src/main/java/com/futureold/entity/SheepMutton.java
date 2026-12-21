package com.futureold.entity;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import com.futureold.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Sheep's mutton drop: 1 or 2, cooked when burning, more with looting; not from lambs. */
public final class SheepMutton {

    @SubscribeEvent
    public void onDrops(LivingDropsEvent event) {
        if (!(event.entityLiving instanceof EntitySheep) || event.entityLiving.isChild()
            || !event.entityLiving.worldObj.getGameRules()
                .getGameRuleBooleanValue("doMobLoot")) {
            return;
        }
        EntitySheep sheep = (EntitySheep) event.entityLiving;
        Entity direct = event.source.getSourceOfDamage();
        boolean cooked = sheep.isBurning() || direct instanceof EntityLivingBase
            && EnchantmentHelper.getFireAspectModifier((EntityLivingBase) direct) > 0;
        int n = 1 + sheep.getRNG()
            .nextInt(2)
            + Math.round(
                event.lootingLevel * sheep.getRNG()
                    .nextFloat());
        ItemStack stack = ModItems.stack(cooked ? "cooked_mutton" : "mutton", n);
        EntityItem item = new EntityItem(sheep.worldObj, sheep.posX, sheep.posY, sheep.posZ, stack);
        item.delayBeforeCanPickup = 10;
        event.drops.add(item);
    }
}
