package com.futureold.item;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FixedIds;
import com.futureold.FutureOld;
import com.futureold.block.BlockLightningRod;
import com.futureold.entity.EntityTags;

/**
 * The trident's enchantments of 26.3 (enchantment/*.json, for the trident only: enchantable/trident) and what they do:
 * <ul>
 * <li>Loyalty (I to III, weight 5, cost 12 + 7 a level to 50): trident_return_acceleration of its level (entity/
 * EntityThrownTrident comes back);</li>
 * <li>Riptide (I to III, weight 2, cost 17 + 7 a level to 50; not with Loyalty or Channeling: exclusive_set/riptide):
 * trident_spin_attack_strength 1.5, +0.75 a level, and the riptide_1 to 3 sounds (item/ItemTrident, entity/
 * Riptide);</li>
 * <li>Channeling (I, weight 1, cost 25 to 50): a thrown trident that hurts something under the sky in a thunderstorm,
 * or hits a lightning rod under the sky in one, calls a lightning bolt there, with the thunder's sound (5);</li>
 * <li>Impaling (I to V, weight 2, cost 1 + 8 a level to 21 + 8 a level; not with Sharpness, Smite, Bane of
 * Arthropods: exclusive_set/damage): 2.5 more damage a level to sensitive_to_impaling (the aquatic mobs), held or
 * thrown.</li>
 * </ul>
 * Their ids (FixedIds) are the first free ones from 90 (1.7.10's enchantments are numbered), after Lunge's.
 */
public final class Tridents {

    public static Enchantment LOYALTY;
    public static Enchantment RIPTIDE;
    public static Enchantment CHANNELING;
    public static Enchantment IMPALING;

    private Tridents() {}

    /** Call in pre-init after Lunge's (before a world's enchanted items are read). */
    public static void register() {
        LOYALTY = create(Kind.LOYALTY);
        RIPTIDE = create(Kind.RIPTIDE);
        CHANNELING = create(Kind.CHANNELING);
        IMPALING = create(Kind.IMPALING);
    }

    private static Enchantment create(Kind kind) {
        int id = FixedIds.enchantment(kind.name);
        return id < 0 ? null : new TridentEnchantment(id, kind);
    }

    private enum Kind {

        LOYALTY("loyalty", 5, 3, 12, 7, 50, 0),
        RIPTIDE("riptide", 2, 3, 17, 7, 50, 0),
        CHANNELING("channeling", 1, 1, 25, 0, 50, 0),
        IMPALING("impaling", 2, 5, 1, 8, 21, 8);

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

    private static final class TridentEnchantment extends Enchantment {

        private final Kind kind;

        TridentEnchantment(int id, Kind kind) {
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

        /** supported_items: enchantable/trident. */
        @Override
        public boolean canApply(ItemStack stack) {
            return stack.getItem() instanceof ItemTrident;
        }

        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack) {
            return canApply(stack);
        }

        /** exclusive_set: riptide's (Loyalty, Channeling), impaling's damage (Sharpness, Smite, Bane). */
        @Override
        public boolean canApplyTogether(Enchantment other) {
            if (other == this) {
                return false;
            }
            boolean riptideSet = other == LOYALTY || other == CHANNELING;
            if (this.kind == Kind.RIPTIDE && riptideSet || (this == LOYALTY || this == CHANNELING) && other == RIPTIDE) {
                return false;
            }
            if (this.kind == Kind.IMPALING && other instanceof net.minecraft.enchantment.EnchantmentDamage) {
                return false;
            }
            return super.canApplyTogether(other);
        }
    }

    // ------------------------------------------------------------------ the effects

    private static int level(Enchantment e, ItemStack stack) {
        return e == null || stack == null ? 0 : EnchantmentHelper.getEnchantmentLevel(e.effectId, stack);
    }

    /** EnchantmentHelper.getTridentSpinAttackStrength: Riptide's 1.5 + 0.75 a level above the first, else 0. */
    public static float spinAttackStrength(ItemStack stack) {
        int level = level(RIPTIDE, stack);
        return level <= 0 ? 0.0F : 1.5F + 0.75F * (level - 1);
    }

    /** EnchantmentHelper.getTridentReturnToOwnerAcceleration: Loyalty's level. */
    public static int returnAcceleration(ItemStack stack) {
        return MathHelper.clamp_int(level(LOYALTY, stack), 0, 127);
    }

    /** trident_sound: Riptide's riptide_1 to 3 by its level (the last for any higher), else the throw. */
    public static String sound(ItemStack stack) {
        int level = level(RIPTIDE, stack);
        return FutureOld.MOD_ID + ":item.trident." + (level <= 0 ? "throw" : "riptide_" + Math.min(level, 3));
    }

    /**
     * EnchantmentHelper.modifyDamage of an item's enchantments on a target (the thrown trident's: Impaling, and any
     * other damage enchantment it was given), as 1.7.10 sums them for a hand (calcModifierLiving), with Impaling's.
     */
    public static float damageBonus(ItemStack stack, EntityLivingBase target) {
        if (stack == null || !stack.isItemEnchanted()) {
            return 0.0F;
        }
        NBTTagList list = stack.getEnchantmentTagList();
        float bonus = 0.0F;
        for (int i = 0; i < list.tagCount(); i++) {
            int id = list.getCompoundTagAt(i)
                .getShort("id");
            int lvl = list.getCompoundTagAt(i)
                .getShort("lvl");
            Enchantment e = id >= 0 && id < Enchantment.enchantmentsList.length ? Enchantment.enchantmentsList[id] : null;
            if (e != null) {
                bonus += e.func_152376_a(lvl, target.getCreatureAttribute());
            }
        }
        return bonus + impalingBonus(stack, target);
    }

    /**
     * Impaling's damage effect: 2.5 a level to sensitive_to_impaling (an entity type tag: 1.7.10 asks damage
     * enchantments of the creature attribute only, so MixinEnchantmentHelper adds it to the held item's bonus).
     */
    public static float impalingBonus(ItemStack stack, EntityLivingBase target) {
        int level = level(IMPALING, stack);
        return level > 0 && EntityTags.is(target, "sensitive_to_impaling") ? 2.5F * level : 0.0F;
    }

    /** weather_check thundering: 1.7.10's thunder (World.isThundering). */
    private static boolean thundering(World world) {
        return world.isThundering();
    }

    /** location can_see_sky: World.canBlockSeeTheSky at the block of the place. */
    private static boolean canSeeSky(World world, double x, double y, double z) {
        return world.canBlockSeeTheSky(
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
    }

    /**
     * Channeling's post_attack, of a thrown trident (direct_attacker trident) that hurt a victim: in a thunderstorm,
     * with the victim under the sky, a lightning bolt on it and the thunder (5).
     */
    public static void channelOnHit(ItemStack stack, Entity victim, Entity owner) {
        World world = victim.worldObj;
        if (world.isRemote || level(CHANNELING, stack) <= 0 || !thundering(world)
            || !canSeeSky(world, victim.posX, victim.boundingBox.minY, victim.posZ)) {
            return;
        }
        summonLightning(world, victim.posX, victim.boundingBox.minY, victim.posZ, owner);
        world.playSoundAtEntity(victim, FutureOld.MOD_ID + ":item.trident.thunder", 5.0F, 1.0F);
    }

    /**
     * Channeling's hit_block, of a thrown trident: in a thunderstorm, a lightning rod under the sky hit gets a lightning
     * bolt at the place (inside the block: its strike is the rod's, block/Copper), and the thunder (5).
     */
    public static void channelOnBlock(Entity owner, ItemStack stack, World world, int x, int y, int z, double hx, double hy,
        double hz) {
        if (world.isRemote || level(CHANNELING, stack) <= 0 || !thundering(world)
            || !(world.getBlock(x, y, z) instanceof BlockLightningRod)
            || !canSeeSky(world, x, y, z)) {
            return;
        }
        // BlockPos.clampLocationWithin: the hit place kept within the block
        double cx = clamp(hx, x, x + 1.0D);
        double cy = clamp(hy, y, y + 1.0D);
        double cz = clamp(hz, z, z + 1.0D);
        summonLightning(world, cx, cy, cz, owner);
        world.playSoundEffect(cx, cy, cz, FutureOld.MOD_ID + ":item.trident.thunder", 5.0F, 1.0F);
    }

    private static double clamp(double v, double min, double max) {
        return v < min ? min : v > max ? max : v;
    }

    /** The bolt, its cause the trident's owner (LightningBolt.setCause: channeled_lightning, advancement/). */
    private static void summonLightning(World world, double x, double y, double z, Entity owner) {
        EntityLightningBolt bolt = new EntityLightningBolt(world, x, y, z);
        com.futureold.advancement.AdvancementEvents.setLightningCause(bolt, owner);
        world.addWeatherEffect(bolt);
    }
}
