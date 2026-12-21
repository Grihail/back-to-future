package com.futureold.item;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentDurability;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.entity.EntityThrownTrident;
import com.futureold.entity.Riptide;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.grihail.modernposes.api.ModernHands;
import com.grihail.modernposes.api.TridentItem;
import com.grihail.modernposes.api.WeaponItem;

/** Trident: thrown, or with Riptide launches the player in water or rain; breaks no blocks in creative. */
public class ItemTrident extends Item implements TridentItem, WeaponItem {

    /** TridentItem.THROW_THRESHOLD_TIME. */
    public static final int THROW_THRESHOLD_TIME = 10;
    /** TridentItem.PROJECTILE_SHOOT_POWER. */
    public static final float PROJECTILE_SHOOT_POWER = 2.5F;
    private static final int USE_DURATION = 72000;

    public ItemTrident() {
        setMaxStackSize(1);
        setMaxDamage(250);
        setFull3D();
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return stack.isItemEnchanted() ? EnumRarity.epic : EnumRarity.rare;
    }

    @Override
    public int getItemEnchantability() {
        return 1;
    }

    /** No arm pose of 1.7.10's (not a bow's): Modern Poses raises it. */
    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.none;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public double attackSpeedModifier() {
        return -2.9D;
    }

    /** createAttributes: attack damage +8 in the main hand. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public Multimap getItemAttributeModifiers() {
        Multimap map = HashMultimap.create();
        map.put(
            SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
            new AttributeModifier(field_111210_e, "Weapon modifier", 8.0D, 0));
        return map;
    }

    /** Weapon(1): a hit costs a use. */
    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        stack.damageItem(1, attacker);
        return true;
    }

    /** Tool(damagePerBlock 2): a block that is not broken at once costs two uses. */
    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z,
        EntityLivingBase miner) {
        if (block.getBlockHardness(world, x, y, z) != 0.0F) {
            stack.damageItem(2, miner);
        }
        return true;
    }

    /** ItemStack.nextDamageWillBreak. */
    public static boolean nextDamageWillBreak(ItemStack stack) {
        return stack.isItemStackDamageable() && stack.getItemDamage() >= stack.getMaxDamage() - 1;
    }

    /** use: not one about to break, nor one with riptide out of water and rain; else used. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (nextDamageWillBreak(stack)) {
            return stack;
        }
        if (Tridents.spinAttackStrength(stack) > 0.0F && !Riptide.isInWaterOrRain(player)) {
            return stack;
        }
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        return stack;
    }

    /** releaseUsing (on both sides, as 26.3's: the client moves its own player). */
    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int remaining) {
        int timeHeld = getMaxItemUseDuration(stack) - remaining;
        if (timeHeld < THROW_THRESHOLD_TIME) {
            return;
        }
        float riptideStrength = Tridents.spinAttackStrength(stack);
        if (riptideStrength > 0.0F && (!Riptide.isInWaterOrRain(player) || player.ridingEntity != null)) {
            return;
        }
        if (nextDamageWillBreak(stack)) {
            return;
        }
        String sound = Tridents.sound(stack);
        if (!world.isRemote) {
            hurtWithoutBreaking(stack, 1, player);
            if (riptideStrength == 0.0F) {
                ItemStack thrown = stack.copy();
                thrown.stackSize = 1;
                if (!player.capabilities.isCreativeMode) {
                    stack.stackSize--;
                    removeIfEmpty(player, stack);
                }
                EntityThrownTrident trident = new EntityThrownTrident(world, player, thrown);
                trident.shootFromRotation(player, player.rotationPitch, player.rotationYaw, 0.0F, PROJECTILE_SHOOT_POWER,
                    1.0F);
                if (player.capabilities.isCreativeMode) {
                    trident.pickup = EntityThrownTrident.Pickup.CREATIVE_ONLY;
                }
                world.spawnEntityInWorld(trident);
                world.playSoundAtEntity(trident, sound, 1.0F, 1.0F);
                return;
            }
        }
        if (riptideStrength > 0.0F) {
            float yRot = player.rotationYaw * (float) Math.PI / 180.0F;
            float xRot = player.rotationPitch * (float) Math.PI / 180.0F;
            float xd = -MathHelper.sin(yRot) * MathHelper.cos(xRot);
            float yd = -MathHelper.sin(xRot);
            float zd = MathHelper.cos(yRot) * MathHelper.cos(xRot);
            float dist = MathHelper.sqrt_float(xd * xd + yd * yd + zd * zd);
            player.addVelocity(xd * riptideStrength / dist, yd * riptideStrength / dist, zd * riptideStrength / dist);
            Riptide.start(player, 20, 8.0F, stack);
            if (player.onGround) {
                player.moveEntity(0.0D, 1.1999999F, 0.0D);
            }
            if (!world.isRemote) {
                world.playSoundAtEntity(player, sound, 1.0F, 1.0F);
            }
        }
    }

    /** Takes a use but never the last one; nothing in creative. */
    public static void hurtWithoutBreaking(ItemStack stack, int amount, EntityPlayer player) {
        if (!stack.isItemStackDamageable() || player.capabilities.isCreativeMode) {
            return;
        }
        int unbreaking = EnchantmentHelper
            .getEnchantmentLevel(net.minecraft.enchantment.Enchantment.unbreaking.effectId, stack);
        Random r = player.getRNG();
        int taken = 0;
        for (int i = 0; i < amount; i++) {
            if (!EnchantmentDurability.negateDamage(stack, unbreaking, r)) {
                taken++;
            }
        }
        if (taken > 0) {
            stack.setItemDamage(Math.min(stack.getItemDamage() + taken, stack.getMaxDamage() - 1));
        }
    }

    /** ItemStack.consume's empty stack gone from its hand (the main hand's slot or Modern Poses' off hand). */
    private static void removeIfEmpty(EntityPlayer player, ItemStack stack) {
        if (stack.stackSize > 0) {
            return;
        }
        ItemStack[] inv = player.inventory.mainInventory;
        for (int i = 0; i < inv.length; i++) {
            if (inv[i] == stack) {
                inv[i] = null;
                return;
            }
        }
        if (ModernHands.offhandEnabled() && ModernHands.getOffhand(player) == stack) {
            ModernHands.setOffhand(player, null);
        }
    }
}
