package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSkull;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentDamage;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemTool;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.event.entity.player.PlayerPickupXpEvent;

import com.futureold.FixedIds;
import com.futureold.FutureOld;
import com.futureold.block.BlockDragonHead;
import com.futureold.trade.Enchantments26;
import com.google.gson.Gson;
import com.grihail.modernposes.api.ModernHands;
import com.grihail.modernposes.api.ModernPoses;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.3's enchantments of armor and durability 1.7.10 lacks (data/minecraft/enchantment: their levels, costs, weights,
 * supported items and exclusive sets), and what they do but Frost Walker's ({@link FrostWalker}) and Depth Strider's
 * (entity/WaterMovement):
 * <ul>
 * <li>Mending (weight 2, 1 level, cost 25 to 75; enchantable/durability): an experience orb a player takes repairs a
 * random damaged item of its equipment that carries it, 2 durability a point, before the rest goes to the player
 * (ExperienceOrb.repairPlayerItems; Forge's PlayerPickupXpEvent). Exclusive with Infinity (exclusive_set/bow).</li>
 * <li>Curse of Binding (weight 1, cost 25 to 50; enchantable/equippable): what wears it in an armor slot cannot take
 * it off but in creative (ArmorSlot.mayPickup: {@link #canTakeArmor}, MixinSlot).</li>
 * <li>Curse of Vanishing (weight 1, cost 25 to 50; enchantable/vanishing): it is gone when the player dies and drops
 * its inventory (Player.destroyVanishingCursedItems before Inventory.dropAll: MixinInventoryPlayer), and a mob never
 * drops it (Mob.dropCustomDeathLoot: MixinEntityLiving).</li>
 * <li>Swift Sneak (weight 1, 3 levels, cost 25 + 25 a level to 75 + 25; leg armor): sneaking and crawling, the own
 * player's input is scaled by its sneaking speed 0.3 + 0.15 a level instead of 0.3 (LocalPlayer.modifyInput:
 * {@link #sneakingSpeed}, client MixinEntityPlayerSP).</li>
 * <li>Depth Strider (weight 2, 3 levels, cost 10 + 10 a level to 25 + 10; boots): water movement efficiency a third a
 * level; exclusive with Frost Walker (exclusive_set/boots).</li>
 * <li>Frost Walker (weight 2, 2 levels, cost 10 + 10 a level to 25 + 10; boots).</li>
 * </ul>
 * All but Depth Strider are treasures: not from the enchanting table (nor on its books), but from trades (tradeable,
 * Swift Sneak not) and random loot (on_random_loot: chests' and fishing's enchanted books and items,
 * {@link #enchantRandomLoot}; Swift Sneak not, it is the ancient cities' only). Max-level-1 ones are named without a
 * level, curses in red (Enchantment.getFullname). Their ids (FixedIds) are the first free ones from 90, after the mace's.
 */
public final class ModEnchantments {

    public static Enchantment FROST_WALKER;
    public static Enchantment DEPTH_STRIDER;
    public static Enchantment MENDING;
    public static Enchantment BINDING_CURSE;
    public static Enchantment VANISHING_CURSE;
    public static Enchantment SWIFT_SNEAK;

    private ModEnchantments() {}

    /** Call in pre-init after the mace's (before a world's enchanted items are read). */
    public static void register() {
        FROST_WALKER = create(Kind.FROST_WALKER);
        DEPTH_STRIDER = create(Kind.DEPTH_STRIDER);
        MENDING = create(Kind.MENDING);
        BINDING_CURSE = create(Kind.BINDING_CURSE);
        VANISHING_CURSE = create(Kind.VANISHING_CURSE);
        SWIFT_SNEAK = create(Kind.SWIFT_SNEAK);
    }

    private static Enchantment create(Kind kind) {
        int id = FixedIds.enchantment(kind.name);
        return id < 0 ? null : new ModEnchantment(id, kind);
    }

    public static int level(Enchantment e, ItemStack stack) {
        return e == null || stack == null ? 0 : EnchantmentHelper.getEnchantmentLevel(e.effectId, stack);
    }

    private enum Kind {

        FROST_WALKER("frost_walker", 2, 2, 10, 10, 25, 10, EnumEnchantmentType.armor_feet, true),
        DEPTH_STRIDER("depth_strider", 2, 3, 10, 10, 25, 10, EnumEnchantmentType.armor_feet, false),
        MENDING("mending", 2, 1, 25, 25, 75, 25, EnumEnchantmentType.breakable, true),
        BINDING_CURSE("binding_curse", 1, 1, 25, 0, 50, 0, EnumEnchantmentType.armor, true),
        VANISHING_CURSE("vanishing_curse", 1, 1, 25, 0, 50, 0, EnumEnchantmentType.all, true),
        SWIFT_SNEAK("swift_sneak", 1, 3, 25, 25, 75, 25, EnumEnchantmentType.armor_legs, true);

        final String name;
        final int weight, maxLevel, minBase, minPerLevel, maxBase, maxPerLevel;
        final EnumEnchantmentType type;
        final boolean treasure;

        Kind(String name, int weight, int maxLevel, int minBase, int minPerLevel, int maxBase, int maxPerLevel,
            EnumEnchantmentType type, boolean treasure) {
            this.name = name;
            this.weight = weight;
            this.maxLevel = maxLevel;
            this.minBase = minBase;
            this.minPerLevel = minPerLevel;
            this.maxBase = maxBase;
            this.maxPerLevel = maxPerLevel;
            this.type = type;
            this.treasure = treasure;
        }

        boolean curse() {
            return this == BINDING_CURSE || this == VANISHING_CURSE;
        }
    }

    private static final class ModEnchantment extends Enchantment {

        private final Kind kind;

        ModEnchantment(int id, Kind kind) {
            super(id, kind.weight, kind.type);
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

        /** supported_items. */
        @Override
        public boolean canApply(ItemStack stack) {
            switch (this.kind) {
                case FROST_WALKER:
                case DEPTH_STRIDER:
                    return armor(stack, 3);
                case SWIFT_SNEAK:
                    return armor(stack, 2);
                case MENDING:
                    return durability(stack);
                case BINDING_CURSE:
                    return equippable(stack);
                default:
                    return durability(stack) || stack.getItem() == Items.compass || pumpkinOrSkull(stack);
            }
        }

        /** in_enchanting_table: the non-treasures, on their primary items (their supported ones). */
        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack) {
            return !this.kind.treasure && canApply(stack);
        }

        @Override
        public boolean isAllowedOnBooks() {
            return !this.kind.treasure;
        }

        /** exclusive_set/boots (Frost Walker, Depth Strider), exclusive_set/bow (Infinity, Mending). */
        @Override
        public boolean canApplyTogether(Enchantment other) {
            return super.canApplyTogether(other) && !excludes(this, other);
        }

        /** Enchantment.getFullname: curses red; a level shown unless both it and the max level are 1. */
        @Override
        public String getTranslatedName(int level) {
            String s = StatCollector.translateToLocal(getName());
            if (level != 1 || getMaxLevel() != 1) {
                s += " " + StatCollector.translateToLocal("enchantment.level." + level);
            }
            return this.kind.curse() ? EnumChatFormatting.RED + s : s;
        }
    }

    /** One of 26.3's exclusive sets these are in holds both (1.7.10's Infinity does not know Mending: MixinEnchantment). */
    public static boolean excludes(Enchantment a, Enchantment b) {
        return a != null && b != null
            && (a == FROST_WALKER && b == DEPTH_STRIDER || a == DEPTH_STRIDER && b == FROST_WALKER
                || a == MENDING && b == Enchantment.infinity
                || a == Enchantment.infinity && b == MENDING
                || a instanceof EnchantmentDamage && isModDamage(b)
                || isModDamage(a) && b instanceof EnchantmentDamage);
    }

    /** exclusive_set/damage's of the mod (Impaling, Density, Breach), which 1.7.10's damage enchantments do not know. */
    private static boolean isModDamage(Enchantment e) {
        return e == Tridents.IMPALING || e == Maces.DENSITY || e == Maces.BREACH;
    }

    private static boolean armor(ItemStack stack, int type) {
        return stack.getItem() instanceof ItemArmor && ((ItemArmor) stack.getItem()).armorType == type;
    }

    /**
     * enchantable/durability: armor (the four armor tags), elytra, shield, swords, axes, pickaxes, shovels, hoes, bow,
     * crossbow, trident, flint and steel, shears, brush, fishing rod, carrot and warped fungus on a stick, mace,
     * spears. 1.7.10 asks what takes damage (the same items, and other mods' tools).
     */
    private static boolean durability(ItemStack stack) {
        return stack.getItem()
            .isDamageable() || stack.getItem() instanceof ItemArmor
            || stack.getItem() instanceof ItemTool
            || stack.getItem() instanceof ItemBow
            || stack.getItem() instanceof ItemFishingRod
            || stack.getItem() instanceof ItemShears;
    }

    /** enchantable/equippable: armor, elytra, skulls, carved pumpkin (1.7.10's pumpkin is carved). */
    private static boolean equippable(ItemStack stack) {
        return stack.getItem() instanceof ItemArmor || stack.getItem() instanceof ItemElytra || pumpkinOrSkull(stack);
    }

    private static boolean pumpkinOrSkull(ItemStack stack) {
        if (stack.getItem() == Items.skull || stack.getItem() == Item.getItemFromBlock(Blocks.pumpkin)) {
            return true;
        }
        Block b = stack.getItem() instanceof ItemBlock ? ((ItemBlock) stack.getItem()).field_150939_a : null;
        return b instanceof BlockSkull || b instanceof BlockDragonHead;
    }

    // ------------------------------------------------------------------ random loot

    private static final class Data {

        List<String> random_loot = Collections.emptyList();
        List<String> all = Collections.emptyList();
    }

    private static List<Enchantment> randomLoot;

    /**
     * on_random_loot (enchantments.json), and other mods' enchantments 1.7.10 puts on books (theirs is none of 26.3's
     * names: they keep their place in random loot).
     */
    private static List<Enchantment> randomLoot() {
        if (randomLoot == null) {
            Data data;
            try (InputStream in = ModEnchantments.class.getResourceAsStream("/assets/futureold/enchantments.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("enchantments.json", e);
                data = new Data();
            }
            List<Enchantment> out = Enchantments26.of(data.random_loot);
            Set<Enchantment> known = new HashSet<>(Enchantments26.of(data.all));
            for (Enchantment e : Enchantment.enchantmentsList) {
                if (e != null && !known.contains(e) && e.isAllowedOnBooks()) {
                    out.add(e);
                }
            }
            randomLoot = out;
        }
        return randomLoot;
    }

    /**
     * EnchantWithLevelsFunction of on_random_loot, in place of 1.7.10's EnchantmentHelper.addRandomEnchantment (the
     * enchanting table's): fishing's treasures (WeightedRandomFishable.func_150708_a), some chests' books
     * ({@link #chestBook}). The stack is changed in place, a book becoming an enchanted book.
     */
    public static ItemStack enchantRandomLoot(Random random, ItemStack stack, int levels) {
        List<EnchantmentData> list = Enchantments26.selectEnchantment(random, stack, levels, randomLoot());
        if (stack.getItem() == Items.book) {
            stack.func_150996_a(Items.enchanted_book);
        }
        for (EnchantmentData d : list) {
            Enchantments26.enchant(stack, d.enchantmentobj, d.enchantmentLevel);
        }
        return stack;
    }

    /**
     * A chest's enchanted book (Forge's ChestGenHooks: Item.getChestGenBase of 1.7.10's book): the dungeon's, the
     * mineshaft's and the desert pyramid's are enchant_randomly of on_random_loot (one of them at a random level), the
     * jungle temple's and the stronghold's enchant_with_levels 30 of it ({@link #enchantRandomLoot}); other chests'
     * books (other mods') too.
     */
    public static WeightedRandomChestContent chestBook(ChestGenHooks chest, Random random,
        WeightedRandomChestContent original) {
        ItemStack book = new ItemStack(Items.book);
        if (chest == ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST)
            || chest == ChestGenHooks.getInfo(ChestGenHooks.MINESHAFT_CORRIDOR)
            || chest == ChestGenHooks.getInfo(ChestGenHooks.PYRAMID_DESERT_CHEST)) {
            List<Enchantment> options = randomLoot();
            book = new ItemStack(Items.enchanted_book);
            if (!options.isEmpty()) {
                Enchantment e = options.get(random.nextInt(options.size()));
                Enchantments26.enchant(book, e, Enchantments26.randomLevel(random, e));
            }
        } else {
            enchantRandomLoot(random, book, 30);
        }
        return new WeightedRandomChestContent(book, original.theMinimumChanceToGenerateItem,
            original.theMaximumChanceToGenerateItem, original.itemWeight);
    }

    // ------------------------------------------------------------------ Curse of Binding

    /** ArmorSlot.mayPickup: an armor slot's item with Curse of Binding stays on but in creative (MixinSlot). */
    public static boolean canTakeArmor(Slot slot, int i, EntityPlayer player) {
        if (BINDING_CURSE == null || !(slot.inventory instanceof InventoryPlayer)
            || player.capabilities.isCreativeMode) {
            return true;
        }
        InventoryPlayer inv = (InventoryPlayer) slot.inventory;
        return i < inv.mainInventory.length || i >= inv.mainInventory.length + inv.armorInventory.length
            || level(BINDING_CURSE, slot.getStack()) <= 0;
    }

    // ------------------------------------------------------------------ Curse of Vanishing

    public static boolean vanishes(ItemStack stack) {
        return stack != null && level(VANISHING_CURSE, stack) > 0;
    }

    /** Player.destroyVanishingCursedItems, before the inventory drops (MixinInventoryPlayer; the off hand's too). */
    public static void destroyVanishing(InventoryPlayer inv) {
        for (int i = 0; i < inv.mainInventory.length; i++) {
            if (vanishes(inv.mainInventory[i])) {
                inv.mainInventory[i] = null;
            }
        }
        for (int i = 0; i < inv.armorInventory.length; i++) {
            if (vanishes(inv.armorInventory[i])) {
                inv.armorInventory[i] = null;
            }
        }
        if (ModernHands.offhandEnabled() && vanishes(ModernHands.getOffhand(inv.player))) {
            ModernHands.setOffhand(inv.player, null);
        }
    }

    /** Mob.dropCustomDeathLoot: equipment with Curse of Vanishing is not dropped (MixinEntityLiving). */
    public static ItemStack droppedEquipment(EntityLiving mob, int slot) {
        ItemStack s = mob.getEquipmentInSlot(slot);
        return vanishes(s) ? null : s;
    }

    // ------------------------------------------------------------------ Swift Sneak

    /**
     * Attributes.SNEAKING_SPEED of the own player: 0.3, and 0.15 a level of Swift Sneak on its leggings (at most 1).
     */
    public static float sneakingSpeed(EntityPlayer p) {
        return Math.min(1.0F, 0.3F + 0.15F * level(SWIFT_SNEAK, p.getEquipmentInSlot(2)));
    }

    /**
     * LocalPlayer.modifyInput while moving slowly (isMovingSlowly: crouching or crawling): the sneaking speed in place
     * of the 0.3 the movement input already took (1.7.10's sneak key; Modern Poses' crawl out of water and forced
     * sneak). Called after the input is read (client MixinEntityPlayerSP).
     */
    public static void scaleSneakInput(EntityPlayer p, net.minecraft.util.MovementInput input) {
        float speed = sneakingSpeed(p);
        if (speed == 0.3F) {
            return;
        }
        String pose = ModernPoses.poseName(p);
        boolean slow = input.sneak || "sneak".equals(pose) || "crawl".equals(pose) && !p.isInWater();
        if (slow) {
            input.moveStrafe *= speed / 0.3F;
            input.moveForward *= speed / 0.3F;
        }
    }

    // ------------------------------------------------------------------ Mending

    /**
     * ExperienceOrb.repairPlayerItems: a random item of the player's equipment (hands, armor) that is damaged and
     * carries Mending takes 2 durability a point of the orb; what is left repairs the next, and the rest goes to the
     * player. Runs last, unless another handler took the orb.
     */
    public static final class Events {

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onPickupXp(PlayerPickupXpEvent event) {
            if (MENDING == null || !(event.entityPlayer instanceof EntityPlayerMP)) {
                return;
            }
            event.orb.xpValue = repairPlayerItems(event.entityPlayer, event.orb.xpValue);
        }
    }

    static int repairPlayerItems(EntityPlayer player, int amount) {
        while (amount > 0) {
            List<ItemStack> items = new ArrayList<>();
            for (int slot = 0; slot < 5; slot++) {
                add(items, player.getEquipmentInSlot(slot));
            }
            if (ModernHands.offhandEnabled()) {
                add(items, ModernHands.getOffhand(player));
            }
            if (items.isEmpty()) {
                return amount;
            }
            ItemStack stack = items.get(player.getRNG()
                .nextInt(items.size()));
            // modifyDurabilityToRepairFromXp: repair_with_xp multiplies by 2
            int toRepair = amount * 2;
            int repair = Math.min(toRepair, stack.getItemDamage());
            stack.setItemDamage(stack.getItemDamage() - repair);
            if (repair <= 0) {
                return 0;
            }
            amount -= repair * amount / toRepair;
        }
        return 0;
    }

    private static void add(List<ItemStack> items, ItemStack s) {
        if (s != null && s.isItemDamaged() && level(MENDING, s) > 0) {
            items.add(s);
        }
    }
}
