package com.futureold.entity;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.event.world.BlockEvent;

import com.futureold.item.ItemTrident;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Riptide spin attack: hits the first living thing in its path, then bounces back. */
public final class Riptide {

    private static final UUID SPIN_DAMAGE = UUID.fromString("5b1e0f0e-7a6d-4c2b-9b8c-3f6a2d1e4c70");

    /** One player's spin. */
    private static final class Spin {

        int ticks;
        float damage;
        ItemStack item;
        AxisAlignedBB lastBox;
    }

    private static final Map<EntityPlayer, Spin> SPINS = new WeakHashMap<>();

    private static Spin of(EntityPlayer p) {
        synchronized (SPINS) {
            Spin s = SPINS.get(p);
            if (s == null) {
                s = new Spin();
                SPINS.put(p, s);
            }
            return s;
        }
    }

    /** Entity.isInWaterOrRain: in water, or rain falls at the feet or the head (1.7.10's isWet). */
    public static boolean isInWaterOrRain(Entity e) {
        return e.isWet();
    }

    /** Player.startAutoSpinAttack. */
    public static void start(EntityPlayer p, int ticks, float damage, ItemStack item) {
        if (!p.worldObj.isRemote) {
            ShoulderParrots.removeEntitiesOnShoulder(p);
        }
        Spin s = of(p);
        s.ticks = ticks;
        s.damage = damage;
        s.item = item;
    }

    /** LivingEntity.isAutoSpinAttack, as this side knows it. */
    public static boolean isSpinning(EntityPlayer p) {
        synchronized (SPINS) {
            Spin s = SPINS.get(p);
            return s != null && s.ticks > 0;
        }
    }

    /** The spin's tick (aiStep's "push" part), after the player moved. */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // a client starts only its own player's spin (others' come as their pose)
        EntityPlayer p = event.player;
        Spin s;
        synchronized (SPINS) {
            s = SPINS.get(p);
        }
        if (s == null) {
            return;
        }
        AxisAlignedBB now = p.boundingBox.copy();
        AxisAlignedBB before = s.lastBox == null ? now : s.lastBox;
        s.lastBox = now;
        if (s.ticks > 0) {
            s.ticks--;
            check(p, s, before, now);
        }
    }

    /** checkAutoSpinAttack. */
    private static void check(EntityPlayer p, Spin s, AxisAlignedBB old, AxisAlignedBB current) {
        AxisAlignedBB minmax = AxisAlignedBB.getBoundingBox(
            Math.min(old.minX, current.minX),
            Math.min(old.minY, current.minY),
            Math.min(old.minZ, current.minZ),
            Math.max(old.maxX, current.maxX),
            Math.max(old.maxY, current.maxY),
            Math.max(old.maxZ, current.maxZ));
        boolean any = false;
        for (Object o : p.worldObj.getEntitiesWithinAABBExcludingEntity(p, minmax)) {
            any = true;
            if (o instanceof EntityLivingBase) {
                if (!p.worldObj.isRemote) {
                    attack(p, s, (EntityLivingBase) o);
                }
                s.ticks = 0;
                p.motionX *= -0.2D;
                p.motionY *= -0.2D;
                p.motionZ *= -0.2D;
                break;
            }
        }
        if (!any && p.isCollidedHorizontally) {
            s.ticks = 0;
        }
        if (s.ticks <= 0) {
            s.damage = 0.0F;
            s.item = null;
        }
    }

    /** Player.doAutoAttackOnTouch: Player.attack with the spin's damage for the attack damage (strength left out). */
    private static void attack(EntityPlayer p, Spin s, EntityLivingBase target) {
        IAttributeInstance a = p.getEntityAttribute(SharedMonsterAttributes.attackDamage);
        AttributeModifier spin = new AttributeModifier(SPIN_DAMAGE, "Riptide spin", s.damage - a.getAttributeValue(), 0);
        a.applyModifier(spin);
        try {
            p.attackTargetEntityWithCurrentItem(target);
        } finally {
            a.removeModifier(spin);
        }
    }

    /** canDestroyBlocksInCreative false: a creative player with a trident or a mace breaks nothing (server's side). */
    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent event) {
        EntityPlayer p = event.getPlayer();
        if (p != null && p.capabilities.isCreativeMode
            && p.getHeldItem() != null
            && (p.getHeldItem()
                .getItem() instanceof ItemTrident
                || p.getHeldItem()
                    .getItem() instanceof com.futureold.item.ItemMace)) {
            event.setCanceled(true);
        }
    }
}
