package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.StatCollector;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.entity.PotionEffects26;
import com.google.gson.Gson;

/** 26.3 potions that 1.7.10 potion bits cannot hold, stored as custom effects and brewed by 26.3 recipes. */
public final class ModPotions {

    /** potions.json. */
    public static final class Data {

        public Map<String, List<Effect>> custom = Collections.emptyMap();
        public Map<String, Integer> damage = Collections.emptyMap();
        /** 26.3's durations of the potions 1.7.10's bits hold, by their damage (drinkable). */
        public Map<String, Integer> durations = Collections.emptyMap();
        public List<Brew> brewing = Collections.emptyList();
        /** 26.3's Potions in their registry order (those the mod has). */
        public List<String> order = Collections.emptyList();
    }

    public static final class Effect {

        public String effect;
        public int duration;
        public int amplifier;
    }

    /** A brewing recipe: its container and potion in, its reagent, its container and potion out. */
    public static final class Brew {

        public String input;
        public String input_potion;
        public String reagent;
        public String output;
        public String output_potion;
    }

    private static final String TAG = "Potion";
    private static Data data;

    private ModPotions() {}

    public static Data data() {
        if (data == null) {
            try (InputStream in = ModPotions.class.getResourceAsStream("/assets/futureold/potions.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("potions.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** Sets 26.3 effect durations for potions held in 1.7.10 bits, splash included. */
    public static void durations(int damage, List<PotionEffect> effects) {
        if (effects == null || effects.size() != 1) {
            return;
        }
        boolean splash = (damage & 16384) != 0;
        Integer ticks = data().durations.get(String.valueOf(splash ? damage & ~16384 | 8192 : damage));
        PotionEffect e = effects.get(0);
        if (ticks == null || Potion.potionTypes[e.getPotionID()].isInstant()) {
            return;
        }
        PotionEffect made = new PotionEffect(e.getPotionID(), ticks, e.getAmplifier(), e.getIsAmbient());
        made.setSplashPotion(splash);
        effects.set(0, made);
    }

    /** 26.3's effect by name of these potions (1.7.10's or the mod's), or null. */
    static Potion effect(String name) {
        switch (name) {
            case "slowness":
                return Potion.moveSlowdown;
            case "resistance":
                return Potion.resistance;
            default:
                return PotionEffects26.byName(name);
        }
    }

    /** The container of a potion stack: potion, splash_potion, lingering_potion, tipped_arrow, or null. */
    public static String container(ItemStack s) {
        if (s == null) {
            return null;
        }
        if (s.getItem() instanceof ItemLingeringPotion) {
            return "lingering_potion";
        }
        if (s.getItem() instanceof ItemTippedArrow) {
            return "tipped_arrow";
        }
        if (s.getItem() == Items.potionitem) {
            return ItemPotion.isSplash(s.getItemDamage()) ? "splash_potion" : "potion";
        }
        return null;
    }

    /** The custom potion (26.3's id without its namespace) of a stack, or null. */
    public static String customPotion(ItemStack s) {
        if (s == null || !s.hasTagCompound() || !s.getTagCompound()
            .hasKey(TAG, 8)) {
            return null;
        }
        String id = s.getTagCompound()
            .getString(TAG);
        id = id.substring(id.indexOf(':') + 1);
        return data().custom.containsKey(id) ? id : null;
    }

    /** The potion of a stack by 26.3's id: its custom potion, or the potion of its damage (null for none known). */
    public static String potionOf(ItemStack s) {
        String custom = customPotion(s);
        if (custom != null) {
            return custom;
        }
        if (s == null) {
            return null;
        }
        int d = s.getItemDamage();
        boolean splashKind = !"potion".equals(container(s));
        for (Map.Entry<String, Integer> e : data().damage.entrySet()) {
            int v = e.getValue();
            if (splashKind ? (v & ~8192 | 16384) == d : v == d) {
                return e.getKey();
            }
        }
        return null;
    }

    /** A stack of a container (potion, splash_potion, lingering_potion, tipped_arrow) of a potion by id, or null. */
    public static ItemStack make(String container, String potion, int count) {
        List<Effect> custom = data().custom.get(potion);
        Integer damage = data().damage.get(potion);
        if (custom == null && damage == null) {
            return null;
        }
        // the splash kinds (splash, lingering, tipped) are of a splash potion's damage, 16384 for 8192
        boolean splashKind = !"potion".equals(container);
        int d;
        if (custom != null) {
            d = splashKind ? 16384 : 8192;
        } else {
            d = splashKind ? damage & ~8192 | 16384 : damage;
        }
        ItemStack s;
        switch (container) {
            case "lingering_potion":
                s = ModItems.stack("lingering_potion", count);
                break;
            case "tipped_arrow":
                s = ModItems.stack("tipped_arrow", count);
                break;
            default:
                s = new ItemStack(Items.potionitem, count, 0);
                break;
        }
        if (s == null) {
            return null;
        }
        s.setItemDamage(d);
        if (custom != null) {
            NBTTagList list = new NBTTagList();
            for (Effect e : custom) {
                Potion p = effect(e.effect);
                if (p != null) {
                    list.appendTag(new PotionEffect(p.id, e.duration, e.amplifier).writeCustomPotionEffectToNBT(
                        new NBTTagCompound()));
                }
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString(TAG, "minecraft:" + potion);
            tag.setTag("CustomPotionEffects", list);
            s.setTagCompound(tag);
        }
        return s;
    }

    /** A stack of the container of each potion in 26.3's order (the creative tab's). */
    public static void addAll(String container, List<ItemStack> out) {
        for (String p : data().order) {
            ItemStack s = make(container, p, 1);
            if (s != null) {
                out.add(s);
            }
        }
    }

    /** The stack of another container of the same potion (a trade's or gift's result), or the stack itself. */
    public static ItemStack withPotion(ItemStack like, String potion) {
        String c = container(like);
        ItemStack s = c == null ? null : make(c, potion, like.stackSize);
        return s == null ? like : s;
    }

    /** The name of a custom potion's stack (26.3's item.minecraft.<container>.effect.<potion>), or null. */
    public static String customName(ItemStack s) {
        String p = customPotion(s);
        String c = container(s);
        if (p == null || c == null) {
            return null;
        }
        String base = PotionEffects26.basePotion(p);
        String key = FutureOld.MOD_ID + "." + c + ".effect." + base;
        return StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key)
            .trim() : null;
    }

    /** The effects of a custom potion's stack (its custom effects), or null. */
    @SuppressWarnings("unchecked")
    public static List<PotionEffect> customEffects(ItemStack s) {
        if (customPotion(s) == null) {
            return null;
        }
        List<PotionEffect> out = new ArrayList<>();
        NBTTagList list = s.getTagCompound()
            .getTagList("CustomPotionEffects", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            PotionEffect e = PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
            if (e != null) {
                out.add(e);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ brewing

    /** A recipe of these for a potion stack and reagent, or null. */
    public static Brew recipe(ItemStack potion, ItemStack reagent) {
        if (potion == null || reagent == null) {
            return null;
        }
        String c = container(potion);
        String p = potionOf(potion);
        if (c == null || p == null) {
            return null;
        }
        for (Brew b : data().brewing) {
            if (b.input.equals(c) && b.input_potion.equals(p)
                && Refs.matchesAny(Collections.singletonList(b.reagent), reagent)) {
                return b;
            }
        }
        return null;
    }

    /** A reagent of these recipes (the brewing stand takes it). */
    public static boolean isReagent(ItemStack reagent) {
        if (reagent == null) {
            return false;
        }
        for (Brew b : data().brewing) {
            if (Refs.matchesAny(Collections.singletonList(b.reagent), reagent)) {
                return true;
            }
        }
        return false;
    }

    /** The result of a recipe for a stack. */
    public static ItemStack brew(Brew b, ItemStack potion) {
        ItemStack s = make(b.output, b.output_potion, potion.stackSize);
        return s == null ? potion : s;
    }
}
