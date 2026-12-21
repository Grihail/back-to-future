package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Heavy core: a small floor cube from ominous vaults that holds water and blocks pathfinding. */
public class BlockHeavyCore extends Block implements BakedModels.Holder {

    private static final float LO = 4.0F / 16, HI = 12.0F / 16, TOP = 8.0F / 16;

    private final String name;

    BlockHeavyCore(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        setBlockBounds(LO, 0.0F, LO, HI, TOP, HI);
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
        return BakedModels.particle(this.name, meta);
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
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(LO, 0.0F, LO, HI, TOP, HI);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(LO, 0.0F, LO, HI, TOP, HI);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x + LO, y, z + LO, x + HI, y + TOP, z + HI);
    }

    /** isPathfindable: never. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    /** The heavy core's item: epic (Items.HEAVY_CORE). */
    public static class ItemHeavyCore extends ItemBlock {

        public ItemHeavyCore(Block block) {
            super(block);
        }

        @Override
        public EnumRarity getRarity(ItemStack stack) {
            return EnumRarity.epic;
        }
    }
}
