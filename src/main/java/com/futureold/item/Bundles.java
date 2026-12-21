package com.futureold.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.ForgeHooks;

import org.apache.commons.lang3.math.Fraction;

import com.futureold.FutureOld;
import com.futureold.block.BlockBeehive;
import com.futureold.block.BlockShulkerBox;

/** Bundle contents and clicks: a stack list weighing at most one, stored in NBT, handled before vanilla's. */
public final class Bundles {

    public static final String CONTENTS = "bundle_contents";
    public static final String SELECTED = "bundle_selected";
    /** BundleItem.getUseDuration. */
    public static final int USE_TICKS = 200;
    private static final Fraction BUNDLE_IN_BUNDLE_WEIGHT = Fraction.getFraction(1, 16);

    /** The client's copy of the clicked stack while the server handles the click. */
    public static ItemStack clientClicked;

    private Bundles() {}

    public static boolean is(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemBundle;
    }

    // ------------------------------------------------------------------ contents

    /** The stacks in a bundle (copies), the first shown first. */
    public static List<ItemStack> items(ItemStack bundle) {
        List<ItemStack> out = new ArrayList<>();
        NBTTagCompound tag = bundle == null ? null : bundle.getTagCompound();
        if (tag != null && tag.hasKey(CONTENTS)) {
            NBTTagList list = tag.getTagList(CONTENTS, 10);
            for (int i = 0; i < list.tagCount(); i++) {
                ItemStack s = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(i));
                if (s != null && s.stackSize > 0) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    public static int selected(ItemStack bundle) {
        NBTTagCompound tag = bundle == null ? null : bundle.getTagCompound();
        return tag != null && tag.hasKey(SELECTED) ? tag.getInteger(SELECTED) : -1;
    }

    /** The selected stack, or null. */
    public static ItemStack selectedItem(ItemStack bundle) {
        int i = selected(bundle);
        List<ItemStack> items = items(bundle);
        return i < 0 || i >= items.size() ? null : items.get(i);
    }

    /** The total weight (null when too heavy to count: BundleContents.weight's error). */
    public static Fraction weight(ItemStack bundle) {
        return contentWeight(items(bundle));
    }

    /** BundleItem.getFullnessDisplay's weight, one if it cannot be counted (getWeightSafe). */
    public static Fraction weightSafe(ItemStack bundle) {
        Fraction w = weight(bundle);
        return w == null ? Fraction.ONE : w;
    }

    private static Fraction contentWeight(List<ItemStack> items) {
        try {
            Fraction weight = Fraction.ZERO;
            for (ItemStack s : items) {
                Fraction w = weightOf(s);
                if (w == null) {
                    return null;
                }
                weight = weight.add(w.multiplyBy(Fraction.getFraction(s.stackSize, 1)));
            }
            return weight;
        } catch (ArithmeticException e) {
            return null;
        }
    }

    /** BundleContents.getWeight: of one of the stack's items. */
    static Fraction weightOf(ItemStack stack) {
        if (is(stack)) {
            Fraction nested = weight(stack);
            return nested == null ? null : nested.add(BUNDLE_IN_BUNDLE_WEIGHT);
        }
        if (Block.getBlockFromItem(stack.getItem()) instanceof BlockBeehive && stack.hasTagCompound()
            && stack.getTagCompound()
                .getTagList("bees", 10)
                .tagCount() > 0) {
            return Fraction.ONE;
        }
        return Fraction.getFraction(1, Math.max(1, stack.getMaxStackSize()));
    }

    /** BundleContents.canItemBeInBundle (Item.canFitInsideContainerItems: not a shulker box). */
    public static boolean canGoIn(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && !BlockShulkerBox.isShulkerBox(stack);
    }

    /** BundleContents.getNumberOfItemsToShow: how many the tooltip shows (12, or 11 and a count of the rest). */
    public static int shownCount(int size) {
        int available = size > 12 ? 11 : 12;
        int onNonFullRow = size % 4;
        int empty = onNonFullRow == 0 ? 0 : 4 - onNonFullRow;
        return Math.min(size, available - empty);
    }

    public static int shownCount(ItemStack bundle) {
        return shownCount(items(bundle).size());
    }

    /** BundleItem.toggleSelectedItem: selects the one, or none if it was it or is out of the list. */
    public static void toggleSelected(ItemStack bundle, int index) {
        if (!is(bundle)) {
            return;
        }
        Mutable m = new Mutable(bundle);
        m.toggleSelected(index);
        m.write(bundle);
    }

    private static boolean sameItemSameComponents(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    /** BundleContents.Mutable. */
    public static final class Mutable {

        final List<ItemStack> items;
        Fraction weight;
        int selected;

        Mutable(ItemStack bundle) {
            List<ItemStack> list = items(bundle);
            Fraction w = contentWeight(list);
            if (w == null) {
                // BundleContents.asMutable of an uncountable weight: an empty one
                this.items = new ArrayList<>();
                this.weight = Fraction.ZERO;
                this.selected = -1;
            } else {
                this.items = list;
                this.weight = w;
                this.selected = selected(bundle);
            }
        }

        boolean isEmpty() {
            return this.items.isEmpty();
        }

        private int findStackIndex(ItemStack toAdd) {
            if (!toAdd.isStackable()) {
                return -1;
            }
            for (int i = 0; i < this.items.size(); i++) {
                if (sameItemSameComponents(this.items.get(i), toAdd)) {
                    return i;
                }
            }
            return -1;
        }

        private int getMaxAmountToAdd(Fraction itemWeight) {
            Fraction remaining = Fraction.ONE.subtract(this.weight);
            return Math.max(remaining.divideBy(itemWeight)
                .intValue(), 0);
        }

        /** tryInsert: puts in what fits of the stack (shrinking it), first in the list; how many. */
        int tryInsert(ItemStack toAdd) {
            if (!canGoIn(toAdd)) {
                return 0;
            }
            Fraction itemWeight = weightOf(toAdd);
            if (itemWeight == null) {
                return 0;
            }
            int amount = Math.min(toAdd.stackSize, getMaxAmountToAdd(itemWeight));
            if (amount == 0) {
                return 0;
            }
            this.weight = this.weight.add(itemWeight.multiplyBy(Fraction.getFraction(amount, 1)));
            int index = findStackIndex(toAdd);
            if (index != -1) {
                ItemStack removed = this.items.remove(index);
                ItemStack merged = removed.copy();
                merged.stackSize = removed.stackSize + amount;
                toAdd.stackSize -= amount;
                this.items.add(0, merged);
            } else {
                this.items.add(0, toAdd.splitStack(amount));
            }
            return amount;
        }

        /** tryTransfer: takes from the slot what fits. */
        int tryTransfer(Slot slot, EntityPlayer player) {
            ItemStack other = slot.getStack();
            Fraction itemWeight = weightOf(other);
            if (itemWeight == null) {
                return 0;
            }
            int max = getMaxAmountToAdd(itemWeight);
            return canGoIn(other) ? tryInsert(safeTake(slot, other.stackSize, max, player)) : 0;
        }

        void toggleSelected(int index) {
            this.selected = this.selected != index && index >= 0 && index < this.items.size() ? index : -1;
        }

        /** removeOne: the selected stack (or the first), or null. */
        ItemStack removeOne() {
            if (this.items.isEmpty()) {
                return null;
            }
            int index = this.selected < 0 || this.selected >= this.items.size() ? 0 : this.selected;
            ItemStack stack = this.items.remove(index)
                .copy();
            Fraction w = weightOf(stack);
            this.weight = this.weight.subtract(w.multiplyBy(Fraction.getFraction(stack.stackSize, 1)));
            toggleSelected(-1);
            return stack;
        }

        void write(ItemStack bundle) {
            NBTTagCompound tag = bundle.getTagCompound();
            if (tag == null) {
                if (this.items.isEmpty() && this.selected < 0) {
                    return;
                }
                tag = new NBTTagCompound();
                bundle.setTagCompound(tag);
            }
            if (this.items.isEmpty()) {
                tag.removeTag(CONTENTS);
            } else {
                NBTTagList list = new NBTTagList();
                for (ItemStack s : this.items) {
                    list.appendTag(s.writeToNBT(new NBTTagCompound()));
                }
                tag.setTag(CONTENTS, list);
            }
            if (this.selected < 0) {
                tag.removeTag(SELECTED);
            } else {
                tag.setInteger(SELECTED, this.selected);
            }
            if (tag.hasNoTags()) {
                bundle.setTagCompound(null);
            }
        }
    }

    // ------------------------------------------------------------------ 26.3's Slot helpers

    /** Slot.getMaxStackSize(stack). */
    private static int maxStackSize(Slot slot, ItemStack stack) {
        return Math.min(slot.getSlotStackLimit(), stack.getMaxStackSize());
    }

    /** Slot.allowModification. */
    private static boolean allowModification(Slot slot, EntityPlayer player) {
        return slot.canTakeStack(player) && (slot.getStack() == null || slot.isItemValid(slot.getStack()));
    }

    /** Slot.tryRemove, or null. */
    private static ItemStack tryRemove(Slot slot, int amount, int maxAmount, EntityPlayer player) {
        if (!slot.canTakeStack(player) || slot.getStack() == null) {
            return null;
        }
        if (!allowModification(slot, player) && maxAmount < slot.getStack().stackSize) {
            return null;
        }
        amount = Math.min(amount, maxAmount);
        if (amount <= 0) {
            return null;
        }
        ItemStack result = slot.decrStackSize(amount);
        if (result == null || result.stackSize <= 0) {
            return null;
        }
        if (slot.getStack() != null && slot.getStack().stackSize <= 0) {
            slot.putStack(null);
        }
        return result;
    }

    /** Slot.safeTake: what was taken (onTake told), or null. */
    private static ItemStack safeTake(Slot slot, int amount, int maxAmount, EntityPlayer player) {
        ItemStack result = tryRemove(slot, amount, maxAmount, player);
        if (result != null) {
            slot.onPickupFromSlot(player, result);
        }
        return result;
    }

    /** Slot.safeInsert: puts what fits of the stack in the slot, shrinking it. */
    private static void safeInsert(Slot slot, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || !slot.isItemValid(stack)) {
            return;
        }
        ItemStack here = slot.getStack();
        int n = Math.min(stack.stackSize, maxStackSize(slot, stack) - (here == null ? 0 : here.stackSize));
        if (n <= 0) {
            return;
        }
        if (here == null) {
            slot.putStack(stack.splitStack(n));
        } else if (sameItemSameComponents(here, stack)) {
            stack.stackSize -= n;
            here.stackSize += n;
            slot.putStack(here);
        }
    }

    // ------------------------------------------------------------------ clicks

    /** Takes the selection the client's wheel made from the client's copy in the click. */
    public static void takeClientSelection(Slot slot, int mode, EntityPlayer player) {
        ItemStack clicked = slot.getStack();
        if (mode != 0 || player.worldObj.isRemote || !is(clicked) || !is(clientClicked)
            || clientClicked.getItem() != clicked.getItem()) {
            return;
        }
        int sel = selected(clientClicked);
        Mutable m = new Mutable(clicked);
        m.selected = sel >= 0 && sel < m.items.size() ? sel : -1;
        m.write(clicked);
    }

    /** Handles bundle clicks before vanilla's; true if a bundle took it. */
    public static boolean slotClick(Container container, int slotId, int button, int mode, EntityPlayer player,
        boolean dragging) {
        if (slotId < 0 || slotId >= container.inventorySlots.size()) {
            return false;
        }
        Slot slot = container.getSlot(slotId);
        if (slot == null) {
            return false;
        }
        ItemStack clicked = slot.getStack();
        if ((mode == 1 || mode == 2) && is(clicked)) {
            toggleSelected(clicked, -1);
            return false;
        }
        if (mode != 0 || (button != 0 && button != 1) || dragging) {
            return false;
        }
        boolean primary = button == 0;
        ItemStack carried = player.inventory.getItemStack();
        boolean done = is(carried) && stackedOnOther(carried, slot, primary, player)
            || is(clicked) && otherStackedOnMe(clicked, carried, slot, primary, player);
        ItemStack after = player.inventory.getItemStack();
        if (after != null && after.stackSize <= 0) {
            player.inventory.setItemStack(null);
        }
        if (done) {
            slot.onSlotChanged();
        }
        return done;
    }

    /** BundleItem.overrideStackedOnOther: the carried bundle clicks a slot. */
    private static boolean stackedOnOther(ItemStack self, Slot slot, boolean primary, EntityPlayer player) {
        ItemStack other = slot.getStack();
        Mutable contents = new Mutable(self);
        if (primary && other != null) {
            if (contents.tryTransfer(slot, player) > 0) {
                playInsertSound(player);
            } else {
                playInsertFailSound(player);
            }
            contents.write(self);
            broadcastChanges(player);
            return true;
        } else if (!primary && other == null) {
            ItemStack stack = contents.removeOne();
            if (stack != null) {
                safeInsert(slot, stack);
                if (stack.stackSize > 0) {
                    contents.tryInsert(stack);
                } else {
                    playRemoveOneSound(player);
                }
            }
            contents.write(self);
            broadcastChanges(player);
            return true;
        }
        return false;
    }

    /** BundleItem.overrideOtherStackedOnMe: a slot's bundle is clicked with the carried stack. */
    private static boolean otherStackedOnMe(ItemStack self, ItemStack other, Slot slot, boolean primary,
        EntityPlayer player) {
        if (primary && other == null) {
            toggleSelected(self, -1);
            return false;
        }
        Mutable contents = new Mutable(self);
        if (primary) {
            if (allowModification(slot, player) && contents.tryInsert(other) > 0) {
                playInsertSound(player);
            } else {
                playInsertFailSound(player);
            }
            contents.write(self);
            broadcastChanges(player);
            return true;
        } else if (other == null) {
            if (allowModification(slot, player)) {
                ItemStack removed = contents.removeOne();
                if (removed != null) {
                    playRemoveOneSound(player);
                    player.inventory.setItemStack(removed);
                }
            }
            contents.write(self);
            broadcastChanges(player);
            return true;
        }
        toggleSelected(self, -1);
        return false;
    }

    /** broadcastChangesOnContainerMenu: slotsChanged (a crafting grid's result counted again). */
    private static void broadcastChanges(EntityPlayer player) {
        if (player.openContainer != null) {
            player.openContainer.onCraftMatrixChanged(player.inventory);
        }
    }

    // ------------------------------------------------------------------ use: emptying

    /** BundleItem.onUseTick: the first tick, then every second after the first ten, one stack out. */
    public static void useTick(ItemStack bundle, EntityPlayer player, int ticksRemaining) {
        boolean first = ticksRemaining == USE_TICKS;
        if (first || ticksRemaining < USE_TICKS - 10 && ticksRemaining % 2 == 0) {
            dropContent(bundle, player);
        }
    }

    /** BundleItem.dropContent: on the client it only takes the stack out (and sounds), as 26.3's prediction. */
    private static void dropContent(ItemStack bundle, EntityPlayer player) {
        Mutable contents = new Mutable(bundle);
        if (contents.isEmpty()) {
            return;
        }
        ItemStack removed = contents.removeOne();
        if (removed == null) {
            return;
        }
        playRemoveOneSound(player);
        contents.write(bundle);
        if (!player.worldObj.isRemote) {
            ForgeHooks.onPlayerTossEvent(player, removed, true);
            player.worldObj.playSoundEffect(
                MathHelper.floor_double(player.posX) + 0.5D,
                MathHelper.floor_double(player.posY) + 0.5D,
                MathHelper.floor_double(player.posZ) + 0.5D,
                FutureOld.MOD_ID + ":item.bundle.drop_contents",
                0.8F,
                0.8F + player.worldObj.rand.nextFloat() * 0.4F);
            StatBase stat = StatList.objectUseStats[net.minecraft.item.Item.getIdFromItem(bundle.getItem())];
            if (stat != null) {
                player.addStat(stat, 1);
            }
        }
    }

    // ------------------------------------------------------------------ destroyed

    /** BundleItem.onDestroyed: a burnt or blown up bundle's items fall where it was (server). */
    public static void onDestroyed(EntityItem entity) {
        ItemStack stack = entity.getEntityItem();
        if (!is(stack) || entity.worldObj.isRemote) {
            return;
        }
        List<ItemStack> items = items(stack);
        if (items.isEmpty()) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        tag.removeTag(CONTENTS);
        tag.removeTag(SELECTED);
        if (tag.hasNoTags()) {
            stack.setTagCompound(null);
        }
        for (ItemStack s : items) {
            entity.worldObj.spawnEntityInWorld(new EntityItem(entity.worldObj, entity.posX, entity.posY, entity.posZ, s));
        }
    }

    // ------------------------------------------------------------------ sounds

    private static void playRemoveOneSound(EntityPlayer player) {
        sound(player, "item.bundle.remove_one", 0.8F, 0.8F + player.worldObj.rand.nextFloat() * 0.4F);
    }

    private static void playInsertSound(EntityPlayer player) {
        sound(player, "item.bundle.insert", 0.8F, 0.8F + player.worldObj.rand.nextFloat() * 0.4F);
    }

    private static void playInsertFailSound(EntityPlayer player) {
        sound(player, "item.bundle.insert_fail", 1.0F, 1.0F);
    }

    /** Player.playSound: the player hears it on its client, the others from the server. */
    private static void sound(EntityPlayer player, String event, float volume, float pitch) {
        String name = FutureOld.MOD_ID + ":" + event;
        if (player.worldObj.isRemote) {
            player.worldObj.playSound(player.posX, player.posY, player.posZ, name, volume, pitch, false);
        } else {
            player.worldObj.playSoundToNearExcept(player, name, volume, pitch);
        }
    }
}
