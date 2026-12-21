package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.BlockSlab;

import com.futureold.FutureOld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Block states the debug stick sees, mapped from metas by the generator's debug_stick.json. */
public final class DebugStates {

    /** The property of a block of unknown metas. */
    public static final String META = "meta";

    private static Map<String, Table> tables;
    /** Vanilla classes with their vanilla block, for other mods' blocks. */
    private static final Map<Class<?>, Table> BY_CLASS = new IdentityHashMap<>();
    private static final Map<Block, Table> BY_BLOCK = new IdentityHashMap<>();
    private static final Table NONE = new Table(false);

    private DebugStates() {}

    /** One meta's 26.3 state: its block's 26.3 name and the properties its meta keeps. */
    public static final class State {

        public final int meta;
        public final String name;
        public final Map<String, String> props;

        State(int meta, String name, Map<String, String> props) {
            this.meta = meta;
            this.name = name;
            this.props = props;
        }
    }

    /** The states of a block's metas. */
    public static final class Table {

        /** A vanilla block's table read for a block of another mod (named by its own registry name). */
        public final boolean borrowed;
        final State[] byMeta = new State[16];
        final Map<String, List<State>> byName = new HashMap<>();
        final Map<String, List<String>> props = new HashMap<>();
        final Map<String, Map<String, List<String>>> values = new HashMap<>();

        Table(boolean borrowed) {
            this.borrowed = borrowed;
        }

        Table borrow() {
            Table t = new Table(true);
            System.arraycopy(this.byMeta, 0, t.byMeta, 0, 16);
            t.byName.putAll(this.byName);
            t.props.putAll(this.props);
            t.values.putAll(this.values);
            return t;
        }

        /** The state of a meta, or null for a meta the table does not know. */
        public State state(int meta) {
            return meta >= 0 && meta < 16 ? this.byMeta[meta] : null;
        }

        /** The properties of a state's block, in 26.3's order (by name: StateDefinition's sorted map). */
        public List<String> properties(State s) {
            List<String> p = this.props.get(s.name);
            return p == null ? Collections.<String>emptyList() : p;
        }

        boolean hasProperties() {
            for (List<String> p : this.props.values()) {
                if (!p.isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        /** The meta for the next or previous value of a property, skipping values no meta has. */
        public int cycle(State s, String property, boolean backward) {
            List<String> vals = this.values.get(s.name)
                .get(property);
            int n = vals.size();
            int at = vals.indexOf(s.props.get(property));
            for (int k = 1; k < n; k++) {
                String v = vals.get(Math.floorMod(at + (backward ? -k : k), n));
                State best = null;
                int bestSame = -1;
                for (State o : this.byName.get(s.name)) {
                    if (!v.equals(o.props.get(property))) {
                        continue;
                    }
                    int same = 0;
                    for (Map.Entry<String, String> e : s.props.entrySet()) {
                        if (!e.getKey()
                            .equals(property) && e.getValue()
                                .equals(o.props.get(e.getKey()))) {
                            same++;
                        }
                    }
                    if (same > bestSame) {
                        best = o;
                        bestSame = same;
                    }
                }
                if (best != null) {
                    return best.meta;
                }
            }
            return s.meta;
        }
    }

    /** The table of a block's metas, or null when they are unknown (its one property is then its meta). */
    public static synchronized Table of(Block block) {
        load();
        Table t = BY_BLOCK.get(block);
        if (t == null) {
            t = find(block);
            BY_BLOCK.put(block, t);
        }
        return t == NONE ? null : t;
    }

    private static Table find(Block block) {
        Object name = Block.blockRegistry.getNameForObject(block);
        Table t = name == null ? null : tables.get(name.toString());
        if (t != null) {
            return t;
        }
        // Another mod's block of a vanilla class
        for (Class<?> c = block.getClass(); c != null && c != Block.class; c = c.getSuperclass()) {
            Table v = BY_CLASS.get(c);
            if (v != null) {
                return block instanceof BlockSlab && block.isOpaqueCube() ? NONE : v.borrow();
            }
        }
        return NONE;
    }

    private static void load() {
        if (tables != null) {
            return;
        }
        tables = new HashMap<>();
        try (InputStream in = DebugStates.class.getResourceAsStream("/assets/futureold/debug_stick.json")) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, "UTF-8"))
                .getAsJsonObject();
            JsonArray layouts = root.getAsJsonArray("layouts");
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("blocks")
                .entrySet()) {
                JsonArray b = e.getValue()
                    .getAsJsonArray();
                tables.put(
                    e.getKey(),
                    table(
                        layouts.get(
                            b.get(0)
                                .getAsInt())
                            .getAsJsonObject(),
                        b.get(1)
                            .getAsJsonArray()));
            }
        } catch (Exception e) {
            FutureOld.LOGGER.error("debug_stick.json", e);
        }
        // Vanilla block classes with properties, for other mods' blocks of those classes
        for (Object o : Block.blockRegistry) {
            Block b = (Block) o;
            Object name = Block.blockRegistry.getNameForObject(b);
            Table t = name == null || !name.toString()
                .startsWith("minecraft:") ? null : tables.get(name.toString());
            if (t != null && t.hasProperties() && !BY_CLASS.containsKey(b.getClass())) {
                BY_CLASS.put(b.getClass(), t);
            }
        }
        abstractClass(BlockLog.class, "minecraft:log");
        abstractClass(BlockRotatedPillar.class, "minecraft:log");
        abstractClass(BlockLeaves.class, "minecraft:leaves");
        abstractClass(BlockSlab.class, "minecraft:stone_slab");
        abstractClass(BlockButton.class, "minecraft:stone_button");
    }

    /** An abstract vanilla class with the vanilla block other mods' subclasses read. */
    private static void abstractClass(Class<?> c, String block) {
        Table t = tables.get(block);
        if (!BY_CLASS.containsKey(c) && t != null) {
            BY_CLASS.put(c, t);
        }
    }

    /** Builds a block's state table from its layout and slot names. */
    private static Table table(JsonObject layout, JsonArray names) {
        Table t = new Table(false);
        JsonArray slots = layout.getAsJsonArray("slots");
        for (int i = 0; i < slots.size(); i++) {
            String name = names.get(i)
                .getAsString();
            List<String> props = new ArrayList<>();
            Map<String, List<String>> values = new HashMap<>();
            for (JsonElement p : slots.get(i)
                .getAsJsonArray()) {
                JsonArray pa = p.getAsJsonArray();
                List<String> vals = new ArrayList<>();
                for (JsonElement v : pa.get(1)
                    .getAsJsonArray()) {
                    vals.add(v.getAsString());
                }
                props.add(
                    pa.get(0)
                        .getAsString());
                values.put(
                    pa.get(0)
                        .getAsString(),
                    vals);
            }
            t.props.put(name, props);
            t.values.put(name, values);
            t.byName.put(name, new ArrayList<>());
        }
        for (JsonElement r : layout.getAsJsonArray("rows")) {
            JsonArray a = r.getAsJsonArray();
            int meta = a.get(0)
                .getAsInt();
            String name = names.get(
                a.get(1)
                    .getAsInt())
                .getAsString();
            List<String> props = t.props.get(name);
            Map<String, String> state = new HashMap<>();
            for (int k = 0; k < props.size(); k++) {
                String prop = props.get(k);
                state.put(
                    prop,
                    t.values.get(name)
                        .get(prop)
                        .get(
                            a.get(2 + k)
                                .getAsInt()));
            }
            State s = new State(meta, name, state);
            t.byMeta[meta] = s;
            t.byName.get(name)
                .add(s);
        }
        return t;
    }
}
