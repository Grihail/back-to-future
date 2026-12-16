package com.futureold.worldgen.platform;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.registries.BuiltInRegistries;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The table of {@link LegacyStates} without the game's classes (so the check, tools/worldgen/TerrainCheck, reads it
 * too): a 26.3 state's 1.7.10 registry name and meta, and a registry name and meta as a 26.3 state. The table is the
 * mod's own: debug_stick.json (vanilla blocks by 26.3's DataFixer table, and the mod's blocks that keep a state in
 * meta: each meta with its 26.3 id and properties) and blocks.json (the mod's other blocks: their 26.3 ids by meta). Of
 * the rows with the state's id, the one whose properties all agree with the state's and that has most of them wins
 * (the lowest meta of equals); a still liquid before a flowing one.
 */
public final class LegacyTable {

    static {
        // as 26.3's Bootstrap: the registries (with Fluids and Blocks) before anything naming a block
        BuiltInRegistries.bootstrap();
    }

    /** The table read backwards: per 1.7.10 registry name, per meta, its first row's 26.3 state (before {@link #load}). */
    private static final Map<String, Back[]> BACK = new HashMap<>();
    private static final Map<String, List<Row>> ROWS = load();

    private LegacyTable() {}

    /** A 1.7.10 registry name and meta. */
    public static final class Match {

        public final String registryName;
        public final int meta;

        Match(String registryName, int meta) {
            this.registryName = registryName;
            this.meta = meta;
        }

        @Override
        public String toString() {
            return registryName + ":" + meta;
        }
    }

    private static final class Row {

        final String registryName;
        final int meta;
        final Map<String, String> properties;

        Row(String registryName, int meta, Map<String, String> properties) {
            this.registryName = registryName;
            this.meta = meta;
            this.properties = properties;
        }
    }

    /** The 1.7.10 registry name and meta of a 26.3 state by the table, or null when no row agrees with it. */
    public static @Nullable Match match(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        Map<String, String> values = new HashMap<>();
        state.getValues().forEach(v -> values.put(v.property().getName(), v.valueName()));
        List<Row> rows = ROWS.get(id);
        if (rows == null) {
            return null;
        }
        Row best = best(rows, values);
        String face = values.get("face");
        String facing = values.get("facing");
        if (("floor".equals(face) || "ceiling".equals(face)) && OPPOSITE.containsKey(facing)
            && (best == null || !best.properties.containsKey("face"))) {
            // A button or lever on a floor or ceiling (26.3's ButtonBlock, LeverBlock: its shape there is its facing's
            // axis): the mod's rows keep one facing of each axis, and a row without face holds a wall only (1.7.10's
            // buttons): a floor button facing west was vanilla's wall button facing west, in the air, and one facing
            // south of the mod's woods air. The opposite facing is the same block there.
            Map<String, String> turned = new HashMap<>(values);
            turned.put("facing", OPPOSITE.get(facing));
            Row other = best(rows, turned);
            if (other != null && other.properties.containsKey("face")) {
                best = other;
            }
        }
        if (best == null && HUGE_MUSHROOM_BLOCKS.contains(id)) {
            // A huge mushroom's block with faces 1.7.10's metas do not hold (an abandoned camp's mushrooms: the cap
            // on top and bottom): the row with most faces alike
            best = nearest(rows, values);
        }
        if (best == null) {
            return null;
        }
        String registryName = multifaceId(best.registryName, values);
        if (registryName.equals("minecraft:double_plant") && "upper".equals(values.get("half"))) {
            // 1.7.10's upper half is meta 8 of every kind (the table has only the lower halves: the kind is theirs)
            return new Match(registryName, 8);
        }
        return new Match(registryName, best.meta);
    }

    private static final Set<String> HUGE_MUSHROOM_BLOCKS = Set.of("minecraft:brown_mushroom_block",
        "minecraft:red_mushroom_block", "minecraft:mushroom_stem");

    /**
     * The row with most faces alike; of equals the one that keeps more of the state's skin faces, then the lowest meta.
     * 26.4's red mushroom has the skin on one side only of the middle block of a cap's side (no skin on top, under
     * another cap block): 1.7.10 has that side with the top (a hidden face) or pores all around, as far from the state.
     */
    private static @Nullable Row nearest(List<Row> rows, Map<String, String> values) {
        Row best = null;
        int bestScore = -1;
        for (Row r : rows) {
            int score = 0;
            for (Map.Entry<String, String> p : r.properties.entrySet()) {
                if (p.getValue().equals(values.get(p.getKey()))) {
                    // a face alike outweighs every skin face (six at most)
                    score += "true".equals(p.getValue()) ? 9 : 8;
                }
            }
            if (score > bestScore || score == bestScore && r.meta < best.meta) {
                best = r;
                bestScore = score;
            }
        }
        return best;
    }

    private static final Map<String, String> OPPOSITE = Map.of("north", "south", "south", "north", "east", "west", "west", "east");

    private static @Nullable Row best(List<Row> rows, Map<String, String> values) {
        Row best = null;
        int bestScore = -1;
        for (Row r : rows) {
            int score = 0;
            boolean agrees = true;
            for (Map.Entry<String, String> p : r.properties.entrySet()) {
                String v = values.get(p.getKey());
                if (v == null) {
                    continue;
                }
                if (!v.equals(p.getValue())) {
                    agrees = false;
                    break;
                }
                score++;
            }
            // a still liquid (minecraft:water) before a flowing one (minecraft:flowing_water)
            if (agrees && !r.registryName.startsWith("minecraft:flowing_")) {
                score += 1000;
            }
            if (agrees && (score > bestScore || score == bestScore && r.meta < best.meta)) {
                best = r;
                bestScore = score;
            }
        }
        return best;
    }

    /**
     * The mod's faces on blocks (glow lichen, sculk vein, resin clump: BlockGlowLichen) keep down, up, north and south
     * in the meta and west and east in the id: id k (the first, then _1, _2, _3) holds west for bit 0 and east for
     * bit 1. The table has no west and east (the debug stick cannot change the id), so the id is the state's.
     */
    private static String multifaceId(String registryName, Map<String, String> values) {
        if (!registryName.startsWith("futureold:") || !values.containsKey("west") || !values.containsKey("east")) {
            return registryName;
        }
        String base = registryName.replaceFirst("_[123]$", "");
        if (!ROWS_BY_REGISTRY.contains(base + "_1")) {
            return registryName;
        }
        int k = ("true".equals(values.get("west")) ? 1 : 0) | ("true".equals(values.get("east")) ? 2 : 0);
        return k == 0 ? base : base + "_" + k;
    }

    /** The registry names the table has. */
    private static final Set<String> ROWS_BY_REGISTRY = registries();

    private static Set<String> registries() {
        Set<String> out = new HashSet<>();
        for (List<Row> rows : ROWS.values()) {
            for (Row r : rows) {
                out.add(r.registryName);
            }
        }
        return out;
    }

    private static Map<String, List<Row>> load() {
        Map<String, List<Row>> rows = new HashMap<>();
        JsonObject debug = json("/assets/futureold/debug_stick.json").getAsJsonObject();
        JsonArray layouts = debug.getAsJsonArray("layouts");
        for (Map.Entry<String, JsonElement> e : debug.getAsJsonObject("blocks").entrySet()) {
            JsonArray block = e.getValue().getAsJsonArray();
            JsonObject layout = layouts.get(block.get(0).getAsInt()).getAsJsonObject();
            JsonArray names = block.get(1).getAsJsonArray();
            JsonArray slots = layout.getAsJsonArray("slots");
            for (JsonElement rowJson : layout.getAsJsonArray("rows")) {
                JsonArray row = rowJson.getAsJsonArray();
                int meta = row.get(0).getAsInt();
                int slot = row.get(1).getAsInt();
                JsonArray props = slots.get(slot).getAsJsonArray();
                Map<String, String> p = new HashMap<>();
                for (int i = 0; i < props.size(); i++) {
                    JsonArray prop = props.get(i).getAsJsonArray();
                    p.put(prop.get(0).getAsString(), prop.get(1).getAsJsonArray().get(row.get(2 + i).getAsInt()).getAsString());
                }
                add(rows, "minecraft:" + names.get(slot).getAsString(), new Row(e.getKey(), meta, p));
                back(e.getKey(), meta, "minecraft:" + names.get(slot).getAsString(), p);
            }
        }
        for (JsonElement b : json("/assets/futureold/blocks.json").getAsJsonObject().getAsJsonArray("blocks")) {
            JsonObject block = b.getAsJsonObject();
            String registry = "futureold:" + block.get("name").getAsString();
            if (debug.getAsJsonObject("blocks").has(registry)) {
                continue;
            }
            for (JsonElement v : block.getAsJsonArray("variants")) {
                JsonObject variant = v.getAsJsonObject();
                add(rows, "minecraft:" + variant.get("id").getAsString(),
                    new Row(registry, variant.get("meta").getAsInt(), new HashMap<>()));
                back(registry, variant.get("meta").getAsInt(), "minecraft:" + variant.get("id").getAsString(), new HashMap<>());
            }
        }
        dropUnkept(rows);
        return rows;
    }

    /**
     * A property that every row of a block (of one half, for a two-block one) has with the same value is not kept in
     * 1.7.10's meta: the table only fills it in (1.12's upper door half is facing=east, open=false whatever the lower
     * one, which keeps them; the lower one is hinge=right, powered=false, which the upper keeps). It is not compared:
     * a state with another value is the same block, not air (a door's upper half facing north was air, and its lower
     * half, alone, invisible, broke into an item at the first signal).
     */
    private static void dropUnkept(Map<String, List<Row>> rows) {
        for (List<Row> block : rows.values()) {
            Map<String, List<Row>> byHalf = new HashMap<>();
            for (Row r : block) {
                byHalf.computeIfAbsent(String.valueOf(r.properties.get("half")), k -> new ArrayList<>()).add(r);
            }
            for (List<Row> group : byHalf.values()) {
                Set<String> constant = new HashSet<>(group.get(0).properties.keySet());
                constant.remove("half");
                for (Row r : group) {
                    constant.removeIf(k -> !group.get(0).properties.get(k).equals(r.properties.get(k)));
                }
                for (Row r : group) {
                    r.properties.keySet().removeAll(constant);
                }
            }
        }
    }

    // ---- backwards: a 1.7.10 registry name and meta as a 26.3 state ----

    /** A row read backwards: the 26.3 id and the properties (all the row has: {@link #dropUnkept} is not applied). */
    private static final class Back {

        final String id;
        final Map<String, String> properties;

        Back(String id, Map<String, String> properties) {
            this.id = id;
            this.properties = properties;
        }
    }

    private static void back(String registryName, int meta, String id, Map<String, String> properties) {
        if (meta < 0 || meta > 15) {
            return;
        }
        Back[] byMeta = BACK.computeIfAbsent(registryName, k -> new Back[16]);
        if (byMeta[meta] == null) {
            byMeta[meta] = new Back(id, new HashMap<>(properties));
        }
    }

    /**
     * The 26.3 state of a 1.7.10 registry name and meta: the table's first row of the meta, with the faces west and east
     * of the mod's faces on blocks from the id ({@link #multifaceId}); null when the table has no row.
     */
    public static @Nullable BlockState back(String registryName, int meta) {
        Back[] rows = BACK.get(registryName);
        return rows == null || rows[meta & 15] == null ? null : build(registryName, rows[meta & 15]);
    }

    private static @Nullable BlockState build(String registryName, Back row) {
        com.futureold.worldgen.world.level.block.Block block = BuiltInRegistries.BLOCK
            .getValue(com.futureold.worldgen.resources.Identifier.parse(row.id));
        if (block == null) {
            return null;
        }
        Map<String, String> values = new HashMap<>(row.properties);
        String base = registryName.replaceFirst("_[123]$", "");
        if (registryName.startsWith("futureold:") && ROWS_BY_REGISTRY.contains(base + "_1")) {
            int k = base.equals(registryName) ? 0 : registryName.charAt(registryName.length() - 1) - '0';
            values.put("west", String.valueOf((k & 1) != 0));
            values.put("east", String.valueOf((k & 2) != 0));
        }
        BlockState state = block.defaultBlockState();
        com.futureold.worldgen.world.level.block.state.StateDefinition<com.futureold.worldgen.world.level.block.Block, BlockState> definition = block
            .getStateDefinition();
        for (Map.Entry<String, String> v : values.entrySet()) {
            com.futureold.worldgen.world.level.block.state.properties.Property<?> property = definition.getProperty(v.getKey());
            if (property != null) {
                state = with(state, property, v.getValue());
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state,
        com.futureold.worldgen.world.level.block.state.properties.Property<T> property, String value) {
        java.util.Optional<T> v = property.getValue(value);
        return v.isPresent() ? state.setValue(property, v.get()) : state;
    }

    private static void add(Map<String, List<Row>> rows, String id, Row row) {
        rows.computeIfAbsent(id, k -> new ArrayList<>()).add(row);
    }

    private static JsonElement json(String path) {
        try (InputStream in = LegacyTable.class.getResourceAsStream(path);
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read " + path, e);
        }
    }
}
