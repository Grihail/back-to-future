package com.futureold.block;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Chiseled bookshelf: six book slots on its front, the comparator reads the last one used. */
public class BlockChiseledBookshelf extends BlockContainer implements BakedModels.Holder, BakedModels.Keyed {

    private final Variants variants;
    private final String name;

    BlockChiseledBookshelf(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.name = spec.name;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
        int f = world.getBlockMetadata(x, y, z) & 3;
        TileEntity te = world.getTileEntity(x, y, z);
        String[] keys = new String[7];
        keys[0] = f + "/base";
        for (int i = 0; i < 6; i++) {
            boolean full = te instanceof Tile && ((Tile) te).books[i] != null;
            keys[i + 1] = f + "/" + i + (full ? "o" : "e");
        }
        return keys;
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
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
    }

    /** 26.3's bookshelf_books. */
    static boolean isBook(ItemStack s) {
        if (s == null) {
            return false;
        }
        Item i = s.getItem();
        return i == Items.book || i == Items.enchanted_book || i == Items.writable_book || i == Items.written_book;
    }

    /** The slot clicked on the front (0 to 5), or -1. */
    private static int slot(int meta, int side, float hx, float hy, float hz) {
        int col = BlockItemShelf.slot(meta, side, hx, hz);
        return col < 0 ? -1 : (hy >= 0.5F ? 0 : 3) + col;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int slot = slot(world.getBlockMetadata(x, y, z), side, hx, hy, hz);
        TileEntity te = world.getTileEntity(x, y, z);
        if (slot < 0 || !(te instanceof Tile)) {
            return false;
        }
        Tile t = (Tile) te;
        ItemStack held = player.getCurrentEquippedItem();
        ItemStack book = t.books[slot];
        if (book == null && !isBook(held)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        String sound;
        boolean enchanted;
        if (book == null) {
            t.books[slot] = held.splitStack(1);
            if (player.capabilities.isCreativeMode) {
                held.stackSize++;
            } else if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            enchanted = t.books[slot].getItem() == Items.enchanted_book;
            sound = "insert";
        } else {
            t.books[slot] = null;
            if (!player.inventory.addItemStackToInventory(book)) {
                player.dropPlayerItemWithRandomChoice(book, false);
            }
            enchanted = book.getItem() == Items.enchanted_book;
            sound = "pickup";
        }
        t.last = slot;
        t.sync();
        world.func_147453_f(x, y, z, this);
        player.inventory.markDirty();
        if (player instanceof net.minecraft.entity.player.EntityPlayerMP) {
            ((net.minecraft.entity.player.EntityPlayerMP) player).sendContainerToPlayer(player.inventoryContainer);
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.chiseled_bookshelf." + sound + (enchanted ? ".enchanted" : ""),
            1.0F,
            1.0F);
        return true;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile && ((Tile) te).last >= 0 ? ((Tile) te).last + 1 : 0;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            for (int i = 0; i < 6; i++) {
                if (((Tile) te).books[i] != null) {
                    dropBlockAsItem(world, x, y, z, ((Tile) te).books[i]);
                    ((Tile) te).books[i] = null;
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    /** Only with silk touch (26.3's loot). */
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

    /** The six books and the last slot used. */
    public static class Tile extends TileEntity {

        public final ItemStack[] books = new ItemStack[6];
        int last = -1;

        @Override
        public boolean canUpdate() {
            return false;
        }

        void sync() {
            markDirty();
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }

        private void write(NBTTagCompound tag) {
            for (int i = 0; i < 6; i++) {
                if (this.books[i] != null) {
                    tag.setTag("Book" + i, this.books[i].writeToNBT(new NBTTagCompound()));
                }
            }
            tag.setByte("Last", (byte) this.last);
        }

        private void read(NBTTagCompound tag) {
            for (int i = 0; i < 6; i++) {
                this.books[i] = tag.hasKey("Book" + i) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Book" + i))
                    : null;
            }
            this.last = tag.getByte("Last");
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            write(tag);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            read(tag);
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            write(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            read(packet.func_148857_g());
            this.worldObj.markBlockRangeForRenderUpdate(
                this.xCoord,
                this.yCoord,
                this.zCoord,
                this.xCoord,
                this.yCoord,
                this.zCoord);
        }
    }

}
