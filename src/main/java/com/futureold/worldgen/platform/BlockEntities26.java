package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.block.BlockBeehive;
import com.futureold.block.BlockBrushable;
import com.futureold.block.BlockDecoratedPot;
import com.futureold.block.OminousBanner;
import com.futureold.block.TrialSpawners;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.level.block.AbstractSkullBlock;
import com.futureold.worldgen.world.level.block.SkullBlock;
import com.futureold.worldgen.world.level.block.entity.BlockEntity;
import com.futureold.worldgen.world.level.block.entity.BrushableBlockEntity;
import com.futureold.worldgen.world.level.block.entity.RandomizableContainerBlockEntity;
import com.futureold.worldgen.world.level.block.entity.SkullBlockEntity;
import com.futureold.worldgen.world.level.block.entity.SpawnerBlockEntity;
import com.futureold.worldgen.world.level.block.entity.vault.VaultBlockEntity;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;

/**
 * The tile entities of a chunk of the world "Default (26.3)". Its sections are written directly (ChunkProvider26), so
 * 1.7.10 makes no tile entity for them: every block that has one (a sculk sensor, a shrieker, a chest, a spawner) gets
 * it when the chunk is assembled, before it is in the world, with what 26.3's generation wrote into its block entity
 * ({@link BlockEntity}: the loot table of a container or of suspicious sand, a spawner's mob, a nest's bees, a structure template's data).
 * <p>
 * A template's data goes over the tile's own saved tag (the mod's tiles read 26.3's keys: a trial spawner's configs by
 * name, a vault's config, a pot's sherds, a banner's layers and the ominous banner's name as its mark), its items as
 * 1.7.10's ({@link #item}); a head's rotation and kind, of 26.3's block, as its tile's ({@link #skull}); a vault's ominous, a property of
 * 26.3's block, as its tile's. Not through the tiles' setters (TrialSpawner.setConfigs, Vault.setOminous): they mark
 * the tile changed through the world, which would make the chunk again.
 * <p>
 * A container's loot table and seed go into its tile entity by NBT (26.3's "LootTable", "LootTableSeed"), and are
 * rolled as 26.3 rolls them, when the container is first opened or its slots used (block/LootContainers: LootTable.fill
 * with the table's seed, shuffled into random slots, stacks split — {@link #loot} — over the generator's tables,
 * block/TrialSpawners.roll, trial_spawners.json; the player opening it gets player_generates_container_loot). By NBT:
 * the tile entity's own setters would mark the chunk dirty through the world, which has not the chunk yet (and would
 * make it again). A container that keeps no table (a decorated pot) gets its loot rolled here; its exploration maps
 * are made when the chunk is in the world ({@link #explore(net.minecraft.world.WorldServer, Chunk)}). A mineshaft's
 * chest minecart keeps its table the same way (Entities26).
 */
public final class BlockEntities26 {

    private BlockEntities26() {}

    /** What generation wrote into a block entity, by the position's key ({@link #key}). */
    static final class Gen {

        final String lootTable;
        final long lootSeed;
        final String entity;
        /** A structure template's data of the block (26.3's), or null. */
        final CompoundTag data;
        /** A vault's ominous (26.3's block state). */
        final boolean ominous;

        Gen(String lootTable, long lootSeed, String entity, CompoundTag data, boolean ominous) {
            this.lootTable = lootTable;
            this.lootSeed = lootSeed;
            this.entity = entity;
            this.data = data;
            this.ominous = ominous;
        }
    }

    /** A position in a chunk: y << 8 | z << 4 | x (y absolute). */
    static int key(int x, int y, int z) {
        return y << 8 | (z & 15) << 4 | x & 15;
    }

    /** The data of the chunk's block entities that generation filled (worker thread, the chunk finished), or null. */
    static Map<Integer, Gen> of(ChunkAccess chunk) {
        Map<BlockPos, BlockEntity> entities = chunk.blockEntities();
        if (entities.isEmpty()) {
            return null;
        }
        Map<Integer, Gen> out = new HashMap<>();
        for (BlockEntity e : entities.values()) {
            BlockPos p = e.getBlockPos();
            String lootTable = null;
            long seed = 0;
            String entity = null;
            if (e instanceof RandomizableContainerBlockEntity c && c.getLootTable() != null) {
                lootTable = c.getLootTable().identifier().toString();
                seed = c.getLootTableSeed();
            } else if (e instanceof BrushableBlockEntity b && b.getLootTable() != null) {
                lootTable = b.getLootTable().identifier().toString();
                seed = b.getLootTableSeed();
            } else if (e instanceof SpawnerBlockEntity s && s.getEntityType() != null) {
                entity = s.getEntityType().id();
            }
            boolean ominous = e instanceof VaultBlockEntity v && v.ominous();
            CompoundTag data = e instanceof SkullBlockEntity ? skull(e) : e.data();
            if (lootTable != null || entity != null || data != null || ominous) {
                out.put(key(p.getX(), p.getY(), p.getZ()), new Gen(lootTable, seed, entity, data, ominous));
            }
        }
        return out.isEmpty() ? null : out;
    }

    /** 1.7.10's head kinds (TileEntitySkull's SkullType) by 26.3's. */
    private static final List<SkullBlock.Types> SKULL_TYPES = List.of(SkullBlock.Types.SKELETON,
        SkullBlock.Types.WITHER_SKELETON, SkullBlock.Types.ZOMBIE, SkullBlock.Types.PLAYER, SkullBlock.Types.CREEPER);

    /**
     * A head's data for its tile: 26.3 keeps a head's rotation on the floor in the block state, 1.7.10 in the tile
     * ({@code Rot}, with the kind, {@code SkullType}; the meta says only floor or which wall). Null for a head 1.7.10
     * has not (a piglin's, a dragon's: the mod's blocks).
     */
    private static CompoundTag skull(BlockEntity e) {
        com.futureold.worldgen.world.level.block.state.BlockState state = e.getBlockState();
        int type = state.getBlock() instanceof AbstractSkullBlock s ? SKULL_TYPES.indexOf(s.getType()) : -1;
        if (type < 0) {
            return e.data();
        }
        CompoundTag data = e.data() == null ? new CompoundTag() : e.data().copy();
        data.putByte("SkullType", (byte) type);
        if (state.hasProperty(SkullBlock.ROTATION)) {
            data.putByte("Rot", (byte) (int) state.getValue(SkullBlock.ROTATION));
        }
        return data;
    }

    /**
     * Makes the tile entities of the blocks at these positions ({@link #key}, 26.3's y) in the chunk not yet in the
     * world (server thread), with the generation's data; the world keeps them {@code shift} higher (Height.shift).
     */
    static void place(World world, Chunk chunk, int[] positions, Map<Integer, Gen> gens, int shift) {
        for (int k : positions) {
            int x = k & 15, z = k >> 4 & 15, y = (k >> 8) + shift;
            Block block = chunk.getBlock(x, y, z);
            int meta = chunk.getBlockMetadata(x, y, z);
            if (!block.hasTileEntity(meta)) {
                continue;
            }
            TileEntity te = block.createTileEntity(world, meta);
            if (te == null) {
                continue;
            }
            // Chunk.setTileEntity, not World's: the chunk is not the world's yet
            chunk.func_150812_a(x, y, z, te);
            if (te instanceof net.minecraft.tileentity.TileEntityFlowerPot pot) {
                // a potted plant: LegacyStates.special
                ItemStack plant = LegacyStates.pottedPlant(meta);
                if (plant != null) {
                    pot.func_145964_a(plant.getItem(), plant.getItemDamage());
                }
            }
            Gen gen = gens == null ? null : gens.get(k);
            if (gen != null) {
                apply(te, gen, gen.lootTable == null ? null : biome(world, chunk, x, y, z));
            }
        }
    }

    /**
     * The generation's data into the tile entity of a block of a loaded world (/place: LiveLevel26, server thread, the
     * block put there already): the world made its tile entity, or kept it if the block is the same (its saved tag
     * then gets the data, a container's loot its whole inventory), and is told it changed.
     */
    static void applyLive(World world, int x, int y, int z, Gen gen) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te == null) {
            return;
        }
        apply(te, gen, gen.lootTable == null ? null : com.futureold.advancement.Biomes26.name(world, x, y, z));
        if (world instanceof net.minecraft.world.WorldServer server) {
            explore(server, te);
        }
        te.markDirty();
        world.markBlockForUpdate(x, y, z);
    }

    /**
     * The exploration maps of the containers of a chunk in the world (ChunkProvider26.Wake, server thread): their
     * loot's exploration_map (an abandoned camp's secret chest) is made there, as 26.3 makes it where the container is
     * (TrialSpawners.explore: a search of structures, which reads the world); until then it is the stack's tag, saved
     * with the chunk.
     */
    static void explore(net.minecraft.world.WorldServer world, Chunk chunk) {
        for (Object o : chunk.chunkTileEntityMap.values()) {
            if (o instanceof IInventory && o instanceof TileEntity te) {
                explore(world, te);
            }
        }
    }

    private static void explore(net.minecraft.world.WorldServer world, TileEntity te) {
        if (te instanceof IInventory inventory) {
            explore(world, inventory, te.xCoord + 0.5D, te.yCoord + 0.5D, te.zCoord + 0.5D);
        }
    }

    /**
     * The exploration maps of a container in the world (a tile entity's, a chest minecart's: Entities26) at its place
     * (TrialSpawners.explore).
     */
    static void explore(net.minecraft.world.WorldServer world, IInventory inventory, double x, double y, double z) {
        if (com.futureold.block.LootContainers.pending(inventory)) {
            // its loot not rolled yet: reading its slots would roll it (block/LootContainers, which explores then)
            return;
        }
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (TrialSpawners.toExplore(stack)) {
                inventory.setInventorySlotContents(slot, TrialSpawners.explore(world, stack, x, y, z));
            }
        }
    }

    /**
     * 26.3's name of the biome at a block of a chunk not yet in the world (its quarts, Biomes3D, or its column's):
     * where a container's loot is rolled, for its entries' location_check (TrialSpawners.roll).
     */
    private static String biome(World world, Chunk chunk, int x, int y, int z) {
        int wx = (chunk.xPosition << 4) + x, wz = (chunk.zPosition << 4) + z;
        net.minecraft.world.biome.BiomeGenBase b = Biomes3D.at(world, wx, y, wz);
        if (b == null) {
            b = chunk.getBiomeGenForWorldCoords(x, z, world.getWorldChunkManager());
        }
        return com.futureold.advancement.Biomes26.name(b);
    }

    /** {@code biome}: 26.3's name of the biome at the block (a container's loot: TrialSpawners.roll), or null. */
    private static void apply(TileEntity te, Gen gen, String biome) {
        if (gen.data != null || gen.ominous) {
            load(te, gen);
        }
        if (gen.entity != null && te instanceof TileEntityMobSpawner spawner) {
            String name = TrialSpawners.entityName(gen.entity);
            if (name != null) {
                spawner.func_145881_a().setEntityName(name);
            }
        }
        if (gen.lootTable != null && (te instanceof BlockBrushable.Tile || te instanceof com.futureold.block.LootContainers.Holder)) {
            // suspicious sand or gravel: its table (archaeology.json) is rolled at the first stroke, as 26.3's; a
            // chest, barrel, dispenser...: when it is first opened or used (block/LootContainers); by NBT, not
            // setLootTable (it marks the chunk through the world)
            NBTTagCompound nbt = new NBTTagCompound();
            te.writeToNBT(nbt);
            nbt.setString("LootTable", gen.lootTable);
            nbt.setLong("LootTableSeed", gen.lootSeed);
            te.readFromNBT(nbt);
        } else if (gen.lootTable != null && te instanceof IInventory inventory) {
            ItemStack[] slots = loot(gen.lootTable, gen.lootSeed, inventory.getSizeInventory(), biome);
            NBTTagCompound nbt = new NBTTagCompound();
            te.writeToNBT(nbt);
            if (te instanceof BlockDecoratedPot.Tile) {
                // DecoratedPotBlockEntity: its one stack is "item"
                if (slots.length > 0 && slots[0] != null) {
                    nbt.setTag("item", slots[0].writeToNBT(new NBTTagCompound()));
                }
            } else {
                NBTTagList items = new NBTTagList();
                for (int slot = 0; slot < slots.length; slot++) {
                    if (slots[slot] != null) {
                        NBTTagCompound tag = new NBTTagCompound();
                        tag.setByte("Slot", (byte) slot);
                        slots[slot].writeToNBT(tag);
                        items.appendTag(tag);
                    }
                }
                nbt.setTag("Items", items);
            }
            te.readFromNBT(nbt);
        }
    }

    /** Keys of a template's data that are not the tile's (its place, its id; the loot table is rolled here). */
    private static final java.util.Set<String> NOT_LOADED = java.util.Set.of("id", "x", "y", "z", "LootTable", "LootTableSeed",
        "components", "allow_op_features");

    /** The ominous banner's item_name (Raid.getOminousBannerInstance). */
    private static final String OMINOUS_BANNER = "block.minecraft.ominous_banner";

    /** A template's data over the tile's saved tag (its items as 1.7.10's, a banner's layers), and a vault's ominous. */
    private static void load(TileEntity te, Gen gen) {
        NBTTagCompound nbt = new NBTTagCompound();
        te.writeToNBT(nbt);
        if (gen.data != null) {
            NBTTagCompound data = Entities26.toNbt(gen.data);
            for (Object k : data.func_150296_c()) {
                String key = (String) k;
                if (NOT_LOADED.contains(key)) {
                    continue;
                }
                NBTBase value = data.getTag(key);
                if ((key.equals("SpawnData") || key.equals("SpawnPotentials")) && te instanceof TileEntityMobSpawner) {
                    // a spawner's mob (a woodland mansion's spider): 26.3's {entity: {id}} as 1.7.10's EntityId; 26.3's
                    // weighted list would be read as entries without a mob
                    String name = key.equals("SpawnData")
                        ? TrialSpawners.entityName(data.getCompoundTag(key).getCompoundTag("entity").getString("id")) : null;
                    if (name != null) {
                        nbt.setString("EntityId", name);
                    }
                    continue;
                }
                if (key.equals("Items") && value instanceof NBTTagList list) {
                    // 26.3's container items: {Slot, id, count}
                    NBTTagList items = new NBTTagList();
                    for (int i = 0; i < list.tagCount(); i++) {
                        NBTTagCompound in = list.getCompoundTagAt(i);
                        NBTTagCompound out = item(in);
                        if (out != null) {
                            out.setByte("Slot", in.getByte("Slot"));
                            items.appendTag(out);
                        }
                    }
                    value = items;
                } else if (key.equals("item") && value instanceof NBTTagCompound one) {
                    // a decorated pot's stack
                    value = item(one);
                } else if (key.equals("patterns") && value instanceof NBTTagList patterns && te instanceof BlockBanner.Tile) {
                    // a banner's layers: 26.3's {pattern, color} as the mod's (BannerPatterns)
                    List<BannerPatterns.Layer> layers = new ArrayList<>();
                    for (int i = 0; i < patterns.tagCount(); i++) {
                        NBTTagCompound l = patterns.getCompoundTagAt(i);
                        String pattern = l.getString("pattern");
                        int color = java.util.Arrays.asList(BannerPatterns.COLOR_NAMES).indexOf(l.getString("color"));
                        layers.add(new BannerPatterns.Layer(pattern.substring(pattern.indexOf(':') + 1), Math.max(color, 0)));
                    }
                    BannerPatterns.write(nbt, layers);
                    continue;
                } else if ((key.equals("front_text") || key.equals("back_text")) && value instanceof NBTTagCompound text) {
                    // a sign's side (the igloo's arrows): 26.3's {messages, color, has_glowing_text} as the tile's
                    signText(te, nbt, key.equals("front_text"), text);
                    continue;
                } else if (key.equals("is_waxed") && te instanceof com.futureold.block.TileModSign) {
                    nbt.setBoolean("Waxed", data.getBoolean(key));
                    continue;
                } else if (key.equals("bees") && value instanceof NBTTagList bees && te instanceof BlockBeehive.Tile) {
                    // a bee nest's bees (BeehiveDecorator): the mod's bee by 1.7.10's entity name
                    for (int i = 0; i < bees.tagCount(); i++) {
                        bees.getCompoundTagAt(i).getCompoundTag("entity_data").setString("id", BlockBeehive.BEE);
                    }
                } else if (key.equals("sherds") && value instanceof NBTTagCompound sides) {
                    // a decorated pot's sides: back, left, right, front, each an item
                    NBTTagCompound out = new NBTTagCompound();
                    for (Object side : sides.func_150296_c()) {
                        NBTTagCompound s = item(sides.getCompoundTag((String) side));
                        if (s != null) {
                            out.setTag((String) side, s);
                        }
                    }
                    value = out;
                }
                if (value != null) {
                    nbt.setTag(key, value);
                }
            }
        }
        if (gen.ominous) {
            nbt.setBoolean("ominous", true);
        }
        if (te instanceof BlockBanner.Tile && gen.data != null && OMINOUS_BANNER.equals(gen.data.getCompoundOrEmpty("components")
            .getCompoundOrEmpty("minecraft:item_name").getStringOr("translate", ""))) {
            // the ominous banner's item_name (and rarity, tooltip_display): its mark in the tile (OminousBanner)
            nbt.setBoolean(OminousBanner.TAG, true);
        }
        te.readFromNBT(nbt);
    }

    /**
     * A sign's side of 26.3 ({@code messages}: text components, here their plain text; {@code color};
     * {@code has_glowing_text}) into its tile's tag: the mod's sign (both sides, color, glow), or 1.7.10's (the front's
     * four lines).
     */
    private static void signText(TileEntity te, NBTTagCompound nbt, boolean front, NBTTagCompound text) {
        NBTTagList messages = text.getTagList("messages", 10);
        if (messages.tagCount() == 0) {
            // a message as a string (a JSON component of older templates)
            messages = text.getTagList("messages", 8);
        }
        String[] lines = { "", "", "", "" };
        for (int i = 0; i < Math.min(4, messages.tagCount()); i++) {
            lines[i] = messages.func_150303_d() == 10 ? messages.getCompoundTagAt(i).getString("text")
                : plainText(messages.getStringTagAt(i));
        }
        if (te instanceof com.futureold.block.TileModSign) {
            NBTTagCompound side = new NBTTagCompound();
            for (int i = 0; i < 4; i++) {
                side.setString("Line" + i, lines[i]);
            }
            int color = java.util.Arrays.asList(BannerPatterns.COLOR_NAMES).indexOf(text.getString("color"));
            side.setByte("Color", (byte) (color < 0 ? com.futureold.block.TileModSign.BLACK : color));
            side.setBoolean("Glowing", text.getBoolean("has_glowing_text"));
            nbt.setTag(front ? "Front" : "Back", side);
        } else if (front && te instanceof net.minecraft.tileentity.TileEntitySign) {
            for (int i = 0; i < 4; i++) {
                nbt.setString("Text" + (i + 1), lines[i].length() > 15 ? lines[i].substring(0, 15) : lines[i]);
            }
        }
    }

    /** A text component written as JSON ({"text": ...} or a quoted string): its text; anything else as it is. */
    private static String plainText(String json) {
        try {
            com.google.gson.JsonElement e = new com.google.gson.JsonParser().parse(json);
            if (e.isJsonPrimitive()) {
                return e.getAsString();
            }
            if (e.isJsonObject() && e.getAsJsonObject().has("text")) {
                return e.getAsJsonObject().get("text").getAsString();
            }
        } catch (RuntimeException ignored) {
            // not JSON: the text itself
        }
        return json;
    }

    /**
     * A 26.3 item stack ({id, count}) as 1.7.10's saved stack, or null for an item the game has not. A potion (its
     * {@code potion_contents}: the igloo's splash potion of weakness) is the mod's (item/ModPotions).
     */
    private static NBTTagCompound item(NBTTagCompound tag) {
        int count = tag.hasKey("count") ? Math.max(1, tag.getInteger("count")) : 1;
        String id = tag.getString("id");
        String potion = tag.getCompoundTag("components").getCompoundTag("minecraft:potion_contents").getString("potion");
        ItemStack stack = null;
        if (!potion.isEmpty()) {
            stack = com.futureold.item.ModPotions.make(id.substring(id.indexOf(':') + 1), potion.substring(potion.indexOf(':') + 1), count);
        }
        if (stack == null) {
            stack = Entities26.stack(id, count);
        }
        if (stack != null) {
            // its enchantments (a woodland mansion's iron axe with Efficiency): {name: level}; one the game has not goes
            NBTTagCompound enchantments = tag.getCompoundTag("components").getCompoundTag("minecraft:enchantments");
            for (Object k : enchantments.func_150296_c()) {
                String name = (String) k;
                net.minecraft.enchantment.Enchantment e = com.futureold.trade.Enchantments26.byName(name.substring(name.indexOf(':') + 1));
                if (e != null) {
                    com.futureold.trade.Enchantments26.enchant(stack, e, enchantments.getInteger(name));
                }
            }
        }
        return stack == null ? null : stack.writeToNBT(new NBTTagCompound());
    }

    /**
     * A container's loot (a chest's, a chest minecart's: block/LootContainers; a decorated pot's), 26.3's LootTable.fill
     * with the table's seed over an empty container of the size (TrialSpawners.roll over the generator's tables): its
     * slots, null where empty.
     */
    public static ItemStack[] loot(String table, long seed, int size, String biome) {
        Random random = new Random(seed);
        // the biome where the container is: its entries' location_check is tested at the roll, as 26.3's
        return fill(size, TrialSpawners.roll(table, random, biome), random);
    }

    // LootTable.fill over an empty container of the size: its slots
    private static ItemStack[] fill(int size, List<ItemStack> itemStacks, Random random) {
        ItemStack[] slots = new ItemStack[size];
        List<Integer> availableSlots = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            availableSlots.add(i);
        }
        shuffle(availableSlots, random);
        shuffleAndSplitItems(itemStacks, availableSlots.size(), random);
        for (ItemStack itemStack : itemStacks) {
            if (availableSlots.isEmpty()) {
                break;
            }
            int slot = availableSlots.remove(availableSlots.size() - 1);
            if (itemStack != null && itemStack.stackSize > 0) {
                slots[slot] = itemStack;
            }
        }
        return slots;
    }

    private static void shuffleAndSplitItems(List<ItemStack> result, int availableSlots, Random random) {
        List<ItemStack> splittableItems = new ArrayList<>();
        Iterator<ItemStack> iterator = result.iterator();
        while (iterator.hasNext()) {
            ItemStack itemStack = iterator.next();
            if (itemStack == null || itemStack.stackSize <= 0) {
                iterator.remove();
            } else if (itemStack.stackSize > 1) {
                splittableItems.add(itemStack);
                iterator.remove();
            }
        }
        while (availableSlots - result.size() - splittableItems.size() > 0 && !splittableItems.isEmpty()) {
            ItemStack itemStack = splittableItems.remove(nextInt(random, 0, splittableItems.size() - 1));
            int remove = nextInt(random, 1, itemStack.stackSize / 2);
            ItemStack copy = itemStack.splitStack(remove);
            if (itemStack.stackSize > 1 && random.nextBoolean()) {
                splittableItems.add(itemStack);
            } else {
                result.add(itemStack);
            }
            if (copy.stackSize > 1 && random.nextBoolean()) {
                splittableItems.add(copy);
            } else {
                result.add(copy);
            }
        }
        result.addAll(splittableItems);
        shuffle(result, random);
    }

    // Mth.nextInt
    private static int nextInt(Random random, int min, int max) {
        return min >= max ? min : random.nextInt(max - min + 1) + min;
    }

    // Util.shuffle
    private static <T> void shuffle(List<T> list, Random random) {
        for (int i = list.size(); i > 1; i--) {
            int swapTo = random.nextInt(i);
            list.set(i - 1, list.set(swapTo, list.get(i - 1)));
        }
    }
}
