package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Lectern: holds a book anyone can read, pulses redstone on page turn, comparator reads progress. */
public class BlockLectern extends BlockContainer implements BakedModels.Holder {

    public static final int GUI = 12;
    private static final int HAS_BOOK = 4;
    private static final int POWERED = 8;

    private final String name;

    BlockLectern(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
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

    /** isPathfindable: false. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    public static boolean hasBook(int meta) {
        return (meta & HAS_BOOK) != 0;
    }

    /** FACING's clockwise turn's y rotation (toYRot: south 0, west 90, north 180, east 270). */
    public static float clockwiseYRot(int meta) {
        // facing south, west, north, east: clockwise west, north, east, south
        return new float[] { 90.0F, 180.0F, 270.0F, 0.0F }[meta & 3];
    }

    // ------------------------------------------------------------------ shapes

    /** The selection: SHAPES (its slanted top reaches 18 pixels). */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 18.0F / 16.0F, 1.0F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** SHAPE_COLLISION: the base (16 wide, 2 high) and the post (8 wide to 14 high). */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        AxisAlignedBB base = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2.0D / 16, z + 1);
        AxisAlignedBB post = AxisAlignedBB
            .getBoundingBox(x + 4.0D / 16, y + 2.0D / 16, z + 4.0D / 16, x + 12.0D / 16, y + 14.0D / 16, z + 12.0D / 16);
        if (mask.intersectsWith(base)) {
            list.add(base);
        }
        if (mask.intersectsWith(post)) {
            list.add(post);
        }
    }

    // ------------------------------------------------------------------ placing and the book

    /** getStateForPlacement: facing the placer. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
    }

    /** lectern_books: a book and quill or a written book. */
    public static boolean isLecternBook(ItemStack s) {
        return s != null && (s.getItem() == Items.writable_book || s.getItem() == Items.written_book);
    }

    /** useItemOn, useWithoutItem: a book put on it, or the book read. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        if (hasBook(meta)) {
            if (!world.isRemote) {
                player.openGui(FutureOld.instance, GUI, world, x, y, z);
            }
            return true;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (isLecternBook(held)) {
            if (!world.isRemote) {
                placeBook(world, x, y, z, held, player);
            }
            return true;
        }
        return held == null;
    }

    /** placeBook: one of the stack (kept in creative), the book's sound. */
    private static void placeBook(World world, int x, int y, int z, ItemStack held, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            ItemStack book = held.copy();
            book.stackSize = 1;
            if (!player.capabilities.isCreativeMode) {
                held.stackSize--;
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            ((Tile) te).setBook(book);
            resetBookState(world, x, y, z, true);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.book.put", 1.0F, 1.0F);
        }
    }

    /** resetBookState: not powered, with or without a book; the block below told. */
    static void resetBookState(World world, int x, int y, int z, boolean hasBook) {
        int meta = world.getBlockMetadata(x, y, z) & 3 | (hasBook ? HAS_BOOK : 0);
        world.setBlockMetadataWithNotify(x, y, z, meta, 3);
        updateBelow(world, x, y, z);
    }

    /** signalPageChange: powered for 2 ticks, the page's sound (1043). */
    static void signalPageChange(World world, int x, int y, int z) {
        changePowered(world, x, y, z, true);
        world.scheduleBlockUpdate(x, y, z, world.getBlock(x, y, z), 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":item.book.page_turn",
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
    }

    private static void changePowered(World world, int x, int y, int z, boolean powered) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, powered ? meta | POWERED : meta & ~POWERED, 3);
        updateBelow(world, x, y, z);
    }

    private static void updateBelow(World world, int x, int y, int z) {
        world.notifyBlocksOfNeighborChange(x, y - 1, z, world.getBlock(x, y, z));
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        changePowered(world, x, y, z, false);
    }

    // ------------------------------------------------------------------ redstone

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return (world.getBlockMetadata(x, y, z) & POWERED) != 0 ? 15 : 0;
    }

    /** getDirectSignal: up, to the block below. */
    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return side == 1 && (world.getBlockMetadata(x, y, z) & POWERED) != 0 ? 15 : 0;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        return hasBook(world.getBlockMetadata(x, y, z)) && te instanceof Tile ? ((Tile) te).getRedstoneSignal() : 0;
    }

    // ------------------------------------------------------------------ breaking

    /** preRemoveSideEffects: the book dropped a quarter toward its front, a block up; affectNeighborsAfterRemoval. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (hasBook(meta) && te instanceof Tile && ((Tile) te).book != null) {
            int[][] steps = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };
            int[] step = steps[meta & 3];
            EntityItem item = new EntityItem(world, x + 0.5D + 0.25D * step[0], y + 1.0D, z + 0.5D + 0.25D * step[1],
                ((Tile) te).book.copy());
            item.delayBeforeCanPickup = 10;
            world.spawnEntityInWorld(item);
        }
        super.breakBlock(world, x, y, z, block, meta);
        if ((meta & POWERED) != 0) {
            world.notifyBlocksOfNeighborChange(x, y - 1, z, block);
        }
    }

    // ------------------------------------------------------------------ the block entity

    public static class Tile extends TileEntity {

        private ItemStack book;
        private int page;
        private int pageCount;

        public ItemStack getBook() {
            return this.book;
        }

        /** hasBook: a book of pages (writable or written). */
        public boolean hasBook() {
            return isLecternBook(this.book);
        }

        void setBook(ItemStack book) {
            this.book = book;
            this.page = 0;
            this.pageCount = getPageCount(book);
            markDirty();
        }

        public int getPage() {
            return this.page;
        }

        void setPage(int page) {
            int newPage = MathHelper.clamp_int(page, 0, this.pageCount - 1);
            if (newPage != this.page) {
                this.page = newPage;
                markDirty();
                signalPageChange(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
            }
        }

        /** getRedstoneSignal: 14 by how far it is read, and 1 for a book. */
        public int getRedstoneSignal() {
            float progress = this.pageCount > 1 ? this.page / (this.pageCount - 1.0F) : 1.0F;
            return MathHelper.floor_float(progress * 14.0F) + (hasBook() ? 1 : 0);
        }

        /** The book taken: none left, the block without one. */
        ItemStack removeBook() {
            ItemStack b = this.book;
            this.book = null;
            this.page = 0;
            this.pageCount = 0;
            markDirty();
            resetBookState(this.worldObj, this.xCoord, this.yCoord, this.zCoord, false);
            return b;
        }

        private static int getPageCount(ItemStack book) {
            if (book == null || !book.hasTagCompound()) {
                return 0;
            }
            return book.getTagCompound()
                .getTagList("pages", 8)
                .tagCount();
        }

        @Override
        public boolean canUpdate() {
            return false;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.book = tag.hasKey("Book", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Book")) : null;
            this.pageCount = getPageCount(this.book);
            this.page = MathHelper.clamp_int(tag.getInteger("Page"), 0, Math.max(0, this.pageCount - 1));
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.book != null) {
                tag.setTag("Book", this.book.writeToNBT(new NBTTagCompound()));
                tag.setInteger("Page", this.page);
            }
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            writeToNBT(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
            readFromNBT(pkt.func_148857_g());
        }

        /** stillValid of its container: near it (8), with a book. */
        boolean stillValid(EntityPlayer player) {
            return this.worldObj.getTileEntity(this.xCoord, this.yCoord, this.zCoord) == this && hasBook()
                && player.getDistanceSq(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D) <= 64.0D;
        }
    }

    // ------------------------------------------------------------------ the menu

    /** LecternMenu's book slot: the lectern's book (its container, bookAccess). */
    private static final class BookAccess implements IInventory {

        private final Tile tile;
        private ItemStack clientBook;

        BookAccess(Tile tile) {
            this.tile = tile;
        }

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return this.tile == null ? this.clientBook : this.tile.getBook();
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (this.tile == null) {
                this.clientBook = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "container.lectern";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return this.tile == null || this.tile.stillValid(player);
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return false;
        }
    }

    /** Lectern menu: the book slot, the page, and buttons for back, forward, take and go to page. */
    public static final class ContainerLectern extends Container {

        private final Tile tile;
        private final BookAccess access;
        private int page;
        private int sentPage = -1;

        public ContainerLectern(InventoryPlayer inventory, Tile tile) {
            this.tile = tile;
            this.access = new BookAccess(tile);
            addSlotToContainer(new Slot(this.access, 0, -10000, -10000) {

                @Override
                public boolean canTakeStack(EntityPlayer player) {
                    return false;
                }

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return false;
                }
            });
        }

        public ItemStack getBook() {
            return this.access.getStackInSlot(0);
        }

        public int getPage() {
            return this.tile == null ? this.page : this.tile.getPage();
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return this.access.isUseableByPlayer(player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return null;
        }

        @Override
        public void detectAndSendChanges() {
            super.detectAndSendChanges();
            if (this.tile != null && this.tile.getPage() != this.sentPage) {
                this.sentPage = this.tile.getPage();
                for (Object o : this.crafters) {
                    ((ICrafting) o).sendProgressBarUpdate(this, 0, this.sentPage);
                }
            }
        }

        @Override
        public void addCraftingToCrafters(ICrafting crafter) {
            super.addCraftingToCrafters(crafter);
            if (this.tile != null) {
                crafter.sendProgressBarUpdate(this, 0, this.tile.getPage());
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void updateProgressBar(int id, int value) {
            if (id == 0) {
                this.page = value;
            }
        }

        /** clickMenuButton. */
        @Override
        public boolean enchantItem(EntityPlayer player, int id) {
            if (this.tile == null) {
                return true;
            }
            if (id >= 100) {
                this.tile.setPage(id - 100);
                detectAndSendChanges();
                return true;
            }
            switch (id) {
                case 1:
                    this.tile.setPage(this.tile.getPage() - 1);
                    detectAndSendChanges();
                    return true;
                case 2:
                    this.tile.setPage(this.tile.getPage() + 1);
                    detectAndSendChanges();
                    return true;
                case 3:
                    if (!player.capabilities.allowEdit) {
                        return false;
                    }
                    ItemStack book = this.tile.removeBook();
                    if (book != null && !player.inventory.addItemStackToInventory(book)) {
                        player.dropPlayerItemWithRandomChoice(book, false);
                    }
                    return true;
                default:
                    return false;
            }
        }

        /** The client's menu (no block entity). */
        public static ContainerLectern client(InventoryPlayer inventory) {
            return new ContainerLectern(inventory, null);
        }

        /** The number of pages of its book. */
        public int pageCount() {
            return Tile.getPageCount(getBook());
        }

        /** The text of a page of its book. */
        public String pageText(int page) {
            ItemStack b = getBook();
            if (b == null || !b.hasTagCompound()) {
                return "";
            }
            NBTTagList pages = b.getTagCompound()
                .getTagList("pages", 8);
            return page >= 0 && page < pages.tagCount() ? pages.getStringTagAt(page) : "";
        }
    }
}
