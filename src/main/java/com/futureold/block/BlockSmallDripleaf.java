package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;

import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Small dripleaf: two-block plant on clay, moss or in water; bone meal turns it into a big dripleaf. */
public class BlockSmallDripleaf extends Block implements IGrowable, IShearable, BakedModels.Holder {

    static final int LOWER = 4;

    private final String name;

    BlockSmallDripleaf(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        float p = 1.0F / 16;
        setBlockBounds(2 * p, 0, 2 * p, 14 * p, 13 * p, 14 * p);
        // Dims light like water so a plant at the surface doesn't let sky light reach the bottom
        setLightOpacity(1);
    }

    @Override
    public String modelName() {
        return this.name;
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

    // ------------------------------------------------------------------ where it lives

    private static boolean lower(int meta) {
        return (meta & LOWER) != 0;
    }

    /** 26.3's dirt tag and farmland (BushBlock.mayPlaceOn). */
    private static boolean dirt(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.dirt || b == Blocks.grass || b == Blocks.mycelium || b == Blocks.farmland) {
            return true;
        }
        String id = ModBlocks.idAt(world, x, y, z);
        return "moss_block".equals(id) || "pale_moss_block".equals(id)
            || "rooted_dirt".equals(id)
            || "mud".equals(id)
            || "muddy_mangrove_roots".equals(id);
    }

    /** On clay or moss (supports_small_dripleaf), or on dirt in a water source. */
    private static boolean ground(World world, int x, int y, int z) {
        String id = ModBlocks.idAt(world, x, y - 1, z);
        if (world.getBlock(x, y - 1, z) == Blocks.clay || "moss_block".equals(id)) {
            return true;
        }
        boolean water = Water.isSource(world, x, y, z) || Waterlog.isWaterlogged(world, x, y, z);
        return water && dirt(world, x, y - 1, z);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return y + 1 <= com.futureold.compat.Height.maxY(world) && super.canPlaceBlockAt(world, x, y, z)
            && world.getBlock(x, y + 1, z)
                .isReplaceable(world, x, y + 1, z)
            && ground(world, x, y, z);
    }

    /** Facing the placer, the upper half above. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int facing = (MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) + 2) & 3;
        world.setBlockMetadataWithNotify(x, y, z, facing | LOWER, 2);
        BlockBigDripleaf.place(world, x, y + 1, z, this, facing);
    }

    private boolean canStay(World world, int x, int y, int z) {
        if (lower(world.getBlockMetadata(x, y, z))) {
            return ground(world, x, y, z) && world.getBlock(x, y + 1, z) == this
                && !lower(world.getBlockMetadata(x, y + 1, z));
        }
        return world.getBlock(x, y - 1, z) == this && lower(world.getBlockMetadata(x, y - 1, z));
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote && !canStay(world, x, y, z)) {
            world.func_147480_a(x, y, z, false);
        }
    }

    // ------------------------------------------------------------------ bone meal: a big dripleaf

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return true;
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int bottom = lower(world.getBlockMetadata(x, y, z)) ? y : y - 1;
        int facing = world.getBlockMetadata(x, bottom, z) & 3;
        // Both halves give their place back to its water (or air) first
        for (int k = bottom; k <= bottom + 1; k++) {
            boolean water = Waterlog.isWaterlogged(world, x, k, z);
            world.setBlock(x, k, z, water ? Blocks.water : Blocks.air, 0, 2);
        }
        BlockBigDripleaf.placeWithRandomHeight(world, random, x, bottom, z, facing);
    }

    // ------------------------------------------------------------------ drops: shears only

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(this));
        return out;
    }

    /** Both halves go together. */
    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        int oy = lower(meta) ? y + 1 : y - 1;
        if (world.getBlock(x, oy, z) == this) {
            world.setBlock(x, oy, z, Waterlog.isWaterlogged(world, x, oy, z) ? Blocks.water : Blocks.air, 0, 3);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(this);
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

}
