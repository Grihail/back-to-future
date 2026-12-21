package com.futureold.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import com.futureold.worldgen.platform.LegacyStates;
import com.futureold.worldgen.world.level.block.FenceGateBlock;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Dirt paths and farmland turn to dirt under a solid block (a path stays under a fence gate). */
public final class DirtCovers {

    private DirtCovers() {}

    /** Whether the block is solid by its 26.3 state; other mods' blocks by their material. */
    public static boolean isSolid(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        BlockState state = LegacyStates.state(block, world.getBlockMetadata(x, y, z));
        return state != null ? state.isSolid() : block.getMaterial()
            .isSolid();
    }

    /** PathBlock.canSurvive: nothing solid over it, or a fence gate. */
    public static boolean pathSurvives(World world, int x, int y, int z) {
        if (!isSolid(world, x, y + 1, z)) {
            return true;
        }
        Block above = world.getBlock(x, y + 1, z);
        BlockState state = LegacyStates.state(above, world.getBlockMetadata(x, y + 1, z));
        return state != null ? state.getBlock() instanceof FenceGateBlock : above instanceof BlockFenceGate;
    }

    /** Pushes entities up onto the full block, then turns it to dirt. */
    public static void turnToDirt(World world, int x, int y, int z) {
        AxisAlignedBB gained = AxisAlignedBB.getBoundingBox(x, y + 15.0D / 16.0D, z, x + 1, y + 1, z + 1);
        @SuppressWarnings("unchecked")
        List<Entity> entities = world.getEntitiesWithinAABBExcludingEntity(null, gained);
        for (Entity e : entities) {
            double up = y + 1 - e.boundingBox.minY;
            if (up <= 0.0D) {
                continue;
            }
            if (e instanceof EntityPlayerMP) {
                ((EntityPlayerMP) e).setPositionAndUpdate(e.posX, e.posY + up, e.posZ);
            } else {
                e.setPosition(e.posX, e.posY + up, e.posZ);
            }
        }
        world.setBlock(x, y, z, Blocks.dirt);
    }
}
