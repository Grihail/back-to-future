package com.futureold.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Harness: dyed body gear for adult happy ghasts, put on by click or dispenser, removed with shears. */
public class ItemHarness extends Item {

    /** DyeColor's order. */
    public static final String[] COLORS = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };

    public final int color;

    public ItemHarness(int color) {
        this.color = color;
        setMaxStackSize(1);
    }

    /** By its 26.3 id (white_harness, ...), or null. */
    public static ItemHarness of(String id) {
        if (!id.endsWith("_harness")) {
            return null;
        }
        int i = java.util.Arrays.asList(COLORS)
            .indexOf(id.substring(0, id.length() - "_harness".length()));
        return i < 0 ? null : new ItemHarness(i);
    }

    /** ItemTags.HARNESSES. */
    public static boolean is(ItemStack s) {
        return s != null && s.getItem() instanceof ItemHarness;
    }

    public String colorName() {
        return COLORS[this.color];
    }
}
