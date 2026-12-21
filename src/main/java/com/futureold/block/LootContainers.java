package com.futureold.block;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.futureold.advancement.Triggers;
import com.futureold.mixins.early.AccessorInventoryLargeChest;

/** Container loot tables are kept with their seed and rolled when a player opens it or a slot is read. */
public final class LootContainers {

    /** 26.3's keys (RandomizableContainer.LOOT_TABLE_TAG, LOOT_TABLE_SEED_TAG). */
    public static final String TABLE = "LootTable", SEED = "LootTableSeed";

    private LootContainers() {}

    /** A container that can keep a loot table until it is used (the mixins' and TileInventory's). */
    public interface Holder {

        /** The loot table (26.3's id, "minecraft:chests/..."), or null when rolled or none. */
        String futureold$lootTable();

        void futureold$setLootTable(String table);

        long futureold$lootSeed();

        void futureold$setLootSeed(long seed);
    }

    /** Whether a container has a loot table not yet rolled. */
    public static boolean pending(Object container) {
        return container instanceof Holder h && h.futureold$lootTable() != null;
    }

    /** trySaveLootTable: the table and its seed (0 not written) into the container's tag. */
    public static void write(Holder h, NBTTagCompound tag) {
        if (h.futureold$lootTable() != null) {
            tag.setString(TABLE, h.futureold$lootTable());
            if (h.futureold$lootSeed() != 0L) {
                tag.setLong(SEED, h.futureold$lootSeed());
            }
        }
    }

    /** tryLoadLootTable: the table and seed from the container's tag (none: none). */
    public static void read(Holder h, NBTTagCompound tag) {
        h.futureold$setLootTable(tag.hasKey(TABLE, 8) ? tag.getString(TABLE) : null);
        h.futureold$setLootSeed(tag.getLong(SEED));
    }

    /** A player opens the container: unpacks its loot, both halves of a double chest. */
    public static void opened(IInventory container, EntityPlayer player) {
        if (container instanceof InventoryLargeChest large) {
            AccessorInventoryLargeChest halves = (AccessorInventoryLargeChest) large;
            unpack(halves.futureold$upper(), player);
            unpack(halves.futureold$lower(), player);
        } else {
            unpack(container, player);
        }
    }

    /** Rolls the container's loot table into its slots on the server; cheap when there is no table. */
    public static void unpack(Object container, EntityPlayer player) {
        if (!(container instanceof Holder h) || h.futureold$lootTable() == null || !(container instanceof IInventory inventory)) {
            return;
        }
        World world;
        double x, y, z;
        if (container instanceof TileEntity te) {
            world = te.getWorldObj();
            x = te.xCoord + 0.5D;
            y = te.yCoord + 0.5D;
            z = te.zCoord + 0.5D;
        } else if (container instanceof Entity e) {
            world = e.worldObj;
            x = e.posX;
            y = e.posY;
            z = e.posZ;
        } else {
            return;
        }
        // not in a world yet (a chunk being assembled), or the client's copy: kept
        if (!(world instanceof WorldServer server)) {
            return;
        }
        String table = h.futureold$lootTable();
        if (player instanceof EntityPlayerMP) {
            Triggers.containerLoot(player, table);
        }
        // cleared first, as 26.3's: filling the slots reads them again
        h.futureold$setLootTable(null);
        long seed = h.futureold$lootSeed();
        h.futureold$setLootSeed(0L);
        int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
        // Biome at the container for location_check; without a seed use the world's random
        ItemStack[] slots = com.futureold.worldgen.platform.BlockEntities26.loot(table, seed == 0L ? world.rand.nextLong() : seed,
            inventory.getSizeInventory(), com.futureold.advancement.Biomes26.name(world, bx, by, bz));
        for (int slot = 0; slot < slots.length; slot++) {
            ItemStack stack = slots[slot];
            if (stack == null) {
                continue;
            }
            if (TrialSpawners.toExplore(stack)) {
                // ExplorationMapFunction where the container is (the search of structures reads the world)
                stack = TrialSpawners.explore(server, stack, x, y, z);
                if (stack == null) {
                    continue;
                }
            }
            inventory.setInventorySlotContents(slot, stack);
        }
        inventory.markDirty();
    }
}
