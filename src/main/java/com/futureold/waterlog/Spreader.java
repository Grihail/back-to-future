package com.futureold.waterlog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;

import com.futureold.mixins.early.waterlog.BlockDynamicLiquidInvoker;
import com.futureold.mixins.early.waterlog.BlockFluidBaseAccessor;

/** Fluid flowing out of waterlogged blocks as if they were sources. */
public final class Spreader {

    private static final class Cell {

        final int x;
        final int y;
        final int z;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Cell)) {
                return false;
            }
            Cell c = (Cell) o;
            return c.x == this.x && c.y == this.y && c.z == this.z;
        }

        @Override
        public int hashCode() {
            return (this.x * 31 + this.y) * 31 + this.z;
        }
    }

    /** Per server world: the cell and the world time it is due at. Server thread only. */
    private static final Map<World, Map<Cell, Long>> PENDING = new WeakHashMap<>();

    private Spreader() {}

    public static void schedule(World world, int x, int y, int z) {
        if (world.isRemote || !WaterlogConfig.spread) {
            return;
        }
        Fluid fluid = WaterlogState.fluid(world, x, y, z);
        if (fluid == null) {
            return;
        }
        Block block = fluid.getBlock();
        int delay = WaterlogConfig.spreadEveryTick || block == null ? 1 : Math.max(1, block.tickRate(world));
        Map<Cell, Long> pending = PENDING.computeIfAbsent(world, w -> new HashMap<>());
        pending.putIfAbsent(new Cell(x, y, z), world.getTotalWorldTime() + delay);
    }

    /** Runs the due updates of the world; called at the end of its tick. */
    public static void tick(World world) {
        Map<Cell, Long> pending = PENDING.get(world);
        if (pending == null || pending.isEmpty()) {
            return;
        }
        long now = world.getTotalWorldTime();
        List<Cell> due = new ArrayList<>();
        for (Iterator<Map.Entry<Cell, Long>> it = pending.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<Cell, Long> e = it.next();
            if (e.getValue() <= now) {
                due.add(e.getKey());
                it.remove();
            }
        }
        for (Cell c : due) {
            spread(world, c.x, c.y, c.z);
        }
    }

    public static void unload(World world) {
        PENDING.remove(world);
    }

    private static void spread(World world, int x, int y, int z) {
        if (!WaterlogConfig.spread || WaterlogState.loadedChunk(world, x, z) == null) {
            return;
        }
        Fluid fluid = WaterlogState.fluid(world, x, y, z);
        if (fluid == null) {
            return;
        }
        switch (FluidKeys.kind(fluid)) {
            case VANILLA:
                spreadVanilla(world, x, y, z, (BlockDynamicLiquid) FluidKeys.sourceBlockToPlace(fluid));
                break;
            case CLASSIC:
                spreadClassic(world, x, y, z, (BlockFluidClassic) fluid.getBlock());
                break;
            default:
                break;
        }
    }

    /** The sideways directions in the order of {@link BlockDynamicLiquid}: -x, +x, -z, +z. */
    private static final int[] HORIZONTAL = { Faces.WEST, Faces.EAST, Faces.NORTH, Faces.SOUTH };

    private static void spreadVanilla(World world, int x, int y, int z, BlockDynamicLiquid flowing) {
        BlockDynamicLiquidInvoker liquid = (BlockDynamicLiquidInvoker) flowing;
        if (Faces.isOpen(world, x, y, z, Faces.DOWN) && liquid.futureold$wlCanFlowInto(world, x, y - 1, z)) {
            liquid.futureold$wlFlowInto(world, x, y - 1, z, 8);
            return;
        }
        // Cost to the nearest drop per direction; the cheapest open ones get water
        boolean[] open = new boolean[4];
        int[] cost = new int[4];
        int min = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            int side = HORIZONTAL[i];
            int nx = x + Faces.DX[side];
            int nz = z + Faces.DZ[side];
            if (!Faces.isOpen(world, x, y, z, side) || liquid.futureold$wlBlocksFlow(world, nx, y, nz)
                || world.getBlock(nx, y, nz)
                    .getMaterial() == flowing.getMaterial() && world.getBlockMetadata(nx, y, nz) == 0) {
                continue;
            }
            open[i] = true;
            cost[i] = liquid.futureold$wlBlocksFlow(world, nx, y - 1, nz) ? liquid.futureold$wlFlowCost(world, nx, y, nz, 1, i) : 0;
            min = Math.min(min, cost[i]);
        }
        for (int i = 0; i < 4; i++) {
            if (open[i] && cost[i] == min) {
                int side = HORIZONTAL[i];
                liquid.futureold$wlFlowInto(world, x + Faces.DX[side], y, z + Faces.DZ[side], 1);
            }
        }
    }

    private static void spreadClassic(World world, int x, int y, int z, BlockFluidClassic block) {
        int dir = ((BlockFluidBaseAccessor) block).futureold$wlDensityDir();
        int vertical = dir < 0 ? Faces.DOWN : Faces.UP;
        if (Faces.isOpen(world, x, y, z, vertical) && block.canDisplace(world, x, y + dir, z)) {
            if (block.displaceIfPossible(world, x, y + dir, z)) {
                world.setBlock(x, y + dir, z, block, 1, 3);
            }
            return;
        }
        // Simplified: into every open side the fluid can displace (BlockFluidClassic also looks for the nearest drop)
        for (int side : HORIZONTAL) {
            int nx = x + Faces.DX[side];
            int nz = z + Faces.DZ[side];
            if (Faces.isOpen(world, x, y, z, side) && block.canDisplace(world, nx, y, nz)
                && block.displaceIfPossible(world, nx, y, nz)) {
                world.setBlock(nx, y, nz, block, 1, 3);
            }
        }
    }
}
