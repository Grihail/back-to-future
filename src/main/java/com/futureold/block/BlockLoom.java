package com.futureold.block;

import java.util.ArrayList;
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
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Loom: adds a banner pattern layer in the dye's color, up to 6; meta is the facing. */
public class BlockLoom extends Block implements BakedModels.Holder {

    public static final int GUI = 5;

    private final String name;

    BlockLoom(Spec.BlockSpec spec, Material material) {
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

    /** Facing the placer. */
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

    /** 26.3's LoomMenu: banner, dye and pattern slots, the result; the pattern chosen by the client (enchantItem). */
    public static class ContainerLoom extends Container {

        public final IInventory input = new InventoryBasic("loom", false, 3) {

            @Override
            public void markDirty() {
                super.markDirty();
                ContainerLoom.this.onCraftMatrixChanged(this);
            }
        };
        private final InventoryCraftResult output = new InventoryCraftResult();
        private final World world;
        private final int x;
        private final int y;
        private final int z;
        /** The pattern chosen (an index of selectable()), -1 none. */
        public int selected = -1;
        private ItemStack lastPattern;
        private long lastSound;

        public ContainerLoom(InventoryPlayer inv, World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            addSlotToContainer(new Slot(this.input, 0, 13, 26) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return s.getItem() instanceof BlockBanner.ItemBanner;
                }
            });
            addSlotToContainer(new Slot(this.input, 1, 33, 26) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return BannerPatterns.dyeColor(s) >= 0;
                }
            });
            addSlotToContainer(new Slot(this.input, 2, 23, 45) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return BannerPatterns.patterns(s) != null;
                }
            });
            addSlotToContainer(new Slot(this.output, 3, 143, 57) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return false;
                }

                @Override
                public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
                    ContainerLoom.this.input.decrStackSize(0, 1);
                    ContainerLoom.this.input.decrStackSize(1, 1);
                    long now = player.worldObj.getTotalWorldTime();
                    if (!player.worldObj.isRemote && ContainerLoom.this.lastSound != now) {
                        player.worldObj.playSoundEffect(
                            ContainerLoom.this.x + 0.5D,
                            ContainerLoom.this.y + 0.5D,
                            ContainerLoom.this.z + 0.5D,
                            FutureOld.MOD_ID + ":ui.loom.take_result",
                            1.0F,
                            1.0F);
                        ContainerLoom.this.lastSound = now;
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

        public ItemStack banner() {
            return this.input.getStackInSlot(0);
        }

        public ItemStack dye() {
            return this.input.getStackInSlot(1);
        }

        public ItemStack patternItem() {
            return this.input.getStackInSlot(2);
        }

        /** The patterns offered now. */
        public List<String> selectable() {
            return BannerPatterns.selectable(patternItem());
        }

        /** The banner has as many layers as the loom adds. */
        public boolean full() {
            return BannerPatterns.of(banner())
                .size() >= BannerPatterns.MAX;
        }

        /** 26.3's: the patterns shown when a banner (not full) and a dye are in. */
        public boolean showsPatterns() {
            return banner() != null && dye() != null && !full();
        }

        @Override
        public void onCraftMatrixChanged(IInventory inv) {
            ItemStack p = patternItem();
            boolean same = p == null ? this.lastPattern == null
                : this.lastPattern != null && p.isItemEqual(this.lastPattern);
            if (!same) {
                // Another pattern item: its only pattern chosen, else none
                this.selected = selectable().size() == 1 && p != null ? 0 : -1;
            }
            this.lastPattern = p == null ? null : p.copy();
            update();
        }

        private void update() {
            List<String> list = selectable();
            ItemStack out = null;
            int color = BannerPatterns.dyeColor(dye());
            if (showsPatterns() && color >= 0 && this.selected >= 0 && this.selected < list.size()) {
                List<BannerPatterns.Layer> layers = new ArrayList<>(BannerPatterns.of(banner()));
                layers.add(new BannerPatterns.Layer(list.get(this.selected), color));
                out = BannerPatterns.with(banner(), layers);
            }
            this.output.setInventorySlotContents(0, out);
            detectAndSendChanges();
        }

        /** A pattern chosen (both sides). */
        @Override
        public boolean enchantItem(EntityPlayer player, int id) {
            if (id >= 0 && id < selectable().size()) {
                this.selected = id;
                update();
                return true;
            }
            return false;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return this.world.getBlock(this.x, this.y, this.z) instanceof BlockLoom
                && player.getDistanceSq(this.x + 0.5D, this.y + 0.5D, this.z + 0.5D) <= 64.0D;
        }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            this.output.setInventorySlotContents(0, null);
            if (!this.world.isRemote) {
                for (int i = 0; i < 3; i++) {
                    ItemStack s = this.input.getStackInSlotOnClosing(i);
                    if (s != null) {
                        player.dropPlayerItemWithRandomChoice(s, false);
                    }
                }
            }
        }

        /** Shift-click: the result to the inventory, banners, dyes and pattern items to their slots. */
        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = (Slot) this.inventorySlots.get(index);
            if (slot == null || !slot.getHasStack()) {
                return null;
            }
            ItemStack stack = slot.getStack();
            ItemStack copy = stack.copy();
            if (index <= 3) {
                if (!mergeItemStack(stack, 4, 40, index == 3)) {
                    return null;
                }
                slot.onSlotChange(stack, copy);
            } else if (stack.getItem() instanceof BlockBanner.ItemBanner) {
                if (!mergeItemStack(stack, 0, 1, false)) {
                    return null;
                }
            } else if (BannerPatterns.dyeColor(stack) >= 0) {
                if (!mergeItemStack(stack, 1, 2, false)) {
                    return null;
                }
            } else if (BannerPatterns.patterns(stack) != null) {
                if (!mergeItemStack(stack, 2, 3, false)) {
                    return null;
                }
            } else if (index < 31) {
                if (!mergeItemStack(stack, 31, 40, false)) {
                    return null;
                }
            } else if (!mergeItemStack(stack, 4, 31, false)) {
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
