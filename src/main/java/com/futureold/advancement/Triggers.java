package com.futureold.advancement;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.grihail.modernposes.api.ModernHands;

/** Advancement triggers: where the game fires each one and how it matches its conditions. */
public final class Triggers {

    private Triggers() {}

    /** A trigger's own test of a criterion's conditions. */
    interface Test {

        boolean test(JsonObject c);
    }

    /** SimpleCriterionTrigger.trigger: awards each listening criterion of the trigger whose conditions match. */
    static void fire(EntityPlayer p, String trigger, Test test) {
        PlayerAdvancements adv = advancements(p);
        if (adv == null) {
            return;
        }
        Map<PlayerAdvancements.Key, Advancement.Criterion> map = adv.listeners(trigger);
        if (map == null || map.isEmpty()) {
            return;
        }
        List<PlayerAdvancements.Key> matched = null;
        for (Map.Entry<PlayerAdvancements.Key, Advancement.Criterion> e : map.entrySet()) {
            JsonObject c = e.getValue().conditions;
            if (test.test(c) && Predicates.entity(obj(c, "player"), p, p)) {
                if (matched == null) {
                    matched = new ArrayList<>();
                }
                matched.add(e.getKey());
            }
        }
        if (matched != null) {
            for (PlayerAdvancements.Key k : matched) {
                adv.award(k.advancement, k.criterion);
            }
        }
    }

    static PlayerAdvancements advancements(EntityPlayer p) {
        if (!(p instanceof EntityPlayerMP) || p instanceof FakePlayer || p.worldObj.isRemote) {
            return null;
        }
        return PlayerAdvancements.of((EntityPlayerMP) p);
    }

    /** Whether any criterion of the player listens for the trigger (for the triggers that cost to test). */
    public static boolean listening(EntityPlayer p, String trigger) {
        PlayerAdvancements adv = advancements(p);
        if (adv == null) {
            return false;
        }
        Map<?, ?> m = adv.listeners(trigger);
        return m != null && !m.isEmpty();
    }

    static JsonObject obj(JsonObject c, String key) {
        JsonElement e = c.get(key);
        return e == null || !e.isJsonObject() ? null : e.getAsJsonObject();
    }

    private static final Test ANY = c -> true;

    // ------------------------------------------------------------------ the player itself (PlayerTrigger)

    /** location (each second), slept_in_bed, avoid_vibration, hero_of_the_village: only the player's condition. */
    public static void player(EntityPlayer p, String trigger) {
        fire(p, trigger, ANY);
    }

    // ------------------------------------------------------------------ items

    /** inventory_changed: tests the changed stack, or the whole inventory when there are several predicates. */
    public static void inventoryChanged(EntityPlayer p, ItemStack changed) {
        fire(p, "inventory_changed", c -> {
            JsonArray items = c.getAsJsonArray("items");
            if (items == null || items.size() == 0) {
                return true;
            }
            if (items.size() == 1) {
                return changed != null && Predicates.item(
                    items.get(0)
                        .getAsJsonObject(),
                    changed);
            }
            List<JsonObject> left = new ArrayList<>();
            for (JsonElement e : items) {
                left.add(e.getAsJsonObject());
            }
            for (ItemStack s : inventory(p)) {
                if (left.isEmpty()) {
                    return true;
                }
                if (s != null) {
                    left.removeIf(pred -> Predicates.item(pred, s));
                }
            }
            return left.isEmpty();
        });
    }

    /** The player's Inventory: main, armor, the off hand. */
    static List<ItemStack> inventory(EntityPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : p.inventory.mainInventory) {
            out.add(s);
        }
        for (ItemStack s : p.inventory.armorInventory) {
            out.add(s);
        }
        out.add(ModernHands.getOffhand(p));
        return out;
    }

    /** consume_item: an item eaten or drunk. */
    public static void consumeItem(EntityPlayer p, ItemStack s) {
        fire(p, "consume_item", c -> Predicates.item(obj(c, "item"), s));
    }

    /** filled_bucket: the bucket filled (the stack made). */
    public static void filledBucket(EntityPlayer p, ItemStack s) {
        fire(p, "filled_bucket", c -> Predicates.item(obj(c, "item"), s));
    }

    /** shot_crossbow, used_totem, using_item (each tick of using it): the item. */
    public static void item(EntityPlayer p, String trigger, ItemStack s) {
        fire(p, trigger, c -> Predicates.item(obj(c, "item"), s));
    }

    /** enchanted_item: the item and the levels spent. */
    public static void enchantedItem(EntityPlayer p, ItemStack s, int levels) {
        fire(
            p,
            "enchanted_item",
            c -> Predicates.item(obj(c, "item"), s) && Predicates.range(c.get("levels"), levels));
    }

    /** item_durability_changed: the item, its durability left and the change (26.3's damage before less after). */
    public static void itemDurabilityChanged(EntityPlayer p, ItemStack s, int oldDamage, int newDamage) {
        fire(
            p,
            "item_durability_changed",
            c -> Predicates.item(obj(c, "item"), s) && Predicates.range(c.get("durability"), s.getMaxDamage() - newDamage)
                && Predicates.range(c.get("delta"), oldDamage - newDamage));
    }

    /** fishing_rod_hooked: the rod, what the hook pulled (or null) and what it caught (any of them). */
    public static void fishingRodHooked(EntityPlayer p, ItemStack rod, Entity hooked, List<ItemStack> caught) {
        fire(p, "fishing_rod_hooked", c -> {
            if (!Predicates.item(obj(c, "rod"), rod)) {
                return false;
            }
            JsonObject e = obj(c, "entity");
            if (e != null && (hooked == null || !Predicates.entity(e, hooked, p))) {
                return false;
            }
            JsonObject item = obj(c, "item");
            if (item == null) {
                return true;
            }
            for (ItemStack s : caught) {
                if (Predicates.item(item, s)) {
                    return true;
                }
            }
            return false;
        });
    }

    /** recipe_crafted, crafter_recipe_crafted: the recipe (26.3's id) and its ingredients, each by one of its own. */
    public static void recipeCrafted(EntityPlayer p, String trigger, String recipe, List<ItemStack> ingredients) {
        fire(p, trigger, c -> {
            JsonArray recipes = c.getAsJsonArray("recipes");
            if (recipes != null && !Predicates.contains(recipes, recipe)) {
                return false;
            }
            JsonArray want = c.getAsJsonArray("ingredients");
            if (want == null) {
                return true;
            }
            List<ItemStack> left = new ArrayList<>(ingredients);
            for (JsonElement e : want) {
                boolean found = false;
                for (int i = 0; i < left.size(); i++) {
                    if (Predicates.item(e.getAsJsonObject(), left.get(i))) {
                        left.remove(i);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    return false;
                }
            }
            return true;
        });
    }

    /** player_generates_container_loot: a loot table rolled for the player. */
    public static void containerLoot(EntityPlayer p, String table) {
        String t = table.startsWith("minecraft:") ? table.substring(10) : table;
        fire(p, "player_generates_container_loot", c -> Predicates.contains(c.getAsJsonArray("loot_tables"), t));
    }

    /** brewed_potion: a potion taken from the brewing stand. */
    public static void brewedPotion(EntityPlayer p) {
        fire(p, "brewed_potion", ANY);
    }

    // ------------------------------------------------------------------ blocks

    /** placed_block, item_used_on_block and allay_drop_item_on_block: the block there and the item. */
    public static void itemOnBlock(EntityPlayer p, String trigger, World w, int x, int y, int z, ItemStack tool) {
        fire(p, trigger, c -> Predicates.blockCondition(obj(c, "location"), w, x, y, z, tool));
    }

    /** enter_block, slide_down_block: the block (its name and state). */
    public static void block(EntityPlayer p, String trigger, World w, int x, int y, int z) {
        fire(p, trigger, c -> !c.has("blocks") || Predicates.block(c, w, x, y, z));
    }

    /** bee_nest_destroyed: the nest, the tool, the bees inside. */
    public static void beeNestDestroyed(EntityPlayer p, World w, int x, int y, int z, ItemStack tool, int bees) {
        fire(
            p,
            "bee_nest_destroyed",
            c -> (!c.has("blocks") || Predicates.block(c, w, x, y, z)) && Predicates.item(obj(c, "item"), tool)
                && Predicates.range(c.get("num_bees_inside"), bees));
    }

    /** construct_beacon: the beacon's levels. */
    public static void constructBeacon(EntityPlayer p, int levels) {
        fire(p, "construct_beacon", c -> Predicates.range(c.get("level"), levels));
    }

    /** target_hit: the projectile and the signal it gave. */
    public static void targetHit(EntityPlayer p, Entity projectile, int signal) {
        fire(
            p,
            "target_hit",
            c -> Predicates.range(c.get("signal_strength"), signal)
                && Predicates.entity(obj(c, "projectile"), projectile, p));
    }

    // ------------------------------------------------------------------ entities

    /** An entity's condition (from the player); for triggers of one entity under a key. */
    public static void entity(EntityPlayer p, String trigger, String key, Entity e) {
        fire(p, trigger, c -> Predicates.entity(obj(c, key), e, p));
    }

    /** player_killed_entity, kill_mob_near_sculk_catalyst: the victim and the killing blow. */
    public static void killedEntity(EntityPlayer p, String trigger, Entity victim, DamageSource blow) {
        fire(
            p,
            trigger,
            c -> Predicates.entity(obj(c, "entity"), victim, p)
                && Predicates.damageSource(obj(c, "killing_blow"), blow, p));
    }

    /** entity_killed_player: the killer and the killing blow. */
    public static void entityKilledPlayer(EntityPlayer p, Entity killer, DamageSource blow) {
        fire(
            p,
            "entity_killed_player",
            c -> Predicates.entity(obj(c, "entity"), killer, p)
                && Predicates.damageSource(obj(c, "killing_blow"), blow, p));
    }

    /** player_hurt_entity: the entity and the damage. */
    public static void playerHurtEntity(EntityPlayer p, Entity e, DamageSource src, float dealt, float taken,
        boolean blocked) {
        fire(
            p,
            "player_hurt_entity",
            c -> Predicates.entity(obj(c, "entity"), e, p)
                && Predicates.damage(obj(c, "damage"), dealt, taken, blocked, src, p));
    }

    /** entity_hurt_player: the damage. */
    public static void entityHurtPlayer(EntityPlayer p, DamageSource src, float dealt, float taken, boolean blocked) {
        fire(p, "entity_hurt_player", c -> Predicates.damage(obj(c, "damage"), dealt, taken, blocked, src, p));
    }

    /** player_interacted_with_entity: the item in hand before and the entity. */
    public static void interactedWithEntity(EntityPlayer p, ItemStack s, Entity e) {
        fire(
            p,
            "player_interacted_with_entity",
            c -> Predicates.item(obj(c, "item"), s) && Predicates.entity(obj(c, "entity"), e, p));
    }

    /** player_sheared_equipment: what was sheared off and the mob. */
    public static void shearedEquipment(EntityPlayer p, ItemStack s, Entity e) {
        fire(
            p,
            "player_sheared_equipment",
            c -> Predicates.item(obj(c, "item"), s) && Predicates.entity(obj(c, "entity"), e, p));
    }

    /** thrown_item_picked_up_by_entity: the player's item a mob picked up. */
    public static void thrownItemPickedUpByEntity(EntityPlayer p, ItemStack s, Entity e) {
        fire(
            p,
            "thrown_item_picked_up_by_entity",
            c -> Predicates.item(obj(c, "item"), s) && Predicates.entity(obj(c, "entity"), e, p));
    }

    /** thrown_item_picked_up_by_player: an item another threw, picked up by the player. */
    public static void thrownItemPickedUpByPlayer(EntityPlayer p, ItemStack s, Entity thrower) {
        fire(
            p,
            "thrown_item_picked_up_by_player",
            c -> Predicates.item(obj(c, "item"), s) && Predicates.entity(obj(c, "entity"), thrower, p));
    }

    /** villager_trade: the villager and the item bought. */
    public static void villagerTrade(EntityPlayer p, Entity villager, ItemStack s) {
        fire(
            p,
            "villager_trade",
            c -> Predicates.entity(obj(c, "villager"), villager, p) && Predicates.item(obj(c, "item"), s));
    }

    /** bred_animals: the parents (either way) and the child (null for a sniffer's egg). */
    public static void bredAnimals(EntityPlayer p, Entity parent, Entity partner, Entity child) {
        fire(p, "bred_animals", c -> {
            JsonObject cc = obj(c, "child");
            if (cc != null && (child == null || !Predicates.entity(cc, child, p))) {
                return false;
            }
            JsonObject a = obj(c, "parent"), b = obj(c, "partner");
            return Predicates.entity(a, parent, p) && Predicates.entity(b, partner, p)
                || Predicates.entity(a, partner, p) && Predicates.entity(b, parent, p);
        });
    }

    /** Animal.finalizeSpawnChildFromBreeding: bred_animals to whoever made the parent (or else the partner) love. */
    public static void bred(net.minecraft.entity.passive.EntityAnimal parent,
        net.minecraft.entity.passive.EntityAnimal partner, Entity child) {
        EntityPlayer p = parent.func_146083_cb();
        if (p == null) {
            p = partner.func_146083_cb();
        }
        if (p != null) {
            bredAnimals(p, parent, partner, child);
        }
    }

    /** cured_zombie_villager: the zombie and the villager it became. */
    public static void curedZombieVillager(EntityPlayer p, Entity zombie, Entity villager) {
        fire(
            p,
            "cured_zombie_villager",
            c -> Predicates.entity(obj(c, "zombie"), zombie, p) && Predicates.entity(obj(c, "villager"), villager, p));
    }

    /** killed_by_arrow: the mobs one crossbow shot killed, their kinds and the weapon. */
    public static void killedByArrow(EntityPlayer p, Collection<Entity> victims, ItemStack weapon) {
        Set<String> kinds = new HashSet<>();
        for (Entity v : victims) {
            kinds.add(Predicates.typeOf(v));
        }
        fire(p, "killed_by_arrow", c -> {
            JsonObject w = obj(c, "fired_from_weapon");
            if (w != null && (weapon == null || !Predicates.item(w, weapon))) {
                return false;
            }
            if (c.has("victims")) {
                List<Entity> left = new ArrayList<>(victims);
                for (JsonElement pe : c.getAsJsonArray("victims")) {
                    boolean found = false;
                    for (int i = 0; i < left.size(); i++) {
                        if (Predicates.entity(pe.getAsJsonObject(), left.get(i), p)) {
                            left.remove(i);
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        return false;
                    }
                }
            }
            return Predicates.range(c.get("unique_entity_types"), kinds.size());
        });
    }

    /** channeled_lightning: the mobs a trident's lightning struck (each predicate by any of them). */
    public static void channeledLightning(EntityPlayer p, Collection<Entity> victims) {
        fire(p, "channeled_lightning", c -> {
            if (!c.has("victims")) {
                return true;
            }
            for (JsonElement pe : c.getAsJsonArray("victims")) {
                boolean found = false;
                for (Entity v : victims) {
                    found |= Predicates.entity(pe.getAsJsonObject(), v, p);
                }
                if (!found) {
                    return false;
                }
            }
            return true;
        });
    }

    /** lightning_strike: the bolt (it set how many blocks on fire) and those within 30 blocks of it. */
    public static void lightningStrike(EntityPlayer p, Entity bolt, List<Entity> around) {
        fire(p, "lightning_strike", c -> {
            if (!Predicates.entity(obj(c, "lightning"), bolt, p)) {
                return false;
            }
            JsonObject b = obj(c, "bystander");
            if (b == null) {
                return true;
            }
            for (Entity e : around) {
                if (Predicates.entity(b, e, p)) {
                    return true;
                }
            }
            return false;
        });
    }

    /** spear_mobs: how many mobs one charge of a spear hit. */
    public static void spearMobs(EntityPlayer p, int count) {
        fire(p, "spear_mobs", c -> !c.has("count") || count >= c.get("count")
            .getAsInt());
    }

    /** effects_changed: the player's effects now, and what gave the effect (or null). */
    public static void effectsChanged(EntityPlayer p, Entity source) {
        fire(
            p,
            "effects_changed",
            c -> Predicates.effects(obj(c, "effects"), p) && (obj(c, "source") == null
                || source != null && Predicates.entity(obj(c, "source"), source, p)));
    }

    /** started_riding: the player's own condition (its vehicle) only. */
    public static void startedRiding(EntityPlayer p) {
        fire(p, "started_riding", ANY);
    }

    /** summoned_entity: to the players within a distance of a mob made (5 of a golem, 50 of the wither). */
    public static void summoned(Entity e, double r) {
        AxisAlignedBB box = e.boundingBox.expand(r, r, r);
        for (Object o : e.worldObj.getEntitiesWithinAABB(EntityPlayerMP.class, box)) {
            summoned((EntityPlayer) o, e);
        }
    }

    public static void summoned(EntityPlayer p, Entity e) {
        entity(p, "summoned_entity", "entity", e);
    }

    // ------------------------------------------------------------------ places

    /** changed_dimension: from and to (26.3's names). */
    public static void changedDimension(EntityPlayer p, String from, String to) {
        fire(
            p,
            "changed_dimension",
            c -> (!c.has("from") || c.get("from")
                .getAsString()
                .equals(from))
                && (!c.has("to") || c.get("to")
                    .getAsString()
                    .equals(to)));
    }

    /** Distance triggers: where it began and how far the player is now. */
    public static void distance(EntityPlayer p, String trigger, double[] start) {
        fire(
            p,
            trigger,
            c -> Predicates.location(obj(c, "start_position"), p.worldObj, start[0], start[1], start[2])
                && Predicates.distance(
                    obj(c, "distance"),
                    start[0],
                    start[1],
                    start[2],
                    p.posX,
                    p.boundingBox.minY,
                    p.posZ));
    }

    /** fall_after_explosion: where the explosion hit the player, how far it has fallen, what caused it. */
    public static void fallAfterExplosion(EntityPlayer p, double[] start, Entity cause) {
        fire(
            p,
            "fall_after_explosion",
            c -> Predicates.location(obj(c, "start_position"), p.worldObj, start[0], start[1], start[2])
                && Predicates.distance(
                    obj(c, "distance"),
                    start[0],
                    start[1],
                    start[2],
                    p.posX,
                    p.boundingBox.minY,
                    p.posZ)
                && (obj(c, "cause") == null || cause != null && Predicates.entity(obj(c, "cause"), cause, p)));
    }

    /** levitation: where it began, how far from there, for how long. */
    public static void levitation(EntityPlayer p, double[] start, int duration) {
        fire(
            p,
            "levitation",
            c -> Predicates.distance(
                obj(c, "distance"),
                start[0],
                start[1],
                start[2],
                p.posX,
                p.boundingBox.minY,
                p.posZ) && Predicates.range(c.get("duration"), duration));
    }

    /** The living entity's player, if a server player (an arrow's or a mob's owner...). */
    public static EntityPlayer playerOf(Entity e) {
        return e instanceof EntityPlayerMP ? (EntityPlayer) e : null;
    }
}
