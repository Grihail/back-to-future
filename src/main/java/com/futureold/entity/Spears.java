package com.futureold.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.futureold.FutureOld;
import com.futureold.item.EnchantmentLunge;
import com.futureold.item.ItemSpear;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.ObfuscationReflectionHelper;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Spear jab and charge on the server. */
public final class Spears {

    /** Per player: where it was last tick (1.7.10's server does not move players itself, it has no speed). */
    private static final Map<Entity, double[]> LAST = new WeakHashMap<>();
    /** Per player: whom the charge hit and when (LivingEntity.recentKineticEnemies). */
    private static final Map<EntityPlayer, Map<Entity, Long>> STABBED = new WeakHashMap<>();
    /** Per player: the tick of the last jab (the jab's cooldown, 26.3's attack strength). */
    private static final Map<EntityPlayer, Long> LAST_JAB = new WeakHashMap<>();

    public Spears() {}

    // ------------------------------------------------------------------ the jab

    /** The player's client jabbed (ServerboundPlayerActionPacket STAB). */
    public static void jab(EntityPlayerMP p) {
        ItemStack stack = p.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof ItemSpear) || p.isUsingItem()) {
            return;
        }
        ItemSpear spear = (ItemSpear) stack.getItem();
        long now = p.worldObj.getTotalWorldTime();
        Long last = LAST_JAB.get(p);
        if (last != null && now - last + 5 < spear.swingTicks(stack)) {
            return; // cannotAttackWithItem with a tolerance of 5
        }
        LAST_JAB.put(p, now);
        float damage = (float) p.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getAttributeValue();
        boolean hit = false;
        for (Entity e : along(p, 0.0D)) {
            hit |= stab(p, e, damage, true, true, false);
        }
        lunge(p, stack);
        if (hit) {
            p.worldObj.playSoundAtEntity(p, spear.sound("hit"), 1.0F, 1.0F);
        }
        p.worldObj.playSoundAtEntity(p, spear.sound("attack"), 1.0F, 1.0F);
        p.swingItem();
        if (stack.stackSize <= 0) {
            p.destroyCurrentEquippedItem();
        }
    }

    // ------------------------------------------------------------------ the charge

    public static void startCharge(EntityPlayer p) {
        STABBED.put(p, new HashMap<>());
    }

    /** Item.onUsingTick of a spear on the server. */
    public static void charge(EntityPlayer p, ItemStack stack, ItemSpear spear, int remaining) {
        Vec3 own = movement(p);
        int used = spear.getMaxItemUseDuration(stack) - remaining;
        if (used < spear.delayTicks(stack)) {
            return;
        }
        used -= spear.delayTicks(stack);
        Vec3 look = p.getLook(1.0F);
        double speed = look.dotProduct(own) * 20.0D;
        double base = p.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getBaseValue();
        Map<Entity, Long> stabbed = STABBED.computeIfAbsent(p, k -> new HashMap<>());
        long now = p.worldObj.getTotalWorldTime();
        boolean affected = false;
        for (Entity e : along(p, Math.max(0.0D, look.dotProduct(own)))) {
            if (e instanceof EntityDragonPart) {
                e = (Entity) ((EntityDragonPart) e).entityDragonObj;
            }
            Long when = stabbed.get(e);
            if (when != null && now - when < ItemSpear.CONTACT_COOLDOWN) {
                continue;
            }
            stabbed.put(e, now);
            double relative = Math.max(0.0D, speed - look.dotProduct(movement(e)) * 20.0D);
            boolean dismount = used <= spear.dismountTicks(stack) && speed >= spear.dismountThreshold();
            boolean knockback = used <= spear.knockbackTicks(stack) && speed >= spear.knockbackThreshold();
            boolean damage = used <= spear.damageTicks(stack) && relative >= spear.damageThreshold();
            if (dismount || knockback || damage) {
                float dealt = (float) base + MathHelper.floor_double(relative * spear.damageMultiplier());
                affected |= stab(p, e, dealt, damage, knockback, dismount);
            }
        }
        if (affected) {
            SignNet.sendKineticHit(p);
            int living = 0;
            for (Entity e : stabbed.keySet()) {
                if (e instanceof net.minecraft.entity.EntityLivingBase) {
                    living++;
                }
            }
            com.futureold.advancement.Triggers.spearMobs(p, living);
        }
        if (stack.stackSize <= 0) {
            p.clearItemInUse();
            p.destroyCurrentEquippedItem();
        }
    }

    // ------------------------------------------------------------------ mobs

    /** The entities each mob stabbed with its charge, and when (LivingEntity.recentKineticEnemies). */
    private static final Map<EntityLivingBase, Map<Entity, Long>> MOB_STABBED = new WeakHashMap<>();

    /** The mob raised its spear (a new charge, stabbed ones forgotten). */
    public static void startMobCharge(EntityLivingBase mob) {
        MOB_STABBED.put(mob, new HashMap<>());
    }

    /** A mob's spear charge: weaker and shorter than a player's; true if it hit anything. */
    public static boolean mobCharge(EntityLivingBase mob, ItemStack stack, ItemSpear spear, int ticksUsed) {
        int used = ticksUsed;
        if (used < spear.delayTicks(stack)) {
            return false;
        }
        used -= spear.delayTicks(stack);
        Vec3 look = mob.getLook(1.0F);
        Vec3 own = movement(mob);
        double speed = look.dotProduct(own) * 20.0D;
        double base = mob.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getBaseValue();
        Map<Entity, Long> stabbed = MOB_STABBED.computeIfAbsent(mob, k -> new HashMap<>());
        long now = mob.worldObj.getTotalWorldTime();
        float factor = 0.2F;
        boolean affected = false;
        for (Entity e : alongMob(mob)) {
            if (e instanceof EntityDragonPart) {
                e = (Entity) ((EntityDragonPart) e).entityDragonObj;
            }
            Long when = stabbed.get(e);
            if (when != null && now - when < ItemSpear.CONTACT_COOLDOWN) {
                continue;
            }
            stabbed.put(e, now);
            double relative = Math.max(0.0D, speed - look.dotProduct(movement(e)) * 20.0D);
            boolean dismount = used <= spear.dismountTicks(stack) && speed >= spear.dismountThreshold() * factor;
            boolean knockback = used <= spear.knockbackTicks(stack) && speed >= spear.knockbackThreshold() * factor;
            boolean damage = used <= spear.damageTicks(stack) && relative >= spear.damageThreshold() * factor;
            if (dismount || knockback || damage) {
                float dealt = (float) base + MathHelper.floor_double(relative * spear.damageMultiplier());
                affected |= mobStab(mob, e, dealt, damage, knockback, dismount);
            }
        }
        return affected;
    }

    /** ProjectileUtil.getHitEntitiesAlong for a mob: from 1 to 2.25 along its look, margin 0.125, not through blocks. */
    private static List<Entity> alongMob(EntityLivingBase mob) {
        double min = 2.0D * 0.5D, max = 4.5D * 0.5D, margin = 0.125D;
        Vec3 look = mob.getLook(1.0F);
        Vec3 eye = Vec3.createVectorHelper(mob.posX, mob.boundingBox.minY + mob.getEyeHeight(), mob.posZ);
        Vec3 from = eye.addVector(look.xCoord * min, look.yCoord * min, look.zCoord * min);
        Vec3 to = eye.addVector(look.xCoord * max, look.yCoord * max, look.zCoord * max);
        MovingObjectPosition block = mob.worldObj.func_147447_a(
            Vec3.createVectorHelper(eye.xCoord, eye.yCoord, eye.zCoord),
            Vec3.createVectorHelper(to.xCoord, to.yCoord, to.zCoord),
            false,
            true,
            false);
        if (block != null) {
            to = block.hitVec;
        }
        List<Entity> out = new ArrayList<>();
        AxisAlignedBB area = AxisAlignedBB
            .getBoundingBox(
                Math.min(eye.xCoord, to.xCoord),
                Math.min(eye.yCoord, to.yCoord),
                Math.min(eye.zCoord, to.zCoord),
                Math.max(eye.xCoord, to.xCoord),
                Math.max(eye.yCoord, to.yCoord),
                Math.max(eye.zCoord, to.zCoord))
            .expand(1.0D, 1.0D, 1.0D);
        for (Object o : mob.worldObj.getEntitiesWithinAABBExcludingEntity(mob, area)) {
            Entity e = (Entity) o;
            if (e.isDead || !e.canBeCollidedWith() || e instanceof EntityItem
                || e instanceof EntityLivingBase && ((EntityLivingBase) e).getHealth() <= 0.0F
                || mob.ridingEntity != null && mob.ridingEntity == e.ridingEntity) {
                continue;
            }
            AxisAlignedBB box = e.boundingBox.expand(margin, margin, margin);
            if (box.isVecInside(from) || box.calculateIntercept(from, to) != null) {
                out.add(e);
            }
        }
        return out;
    }

    /** A mob's spear stab: damage, knockback, dismount and fire aspect. */
    private static boolean mobStab(EntityLivingBase mob, Entity target, float base, boolean dealsDamage,
        boolean knockback, boolean dismount) {
        ItemStack weapon = mob.getHeldItem();
        DamageSource source = DamageSource.causeMobDamage(mob);
        float magic = target instanceof EntityLivingBase
            ? EnchantmentHelper.getEnchantmentModifierLiving(mob, (EntityLivingBase) target)
            : 0.0F;
        boolean affected = knockback;
        boolean hurt = dealsDamage && target.attackEntityFrom(source, base + magic);
        affected |= hurt;
        if (knockback) {
            float strength = 0.4F + EnchantmentHelper.getKnockbackModifier(mob, target instanceof EntityLivingBase
                ? (EntityLivingBase) target
                : mob);
            float yaw = mob.rotationYaw * (float) Math.PI / 180.0F;
            target.addVelocity(-MathHelper.sin(yaw) * strength * 0.5F, 0.1D, MathHelper.cos(yaw) * strength * 0.5F);
            target.velocityChanged = true;
        }
        if (dismount && target.ridingEntity != null) {
            affected = true;
            target.mountEntity(null);
        }
        if (target instanceof EntityLivingBase && weapon != null) {
            weapon.getItem()
                .hitEntity(weapon, (EntityLivingBase) target, mob);
        }
        if (hurt && target instanceof EntityLivingBase) {
            int fire = EnchantmentHelper.getFireAspectModifier(mob);
            if (fire > 0) {
                target.setFire(fire * 4);
            }
        }
        if (!affected) {
            return false;
        }
        mob.setLastAttacker(target);
        return true;
    }

    // ------------------------------------------------------------------ shared

    /** Its movement of the last tick, blocks (Entity.getKnownMovement). */
    static Vec3 movement(Entity e) {
        Entity root = e;
        if (!(e instanceof EntityPlayer)) {
            while (root.ridingEntity != null) {
                root = root.ridingEntity;
            }
        }
        if (root instanceof EntityPlayer) {
            double[] m = LAST.get(root);
            return m == null ? Vec3.createVectorHelper(0, 0, 0)
                : Vec3.createVectorHelper(m[3] - m[0], m[4] - m[1], m[5] - m[2]);
        }
        return Vec3.createVectorHelper(root.posX - root.prevPosX, root.posY - root.prevPosY, root.posZ - root.prevPosZ);
    }

    /** ProjectileUtil.getHitEntitiesAlong with the spears' AttackRange(2, 4.5, 2, 6.5, 0.125). */
    private static List<Entity> along(EntityPlayer p, double forward) {
        boolean creative = p.capabilities.isCreativeMode;
        double min = 2.0D, max = creative ? 6.5D : 4.5D, margin = 0.125D;
        Vec3 look = p.getLook(1.0F);
        Vec3 eye = Vec3.createVectorHelper(p.posX, p.boundingBox.minY + p.getEyeHeight(), p.posZ);
        if (p.worldObj.isRemote) {
            eye.yCoord = p.posY; // the own player's posY is its eye
        }
        Vec3 from = eye.addVector(look.xCoord * min, look.yCoord * min, look.zCoord * min);
        double reach = max + forward;
        Vec3 to = eye.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        MovingObjectPosition block = p.worldObj.func_147447_a(
            Vec3.createVectorHelper(eye.xCoord, eye.yCoord, eye.zCoord),
            Vec3.createVectorHelper(to.xCoord, to.yCoord, to.zCoord),
            false,
            true,
            false);
        if (block != null) {
            to = block.hitVec;
        }
        List<Entity> out = new ArrayList<>();
        AxisAlignedBB area = AxisAlignedBB
            .getBoundingBox(
                Math.min(eye.xCoord, to.xCoord),
                Math.min(eye.yCoord, to.yCoord),
                Math.min(eye.zCoord, to.zCoord),
                Math.max(eye.xCoord, to.xCoord),
                Math.max(eye.yCoord, to.yCoord),
                Math.max(eye.zCoord, to.zCoord))
            .expand(1.0D, 1.0D, 1.0D);
        for (Object o : p.worldObj.getEntitiesWithinAABBExcludingEntity(p, area)) {
            Entity e = (Entity) o;
            if (!canHit(p, e)) {
                continue;
            }
            AxisAlignedBB box = e.boundingBox.expand(margin, margin, margin);
            if (box.isVecInside(from) || box.calculateIntercept(from, to) != null) {
                out.add(e);
            }
        }
        return out;
    }

    /** PiercingWeapon.canHitEntity. */
    private static boolean canHit(EntityPlayer p, Entity e) {
        if (e.isDead || !e.canBeCollidedWith() || e instanceof EntityItem) {
            return false;
        }
        if (e instanceof EntityLivingBase && ((EntityLivingBase) e).getHealth() <= 0.0F) {
            return false;
        }
        if (e instanceof EntityPlayer && !p.canAttackPlayer((EntityPlayer) e)) {
            return false;
        }
        return p.ridingEntity == null || p.ridingEntity != e.ridingEntity;
    }

    /** Player.stabAttack. */
    private static boolean stab(EntityPlayer p, Entity target, float base, boolean dealsDamage, boolean knockback,
        boolean dismount) {
        if (!target.canAttackWithItem() || target.hitByEntity(p)) {
            return false;
        }
        ItemStack weapon = p.getHeldItem();
        DamageSource source = new EntityDamageSource("spear", p);
        float magic = target instanceof EntityLivingBase
            ? EnchantmentHelper.getEnchantmentModifierLiving(p, (EntityLivingBase) target)
            : 0.0F;
        float total = dealsDamage ? base + magic : 0.0F;
        boolean hurt = dealsDamage && target.attackEntityFrom(source, total);
        if (knockback) {
            float strength = 0.4F + EnchantmentHelper.getKnockbackModifier(p, (EntityLivingBase) p);
            float yaw = p.rotationYaw * (float) Math.PI / 180.0F;
            target.addVelocity(-MathHelper.sin(yaw) * strength * 0.5F, 0.1D, MathHelper.cos(yaw) * strength * 0.5F);
            target.velocityChanged = true;
        }
        boolean dismounted = false;
        if (dismount && target.ridingEntity != null) {
            target.mountEntity(null);
            dismounted = true;
        }
        if (!hurt && !knockback && !dismounted) {
            return false;
        }
        if (magic > 0.0F) {
            p.onEnchantmentCritical(target);
        }
        p.setLastAttacker(target);
        if (target instanceof EntityLivingBase) {
            int fire = EnchantmentHelper.getFireAspectModifier(p);
            if (fire > 0 && hurt) {
                target.setFire(fire * 4);
            }
            if (weapon != null) {
                weapon.hitEntity((EntityLivingBase) target, p);
            }
        }
        p.addExhaustion(0.1F);
        return true;
    }

    /** Lunge after a jab (enchantment/lunge.json: post_piercing_attack). */
    private static void lunge(EntityPlayerMP p, ItemStack stack) {
        int level = EnchantmentLunge.LUNGE == null ? 0
            : EnchantmentHelper.getEnchantmentLevel(EnchantmentLunge.LUNGE.effectId, stack);
        if (level <= 0 || p.ridingEntity != null || Elytra.isFlying(p) || p.isInWater()) {
            return;
        }
        if (!p.capabilities.isCreativeMode && p.getFoodStats()
            .getFoodLevel() < 7) {
            return;
        }
        stack.damageItem(1, p);
        p.addExhaustion(4.0F * level);
        Vec3 look = p.getLook(1.0F);
        float magnitude = 0.458F * level;
        SignNet.sendImpulse(p, look.xCoord * magnitude, look.zCoord * magnitude);
        p.worldObj.playSoundAtEntity(
            p,
            FutureOld.MOD_ID + ":item.spear.lunge_"
                + (1 + p.getRNG()
                    .nextInt(3)),
            1.0F,
            1.0F);
    }

    /** Each player's place this tick and the last (its speed). */
    @SubscribeEvent
    public void onPlayerTick(cpw.mods.fml.common.gameevent.TickEvent.PlayerTickEvent event) {
        EntityPlayer p = event.player;
        if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.START || p.worldObj.isRemote) {
            return;
        }
        double[] m = LAST.get(p);
        double[] next = new double[] { 0, 0, 0, p.posX, p.boundingBox.minY, p.posZ };
        if (m != null) {
            next[0] = m[3];
            next[1] = m[4];
            next[2] = m[5];
        } else {
            next[0] = p.posX;
            next[1] = p.boundingBox.minY;
            next[2] = p.posZ;
        }
        LAST.put(p, next);
    }

    /** Netherite spears do not burn (Item.Properties.fireResistant). */
    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (event.entity instanceof EntityItem) {
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack != null && stack.getItem() instanceof ItemSpear
                && "netherite_spear".equals(((ItemSpear) stack.getItem()).kind)) {
                ObfuscationReflectionHelper
                    .setPrivateValue(Entity.class, event.entity, true, "isImmuneToFire", "field_70178_ae");
            }
        }
    }

    /** The clients that see a player and the player itself. */
    public static List<EntityPlayerMP> watchers(EntityPlayer p) {
        List<EntityPlayerMP> out = new ArrayList<>();
        if (p instanceof EntityPlayerMP) {
            out.add((EntityPlayerMP) p);
        }
        if (p.worldObj instanceof WorldServer) {
            for (Object o : ((WorldServer) p.worldObj).getEntityTracker()
                .getTrackingPlayers(p)) {
                out.add((EntityPlayerMP) o);
            }
        }
        return out;
    }
}
