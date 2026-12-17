package com.futureold;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.Potion;

import com.futureold.mixins.early.AccessorPotion;
import com.futureold.network.SignNet;
import com.futureold.worldgen.platform.LegacyBiome;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

/**
 * The numbers of the mod's effects and enchantments. 1.7.10 saves both by number (blocks and items by name: FML keeps
 * those), so a number taken once is kept in config/futureold.cfg (potion_ids, enchantment_ids), whatever mods come or go:
 * the first launch takes the first free ones, in the order and from the numbers the mod always did, so the worlds of
 * older versions keep theirs.
 * <ul>
 * <li>An effect whose number another mod took moves to a free one (effects pass; at the end of loading too: 1.7.10 lets
 * a later effect overwrite an earlier one without a word).</li>
 * <li>An enchantment does not: items keep it for good, and the number would name the other mod's. The game stops and
 * says what to change, as with a biome's (LegacyBiome).</li>
 * <li>A client whose numbers are not its server's is told so and let go ({@link Events}).</li>
 * </ul>
 */
public final class FixedIds {

    private static final String POTIONS = "potion_ids";
    private static final String ENCHANTMENTS = "enchantment_ids";
    /** An effect's number is saved and sent as a signed byte. */
    public static final int MAX_POTION = 127;
    private static final int FIRST_POTION = 26;
    private static final int FIRST_ENCHANTMENT = 90;

    private static final Map<String, Integer> POTION_IDS = new LinkedHashMap<>();
    private static final Map<String, Integer> ENCHANTMENT_IDS = new LinkedHashMap<>();
    /** The mod's effects by name, as they were made. */
    private static final Map<String, Potion> MADE = new HashMap<>();

    private FixedIds() {}

    /** The number of the mod's effect about to be made, or -1 when none is free. */
    public static int potion(String name) {
        return potion(name, -1, FIRST_POTION);
    }

    /** The same of one that wants a number, or the first free one from another. */
    public static int potion(String name, int wanted, int from) {
        int id = ModConfig.fixedId(POTIONS, name);
        if (id >= 0) {
            if (freePotion(id)) {
                POTION_IDS.put(name, id);
                return id;
            }
            FutureOld.LOGGER.warn("Potion id {} of {} is {}: it takes another", id, name, takenPotion(id));
        }
        Set<Integer> kept = ModConfig.fixedIds(POTIONS);
        id = wanted >= 0 && freePotion(wanted) && !kept.contains(wanted) ? wanted : nextPotion(from, kept);
        if (id < 0) {
            FutureOld.LOGGER.error("No free potion id for {}: the effect will not be in the game", name);
            return -1;
        }
        ModConfig.setFixedId(POTIONS, name, id, "Potion id of " + name + ", 0 to " + MAX_POTION + ". The same on the client and the server.");
        POTION_IDS.put(name, id);
        return id;
    }

    /** The effect made with {@link #potion}'s number. */
    public static <T extends Potion> T made(String name, T potion) {
        MADE.put(name, potion);
        return potion;
    }

    /** The number of the mod's enchantment about to be made, or -1 when none is free. */
    public static int enchantment(String name) {
        Enchantment[] list = Enchantment.enchantmentsList;
        Set<Integer> kept = ModConfig.fixedIds(ENCHANTMENTS);
        int free = -1;
        for (int i = FIRST_ENCHANTMENT; free < 0 && i < list.length; i++) {
            if (list[i] == null && !kept.contains(i)) {
                free = i;
            }
        }
        int id = ModConfig.fixedId(ENCHANTMENTS, name);
        if (id >= 0) {
            if (id >= list.length || list[id] != null) {
                throw new IllegalStateException(
                    "Enchantment id " + id
                        + " of "
                        + name
                        + " is "
                        + (id >= list.length ? "out of range"
                            : "taken by " + list[id].getName() + " (" + list[id].getClass()
                                .getName() + ")")
                        + ": change the other mod's, or set a free one ("
                        + free
                        + ") as I:"
                        + name
                        + " in config/futureold.cfg, section "
                        + ENCHANTMENTS
                        + " (items enchanted with the old id will not follow)");
            }
        } else {
            id = free;
            if (id < 0) {
                FutureOld.LOGGER.error("No free enchantment id for {}: it will not be in the game", name);
                return -1;
            }
            ModConfig.setFixedId(ENCHANTMENTS, name, id, "Enchantment id of " + name + ". Saved on items: not to change for a world made. The same on the client and the server.");
        }
        ENCHANTMENT_IDS.put(name, id);
        return id;
    }

    private static boolean freePotion(int id) {
        return id > 0 && id <= MAX_POTION && id < Potion.potionTypes.length && Potion.potionTypes[id] == null;
    }

    private static String takenPotion(int id) {
        if (id <= 0 || id > MAX_POTION || id >= Potion.potionTypes.length) {
            return "out of range";
        }
        Potion p = Potion.potionTypes[id];
        return "taken by " + p.getName() + " (" + p.getClass()
            .getName() + ")";
    }

    private static int nextPotion(int from, Set<Integer> kept) {
        for (int i = from; i <= MAX_POTION; i++) {
            if (freePotion(i) && !kept.contains(i)) {
                return i;
            }
        }
        return -1;
    }

    /** All mods are loaded: an effect another mod's was put over takes a free number. */
    public static void loaded() {
        for (Map.Entry<String, Potion> e : MADE.entrySet()) {
            Potion p = e.getValue();
            if (Potion.potionTypes[p.id] == p) {
                continue;
            }
            int id = nextPotion(FIRST_POTION, ModConfig.fixedIds(POTIONS));
            if (id < 0) {
                FutureOld.LOGGER.error("Potion id {} of {} is {}, and none is free", p.id, e.getKey(), takenPotion(p.id));
                continue;
            }
            FutureOld.LOGGER.warn("Potion id {} of {} is {}: moved to {}", p.id, e.getKey(), takenPotion(p.id), id);
            ((AccessorPotion) p).futureold$setId(id);
            Potion.potionTypes[id] = p;
            POTION_IDS.put(e.getKey(), id);
            ModConfig.setFixedId(POTIONS, e.getKey(), id, null);
        }
        ModConfig.saveIfChanged();
    }

    /** Every number of the mod that a world or the network holds: "potion darkness" -> 26. */
    public static Map<String, Integer> all() {
        Map<String, Integer> out = new TreeMap<>();
        for (Map.Entry<String, Integer> e : POTION_IDS.entrySet()) {
            out.put("potion " + e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : ENCHANTMENT_IDS.entrySet()) {
            out.put("enchantment " + e.getKey(), e.getValue());
        }
        for (LegacyBiome b : LegacyBiome.all()) {
            out.put("biome " + b.name26, b.biomeID);
        }
        return out;
    }

    /** What of a server's numbers is another here: "potion darkness: 27 (here 26)", a line each; empty for none. */
    public static String differences(Map<String, Integer> server) {
        Map<String, Integer> here = all();
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> e : server.entrySet()) {
            Integer own = here.get(e.getKey());
            if (!e.getValue()
                .equals(own)) {
                out.append('\n')
                    .append(e.getKey())
                    .append(": ")
                    .append(e.getValue())
                    .append(" (here ")
                    .append(own == null ? "none" : own)
                    .append(')');
            }
        }
        return out.toString();
    }

    /** A player joins: the client checks its numbers by the server's. */
    public static final class Events {

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.player instanceof EntityPlayerMP) {
                SignNet.sendIds((EntityPlayerMP) event.player);
            }
        }
    }
}
