package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.ItemStack;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.google.gson.Gson;

/** Archaeology data: suspicious block loot tables, sherd patterns, pot ingredients and what shatters a pot. */
public final class Archaeology {

    public static final class Data {

        /** Loot table -> its entries; an entry whose item the mod lacks keeps its weight and gives nothing. */
        public Map<String, List<Entry>> loot = Collections.emptyMap();
        /** A sherd's reference -> its pattern (entity/decorated_pot/<pattern>_pottery_pattern). */
        public Map<String, String> patterns = Collections.emptyMap();
        /** decorated_pot_ingredients: the brick and the sherds. */
        public List<String> pot_ingredients = Collections.emptyList();
        /** breaks_decorated_pots: the tools that shatter a pot. */
        public List<String> breaks_pots = Collections.emptyList();
        public String brick;
        public String pot;
    }

    public static final class Entry {

        public String item;
        public int weight = 1;
    }

    private static Data data;

    private Archaeology() {}

    public static Data data() {
        if (data == null) {
            try (InputStream in = Archaeology.class.getResourceAsStream("/assets/futureold/archaeology.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("archaeology.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** Rolls one item from an archaeology table, or null for an unknown table or a missing item. */
    public static ItemStack roll(String table, Random random) {
        List<Entry> entries = data().loot.get(table);
        if (entries == null || entries.isEmpty()) {
            if (table != null) {
                FutureOld.LOGGER.warn("No archaeology loot table {}", table);
            }
            return null;
        }
        int total = 0;
        for (Entry e : entries) {
            total += e.weight;
        }
        int pick = random.nextInt(total);
        for (Entry e : entries) {
            pick -= e.weight;
            if (pick < 0) {
                return e.item == null ? null : Refs.stack(e.item, 1);
            }
        }
        return null;
    }

    /** The pottery pattern a sherd gives (PROVIDES_POTTERY_PATTERN), or null for any other item. */
    public static String pattern(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        for (Map.Entry<String, String> e : data().patterns.entrySet()) {
            if (Refs.matchesAny(Collections.singletonList(e.getKey()), stack)) {
                return e.getValue();
            }
        }
        return null;
    }

    /** decorated_pot_ingredients. */
    public static boolean isPotIngredient(ItemStack stack) {
        return stack != null && Refs.matchesAny(data().pot_ingredients, stack);
    }

    /** breaks_decorated_pots (tools: worn ones too, whatever their damage). */
    public static boolean breaksPots(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        for (String ref : data().breaks_pots) {
            ItemStack s = Refs.stack(ref, 1);
            if (s != null && s.getItem() == stack.getItem()) {
                return true;
            }
        }
        return false;
    }

    public static ItemStack brick() {
        return Refs.stack(data().brick, 1);
    }
}
