package com.futureold.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.item.EntityPainting.EnumArt;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.EnumHelper;

/** 26.3 painting variants on 1.7.10's EntityPainting, added as EnumArt values. */
public final class Paintings {

    /** A variant of 26.3: its id (without minecraft:), size in blocks, whether placeable and with an author. */
    public static final class Variant {

        public final String id;
        public final int width;
        public final int height;
        public final boolean placeable;
        public final boolean hasAuthor;
        public EnumArt art;

        Variant(String id, int width, int height, boolean placeable, boolean hasAuthor) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.placeable = placeable;
            this.hasAuthor = hasAuthor;
        }

        public int area() {
            return this.width * this.height;
        }
    }

    /** In 26.3's registry order (PaintingVariants.bootstrap). */
    private static final Map<String, Variant> BY_ID = new LinkedHashMap<>();
    private static final Map<EnumArt, Variant> BY_ART = new IdentityHashMap<>();

    private static void v(String id, int width, int height) {
        v(id, width, height, true, true);
    }

    private static void v(String id, int width, int height, boolean placeable, boolean hasAuthor) {
        BY_ID.put(id, new Variant(id, width, height, placeable, hasAuthor));
    }

    static {
        v("kebab", 1, 1);
        v("aztec", 1, 1);
        v("alban", 1, 1);
        v("aztec2", 1, 1);
        v("bomb", 1, 1);
        v("plant", 1, 1);
        v("wasteland", 1, 1);
        v("pool", 2, 1);
        v("courbet", 2, 1);
        v("sea", 2, 1);
        v("sunset", 2, 1);
        v("creebet", 2, 1);
        v("wanderer", 1, 2);
        v("graham", 1, 2);
        v("match", 2, 2);
        v("bust", 2, 2);
        v("stage", 2, 2);
        v("void", 2, 2);
        v("skull_and_roses", 2, 2);
        v("wither", 2, 2, true, false);
        v("fighters", 4, 2);
        v("pointer", 4, 4);
        v("pigscene", 4, 4);
        v("burning_skull", 4, 4);
        v("skeleton", 4, 3);
        v("earth", 2, 2, false, false);
        v("wind", 2, 2, false, false);
        v("water", 2, 2, false, false);
        v("fire", 2, 2, false, false);
        v("donkey_kong", 4, 3);
        v("baroque", 2, 2);
        v("humble", 2, 2);
        v("meditative", 1, 1);
        v("prairie_ride", 1, 2);
        v("unpacked", 4, 4);
        v("backyard", 3, 4);
        v("bouquet", 3, 3);
        v("cavebird", 3, 3);
        v("changing", 4, 2);
        v("cotan", 3, 3);
        v("endboss", 3, 3);
        v("fern", 3, 3);
        v("finding", 4, 2);
        v("lowmist", 4, 2);
        v("orb", 4, 4);
        v("owlemons", 3, 3);
        v("passage", 4, 2);
        v("pond", 3, 4);
        v("sunflowers", 3, 3);
        v("tides", 3, 3);
        v("dennis", 3, 3);
    }

    private Paintings() {}

    /** 1.7.10's title of a variant: skull_and_roses is SkullAndRoses. */
    private static String title(String id) {
        StringBuilder b = new StringBuilder();
        for (String part : id.split("_")) {
            b.append(Character.toUpperCase(part.charAt(0)))
                .append(part.substring(1));
        }
        return b.toString();
    }

    /** Ties the variants to 1.7.10's arts and adds the others (preInit, both sides: the packet names them). */
    public static void register() {
        Map<String, EnumArt> byTitle = new LinkedHashMap<>();
        for (EnumArt art : EnumArt.values()) {
            byTitle.put(art.title, art);
        }
        for (Variant v : BY_ID.values()) {
            String title = title(v.id);
            EnumArt art = byTitle.get(title);
            if (art == null) {
                art = EnumHelper
                    .addArt("FUTUREOLD_" + v.id.toUpperCase(java.util.Locale.ROOT), title, v.width * 16, v.height * 16, 0, 0);
            }
            v.art = art;
            BY_ART.put(art, v);
        }
    }

    /** The variant of an art, or null (another mod's). */
    public static Variant of(EnumArt art) {
        return art == null ? null : BY_ART.get(art);
    }

    /** The art of a variant id (minecraft:kebab or kebab), or null. */
    public static EnumArt byId(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        Variant v = BY_ID.get(id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id);
        return v == null ? null : v.art;
    }

    /** What Painting.create chooses among: the placeable variants, then other mods' arts. */
    private static List<EnumArt> placeable() {
        List<EnumArt> out = new ArrayList<>();
        for (Variant v : BY_ID.values()) {
            if (v.placeable && v.art != null) {
                out.add(v.art);
            }
        }
        for (EnumArt art : EnumArt.values()) {
            if (!BY_ART.containsKey(art)) {
                out.add(art);
            }
        }
        return out;
    }

    /** Picks one of the largest placeable variants that fit, at random. */
    public static void choose(EntityPainting p, int direction, Random random) {
        List<EnumArt> fit = new ArrayList<>();
        EnumArt tried = null;
        for (EnumArt art : placeable()) {
            p.art = art;
            p.setDirection(direction);
            tried = art;
            if (p.onValidSurface()) {
                fit.add(art);
            }
        }
        if (fit.isEmpty()) {
            if (tried != null) {
                p.art = tried;
                p.setDirection(direction);
            }
            return;
        }
        int largest = 0;
        for (EnumArt art : fit) {
            largest = Math.max(largest, art.sizeX * art.sizeY);
        }
        final int max = largest;
        fit.removeIf(art -> art.sizeX * art.sizeY < max);
        p.art = fit.get(random.nextInt(fit.size()));
        p.setDirection(direction);
    }

    /** The variant a painting item places (26.3's painting_variant component: {@code EntityTag.variant}), or null. */
    public static EnumArt ofItem(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound() || !stack.getTagCompound()
            .hasKey("EntityTag", 10)) {
            return null;
        }
        return byId(
            stack.getTagCompound()
                .getCompoundTag("EntityTag")
                .getString("variant"));
    }

    /** The item's variant replaces the chosen one; the painting is placed only if it fits. */
    public static void applyItem(EntityPainting p, ItemStack stack, int direction) {
        EnumArt art = ofItem(stack);
        if (art != null && p.onValidSurface()) {
            p.art = art;
            p.setDirection(direction);
        }
    }

    /** A painting item of each placeable variant for the creative tab, by area then width. */
    public static List<ItemStack> creativeStacks() {
        List<Variant> list = new ArrayList<>();
        for (Variant v : BY_ID.values()) {
            if (v.placeable) {
                list.add(v);
            }
        }
        list.sort((a, b) -> a.id.compareTo(b.id));
        Collections.sort(
            list,
            (a, b) -> a.area() != b.area() ? Integer.compare(a.area(), b.area()) : Integer.compare(a.width, b.width));
        List<ItemStack> out = new ArrayList<>();
        for (Variant v : list) {
            ItemStack stack = new ItemStack(Items.painting);
            NBTTagCompound entity = new NBTTagCompound();
            entity.setString("variant", "minecraft:" + v.id);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("EntityTag", entity);
            stack.setTagCompound(tag);
            out.add(stack);
        }
        return out;
    }

    /** The painting's own sound events (26.3's; 1.7.10's painting has none). */
    public static final String PLACE_SOUND = "futureold:entity.painting.place";
    public static final String BREAK_SOUND = "futureold:entity.painting.break";
}
