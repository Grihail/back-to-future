package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Barrel: 27 slots in the chest GUI, meta is facing plus open bit. */
public class BlockBarrel extends BlockContainer implements BakedModels.Holder {

    static final int OPEN = 8;
    /** Vanilla's sides (down, up, north, south, west, east) as the barrel's facings. */
    private static final int[] FROM_SIDE = { 1, 0, 2, 3, 4, 5 };

    private final Variants variants;
    private final String name;

    BlockBarrel(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.name = spec.name;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, 0);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        world.setBlockMetadataWithNotify(
            x,
            y,
            z,
            FROM_SIDE[BlockPistonBase.determineOrientation(world, x, y, z, placer)],
            2);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof Tile) {
            player.displayGUIChest((Tile) world.getTileEntity(x, y, z));
            com.futureold.entity.PiglinAi.angerNearbyPiglins(player, true);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof IInventory) {
            dropContents(world, x, y, z, (IInventory) te);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    /** What a container holds, scattered as vanilla's chests scatter it. */
    static void dropContents(World world, int x, int y, int z, IInventory inv) {
        Random r = world.rand;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s == null) {
                continue;
            }
            float dx = r.nextFloat() * 0.8F + 0.1F;
            float dy = r.nextFloat() * 0.8F + 0.1F;
            float dz = r.nextFloat() * 0.8F + 0.1F;
            while (s.stackSize > 0) {
                int n = Math.min(s.stackSize, r.nextInt(21) + 10);
                s.stackSize -= n;
                net.minecraft.entity.item.EntityItem e = new net.minecraft.entity.item.EntityItem(
                    world,
                    x + dx,
                    y + dy,
                    z + dz,
                    new ItemStack(s.getItem(), n, s.getItemDamage()));
                if (s.hasTagCompound()) {
                    e.getEntityItem()
                        .setTagCompound(
                            (net.minecraft.nbt.NBTTagCompound) s.getTagCompound()
                                .copy());
                }
                e.motionX = r.nextGaussian() * 0.05D;
                e.motionY = r.nextGaussian() * 0.05D + 0.2D;
                e.motionZ = r.nextGaussian() * 0.05D;
                world.spawnEntityInWorld(e);
            }
            inv.setInventorySlotContents(i, null);
        }
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return Container.calcRedstoneFromInventory((IInventory) world.getTileEntity(x, y, z));
    }

    /** The barrel's slots; open while looked into (server: the meta, and 26.3's sounds). */
    public static class Tile extends TileInventory {

        @Override
        protected String name() {
            return "tile.futureold.barrel.name";
        }

        @Override
        protected void changedViewers(boolean opened) {
            super.changedViewers(opened);
            if (this.worldObj == null || this.worldObj.isRemote) {
                return;
            }
            int meta = this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord);
            boolean open = this.viewers > 0;
            if (open == ((meta & OPEN) != 0)) {
                return;
            }
            this.worldObj.setBlockMetadataWithNotify(
                this.xCoord,
                this.yCoord,
                this.zCoord,
                open ? meta | OPEN : meta & ~OPEN,
                3);
            this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.barrel." + (open ? "open" : "close"),
                0.5F,
                this.worldObj.rand.nextFloat() * 0.1F + 0.9F);
        }
    }

}
