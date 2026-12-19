package com.futureold.entity;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.Explosion;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.world.ExplosionEvent;

import com.futureold.FutureOld;
import com.futureold.item.ItemShield;
import com.futureold.network.SignNet;
import com.grihail.modernposes.api.Hand;
import com.grihail.modernposes.api.ModernHands;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * What a raised shield does, 26.3's LivingEntity.applyItemBlocking with the shield's BlocksAttacks: from a quarter of
 * a second after it is raised it stops all the damage coming from the front half (the source's position against the
 * look, flat), except 26.3's bypasses_shield. Damage of 3 or more wears it by 1 + the damage. An axe in the attacker's
 * hand knocks it down for 5 seconds. While 26.3's invulnerable time runs after a hit a second hit is stopped without a
 * sound. The stopped hit does not push the player, and an arrow bounces off (1.7.10's for an attack that did nothing).
 * A hit of no damage is stopped only from a weapon of knocks_back_players_even_with_zero_damage (a snowball), without
 * the stat and the wear (26.4's applyItemBlocking).
 */
public final class Shields {

    /** BlocksAttacks.blockDelaySeconds 0.25. */
    private static final int BLOCK_DELAY = 5;
    /** The attacker's axe: 5 seconds (LivingEntity.getSecondsToDisableBlocking). */
    private static final int DISABLE_TICKS = 100;
    /** ItemDamageFunction(3, 1, 1). */
    private static final float WEAR_THRESHOLD = 3.0F;
    /** DamageReduction.horizontalBlockingAngle 90: to either side of the look. */
    private static final double BLOCK_ANGLE = Math.PI / 2.0D;
    /** 26.3's tag bypasses_shield, by 1.7.10's and the mod's names; the rest of it is isUnblockable. */
    private static final Set<String> BYPASS = new HashSet<>(
        Arrays.asList(
            "cactus",
            "campfire",
            "anvil",
            "fallingStalactite",
            "stalagmite",
            "hotFloor",
            "inFire",
            "lava",
            "lightningBolt",
            "sweetBerryBush",
            "dryOut",
            com.futureold.entity.SulfurCubes.HOT));

    /** Tick of the world the shield is down until, per player (each side its own). */
    private static final Map<EntityPlayer, Long> COOLDOWN = new WeakHashMap<>();

    /** Client: the server just knocked the own shield down, for so many ticks (from the network thread). */
    public static volatile int clientDisabled;

    /** The explosion going on: where its damage comes from (1.7.10's source does not say). */
    private static Explosion explosion;

    /**
     * DamageSource.getWeaponItem in the item tag knocks_back_players_even_with_zero_damage (a snowball): a thrown
     * projectile's weapon is its item, and 1.7.10's snowball, a vanilla one's or a snow golem's, is the snowball's.
     * Such a hit of no damage still hurts a player (Player.hurtServer, MixinEntityPlayer), so it knocks them back.
     */
    public static boolean knocksBackPlayers(DamageSource source) {
        return source.getSourceOfDamage() instanceof net.minecraft.entity.projectile.EntitySnowball;
    }

    public static boolean onCooldown(EntityPlayer p) {
        Long until = COOLDOWN.get(p);
        return until != null && until > p.worldObj.getTotalWorldTime();
    }

    /** How much of the cooldown is left, 0..1 (the slot's sweep). */
    public static float cooldownLeft(EntityPlayer p) {
        Long until = COOLDOWN.get(p);
        if (until == null) {
            return 0.0F;
        }
        long left = until - p.worldObj.getTotalWorldTime();
        return left <= 0 ? 0.0F : Math.min(1.0F, (float) left / DISABLE_TICKS);
    }

    public static void setCooldown(EntityPlayer p, int ticks) {
        COOLDOWN.put(p, p.worldObj.getTotalWorldTime() + ticks);
    }

    private static boolean bypasses(DamageSource source) {
        return source.isUnblockable() || BYPASS.contains(source.damageType);
    }

    /** The angle between the look and the source, flat; PI when the source has no place (26.3's fallback). */
    private static double angle(EntityPlayer p, DamageSource source) {
        double x, z;
        Entity direct = source.getSourceOfDamage();
        if (direct != null) {
            x = direct.posX;
            z = direct.posZ;
        } else if (source.isExplosion() && explosion != null) {
            x = explosion.explosionX;
            z = explosion.explosionZ;
        } else {
            return Math.PI;
        }
        double dx = x - p.posX, dz = z - p.posZ;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4D) {
            return Math.PI / 2.0D; // (0, 0).normalize is no direction: its dot with the look is 0
        }
        float yaw = p.rotationYawHead * (float) Math.PI / 180.0F;
        double lookX = -MathHelper.sin(yaw), lookZ = MathHelper.cos(yaw);
        return Math.acos(Math.max(-1.0D, Math.min(1.0D, (dx * lookX + dz * lookZ) / len)));
    }

    /**
     * LivingEntity.applyItemBlocking, asked by code of its own (a goat's ram, for its knockback): the damage a player's
     * raised shield takes from the source (all of it, facing it), the shield worn by it.
     */
    public static float applyItemBlocking(EntityLivingBase target, DamageSource source, float damage) {
        if (damage <= 0.0F || !(target instanceof EntityPlayer) || target.worldObj.isRemote) {
            return 0.0F;
        }
        EntityPlayer p = (EntityPlayer) target;
        ItemStack shield = ((com.futureold.mixins.early.AccessorEntityPlayer) p).futureold$itemInUse();
        if (shield == null || !(shield.getItem() instanceof ItemShield)
            || useTicks(p, shield) < BLOCK_DELAY
            || bypasses(source)
            || angle(p, source) > BLOCK_ANGLE) {
            return 0.0F;
        }
        wear(p, shield, damage);
        return damage;
    }

    /** EntityPlayer.getItemInUseDuration(), which a dedicated server does not have. */
    private static int useTicks(EntityPlayer p, ItemStack using) {
        return using.getMaxItemUseDuration() - ((com.futureold.mixins.early.AccessorEntityPlayer) p).futureold$itemInUseCount();
    }

    /** ExplosionEvent.Detonate comes right before the explosion's damage. */
    @SubscribeEvent
    public void onDetonate(ExplosionEvent.Detonate event) {
        explosion = event.explosion;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        explosion = null;
    }

    @SubscribeEvent
    public void onAttack(LivingAttackEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer) || event.entityLiving.worldObj.isRemote
            || event.ammount <= 0.0F && !knocksBackPlayers(event.source)) {
            return;
        }
        EntityPlayer p = (EntityPlayer) event.entityLiving;
        ItemStack shield = ((com.futureold.mixins.early.AccessorEntityPlayer) p).futureold$itemInUse();
        if (shield == null || !(shield.getItem() instanceof ItemShield)
            || useTicks(p, shield) < BLOCK_DELAY
            || bypasses(event.source)
            || p.isEntityInvulnerable()
            || p.capabilities.disableDamage && !event.source.canHarmInCreative()
            || angle(p, event.source) > BLOCK_ANGLE) {
            return;
        }
        event.setCanceled(true);
        // hurtServer's entity_hurt_player of a blow all blocked
        com.futureold.advancement.Triggers.entityHurtPlayer(p, event.source, event.ammount, 0.0F, true);
        if (event.ammount > 0.0F) {
            wear(p, shield, event.ammount);
        }
        if (p.hurtResistantTime <= p.maxHurtResistantTime / 2) {
            p.hurtResistantTime = p.maxHurtResistantTime;
            p.worldObj.playSoundEffect(
                p.posX,
                p.posY,
                p.posZ,
                FutureOld.MOD_ID + ":item.shield.block",
                1.0F,
                0.8F + p.worldObj.rand.nextFloat() * 0.4F);
        }
        Entity direct = event.source.getSourceOfDamage();
        if (!event.source.isProjectile() && direct instanceof EntityLivingBase) {
            ItemStack weapon = ((EntityLivingBase) direct).getHeldItem();
            // getSecondsToDisableBlocking: an axe's, and the warden's own 5 s
            if (weapon != null && weapon.getItem() instanceof ItemAxe || direct instanceof EntityWarden) {
                disable(p);
            }
            // blockUsingItem: the attacker's blockedByItem (a hoglin's and a zoglin's throw, a ravager's stun)
            if (direct instanceof HoglinBase) {
                ((HoglinBase) direct).blockedByItem(p);
            } else if (direct instanceof EntityRavager) {
                ((EntityRavager) direct).blockedByItem(p);
            }
        }
    }

    /** BlocksAttacks.hurtBlockingItem: the stat, the wear; a shield worn out leaves the hand. */
    private static void wear(EntityPlayer p, ItemStack shield, float damage) {
        p.addStat(StatList.objectUseStats[Item.getIdFromItem(shield.getItem())], 1);
        if (damage < WEAR_THRESHOLD) {
            return;
        }
        Hand hand = ModernHands.usedHand(p);
        shield.damageItem(MathHelper.floor_float(1.0F + damage), p);
        if (shield.stackSize <= 0 && hand != null) {
            ModernHands.setHeld(p, hand, null);
            ForgeEventFactory.onPlayerDestroyItem(p, shield);
            p.clearItemInUse();
        }
    }

    /** BlocksAttacks.disable: down for the cooldown, with the shield's break sound. */
    private static void disable(EntityPlayer p) {
        setCooldown(p, DISABLE_TICKS);
        p.clearItemInUse();
        p.worldObj.playSoundEffect(
            p.posX,
            p.posY,
            p.posZ,
            FutureOld.MOD_ID + ":item.shield.break",
            0.8F,
            0.8F + p.worldObj.rand.nextFloat() * 0.4F);
        if (p instanceof EntityPlayerMP) {
            SignNet.sendShieldDown((EntityPlayerMP) p, DISABLE_TICKS);
        }
    }
}
