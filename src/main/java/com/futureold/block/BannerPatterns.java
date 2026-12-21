package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.FutureOld;
import com.futureold.content.Refs;

/** Banner patterns and a banner's layers, stored in NBT as "Patterns". */
public final class BannerPatterns {

    /** 26.3's limit of a banner's layers in the loom. */
    public static final int MAX = 6;
    /** Forge's dye names, in 26.3's color order. */
    private static final String[] DYES = { "dyeWhite", "dyeOrange", "dyeMagenta", "dyeLightBlue", "dyeYellow",
        "dyeLime", "dyePink", "dyeGray", "dyeLightGray", "dyeCyan", "dyePurple", "dyeBlue", "dyeBrown", "dyeGreen",
        "dyeRed", "dyeBlack" };
    /** 26.3's color names (the layers' names). */
    public static final String[] COLOR_NAMES = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };

    private static Data data;

    private BannerPatterns() {}

    private static final class Data {

        List<String> patterns;
        List<String> plain;
        Map<String, List<String>> items;
    }

    private static synchronized Data data() {
        if (data == null) {
            try (InputStream in = BannerPatterns.class.getResourceAsStream("/assets/futureold/banner.json")) {
                data = new com.google.gson.Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("banner.json", e);
                data = new Data();
                data.patterns = new ArrayList<>();
                data.plain = new ArrayList<>();
                data.items = Collections.emptyMap();
            }
        }
        return data;
    }

    /** One layer: a pattern in a color. */
    public static final class Layer {

        public final String pattern;
        public final int color;

        public Layer(String pattern, int color) {
            this.pattern = pattern;
            this.color = color;
        }
    }

    /** The loom's choice: the patterns of a pattern item, or with none those needing no item. */
    public static List<String> selectable(ItemStack patternItem) {
        if (patternItem == null) {
            return data().plain;
        }
        List<String> p = patterns(patternItem);
        return p == null ? Collections.<String>emptyList() : p;
    }

    /** The patterns a pattern item gives, null if it is none. */
    public static List<String> patterns(ItemStack s) {
        if (s == null) {
            return null;
        }
        for (Map.Entry<String, List<String>> e : data().items.entrySet()) {
            ItemStack r = Refs.stack(e.getKey(), 1);
            if (r != null && r.getItem() == s.getItem() && r.getItemDamage() == s.getItemDamage()) {
                return e.getValue();
            }
        }
        return null;
    }

    /** Pattern items (references) and the patterns each gives. */
    public static Map<String, List<String>> patternItems() {
        return Collections.unmodifiableMap(data().items);
    }

    /** The ore name of a color's dyes (26.3's order). */
    public static String dyeName(int color) {
        return DYES[color];
    }

    /** A dye's color (26.3's order), -1 if it is none. */
    public static int dyeColor(ItemStack s) {
        if (s == null) {
            return -1;
        }
        for (int id : OreDictionary.getOreIDs(s)) {
            String name = OreDictionary.getOreName(id);
            for (int c = 0; c < DYES.length; c++) {
                if (DYES[c].equals(name)) {
                    return c;
                }
            }
        }
        return -1;
    }

    public static List<Layer> read(NBTTagCompound tag) {
        List<Layer> out = new ArrayList<>();
        if (tag == null || !tag.hasKey("Patterns", 9)) {
            return out;
        }
        NBTTagList list = tag.getTagList("Patterns", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound l = list.getCompoundTagAt(i);
            out.add(new Layer(l.getString("P"), l.getInteger("C") & 15));
        }
        return out;
    }

    /** The layers into a tag (none: the key removed). */
    public static void write(NBTTagCompound tag, List<Layer> layers) {
        if (layers.isEmpty()) {
            tag.removeTag("Patterns");
            return;
        }
        NBTTagList list = new NBTTagList();
        for (Layer l : layers) {
            NBTTagCompound c = new NBTTagCompound();
            c.setString("P", l.pattern);
            c.setInteger("C", l.color);
            list.appendTag(c);
        }
        tag.setTag("Patterns", list);
    }

    /** An item's layers, cached per NBT tag since items are drawn every frame. */
    public static List<Layer> of(ItemStack s) {
        NBTTagCompound tag = s == null ? null : s.getTagCompound();
        if (tag == null || !tag.hasKey("Patterns", 9)) {
            return Collections.emptyList();
        }
        synchronized (CACHE) {
            List<Layer> l = CACHE.get(tag);
            if (l == null) {
                l = Collections.unmodifiableList(read(tag));
                CACHE.put(tag, l);
            }
            return l;
        }
    }

    /** Layers by the very tag they were read from (weakly: gone with the tag). */
    private static final Map<NBTTagCompound, List<Layer>> CACHE = new java.util.WeakHashMap<>();

    /** A copy of a banner item with these layers. */
    public static ItemStack with(ItemStack banner, List<Layer> layers) {
        ItemStack out = banner.copy();
        out.stackSize = 1;
        NBTTagCompound tag = out.hasTagCompound() ? out.getTagCompound() : new NBTTagCompound();
        write(tag, layers);
        out.setTagCompound(tag.hasNoTags() ? null : tag);
        return out;
    }

}
