package com.futureold.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.recipe.Workstations;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Stonecutter: cuts a stone into one of its stonecutting results, one stone per take. */
public class BlockStonecutter extends Block implements BakedModels.Holder {

    public static final int GUI = 3;

    private final String name;

    BlockStonecutter(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        setBlockBounds(0, 0, 0, 1, 9.0F / 16, 1);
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
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 9.0D / 16, z + 1);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!world.isRemote) {
            player.openGui(FutureOld.instance, GUI, world, x, y, z);
        }
        return true;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** 26.3's StonecutterMenu: the input, the result, the recipe chosen (by the client's button: enchantItem). */
    public static class ContainerCutter extends Container {

        public final IInventory input = new InventoryBasic("stonecutter", false, 1) {

            @Override
            public void markDirty() {
                super.markDirty();
                ContainerCutter.this.onCraftMatrixChanged(this);
            }
        };
        public final InventoryCraftResult output = new InventoryCraftResult();
        private final World world;
        private final int x;
        private final int y;
        private final int z;
        /** The recipe chosen, -1 none; the input it was chosen for. */
        public int selected = -1;
        private ItemStack lastInput;
        private long lastSound;

        public ContainerCutter(InventoryPlayer inv, World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            addSlotToContainer(new Slot(this.input, 0, 20, 33));
            addSlotToContainer(new Slot(this.output, 1, 143, 33) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return false;
                }

                @Override
                public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
                    stack.onCrafting(player.worldObj, player, stack.stackSize);
                    ItemStack in = ContainerCutter.this.input.decrStackSize(0, 1);
                    if (in != null) {
                        ContainerCutter.this.update();
                    }
                    long now = player.worldObj.getTotalWorldTime();
                    if (!player.worldObj.isRemote && ContainerCutter.this.lastSound != now) {
                        player.worldObj.playSoundEffect(
                            ContainerCutter.this.x + 0.5D,
                            ContainerCutter.this.y + 0.5D,
                            ContainerCutter.this.z + 0.5D,
                            FutureOld.MOD_ID + ":ui.stonecutter.take_result",
                            1.0F,
                            1.0F);
                        ContainerCutter.this.lastSound = now;
                    }
                    super.onPickupFromSlot(player, stack);
                }
            });
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlotToContainer(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inv, col, 8 + col * 18, 142));
            }
        }

        public List<ItemStack> recipes() {
            return Workstations.stonecutting(this.input.getStackInSlot(0));
        }

        @Override
        public void onCraftMatrixChanged(IInventory inv) {
            ItemStack in = this.input.getStackInSlot(0);
            if (in == null || this.lastInput == null || !in.isItemEqual(this.lastInput)) {
                this.selected = -1;
            }
            this.lastInput = in == null ? null : in.copy();
            update();
        }

        private void update() {
            List<ItemStack> r = recipes();
            if (this.selected >= 0 && this.selected < r.size() && this.input.getStackInSlot(0) != null) {
                this.output.setInventorySlotContents(
                    0,
                    r.get(this.selected)
                        .copy());
            } else {
                this.output.setInventorySlotContents(0, null);
            }
            detectAndSendChanges();
        }

        /** A recipe chosen (both sides). */
        @Override
        public boolean enchantItem(EntityPlayer player, int id) {
            if (id >= 0 && id < recipes().size()) {
                this.selected = id;
                update();
                return true;
            }
            return false;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return this.world.getBlock(this.x, this.y, this.z) instanceof BlockStonecutter
                && player.getDistanceSq(this.x + 0.5D, this.y + 0.5D, this.z + 0.5D) <= 64.0D;
        }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            this.output.setInventorySlotContents(0, null);
            if (!this.world.isRemote) {
                ItemStack in = this.input.getStackInSlotOnClosing(0);
                if (in != null) {
                    player.dropPlayerItemWithRandomChoice(in, false);
                }
            }
        }

        /** Shift-click: the result to the inventory (all it can make), stone to the input, the rest between rows. */
        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = (Slot) this.inventorySlots.get(index);
            if (slot == null || !slot.getHasStack()) {
                return null;
            }
            ItemStack stack = slot.getStack();
            ItemStack copy = stack.copy();
            if (index == 1) {
                if (!mergeItemStack(stack, 2, 38, true)) {
                    return null;
                }
                slot.onSlotChange(stack, copy);
            } else if (index == 0) {
                if (!mergeItemStack(stack, 2, 38, false)) {
                    return null;
                }
            } else if (!Workstations.stonecutting(stack)
                .isEmpty()) {
                    if (!mergeItemStack(stack, 0, 1, false)) {
                        return null;
                    }
                } else if (index < 29) {
                    if (!mergeItemStack(stack, 29, 38, false)) {
                        return null;
                    }
                } else if (!mergeItemStack(stack, 2, 29, false)) {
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
    }

}
