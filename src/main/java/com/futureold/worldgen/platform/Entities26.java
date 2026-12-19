package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import com.futureold.FutureOld;
import com.futureold.block.TrialSpawners;
import com.futureold.entity.Villagers;
import com.futureold.item.ModItems;
import com.futureold.worldgen.nbt.ByteArrayTag;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.nbt.IntArrayTag;
import com.futureold.worldgen.nbt.ListTag;
import com.futureold.worldgen.nbt.NumericTag;
import com.futureold.worldgen.nbt.Tag;
import com.futureold.worldgen.world.entity.Mob;

/**
 * The mobs of a chunk of the world "Default (26.3)" that generation placed (a village's villagers, cats, animals, its
 * iron golem, an abandoned camp's cushions, a mineshaft's chest minecarts, a swamp hut's witch and cat, an igloo's
 * villager and zombie villager, a woodland mansion's evokers, vindicators and allays (a structure's raider is never a
 * patrol leader); ChunkAccess.addEntity, as 26.3's ProtoChunk
 * keeps them as saved tags).
 * 26.3 makes them when the chunk becomes full; here when it is in the world (ChunkEvent.Load,
 * {@link ChunkProvider26.Wake}): their finalizeSpawn reads the world around them, which before would make the chunk
 * again.
 * <p>
 * A mob is made by its 26.3 id as a trial spawner's (block/TrialSpawners.create: the mod's egg, else 1.7.10's name;
 * an armor stand and a cushion the mod's: {@link #MOD_ENTITIES}), its tag over its own; the one placed with
 * finalizeSpawn (StructureTemplate's finalizeEntities: Mob.FINALIZE_TAG) gets 1.7.10's onSpawnWithEgg, a villager only
 * 26.3's finalizeVillagerType (the mod's egg spawning makes it unemployed: a template's nitwit stays one).
 * <p>
 * A chest minecart is 1.7.10's; it keeps its loot table (26.3's {@code LootTable}, {@code LootTableSeed}) until it is
 * first opened or its slots used, as a chest (block/LootContainers, which makes its exploration maps then).
 */
final class Entities26 {

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("futureold-worldgen");

    private Entities26() {}

    /** The saved tags of the mobs generation placed in a finished chunk (worker thread), or null. */
    static List<CompoundTag> of(com.futureold.worldgen.world.level.chunk.ChunkAccess chunk) {
        List<CompoundTag> entities = chunk.getEntities();
        synchronized (entities) {
            return entities.isEmpty() ? null : new ArrayList<>(entities);
        }
    }

    /**
     * The mobs' tags as 1.7.10's (kept with the chunk until they are in the world: ChunkProvider26), their positions
     * moved up from 26.3's y to the world's by {@code shift} (Height.shift).
     */
    static List<NBTTagCompound> toNbt(List<CompoundTag> tags, int shift) {
        List<NBTTagCompound> out = new ArrayList<>(tags.size());
        for (CompoundTag tag : tags) {
            out.add(shifted(toNbt(tag), shift));
        }
        return out;
    }

    /**
     * A tag's positions moved up by {@code shift}: its Pos and an item frame's block_pos (what make and itemFrame read;
     * a mob's home or sleeping place is set by the mob itself in the world).
     */
    static NBTTagCompound shifted(NBTTagCompound tag, int shift) {
        if (shift == 0) {
            return tag;
        }
        if (tag.hasKey("Pos", 9)) {
            NBTTagList pos = tag.getTagList("Pos", 6);
            if (pos.tagCount() == 3) {
                NBTTagList moved = new NBTTagList();
                moved.appendTag(new net.minecraft.nbt.NBTTagDouble(pos.func_150309_d(0)));
                moved.appendTag(new net.minecraft.nbt.NBTTagDouble(pos.func_150309_d(1) + shift));
                moved.appendTag(new net.minecraft.nbt.NBTTagDouble(pos.func_150309_d(2)));
                tag.setTag("Pos", moved);
            }
        }
        if (tag.hasKey("block_pos", 11)) {
            int[] p = tag.getIntArray("block_pos");
            if (p.length == 3) {
                tag.setIntArray("block_pos", new int[] { p[0], p[1] + shift, p[2] });
            }
        }
        return tag;
    }

    /** Puts the mobs into the world, the chunk in it (server thread). */
    static void spawn(World world, Chunk chunk, List<NBTTagCompound> tags) {
        for (NBTTagCompound tag : tags) {
            try {
                Entity e = make(world, tag);
                if (e == null) {
                    LOG.warn("26.3 world: no entity for {} in chunk {}, {}", tag.getString("id"), chunk.xPosition, chunk.zPosition);
                    continue;
                }
                // as Chunk.onChunkLoad adds its saved entities (no lookup of the chunk, which is being loaded)
                chunk.addEntity(e);
                world.addLoadedEntities(java.util.Collections.singletonList(e));
            } catch (RuntimeException ex) {
                LOG.warn("26.3 world: the entity {} in chunk {}, {} failed", tag.getString("id"), chunk.xPosition,
                    chunk.zPosition, ex);
            }
        }
    }

    /** Puts the mobs placed in a loaded world into it (/place: LiveLevel26, 26.3's y {@code shift} below the world's). */
    static void spawnLive(World world, List<CompoundTag> tags, int shift) {
        for (CompoundTag tag : tags) {
            try {
                Entity e = make(world, shifted(toNbt(tag), shift));
                if (e == null) {
                    LOG.warn("/place: no entity for {}", tag.getStringOr("id", "?"));
                } else {
                    world.spawnEntityInWorld(e);
                }
            } catch (RuntimeException ex) {
                LOG.warn("/place: the entity {} failed", tag.getStringOr("id", "?"), ex);
            }
        }
    }

    /** The mob of a saved tag, where the tag puts it (finalized if placed so), or null. */
    private static Entity make(World world, NBTTagCompound nbt) {
        Entity e = create(world, nbt);
        if (e == null) {
            return null;
        }
        NBTTagList pos = nbt.getTagList("Pos", 6);
        NBTTagList rot = nbt.getTagList("Rotation", 5);
        if (!(e instanceof net.minecraft.entity.EntityHanging)) {
            // (a frame is placed by the block it hangs on: itemFrame)
            e.setLocationAndAngles(pos.func_150309_d(0), pos.func_150309_d(1), pos.func_150309_d(2), rot.func_150308_e(0),
                rot.func_150308_e(1));
        }
        if (e instanceof net.minecraft.entity.item.EntityEnderCrystal) {
            // 1.7.10's crystal is placed at the block that holds it (its posY a block up: entity/EndCrystal.at), 26.3's
            // at its feet, on top of it
            e.setLocationAndAngles(e.posX, pos.func_150309_d(1) - 1.0D, e.posZ, e.rotationYaw, e.rotationPitch);
        }
        if (nbt.hasKey(Mob.FINALIZE_TAG)) {
            finalizeSpawn(e, nbt);
        }
        if (e instanceof IInventory inventory && world instanceof net.minecraft.world.WorldServer server) {
            // its loot's exploration maps, where it is
            BlockEntities26.explore(server, inventory, e.posX, e.posY, e.posZ);
        }
        return e;
    }

    /** The mod's entities that are not mobs (no egg) by 26.3's id: their name and the keys of 26.3's tag they read. */
    private static final Map<String, String[]> MOD_ENTITIES = Map.of(
        "minecraft:armor_stand", new String[] { "armor_stand", "Invisible", "NoBasePlate", "ShowArms", "Small", "Invulnerable" },
        "minecraft:cushion", new String[] { "cushion", "color" });

    private static Entity create(World world, NBTTagCompound tag) {
        if ("minecraft:chest_minecart".equals(tag.getString("id"))) {
            return chestMinecart(world, tag);
        }
        if ("minecraft:end_crystal".equals(tag.getString("id"))) {
            return endCrystal(world, tag);
        }
        if ("minecraft:item_frame".equals(tag.getString("id"))) {
            return itemFrame(world, tag);
        }
        String[] mod = MOD_ENTITIES.get(tag.getString("id"));
        if (mod != null) {
            Entity e = EntityList.createEntityByName(FutureOld.MOD_ID + "." + mod[0], world);
            if (e != null) {
                NBTTagCompound own = new NBTTagCompound();
                e.writeToNBT(own);
                for (int i = 1; i < mod.length; i++) {
                    if (tag.hasKey(mod[i])) {
                        own.setTag(mod[i], tag.getTag(mod[i]).copy());
                    }
                }
                e.readFromNBT(own);
            }
            equip(e, tag);
            return e;
        }
        Entity e = TrialSpawners.create(world, offers(tag));
        equip(e, tag);
        return e;
    }

    /**
     * A merchant's trades of 26.3 (a template's villager's {@code Offers}: the igloo's cleric) with their stacks
     * ({@code buy}, {@code buyB}, {@code sell}: {id, count}) as 1.7.10's saved stacks, which the mod's villager reads;
     * a trade of an item the game has not goes. The tag itself without trades.
     */
    private static NBTTagCompound offers(NBTTagCompound tag) {
        if (!tag.hasKey("Offers", 10)) {
            return tag;
        }
        NBTTagCompound out = (NBTTagCompound) tag.copy();
        NBTTagList recipes = out.getCompoundTag("Offers").getTagList("Recipes", 10);
        NBTTagList kept = new NBTTagList();
        for (int i = 0; i < recipes.tagCount(); i++) {
            NBTTagCompound recipe = recipes.getCompoundTagAt(i);
            boolean ok = true;
            for (String key : new String[] { "buy", "buyB", "sell" }) {
                if (!recipe.hasKey(key, 10) || !recipe.getCompoundTag(key).hasKey("id", 8)) {
                    continue;
                }
                NBTTagCompound item = recipe.getCompoundTag(key);
                ItemStack stack = stack(item.getString("id"), item.hasKey("count") ? Math.max(1, item.getInteger("count")) : 1);
                if (stack == null) {
                    ok = false;
                    break;
                }
                recipe.setTag(key, stack.writeToNBT(new NBTTagCompound()));
            }
            if (ok) {
                kept.appendTag(recipe);
            }
        }
        out.getCompoundTag("Offers").setTag("Recipes", kept);
        return out;
    }

    /**
     * 1.7.10's chest minecart of 26.3's (MineshaftPieces' createChest), keeping its loot table and seed until it is
     * first opened or used (ContainerEntity.unpackChestVehicleLootTable: block/LootContainers).
     */
    private static Entity chestMinecart(World world, NBTTagCompound tag) {
        EntityMinecartChest cart = new EntityMinecartChest(world);
        com.futureold.block.LootContainers.read((com.futureold.block.LootContainers.Holder) cart, tag);
        return cart;
    }

    /**
     * 1.7.10's end crystal of 26.3's (an End spike's: EndSpikeFeature), with what the mod's crystal adds read from the
     * same keys (its beam target, base, invulnerability: mixins/early/MixinEntityEnderCrystal).
     */
    private static Entity endCrystal(World world, NBTTagCompound tag) {
        net.minecraft.entity.item.EntityEnderCrystal crystal = new net.minecraft.entity.item.EntityEnderCrystal(world);
        NBTTagCompound own = new NBTTagCompound();
        crystal.writeToNBT(own);
        for (String key : new String[] { "beam_target", "ShowBottom", "Invulnerable" }) {
            if (tag.hasKey(key)) {
                own.setTag(key, tag.getTag(key).copy());
            } else {
                own.removeTag(key);
            }
        }
        crystal.readFromNBT(own);
        return crystal;
    }

    /**
     * 1.7.10's item frame of 26.3's (an End city ship's elytra: EndCityPieces): 26.3's "block_pos" is the frame's own
     * block and "Facing" the side it faces (3D value), 1.7.10's frame is made on the block behind it with its side
     * (0 south, 1 west, 2 north, 3 east); a frame on a floor or ceiling, which 1.7.10's has not, is not made.
     */
    private static Entity itemFrame(World world, NBTTagCompound tag) {
        int[] pos = tag.getIntArray("block_pos");
        int facing = tag.getByte("Facing");
        int side = switch (facing) {
            case 2 -> 2;
            case 3 -> 0;
            case 4 -> 1;
            case 5 -> 3;
            default -> -1;
        };
        if (pos.length != 3 || side < 0) {
            return null;
        }
        int[][] step = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };
        net.minecraft.entity.item.EntityItemFrame frame = new net.minecraft.entity.item.EntityItemFrame(world,
            pos[0] - step[side][0], pos[1], pos[2] - step[side][1], side);
        if (tag.hasKey("Item", 10)) {
            NBTTagCompound item = tag.getCompoundTag("Item");
            ItemStack stack = stack(item.getString("id"), Math.max(1, item.getInteger("count")));
            if (stack != null) {
                frame.setDisplayedItem(stack);
            }
        }
        return frame;
    }

    /** 26.3's equipment (mainhand, feet, legs, chest, head) as 1.7.10's slots. */
    private static void equip(Entity e, NBTTagCompound tag) {
        if (!(e instanceof EntityLivingBase living) || !tag.hasKey("equipment", 10)) {
            return;
        }
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        String[] slots = { "mainhand", "feet", "legs", "chest", "head" };
        for (int i = 0; i < slots.length; i++) {
            if (equipment.hasKey(slots[i], 10)) {
                NBTTagCompound item = equipment.getCompoundTag(slots[i]);
                ItemStack stack = stack(item.getString("id"), Math.max(1, item.getInteger("count")));
                if (stack != null) {
                    living.setCurrentItemOrArmor(i, stack);
                }
            }
        }
    }

    /** A 26.3 item by its id (the mod's, else 1.7.10's by the same name), or null. */
    static ItemStack stack(String id, int count) {
        String path = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        ItemStack mod = ModItems.stack(path, count);
        if (mod != null) {
            return mod;
        }
        Object item = Item.itemRegistry.getObject(id);
        return item instanceof Item i ? new ItemStack(i, count) : null;
    }

    /** Mob.finalizeSpawn with EntitySpawnReason.STRUCTURE. */
    private static void finalizeSpawn(Entity e, NBTTagCompound tag) {
        if (e instanceof EntityVillager v) {
            // Villager.finalizeSpawn: finalizeVillagerType (the template's tag has no VillagerDataFinalized)
            Villagers.setFinalized(v, tag.getBoolean("VillagerDataFinalized"));
            Villagers.finalizeType(v);
        } else if (e instanceof EntityLiving living) {
            if (e instanceof com.futureold.entity.EntityModRaider raider && "STRUCTURE".equals(tag.getString(Mob.FINALIZE_TAG))) {
                // a structure's raider (a woodland mansion's vindicator, evoker) is never a patrol leader
                raider.setSpawnReason(com.futureold.entity.EntityModRaider.SpawnReason.STRUCTURE);
            }
            if (e instanceof com.futureold.entity.EntityDrowned drowned && "STRUCTURE".equals(tag.getString(Mob.FINALIZE_TAG))) {
                // Drowned.finalizeSpawn's STRUCTURE (an ocean ruin's): it may ride a zombie nautilus
                drowned.setStructureSpawn();
            }
            living.onSpawnWithEgg(null);
            TrialSpawners.finishSpawn(e, tag);
        }
    }

    // ---- the worldgen's tag as 1.7.10's ----

    static NBTTagCompound toNbt(CompoundTag tag) {
        NBTTagCompound out = new NBTTagCompound();
        for (Map.Entry<String, Tag> e : tag.entrySet()) {
            NBTBase v = toNbt(e.getValue());
            if (v != null) {
                out.setTag(e.getKey(), v);
            }
        }
        return out;
    }

    private static NBTBase toNbt(Tag tag) {
        switch (tag.getId()) {
            case Tag.TAG_BYTE:
                return new NBTTagByte(((NumericTag) tag).byteValue());
            case Tag.TAG_SHORT:
                return new NBTTagShort(((NumericTag) tag).shortValue());
            case Tag.TAG_INT:
                return new NBTTagInt(((NumericTag) tag).intValue());
            case Tag.TAG_LONG:
                return new NBTTagLong(((NumericTag) tag).longValue());
            case Tag.TAG_FLOAT:
                return new NBTTagFloat(((NumericTag) tag).floatValue());
            case Tag.TAG_DOUBLE:
                return new NBTTagDouble(((NumericTag) tag).doubleValue());
            case Tag.TAG_BYTE_ARRAY:
                return new NBTTagByteArray(((ByteArrayTag) tag).getAsByteArray().clone());
            case Tag.TAG_STRING:
                return new NBTTagString(tag.asString().orElse(""));
            case Tag.TAG_INT_ARRAY:
                return new NBTTagIntArray(((IntArrayTag) tag).getAsIntArray().clone());
            case Tag.TAG_COMPOUND:
                return toNbt((CompoundTag) tag);
            case Tag.TAG_LIST: {
                NBTTagList list = new NBTTagList();
                for (Tag t : (ListTag) tag) {
                    NBTBase v = toNbt(t);
                    // 1.7.10's list holds one type; 26.3's mixed list (an empty compound among others) the same
                    if (v != null && (list.tagCount() == 0 || list.func_150303_d() == v.getId())) {
                        list.appendTag(v);
                    }
                }
                return list;
            }
            default:
                // a long array: 1.7.10 has none
                return null;
        }
    }
}
