package com.futureold.entity;

import java.util.Calendar;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import com.google.common.collect.Multimap;

/** Shared monster logic for the mod's humanoid mobs: spawn rules, picking up items, equipment enchanting. */
public final class Monsters {

    private Monsters() {}

    // ------------------------------------------------------------------ difficulty

    /** DifficultyInstance.getEffectiveDifficulty at a place. */
    public static float effectiveDifficulty(World world, double x, double z) {
        return effectiveDifficulty(world, MathHelper.floor_double(x), MathHelper.floor_double(z));
    }

    /** DifficultyInstance.calculateDifficulty at a place (its chunk's inhabited time, the moon). */
    public static float effectiveDifficulty(World world, int x, int z) {
        int base = world.difficultySetting.getDifficultyId();
        if (base == 0) {
            return 0.0F;
        }
        boolean hard = base == 3;
        float scale = 0.75F;
        float globalScale = MathHelper.clamp_float((world.getTotalWorldTime() - 72000.0F) / 1440000.0F, 0.0F, 1.0F)
            * 0.25F;
        scale += globalScale;
        float localScale = 0.0F;
        long local = world.getChunkFromBlockCoords(x, z).inhabitedTime;
        localScale += MathHelper.clamp_float(local / 3600000.0F, 0.0F, 1.0F) * (hard ? 1.0F : 0.75F);
        localScale += MathHelper.clamp_float(world.getCurrentMoonPhaseFactor() * 0.25F, 0.0F, globalScale);
        if (base == 1) {
            localScale *= 0.5F;
        }
        scale += localScale;
        return base * scale;
    }

    /** NaturalSpawner.isValidEmptySpawnBlock: not a full block, no power source, no liquid, no rail, not harmful. */
    public static boolean isValidEmptySpawnBlock(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block.isNormalCube() || block.canProvidePower() || block.getMaterial()
            .isLiquid()) {
            return false;
        }
        if (block instanceof net.minecraft.block.BlockRailBase) {
            return false;
        }
        return block != Blocks.fire && block != Blocks.cactus
            && block != Blocks.web
            && !(block instanceof net.minecraft.block.BlockPressurePlate);
    }

    /** DifficultyInstance.getSpecialMultiplier: 0 below 2, 1 above 4, linear between. */
    public static float specialMultiplier(World world, double x, double z) {
        float d = effectiveDifficulty(world, x, z);
        if (d < 2.0F) {
            return 0.0F;
        }
        return d > 4.0F ? 1.0F : (d - 2.0F) / 2.0F;
    }

    // ------------------------------------------------------------------ spawning

    /** 26.3's darkness check for monster spawns, with the thunderstorm sky light. */
    public static boolean isDarkEnoughToSpawn(World world, int x, int y, int z, Random random) {
        if (world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) > random.nextInt(32)) {
            return false;
        }
        int blockLimit = world.provider.isHellWorld ? 15 : 0;
        if (blockLimit < 15 && world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) > blockLimit) {
            return false;
        }
        int brightness;
        if (world.isThundering()) {
            int was = world.skylightSubtracted;
            world.skylightSubtracted = 10;
            brightness = world.getBlockLightValue(x, y, z);
            world.skylightSubtracted = was;
        } else {
            brightness = world.getBlockLightValue(x, y, z);
        }
        int test = world.provider.isHellWorld ? 7 : random.nextInt(8);
        return brightness <= test;
    }

    /** Standard monster spawn rules: not peaceful, dark enough, solid ground, nothing in the way. */
    public static boolean monsterSpawnRules(EntityLiving mob) {
        World w = mob.worldObj;
        if (w.difficultySetting == EnumDifficulty.PEACEFUL) {
            return false;
        }
        int x = MathHelper.floor_double(mob.posX);
        int y = MathHelper.floor_double(mob.boundingBox.minY);
        int z = MathHelper.floor_double(mob.posZ);
        if (!isDarkEnoughToSpawn(w, x, y, z, mob.getRNG())) {
            return false;
        }
        return mobSpawnRules(mob);
    }

    /** Monster spawn rules at any light level. */
    public static boolean anyLightMonsterSpawnRules(EntityLiving mob) {
        return mob.worldObj.difficultySetting != EnumDifficulty.PEACEFUL && mobSpawnRules(mob);
    }

    /** Mob.checkMobSpawnRules (a block below to spawn on) and the spawn obstruction test (no liquid, nothing in the way). */
    private static boolean mobSpawnRules(EntityLiving mob) {
        World w = mob.worldObj;
        int x = MathHelper.floor_double(mob.posX);
        int y = MathHelper.floor_double(mob.boundingBox.minY);
        int z = MathHelper.floor_double(mob.posZ);
        Block below = w.getBlock(x, y - 1, z);
        if (!below.isSideSolid(w, x, y - 1, z, net.minecraftforge.common.util.ForgeDirection.UP)
            || below == Blocks.bedrock) {
            return false;
        }
        return w.checkNoEntityCollision(mob.boundingBox) && w.getCollidingBoundingBoxes(mob, mob.boundingBox)
            .isEmpty() && !w.isAnyLiquid(mob.boundingBox);
    }

    /** checkSurfaceMonstersSpawnRules' sky (canSeeSky at the feet). */
    public static boolean seesSky(EntityLiving mob) {
        return mob.worldObj.canBlockSeeTheSky(
            MathHelper.floor_double(mob.posX),
            MathHelper.floor_double(mob.boundingBox.minY),
            MathHelper.floor_double(mob.posZ));
    }

    /** Cold variants need sky above, except in ice caves. */
    public static boolean coldVariantSeesSky(EntityLiving mob) {
        int x = MathHelper.floor_double(mob.posX);
        int y = MathHelper.floor_double(mob.boundingBox.minY);
        int z = MathHelper.floor_double(mob.posZ);
        if (com.futureold.entity.spawn.BiomeSpawns26
            .biomeTag(mob.worldObj, x, y, z, "spawns_cold_variants_underground")) {
            return true;
        }
        int check = y;
        do {
            check++;
        } while (mob.worldObj.getBlock(x, check, z) instanceof com.futureold.block.BlockPowderSnow);
        return mob.worldObj.canBlockSeeTheSky(x, check - 1, z);
    }

    /** Mob.finalizeSpawn: the follow range's random spawn bonus (triangle 0 +- 0.11485, of the base). */
    public static void followRangeBonus(EntityLiving mob) {
        IAttributeInstance range = mob.getEntityAttribute(SharedMonsterAttributes.followRange);
        if (range.getModifier(RANDOM_SPAWN_BONUS) == null) {
            Random r = mob.getRNG();
            range.applyModifier(
                new AttributeModifier(RANDOM_SPAWN_BONUS, "Random spawn bonus", 0.11485D * (r.nextDouble() - r.nextDouble()), 1));
        }
    }

    /** Mob.RANDOM_SPAWN_BONUS_ID (1.7.10's own "Random spawn bonus" id). */
    public static final java.util.UUID RANDOM_SPAWN_BONUS = java.util.UUID
        .fromString("7f10172d-de69-49d7-81bd-9594286a6827");

    /** SpecialDates.isHalloween: October 20 to November 3. */
    public static boolean isHalloween() {
        Calendar c = Calendar.getInstance();
        int month = c.get(Calendar.MONTH) + 1;
        int day = c.get(Calendar.DAY_OF_MONTH);
        return month == 10 && day >= 20 || month == 11 && day <= 3;
    }

    /** finalizeSpawn's Halloween head: 1 in 4 an empty head gets a carved pumpkin (1 in 10 a jack o'lantern), never dropped. */
    public static void halloween(EntityLiving mob) {
        Random r = mob.getRNG();
        if (mob.getEquipmentInSlot(4) == null && isHalloween() && r.nextFloat() < 0.25F) {
            mob.setCurrentItemOrArmor(4, new ItemStack(r.nextFloat() < 0.1F ? Blocks.lit_pumpkin : Blocks.pumpkin));
            mob.setEquipmentDropChance(4, 0.0F);
        }
    }

    /** Randomly enchants a spawning mob's weapon and armor. */
    public static void enchantEquipment(EntityLiving mob) {
        float special = specialMultiplier(mob.worldObj, mob.posX, mob.posZ);
        Random r = mob.getRNG();
        for (int slot = 0; slot < 5; slot++) {
            ItemStack s = mob.getEquipmentInSlot(slot);
            float chance = slot == 0 ? 0.25F : 0.5F;
            if (s != null && r.nextFloat() < chance * special) {
                EnchantmentHelper.addRandomEnchantment(r, s, 5 + (int) (special * r.nextInt(18)));
            }
        }
    }

    // ------------------------------------------------------------------ picking up items

    /** What a mob says about items to pick up (Mob.wantsToPickUp/canHoldItem/getPreferredWeaponType). */
    public interface Picker {

        boolean wantsToPickUp(ItemStack stack);

        /** The weapon it prefers (ItemTags.SKELETON_PREFERRED_WEAPONS for skeletons), or false for none. */
        boolean isPreferredWeapon(ItemStack stack);

        boolean hasPreferredWeapon();

        /** Mob-specific item preference: 1 replace, -1 keep, 0 use the default rules. */
        default int prefers(ItemStack stack, ItemStack current) {
            return 0;
        }

        /** Its own pickUpItem (the piglin's), true if it took it so; false for Mob's. */
        default boolean pickUpItem(EntityItem item) {
            return false;
        }
    }

    /** Picks up wanted items lying within 1 block (mob griefing must be on). */
    @SuppressWarnings("unchecked")
    public static void pickUpLoot(EntityLiving mob, Picker picker) {
        if (mob.worldObj.isRemote || !mob.canPickUpLoot()
            || mob.isDead
            || mob.getHealth() <= 0.0F
            || !mob.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
            return;
        }
        for (EntityItem item : (List<EntityItem>) mob.worldObj
            .getEntitiesWithinAABB(EntityItem.class, mob.boundingBox.expand(1.0D, 0.0D, 1.0D))) {
            ItemStack stack = item.getEntityItem();
            if (!item.isDead && stack != null && stack.stackSize > 0 && item.delayBeforeCanPickup <= 0
                && picker.wantsToPickUp(stack)) {
                if (!picker.pickUpItem(item)) {
                    pickUpItem(mob, picker, item);
                }
            }
        }
    }

    /** Mob.pickUpItem. */
    private static void pickUpItem(EntityLiving mob, Picker picker, EntityItem entity) {
        ItemStack stack = entity.getEntityItem();
        ItemStack equipped = equipItemIfPossible(mob, picker, stack.copy());
        if (equipped != null) {
            mob.onItemPickup(entity, equipped.stackSize);
            stack.stackSize -= equipped.stackSize;
            if (stack.stackSize <= 0) {
                entity.setDead();
            } else {
                entity.setEntityItemStack(stack);
            }
        }
    }

    /** Equips an item if it beats the current one; the replaced item drops by its chance. */
    public static ItemStack equipItemIfPossible(EntityLiving mob, Picker picker, ItemStack stack) {
        int slot = EntityLiving.getArmorPosition(stack);
        if (slot < 0) {
            return null;
        }
        ItemStack current = mob.getEquipmentInSlot(slot);
        boolean replace = canReplaceCurrentItem(mob, picker, stack, current, slot);
        if (slot > 0 && !replace) {
            slot = 0;
            current = mob.getEquipmentInSlot(0);
            replace = current == null;
        }
        if (!replace) {
            return null;
        }
        float dropChance = mob instanceof Conversion.DropChances ? ((Conversion.DropChances) mob).dropChance(slot)
            : 0.085F;
        if (current != null && Math.max(mob.getRNG()
            .nextFloat() - 0.1F, 0.0F) < dropChance) {
            mob.entityDropItem(current, 0.0F);
        }
        ItemStack toEquip = stack.copy();
        if (slot > 0) {
            toEquip.stackSize = 1;
        }
        mob.setCurrentItemOrArmor(slot, toEquip);
        mob.setEquipmentDropChance(slot, 2.0F);
        mob.func_110163_bv();
        return toEquip;
    }

    /** Mob.canReplaceCurrentItem: an empty slot; armor by its defense, then toughness; the hand by the weapon. */
    public static boolean canReplaceCurrentItem(EntityLiving mob, Picker picker, ItemStack stack, ItemStack current,
        int slot) {
        if (current == null) {
            return true;
        }
        // compareArmor (and the piglin's own check first): what wears Curse of Binding stays on
        if (slot > 0
            && com.futureold.item.ModEnchantments.level(com.futureold.item.ModEnchantments.BINDING_CURSE, current) > 0) {
            return false;
        }
        int own = picker.prefers(stack, current);
        if (own != 0) {
            return own > 0;
        }
        if (slot > 0) {
            int newDefense = stack.getItem() instanceof ItemArmor ? ((ItemArmor) stack.getItem()).damageReduceAmount
                : 0;
            int oldDefense = current.getItem() instanceof ItemArmor ? ((ItemArmor) current.getItem()).damageReduceAmount
                : 0;
            if (newDefense != oldDefense) {
                return newDefense > oldDefense;
            }
            float newTough = Armor.toughness(stack);
            float oldTough = Armor.toughness(current);
            return newTough != oldTough ? newTough > oldTough : canReplaceEqualItem(stack, current);
        }
        if (picker.hasPreferredWeapon()) {
            if (picker.isPreferredWeapon(current) && !picker.isPreferredWeapon(stack)) {
                return false;
            }
            if (!picker.isPreferredWeapon(current) && picker.isPreferredWeapon(stack)) {
                return true;
            }
        }
        double base = mob.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getBaseValue();
        double newDamage = base + attackModifiers(stack);
        double oldDamage = base + attackModifiers(current);
        return newDamage != oldDamage ? newDamage > oldDamage : canReplaceEqualItem(stack, current);
    }

    /** The item's attack damage modifiers (its ADD_VALUE ones, as 1.7.10's tools have). */
    @SuppressWarnings("unchecked")
    private static double attackModifiers(ItemStack s) {
        Multimap<String, AttributeModifier> mods = s.getAttributeModifiers();
        double sum = 0.0D;
        Collection<AttributeModifier> list = mods.get(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName());
        for (AttributeModifier m : list) {
            if (m.getOperation() == 0) {
                sum += m.getAmount();
            }
        }
        return sum;
    }

    /** Mob.canReplaceEqualItem: more enchantments, then less damage, then a custom name. */
    private static boolean canReplaceEqualItem(ItemStack stack, ItemStack current) {
        int newEnch = stack.getEnchantmentTagList() == null ? 0
            : stack.getEnchantmentTagList()
                .tagCount();
        int oldEnch = current.getEnchantmentTagList() == null ? 0
            : current.getEnchantmentTagList()
                .tagCount();
        if (newEnch != oldEnch) {
            return newEnch > oldEnch;
        }
        if (stack.getItemDamage() != current.getItemDamage()) {
            return stack.getItemDamage() < current.getItemDamage();
        }
        return stack.hasDisplayName() && !current.hasDisplayName();
    }

    /** Whether an item goes to the hand and is a weapon of a kind (for Picker). */
    public static boolean is(ItemStack s, Predicate<ItemStack> kind) {
        return s != null && kind.test(s);
    }

    // ------------------------------------------------------------------ doors

    /** DoorBlock.isWoodenDoor: a door of a wooden material (not iron's). */
    public static boolean isWoodenDoor(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b instanceof BlockDoor && b.getMaterial() == Material.wood;
    }

    /** mob_interactable_doors: wooden doors and copper ones (opened by hand). */
    public static boolean isMobDoor(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (!(b instanceof BlockDoor)) {
            return false;
        }
        return b.getMaterial() == Material.wood
            || b instanceof com.futureold.block.BlockModDoor && ((com.futureold.block.BlockModDoor) b).openByHand();
    }

    /** Opens or closes a door for a mob, with its sound and vibration. */
    public static void setDoorOpen(net.minecraft.entity.Entity by, World world, int x, int y, int z, boolean open) {
        Block b = world.getBlock(x, y, z);
        if (!(b instanceof BlockDoor) || isDoorOpen(world, x, y, z) == open) {
            return;
        }
        if (b instanceof com.futureold.block.BlockModDoor && ((com.futureold.block.BlockModDoor) b).isCopperLike()) {
            int meta = ((BlockDoor) b).func_150012_g(world, x, y, z);
            int lowerY = (meta & 8) == 0 ? y : y - 1;
            int m = (meta & 7) ^ 4;
            world.setBlockMetadataWithNotify(x, lowerY, z, m, 2);
            world.markBlockRangeForRenderUpdate(x, lowerY, z, x, lowerY + 1, z);
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                com.futureold.FutureOld.MOD_ID + ":block.copper_door." + (open ? "open" : "close"),
                1.0F,
                world.rand.nextFloat() * 0.1F + 0.9F);
        } else {
            ((BlockDoor) b).func_150014_a(world, x, y, z, open);
        }
        com.futureold.block.Vibrations.toggled(world, x, y, z, by);
    }

    /** DoorBlock's OPEN of the door there (1.7.10's whole door's meta, bit 4). */
    public static boolean isDoorOpen(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b instanceof BlockDoor && (((BlockDoor) b).func_150012_g(world, x, y, z) & 4) != 0;
    }
}
