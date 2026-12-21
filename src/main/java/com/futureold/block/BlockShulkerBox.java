package com.futureold.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Shulker boxes: 2 colors per id, meta = variant << 3 | facing; drop themselves with their contents. */
public class BlockShulkerBox extends BlockContainer implements ModBlocks.HasVariants {

    public static final int GUI = 0;

    private final Variants variants;

    BlockShulkerBox(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    /** The dye of the variant, "none" for the plain box. */
    public String color(int meta) {
        return this.variants.get(meta).special;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, 0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public int getRenderType() {
        return -1;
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
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        return meta & ~7 | side;
    }

    /** 26.3's canOpen: the half block the lid rises into is free. */
    private static boolean canOpen(World world, int x, int y, int z) {
        int f = world.getBlockMetadata(x, y, z) & 7;
        int ax = x + Facing.offsetsXForSide[f];
        int ay = y + Facing.offsetsYForSide[f];
        int az = z + Facing.offsetsZForSide[f];
        return world.getBlock(ax, ay, az)
            .getCollisionBoundingBoxFromPool(world, ax, ay, az) == null;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!world.isRemote && canOpen(world, x, y, z)) {
            // its loot for the player first (createMenu: unpackLootTable)
            LootContainers.opened((IInventory) world.getTileEntity(x, y, z), player);
            player.openGui(FutureOld.instance, GUI, world, x, y, z);
            com.futureold.entity.PiglinAi.angerNearbyPiglins(player, true);
        }
        return true;
    }

    // ------------------------------------------------------------------ dropping with its contents

    /** The item of the box at a place with what the box holds. */
    ItemStack itemOf(Tile t, int meta) {
        ItemStack stack = new ItemStack(Item.getItemFromBlock(this), 1, this.variants.itemMeta(meta));
        if (!t.isEmpty()) {
            NBTTagCompound tag = new NBTTagCompound();
            NBTTagCompound be = new NBTTagCompound();
            t.writeItems(be);
            tag.setTag("BlockEntityTag", be);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            ((Tile) te).creative = player.capabilities.isCreativeMode;
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile && !world.isRemote) {
            Tile t = (Tile) te;
            if (!(t.creative && t.isEmpty())) {
                EntityItem e = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, itemOf(t, meta));
                e.delayBeforeCanPickup = 10;
                world.spawnEntityInWorld(e);
            }
            t.items = new ItemStack[27];
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    public ItemStack getPickBlock(net.minecraft.util.MovingObjectPosition target, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        return te instanceof Tile ? itemOf((Tile) te, meta)
            : new ItemStack(Item.getItemFromBlock(this), 1, this.variants.itemMeta(meta));
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return Container.calcRedstoneFromInventory((IInventory) world.getTileEntity(x, y, z));
    }

    public static boolean isShulkerBox(ItemStack stack) {
        return stack != null && Block.getBlockFromItem(stack.getItem()) instanceof BlockShulkerBox;
    }

    /** The box's slots and lid (26.3's ShulkerBoxBlockEntity: up 0.1 a tick while open, down while shut). */
    public static class Tile extends TileInventory {

        public float progress;
        public float prevProgress;
        boolean creative;

        @Override
        protected String name() {
            Block b = getBlockType();
            return b instanceof BlockShulkerBox
                ? "tile.futureold." + ((BlockShulkerBox) b).variants.get(getBlockMetadata()).id + ".name"
                : "container.shulkerBox";
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return !isShulkerBox(stack);
        }

        @Override
        public void updateEntity() {
            this.prevProgress = this.progress;
            if (this.viewers > 0) {
                this.progress = Math.min(1.0F, this.progress + 0.1F);
            } else {
                this.progress = Math.max(0.0F, this.progress - 0.1F);
            }
        }

        @Override
        protected void changedViewers(boolean opened) {
            super.changedViewers(opened);
            if (this.worldObj == null || this.worldObj.isRemote || (opened ? this.viewers != 1 : this.viewers != 0)) {
                return;
            }
            this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.shulker_box." + (opened ? "open" : "close"),
                0.5F,
                this.worldObj.rand.nextFloat() * 0.1F + 0.9F);
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setByte("Viewers", (byte) this.viewers);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            this.viewers = packet.func_148857_g()
                .getByte("Viewers");
        }
    }

    /** The box's 27 slots over the player's inventory; shulker boxes do not go in. */
    public static class ContainerBox extends Container {

        private final IInventory box;

        public ContainerBox(InventoryPlayer player, IInventory box) {
            this.box = box;
            box.openInventory();
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    addSlotToContainer(new Slot(box, c + r * 9, 8 + c * 18, 18 + r * 18) {

                        @Override
                        public boolean isItemValid(ItemStack stack) {
                            return !isShulkerBox(stack);
                        }
                    });
                }
            }
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    addSlotToContainer(new Slot(player, c + r * 9 + 9, 8 + c * 18, 84 + r * 18));
                }
            }
            for (int c = 0; c < 9; c++) {
                addSlotToContainer(new Slot(player, c, 8 + c * 18, 142));
            }
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return this.box.isUseableByPlayer(player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = (Slot) this.inventorySlots.get(index);
            if (slot == null || !slot.getHasStack()) {
                return null;
            }
            ItemStack s = slot.getStack();
            ItemStack copy = s.copy();
            if (index < 27) {
                if (!mergeItemStack(s, 27, 63, true)) {
                    return null;
                }
            } else if (isShulkerBox(s) || !mergeItemStack(s, 0, 27, false)) {
                return null;
            }
            if (s.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            return copy;
        }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            this.box.closeInventory();
        }
    }

    /** The item: one in a stack, its contents listed as 26.3's (five, then how many more). */
    public static class ItemShulkerBox extends ItemBlockVariants {

        public ItemShulkerBox(Block block) {
            super(block);
            setMaxStackSize(1);
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz, int meta) {
            if (!super.placeBlockAt(stack, player, world, x, y, z, side, hx, hy, hz, meta)) {
                return false;
            }
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof Tile && stack.hasTagCompound()
                && stack.getTagCompound()
                    .hasKey("BlockEntityTag")) {
                ((Tile) te).readItems(
                    stack.getTagCompound()
                        .getCompoundTag("BlockEntityTag"));
            }
            return true;
        }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "unchecked", "rawtypes" })
        public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
            if (!stack.hasTagCompound() || !stack.getTagCompound()
                .hasKey("BlockEntityTag")) {
                return;
            }
            Tile t = new Tile();
            t.readItems(
                stack.getTagCompound()
                    .getCompoundTag("BlockEntityTag"));
            int shown = 0;
            int more = 0;
            for (ItemStack s : t.items) {
                if (s == null) {
                    continue;
                }
                if (shown < 5) {
                    lines.add(s.getDisplayName() + " x" + s.stackSize);
                    shown++;
                } else {
                    more++;
                }
            }
            if (more > 0) {
                lines.add("§o" + StatCollector.translateToLocalFormatted("futureold.container.more", more));
            }
        }
    }

}
