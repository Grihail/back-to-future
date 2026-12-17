package com.futureold.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FixedIds;
import com.futureold.FutureOld;
import com.futureold.entity.Arrows;
import com.futureold.entity.EntityModFirework;
import com.futureold.entity.EntityModPiglin;
import com.grihail.modernposes.api.ModernHands;

/**
 * 26.3's crossbow without the item (item/ItemCrossbow): its enchantments (enchantment/*.json, for the crossbow only:
 * enchantable/crossbow) and the shooting of CrossbowItem and ProjectileWeaponItem, which players and mobs (the piglin,
 * CrossbowAttackMob) share:
 * <ul>
 * <li>Multishot (I, weight 2, cost 20 to 50; not with Piercing: exclusive_set/crossbow): projectile_count +2 (three
 * drawn, the two more free copies only creative players pick up) and projectile_spread 10 degrees;</li>
 * <li>Piercing (I to IV, weight 10, cost 1 + 10 a level to 50): projectile_piercing of its level, an arrow goes through
 * that many entities more (MixinEntityArrow);</li>
 * <li>Quick Charge (I to III, weight 5, cost 12 + 20 a level to 50): crossbow_charge_time 0.25 s less a level, and its
 * charging sounds (quick_charge_1 to 3 at the start, loading_end at the end, none in the middle).</li>
 * </ul>
 * Their ids (FixedIds) are the first free ones from 90 (1.7.10's enchantments are numbered), after the trident's.
 * <p>
 * The charged projectiles (DataComponents.CHARGED_PROJECTILES) are the item's "ChargedProjectiles": each a stack, a
 * free copy marked "Intangible" (DataComponents.INTANGIBLE_PROJECTILE).
 */
public final class Crossbows {

    /** CrossbowItem's numbers. */
    public static final float MAX_CHARGE_DURATION = 1.25F;
    public static final float ARROW_POWER = 3.15F;
    public static final float FIREWORK_POWER = 1.6F;
    public static final float MOB_ARROW_POWER = 1.6F;
    public static final int DEFAULT_RANGE = 8;

    public static final String TAG = "ChargedProjectiles";
    private static final String INTANGIBLE = "Intangible";

    public static Enchantment MULTISHOT;
    public static Enchantment PIERCING;
    public static Enchantment QUICK_CHARGE;

    private Crossbows() {}

    /** Call in pre-init after the trident's (before a world's enchanted items are read). */
    public static void register() {
        MULTISHOT = create(Kind.MULTISHOT);
        PIERCING = create(Kind.PIERCING);
        QUICK_CHARGE = create(Kind.QUICK_CHARGE);
    }

    private static Enchantment create(Kind kind) {
        int id = FixedIds.enchantment(kind.name);
        return id < 0 ? null : new CrossbowEnchantment(id, kind);
    }

    private enum Kind {

        MULTISHOT("multishot", 2, 1, 20, 0, 50, 0),
        PIERCING("piercing", 10, 4, 1, 10, 50, 0),
        QUICK_CHARGE("quick_charge", 5, 3, 12, 20, 50, 0);

        final String name;
        final int weight, maxLevel, minBase, minPerLevel, maxBase, maxPerLevel;

        Kind(String name, int weight, int maxLevel, int minBase, int minPerLevel, int maxBase, int maxPerLevel) {
            this.name = name;
            this.weight = weight;
            this.maxLevel = maxLevel;
            this.minBase = minBase;
            this.minPerLevel = minPerLevel;
            this.maxBase = maxBase;
            this.maxPerLevel = maxPerLevel;
        }
    }

    private static final class CrossbowEnchantment extends Enchantment {

        private final Kind kind;

        CrossbowEnchantment(int id, Kind kind) {
            super(id, kind.weight, EnumEnchantmentType.all);
            this.kind = kind;
            setName(FutureOld.MOD_ID + "." + kind.name);
        }

        @Override
        public int getMaxLevel() {
            return this.kind.maxLevel;
        }

        @Override
        public int getMinEnchantability(int level) {
            return this.kind.minBase + (level - 1) * this.kind.minPerLevel;
        }

        @Override
        public int getMaxEnchantability(int level) {
            return this.kind.maxBase + (level - 1) * this.kind.maxPerLevel;
        }

        /** supported_items: enchantable/crossbow. */
        @Override
        public boolean canApply(ItemStack stack) {
            return stack.getItem() instanceof ItemCrossbow;
        }

        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack) {
            return canApply(stack);
        }

        /** exclusive_set/crossbow: Multishot and Piercing. */
        @Override
        public boolean canApplyTogether(Enchantment other) {
            if (other == this) {
                return false;
            }
            if (this.kind == Kind.MULTISHOT && other == PIERCING || this.kind == Kind.PIERCING && other == MULTISHOT) {
                return false;
            }
            return super.canApplyTogether(other);
        }
    }

    public static int level(Enchantment e, ItemStack stack) {
        return e == null || stack == null ? 0 : EnchantmentHelper.getEnchantmentLevel(e.effectId, stack);
    }

    // ------------------------------------------------------------------ the enchantments' effects

    /** EnchantmentHelper.modifyCrossbowChargingTime: 1.25 s, a quarter less a level of Quick Charge, not below 0. */
    public static float chargeTime(ItemStack crossbow) {
        int quick = level(QUICK_CHARGE, crossbow);
        return Math.max(0.0F, MAX_CHARGE_DURATION + (quick > 0 ? -0.25F * quick : 0.0F));
    }

    /** CrossbowItem.getChargeDuration: the charge time in ticks (floored). */
    public static int chargeDuration(ItemStack crossbow) {
        return MathHelper.floor_float(chargeTime(crossbow) * 20.0F);
    }

    /** processProjectileCount: one, two more a level of Multishot. */
    static int projectileCount(ItemStack crossbow) {
        int multishot = level(MULTISHOT, crossbow);
        return 1 + (multishot > 0 ? 2 + 2 * (multishot - 1) : 0);
    }

    /** processProjectileSpread: 0, 10 degrees more a level of Multishot. */
    static float projectileSpread(ItemStack crossbow) {
        int multishot = level(MULTISHOT, crossbow);
        return multishot > 0 ? 10.0F + 10.0F * (multishot - 1) : 0.0F;
    }

    /** getPiercingCount: Piercing's level. */
    static int piercing(ItemStack crossbow) {
        return level(PIERCING, crossbow);
    }

    /** The charging sounds (CrossbowItem.ChargingSounds): start, middle (or null) and end, by Quick Charge's level. */
    static String[] chargingSounds(ItemStack crossbow) {
        int quick = level(QUICK_CHARGE, crossbow);
        String base = FutureOld.MOD_ID + ":item.crossbow.";
        if (quick <= 0) {
            return new String[] { base + "loading_start", base + "loading_middle", base + "loading_end" };
        }
        return new String[] { base + "quick_charge_" + Math.min(quick, 3), null, base + "loading_end" };
    }

    // ------------------------------------------------------------------ the charged projectiles

    /** ChargedProjectiles: the stacks in it (copies), free ones marked. */
    public static List<ItemStack> charged(ItemStack crossbow) {
        List<ItemStack> out = new ArrayList<>();
        if (crossbow == null || !crossbow.hasTagCompound() || !crossbow.getTagCompound()
            .hasKey(TAG, 9)) {
            return out;
        }
        NBTTagList list = crossbow.getTagCompound()
            .getTagList(TAG, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            ItemStack s = ItemStack.loadItemStackFromNBT(t);
            if (s != null) {
                if (t.getBoolean(INTANGIBLE)) {
                    markIntangible(s);
                }
                out.add(s);
            }
        }
        return out;
    }

    public static boolean isCharged(ItemStack crossbow) {
        return crossbow != null && crossbow.hasTagCompound()
            && crossbow.getTagCompound()
                .getTagList(TAG, 10)
                .tagCount() > 0;
    }

    /** ChargedProjectiles.contains(Items.FIREWORK_ROCKET). */
    public static boolean chargedWithRocket(ItemStack crossbow) {
        for (ItemStack s : charged(crossbow)) {
            if (s.getItem() == Items.fireworks) {
                return true;
            }
        }
        return false;
    }

    /** set(CHARGED_PROJECTILES, ...): the projectiles kept (none: the tag gone). */
    public static void setCharged(ItemStack crossbow, List<ItemStack> projectiles) {
        if (projectiles.isEmpty()) {
            if (crossbow.hasTagCompound()) {
                crossbow.getTagCompound()
                    .removeTag(TAG);
                if (crossbow.getTagCompound()
                    .hasNoTags()) {
                    crossbow.setTagCompound(null);
                }
            }
            return;
        }
        NBTTagList list = new NBTTagList();
        for (ItemStack s : projectiles) {
            if (s == null || s.stackSize <= 0) {
                continue;
            }
            boolean intangible = isIntangible(s);
            ItemStack plain = s.copy();
            unmarkIntangible(plain);
            NBTTagCompound t = plain.writeToNBT(new NBTTagCompound());
            if (intangible) {
                t.setBoolean(INTANGIBLE, true);
            }
            list.appendTag(t);
        }
        if (!crossbow.hasTagCompound()) {
            crossbow.setTagCompound(new NBTTagCompound());
        }
        crossbow.getTagCompound()
            .setTag(TAG, list);
    }

    /** The marker of a free projectile while it is drawn and shot (taken off when it is kept or picked up). */
    private static final String MARK = "futureold:intangible";

    static void markIntangible(ItemStack s) {
        if (!s.hasTagCompound()) {
            s.setTagCompound(new NBTTagCompound());
        }
        s.getTagCompound()
            .setBoolean(MARK, true);
    }

    static boolean isIntangible(ItemStack s) {
        return s.hasTagCompound() && s.getTagCompound()
            .getBoolean(MARK);
    }

    static void unmarkIntangible(ItemStack s) {
        if (s.hasTagCompound()) {
            s.getTagCompound()
                .removeTag(MARK);
            if (s.getTagCompound()
                .hasNoTags()) {
                s.setTagCompound(null);
            }
        }
    }

    // ------------------------------------------------------------------ the ammunition (getProjectile)

    /** Where a projectile is: a hand, an inventory slot, or none (a new one: creative's, a mob's arrow). */
    static final class Ammo {

        static final int MAIN = -1;
        static final int OFF = -2;
        static final int NEW = -3;
        final ItemStack stack;
        final int slot;

        Ammo(ItemStack stack, int slot) {
            this.stack = stack;
            this.slot = slot;
        }
    }

    /** CrossbowItem.getSupportedHeldProjectiles: an arrow or a rocket. */
    static boolean heldSupported(ItemStack s) {
        return Arrows.isArrow(s) || s != null && s.getItem() == Items.fireworks;
    }

    /**
     * getProjectile: a player's (Player.getProjectile: the off hand's, then the main hand's arrow or rocket, else the
     * first arrow in the inventory, else in creative a plain arrow) or a mob's (Monster.getProjectile: its hands', else
     * a plain arrow). Null: none.
     */
    static Ammo projectile(EntityLivingBase holder, ItemStack weapon) {
        if (holder instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) holder;
            ItemStack off = ModernHands.offhandEnabled() ? ModernHands.getOffhand(p) : null;
            if (off != weapon && heldSupported(off)) {
                return new Ammo(off, Ammo.OFF);
            }
            ItemStack main = p.getHeldItem();
            if (main != weapon && heldSupported(main)) {
                return new Ammo(main, Ammo.MAIN);
            }
            ItemStack[] inv = p.inventory.mainInventory;
            for (int i = 0; i < inv.length; i++) {
                if (Arrows.isArrow(inv[i])) {
                    return new Ammo(inv[i], i);
                }
            }
            return p.capabilities.isCreativeMode ? new Ammo(new ItemStack(Items.arrow), Ammo.NEW) : null;
        }
        ItemStack off = holder instanceof EntityModPiglin ? ((EntityModPiglin) holder).getOffhand() : null;
        if (off != weapon && heldSupported(off)) {
            return new Ammo(off, Ammo.OFF);
        }
        ItemStack main = holder.getHeldItem();
        if (main != weapon && heldSupported(main)) {
            return new Ammo(main, Ammo.MAIN);
        }
        return new Ammo(new ItemStack(Items.arrow), Ammo.NEW);
    }

    /** hasInfiniteMaterials: a creative player. */
    private static boolean infinite(EntityLivingBase holder) {
        return holder instanceof EntityPlayer && ((EntityPlayer) holder).capabilities.isCreativeMode;
    }

    /**
     * ProjectileWeaponItem.draw: the projectiles to load (one, three with Multishot; those after the first free),
     * each by useAmmo: one taken from the stack (a free copy if infinite), none if there is not enough.
     */
    static List<ItemStack> draw(ItemStack weapon, Ammo ammo, EntityLivingBase shooter) {
        List<ItemStack> drawn = new ArrayList<>();
        if (ammo == null || ammo.stack == null || ammo.stack.stackSize <= 0) {
            return drawn;
        }
        int count = shooter.worldObj.isRemote ? 1 : projectileCount(weapon);
        ItemStack copy = ammo.stack.copy();
        for (int i = 0; i < count; i++) {
            ItemStack d = useAmmo(i == 0 ? ammo : new Ammo(copy, Ammo.NEW), shooter, i > 0);
            if (d != null) {
                drawn.add(d);
            }
        }
        return drawn;
    }

    /** ProjectileWeaponItem.useAmmo. */
    private static ItemStack useAmmo(Ammo ammo, EntityLivingBase holder, boolean forceInfinite) {
        int ammoToUse = !forceInfinite && !infinite(holder) && !holder.worldObj.isRemote ? 1 : 0;
        if (ammoToUse > ammo.stack.stackSize) {
            return null;
        }
        if (ammoToUse == 0) {
            ItemStack copy = ammo.stack.copy();
            copy.stackSize = 1;
            markIntangible(copy);
            return copy;
        }
        ItemStack used = ammo.stack.splitStack(ammoToUse);
        if (ammo.stack.stackSize <= 0 && holder instanceof EntityPlayer) {
            remove((EntityPlayer) holder, ammo);
        }
        return used;
    }

    /** Inventory.removeItem of an emptied stack (a hand's, a slot's). */
    private static void remove(EntityPlayer p, Ammo ammo) {
        if (ammo.slot == Ammo.OFF) {
            ModernHands.setOffhand(p, null);
        } else if (ammo.slot == Ammo.MAIN) {
            p.inventory.mainInventory[p.inventory.currentItem] = null;
        } else if (ammo.slot >= 0) {
            p.inventory.mainInventory[ammo.slot] = null;
        }
    }

    /** CrossbowItem.tryLoadProjectiles: drawn and kept in the crossbow, if any. */
    static boolean tryLoadProjectiles(EntityLivingBase shooter, ItemStack crossbow) {
        List<ItemStack> drawn = draw(crossbow, projectile(shooter, crossbow), shooter);
        if (drawn.isEmpty()) {
            return false;
        }
        setCharged(crossbow, drawn);
        return true;
    }

    // ------------------------------------------------------------------ shooting

    /**
     * CrossbowItem.performShooting (server): the charged projectiles taken out and shot (ProjectileWeaponItem.shoot,
     * a player's as crits), at the target given (a mob's) or along the look. Then the shooter's
     * onCrossbowAttackPerformed is the caller's.
     */
    public static void performShooting(World world, EntityLivingBase shooter, ItemStack weapon, float power,
        float uncertainty, EntityLivingBase targetOverride) {
        if (world.isRemote) {
            return;
        }
        List<ItemStack> projectiles = charged(weapon);
        setCharged(weapon, new ArrayList<>());
        if (!projectiles.isEmpty()) {
            shoot(world, shooter, weapon, projectiles, power, uncertainty, shooter instanceof EntityPlayer,
                targetOverride);
            if (shooter instanceof EntityPlayer) {
                com.futureold.advancement.Triggers.item((EntityPlayer) shooter, "shot_crossbow", weapon);
            }
        }
    }

    /**
     * CrossbowAttackMob.performCrossbowAttack: the crossbow in its hand shoots at its target with the inaccuracy of
     * RangedAttackMob (14 less 4 a level of difficulty). The mob's onCrossbowAttackPerformed (noActionTime 0: 1.7.10's
     * entityAge) is the caller's.
     */
    public static void performMobAttack(net.minecraft.entity.EntityLiving mob, float power,
        EntityLivingBase target) {
        ItemStack held = mob.getHeldItem();
        if (held != null && held.getItem() instanceof ItemCrossbow) {
            performShooting(
                mob.worldObj,
                mob,
                held,
                power,
                14 - mob.worldObj.difficultySetting.getDifficultyId() * 4,
                target);
        }
    }

    /** getShootingPower: a rocket's 1.6, an arrow's 3.15. */
    static float shootingPower(ItemStack crossbow) {
        return chargedWithRocket(crossbow) ? FIREWORK_POWER : ARROW_POWER;
    }

    /**
     * ProjectileWeaponItem.shoot: the projectiles fanned out over the spread (the first straight, then one to each
     * side in turn), each costing the crossbow a use (a rocket three: getDurabilityUse), stopping when it breaks.
     */
    private static void shoot(World world, EntityLivingBase shooter, ItemStack weapon, List<ItemStack> projectiles,
        float power, float uncertainty, boolean isCrit, EntityLivingBase targetOverride) {
        float maxAngle = projectileSpread(weapon);
        float angleStep = projectiles.size() == 1 ? 0.0F : 2.0F * maxAngle / (projectiles.size() - 1);
        float angleOffset = (projectiles.size() - 1) % 2 * angleStep / 2.0F;
        float direction = 1.0F;
        for (int i = 0; i < projectiles.size(); i++) {
            ItemStack projectile = projectiles.get(i);
            if (projectile == null || projectile.stackSize <= 0) {
                continue;
            }
            float angle = angleOffset + direction * ((i + 1) / 2) * angleStep;
            direction = -direction;
            Entity entity = createProjectile(world, shooter, weapon, projectile, isCrit);
            shootProjectile(shooter, entity, i, power, uncertainty, angle, targetOverride);
            world.spawnEntityInWorld(entity);
            weapon.damageItem(projectile.getItem() == Items.fireworks ? 3 : 1, shooter);
            if (weapon.stackSize <= 0) {
                broken(shooter, weapon);
                break;
            }
        }
    }

    /** The broken crossbow gone from its hand (hurtAndBreak's onBreak). */
    private static void broken(EntityLivingBase shooter, ItemStack weapon) {
        if (shooter instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) shooter;
            ItemStack[] inv = p.inventory.mainInventory;
            for (int i = 0; i < inv.length; i++) {
                if (inv[i] == weapon) {
                    inv[i] = null;
                    return;
                }
            }
            if (ModernHands.offhandEnabled() && ModernHands.getOffhand(p) == weapon) {
                ModernHands.setOffhand(p, null);
            }
        } else if (shooter.getHeldItem() == weapon) {
            shooter.setCurrentItemOrArmor(0, null);
        } else if (shooter instanceof EntityModPiglin && ((EntityModPiglin) shooter).getOffhand() == weapon) {
            ((EntityModPiglin) shooter).setOffhand(null);
        }
    }

    /**
     * CrossbowItem.createProjectile: a rocket shot at an angle from the eyes 0.15 down, else the arrow of the item
     * (ArrowItem.createArrow: from the eyes 0.1 down, the weapon's Piercing) with the crossbow's hit sound, a crit when
     * a player shoots; a free one only creative players pick up.
     */
    private static Entity createProjectile(World world, EntityLivingBase shooter, ItemStack weapon,
        ItemStack projectile, boolean isCrit) {
        boolean intangible = isIntangible(projectile);
        ItemStack item = projectile.copy();
        unmarkIntangible(item);
        if (item.getItem() == Items.fireworks) {
            return EntityModFirework
                .shotAtAngle(world, shooter.posX, eyeY(shooter) - 0.15D, shooter.posZ, item, shooter);
        }
        EntityArrow arrow = Arrows.create(world, shooter, 1.0F, Arrows.isArrow(item) ? item : new ItemStack(Items.arrow));
        arrow.setPosition(shooter.posX, eyeY(shooter) - 0.1D, shooter.posZ);
        arrow.canBePickedUp = intangible ? 2 : shooter instanceof EntityPlayer ? 1 : 0;
        if (isCrit) {
            arrow.setIsCritical(true);
        }
        Arrows.Tippable t = (Arrows.Tippable) arrow;
        t.futureold$setHitSound(FutureOld.MOD_ID + ":item.crossbow.hit");
        t.futureold$setWeapon(weapon.copy());
        int pierce = piercing(weapon);
        if (pierce > 0) {
            t.futureold$setPierceLevel(pierce);
        }
        // Power and Flame, as ItemBow's (not 26.3's crossbow)
        int power = level(Enchantment.power, weapon);
        if (power > 0) {
            arrow.setDamage(arrow.getDamage() + power * 0.5D + 0.5D);
        }
        if (level(Enchantment.flame, weapon) > 0) {
            arrow.setFire(100);
        }
        return arrow;
    }

    /** Entity.getEyePosition's y: a player's by its Modern Poses pose (as the thrown trident's). */
    static double eyeY(EntityLivingBase e) {
        if (e instanceof EntityPlayer) {
            com.grihail.modernposes.api.PoseSize pose = com.grihail.modernposes.api.ModernPoses.pose(e);
            return e.boundingBox.minY + (pose != null ? pose.eye : 1.62F);
        }
        return e.boundingBox.minY + e.getEyeHeight();
    }

    /**
     * CrossbowItem.shootProjectile: at the target (its third of the height up, 0.2 a block of distance higher) turned
     * by the angle about the shot's up, or along the look turned about the shooter's up; then its sound (the first
     * one's pitch 1, the others' high and low in turn).
     */
    private static void shootProjectile(EntityLivingBase shooter, Entity projectile, int index, float power,
        float uncertainty, float angle, EntityLivingBase targetOverride) {
        float[] shot;
        if (targetOverride != null) {
            double xd = targetOverride.posX - shooter.posX;
            double zd = targetOverride.posZ - shooter.posZ;
            double distanceToTarget = Math.sqrt(xd * xd + zd * zd);
            double yd = targetOverride.boundingBox.minY + targetOverride.height * 0.3333333333333333D - projectile.posY
                + distanceToTarget * 0.2F;
            shot = projectileShotVector(shooter, xd, yd, zd, angle);
        } else {
            float[] up = viewVector(shooter.rotationPitch - 90.0F, shooter.rotationYaw);
            float[] view = viewVector(shooter.rotationPitch, shooter.rotationYaw);
            float a = angle * (float) (Math.PI / 180.0D);
            // Quaternionf.setAngleAxis(angle, up) and Vector3f.rotate
            float s = MathHelper.sin(a * 0.5F);
            shot = rotate(view, up[0] * s, up[1] * s, up[2] * s, MathHelper.cos(a * 0.5F));
        }
        shoot(projectile, shot[0], shot[1], shot[2], power, uncertainty);
        float pitch = shotPitch(shooter.getRNG(), index);
        shooter.worldObj.playSoundEffect(
            shooter.posX,
            shooter.boundingBox.minY,
            shooter.posZ,
            FutureOld.MOD_ID + ":item.crossbow.shoot",
            1.0F,
            pitch);
    }

    /**
     * Projectile.shoot: the direction made one long, a triangle of 0.0172275 times the uncertainty added to each
     * part, times the power; the projectile turned along it.
     */
    static void shoot(Entity projectile, double x, double y, double z, float pow, float uncertainty) {
        if (projectile instanceof EntityModFirework) {
            ((EntityModFirework) projectile).shoot(x, y, z, pow, uncertainty);
            return;
        }
        Random r = projectile.worldObj.rand;
        double len = Math.sqrt(x * x + y * y + z * z);
        if (len < 1.0E-5D) {
            x = y = z = 0.0D;
        } else {
            x /= len;
            y /= len;
            z /= len;
        }
        double spread = 0.0172275D * uncertainty;
        x = (x + spread * (r.nextDouble() - r.nextDouble())) * pow;
        y = (y + spread * (r.nextDouble() - r.nextDouble())) * pow;
        z = (z + spread * (r.nextDouble() - r.nextDouble())) * pow;
        projectile.motionX = x;
        projectile.motionY = y;
        projectile.motionZ = z;
        double sd = Math.sqrt(x * x + z * z);
        projectile.rotationYaw = (float) (Math.atan2(x, z) * 180.0D / Math.PI);
        projectile.rotationPitch = (float) (Math.atan2(y, sd) * 180.0D / Math.PI);
        projectile.prevRotationYaw = projectile.rotationYaw;
        projectile.prevRotationPitch = projectile.rotationPitch;
    }

    /** Entity.calculateViewVector(xRot, yRot). */
    private static float[] viewVector(float xRot, float yRot) {
        float x = xRot * (float) (Math.PI / 180.0D);
        float y = -yRot * (float) (Math.PI / 180.0D);
        float yc = MathHelper.cos(y);
        float ys = MathHelper.sin(y);
        float xc = MathHelper.cos(x);
        float xs = MathHelper.sin(x);
        return new float[] { ys * xc, -xs, yc * xc };
    }

    /**
     * getProjectileShotVector: the direction made one long, its right (it crossed with up; by the shooter's up if it
     * points straight up or down), the direction turned 90 degrees about it (the shot's up), and the direction turned
     * by the angle about that (JOML's rotateAxis, with the axes as they are, not made one long).
     */
    private static float[] projectileShotVector(EntityLivingBase body, double xd, double yd, double zd, float angle) {
        float len = (float) Math.sqrt(xd * xd + yd * yd + zd * zd);
        float[] v = { (float) xd / len, (float) yd / len, (float) zd / len };
        // viewVec.cross(0, 1, 0)
        float[] right = { -v[2], 0.0F, v[0] };
        if (right[0] * right[0] + right[1] * right[1] + right[2] * right[2] <= 1.0E-7F) {
            float[] up = viewVector(body.rotationPitch - 90.0F, body.rotationYaw);
            right = new float[] { v[1] * up[2] - v[2] * up[1], v[2] * up[0] - v[0] * up[2],
                v[0] * up[1] - v[1] * up[0] };
        }
        float[] shotUp = rotateAxis(v, (float) (Math.PI / 2.0D), right);
        return rotateAxis(v, angle * (float) (Math.PI / 180.0D), shotUp);
    }

    /** Vector3f.rotateAxis(angle, axis): by the quaternion of the half angle's sine times the axis. */
    private static float[] rotateAxis(float[] v, float angle, float[] axis) {
        float s = MathHelper.sin(angle * 0.5F);
        return rotate(v, axis[0] * s, axis[1] * s, axis[2] * s, MathHelper.cos(angle * 0.5F));
    }

    /** JOML's rotation of a vector by a quaternion (x, y, z, w), as it is (rotateAxisInternal, Quaternionf.transform). */
    private static float[] rotate(float[] v, float qx, float qy, float qz, float qw) {
        float w2 = qw * qw, x2 = qx * qx, y2 = qy * qy, z2 = qz * qz;
        float zw = qz * qw, xy = qx * qy, xz = qx * qz, yw = qy * qw, yz = qy * qz, xw = qx * qw;
        float x = v[0], y = v[1], z = v[2];
        return new float[] { (w2 + x2 - z2 - y2) * x + (-zw + xy - zw + xy) * y + (yw + xz + xz + yw) * z,
            (xy + zw + zw + xy) * x + (y2 - z2 + w2 - x2) * y + (yz + yz - xw - xw) * z,
            (xz - yw + xz - yw) * x + (yz + yz + xw + xw) * y + (z2 - y2 - x2 + w2) * z };
    }

    /** getShotPitch: the first 1, the others 1 / (1.8 to 2.3) plus 0.63 (odd) or 0.43 (even). */
    private static float shotPitch(Random random, int index) {
        if (index == 0) {
            return 1.0F;
        }
        float rangeDecider = (index & 1) == 1 ? 0.63F : 0.43F;
        return 1.0F / (random.nextFloat() * 0.5F + 1.8F) + rangeDecider;
    }
}
