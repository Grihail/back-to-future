package com.futureold.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentDamage;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.living.LivingFallEvent;

import com.futureold.FixedIds;
import com.futureold.FutureOld;
import com.futureold.entity.Armor;
import com.futureold.entity.Elytra;
import com.futureold.entity.WindCharges;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.3's mace smash (MaceItem) and the mace's enchantments (enchantment/*.json, for the mace only:
 * enchantable/mace):
 * <ul>
 * <li>Density (I to V, weight 5, cost 5 + 8 a level to 25 + 8 a level; not with the other damage ones:
 * exclusive_set/damage): smash_damage_per_fallen_block 0.5 a level;</li>
 * <li>Breach (I to IV, weight 2, cost 15 + 9 a level to 65 + 9 a level; exclusive_set/damage): armor_effectiveness
 * -0.15 a level (entity/Armor);</li>
 * <li>Wind Burst (I to III, weight 2, cost 15 + 9 a level to 65 + 9 a level; a treasure, so neither from the table nor
 * on its books): after an attack while falling 1.5 or more and not gliding or flying, a wind burst of 3.5 at the
 * attacker attributed to no one (entity/WindCharges), its knockback 1.2, 1.75, 2.2 by level (then 1.5 + 0.35 a level
 * above the first).</li>
 * </ul>
 * The smash: an attacker falling more than 1.5 (not gliding) deals 4 a block of the first 3, 2 a block of the next 5
 * and 1 a block beyond, and Density's per block; the hit stops its fall (0.01 up), its later fall counts from there
 * (players' impulse context, entity/WindCharges), the ground's dust pillars around the target (level event
 * {@link #SMASH_PARTICLES}, client/EffectParticles) and a smash sound (heavy over 5 blocks; in the air, the air's),
 * and everything living within 3.5 of a target is thrown off it (twice as hard over 5 blocks). A smash on the ground
 * sends its block's pieces when the attacker lands. Its damage is mace_smash (death.attack.mace_smash).
 * <p>
 * Players' attacks are Modern Poses' (WeaponItem: item/ItemMace), mobs' 1.7.10's EntityMob.attackEntityAsMob
 * (MixinEntityMob). The effects after an attack are 1.7.10's func_151385_b (Wind Burst's {@code func_151368_a}),
 * which arrows call too: Wind Burst answers only in the tick of its holder's own melee attack.
 */
public final class Maces {

    /** LevelEvent.PARTICLES_SMASH_ATTACK (unused by 1.7.10), its data the particles' count. */
    public static final int SMASH_PARTICLES = 2013;
    /** ServerPlayer.spawnExtraParticlesOnFall (26.3's key). */
    private static final String EXTRA_PARTICLES = "spawn_extra_particles_on_fall";
    private static final float FALL_THRESHOLD = 1.5F;
    private static final float HEAVY_THRESHOLD = 5.0F;
    private static final float KNOCKBACK_RADIUS = 3.5F;
    private static final float KNOCKBACK_POWER = 0.7F;

    public static Enchantment DENSITY;
    public static Enchantment BREACH;
    public static Enchantment WIND_BURST;

    /** The holder of a mace in a melee attack this tick (server), and the tick: Wind Burst's attack. */
    private static java.lang.ref.WeakReference<Entity> meleeAttacker = new java.lang.ref.WeakReference<>(null);
    private static long meleeTick;

    private Maces() {}

    /** Call in pre-init after the other enchantments of the mod (before a world's enchanted items are read). */
    public static void register() {
        DENSITY = create(Kind.DENSITY);
        BREACH = create(Kind.BREACH);
        WIND_BURST = create(Kind.WIND_BURST);
    }

    private static Enchantment create(Kind kind) {
        int id = FixedIds.enchantment(kind.name);
        return id < 0 ? null : new MaceEnchantment(id, kind);
    }

    private enum Kind {

        DENSITY("density", 5, 5, 5, 8, 25, 8),
        BREACH("breach", 2, 4, 15, 9, 65, 9),
        WIND_BURST("wind_burst", 2, 3, 15, 9, 65, 9);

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

    private static final class MaceEnchantment extends Enchantment {

        private final Kind kind;

        MaceEnchantment(int id, Kind kind) {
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

        /** supported_items: enchantable/mace. */
        @Override
        public boolean canApply(ItemStack stack) {
            return stack.getItem() instanceof ItemMace;
        }

        /** Wind Burst is a treasure (not in_enchanting_table). */
        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack) {
            return this.kind != Kind.WIND_BURST && canApply(stack);
        }

        @Override
        public boolean isAllowedOnBooks() {
            return this.kind != Kind.WIND_BURST;
        }

        /** exclusive_set/damage: Sharpness, Smite, Bane of Arthropods, Impaling, Density, Breach. */
        @Override
        public boolean canApplyTogether(Enchantment other) {
            if (this.kind != Kind.WIND_BURST && isDamageSet(other)) {
                return false;
            }
            return super.canApplyTogether(other);
        }

        /** post_attack: Wind Burst's burst. */
        @Override
        public void func_151368_a(EntityLivingBase user, Entity target, int level) {
            if (this.kind == Kind.WIND_BURST) {
                windBurst(user, level);
            }
        }
    }

    /** exclusive_set/damage. */
    private static boolean isDamageSet(Enchantment e) {
        return e instanceof EnchantmentDamage || e == Tridents.IMPALING || e == DENSITY || e == BREACH;
    }

    private static int level(Enchantment e, ItemStack stack) {
        return e == null || stack == null ? 0 : EnchantmentHelper.getEnchantmentLevel(e.effectId, stack);
    }

    /** EnchantmentHelper.modifyArmorEffectiveness's change: Breach's -0.15 a level (0 without it). */
    public static float armorEffectiveness(ItemStack weapon) {
        return -0.15F * level(BREACH, weapon);
    }

    // ------------------------------------------------------------------ the smash

    /** MaceItem.canSmashAttack: falling more than 1.5, not gliding. */
    public static boolean canSmashAttack(EntityLivingBase attacker) {
        return attacker.fallDistance > FALL_THRESHOLD && !Elytra.isFlying(attacker);
    }

    /** DamageSources.mace: mace_smash by the attacker, 0.1 exhaustion; scaled when a mob's (1.7.10's own rule). */
    public static DamageSource damageSource(EntityLivingBase attacker) {
        return new EntityDamageSource("mace_smash", attacker) {

            @Override
            public float getHungerDamage() {
                return 0.1F;
            }
        };
    }

    /** MaceItem.getItemDamageSource: mace_smash while it can smash, else the attacker's own (null). */
    public static DamageSource attackSource(EntityLivingBase attacker) {
        return canSmashAttack(attacker) ? damageSource(attacker) : null;
    }

    /**
     * MaceItem.getAttackDamageBonus (server): by the fall when it can smash, with Density's per block
     * (EnchantmentHelper.modifyFallBasedDamage). It also marks the attacker's melee attack this tick, for Wind Burst.
     */
    public static float attackDamageBonus(ItemStack stack, EntityLivingBase attacker) {
        meleeAttacker = new java.lang.ref.WeakReference<>(attacker);
        meleeTick = attacker.worldObj.getTotalWorldTime();
        if (!canSmashAttack(attacker)) {
            return 0.0F;
        }
        double fall = attacker.fallDistance;
        double damage;
        if (fall <= 3.0D) {
            damage = 4.0D * fall;
        } else if (fall <= 8.0D) {
            damage = 12.0D + 2.0D * (fall - 3.0D);
        } else {
            damage = 22.0D + fall - 8.0D;
        }
        return (float) (damage + 0.5D * level(DENSITY, stack) * fall);
    }

    /**
     * MaceItem.hurtEnemy (server): when it can smash, the attacker stops (0.01 up, its client told), its later fall
     * counts from here, the sound by where the target is, and the knockback around the target.
     */
    public static void hurtEnemy(EntityLivingBase target, EntityLivingBase attacker) {
        if (!canSmashAttack(attacker) || attacker.worldObj.isRemote) {
            return;
        }
        World world = attacker.worldObj;
        attacker.motionY = 0.01F;
        if (attacker instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) attacker;
            double[] impact = calculateImpactPosition(p);
            WindCharges.ignoreFallFrom(p, impact[0], impact[1], impact[2]);
        }
        if (attacker instanceof EntityPlayerMP) {
            ((EntityPlayerMP) attacker).playerNetServerHandler.sendPacket(new S12PacketEntityVelocity(attacker));
        }
        String sound;
        if (target.onGround) {
            if (attacker instanceof EntityPlayer) {
                attacker.getEntityData()
                    .setBoolean(EXTRA_PARTICLES, true);
            }
            sound = attacker.fallDistance > HEAVY_THRESHOLD ? "smash_ground_heavy" : "smash_ground";
        } else {
            sound = "smash_air";
        }
        world.playSoundEffect(
            attacker.posX,
            attacker.boundingBox.minY,
            attacker.posZ,
            FutureOld.MOD_ID + ":item.mace." + sound,
            1.0F,
            1.0F);
        knockback(world, attacker, target);
    }

    /** MaceItem.postHurtEnemy (server): the fall ends when it smashed. */
    public static void postHurtEnemy(EntityLivingBase attacker) {
        if (canSmashAttack(attacker)) {
            attacker.fallDistance = 0.0F;
        }
    }

    /** MaceItem.calculateImpactPosition: the impulse's place if it is not above the attacker, else the attacker's. */
    private static double[] calculateImpactPosition(EntityPlayer attacker) {
        double[] impact = WindCharges.impactPos(attacker);
        if (impact != null && impact[1] <= attacker.boundingBox.minY) {
            return impact;
        }
        return new double[] { attacker.posX, attacker.boundingBox.minY, attacker.posZ };
    }

    /**
     * MaceItem.knockback: the dust pillars over the target's block, and each living thing within 3.5 of the target
     * thrown off it, 0.7 up (the attacker, the target, players flying in creative, and tamed animals of the target
     * left out: 26.3 asks whether the animal is the target's, not the attacker's).
     */
    private static void knockback(World world, EntityLivingBase attacker, Entity target) {
        int bx = MathHelper.floor_double(target.posX);
        int by = MathHelper.floor_double(target.boundingBox.minY - 0.2D);
        int bz = MathHelper.floor_double(target.posZ);
        world.playAuxSFX(SMASH_PARTICLES, bx, by, bz, 750);
        float r = KNOCKBACK_RADIUS;
        List<?> near = world.getEntitiesWithinAABB(EntityLivingBase.class, target.boundingBox.expand(r, r, r));
        for (Object o : near) {
            EntityLivingBase nearby = (EntityLivingBase) o;
            if (!knockbackPredicate(attacker, target, nearby)) {
                continue;
            }
            double dx = nearby.posX - target.posX;
            double dy = nearby.boundingBox.minY - target.boundingBox.minY;
            double dz = nearby.posZ - target.posZ;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double power = (KNOCKBACK_RADIUS - length) * KNOCKBACK_POWER
                * (attacker.fallDistance > HEAVY_THRESHOLD ? 2 : 1)
                * (1.0D - Armor.knockbackResistance(nearby));
            if (power > 0.0D) {
                double kx = length < 1.0E-4D ? 0.0D : dx / length * power;
                double kz = length < 1.0E-4D ? 0.0D : dz / length * power;
                nearby.addVelocity(kx, KNOCKBACK_POWER, kz);
                if (nearby instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) nearby).playerNetServerHandler.sendPacket(new S12PacketEntityVelocity(nearby));
                }
            }
        }
    }

    /** MaceItem.knockbackPredicate. */
    private static boolean knockbackPredicate(EntityLivingBase attacker, Entity target, EntityLivingBase nearby) {
        if (nearby == attacker || nearby == target || attacker.isOnSameTeam(nearby)) {
            return false;
        }
        if (nearby instanceof EntityTameable && target instanceof EntityLivingBase
            && ((EntityTameable) nearby).isTamed()
            && ((EntityTameable) nearby).func_152114_e((EntityLivingBase) target)) {
            return false;
        }
        if (target.getDistanceSqToEntity(nearby) > KNOCKBACK_RADIUS * KNOCKBACK_RADIUS) {
            return false;
        }
        return !(nearby instanceof EntityPlayer && ((EntityPlayer) nearby).capabilities.isCreativeMode
            && ((EntityPlayer) nearby).capabilities.isFlying);
    }

    // ------------------------------------------------------------------ Wind Burst

    /**
     * Wind Burst's post_attack (server): the direct attacker falling 1.5 or more and not flying (gliding or flying as
     * a player), in its own melee attack this tick; the burst at its feet.
     */
    private static void windBurst(EntityLivingBase user, int level) {
        World world = user.worldObj;
        if (world.isRemote || meleeAttacker.get() != user || meleeTick != world.getTotalWorldTime()) {
            return;
        }
        boolean flying = Elytra.isFlying(user)
            || user instanceof EntityPlayer && ((EntityPlayer) user).capabilities.isFlying;
        if (user.fallDistance < FALL_THRESHOLD || flying) {
            return;
        }
        float[] lookup = { 1.2F, 1.75F, 2.2F };
        float knockback = level >= 1 && level <= lookup.length ? lookup[level - 1] : 1.5F + 0.35F * (level - 1);
        WindCharges.burst(world, user.posX, user.boundingBox.minY, user.posZ, 3.5F, knockback);
    }

    // ------------------------------------------------------------------ the pieces on landing

    /**
     * ServerPlayer.checkFallDamage: a player that smashed on the ground sends, on landing, its block's pieces (50 a
     * block fallen, 200 at most) over the block it lands on.
     */
    public static final class Events {

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onFall(LivingFallEvent event) {
            EntityLivingBase e = event.entityLiving;
            if (!(e instanceof EntityPlayerMP) || !e.getEntityData()
                .getBoolean(EXTRA_PARTICLES) || e.fallDistance <= 0.0F) {
                return;
            }
            int x = MathHelper.floor_double(e.posX);
            int y = MathHelper.floor_double(e.boundingBox.minY - 0.2D);
            int z = MathHelper.floor_double(e.posZ);
            Block block = e.worldObj.getBlock(x, y, z);
            if (block != Blocks.air) {
                int count = (int) MathHelper.clamp_double(50.0D * e.fallDistance, 0.0D, 200.0D);
                ((WorldServer) e.worldObj).func_147487_a(
                    "blockcrack_" + Block.getIdFromBlock(block) + "_" + e.worldObj.getBlockMetadata(x, y, z),
                    x + 0.5D,
                    y + 1.0D,
                    z + 0.5D,
                    count,
                    0.3D,
                    0.3D,
                    0.3D,
                    0.15D);
            }
            e.getEntityData()
                .removeTag(EXTRA_PARTICLES);
        }
    }
}
