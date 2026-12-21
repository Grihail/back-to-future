package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.waterlog.Waterlog;
import com.futureold.content.Refs;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Corals and coral fans, alive and dead: die without water nearby; wall fan meta = variant << 2 | facing. */
public class BlockCoral extends Block implements ModBlocks.HasVariants, BakedModels.Holder {

    /** Facing (south, west, north, east) -> its direction, and the side of the block behind it. */
    static final ForgeDirection[] FACING = { ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.NORTH,
        ForgeDirection.EAST };

    private final Variants variants;
    private final String kind;
    private final String name;

    BlockCoral(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.kind = spec.kind;
        this.name = spec.name;
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    private boolean wall() {
        return this.kind.equals("wall_fan");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        if (!this.kind.equals("coral")) {
            BakedModels.registerIcons(register);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, 0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        if (!wall()) {
            this.variants.subBlocks(item, list);
        }
    }

    @Override
    public int getRenderType() {
        return this.kind.equals("coral") ? 1 : BakedModels.renderType;
    }

    /** In water (waterlogged) it dims the light as water does. */
    @Override
    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        return world instanceof World && Waterlog.isWaterlogged((World) world, x, y, z) ? 3
            : super.getLightOpacity(world, x, y, z);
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

    /** 26.3's shapes: coral 12x15, fan 12x4, wall fan against the block behind it. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        if (this.kind.equals("coral")) {
            setBlockBounds(2 * p, 0, 2 * p, 14 * p, 15 * p, 14 * p);
        } else if (this.kind.equals("coral_fan")) {
            setBlockBounds(2 * p, 0, 2 * p, 14 * p, 4 * p, 14 * p);
        } else {
            switch (world.getBlockMetadata(x, y, z) & 3) {
                case 0:
                    setBlockBounds(0, 4 * p, 0, 1, 12 * p, 11 * p);
                    break;
                case 1:
                    setBlockBounds(5 * p, 4 * p, 0, 1, 12 * p, 1);
                    break;
                case 2:
                    setBlockBounds(0, 4 * p, 5 * p, 1, 12 * p, 1);
                    break;
                default:
                    setBlockBounds(0, 4 * p, 0, 11 * p, 12 * p, 1);
                    break;
            }
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    // ------------------------------------------------------------------ support and death

    boolean supported(World world, int x, int y, int z, int meta) {
        if (!wall()) {
            return Support.full(world, x, y - 1, z, ForgeDirection.UP);
        }
        ForgeDirection behind = FACING[meta & 3].getOpposite();
        return Support.full(world, x + behind.offsetX, y, z + behind.offsetZ, FACING[meta & 3]);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && (wall() || supported(world, x, y, z, 0));
    }

    private boolean alive(int meta) {
        return this.variants.get(meta).dead != null;
    }

    private void checkWater(World world, int x, int y, int z) {
        if (alive(world.getBlockMetadata(x, y, z)) && !Water.nextTo(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, 60 + world.rand.nextInt(40));
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        checkWater(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!supported(world, x, y, z, meta)) {
            dropBlockAsItem(world, x, y, z, meta, 0);
            world.setBlockToAir(x, y, z);
            return;
        }
        checkWater(world, x, y, z);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (alive(meta) && !Water.nextTo(world, x, y, z)) {
            die(world, x, y, z, meta, this.variants);
        }
    }

    /** Turns a living coral into its dead variant, keeping its state (a wall fan's facing). */
    static void die(World world, int x, int y, int z, int meta, Variants from) {
        String dead = from.get(meta).dead;
        Block to = Refs.block(dead);
        int index = Refs.meta(dead);
        int newMeta = to instanceof ModBlocks.HasVariants ? ((ModBlocks.HasVariants) to).variants()
            .withVariant(index, from.state(meta)) : index;
        world.setBlock(x, y, z, to, newMeta, 3);
    }

    // ------------------------------------------------------------------ drops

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
        String item = this.variants.get(meta).item;
        if (item != null) {
            return Refs.stack(item, 1);
        }
        return new ItemStack(Item.getItemFromBlock(this), 1, this.variants.itemMeta(meta));
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        ItemStack s = createStackedBlock(world.getBlockMetadata(x, y, z));
        return s == null ? 0 : s.getItemDamage();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        ItemStack s = createStackedBlock(world.getBlockMetadata(x, y, z));
        return s == null ? null : s.getItem();
    }

}
