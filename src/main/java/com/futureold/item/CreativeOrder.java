package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.futureold.content.Refs;
import com.google.gson.Gson;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The creative tabs of 26.3 (building, colored, natural, functional, redstone blocks, tools, combat, food, ingredients,
 * spawn eggs) in place of vanilla's ten, with their items in 26.3's order (creative.json, made by
 * tools/blocks/generate.py from 26.3's CreativeModeTabs). What those lists do not name, of vanilla, this mod or other
 * mods that use vanilla's tabs, comes after them, in the tab that stands for its old one.
 */
public final class CreativeOrder {

    /** Vanilla's tab places taken: all but search (5) and the inventory (11). */
    private static final int[] PLACES = { 0, 1, 2, 3, 4, 6, 7, 8, 9, 10 };

    private static final class File {

        List<TabFile> tabs;
        /** generateSuspiciousStews: each flower's stew effects, in 26.3's order (ItemSuspiciousStew). */
        List<List<com.futureold.content.Spec.StewEffect>> suspicious_stews;
    }

    private static final class TabFile {

        String name;
        String icon;
        List<String> items;
    }

    public static Tab[] tabs;
    private static File file;
    /** Vanilla's old tabs -> the new tab that takes their items. */
    private static final Map<CreativeTabs, Integer> OLD = new IdentityHashMap<>();
    private static List<List<ItemStack>> contents;

    private CreativeOrder() {}

    /** Puts the tabs in place; call in pre-init before items are made. */
    public static void init() {
        try (InputStream in = CreativeOrder.class.getResourceAsStream("/assets/futureold/creative.json");
            Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            file = new Gson().fromJson(r, File.class);
        } catch (java.io.IOException | NullPointerException e) {
            throw new IllegalStateException("Cannot read creative.json", e);
        }
        OLD.put(CreativeTabs.tabBlock, 0);
        OLD.put(CreativeTabs.tabDecorations, 3);
        OLD.put(CreativeTabs.tabRedstone, 4);
        OLD.put(CreativeTabs.tabTransport, 5);
        OLD.put(CreativeTabs.tabMisc, 5);
        OLD.put(CreativeTabs.tabTools, 5);
        OLD.put(CreativeTabs.tabCombat, 6);
        OLD.put(CreativeTabs.tabFood, 7);
        OLD.put(CreativeTabs.tabBrewing, 8);
        OLD.put(CreativeTabs.tabMaterials, 8);
        tabs = new Tab[PLACES.length];
        for (int i = 0; i < PLACES.length; i++) {
            TabFile t = file.tabs.get(i);
            tabs[i] = new Tab(PLACES[i], i, t.name, t.icon);
        }
    }

    /** The tab of the mod's things for the search (their order is the tabs' lists). */
    public static CreativeTabs modTab() {
        return tabs[0];
    }

    /** The generated groups a tab ends with, which what its list does not name comes before. */
    private static final Set<String> TRAILING = new HashSet<>(
        java.util.Arrays.asList("@enchanted_books", "@potions", "@tipped_arrows", "@spawn_eggs"));

    private static String key(ItemStack s) {
        return Item.getIdFromItem(s.getItem()) + ":" + s.getItemDamage();
    }

    @SuppressWarnings("unchecked")
    private static synchronized List<List<ItemStack>> contents() {
        if (contents != null) {
            return contents;
        }
        List<List<ItemStack>> out = new ArrayList<>();
        Set<String> listed = new HashSet<>();
        // The items any tab lists (in any form): their other forms (other NBT) are not added again
        Set<Item> listedItems = java.util.Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
        // Where each tab takes what its list does not name: before its trailing generated groups (26.3 ends the
        // ingredients with the enchanted books, the food with the potions, the combat tab with the tipped arrows)
        int[] restAt = new int[file.tabs.size()];
        int tabIndex = 0;
        for (TabFile t : file.tabs) {
            List<ItemStack> list = new ArrayList<>();
            int trailing = t.items.size();
            while (trailing > 0 && TRAILING.contains(t.items.get(trailing - 1))) {
                trailing--;
            }
            int refIndex = 0;
            for (String ref : t.items) {
                if (refIndex++ == trailing) {
                    restAt[tabIndex] = list.size();
                }
                List<ItemStack> add = new ArrayList<>();
                switch (ref) {
                    case "@potions":
                        // 26.3's generatePotionEffectTypes: each potion of its registry (item/ModPotions), then the
                        // splash ones, then the lingering ones
                        for (String container : new String[] { "potion", "splash_potion", "lingering_potion" }) {
                            ModPotions.addAll(container, add);
                        }
                        break;
                    case "@tipped_arrows":
                        // 26.3's: a tipped arrow of each potion (as the potions)
                        ModPotions.addAll("tipped_arrow", add);
                        break;
                    case "@goat_horns":
                        // 26.3's generateInstrumentTypes: a goat horn of each instrument (ItemGoatHorn)
                        ItemStack horn = ModItems.stack("goat_horn", 1);
                        if (horn != null) {
                            horn.getItem()
                                .getSubItems(horn.getItem(), CreativeTabs.tabTools, add);
                        }
                        break;
                    case "@suspicious_stews":
                        // 26.3's generateSuspiciousStews: a stew of each flower's effects
                        if (file.suspicious_stews != null) {
                            for (List<com.futureold.content.Spec.StewEffect> effects : file.suspicious_stews) {
                                ItemStack stew = ModItems.stack("suspicious_stew", 1);
                                if (stew != null) {
                                    ItemSuspiciousStew.setEffects(stew, effects);
                                    add.add(stew);
                                }
                            }
                        }
                        // 26.3 lists no stew without effects
                        ItemStack plainStew = ModItems.stack("suspicious_stew", 1);
                        if (plainStew != null) {
                            listed.add(key(plainStew));
                        }
                        break;
                    case "@ominous_bottles":
                        // 26.3's generateOminousBottles: a bottle of each level (ItemOminousBottle)
                        ItemStack bottle = ModItems.stack("ominous_bottle", 1);
                        if (bottle != null) {
                            bottle.getItem()
                                .getSubItems(bottle.getItem(), CreativeTabs.tabBrewing, add);
                        }
                        break;
                    case "@ominous_banner":
                        // Raid.getOminousBannerInstance after the banners
                        ItemStack ominous = com.futureold.block.OminousBanner.create();
                        if (ominous != null) {
                            add.add(ominous);
                        }
                        break;
                    case "@fireworks":
                        add.addAll(Fireworks.allDurations());
                        // 26.3 lists no rocket without a flight
                        listed.add(key(new ItemStack(Items.fireworks)));
                        break;
                    case "@enchanted_books":
                        for (Enchantment e : Enchantment.enchantmentsList) {
                            if (e != null && e.type != null) {
                                add.add(
                                    Items.enchanted_book
                                        .getEnchantedItemStack(new EnchantmentData(e, e.getMaxLevel())));
                            }
                        }
                        break;
                    case "@paintings":
                        // 26.3's generatePresetPaintings: a painting of each placeable variant (entity/Paintings)
                        add.addAll(com.futureold.entity.Paintings.creativeStacks());
                        break;
                    case "@ominous_vault":
                        // The vault's item of damage 1 (block/BlockVault)
                        net.minecraft.block.Block vault = com.futureold.block.ModBlocks.get("vault");
                        if (vault != null) {
                            add.add(new ItemStack(Item.getItemFromBlock(vault), 1, 1));
                        }
                        break;
                    case "@spawn_eggs":
                        // The eggs not listed by name (other mods' creatures)
                        List<ItemStack> eggs = new ArrayList<>();
                        Items.spawn_egg.getSubItems(Items.spawn_egg, CreativeTabs.tabMisc, eggs);
                        for (ItemStack e : eggs) {
                            if (!listed.contains(key(e))) {
                                add.add(e);
                            }
                        }
                        break;
                    default:
                        ItemStack s = Refs.stack(ref, 1);
                        if (s != null) {
                            add.add(s);
                        }
                        break;
                }
                for (ItemStack s : add) {
                    list.add(s);
                    listedItems.add(s.getItem());
                    if (!s.hasTagCompound()) {
                        listed.add(key(s));
                    }
                }
            }
            if (trailing == t.items.size()) {
                restAt[tabIndex] = list.size();
            }
            out.add(list);
            tabIndex++;
        }
        // The rest: what the old tabs held (vanilla's, other mods' items in vanilla's tabs). The mod's items are all in
        // 26.3's lists: one listed there shows no other kind (the tipped arrows' and lingering potions' damages of
        // 1.7.10's splash potions 26.3 has not, a stack's other NBT); one in no list (the debug stick) goes to the
        // tools, not to the building blocks the mod's tab stands at
        for (Object o : Item.itemRegistry) {
            Item item = (Item) o;
            CreativeTabs old = item.getCreativeTab();
            boolean mod = old == modTab();
            if (mod && listedItems.contains(item)) {
                continue;
            }
            Integer to = mod ? Integer.valueOf(5) : OLD.get(old);
            if (to == null || item == Items.enchanted_book || item == Items.potionitem || item == Items.spawn_egg) {
                continue;
            }
            List<ItemStack> subs = new ArrayList<>();
            item.getSubItems(item, old, subs);
            for (ItemStack s : subs) {
                if (s.hasTagCompound() ? !listedItems.contains(item) : listed.add(key(s))) {
                    out.get(to)
                        .add(restAt[to]++, s);
                }
            }
        }
        contents = out;
        return out;
    }

    /** All the tabs' stacks in their order (compat/nei/CreativeSort). */
    public static List<ItemStack> all() {
        List<ItemStack> out = new ArrayList<>();
        for (List<ItemStack> tab : contents()) {
            out.addAll(tab);
        }
        return out;
    }

    /** One of 26.3's tabs, at the place of a vanilla one. */
    public static final class Tab extends CreativeTabs {

        private final int number;
        private final String icon;

        Tab(int place, int number, String label, String icon) {
            super(place, label);
            this.number = number;
            this.icon = icon;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public Item getTabIconItem() {
            ItemStack s = Refs.stack(this.icon, 1);
            return s == null ? Items.stick : s.getItem();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int func_151243_f() {
            ItemStack s = Refs.stack(this.icon, 1);
            return s == null ? 0 : s.getItemDamage();
        }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "rawtypes", "unchecked" })
        public void displayAllReleventItems(List list) {
            list.addAll(contents().get(this.number));
        }
    }

}
