package com.futureold.advancement;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.block.BlockCampfire;
import com.futureold.block.OminousBanner;
import com.futureold.block.Vault;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Refs;
import com.futureold.entity.EntityBoatSeat;
import com.futureold.entity.EntityCat;
import com.futureold.entity.EntityFrog;
import com.futureold.entity.EntityTags;
import com.futureold.entity.OffhandMob;
import com.futureold.entity.SeatVehicle;
import com.futureold.entity.WolfArmor;
import com.futureold.item.DebugStates;
import com.futureold.trade.Enchantments26;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.grihail.modernposes.api.ModernHands;

/**
 * 26.3's predicates over 1.7.10's world, in the generator's form (tools/blocks/advancements.py): items
 * (ItemPredicate), entities (EntityPredicate and the loot conditions around it: all, any, not), locations
 * (LocationPredicate), blocks (BlockPredicate and the block conditions location_check, match_tool, match_block), damage
 * (DamagePredicate, DamageSourcePredicate), effects (MobEffectsPredicate) and ranges (MinMaxBounds). An entity's
 * predicate is tested from an origin, as 26.3's loot context's (the player of the trigger): its distance is from
 * there.
 */
public final class Predicates {

    /** How many blocks each lightning bolt set on fire (LightningBolt.blocksSetOnFire), for lightning_strike. */
    static final Map<EntityLightningBolt, Integer> LIGHTNING_FIRES = new WeakHashMap<>();

    private Predicates() {}

    // ------------------------------------------------------------------ ranges

    /** MinMaxBounds.matches: within min and max, both inclusive and optional. */
    public static boolean range(JsonElement r, double v) {
        if (r == null) {
            return true;
        }
        JsonObject o = r.getAsJsonObject();
        return (!o.has("min") || v >= o.get("min")
            .getAsDouble())
            && (!o.has("max") || v <= o.get("max")
                .getAsDouble());
    }

    /** DistancePredicate: x, y, z apart (absolute), horizontally and in all (MinMaxBounds.matchesSqr). */
    public static boolean distance(JsonObject d, double x0, double y0, double z0, double x1, double y1, double z1) {
        if (d == null) {
            return true;
        }
        float xd = (float) (x0 - x1);
        float yd = (float) (y0 - y1);
        float zd = (float) (z0 - z1);
        return range(d.get("x"), Math.abs(xd)) && range(d.get("y"), Math.abs(yd))
            && range(d.get("z"), Math.abs(zd))
            && range(d.get("horizontal"), Math.sqrt(xd * xd + zd * zd))
            && range(d.get("absolute"), Math.sqrt(xd * xd + yd * yd + zd * zd));
    }

    // ------------------------------------------------------------------ items

    /** ItemPredicate. */
    public static boolean item(JsonObject p, ItemStack s) {
        if (p == null) {
            return true;
        }
        if (s == null) {
            return false;
        }
        if (p.has("items") && !isAny(strings(p.getAsJsonArray("items")), s)) {
            return false;
        }
        if (!range(p.get("count"), s.stackSize) || !range(p.get("damage"), s.getItemDamage())) {
            return false;
        }
        if (p.has("enchantments")) {
            for (JsonElement el : p.getAsJsonArray("enchantments")) {
                JsonObject e = el.getAsJsonObject();
                Enchantment ench = Enchantments26.byName(
                    e.get("id")
                        .getAsString());
                int level = ench == null ? 0 : EnchantmentHelper.getEnchantmentLevel(ench.effectId, s);
                if (level == 0 || !range(e, level)) {
                    return false;
                }
            }
        }
        if (p.has("jukebox_playable") && !(s.getItem() instanceof ItemRecord)) {
            return false;
        }
        return !p.has("ominous_banner") || OminousBanner.matches(s);
    }

    /**
     * The item is one of the references; a worn tool or armor too (its damage is its durability, not a variant: the
     * references name the item undamaged).
     */
    static boolean isAny(List<String> refs, ItemStack s) {
        if (Refs.matchesAny(refs, s)) {
            return true;
        }
        if (!s.getItem()
            .isDamageable() || s.getItemDamage() == 0) {
            return false;
        }
        ItemStack fresh = s.copy();
        fresh.setItemDamage(0);
        return Refs.matchesAny(refs, fresh);
    }

    static List<String> strings(JsonArray a) {
        List<String> out = new java.util.ArrayList<>(a.size());
        for (JsonElement e : a) {
            out.add(e.getAsString());
        }
        return out;
    }

    static boolean contains(JsonArray a, String s) {
        if (s == null) {
            return false;
        }
        for (JsonElement e : a) {
            if (e.getAsString()
                .equals(s)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ entities

    /** 26.3's id of an entity's type (EntityTags.typeId, and those 1.7.10 does not list: the player, lightning). */
    public static String typeOf(Entity e) {
        if (e instanceof EntityPlayer) {
            return "player";
        }
        if (e instanceof EntityLightningBolt) {
            return "lightning_bolt";
        }
        if (e instanceof EntityEgg) {
            return "egg";
        }
        if (e instanceof com.futureold.entity.EntityModBoat) {
            // one entity of the mod for 26.3's boats of each wood, with a chest or not
            com.futureold.entity.EntityModBoat b = (com.futureold.entity.EntityModBoat) e;
            String wood = com.futureold.entity.EntityModBoat.TYPES[b.type];
            return wood + (b.chest ? "_chest" : "") + (wood.equals("bamboo") ? "_raft" : "_boat");
        }
        if (e instanceof net.minecraft.entity.boss.EntityDragonPart
            && ((net.minecraft.entity.boss.EntityDragonPart) e).entityDragonObj instanceof Entity) {
            // EnderDragonPart: its dragon's type
            return typeOf((Entity) ((net.minecraft.entity.boss.EntityDragonPart) e).entityDragonObj);
        }
        String id = EntityTags.typeId(e);
        if (id == null) {
            String name = net.minecraft.entity.EntityList.getEntityString(e);
            id = name == null ? null : VANILLA_OTHERS.get(name);
        }
        return id;
    }

    /** 26.3's ids of 1.7.10's entities that are not mobs (projectiles, items...). */
    private static final Map<String, String> VANILLA_OTHERS = new java.util.HashMap<>();

    static {
        String[] ids = { "Arrow", "arrow", "Snowball", "snowball", "ThrownPotion", "splash_potion", "Fireball",
            "fireball", "SmallFireball", "small_fireball", "ThrownEnderpearl", "ender_pearl", "ThrownExpBottle",
            "experience_bottle", "EnderCrystal", "end_crystal", "PrimedTnt", "tnt", "WitherSkull", "wither_skull",
            "Item", "item", "XPOrb", "experience_orb", "FallingSand", "falling_block", "Boat", "oak_boat",
            "MinecartRideable", "minecart", "EyeOfEnderSignal", "eye_of_ender", "FireworksRocketEntity",
            "firework_rocket", "ItemFrame", "item_frame", "Painting", "painting", "LeashKnot", "leash_knot" };
        for (int i = 0; i < ids.length; i += 2) {
            VANILLA_OTHERS.put(ids[i], ids[i + 1]);
        }
    }

    /**
     * An entity condition: the loot conditions (all, any, not) around entity predicates, tested from an origin (the
     * player's place). A missing entity matches no predicate.
     */
    public static boolean entity(JsonObject c, Entity e, double ox, double oy, double oz) {
        if (c == null) {
            return true;
        }
        if (c.has("all")) {
            for (JsonElement t : c.getAsJsonArray("all")) {
                if (!entity(t.getAsJsonObject(), e, ox, oy, oz)) {
                    return false;
                }
            }
            return true;
        }
        if (c.has("any")) {
            for (JsonElement t : c.getAsJsonArray("any")) {
                if (entity(t.getAsJsonObject(), e, ox, oy, oz)) {
                    return true;
                }
            }
            return false;
        }
        if (c.has("not")) {
            return !entity(c.getAsJsonObject("not"), e, ox, oy, oz);
        }
        return entityPredicate(c, e, ox, oy, oz);
    }

    /** The entity condition from the place of the player. */
    public static boolean entity(JsonObject c, Entity e, EntityPlayer from) {
        return entity(c, e, from.posX, from.boundingBox.minY, from.posZ);
    }

    private static boolean entityPredicate(JsonObject p, Entity e, double ox, double oy, double oz) {
        if (e == null) {
            return false;
        }
        double ex = e.posX, ey = e.boundingBox.minY, ez = e.posZ;
        if (p.has("type") && !contains(p.getAsJsonArray("type"), typeOf(e))) {
            return false;
        }
        if (p.has("distance") && !distance(p.getAsJsonObject("distance"), ox, oy, oz, ex, ey, ez)) {
            return false;
        }
        if (p.has("location") && !location(p.getAsJsonObject("location"), e.worldObj, ex, ey, ez)) {
            return false;
        }
        if (p.has("stepping_on")) {
            // getOnPos: the block 0.2 under the feet, at its middle
            int bx = MathHelper.floor_double(ex), by = MathHelper.floor_double(ey - 0.2), bz = MathHelper.floor_double(ez);
            if (!location(p.getAsJsonObject("stepping_on"), e.worldObj, bx + 0.5, by + 0.5, bz + 0.5)) {
                return false;
            }
        }
        if (p.has("equipment")) {
            for (Map.Entry<String, JsonElement> s : p.getAsJsonObject("equipment")
                .entrySet()) {
                if (!item(
                    s.getValue()
                        .getAsJsonObject(),
                    equipment(e, s.getKey()))) {
                    return false;
                }
            }
        }
        if (p.has("flags")) {
            JsonObject f = p.getAsJsonObject("flags");
            if (f.has("is_baby") && (e instanceof EntityLivingBase && ((EntityLivingBase) e).isChild()) != f
                .get("is_baby")
                .getAsBoolean()) {
                return false;
            }
        }
        if (p.has("variant")) {
            JsonObject v = p.getAsJsonObject("variant");
            if (!contains(
                v.getAsJsonArray("ids"),
                variant(
                    e,
                    v.get("kind")
                        .getAsString()))) {
                return false;
            }
        }
        if (p.has("vehicle") && !entityPredicate(p.getAsJsonObject("vehicle"), vehicleOf(e), ox, oy, oz)) {
            return false;
        }
        if (p.has("passenger")) {
            boolean any = false;
            for (Entity rider : passengersOf(e)) {
                any |= entityPredicate(p.getAsJsonObject("passenger"), rider, ox, oy, oz);
            }
            if (!any) {
                return false;
            }
        }
        if (p.has("looking_at")) {
            Entity seen = e instanceof EntityPlayer ? lookingAt((EntityPlayer) e) : null;
            if (seen == null || !entityPredicate(p.getAsJsonObject("looking_at"), seen, ox, oy, oz)) {
                return false;
            }
        }
        if (p.has("lightning_fire")) {
            Integer fires = e instanceof EntityLightningBolt ? LIGHTNING_FIRES.get(e) : null;
            if (fires == null || !range(p.get("lightning_fire"), fires)) {
                return false;
            }
        }
        return true;
    }

    /** getVehicle: what it rides; on a seat of a vehicle of more passengers, that vehicle. */
    public static Entity vehicleOf(Entity e) {
        Entity v = e.ridingEntity;
        return v instanceof EntityBoatSeat ? ((EntityBoatSeat) v).vehicle() : v;
    }

    /** getPassengers: its rider, or a vehicle of more passengers' all. */
    public static List<Entity> passengersOf(Entity e) {
        if (e instanceof SeatVehicle) {
            return ((SeatVehicle) e).passengers();
        }
        return e.riddenByEntity == null ? java.util.Collections.<Entity>emptyList()
            : java.util.Collections.singletonList(e.riddenByEntity);
    }

    /** An entity's equipment in 26.3's slot: hands, armor, body (a wolf's armor). */
    static ItemStack equipment(Entity e, String slot) {
        if (!(e instanceof EntityLivingBase)) {
            return null;
        }
        EntityLivingBase l = (EntityLivingBase) e;
        switch (slot) {
            case "mainhand":
                return l.getHeldItem();
            case "offhand":
                if (e instanceof EntityPlayer) {
                    return ModernHands.getOffhand((EntityPlayer) e);
                }
                return e instanceof OffhandMob ? ((OffhandMob) e).getOffhand() : null;
            case "feet":
                return l.getEquipmentInSlot(1);
            case "legs":
                return l.getEquipmentInSlot(2);
            case "chest":
                return l.getEquipmentInSlot(3);
            case "head":
                return l.getEquipmentInSlot(4);
            case "body":
                if (e instanceof EntityWolf) {
                    return WolfArmor.get((EntityWolf) e);
                }
                return null;
            default:
                return null;
        }
    }

    /** A mob's variant by 26.3's name: the mod's cat and frog, 1.7.10's wolf's (entity/Wolves). */
    static String variant(Entity e, String kind) {
        switch (kind) {
            case "cat":
                return e instanceof EntityCat ? EntityCat.VARIANTS[((EntityCat) e).getVariant()] : null;
            case "frog":
                return e instanceof EntityFrog ? EntityFrog.VARIANTS[((EntityFrog) e).getVariant()] : null;
            case "wolf":
                return e instanceof EntityWolf ? com.futureold.entity.Wolves.VARIANTS[com.futureold.entity.Wolves.variant((EntityWolf) e)]
                    : null;
            default:
                return null;
        }
    }

    /**
     * PlayerPredicate's looking_at: the entity the player's look hits first within 100 blocks
     * (ProjectileUtil.getEntityHitResult, by each entity's box grown by its pick radius), if the player can see it.
     */
    static Entity lookingAt(EntityPlayer player) {
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.boundingBox.minY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLook(1.0F);
        Vec3 end = eye.addVector(look.xCoord * 100.0, look.yCoord * 100.0, look.zCoord * 100.0);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            Math.min(eye.xCoord, end.xCoord),
            Math.min(eye.yCoord, end.yCoord),
            Math.min(eye.zCoord, end.zCoord),
            Math.max(eye.xCoord, end.xCoord),
            Math.max(eye.yCoord, end.yCoord),
            Math.max(eye.zCoord, end.zCoord))
            .expand(1.0, 1.0, 1.0);
        Entity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Object o : player.worldObj.getEntitiesWithinAABBExcludingEntity(player, box)) {
            Entity t = (Entity) o;
            if (!t.canBeCollidedWith()) {
                // EntitySelector.CAN_BE_PICKED: not items, orbs, seats
                continue;
            }
            float r = t.getCollisionBorderSize();
            AxisAlignedBB tb = t.boundingBox.expand(r, r, r);
            MovingObjectPosition hit = tb.calculateIntercept(eye, end);
            double d;
            if (tb.isVecInside(eye)) {
                d = 0.0;
            } else if (hit != null) {
                d = eye.squareDistanceTo(hit.hitVec);
            } else {
                continue;
            }
            if (d < bestSq) {
                bestSq = d;
                best = t;
            }
        }
        return best != null && player.canEntityBeSeen(best) ? best : null;
    }

    // ------------------------------------------------------------------ locations and blocks

    /** LocationPredicate at a place of a world. */
    public static boolean location(JsonObject p, World w, double x, double y, double z) {
        if (p == null) {
            return true;
        }
        if (w == null) {
            return false;
        }
        if (p.has("position")) {
            JsonObject pos = p.getAsJsonObject("position");
            // 26.3's y (a world kept above it: compat/Height.shift; fall_from_world_height, trade_at_world_height)
            if (!range(pos.get("x"), x) || !range(pos.get("y"), com.futureold.compat.Height.to26(w, y)) || !range(pos.get("z"), z)) {
                return false;
            }
        }
        if (p.has("dimension") && !p.get("dimension")
            .getAsString()
            .equals(dimension(w))) {
            return false;
        }
        int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
        if (p.has("biomes") && !contains(p.getAsJsonArray("biomes"), Biomes26.name(w, bx, by, bz))) {
            return false;
        }
        if (p.has("structures") && !Structures.at(w, bx, by, bz, strings(p.getAsJsonArray("structures")))) {
            return false;
        }
        if (p.has("block") && !block(p.getAsJsonObject("block"), w, bx, by, bz)) {
            return false;
        }
        return !p.has("smokey") || BlockCampfire.isSmokeyPos(w, bx, by, bz) == p.get("smokey")
            .getAsBoolean();
    }

    /** 26.3's name of a dimension (other dimensions have none of these). */
    public static String dimension(World w) {
        switch (w.provider.dimensionId) {
            case 0:
                return "overworld";
            case -1:
                return "the_nether";
            case 1:
                return "the_end";
            default:
                return "futureold:dimension_" + w.provider.dimensionId;
        }
    }

    /**
     * BlockPredicate: the block's 26.3 name and its state (item/DebugStates by its meta), and what the world keeps
     * of the state elsewhere: waterlogged (waterlog/Waterlog), a vault's ominous (its tile).
     */
    public static boolean block(JsonObject p, World w, int x, int y, int z) {
        if (p == null) {
            return true;
        }
        Block b = w.getBlock(x, y, z);
        int meta = w.getBlockMetadata(x, y, z);
        DebugStates.Table t = DebugStates.of(b);
        DebugStates.State s = t == null ? null : t.state(meta);
        if (s == null) {
            return false;
        }
        if (p.has("blocks") && !contains(p.getAsJsonArray("blocks"), s.name)) {
            return false;
        }
        if (p.has("state")) {
            for (Map.Entry<String, JsonElement> e : p.getAsJsonObject("state")
                .entrySet()) {
                String want = e.getValue()
                    .getAsString();
                String have;
                switch (e.getKey()) {
                    case "waterlogged":
                        have = String.valueOf(Waterlog.isWaterlogged(w, x, y, z));
                        break;
                    case "ominous": {
                        TileEntity te = w.getTileEntity(x, y, z);
                        have = te instanceof Vault ? String.valueOf(((Vault) te).isOminous())
                            : s.props.get("ominous");
                        break;
                    }
                    default:
                        have = s.props.get(e.getKey());
                }
                if (!want.equals(have)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * A block condition (location_check with its offset, match_tool, match_block, and all, any, not of them) at a
     * block, with the tool used.
     */
    public static boolean blockCondition(JsonObject c, World w, int x, int y, int z, ItemStack tool) {
        if (c == null) {
            return true;
        }
        if (c.has("all")) {
            for (JsonElement t : c.getAsJsonArray("all")) {
                if (!blockCondition(t.getAsJsonObject(), w, x, y, z, tool)) {
                    return false;
                }
            }
            return true;
        }
        if (c.has("any")) {
            for (JsonElement t : c.getAsJsonArray("any")) {
                if (blockCondition(t.getAsJsonObject(), w, x, y, z, tool)) {
                    return true;
                }
            }
            return false;
        }
        if (c.has("not")) {
            return !blockCondition(c.getAsJsonObject("not"), w, x, y, z, tool);
        }
        if (c.has("tool")) {
            return item(c.getAsJsonObject("tool"), tool);
        }
        if (c.has("location")) {
            int dx = 0, dy = 0, dz = 0;
            if (c.has("offset")) {
                JsonArray o = c.getAsJsonArray("offset");
                dx = o.get(0)
                    .getAsInt();
                dy = o.get(1)
                    .getAsInt();
                dz = o.get(2)
                    .getAsInt();
            }
            // location_check: the block's middle
            return location(c.getAsJsonObject("location"), w, x + dx + 0.5, y + dy + 0.5, z + dz + 0.5);
        }
        return block(c, w, x, y, z);
    }

    // ------------------------------------------------------------------ damage and effects

    /** DamageSourcePredicate: its tags (1.7.10's kinds of damage), its direct entity and its source. */
    public static boolean damageSource(JsonObject p, DamageSource src, EntityPlayer from) {
        if (p == null) {
            return true;
        }
        if (src == null) {
            return false;
        }
        if (p.has("tags")) {
            for (JsonElement el : p.getAsJsonArray("tags")) {
                JsonObject t = el.getAsJsonObject();
                if (damageTag(
                    src,
                    t.get("id")
                        .getAsString())
                    != t.get("expected")
                        .getAsBoolean()) {
                    return false;
                }
            }
        }
        if (p.has("direct_entity") && !entity(p.getAsJsonObject("direct_entity"), src.getSourceOfDamage(), from)) {
            return false;
        }
        if (p.has("source_entity") && !entity(p.getAsJsonObject("source_entity"), src.getEntity(), from)) {
            return false;
        }
        return !p.has("is_direct") || (src.getEntity() != null && src.getEntity() == src.getSourceOfDamage()) == p
            .get("is_direct")
            .getAsBoolean();
    }

    /** A damage type tag of 26.3 as 1.7.10's damage source tells it. */
    static boolean damageTag(DamageSource src, String tag) {
        switch (tag) {
            case "is_projectile":
                return src.isProjectile();
            case "is_explosion":
                return src.isExplosion();
            case "is_fire":
                return src.isFireDamage();
            case "is_fall":
                return src == DamageSource.fall;
            case "bypasses_armor":
                return src.isUnblockable();
            case "is_player_attack":
                return "player".equals(src.damageType);
            case "is_lightning":
                return "lightningBolt".equals(src.damageType);
            case "mace_smash":
                return "mace_smash".equals(src.damageType);
            default:
                return false;
        }
    }

    /** DamagePredicate: damage dealt (before armor), taken, whether a shield blocked it, its source. */
    public static boolean damage(JsonObject p, float dealt, float taken, boolean blocked, DamageSource src,
        EntityPlayer from) {
        if (p == null) {
            return true;
        }
        if (!range(p.get("dealt"), dealt) || !range(p.get("taken"), taken)) {
            return false;
        }
        if (p.has("blocked") && p.get("blocked")
            .getAsBoolean() != blocked) {
            return false;
        }
        return damageSource(p.getAsJsonObject("type"), src, from);
    }

    /** MobEffectsPredicate: each effect active, of its amplifier and duration. */
    public static boolean effects(JsonObject p, EntityLivingBase e) {
        if (p == null) {
            return true;
        }
        for (Map.Entry<String, JsonElement> en : p.entrySet()) {
            Potion potion = Effects26.byName(en.getKey());
            PotionEffect active = potion == null ? null : e.getActivePotionEffect(potion);
            if (active == null) {
                return false;
            }
            JsonObject r = en.getValue()
                .getAsJsonObject();
            if (!range(r.get("amplifier"), active.getAmplifier()) || !range(r.get("duration"), active.getDuration())) {
                return false;
            }
        }
        return true;
    }
}
