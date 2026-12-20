package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Sea pickles, as 26.3's SeaPickleBlock: 1 to 4 in a block (meta: count - 1); in water they shine (light 6, 9, 12,
 * 15), out of it they are dead and dark (meta | 4, kept up to date from the water in its cell, waterlog/Waterlog). Using
 * one on them adds one; bone meal on living ones on a coral block makes four of them and spreads more over the coral
 * blocks around. They stand on anything with a top face and drop as many as they are.
 */
public class BlockSeaPickle extends Block implements IGrowable, BakedModels.Holder {

    static final int DEAD = 4;

    private final String name;
    private final String item;

    BlockSeaPickle(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.item = spec.variants.get(0).item;
        setTickRandomly(true);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    static int count(int meta) {
        return (meta & 3) + 1;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name);
    }

    /** The item is flat, as 26.3's. */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return FutureOld.MOD_ID + ":" + this.item;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        int meta = meta(world, x, y, z);
        return (meta & DEAD) != 0 ? 0 : 3 + 3 * count(meta);
    }

    @Override
    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        return (meta(world, x, y, z) & DEAD) == 0 ? 3 : 0;
    }

    /**
     * The meta there, or 0 (one living pickle, as generated ones are) while the chunk is not in the world: a chunk that
     * is being made asks for its blocks' light opacity with the world (Chunk.generateSkylightMap), and the world would
     * make that same chunk again, and again, to a StackOverflowError.
     */
    private static int meta(IBlockAccess world, int x, int y, int z) {
        if (world instanceof World && !((World) world).getChunkProvider()
            .chunkExists(x >> 4, z >> 4)) {
            return 0;
        }
        return world.getBlockMetadata(x, y, z);
    }

    /** 26.3's shapes by count; entities stand on them. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        switch (world.getBlockMetadata(x, y, z) & 3) {
            case 0:
                setBlockBounds(6 * p, 0, 6 * p, 10 * p, 6 * p, 10 * p);
                break;
            case 1:
                setBlockBounds(3 * p, 0, 3 * p, 13 * p, 6 * p, 13 * p);
                break;
            case 2:
                setBlockBounds(2 * p, 0, 2 * p, 14 * p, 6 * p, 14 * p);
                break;
            default:
                setBlockBounds(2 * p, 0, 2 * p, 14 * p, 7 * p, 14 * p);
                break;
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    // ------------------------------------------------------------------ support and water

    private static boolean supported(World world, int x, int y, int z) {
        return world.getBlock(x, y - 1, z)
            .isSideSolid(world, x, y - 1, z, ForgeDirection.UP) || Support.any(world, x, y - 1, z, ForgeDirection.UP);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && supported(world, x, y, z);
    }

    /** The dead bit from the water in the cell. */
    private void checkWater(World world, int x, int y, int z) {
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int want = Waterlog.isWaterlogged(world, x, y, z) ? meta & ~DEAD : meta | DEAD;
        if (want != meta) {
            world.setBlockMetadataWithNotify(x, y, z, want, 3);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        checkWater(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!supported(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
            return;
        }
        checkWater(world, x, y, z);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        checkWater(world, x, y, z);
    }

    // ------------------------------------------------------------------ bone meal

    private static boolean onCoral(World world, int x, int y, int z) {
        Block below = world.getBlock(x, y - 1, z);
        return below instanceof BlockCube && ((BlockCube) below).isCoral(world.getBlockMetadata(x, y - 1, z));
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return (world.getBlockMetadata(x, y, z) & DEAD) == 0 && onCoral(world, x, y, z);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    /** 26.3's performBonemeal: a diamond of 5 rows over the coral blocks around, one in 6 places getting some. */
    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int width = 1;
        int row = 0;
        int x0 = x - 2;
        int zOff = 0;
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = 0; dz < width; dz++) {
                int top = 2 + y - 1;
                for (int yy = top - 2; yy < top; yy++) {
                    int px = x0 + dx;
                    int pz = z - zOff + dz;
                    if ((px != x || yy != y || pz != z) && random.nextInt(6) == 0
                        && Water.isSource(world, px, yy, pz)
                        && onCoral(world, px, yy, pz)) {
                        world.setBlock(px, yy, pz, this, random.nextInt(4), 3);
                    }
                }
            }
            if (row < 2) {
                width += 2;
                zOff++;
            } else {
                width -= 2;
                zOff--;
            }
            row++;
        }
        world.setBlockMetadataWithNotify(x, y, z, 3, 2);
    }

    // ------------------------------------------------------------------ drops

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Item.getItemFromBlock(this), count(meta)));
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    /** The item: on sea pickles of fewer than 4, one more. */
    public static class ItemSeaPickle extends ItemBlock {

        public ItemSeaPickle(Block block) {
            super(block);
        }

        /**
         * The sea pickles one more goes to: the ones clicked, else the ones beside the face clicked (as 26.3, where the
         * place of a click on the block under them is theirs); null when neither has room.
         */
        private int[] target(World world, int x, int y, int z, int side) {
            Block pickle = this.field_150939_a;
            if (world.getBlock(x, y, z) == pickle) {
                return (world.getBlockMetadata(x, y, z) & 3) != 3 ? new int[] { x, y, z } : null;
            }
            int ax = x + Facing.offsetsXForSide[side];
            int ay = y + Facing.offsetsYForSide[side];
            int az = z + Facing.offsetsZForSide[side];
            return world.getBlock(ax, ay, az) == pickle && (world.getBlockMetadata(ax, ay, az) & 3) != 3
                ? new int[] { ax, ay, az }
                : null;
        }

        /**
         * The client asks this before sending a click on a block: vanilla's would look for room beside the sea pickles
         * (there is none on top of them), and the click would not reach the server.
         */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
            return target(world, x, y, z, side) != null || super.func_150936_a(world, x, y, z, side, player, stack);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            Block pickle = this.field_150939_a;
            int[] t = target(world, x, y, z, side);
            if (t == null) {
                return super.onItemUse(stack, player, world, x, y, z, side, hx, hy, hz);
            }
            x = t[0];
            y = t[1];
            z = t[2];
            int meta = world.getBlockMetadata(x, y, z);
            if (!world.isRemote) {
                world.setBlockMetadataWithNotify(x, y, z, meta + 1, 3);
            }
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                pickle.stepSound.func_150496_b(),
                (pickle.stepSound.getVolume() + 1.0F) / 2.0F,
                pickle.stepSound.getPitch() * 0.8F);
            stack.stackSize--;
            return true;
        }
    }

}
