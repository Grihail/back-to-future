package com.futureold.block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Pale hanging moss: hangs under a block, the lowest one is the tip, grows down with bone meal. */
public class BlockHangingMoss extends Block implements IGrowable, IShearable {

    static final int TIP = 1;
    private static final Set<String> PALE_OAK = new HashSet<>(
        Arrays.asList(
            "pale_oak_log",
            "pale_oak_wood",
            "stripped_pale_oak_log",
            "stripped_pale_oak_wood",
            "pale_oak_leaves"));

    private final Variants variants;

    BlockHangingMoss(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    /** The base, or the tip. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, meta & TIP);
    }

    @Override
    public int getRenderType() {
        return BlockModPlant.renderType;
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
    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        setBlockBounds(p, (world.getBlockMetadata(x, y, z) & TIP) != 0 ? 2 * p : 0.0F, p, 15 * p, 1.0F, 15 * p);
    }

    // ------------------------------------------------------------------ hanging

    /** Under a block's full face (26.3's canAttachTo), leaves, or more of it. */
    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        Block above = world.getBlock(x, y + 1, z);
        return above == this || above.getMaterial() == Material.leaves
            || Support.full(world, x, y + 1, z, ForgeDirection.DOWN);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canBlockStay(world, x, y, z);
    }

    private void checkTip(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int want = world.getBlock(x, y - 1, z) == this ? meta & ~TIP : meta | TIP;
        if (want != meta) {
            world.setBlockMetadataWithNotify(x, y, z, want, 2);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        checkTip(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canBlockStay(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
            return;
        }
        checkTip(world, x, y, z);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (random.nextInt(500) == 0 && PALE_OAK.contains(ModBlocks.idAt(world, x, y + 1, z))) {
            world.playSound(x, y, z, FutureOld.MOD_ID + ":block.pale_hanging_moss.idle", 1.0F, 1.0F, false);
        }
    }

    // ------------------------------------------------------------------ bone meal: a block more under the tip

    private int tipY(World world, int x, int y, int z) {
        while (world.getBlock(x, y - 1, z) == this) {
            y--;
        }
        return y;
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        int tip = tipY(world, x, y, z);
        return tip > 1 && world.isAirBlock(x, tip - 1, z);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int tip = tipY(world, x, y, z);
        if (world.isAirBlock(x, tip - 1, z)) {
            world.setBlock(x, tip - 1, z, this, TIP, 3);
        }
    }

    // ------------------------------------------------------------------ drops: shears or silk touch

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(this));
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Item.getItemFromBlock(this)));
        return out;
    }

}
