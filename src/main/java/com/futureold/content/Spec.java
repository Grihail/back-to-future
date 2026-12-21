package com.futureold.content;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;

/** The mod's content loaded from the generated blocks.json, items.json and recipes.json. */
public final class Spec {

    private Spec() {}

    /** One block id: its kind, and the 26.3 blocks it holds, told apart by meta. */
    public static final class BlockSpec {

        public String name;
        public String kind;
        public String material;
        public String sound;
        public boolean opaque = true;
        public float slip = 0.6F;
        /** Render pass: 1 for translucent blocks. */
        public int pass;
        public Integer opacity;
        /** Drawn from its baked 26.3 model (models.json). */
        public boolean model;
        /** Holds water in 26.3: takes a fluid into its cell (waterlog/Waterloggables). */
        public boolean water;
        /** Fire spread: encouragement, flammability. */
        public int[] fire;
        public List<VariantSpec> variants = new ArrayList<>();
    }

    /** One 26.3 block inside a block id. */
    public static final class VariantSpec {

        public int meta;
        /** The 26.3 name. */
        public String id;
        /** Sprite names; for glazed terracotta, the six faces per facing. */
        public JsonElement tex;
        public float hardness;
        /** Blast resistance as in 26.3. */
        public float resistance;
        public String tool;
        public int level;
        public int light;
        /** Absent: the block itself; "none": nothing; else {item, min, max, fortune}. */
        public JsonElement drop;
        public int[] xp;
        /** A behavior of its own: magma, infested, mud. */
        public String special;
        /** Doors and trapdoors of metal that open by hand (copper). */
        public boolean hand;
        /** The sprite of the item, for blocks whose item is drawn flat. */
        public String item;
        /** Taken whole with silk touch. */
        public boolean silk;
        /** Blocks it may stand on (references); null for any. */
        public List<String> support;
        /** Taken only with shears. */
        public boolean shears;
        /** Coral: what it turns into out of water. */
        public String dead;
        /** Coral fan: the fan on a wall it is set as against a side. */
        public String wall;
        /** Coral fan: the sprite of its item, drawn flat from the items' atlas. */
        public String flat;
        /** Concrete powder: the concrete it sets into in water. */
        public String concrete;
        /** Plants: width and height in pixels. */
        public int[] shape;
        /** Plants: tinted with the grass of the biome; leaves: with its foliage. */
        public boolean tint;
        /** Leaves: the sound they rustle with (26.3's AmbientLeavesBlockSoundPlayer). */
        public String ambient;
        /** Leaves: the blocks one of which they rustle beside. */
        public List<String> near;
        /** Mangrove leaves: the propagule bone meal hangs under them. */
        public String propagule;
        /** Leaves: the sapling they drop (26.3's chances by fortune). */
        public String sapling;
        /** The propagule: the blocks it hangs under. */
        public List<String> hangs;
        /** Saplings and the propagule: the tags their tree's growth reads (replaceable, keep_below...). */
        public Map<String, List<String>> tree;
        /** Meta of the variant this extra state belongs to (like lit deepslate redstone ore); null for a variant. */
        public Integer base;
    }

    public static final class DropSpec {

        public String item;
        public int min = 1;
        public int max = 1;
        /** "ore" (ore drops), "uniform" (one more per level) or null. */
        public String fortune;
    }

    public static final class ItemSpec {

        public String name;
        public List<ItemVariantSpec> variants = new ArrayList<>();
    }

    public static final class ItemVariantSpec {

        public int meta;
        public String id;
        public String tex;
    }

    public static final class RecipeSpec {

        /** Ore dictionary names and their members. */
        public Map<String, List<String>> ore;
        public List<Shaped> shaped = new ArrayList<>();
        public List<Shapeless> shapeless = new ArrayList<>();
        public List<Smelting> smelting = new ArrayList<>();
        /** The workstations' recipes (26.3's stonecutting, blasting and smoking). */
        public List<Smelting> stonecutting = new ArrayList<>();
        public List<Smelting> blasting = new ArrayList<>();
        public List<Smelting> smoking = new ArrayList<>();
        /** 26.3's crafting_transmute of one input and one material. */
        public List<Transmute> transmute = new ArrayList<>();
        /** 26.3's smithing_transform. */
        public List<Smithing> smithing = new ArrayList<>();
    }

    public static final class Smithing {

        public String template;
        public String base;
        public String addition;
        public String result;
    }

    public static final class Transmute {

        public String input;
        public String material;
        public String result;
    }

    public static final class Shaped {

        public List<String> pattern;
        public Map<String, String> key;
        public String result;
        public int count = 1;
        /** In place of vanilla's recipe of the result (26.3's of it takes the mod's things too). */
        public boolean replaces;
    }

    public static final class Shapeless {

        public List<String> ingredients;
        public String result;
        public int count = 1;
        /** In place of vanilla's recipe of the result (26.3's of it takes the mod's things too). */
        public boolean replaces;
        /** A suspicious stew's effects (26.3's suspicious_stew_effects component of the result). */
        public List<StewEffect> effects;
    }

    public static final class StewEffect {

        public String id;
        public int duration;
    }

    public static final class Smelting {

        public String input;
        public String result;
        public int count = 1;
        public float xp;
    }

    private static final class Blocks {

        List<BlockSpec> blocks;
    }

    private static final class Items {

        List<ItemSpec> items;
    }

    private static final Gson GSON = new Gson();

    public static List<BlockSpec> blocks() {
        return read("blocks.json", Blocks.class).blocks;
    }

    public static List<ItemSpec> items() {
        return read("items.json", Items.class).items;
    }

    public static RecipeSpec recipes() {
        return read("recipes.json", RecipeSpec.class);
    }

    public static <T> T parse(JsonElement e, Class<T> type) {
        return GSON.fromJson(e, type);
    }

    private static <T> T read(String file, Class<T> type) {
        String path = "/assets/futureold/" + file;
        try (InputStream in = Spec.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return GSON.fromJson(r, type);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read " + path, e);
        }
    }

}
