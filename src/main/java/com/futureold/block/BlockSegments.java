package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Pink petals, wildflowers and leaf litter, as 26.3's FlowerBedBlock and LeafLitterBlock: 1 to 4 quarters of a block
 * (meta: facing south, west, north, east | (amount - 1) << 2), one more put by using the item on them. Flower beds
 * stand where vegetation does, their stems in the grass's color, and bone meal adds a quarter (or drops one when they
 * are full); leaf litter lies on any full top, in the dry foliage's color, and gives way to any block put there.
 */
public class BlockSegments extends Block implements IGrowable, BakedModels.Holder, MapTint {

    private final String name;
    private final Variants variants;
    private final boolean litter;

    BlockSegments(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
        this.litter = spec.name.equals("leaf_litter");
    }

    @Override
    public String modelName() {
        return this.name;
    }

    static int amount(int meta) {
        return (meta >> 2 & 3) + 1;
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
        return FutureOld.MOD_ID + ":" + this.variants.get(0).item;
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
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    /** 26.3's quarters, facing north: north-west, then south-west, south-east, north-east (x, z of their corner). */
    private static final int[][] QUARTERS = { { 0, 0 }, { 0, 8 }, { 8, 8 }, { 8, 0 } };
    /** Quarter turns clockwise of each facing (south, west, north, east), as the blockstate's y. */
    private static final int[] TURNS = { 2, 3, 0, 1 };

    /** The corner (x, z in pixels) of the i-th quarter of a facing. */
    private static int[] quarter(int i, int facing) {
        // Its middle about the block's, turned clockwise as 26.3's y rotation
        int cx = QUARTERS[i][0] - 4;
        int cz = QUARTERS[i][1] - 4;
        for (int k = 0; k < TURNS[facing]; k++) {
            int t = cx;
            cx = -cz;
            cz = t;
        }
        return new int[] { cx + 4, cz + 4 };
    }

    private float height() {
        return (this.litter ? 1 : 3) / 16.0F;
    }

    /** The quarters it has, as one box (the selection). */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int x0 = 16;
        int z0 = 16;
        int x1 = 0;
        int z1 = 0;
        for (int i = 0; i < amount(meta); i++) {
            int[] q = quarter(i, meta & 3);
            x0 = Math.min(x0, q[0]);
            z0 = Math.min(z0, q[1]);
            x1 = Math.max(x1, q[0] + 8);
            z1 = Math.max(z1, q[1] + 8);
        }
        setBlockBounds(x0 / 16.0F, 0, z0 / 16.0F, x1 / 16.0F, height(), z1 / 16.0F);
    }

    /** Aimed at by its quarters only (three of them are no box). */
    @Override
    public net.minecraft.util.MovingObjectPosition collisionRayTrace(World world, int x, int y, int z,
        net.minecraft.util.Vec3 from, net.minecraft.util.Vec3 to) {
        int meta = world.getBlockMetadata(x, y, z);
        net.minecraft.util.MovingObjectPosition best = null;
        double dist = Double.MAX_VALUE;
        for (int i = 0; i < amount(meta); i++) {
            int[] q = quarter(i, meta & 3);
            setBlockBounds(q[0] / 16.0F, 0, q[1] / 16.0F, (q[0] + 8) / 16.0F, height(), (q[1] + 8) / 16.0F);
            net.minecraft.util.MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, from, to);
            if (hit != null && hit.hitVec.squareDistanceTo(from) < dist) {
                dist = hit.hitVec.squareDistanceTo(from);
                best = hit;
            }
        }
        setBlockBoundsBasedOnState(world, x, y, z);
        return best;
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, (this.litter ? 1 : 3) / 16.0F, 1);
    }

    /** Leaf litter is in 26.3's replaceable tag: any block put there takes its place. */
    @Override
    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return this.litter;
    }

    // ------------------------------------------------------------------ colors

    /** The item keeps its own colors. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderColor(int meta) {
        return 0xFFFFFF;
    }

    /** The tinted faces: flower beds' stems in the grass's color, leaf litter in the dry foliage's. */
    @Override
    @SideOnly(Side.CLIENT)
    public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
        if (this.litter) {
            return com.futureold.client.DryFoliage.color(world, x, y, z);
        }
        return com.futureold.worldgen.platform.Biomes3D.point(world, x, y, z)
            .getBiomeGrassColor(x, y, z);
    }

    /** On a map the top is leaf litter's, tinted, or the flower beds' petals, not (their stems are). */
    @Override
    @SideOnly(Side.CLIENT)
    public int mapTint(IBlockAccess world, int x, int y, int z, int meta) {
        return this.litter ? com.futureold.client.DryFoliage.color(world, x, y, z) : 0xFFFFFF;
    }

    // ------------------------------------------------------------------ where it lies

    private boolean ground(World world, int x, int y, int z) {
        if (this.litter) {
            return Support.full(world, x, y - 1, z, ForgeDirection.UP);
        }
        return ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && ground(world, x, y, z);
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return ground(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote && !ground(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    /** Facing back at the placer (26.3's getStateForPlacement). */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
    }

    // ------------------------------------------------------------------ drops: one a quarter

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Item.getItemFromBlock(this), amount(meta)));
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    // ------------------------------------------------------------------ bone meal (flower beds)

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return !this.litter;
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    /** One more quarter, or one dropped when it is full. */
    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (amount(meta) < 4) {
            world.setBlockMetadataWithNotify(x, y, z, meta + 4, 2);
        } else {
            dropBlockAsItem(world, x, y, z, new ItemStack(this));
        }
    }

    /** The item: on a bed of its own kind it adds a quarter (26.3's canBeReplaced with the same item). */
    public static class ItemSegments extends ItemBlock {

        public ItemSegments(Block block) {
            super(block);
        }

        /**
         * The client asks first: a bed of its own kind with room where the item goes, yes, whether its own box or the
         * block it lies on was clicked (26.3's canBeReplaced). Vanilla would find the bed there not replaceable.
         */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
            Block block = this.field_150939_a;
            int tx = x;
            int ty = y;
            int tz = z;
            if (world.getBlock(x, y, z) != block) {
                tx += Facing.offsetsXForSide[side];
                ty += Facing.offsetsYForSide[side];
                tz += Facing.offsetsZForSide[side];
            }
            if (!player.isSneaking() && world.getBlock(tx, ty, tz) == block
                && amount(world.getBlockMetadata(tx, ty, tz)) < 4) {
                return true;
            }
            return super.func_150936_a(world, x, y, z, side, player, stack);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            Block block = this.field_150939_a;
            int tx = x;
            int ty = y;
            int tz = z;
            if (world.getBlock(x, y, z) != block) {
                tx += Facing.offsetsXForSide[side];
                ty += Facing.offsetsYForSide[side];
                tz += Facing.offsetsZForSide[side];
            }
            if (!player.isSneaking() && world.getBlock(tx, ty, tz) == block) {
                int meta = world.getBlockMetadata(tx, ty, tz);
                if (amount(meta) >= 4 || !player.canPlayerEdit(tx, ty, tz, side, stack)) {
                    return false;
                }
                if (!world.isRemote) {
                    world.setBlockMetadataWithNotify(tx, ty, tz, meta + 4, 3);
                }
                world.playSoundEffect(
                    tx + 0.5D,
                    ty + 0.5D,
                    tz + 0.5D,
                    block.stepSound.func_150496_b(),
                    (block.stepSound.getVolume() + 1.0F) / 2.0F,
                    block.stepSound.getPitch() * 0.8F);
                stack.stackSize--;
                return true;
            }
            return super.onItemUse(stack, player, world, x, y, z, side, hx, hy, hz);
        }
    }

}
