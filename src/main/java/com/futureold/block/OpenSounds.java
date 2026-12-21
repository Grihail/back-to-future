package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import com.futureold.FutureOld;

/** Door, trapdoor and fence gate sounds by their material set. */
public final class OpenSounds {

    public static final int EVENT = 1003;
    public static final int OPEN = 1;
    public static final int CLOSED = 2;

    private OpenSounds() {}

    /** The data of event 1003 at a door, trapdoor or gate just toggled: OPEN, CLOSED, or 0 for another block. */
    public static int data(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        boolean open;
        if (b instanceof BlockDoor) {
            open = ((BlockDoor) b).func_150015_f(world, x, y, z);
        } else if (b instanceof BlockTrapDoor) {
            open = BlockTrapDoor.func_150118_d(meta);
        } else if (b instanceof BlockFenceGate) {
            open = BlockFenceGate.isFenceGateOpen(meta);
        } else {
            return 0;
        }
        return open ? OPEN : CLOSED;
    }

    /** The open or close sound of the block there, or null if it is not one of these. */
    public static String sound(World world, int x, int y, int z, boolean open) {
        Block b = world.getBlock(x, y, z);
        String set;
        if (b instanceof BlockDoor) {
            set = setOf(b, "door");
        } else if (b instanceof BlockTrapDoor) {
            set = setOf(b, "trapdoor");
        } else if (b instanceof BlockFenceGate) {
            set = setOf(b, "fence_gate");
        } else {
            return null;
        }
        if (set.equals("wooden_door")) {
            // 1.7.10's door sounds are 26.3's wooden door's (vanilla_pack)
            return open ? "random.door_open" : "random.door_close";
        }
        return FutureOld.MOD_ID + ":block." + set + (open ? ".open" : ".close");
    }

    /** BlockSetType / WoodType of the block: wooden_door, iron_trapdoor, cherry_wood_fence_gate, copper_door... */
    private static String setOf(Block b, String kind) {
        String name = String.valueOf(Block.blockRegistry.getNameForObject(b));
        if (name.contains("copper")) {
            return "copper_" + kind;
        }
        if (b.getMaterial() == Material.iron && !kind.equals("fence_gate")) {
            return "iron_" + kind;
        }
        String wood;
        if (name.contains("bamboo")) {
            wood = "bamboo_wood_";
        } else if (name.contains("cherry")) {
            wood = "cherry_wood_";
        } else if (name.contains("crimson") || name.contains("warped")) {
            wood = "nether_wood_";
        } else {
            return kind.equals("fence_gate") ? "fence_gate" : "wooden_" + kind;
        }
        return wood + kind;
    }
}
