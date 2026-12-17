package com.futureold.compat.nei;

import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.futureold.FutureOld;
import com.futureold.item.CreativeOrder;

import codechicken.nei.NEIClientConfig;
import codechicken.nei.api.API;

/**
 * NEI's item panel in the order of the creative tabs (item/CreativeOrder: 26.4's). NEI sorts by the mod, then by the
 * item's number, so the mod's blocks and items came after all of vanilla's, in the order they were registered, not
 * beside their kind: the discs, the planks, the eggs. Vanilla's and the mod's that no tab lists come after those, and
 * other mods' after them, by NEI's own orders. It is one more of NEI's sort orders, put first once; moved in NEI's
 * options, it stays where it was moved.
 */
final class CreativeSort implements Comparator<ItemStack> {

    private static final String NAME = "futureold.itemsort.creative";
    private static final String SETTING = "inventory.itemsort";

    /** An item's places: by damage, by damage and tag, and its first one for its other forms. */
    private static final class Places {

        final int first;
        final Map<Integer, Integer> plain = new HashMap<>();
        final Map<Integer, Map<NBTTagCompound, Integer>> tagged = new HashMap<>();

        Places(int first) {
            this.first = first;
        }
    }

    private final Map<Item, Places> places = new IdentityHashMap<>();

    private CreativeSort() {
        int i = 0;
        for (ItemStack s : CreativeOrder.all()) {
            int at = i++;
            String name = Item.itemRegistry.getNameForObject(s.getItem());
            if (name == null || !name.startsWith("minecraft:") && !name.startsWith(FutureOld.MOD_ID + ":")) {
                continue;
            }
            Places p = this.places.computeIfAbsent(s.getItem(), k -> new Places(at));
            if (s.hasTagCompound()) {
                p.tagged.computeIfAbsent(s.getItemDamage(), k -> new HashMap<>())
                    .putIfAbsent(s.getTagCompound(), at);
            } else {
                p.plain.putIfAbsent(s.getItemDamage(), at);
            }
        }
    }

    private int place(ItemStack s) {
        Places p = this.places.get(s.getItem());
        if (p == null) {
            return Integer.MAX_VALUE;
        }
        if (s.hasTagCompound()) {
            Map<NBTTagCompound, Integer> tagged = p.tagged.get(s.getItemDamage());
            Integer at = tagged == null ? null : tagged.get(s.getTagCompound());
            if (at != null) {
                return at;
            }
        }
        Integer at = p.plain.get(s.getItemDamage());
        return at != null ? at : p.first;
    }

    @Override
    public int compare(ItemStack a, ItemStack b) {
        return Integer.compare(place(a), place(b));
    }

    /** Call in loadConfig: NEI reads its setting after the plugins. */
    static void register() {
        API.addSortOption(NAME, new CreativeSort());
        String set = NEIClientConfig.getStringSetting(SETTING);
        if (set == null || !set.contains(NAME)) {
            NEIClientConfig.getSetting(SETTING)
                .setValue(set == null || set.isEmpty() ? NAME : NAME + "," + set);
        }
    }
}
