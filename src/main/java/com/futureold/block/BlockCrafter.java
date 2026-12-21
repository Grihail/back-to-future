package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.PositionImpl;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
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

/** Crafter: on a rising signal crafts once from its 3x3 grid into the container in front or onto the ground. */
public class BlockCrafter extends Block implements ITileEntityProvider, BakedModels.Holder, BakedModels.Keyed {

    public static final int GUI = 6;
    /** The front of each orientation (1.7.10's sides): down x4, up x4, west, east, north, south. */
    static final int[] FRONT = { 0, 0, 0, 0, 1, 1, 1, 1, 4, 5, 2, 3 };
    /** By front down or up: the orientation index for a top east, north, south, west. */
    private static final int[] TOP_ORDER = { 5, 2, 3, 4 };

    private final String name;

    BlockCrafter(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        boolean triggered = te instanceof Tile && ((Tile) te).triggered;
        boolean crafting = te instanceof Tile && ((Tile) te).crafting;
        return new String[] { (world.getBlockMetadata(x, y, z) % 12) + "/" + (triggered ? 1 : 0) + (crafting ? 1 : 0) };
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
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    private static Tile tile(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile ? (Tile) te : null;
    }

    // ------------------------------------------------------------------ placing

    /** Front toward the placer; facing up or down, its top points the way the placer faces. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        // south, west, north, east as 1.7.10's sides
        int horizontal = new int[] { 3, 4, 2, 5 }[look];
        int orientation;
        if (placer.rotationPitch > 45.0F) {
            // Looking down: its front up, its top the way the placer faces
            orientation = 4 + topIndex(horizontal);
        } else if (placer.rotationPitch < -45.0F) {
            orientation = topIndex(horizontal ^ 1);
        } else {
            int front = horizontal ^ 1;
            orientation = front == 4 ? 8 : front == 5 ? 9 : front == 2 ? 10 : 11;
        }
        world.setBlockMetadataWithNotify(x, y, z, orientation, 2);
        Tile t = tile(world, x, y, z);
        if (t != null && world.isBlockIndirectlyGettingPowered(x, y, z)) {
            t.setTriggered(true);
            world.scheduleBlockUpdate(x, y, z, this, 4);
        }
    }

    private static int topIndex(int side) {
        for (int i = 0; i < 4; i++) {
            if (TOP_ORDER[i] == side) {
                return i;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ redstone

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        Tile t = tile(world, x, y, z);
        if (t == null) {
            return;
        }
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        if (powered && !t.triggered) {
            world.scheduleBlockUpdate(x, y, z, this, 4);
            t.setTriggered(true);
        } else if (!powered && t.triggered) {
            t.crafting = false;
            t.setTriggered(false);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Tile t = tile(world, x, y, z);
        if (t != null && !world.isRemote) {
            craft(world, x, y, z, t);
        }
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        Tile t = tile(world, x, y, z);
        return t == null ? 0 : t.signal();
    }

    // ------------------------------------------------------------------ crafting

    /** A crafting grid of the tile's items (a container nothing watches). */
    static InventoryCrafting grid(IInventory items) {
        InventoryCrafting grid = new InventoryCrafting(new Container() {

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return false;
            }

            @Override
            public void onCraftMatrixChanged(IInventory inventory) {}
        }, 3, 3);
        for (int i = 0; i < 9; i++) {
            ItemStack s = items.getStackInSlot(i);
            grid.setInventorySlotContents(i, s == null ? null : s.copy());
        }
        return grid;
    }

    /** What the grid would make, or null (as the crafting table's: its recipes and the repair of two worn tools). */
    static ItemStack result(World world, InventoryCrafting grid) {
        ItemStack out = CraftingManager.getInstance()
            .findMatchingRecipe(grid, world);
        return out == null || out.stackSize <= 0 ? null : out;
    }

    /** dispenseFrom: one craft, its result and leftovers out of the front, one of each item used. */
    private void craft(World world, int x, int y, int z, Tile t) {
        InventoryCrafting grid = grid(t);
        ItemStack result = result(world, grid);
        if (result == null) {
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.crafter.fail", 1.0F, 1.0F);
            return;
        }
        t.craftingTicks = 6;
        t.setCrafting(true);
        int front = FRONT[world.getBlockMetadata(x, y, z) % 12];
        dispense(world, x, y, z, t, front, result, result);
        for (int i = 0; i < 9; i++) {
            ItemStack s = grid.getStackInSlot(i);
            if (s != null && s.getItem()
                .hasContainerItem(s)) {
                ItemStack left = s.getItem()
                    .getContainerItem(s);
                if (left != null && (!left.isItemStackDamageable() || left.getItemDamage() <= left.getMaxDamage())) {
                    dispense(world, x, y, z, t, front, left, result);
                }
            }
        }
        for (int i = 0; i < 9; i++) {
            if (t.items[i] != null && --t.items[i].stackSize <= 0) {
                t.items[i] = null;
            }
        }
        t.markDirty();
    }

    /** Puts the result into the container in front, throws out the rest, then fires crafter_recipe_crafted. */
    private void dispense(World world, int x, int y, int z, Tile t, int front, ItemStack stack, ItemStack made) {
        int fx = x + Facing.offsetsXForSide[front];
        int fy = y + Facing.offsetsYForSide[front];
        int fz = z + Facing.offsetsZForSide[front];
        IInventory into = TileEntityHopper.func_145893_b(world, fx, fy, fz);
        ItemStack left = stack.copy();
        int from = front ^ 1;
        if (into != null && (into instanceof Tile || left.stackSize > into.getInventoryStackLimit())) {
            while (left.stackSize > 0) {
                ItemStack one = left.copy();
                one.stackSize = 1;
                if (TileEntityHopper.func_145889_a(into, one, from) != null) {
                    break;
                }
                left.stackSize--;
            }
        } else if (into != null) {
            while (left != null && left.stackSize > 0) {
                int before = left.stackSize;
                left = TileEntityHopper.func_145889_a(into, left, from);
                if (left != null && left.stackSize == before) {
                    break;
                }
            }
        }
        if (left != null && left.stackSize > 0) {
            double cx = x + 0.5D + 0.7D * Facing.offsetsXForSide[front];
            double cy = y + 0.5D + 0.7D * Facing.offsetsYForSide[front];
            double cz = z + 0.5D + 0.7D * Facing.offsetsZForSide[front];
            BehaviorDefaultDispenseItem
                .doDispense(world, left, 6, EnumFacing.getFront(front), new PositionImpl(cx, cy, cz));
            com.futureold.advancement.AdvancementEvents.crafterCrafted(world, x, y, z, t, made);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.crafter.craft", 1.0F, 1.0F);
            world.addBlockEvent(x, y, z, this, 2, front);
        }
    }

    /** Event 1: the tile's flags; event 2: the white smoke out of a face (26.3's level event 2010). */
    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        if (id == 2) {
            if (world.isRemote) {
                FutureOld.proxy.whiteSmoke(world, x, y, z, param);
            }
            return true;
        }
        Tile t = tile(world, x, y, z);
        return t != null && t.receiveClientEvent(id, param);
    }

    // ------------------------------------------------------------------ the screen and breaking

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!world.isRemote && tile(world, x, y, z) != null) {
            player.openGui(FutureOld.instance, GUI, world, x, y, z);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        Tile t = tile(world, x, y, z);
        if (t != null) {
            for (int i = 0; i < 9; i++) {
                ItemStack s = t.items[i];
                if (s != null) {
                    EntityItem e = new EntityItem(
                        world,
                        x + 0.1D + world.rand.nextFloat() * 0.8D,
                        y + 0.1D + world.rand.nextFloat() * 0.8D,
                        z + 0.1D + world.rand.nextFloat() * 0.8D,
                        s);
                    e.motionX = world.rand.nextGaussian() * 0.05D;
                    e.motionY = world.rand.nextGaussian() * 0.05D + 0.2D;
                    e.motionZ = world.rand.nextGaussian() * 0.05D;
                    world.spawnEntityInWorld(e);
                }
            }
            world.func_147453_f(x, y, z, block);
        }
        super.breakBlock(world, x, y, z, block, meta);
        world.removeTileEntity(x, y, z);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    /** CrafterBlockEntity: 9 slots, which are off, triggered and crafting (for 6 ticks after a craft). */
    public static class Tile extends TileEntity implements IInventory {

        final ItemStack[] items = new ItemStack[9];
        /** Slots turned off, a bit each. */
        int disabled;
        boolean triggered;
        boolean crafting;
        int craftingTicks;
        /** Counts changes of the items, for the screen's result. */
        int changes;

        public boolean isDisabled(int slot) {
            return slot >= 0 && slot < 9 && (this.disabled >> slot & 1) != 0;
        }

        /** setSlotState: only an empty slot is turned off. */
        public void setSlotEnabled(int slot, boolean enabled) {
            if (slot < 0 || slot > 8 || this.items[slot] != null && !enabled) {
                return;
            }
            this.disabled = enabled ? this.disabled & ~(1 << slot) : this.disabled | 1 << slot;
            markDirty();
        }

        int signal() {
            int n = 0;
            for (int i = 0; i < 9; i++) {
                if (this.items[i] != null || isDisabled(i)) {
                    n++;
                }
            }
            return n;
        }

        void setTriggered(boolean triggered) {
            this.triggered = triggered;
            sync();
        }

        void setCrafting(boolean crafting) {
            this.crafting = crafting;
            sync();
        }

        private int flags() {
            return (this.triggered ? 1 : 0) | (this.crafting ? 2 : 0);
        }

        private void sync() {
            if (this.worldObj != null && !this.worldObj.isRemote) {
                this.worldObj.addBlockEvent(this.xCoord, this.yCoord, this.zCoord, getBlockType(), 1, flags());
                markDirty();
            }
        }

        @Override
        public boolean receiveClientEvent(int id, int param) {
            if (id == 1) {
                this.triggered = (param & 1) != 0;
                this.crafting = (param & 2) != 0;
                if (this.worldObj != null && this.worldObj.isRemote) {
                    this.worldObj.markBlockRangeForRenderUpdate(
                        this.xCoord,
                        this.yCoord,
                        this.zCoord,
                        this.xCoord,
                        this.yCoord,
                        this.zCoord);
                }
                return true;
            }
            return super.receiveClientEvent(id, param);
        }

        /** serverTick: crafting ends 6 ticks after a craft. */
        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote || this.craftingTicks <= 0) {
                return;
            }
            if (--this.craftingTicks == 0) {
                setCrafting(false);
            }
        }

        @Override
        public boolean canUpdate() {
            return true;
        }

        // -------------------------------------------------------------- the inventory

        @Override
        public int getSizeInventory() {
            return 9;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return this.items[slot];
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack s = this.items[slot];
            if (s == null) {
                return null;
            }
            ItemStack out = s.stackSize <= count ? s : s.splitStack(count);
            if (out == s) {
                this.items[slot] = null;
            }
            markDirty();
            return out;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        /** setItem: an item put into a slot that is off turns it on. */
        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (isDisabled(slot)) {
                this.disabled &= ~(1 << slot);
            }
            this.items[slot] = stack;
            if (stack != null && stack.stackSize > getInventoryStackLimit()) {
                stack.stackSize = getInventoryStackLimit();
            }
            markDirty();
        }

        @Override
        public void markDirty() {
            this.changes++;
            super.markDirty();
        }

        @Override
        public String getInventoryName() {
            return "container.crafter";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return this.worldObj.getTileEntity(this.xCoord, this.yCoord, this.zCoord) == this
                && player.getDistanceSq(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D) <= 64.0D;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        /** canPlaceItem (hoppers): not into a slot that is off or full, nor while a later slot has a smaller stack. */
        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            if (isDisabled(slot)) {
                return false;
            }
            ItemStack in = this.items[slot];
            if (in == null) {
                return true;
            }
            if (in.stackSize >= in.getMaxStackSize()) {
                return false;
            }
            for (int i = slot + 1; i < 9; i++) {
                if (!isDisabled(i)) {
                    ItemStack s = this.items[i];
                    if (s == null
                        || s.stackSize < in.stackSize && s.isItemEqual(in) && ItemStack.areItemStackTagsEqual(s, in)) {
                        return false;
                    }
                }
            }
            return true;
        }

        // -------------------------------------------------------------- saving

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
            for (int i = 0; i < 9; i++) {
                if (this.items[i] != null) {
                    NBTTagCompound s = new NBTTagCompound();
                    s.setByte("Slot", (byte) i);
                    this.items[i].writeToNBT(s);
                    list.appendTag(s);
                }
            }
            tag.setTag("Items", list);
            tag.setInteger("disabled_slots", this.disabled);
            tag.setBoolean("triggered", this.triggered);
            tag.setBoolean("crafting", this.crafting);
            tag.setInteger("crafting_ticks_remaining", this.craftingTicks);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            java.util.Arrays.fill(this.items, null);
            net.minecraft.nbt.NBTTagList list = tag.getTagList("Items", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound s = list.getCompoundTagAt(i);
                int slot = s.getByte("Slot") & 255;
                if (slot < 9) {
                    this.items[slot] = ItemStack.loadItemStackFromNBT(s);
                }
            }
            this.disabled = tag.getInteger("disabled_slots");
            this.triggered = tag.getBoolean("triggered");
            this.crafting = tag.getBoolean("crafting");
            this.craftingTicks = tag.getInteger("crafting_ticks_remaining");
        }

        /** The clients get its look (triggered, crafting) when the chunk comes. */
        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("flags", flags());
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 1, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            receiveClientEvent(
                1,
                packet.func_148857_g()
                    .getInteger("flags"));
        }
    }

    /** Crafter menu: grid, player inventory and preview; disabled slots and triggered state sync as progress bars. */
    public static class ContainerCrafter extends Container {

        public final Tile tile;
        private final IInventory result = new InventoryBasic("", false, 1);
        private final World world;
        private int seenChanges = -1;
        private final int[] sent = { -1, -1, -1, -1, -1, -1, -1, -1, -1, -1 };
        /** The client's copy of the progress bars. */
        private int disabled;
        private boolean powered;

        public ContainerCrafter(InventoryPlayer player, Tile tile) {
            this.tile = tile;
            this.world = player.player.worldObj;
            for (int y = 0; y < 3; y++) {
                for (int x = 0; x < 3; x++) {
                    final int slot = x + y * 3;
                    addSlotToContainer(new Slot(tile, slot, 26 + x * 18, 17 + y * 18) {

                        @Override
                        public boolean isItemValid(ItemStack stack) {
                            return !isDisabled(slot);
                        }
                    });
                }
            }
            for (int y = 0; y < 3; y++) {
                for (int x = 0; x < 9; x++) {
                    addSlotToContainer(new Slot(player, x + y * 9 + 9, 8 + x * 18, 84 + y * 18));
                }
            }
            for (int x = 0; x < 9; x++) {
                addSlotToContainer(new Slot(player, x, 8 + x * 18, 142));
            }
            addSlotToContainer(new Slot(this.result, 0, 134, 35) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean canTakeStack(EntityPlayer player) {
                    return false;
                }
            });
            this.disabled = tile.disabled;
            this.powered = tile.triggered;
        }

        public boolean isDisabled(int slot) {
            return ((this.world.isRemote ? this.disabled : this.tile.disabled) >> slot & 1) != 0;
        }

        public boolean isPowered() {
            return this.world.isRemote ? this.powered : this.tile.triggered;
        }

        /** The screen's toggle, here at once and on the server by enchantItem. */
        public void setSlotEnabled(int slot, boolean enabled) {
            this.disabled = enabled ? this.disabled & ~(1 << slot) : this.disabled | 1 << slot;
        }

        @Override
        public boolean enchantItem(EntityPlayer player, int id) {
            int slot = id >> 1;
            if (slot < 0 || slot > 8) {
                return false;
            }
            if (this.world.isRemote) {
                setSlotEnabled(slot, (id & 1) != 0);
            } else {
                this.tile.setSlotEnabled(slot, (id & 1) != 0);
            }
            return true;
        }

        @Override
        public void detectAndSendChanges() {
            if (this.seenChanges != this.tile.changes) {
                this.seenChanges = this.tile.changes;
                this.result.setInventorySlotContents(0, result(this.world, grid(this.tile)));
            }
            super.detectAndSendChanges();
            for (int i = 0; i < 10; i++) {
                int v = i < 9 ? this.tile.disabled >> i & 1 : this.tile.triggered ? 1 : 0;
                if (v != this.sent[i]) {
                    for (Object o : this.crafters) {
                        ((ICrafting) o).sendProgressBarUpdate(this, i, v);
                    }
                    this.sent[i] = v;
                }
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void updateProgressBar(int id, int value) {
            if (id < 9) {
                setSlotEnabled(id, value == 0);
            } else if (id == 9) {
                this.powered = value != 0;
            }
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return this.tile.isUseableByPlayer(player);
        }

        /** quickMoveStack: the grid to the inventory (the hotbar first from the end), the inventory to the grid. */
        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = (Slot) this.inventorySlots.get(index);
            if (slot == null || !slot.getHasStack() || index >= 45) {
                return null;
            }
            ItemStack stack = slot.getStack();
            ItemStack copy = stack.copy();
            if (index < 9) {
                if (!mergeItemStack(stack, 9, 45, true)) {
                    return null;
                }
            } else if (!mergeEnabled(stack)) {
                return null;
            }
            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            if (stack.stackSize == copy.stackSize) {
                return null;
            }
            slot.onPickupFromSlot(player, stack);
            return copy;
        }

        /** mergeItemStack over the grid, skipping slots that are off. */
        private boolean mergeEnabled(ItemStack stack) {
            boolean moved = false;
            for (int i = 0; i < 9 && stack.stackSize > 0; i++) {
                Slot s = (Slot) this.inventorySlots.get(i);
                ItemStack in = s.getStack();
                if (in != null && in.getItem() == stack.getItem()
                    && (!stack.getHasSubtypes() || stack.getItemDamage() == in.getItemDamage())
                    && ItemStack.areItemStackTagsEqual(stack, in)) {
                    int room = Math.min(in.getMaxStackSize(), s.getSlotStackLimit()) - in.stackSize;
                    int n = Math.min(room, stack.stackSize);
                    if (n > 0) {
                        in.stackSize += n;
                        stack.stackSize -= n;
                        s.onSlotChanged();
                        moved = true;
                    }
                }
            }
            for (int i = 0; i < 9 && stack.stackSize > 0; i++) {
                Slot s = (Slot) this.inventorySlots.get(i);
                if (!s.getHasStack() && s.isItemValid(stack)) {
                    s.putStack(stack.copy());
                    stack.stackSize = 0;
                    moved = true;
                }
            }
            return moved;
        }
    }
}
