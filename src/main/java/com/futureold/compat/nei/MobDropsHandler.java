package com.futureold.compat.nei;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.FloatBuffer;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityGhast;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.EntityCamel;
import com.futureold.entity.EntityFrog;
import com.futureold.entity.EntityHappyGhast;
import com.futureold.entity.EntityLlama;
import com.futureold.entity.EntityModNautilus;
import com.futureold.entity.Preview;
import com.futureold.item.ItemLingeringPotion;
import com.futureold.item.ItemModRecord;
import com.futureold.item.ItemModSpawnEgg;
import com.futureold.item.ModItems;
import com.google.gson.Gson;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import cpw.mods.fml.relauncher.ReflectionHelper;

/** NEI page per mob: model, spawn egg, drops with counts and chances, special drops. */
public class MobDropsHandler extends TemplateRecipeHandler {

    static final String ID = "futureold.mob_drops";
    static final int HEIGHT = 154;
    /** The deaths a vanilla mob's drops are worked out from, its rare drops, its experience from. */
    private static final int DEATHS = 2000, RARE_DEATHS = 1000, XP_DEATHS = 200;
    /** The mob's box; the drops' area; the special drops' row. */
    private static final int BOX_X = 1, BOX_Y = 11, BOX_W = 62, BOX_H = 111, DROPS_X = 68, ROWS = 6,
        SPECIAL_Y = BOX_Y + BOX_H + 13, SPECIALS = 9;

    // ------------------------------------------------------------------ the data

    /** One drop of mob_loot.json. */
    static final class LootDrop {

        String item, cooked, vehicle, potion;
        int min = 1, max = 1;
        double chance;
        boolean looting, player;
        /** Only a raid captain's (type_specific/raider is_captain). */
        boolean captain;
        /** Only when lightning kills it (damage_source_properties is_lightning). */
        boolean lightning;
        /** The item's damages, the least and the most (set_ominous_bottle_amplifier: the bottle's level). */
        int[] damage;
    }

    static final class LootFile {

        Map<String, List<LootDrop>> mobs = Collections.emptyMap();
        Map<String, List<LootDrop>> added = Collections.emptyMap();
    }

    /** A drop as shown: one of its items (the first shown), its count and chance, its conditions. */
    static final class Drop {

        final List<ItemStack> stacks = new ArrayList<>();
        int min = 1, max = 1;
        double chance = 1;
        /** From a loot table or the code's rule (else worked out from deaths, about). */
        boolean exact = true;
        boolean player, looting, rare;
        /** Translated, the condition first. */
        final List<String> conditions = new ArrayList<>();

        Drop(ItemStack... stacks) {
            for (ItemStack s : stacks) {
                if (s != null) {
                    this.stacks.add(s);
                }
            }
        }

        Drop when(String key, Object... args) {
            this.conditions.add(StatCollector.translateToLocalFormatted("futureold.nei." + key, args));
            return this;
        }
    }

    /** A mob: its 1.7.10 entity name and its shown name, one of it, its egg, experience and drops. */
    static final class Mob {

        String name, title, xp;
        EntityLiving entity;
        ItemStack egg;
        final List<Drop> drops = new ArrayList<>(), special = new ArrayList<>();

        void special(Drop d) {
            if (!d.stacks.isEmpty()) {
                this.special.add(d);
            }
        }
    }

    private static List<Mob> mobs;

    private static LootFile loot() {
        try (InputStream in = MobDropsHandler.class.getResourceAsStream("/assets/futureold/mob_loot.json")) {
            return new Gson().fromJson(new InputStreamReader(in, "UTF-8"), LootFile.class);
        } catch (Exception e) {
            FutureOld.LOGGER.error("mob_loot.json", e);
            return new LootFile();
        }
    }

    /** Every mob, sorted by name; worked out once there is a world (none before). */
    private static synchronized List<Mob> mobs() {
        if (mobs != null) {
            return mobs;
        }
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null) {
            return Collections.emptyList();
        }
        LootFile loot = loot();
        List<Mob> list = new ArrayList<>();
        for (Object o : EntityList.classToStringMapping.entrySet()) {
            Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
            Class<?> c = (Class<?>) e.getKey();
            String name = (String) e.getValue();
            boolean ours = loot.mobs.containsKey(name) || name.startsWith(FutureOld.MOD_ID + ".");
            if (!EntityLiving.class.isAssignableFrom(c) || Modifier.isAbstract(c.getModifiers())
                || !ours && !c.getName()
                    .startsWith("net.minecraft.")) {
                continue;
            }
            EntityLiving entity = create(name, world);
            if (entity == null) {
                continue;
            }
            list.add(mob(name, entity, mobName(name), ours, loot));
            // 1.7.10's kinds of one entity that are mobs of their own (their drops, their eggs)
            if (entity instanceof EntitySkeleton) {
                EntitySkeleton wither = (EntitySkeleton) create(name, world);
                wither.setSkeletonType(1);
                list.add(mob(name, wither, kindName("wither_skeleton"), ours, loot));
            } else if (entity instanceof net.minecraft.entity.passive.EntityChicken) {
                // 26.3's variants (entity/Chickens): the warm and the cold one, their looks and eggs
                String[] kinds = { "warm_chicken", "cold_chicken" };
                for (int v = 1; v <= kinds.length; v++) {
                    net.minecraft.entity.passive.EntityChicken chicken = (net.minecraft.entity.passive.EntityChicken) create(
                        name,
                        world);
                    com.futureold.entity.Chickens.setVariant(chicken, v);
                    list.add(mob(name, chicken, kindName(kinds[v - 1]), ours, loot));
                }
            } else if (entity instanceof EntityPig) {
                // 26.3's variants (entity/Pigs): the warm and the cold one, their looks
                String[] kinds = { "warm_pig", "cold_pig" };
                for (int v = 1; v <= kinds.length; v++) {
                    EntityPig pig = (EntityPig) create(name, world);
                    com.futureold.entity.Pigs.setVariant(pig, v);
                    list.add(mob(name, pig, kindName(kinds[v - 1]), ours, loot));
                }
            } else if (entity instanceof net.minecraft.entity.passive.EntityMooshroom) {
                // 26.3's brown mooshroom (entity/Mooshrooms), its look
                net.minecraft.entity.passive.EntityMooshroom brown = (net.minecraft.entity.passive.EntityMooshroom) create(
                    name,
                    world);
                com.futureold.entity.Mooshrooms.setVariant(brown, com.futureold.entity.Mooshrooms.BROWN);
                list.add(mob(name, brown, kindName("brown_mooshroom"), ours, loot));
            } else if (entity instanceof net.minecraft.entity.passive.EntityCow) {
                // 26.3's variants (entity/Cows): the warm and the cold one, their looks
                String[] kinds = { "warm_cow", "cold_cow" };
                for (int v = 1; v <= kinds.length; v++) {
                    net.minecraft.entity.passive.EntityCow cow = (net.minecraft.entity.passive.EntityCow) create(
                        name,
                        world);
                    com.futureold.entity.Cows.setVariant(cow, v);
                    list.add(mob(name, cow, kindName(kinds[v - 1]), ours, loot));
                }
            } else if (entity instanceof EntityHorse) {
                String[] kinds = { "donkey", "mule", "zombie_horse", "skeleton_horse" };
                for (int t = 1; t <= kinds.length; t++) {
                    EntityHorse horse = (EntityHorse) create(name, world);
                    horse.setHorseType(t);
                    list.add(mob(name, horse, kindName(kinds[t - 1]), ours, loot));
                }
            }
        }
        list.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        mobs = list;
        return mobs;
    }

    private static EntityLiving create(String name, World world) {
        try {
            return (EntityLiving) EntityList.createEntityByName(name, world);
        } catch (Throwable t) {
            return null;
        }
    }

    /** One mob with its drops: the mod's from mob_loot.json, vanilla's worked out with what the mod adds. */
    private static Mob mob(String name, EntityLiving entity, String title, boolean ours, LootFile loot) {
        Mob m = new Mob();
        m.name = name;
        m.title = title;
        m.entity = entity;
        m.egg = egg(entity);
        if (ours) {
            for (LootDrop d : loot.mobs.getOrDefault(name, Collections.<LootDrop>emptyList())) {
                add(m, d);
            }
        } else {
            simulate(m);
            for (LootDrop d : loot.added.getOrDefault(name, Collections.<LootDrop>emptyList())) {
                add(m, d);
            }
        }
        specials(m);
        m.xp = experience(entity);
        return m;
    }

    private static String kindName(String kind) {
        return StatCollector.translateToLocal("futureold.nei.mob." + kind);
    }

    private static ItemStack egg(EntityLiving e) {
        ItemStack egg = ItemModSpawnEgg.forEntity(e);
        int id = EntityList.getEntityID(e);
        if (egg == null && EntityList.entityEggs.containsKey(id)) {
            egg = new ItemStack(Items.spawn_egg, 1, id);
        }
        return egg;
    }

    /** A name inside a sentence: its first letter small. */
    private static String lower(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toLowerCase() + s.substring(1);
    }

    private static String mobName(String name) {
        return StatCollector.translateToLocal("entity." + name + ".name");
    }

    // ------------------------------------------------------------------ the mod's mobs: their loot tables

    /** The splash potion damage of a 26.3 potion (the tipped arrow's), or -1. */
    @SuppressWarnings("unchecked")
    private static int splashDamage(String potion) {
        List<ItemStack> potions = new ArrayList<>();
        Items.potionitem.getSubItems(Items.potionitem, null, potions);
        for (ItemStack s : potions) {
            int d = s.getItemDamage();
            List<PotionEffect> effects = Items.potionitem.getEffects(d);
            if (ItemPotion.isSplash(d) && effects != null
                && !effects.isEmpty()
                && potion.equals(ItemLingeringPotion.potionName(effects.get(0).getPotionID()))) {
                return d;
            }
        }
        return -1;
    }

    /** A loot table's drop; one only when riding is special; what it is when the mob burns is another, special. */
    private static void add(Mob m, LootDrop l) {
        ItemStack s = Refs.stack(l.item, 1);
        if (s == null) {
            return;
        }
        if (l.potion != null && splashDamage(l.potion) >= 0) {
            s.setItemDamage(splashDamage(l.potion));
        }
        Drop d = tableDrop(l, s);
        if (l.damage != null) {
            s.setItemDamage(l.damage[0]);
            for (int i = l.damage[0] + 1; i <= l.damage[1]; i++) {
                ItemStack other = s.copy();
                other.setItemDamage(i);
                d.stacks.add(other);
            }
            d.when("one_of", d.stacks.size());
        }
        if (l.captain) {
            d.when("captain");
            m.special(d);
        } else if (l.lightning) {
            d.when("lightning");
            m.special(d);
        } else if (l.vehicle != null) {
            String key = "entity." + FutureOld.MOD_ID + "." + l.vehicle + ".name";
            d.when("vehicle", StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : l.vehicle);
            m.special(d);
        } else {
            m.drops.add(d);
        }
        ItemStack cooked = l.cooked == null ? null : Refs.stack(l.cooked, 1);
        if (cooked != null) {
            Drop c = tableDrop(l, cooked);
            c.conditions.addAll(d.conditions);
            m.special(c.when("on_fire_weapon"));
        }
    }

    private static Drop tableDrop(LootDrop l, ItemStack s) {
        Drop d = new Drop(s);
        d.min = l.min;
        d.max = l.max;
        d.chance = l.chance;
        d.player = l.player;
        d.looting = l.looting;
        return d;
    }

    // ------------------------------------------------------------------ vanilla's mobs: their code

    private static final Method DROP_FEW = ReflectionHelper.findMethod(
        EntityLivingBase.class,
        null,
        new String[] { "dropFewItems", "func_70628_a" },
        boolean.class,
        int.class);
    private static final Method DROP_RARE = ReflectionHelper
        .findMethod(EntityLivingBase.class, null, new String[] { "dropRareDrop", "func_70600_l" }, int.class);
    private static final Method EXPERIENCE = ReflectionHelper.findMethod(
        EntityLivingBase.class,
        null,
        new String[] { "getExperiencePoints", "func_70693_a" },
        EntityPlayer.class);

    /** How often an item dropped (deaths with some of it) and how many of it at least and at most then. */
    private static final class Tally {

        final ItemStack stack;
        int deaths, min = Integer.MAX_VALUE, max;

        Tally(ItemStack stack) {
            this.stack = stack;
        }
    }

    /** Dies {@code n} times (the drops kept in capturedDrops, as onDeath does) and tallies what drops. */
    private static Map<String, Tally> die(EntityLiving e, int n, boolean player, boolean rare) throws Exception {
        Map<String, Tally> tallies = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            e.capturedDrops.clear();
            if (rare) {
                DROP_RARE.invoke(e, 0);
            } else {
                DROP_FEW.invoke(e, player, 0);
            }
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (EntityItem item : e.capturedDrops) {
                ItemStack s = item.getEntityItem();
                if (s == null || s.getItem() == null) {
                    continue;
                }
                String key = Item.getIdFromItem(s.getItem()) + "@" + s.getItemDamage();
                counts.merge(key, s.stackSize, Integer::sum);
                if (!tallies.containsKey(key)) {
                    ItemStack one = s.copy();
                    one.stackSize = 1;
                    tallies.put(key, new Tally(one));
                }
            }
            for (Map.Entry<String, Integer> c : counts.entrySet()) {
                Tally t = tallies.get(c.getKey());
                t.deaths++;
                t.min = Math.min(t.min, c.getValue());
                t.max = Math.max(t.max, c.getValue());
            }
        }
        e.capturedDrops.clear();
        return tallies;
    }

    private static void simulate(Mob m) {
        EntityLiving e = m.entity;
        boolean capture = e.captureDrops;
        e.captureDrops = true;
        try {
            Map<String, Tally> byPlayer = die(e, DEATHS, true, false);
            Set<String> withoutPlayer = new HashSet<>(die(e, DEATHS, false, false).keySet());
            for (Map.Entry<String, Tally> t : byPlayer.entrySet()) {
                m.drops.add(tallied(t.getValue(), (double) t.getValue().deaths / DEATHS, !withoutPlayer.contains(t.getKey())));
            }
            // onDeath: a rare drop at 5 in 200 deaths by a player (no Looting)
            for (Tally t : die(e, RARE_DEATHS, true, true).values()) {
                Drop d = tallied(t, 5.0 / 200 * t.deaths / RARE_DEATHS, true);
                d.rare = true;
                m.drops.add(d);
            }
            // what drops only when it burns (1.7.10's cooked meat)
            if (!e.isImmuneToFire()) {
                e.setFire(100);
                for (Map.Entry<String, Tally> t : die(e, DEATHS, true, false).entrySet()) {
                    if (!byPlayer.containsKey(t.getKey())) {
                        m.special(tallied(t.getValue(), (double) t.getValue().deaths / DEATHS, false).when("on_fire"));
                    }
                }
                e.extinguish();
            }
        } catch (Throwable t) {
            FutureOld.LOGGER.warn("NEI: can't work out the drops of {}", m.name, t);
        } finally {
            e.captureDrops = capture;
            e.capturedDrops.clear();
        }
    }

    private static Drop tallied(Tally t, double chance, boolean player) {
        Drop d = new Drop(t.stack);
        d.min = t.min;
        d.max = t.max;
        d.chance = chance;
        d.exact = false;
        d.player = player;
        return d;
    }

    /** Experience range for a player's kill. */
    private static String experience(EntityLiving e) {
        if (e instanceof EntityDragon) {
            return StatCollector.translateToLocalFormatted("futureold.nei.xp_dragon", 12000, 500);
        }
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        int min = Integer.MAX_VALUE, max = 0;
        try {
            for (int i = 0; i < XP_DEATHS; i++) {
                int xp = (Integer) EXPERIENCE.invoke(e, player);
                min = Math.min(min, xp);
                max = Math.max(max, xp);
            }
        } catch (Throwable t) {
            return null;
        }
        return min == max ? String.valueOf(min) : min + "-" + max;
    }

    // ------------------------------------------------------------------ special drops

    private static ItemStack mod(String id) {
        return ModItems.stack(id, 1);
    }

    /** Items of the mod by ids, those the game has. */
    private static ItemStack[] mods(String... ids) {
        List<ItemStack> out = new ArrayList<>();
        for (String id : ids) {
            ItemStack s = mod(id);
            if (s != null) {
                out.add(s);
            }
        }
        return out.toArray(new ItemStack[0]);
    }

    /** One of several items. */
    private static Drop oneOf(ItemStack... stacks) {
        Drop d = new Drop(stacks);
        return d.stacks.size() > 1 ? d.when("one_of", d.stacks.size()) : d;
    }

    /** Special drops that come from death code, events or equipment, with their conditions. */
    private static void specials(Mob m) {
        EntityLiving e = m.entity;
        // a charged creeper's kill (entity/ChargedCreeperHeads): its head
        ItemStack chargedHead = com.futureold.entity.ChargedCreeperHeads.head(e);
        if (chargedHead != null) {
            m.special(new Drop(chargedHead).when("charged_creeper"));
        }
        if (e instanceof EntityDragon) {
            m.special(new Drop(new ItemStack(Blocks.dragon_egg)).when("dragon_egg"));
        }
        if (e instanceof EntityCreeper) {
            List<ItemStack> discs = new ArrayList<>();
            for (int id = Item.getIdFromItem(Items.record_13); id <= Item.getIdFromItem(Items.record_wait); id++) {
                discs.add(new ItemStack(Item.getItemById(id)));
            }
            // the skeletons tag: 1.7.10's skeleton and the mod's
            StringBuilder others = new StringBuilder();
            for (String k : new String[] { "parched", "stray", "bogged" }) {
                others.append(others.length() == 0 ? "" : ", ")
                    .append(lower(mobName(FutureOld.MOD_ID + "." + k)));
            }
            m.special(oneOf(discs.toArray(new ItemStack[0])).when("skeleton_kill", others.toString()));
        }
        if (e instanceof EntityGhast) {
            Drop d = new Drop(ItemModRecord.disc("tears")).when("own_fireball");
            d.player = true;
            m.special(d);
        }
        if (e instanceof EntityZombie) {
            Drop d = new Drop(ItemModRecord.disc("lava_chicken")).when("chicken_jockey");
            d.player = true;
            m.special(d);
        }
        if (e instanceof EntityMagmaCube) {
            List<ItemStack> lights = new ArrayList<>();
            for (String ref : EntityFrog.data().froglights) {
                lights.add(Refs.stack(ref, 1));
            }
            m.special(oneOf(lights.toArray(new ItemStack[0])).when("frog"));
        } else if (e instanceof EntitySlime) {
            String ball = EntityFrog.data().slime_ball;
            m.special(new Drop(ball == null ? null : Refs.stack(ball, 1)).when("frog").when("smallest"));
        }
        if (e instanceof EntityPig) {
            m.special(new Drop(new ItemStack(Items.saddle)).when("saddled"));
        }
        if (e instanceof EntityHorse) {
            int type = ((EntityHorse) e).getHorseType();
            if (type <= 2) {
                m.special(new Drop(new ItemStack(Items.saddle)).when("worn"));
            }
            if (type == 0) {
                List<ItemStack> armor = new ArrayList<>(
                    Arrays.asList(
                        new ItemStack(Items.iron_horse_armor),
                        new ItemStack(Items.golden_horse_armor),
                        new ItemStack(Items.diamond_horse_armor)));
                armor.addAll(Arrays.asList(mods("copper_horse_armor", "netherite_horse_armor", "leather_horse_armor")));
                m.special(oneOf(armor.toArray(new ItemStack[0])).when("worn"));
            } else if (type <= 2) {
                m.special(new Drop(new ItemStack(Blocks.chest)).when("chested"));
            }
        }
        if (e instanceof EntityWolf) {
            m.special(new Drop(mod("wolf_armor")).when("worn"));
        }
        if (e instanceof EntityCamel || e instanceof com.futureold.entity.EntityStrider) {
            m.special(new Drop(new ItemStack(Items.saddle)).when("worn"));
        }
        if (e instanceof EntityModNautilus) {
            m.special(new Drop(new ItemStack(Items.saddle)).when("worn"));
            m.special(
                oneOf(
                    mods(
                        "copper_nautilus_armor",
                        "iron_nautilus_armor",
                        "golden_nautilus_armor",
                        "diamond_nautilus_armor",
                        "netherite_nautilus_armor")).when("worn"));
        }
        if (e instanceof EntityLlama) {
            ItemStack[] carpets = new ItemStack[16];
            for (int c = 0; c < 16; c++) {
                carpets[c] = new ItemStack(Blocks.carpet, 1, c);
            }
            m.special(oneOf(carpets).when("worn"));
            m.special(new Drop(new ItemStack(Blocks.chest)).when("chested"));
        }
        if (e instanceof com.futureold.entity.EntityDrowned) {
// Held trident or fishing rod at the equipment drop chance; the shell always drops
            Drop held = oneOf(mod("trident"), new ItemStack(Items.fishing_rod)).when("held");
            held.chance = 0.085D;
            held.player = true;
            held.looting = true;
            m.special(held);
            m.special(new Drop(mod("nautilus_shell")).when("held_offhand"));
        }
        if (e instanceof com.futureold.entity.EntityFrostbite) {
// Held ice ball at the equipment drop chance
            Drop held = new Drop(mod("ice_ball")).when("held");
            held.chance = 0.085D;
            held.player = true;
            held.looting = true;
            m.special(held);
        }
        if (e instanceof com.futureold.entity.EntityPiglin) {
// Weapon and gold armor at the equipment drop chance; off hand and inventory always drop
            Drop held = oneOf(mod("crossbow"), new ItemStack(Items.golden_sword), mod("golden_spear")).when("held");
            equipmentChance(held);
            m.special(held);
            Drop worn = oneOf(
                new ItemStack(Items.golden_helmet),
                new ItemStack(Items.golden_chestplate),
                new ItemStack(Items.golden_leggings),
                new ItemStack(Items.golden_boots)).when("worn");
            equipmentChance(worn);
            m.special(worn);
            List<ItemStack> loved = new ArrayList<>();
            for (String ref : com.futureold.entity.PiglinAi.data().loved) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    loved.add(s);
                }
            }
            m.special(oneOf(loved.toArray(new ItemStack[0])).when("held_offhand"));
            loved.add(0, new ItemStack(Items.gold_nugget));
            m.special(oneOf(loved.toArray(new ItemStack[0])).when("inventory"));
        }
        if (e instanceof com.futureold.entity.EntityWanderingTrader) {
            // what it drinks (UseItemGoal: invisibility at dusk, milk at dawn), at 1.7.10's equipment drop chance
            Drop held = oneOf(new ItemStack(Items.potionitem, 1, 8206), new ItemStack(Items.milk_bucket)).when("held");
            equipmentChance(held);
            m.special(held);
        }
        if (e instanceof com.futureold.entity.EntityPiglinBrute) {
            Drop held = new Drop(new ItemStack(Items.golden_axe)).when("held");
            equipmentChance(held);
            m.special(held);
        }
        if (e instanceof com.futureold.entity.EntityPillager) {
            // finalizeSpawn's crossbow, at 1.7.10's equipment drop chance; a captain's ominous banner always (2.0)
            Drop held = new Drop(mod("crossbow")).when("held");
            equipmentChance(held);
            m.special(held);
            m.special(new Drop(com.futureold.block.OminousBanner.create()).when("captain"));
        }
        if (e instanceof com.futureold.entity.EntityCopperGolem) {
// The antenna poppy always drops; carried chest items cannot be listed
            m.special(new Drop(new ItemStack(Blocks.red_flower, 1, 0)).when("antenna"));
        }
        if (e instanceof com.futureold.entity.EntityVindicator) {
            // finalizeSpawn's iron axe, at 1.7.10's equipment drop chance; a captain's ominous banner always (2.0)
            Drop held = new Drop(new ItemStack(Items.iron_axe)).when("held");
            equipmentChance(held);
            m.special(held);
            m.special(new Drop(com.futureold.block.OminousBanner.create()).when("captain"));
        }
        if (e instanceof com.futureold.entity.EntityEvoker) {
            // a captain's ominous banner always (2.0); it holds nothing of its own
            m.special(new Drop(com.futureold.block.OminousBanner.create()).when("captain"));
        }
        if (e instanceof EntityHappyGhast) {
            String[] harnesses = new String[16];
            for (int c = 0; c < 16; c++) {
                harnesses[c] = BannerPatterns.COLOR_NAMES[c] + "_harness";
            }
            m.special(oneOf(mods(harnesses)).when("worn"));
        }
        if (e instanceof com.futureold.entity.EntityGoat) {
            // not of its death: a horn broken off by a ram (EntityGoat.dropHorn), its instrument by its UUID
            int n = com.futureold.entity.EntityGoat.data().instruments.size();
            ItemStack[] horns = new ItemStack[n];
            for (int i = 0; i < n; i++) {
                horns[i] = com.futureold.item.ItemGoatHorn.create(i);
            }
            m.special(oneOf(horns).when("goat_horn"));
        }
        if (e instanceof net.minecraft.entity.passive.EntityChicken) {
            // not of its death: the egg of its variant an adult lays (gameplay/chicken_lay)
            m.special(
                new Drop(
                    com.futureold.entity.Chickens
                        .egg(com.futureold.entity.Chickens.variant((net.minecraft.entity.passive.EntityChicken) e)))
                            .when("chicken_lay"));
        }
        if (e instanceof com.futureold.entity.EntityArmadillo) {
            // not of its death: an adult's shed scute (gameplay/armadillo_shed) and the one brushed off (brush/armadillo)
            com.futureold.entity.EntityArmadillo.Data a = com.futureold.entity.EntityArmadillo.data();
            for (String ref : a.shed) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    m.special(new Drop(s).when("armadillo_shed"));
                }
            }
            for (String ref : a.brush) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    m.special(new Drop(s).when("armadillo_brush"));
                }
            }
        }
        if (e instanceof com.futureold.entity.EntitySniffer) {
            // not of its death: what an adult digs up (gameplay/sniffer_digging), the egg a bred pair lays
            List<ItemStack> dug = new ArrayList<>();
            for (String ref : com.futureold.entity.EntitySniffer.data().digging) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    dug.add(s);
                }
            }
            if (!dug.isEmpty()) {
                m.special(oneOf(dug.toArray(new ItemStack[0])).when("sniffer_digging"));
            }
            m.special(new Drop(new ItemStack(ModBlocks.get("sniffer_egg"), 1, ModBlocks.metaOf("sniffer_egg")))
                .when("sniffer_egg"));
        }
        if (e instanceof com.futureold.entity.EntityFox) {
// Whatever is in its mouth always drops
            m.special(
                oneOf(
                    new ItemStack(Items.emerald),
                    new ItemStack(Items.egg),
                    mod("rabbit_foot"),
                    mod("rabbit_hide"),
                    new ItemStack(Items.wheat),
                    new ItemStack(Items.leather),
                    new ItemStack(Items.feather)).when("fox_mouth"));
        }
        if (e instanceof com.futureold.entity.EntityPanda) {
// Held bamboo or cake always drops
            List<ItemStack> held = new ArrayList<>();
            for (String ref : com.futureold.entity.EntityPanda.data().eats_from_ground) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    held.add(s);
                }
            }
            if (!held.isEmpty()) {
                m.special(oneOf(held.toArray(new ItemStack[0])).when("held"));
            }
            Drop slime = new Drop(new ItemStack(Items.slime_ball));
            slime.chance = 1.0D / 700.0D;
            m.special(slime.when("panda_sneeze"));
        }
        if (e instanceof com.futureold.entity.EntitySulfurCube) {
            // the block an adult absorbed (sulfur_cube_swallowable), always dropped (setItemSlotAndDropWhenKilled)
            List<ItemStack> blocks = new ArrayList<>();
            for (String ref : com.futureold.entity.SulfurCubes.data().swallowable) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    blocks.add(s);
                }
            }
            if (!blocks.isEmpty()) {
                m.special(oneOf(blocks.toArray(new ItemStack[0])).when("sulfur_cube_block"));
            }
        }
        if (e instanceof com.futureold.entity.EntityTurtle) {
            // not of its death: a baby's scute when it grows up (gameplay/turtle_grow), the eggs a bred pair lays
            for (String ref : com.futureold.entity.EntityTurtle.data().grow) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    m.special(new Drop(s).when("turtle_grow"));
                }
            }
            Drop eggs = new Drop(new ItemStack(ModBlocks.get("turtle_egg"), 1, ModBlocks.metaOf("turtle_egg")));
            eggs.min = 1;
            eggs.max = com.futureold.block.BlockTurtleEgg.MAX_EGGS;
            m.special(eggs.when("turtle_egg"));
        }
    }

    /** 1.7.10's equipment drop chance: 8.5%, 1% more a level of looting, killed by a player. */
    private static void equipmentChance(Drop d) {
        d.chance = 0.085D;
        d.player = true;
        d.looting = true;
    }

    // ------------------------------------------------------------------ texts

    private static final DecimalFormat PERCENT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance());
    private static final DecimalFormat ABOUT = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance());

    private static String chance(Drop d) {
        return d.exact ? PERCENT.format(d.chance * 100) + "%" : "~" + ABOUT.format(d.chance * 100) + "%";
    }

    private static String count(Drop d) {
        return d.min == d.max ? String.valueOf(d.min) : d.min + "-" + d.max;
    }

    private static List<String> tooltip(Drop d) {
        List<String> t = new ArrayList<>();
        for (String c : d.conditions) {
            t.add(EnumChatFormatting.YELLOW + c);
        }
        t.add(StatCollector.translateToLocalFormatted("futureold.nei.chance", chance(d)));
        if (!d.exact) {
            t.add(StatCollector.translateToLocalFormatted("futureold.nei.about", DEATHS));
        }
        t.add(StatCollector.translateToLocalFormatted("futureold.nei.count", count(d)));
        if (d.rare) {
            t.add(StatCollector.translateToLocal("futureold.nei.rare"));
        }
        if (d.player) {
            t.add(StatCollector.translateToLocal("futureold.nei.player"));
        }
        if (d.looting) {
            t.add(StatCollector.translateToLocal("futureold.nei.looting"));
        }
        return t;
    }

    // ------------------------------------------------------------------ the recipes

    /** One column up to {@link #ROWS} drops (count and chance), else two (chance; the count in the tooltip). */
    private static boolean oneColumn(Mob m) {
        return m.drops.size() <= ROWS;
    }

    private static int dropX(int i) {
        return DROPS_X + (i / ROWS) * 49;
    }

    private static int dropY(int i) {
        return BOX_Y + 1 + 18 * (i % ROWS);
    }

    private static int specialX(int i) {
        return BOX_X + 18 * i;
    }

    private static PositionedStack shown(Drop d, int x, int y) {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack s : d.stacks) {
            stacks.add(s.copy());
        }
        PositionedStack p = new PositionedStack(stacks, x + 1, y + 1, true);
        p.setTooltip(tooltip(d));
        return p;
    }

    public final class Recipe extends CachedRecipe {

        final Mob mob;
        final List<PositionedStack> drops = new ArrayList<>(), special = new ArrayList<>();
        final PositionedStack egg;

        Recipe(Mob mob) {
            this.mob = mob;
            for (int i = 0; i < Math.min(mob.drops.size(), ROWS * 2); i++) {
                this.drops.add(shown(mob.drops.get(i), dropX(i), dropY(i)));
            }
            for (int i = 0; i < Math.min(mob.special.size(), SPECIALS); i++) {
                this.special.add(shown(mob.special.get(i), specialX(i), SPECIAL_Y));
            }
            this.egg = mob.egg == null ? null : new PositionedStack(mob.egg.copy(), BOX_X + 2, BOX_Y + 2, false);
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return this.egg == null ? Collections.<PositionedStack>emptyList() : Collections.singletonList(this.egg);
        }

        /** The drops are the results (NEI reads them when getResult is null). */
        @Override
        public PositionedStack getResult() {
            return null;
        }

        @Override
        public List<PositionedStack> getOtherStacks() {
            List<PositionedStack> all = new ArrayList<>(this.drops);
            all.addAll(this.special);
            return all;
        }
    }

    @Override
    public String getRecipeName() {
        return StatCollector.translateToLocal("futureold.nei.mob_drops");
    }

    @Override
    public String getOverlayIdentifier() {
        return ID;
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/furnace.png";
    }

    @Override
    public int recipiesPerPage() {
        return 1;
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(ID)) {
            for (Mob m : mobs()) {
                this.arecipes.add(new Recipe(m));
            }
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    private static boolean drops(Mob m, ItemStack result) {
        for (List<Drop> list : Arrays.asList(m.drops, m.special)) {
            for (Drop d : list) {
                for (ItemStack s : d.stacks) {
                    if (NEIServerUtils.areStacksSameType(s, result)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (Mob m : mobs()) {
            if (drops(m, result)) {
                this.arecipes.add(new Recipe(m));
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (Mob m : mobs()) {
            if (m.egg != null && NEIServerUtils.areStacksSameType(m.egg, ingredient)) {
                this.arecipes.add(new Recipe(m));
            }
        }
    }

    // ------------------------------------------------------------------ drawing

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

    /** A box sunk into the screen, as a slot's. */
    private static void sunken(int x, int y, int w, int h) {
        GuiDraw.drawRect(x, y, w, h, 0xFF373737);
        GuiDraw.drawRect(x + 1, y + 1, w - 1, h - 1, 0xFFFFFFFF);
        GuiDraw.drawRect(x + 1, y + 1, w - 2, h - 2, 0xFF8B8B8B);
    }

    @Override
    public void drawBackground(int recipe) {
        Recipe r = (Recipe) this.arecipes.get(recipe);
        GL11.glColor4f(1, 1, 1, 1);
        sunken(BOX_X, BOX_Y, BOX_W, BOX_H);
        GuiDraw.changeTexture(getGuiTexture());
        for (int i = 0; i < r.drops.size(); i++) {
            GuiDraw.drawTexturedModalRect(dropX(i), dropY(i), 55, 16, 18, 18);
        }
        for (int i = 0; i < r.special.size(); i++) {
            GuiDraw.drawTexturedModalRect(specialX(i), SPECIAL_Y, 55, 16, 18, 18);
        }
        if (r.mob.entity != null) {
            drawMob(r.mob.entity);
        }
    }

    /** Drives idle animations for the preview; returns the partial tick. */
    private static float animate(EntityLiving e) {
        float ticks = Minecraft.getSystemTime() / 50.0F;
        e.ticksExisted = (int) ticks;
        if (e instanceof EntityDragon) {
            EntityDragon dragon = (EntityDragon) e;
            dragon.prevAnimTime = dragon.animTime = ticks * 0.2F;
        } else if (e instanceof EntitySquid) {
            EntitySquid squid = (EntitySquid) e;
            float rotation = ticks * 0.1F % ((float) Math.PI * 2.0F);
            float f = rotation / (float) Math.PI;
            squid.prevSquidRotation = squid.squidRotation = rotation;
            squid.lastTentacleAngle = squid.tentacleAngle = rotation < (float) Math.PI
                ? MathHelper.sin(f * f * (float) Math.PI) * (float) Math.PI * 0.25F
                : 0.0F;
        }
        if (e instanceof Preview) {
            ((Preview) e).previewAt(ticks);
        }
        return ticks - (int) ticks;
    }

    /** Draws the mob in the box turned toward the cursor. */
    private static void drawMob(EntityLiving e) {
        int scale = (int) Math.max(
            3,
            Math.min(45, Math.min((BOX_H - 14) / Math.max(e.height, 0.1F), (BOX_W - 8) / Math.max(e.width, 0.1F))));
        int x = BOX_X + BOX_W / 2, y = BOX_Y + BOX_H - 6;
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        java.awt.Point mouse = GuiDraw.getMousePosition();
        float yaw = MATRIX.get(12) + x - mouse.x;
        float pitch = MATRIX.get(13) + y - e.getEyeHeight() * scale - mouse.y;
        String boss = BossStatus.bossName;
        int bossTime = BossStatus.statusBarTime;
        float[] saved = { e.renderYawOffset, e.prevRenderYawOffset, e.rotationYaw, e.prevRotationYaw, e.rotationPitch,
            e.prevRotationPitch, e.rotationYawHead, e.prevRotationYawHead };
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            float partial = animate(e);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_COLOR_MATERIAL);
            GL11.glTranslatef(x, y, 50.0F);
            GL11.glScalef(-scale, scale, scale);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(135.0F, 0.0F, 1.0F, 0.0F);
            RenderHelper.enableStandardItemLighting();
            GL11.glRotatef(-135.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-((float) Math.atan(pitch / 40.0F)) * 20.0F, 1.0F, 0.0F, 0.0F);
            e.renderYawOffset = e.prevRenderYawOffset = (float) Math.atan(yaw / 40.0F) * 20.0F;
            e.rotationYaw = e.prevRotationYaw = (float) Math.atan(yaw / 40.0F) * 40.0F;
            e.rotationPitch = e.prevRotationPitch = -((float) Math.atan(pitch / 40.0F)) * 20.0F;
            e.rotationYawHead = e.prevRotationYawHead = e.rotationYaw;
            GL11.glTranslatef(0.0F, e.yOffset, 0.0F);
            RenderManager.instance.playerViewY = 180.0F;
            RenderManager.instance.renderEntityWithPosYaw(e, 0.0D, 0.0D, 0.0D, 0.0F, partial);
        } catch (RuntimeException ex) {
            FutureOld.LOGGER.warn("NEI: can't draw {}", EntityList.getEntityString(e), ex);
        } finally {
            e.renderYawOffset = saved[0];
            e.prevRenderYawOffset = saved[1];
            e.rotationYaw = saved[2];
            e.prevRotationYaw = saved[3];
            e.rotationPitch = saved[4];
            e.prevRotationPitch = saved[5];
            e.rotationYawHead = saved[6];
            e.prevRotationYawHead = saved[7];
            GL11.glPopMatrix();
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glPopAttrib();
            BossStatus.bossName = boss;
            BossStatus.statusBarTime = bossTime;
            GL11.glColor4f(1, 1, 1, 1);
        }
    }

    @Override
    public void drawForeground(int recipe) {
        Recipe r = (Recipe) this.arecipes.get(recipe);
        Mob m = r.mob;
        GuiDraw.drawString(m.title, 2, 1, 0x404040, false);
        if (m.xp != null) {
            String xp = StatCollector.translateToLocalFormatted("futureold.nei.xp", m.xp);
            GuiDraw.drawString(xp, 165 - GuiDraw.getStringWidth(xp), 1, 0x404040, false);
        }
        if (!r.special.isEmpty()) {
            GuiDraw.drawString(StatCollector.translateToLocal("futureold.nei.special"), 2, SPECIAL_Y - 10, 0x404040, false);
        }
        if (m.drops.isEmpty()) {
            GuiDraw.drawString(StatCollector.translateToLocal("futureold.nei.none"), DROPS_X, BOX_Y + 6, 0x404040, false);
            return;
        }
        boolean one = oneColumn(m);
        for (int i = 0; i < r.drops.size(); i++) {
            Drop d = m.drops.get(i);
            int x = dropX(i) + 20, y = dropY(i) + 5;
            String chance = chance(d);
            if (one) {
                GuiDraw.drawString(count(d), x, y, 0x404040, false);
                GuiDraw.drawString(chance, 165 - GuiDraw.getStringWidth(chance), y, 0x404040, false);
            } else {
                GuiDraw.drawString(chance, x, y, 0x404040, false);
            }
        }
    }
}
