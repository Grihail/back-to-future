package com.futureold.block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPistonMoving;
import net.minecraft.block.BlockSnow;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityPiston;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import com.futureold.compat.Height;
import com.futureold.waterlog.BlockHooks;
import com.futureold.waterlog.Spreader;
import com.futureold.waterlog.Waterlog;
import com.futureold.waterlog.WaterlogState;

/** 26.3 pistons on 1.7.10's: push up to 12 blocks, slime and honey drag blocks along, water is kept. */
public final class Pistons {

    private static final int MAX_PUSH = 12;

    private Pistons() {}

    private static boolean isSticky(Block b) {
        return b instanceof BlockSticky;
    }

    private static boolean isHoney(Block b) {
        return b instanceof BlockSticky && ((BlockSticky) b).honey;
    }

    /** canStickToEachOther: either sticky, but slime and honey not to each other. */
    private static boolean canStick(Block a, Block b) {
        if (isSticky(a) && isSticky(b) && isHoney(a) != isHoney(b)) {
            return false;
        }
        return isSticky(a) || isSticky(b);
    }

    private static boolean isPiston(Block b) {
        return b == Blocks.piston || b == Blocks.sticky_piston;
    }

    /** 26.3's PUSH_ONLY: glazed terracotta is pushed and pulled, but nothing sticks to it. */
    private static boolean pushOnly(World world, int x, int y, int z) {
        String id = ModBlocks.idAt(world, x, y, z);
        return id != null && id.endsWith("glazed_terracotta");
    }

    /** PistonBaseBlock.isPushable, with 1.7.10's mobility (0 normal, 1 destroyed, 2 blocking). */
    static boolean isPushable(World world, int x, int y, int z, int dir, boolean allowDestroy, int connection) {
        if (Height.isOutside(world, y)) {
            return false;
        }
        Block b = world.getBlock(x, y, z);
        if (b.isAir(world, x, y, z)) {
            return true;
        }
        if (dir == 0 && y == Height.minY(world) || dir == 1 && y == Height.maxY(world)) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (isPiston(b)) {
            if ((meta & 8) != 0) {
                return false;
            }
        } else {
            if (b == Blocks.obsidian || b.getBlockHardness(world, x, y, z) == -1.0F) {
                return false;
            }
            int mobility = b.getMobilityFlag();
            if (mobility == 2) {
                return false;
            }
            if (mobility == 1) {
                return allowDestroy;
            }
            if (pushOnly(world, x, y, z)) {
                return dir == connection;
            }
        }
        return !b.hasTileEntity(meta) || b instanceof Movable;
    }

    /** Marker for a block whose tile keeps nothing; the tile is made again where it lands. */
    public interface Movable {}

    private static boolean isAir(World world, Pos p) {
        return world.getBlock(p.x, p.y, p.z)
            .isAir(world, p.x, p.y, p.z);
    }

    private static Block block(World world, Pos p) {
        return world.getBlock(p.x, p.y, p.z);
    }

    /** A place. */
    static final class Pos {

        final int x;
        final int y;
        final int z;

        Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Pos relative(int side, int n) {
            return new Pos(
                this.x + Facing.offsetsXForSide[side] * n,
                this.y + Facing.offsetsYForSide[side] * n,
                this.z + Facing.offsetsZForSide[side] * n);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Pos && ((Pos) o).x == this.x && ((Pos) o).y == this.y && ((Pos) o).z == this.z;
        }

        @Override
        public int hashCode() {
            return (this.x * 31 + this.y) * 31 + this.z;
        }
    }

    /** PistonStructureResolver. */
    static final class Resolver {

        private final World world;
        private final Pos piston;
        private final int pushDir;
        private final int pistonDir;
        private final boolean extending;
        private final Pos start;
        final List<Pos> toPush = new ArrayList<>();
        final List<Pos> toDestroy = new ArrayList<>();

        Resolver(World world, int x, int y, int z, int dir, boolean extending) {
            this.world = world;
            this.piston = new Pos(x, y, z);
            this.pistonDir = dir;
            this.extending = extending;
            if (extending) {
                this.pushDir = dir;
                this.start = this.piston.relative(dir, 1);
            } else {
                this.pushDir = dir ^ 1;
                this.start = this.piston.relative(dir, 2);
            }
        }

        private boolean pushable(Pos p, boolean allowDestroy, int connection) {
            return isPushable(this.world, p.x, p.y, p.z, this.pushDir, allowDestroy, connection);
        }

        boolean resolve() {
            this.toPush.clear();
            this.toDestroy.clear();
            if (!pushable(this.start, false, this.pistonDir)) {
                if (this.extending && block(this.world, this.start).getMobilityFlag() == 1) {
                    this.toDestroy.add(this.start);
                    return true;
                }
                return false;
            }
            if (!addBlockLine(this.start, this.pushDir)) {
                return false;
            }
            for (int i = 0; i < this.toPush.size(); i++) {
                Pos p = this.toPush.get(i);
                if (isSticky(block(this.world, p)) && !addBranchingBlocks(p)) {
                    return false;
                }
            }
            return true;
        }

        private boolean addBlockLine(Pos start, int direction) {
            Block next = block(this.world, start);
            if (isAir(this.world, start) || !pushable(start, false, direction)
                || start.equals(this.piston)
                || this.toPush.contains(start)) {
                return true;
            }
            int count = 1;
            if (count + this.toPush.size() > MAX_PUSH) {
                return false;
            }
            int back = this.pushDir ^ 1;
            while (isSticky(next)) {
                Pos p = start.relative(back, count);
                Block previous = next;
                next = block(this.world, p);
                if (isAir(this.world, p) || !canStick(previous, next)
                    || !pushable(p, false, back)
                    || p.equals(this.piston)) {
                    break;
                }
                if (++count + this.toPush.size() > MAX_PUSH) {
                    return false;
                }
            }
            int added = 0;
            for (int i = count - 1; i >= 0; i--) {
                this.toPush.add(start.relative(back, i));
                added++;
            }
            for (int i = 1;; i++) {
                Pos p = start.relative(this.pushDir, i);
                int collision = this.toPush.indexOf(p);
                if (collision > -1) {
                    reorderAtCollision(added, collision);
                    for (int j = 0; j <= collision + added; j++) {
                        Pos q = this.toPush.get(j);
                        if (isSticky(block(this.world, q)) && !addBranchingBlocks(q)) {
                            return false;
                        }
                    }
                    return true;
                }
                if (isAir(this.world, p)) {
                    return true;
                }
                if (!pushable(p, true, this.pushDir) || p.equals(this.piston)) {
                    return false;
                }
                if (block(this.world, p).getMobilityFlag() == 1) {
                    this.toDestroy.add(p);
                    return true;
                }
                if (this.toPush.size() >= MAX_PUSH) {
                    return false;
                }
                this.toPush.add(p);
                added++;
            }
        }

        private void reorderAtCollision(int added, int collision) {
            List<Pos> head = new ArrayList<>(this.toPush.subList(0, collision));
            List<Pos> lastLine = new ArrayList<>(this.toPush.subList(this.toPush.size() - added, this.toPush.size()));
            List<Pos> collisionToLine = new ArrayList<>(this.toPush.subList(collision, this.toPush.size() - added));
            this.toPush.clear();
            this.toPush.addAll(head);
            this.toPush.addAll(lastLine);
            this.toPush.addAll(collisionToLine);
        }

        private boolean addBranchingBlocks(Pos from) {
            Block fromBlock = block(this.world, from);
            for (int side = 0; side < 6; side++) {
                if (side >> 1 != this.pushDir >> 1) {
                    Pos n = from.relative(side, 1);
                    if (canStick(block(this.world, n), fromBlock) && !addBlockLine(n, side)) {
                        return false;
                    }
                }
            }
            return true;
        }
    }

    /** canExtend: whether the piston could push what is before it. */
    public static boolean canExtend(World world, int x, int y, int z, int dir) {
        return new Resolver(world, x, y, z, dir, true).resolve();
    }

    /** tryExtend: what is before the piston moved on, its head on its way out. */
    public static boolean extend(World world, int x, int y, int z, int dir, boolean sticky) {
        return moveBlocks(world, x, y, z, dir, true, sticky);
    }

    /** Piston retraction: a sticky one pulls back what it holds unless that is still moving out. */
    public static void retract(World world, int x, int y, int z, int dir, Block piston, boolean sticky) {
        Pos arm = new Pos(x, y, z).relative(dir, 1);
        TileEntity armTile = world.getTileEntity(arm.x, arm.y, arm.z);
        if (armTile instanceof TileEntityPiston) {
            ((TileEntityPiston) armTile).clearPistonTileEntity();
        }
        world.setBlock(x, y, z, Blocks.piston_extension, dir, 3);
        moving(world, x, y, z, BlockPistonMoving.getTileEntity(piston, dir, dir, false, true));
        if (!sticky) {
            world.setBlockToAir(arm.x, arm.y, arm.z);
            return;
        }
        Pos two = new Pos(x, y, z).relative(dir, 2);
        Block held = block(world, two);
        if (held == Blocks.piston_extension) {
            TileEntity t = world.getTileEntity(two.x, two.y, two.z);
            if (t instanceof TileEntityPiston && ((TileEntityPiston) t).getPistonOrientation() == dir
                && ((TileEntityPiston) t).isExtending()) {
                // Still on its way out: it lands where it was going
                ((TileEntityPiston) t).clearPistonTileEntity();
                return;
            }
        }
        if (!isAir(world, two) && isPushable(world, two.x, two.y, two.z, dir ^ 1, false, dir)
            && (held.getMobilityFlag() == 0 || isPiston(held))) {
            moveBlocks(world, x, y, z, dir, false, true);
        } else {
            world.setBlockToAir(arm.x, arm.y, arm.z);
        }
    }

    /** Adds a moving block's tile that ticks in the same tick, so what a piston moves lands 2 ticks later. */
    private static void moving(World world, int x, int y, int z, TileEntity tile) {
        world.setTileEntity(x, y, z, tile);
    }

    /** PistonBaseBlock.moveBlocks. */
    private static boolean moveBlocks(World world, int x, int y, int z, int dir, boolean extending, boolean sticky) {
        Pos arm = new Pos(x, y, z).relative(dir, 1);
        if (!extending && block(world, arm) == Blocks.piston_head) {
            world.setBlock(arm.x, arm.y, arm.z, Blocks.air, 0, 2);
        }
        Resolver r = new Resolver(world, x, y, z, dir, extending);
        if (!r.resolve()) {
            if (!extending) {
                world.notifyBlocksOfNeighborChange(arm.x, arm.y, arm.z, Blocks.piston_head);
            }
            return false;
        }
        Map<Pos, Block> leftBehind = new LinkedHashMap<>();
        Block[] blocks = new Block[r.toPush.size()];
        int[] metas = new int[r.toPush.size()];
        int[] fluids = new int[r.toPush.size()];
        for (int i = 0; i < r.toPush.size(); i++) {
            Pos p = r.toPush.get(i);
            blocks[i] = block(world, p);
            metas[i] = world.getBlockMetadata(p.x, p.y, p.z);
            leftBehind.put(p, blocks[i]);
            // Remove the water first, server only; it tells clients of both cells before this block event
            fluids[i] = world.isRemote ? -1 : WaterlogState.key(world, p.x, p.y, p.z);
            if (fluids[i] >= 0) {
                BlockHooks.change(world, p.x, p.y, p.z, -1, Waterlog.FLAG_SYNC);
            }
        }
        int pushDir = extending ? dir : dir ^ 1;
        List<Block> destroyed = new ArrayList<>();
        for (int i = r.toDestroy.size() - 1; i >= 0; i--) {
            Pos p = r.toDestroy.get(i);
            Block b = block(world, p);
            // Forge's: snow layers drop no snowballs here
            float chance = b instanceof BlockSnow ? -1.0F : 1.0F;
            b.dropBlockAsItemWithChance(world, p.x, p.y, p.z, world.getBlockMetadata(p.x, p.y, p.z), chance, 0);
            world.setBlock(p.x, p.y, p.z, Blocks.air, 0, 2);
            destroyed.add(b);
        }
        for (int i = r.toPush.size() - 1; i >= 0; i--) {
            Pos to = r.toPush.get(i)
                .relative(pushDir, 1);
            leftBehind.remove(to);
            world.setBlock(to.x, to.y, to.z, Blocks.piston_extension, metas[i], 4);
            moving(
                world,
                to.x,
                to.y,
                to.z,
                BlockPistonMoving.getTileEntity(blocks[i], metas[i], dir, extending, false));
            if (fluids[i] >= 0) {
                BlockHooks.change(world, to.x, to.y, to.z, fluids[i], Waterlog.FLAG_SYNC);
                Spreader.schedule(world, to.x, to.y, to.z);
            }
            // 26.3 places moving blocks with shape updates: observers see them at once (1.7.10's flag 4 tells none)
            if (!world.isRemote) {
                BlockObserver.changed(world, to.x, to.y, to.z);
            }
        }
        if (extending) {
            int headMeta = dir | (sticky ? 8 : 0);
            leftBehind.remove(arm);
            world.setBlock(arm.x, arm.y, arm.z, Blocks.piston_extension, headMeta, 4);
            moving(
                world,
                arm.x,
                arm.y,
                arm.z,
                BlockPistonMoving.getTileEntity(Blocks.piston_head, headMeta, dir, true, false));
            if (!world.isRemote) {
                BlockObserver.changed(world, arm.x, arm.y, arm.z);
            }
        }
        for (Pos p : leftBehind.keySet()) {
            world.setBlock(p.x, p.y, p.z, Blocks.air, 0, 2);
        }
        for (Map.Entry<Pos, Block> e : leftBehind.entrySet()) {
            Pos p = e.getKey();
            world.notifyBlocksOfNeighborChange(p.x, p.y, p.z, e.getValue());
        }
        for (int i = 0; i < r.toDestroy.size(); i++) {
            Pos p = r.toDestroy.get(r.toDestroy.size() - 1 - i);
            world.notifyBlocksOfNeighborChange(p.x, p.y, p.z, destroyed.get(i));
        }
        for (int i = r.toPush.size() - 1; i >= 0; i--) {
            Pos p = r.toPush.get(i);
            world.notifyBlocksOfNeighborChange(p.x, p.y, p.z, blocks[i]);
        }
        if (extending) {
            world.notifyBlocksOfNeighborChange(arm.x, arm.y, arm.z, Blocks.piston_head);
        }
        return true;
    }
}
