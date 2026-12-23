package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** The vanilla chests' halves as 26.4's ChestBlock: single, left or right, kept in the tile, so chests can stand side by side. */
public final class Chests {

    /** Not placed by a player (an old world, another mod): pairs with such a chest beside it, as 1.7.10. */
    public static final int UNKNOWN = 0;
    public static final int SINGLE = 1;
    public static final int LEFT = 2;
    public static final int RIGHT = 3;

    /** The tile's tag of its half. */
    public static final String TAG = "futureold:ChestType";

    /** What MixinTileEntityChest adds to the tile. */
    public interface Half {

        int futureold$half();

        void futureold$setHalf(int half);
    }

    /** x and z of the sides 2-5 (north, south, west, east), which are the chest's metas too. */
    private static final int[] DX = { 0, 0, 0, 0, -1, 1 };
    private static final int[] DZ = { 0, 0, -1, 1, 0, 0 };
    private static final int[] CLOCKWISE = { 0, 0, 5, 4, 2, 3 };
    /** The order 1.7.10 looks for the other half in. */
    private static final int[] SIDES = { 4, 5, 2, 3 };

    /** The side last clicked to place a chest and its place: onBlockPlaced has no placer, onBlockPlacedBy no side. */
    private static final ThreadLocal<int[]> CLICKED = new ThreadLocal<>();

    private Chests() {}

    /** The chest and the trapped chest; other mods' subclasses stay 1.7.10's. */
    public static boolean applies(Block block) {
        return block != null && block.getClass() == BlockChest.class;
    }

    /** ChestBlock.getConnectedDirection: the side of the other half. */
    private static int connectedSide(int facing, int half) {
        int left = CLOCKWISE[facing];
        return half == LEFT ? left : left ^ 1;
    }

    private static boolean isFacing(int meta) {
        return meta >= 2 && meta <= 5;
    }

    private static Half half(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Half ? (Half) te : null;
    }

    /** The side (2-5) of the chest's other half, or -1 for a single chest. */
    private static int partnerSide(IBlockAccess world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (!applies(block)) {
            for (int side : SIDES) {
                if (block instanceof BlockChest && world.getBlock(x + DX[side], y, z + DZ[side]) == block) {
                    return side;
                }
            }
            return -1;
        }
        Half own = half(world, x, y, z);
        if (own == null) {
            return -1;
        }
        int half = own.futureold$half();
        if (half == UNKNOWN) {
            int side = unknownBeside(world, x, y, z, block);
            return side >= 0 && unknownBeside(world, x + DX[side], y, z + DZ[side], block) == (side ^ 1) ? side : -1;
        }
        return half == SINGLE ? -1 : joinedSide(world, x, y, z, block, world.getBlockMetadata(x, y, z), half);
    }

    /** The side of the matching other half of a left or right one, or -1 if it is gone or turned. */
    private static int joinedSide(IBlockAccess world, int x, int y, int z, Block block, int meta, int half) {
        if (!isFacing(meta)) {
            return -1;
        }
        int side = connectedSide(meta, half);
        int ox = x + DX[side], oz = z + DZ[side];
        if (world.getBlock(ox, y, oz) != block || world.getBlockMetadata(ox, y, oz) != meta) {
            return -1;
        }
        Half other = half(world, ox, y, oz);
        return other != null && other.futureold$half() == (half ^ 1) ? side : -1;
    }

    private static int unknownBeside(IBlockAccess world, int x, int y, int z, Block block) {
        for (int side : SIDES) {
            int ox = x + DX[side], oz = z + DZ[side];
            if (world.getBlock(ox, y, oz) == block) {
                Half other = half(world, ox, y, oz);
                if (other != null && other.futureold$half() == UNKNOWN) {
                    return side;
                }
            }
        }
        return -1;
    }

    /** ChestBlock.getConnectedBlockPos: where the other half of a vanilla chest is, or null. */
    public static int[] partnerPos(IBlockAccess world, int x, int y, int z) {
        int side = partnerSide(world, x, y, z);
        return side < 0 ? null : new int[] { x + DX[side], y, z + DZ[side] };
    }

    /** The tile of a chest's other half, or null. */
    public static TileEntityChest partner(TileEntityChest chest) {
        int[] p = partnerPos(chest.getWorldObj(), chest.xCoord, chest.yCoord, chest.zCoord);
        return p != null && chest.getWorldObj()
            .getTileEntity(p[0], p[1], p[2]) instanceof TileEntityChest other ? other : null;
    }

    /** True if the chest beside (ox, oz) is the other half of the one at x, y, z. */
    public static boolean isPartner(IBlockAccess world, int x, int y, int z, int ox, int oz) {
        int side = partnerSide(world, x, y, z);
        return side >= 0 && x + DX[side] == ox && z + DZ[side] == oz;
    }

    /** Remembers the clicked side until {@link #placed}. */
    public static void clicked(int x, int y, int z, int side) {
        CLICKED.set(new int[] { x, y, z, side });
    }

    /** ChestBlock.getStateForPlacement: joins a single chest facing the same way; sneaking, only the one clicked on its side. */
    public static void placed(World world, int x, int y, int z, EntityLivingBase placer) {
        int[] clicked = CLICKED.get();
        CLICKED.remove();
        int side = clicked != null && clicked[0] == x && clicked[1] == y && clicked[2] == z ? clicked[3] : 1;
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int facing = new int[] { 2, 5, 3, 4 }[look];
        Half own = half(world, x, y, z);
        if (own == null) {
            world.setBlockMetadataWithNotify(x, y, z, facing, 3);
            return;
        }
        // no longer unknown, so an old chest beside is free to join
        own.futureold$setHalf(SINGLE);
        int half = SINGLE;
        if (placer.isSneaking()) {
            if (side >= 2) {
                int beside = singleFacing(world, x, y, z, side ^ 1);
                if (beside != 0 && beside >> 1 != side >> 1) {
                    facing = beside;
                    half = connectedSide(facing, LEFT) == (side ^ 1) ? LEFT : RIGHT;
                }
            }
        } else if (singleFacing(world, x, y, z, connectedSide(facing, LEFT)) == facing) {
            half = LEFT;
        } else if (singleFacing(world, x, y, z, connectedSide(facing, RIGHT)) == facing) {
            half = RIGHT;
        }
        world.setBlockMetadataWithNotify(x, y, z, facing, 3);
        set(world, x, y, z, half);
        if (half != SINGLE) {
            int to = connectedSide(facing, half);
            set(world, x + DX[to], y, z + DZ[to], half ^ 1);
        }
    }

    /** candidatePartnerFacing: the way a single chest of the same kind on that side faces, or 0. */
    private static int singleFacing(World world, int x, int y, int z, int side) {
        int ox = x + DX[side], oz = z + DZ[side];
        if (world.getBlock(ox, y, oz) != world.getBlock(x, y, z) || partnerSide(world, ox, y, oz) >= 0) {
            return 0;
        }
        int meta = world.getBlockMetadata(ox, y, oz);
        return isFacing(meta) ? meta : 0;
    }

    /** A half is being broken (its block may be gone already): the other becomes a single chest. */
    public static void broken(World world, int x, int y, int z, Block block, int meta) {
        Half own = half(world, x, y, z);
        if (own == null || own.futureold$half() < LEFT) {
            return;
        }
        int side = joinedSide(world, x, y, z, block, meta, own.futureold$half());
        if (side >= 0) {
            set(world, x + DX[side], y, z + DZ[side], SINGLE);
        }
    }

    /** Makes a pair of unknown chests a left and a right one facing the same way (server). */
    public static void settle(World world, int x, int y, int z) {
        Half own = half(world, x, y, z);
        if (own == null || own.futureold$half() != UNKNOWN || !applies(world.getBlock(x, y, z))) {
            return;
        }
        int side = partnerSide(world, x, y, z);
        if (side < 0) {
            return;
        }
        int ox = x + DX[side], oz = z + DZ[side];
        int meta = world.getBlockMetadata(x, y, z);
        int otherMeta = world.getBlockMetadata(ox, y, oz);
        // the front is across the pair: 1.7.10's default if neither half's is
        int facing = isFacing(meta) && meta >> 1 != side >> 1 ? meta
            : isFacing(otherMeta) && otherMeta >> 1 != side >> 1 ? otherMeta : side >= 4 ? 3 : 5;
        if (meta != facing) {
            world.setBlockMetadataWithNotify(x, y, z, facing, 2);
        }
        if (otherMeta != facing) {
            world.setBlockMetadataWithNotify(ox, y, oz, facing, 2);
        }
        int half = connectedSide(facing, LEFT) == side ? LEFT : RIGHT;
        set(world, x, y, z, half);
        set(world, ox, y, oz, half ^ 1);
    }

    private static void set(World world, int x, int y, int z, int half) {
        Half tile = half(world, x, y, z);
        if (tile != null) {
            tile.futureold$setHalf(half);
            ((TileEntity) tile).markDirty();
            world.markBlockForUpdate(x, y, z);
        }
    }

    /** The chest tiles around look for their other half again. */
    public static void recheckAround(World world, int x, int y, int z) {
        for (int side : SIDES) {
            int ox = x + DX[side], oz = z + DZ[side];
            if (world.blockExists(ox, y, oz) && world.getBlock(ox, y, oz) instanceof BlockChest
                && world.getTileEntity(ox, y, oz) instanceof TileEntityChest chest) {
                chest.adjacentChestChecked = false;
            }
        }
    }
}
