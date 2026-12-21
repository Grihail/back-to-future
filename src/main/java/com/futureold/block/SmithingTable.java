package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;
import com.futureold.recipe.Smithing;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Smithing table: opens the smithing screen on click; the block itself is one of the mod's plain cubes. */
public final class SmithingTable {

    public static final int GUI = 7;

    private SmithingTable() {}

    static boolean is(World world, int x, int y, int z) {
        Block b = ModBlocks.get("smithing_table");
        return b != null && world.getBlock(x, y, z) == b
            && world.getBlockMetadata(x, y, z) == ModBlocks.metaOf("smithing_table");
    }

    /** SmithingTableBlock.useWithoutItem: a click on the table opens it (not while sneaking with an item). */
    public static final class Opener {

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                || !is(event.world, event.x, event.y, event.z)
                || event.entityPlayer.isSneaking() && event.entityPlayer.getHeldItem() != null) {
                return;
            }
            event.setCanceled(true);
            event.entityPlayer.swingItem();
            if (event.world.isRemote) {
                // A click the client cancels never reaches the server: sent on by hand
                com.futureold.FutureOld.proxy.sendClick(event);
            } else {
                event.entityPlayer.openGui(FutureOld.instance, GUI, event.world, event.x, event.y, event.z);
            }
        }
    }

    /** 26.3's SmithingMenu: slots template (8, 48), base (26, 48), addition (44, 48), result (98, 48). */
    public static class ContainerSmithing extends Container {

        public final IInventory input = new InventoryBasic("smithing", false, 3) {

            @Override
            public void markDirty() {
                super.markDirty();
                ContainerSmithing.this.onCraftMatrixChanged(this);
            }
        };
        private final InventoryCraftResult output = new InventoryCraftResult();
        private final World world;
        private final int x, y, z;
        /** hasRecipeError: all three in and no result (synced to the screen as a progress bar). */
        public boolean error;
        private Boolean sent;

        public ContainerSmithing(InventoryPlayer inv, World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            addSlotToContainer(new Slot(this.input, 0, 8, 48) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return Smithing.isTemplate(s);
                }
            });
            addSlotToContainer(new Slot(this.input, 1, 26, 48) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return Smithing.isBase(s);
                }
            });
            addSlotToContainer(new Slot(this.input, 2, 44, 48) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return Smithing.isAddition(s);
                }
            });
            addSlotToContainer(new Slot(this.output, 3, 98, 48) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return false;
                }

                @Override
                public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
                    if (!player.worldObj.isRemote) {
                        com.futureold.advancement.AdvancementEvents.smithed(
                            player,
                            ContainerSmithing.this.input.getStackInSlot(0),
                            ContainerSmithing.this.input.getStackInSlot(1),
                            ContainerSmithing.this.input.getStackInSlot(2));
                    }
                    for (int i = 0; i < 3; i++) {
                        ContainerSmithing.this.input.decrStackSize(i, 1);
                    }
                    if (!player.worldObj.isRemote) {
                        // LevelEvent 1044
                        player.worldObj.playSoundEffect(
                            ContainerSmithing.this.x + 0.5D,
                            ContainerSmithing.this.y + 0.5D,
                            ContainerSmithing.this.z + 0.5D,
                            FutureOld.MOD_ID + ":block.smithing_table.use",
                            1.0F,
                            player.worldObj.rand.nextFloat() * 0.1F + 0.9F);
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

        @Override
        public void onCraftMatrixChanged(IInventory inv) {
            ItemStack t = this.input.getStackInSlot(0), b = this.input.getStackInSlot(1),
                a = this.input.getStackInSlot(2);
            ItemStack out = t != null && b != null && a != null ? Smithing.result(t, b, a) : null;
            this.output.setInventorySlotContents(0, out);
            this.error = t != null && b != null && a != null && out == null;
            detectAndSendChanges();
        }

        @Override
        public void detectAndSendChanges() {
            super.detectAndSendChanges();
            if (this.sent == null || this.sent != this.error) {
                this.sent = this.error;
                for (Object c : this.crafters) {
                    ((ICrafting) c).sendProgressBarUpdate(this, 0, this.error ? 1 : 0);
                }
            }
        }

        @Override
        public void addCraftingToCrafters(ICrafting crafter) {
            super.addCraftingToCrafters(crafter);
            crafter.sendProgressBarUpdate(this, 0, this.error ? 1 : 0);
        }

        @Override
        public void updateProgressBar(int id, int value) {
            if (id == 0) {
                this.error = value != 0;
            }
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return is(this.world, this.x, this.y, this.z)
                && player.getDistanceSq(this.x + 0.5D, this.y + 0.5D, this.z + 0.5D) <= 64.0D;
        }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            if (!this.world.isRemote) {
                for (int i = 0; i < 3; i++) {
                    ItemStack s = this.input.getStackInSlotOnClosing(i);
                    if (s != null) {
                        player.dropPlayerItemWithRandomChoice(s, false);
                    }
                }
            }
        }

        /** ItemCombinerMenu.quickMoveStack: into the first input slot that takes it and is empty. */
        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = (Slot) this.inventorySlots.get(index);
            if (slot == null || !slot.getHasStack()) {
                return null;
            }
            ItemStack stack = slot.getStack();
            ItemStack copy = stack.copy();
            if (index == 3) {
                if (!mergeItemStack(stack, 4, 40, true)) {
                    return null;
                }
                slot.onSlotChange(stack, copy);
            } else if (index < 3) {
                if (!mergeItemStack(stack, 4, 40, false)) {
                    return null;
                }
            } else {
                int to = -1;
                for (int i = 0; i < 3 && to < 0; i++) {
                    Slot in = (Slot) this.inventorySlots.get(i);
                    if (!in.getHasStack() && in.isItemValid(stack)) {
                        to = i;
                    }
                }
                if (to >= 0) {
                    if (!mergeItemStack(stack, to, to + 1, false)) {
                        return null;
                    }
                } else if (index < 31) {
                    if (!mergeItemStack(stack, 31, 40, false)) {
                        return null;
                    }
                } else if (!mergeItemStack(stack, 4, 31, false)) {
                    return null;
                }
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
