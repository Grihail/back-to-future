package com.futureold.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Nautilus armor: body armor for a tamed nautilus, values by material. */
public class ItemNautilusArmor extends Item {

    public static final String[] MATERIALS = { "copper", "iron", "gold", "diamond", "netherite" };
    private static final int[] DEFENSE = { 4, 5, 7, 11, 19 };
    private static final float[] TOUGHNESS = { 0.0F, 0.0F, 0.0F, 2.0F, 3.0F };
    private static final float[] KNOCKBACK = { 0.0F, 0.0F, 0.0F, 0.0F, 0.1F };

    public final int index;

    public ItemNautilusArmor(int index) {
        this.index = index;
        setMaxStackSize(1);
    }

    /** By its 26.3 id (copper_nautilus_armor, ..., golden_ for gold), or null. */
    public static ItemNautilusArmor of(String id) {
        if (!id.endsWith("_nautilus_armor")) {
            return null;
        }
        String m = id.substring(0, id.length() - "_nautilus_armor".length());
        if (m.equals("golden")) {
            m = "gold";
        }
        int i = java.util.Arrays.asList(MATERIALS)
            .indexOf(m);
        return i < 0 ? null : new ItemNautilusArmor(i);
    }

    public static boolean is(ItemStack s) {
        return s != null && s.getItem() instanceof ItemNautilusArmor;
    }

    public int defense() {
        return DEFENSE[this.index];
    }

    public float toughness() {
        return TOUGHNESS[this.index];
    }

    public float knockbackResistance() {
        return KNOCKBACK[this.index];
    }

    public String material() {
        return MATERIALS[this.index];
    }
}
