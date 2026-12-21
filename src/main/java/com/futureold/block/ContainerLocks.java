package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

import com.futureold.content.Refs;
import com.futureold.network.SignNet;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Container locks: the item in hand must match the block entity's lock predicate to open it. */
public final class ContainerLocks {

    /** The lock of a block entity (MixinTileEntityLock). */
    public interface Holder {

        NBTTagCompound futureold$lock();

        void futureold$setLock(NBTTagCompound lock);
    }

    private static Map<String, String> refs;

    private ContainerLocks() {}

    private static Map<String, String> refs() {
        if (refs == null) {
            Map<String, String> m = Collections.emptyMap();
            try (InputStream in = ContainerLocks.class.getResourceAsStream("/assets/futureold/item_refs.json")) {
                if (in != null) {
                    try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                        m = new Gson().fromJson(r, new TypeToken<Map<String, String>>() {}.getType());
                    }
                }
            } catch (java.io.IOException e) {
                // no keys then
            }
            refs = m == null ? new HashMap<>() : m;
        }
        return refs;
    }

    /** The lock of the block entity, or null when it has none (an empty predicate is no lock). */
    public static NBTTagCompound lock(TileEntity te) {
        if (!(te instanceof Holder)) {
            return null;
        }
        NBTTagCompound lock = ((Holder) te).futureold$lock();
        return lock == null || lock.hasNoTags() ? null : lock;
    }

    /** LockCode.canUnlock: the item in the player's hand matches the lock. */
    public static boolean unlocks(NBTTagCompound lock, ItemStack held) {
        if (lock == null || lock.hasNoTags()) {
            return true;
        }
        if (held == null) {
            return false;
        }
        if (lock.hasKey("items")) {
            List<String> ids = new ArrayList<>();
            NBTBase items = lock.getTag("items");
            if (items instanceof NBTTagString) {
                ids.add(((NBTTagString) items).func_150285_a_());
            } else if (items instanceof NBTTagList) {
                NBTTagList list = (NBTTagList) items;
                for (int i = 0; i < list.tagCount(); i++) {
                    ids.add(list.getStringTagAt(i));
                }
            }
            boolean any = false;
            for (String id : ids) {
                if (id.startsWith("#")) {
                    continue;
                }
                String ref = refs().get(id.startsWith("minecraft:") ? id.substring(10) : id);
                if (ref == null) {
                    continue;
                }
                if (Refs.matchesAny(Collections.singletonList(ref), held)) {
                    any = true;
                    break;
                }
                ItemStack s = Refs.stack(ref, 1);
                if (s != null && s.getItem() == held.getItem() && held.isItemStackDamageable()) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                return false;
            }
        }
        if (lock.hasKey("count")) {
            int min = Integer.MIN_VALUE, max = Integer.MAX_VALUE;
            if (lock.hasKey("count", 10)) {
                NBTTagCompound c = lock.getCompoundTag("count");
                if (c.hasKey("min", 99)) {
                    min = c.getInteger("min");
                }
                if (c.hasKey("max", 99)) {
                    max = c.getInteger("max");
                }
            } else {
                min = max = lock.getInteger("count");
            }
            if (held.stackSize < min || held.stackSize > max) {
                return false;
            }
        }
        if (lock.hasKey("components", 10)) {
            NBTTagCompound components = lock.getCompoundTag("components");
            String key = components.hasKey("minecraft:custom_name") ? "minecraft:custom_name" : "custom_name";
            if (components.hasKey(key)) {
                String name = components.getTag(key) instanceof NBTTagCompound ? components.getCompoundTag(key)
                    .getString("text") : components.getString(key);
                if (name.startsWith("\"") && name.endsWith("\"") && name.length() >= 2) {
                    name = name.substring(1, name.length() - 1);
                }
                if (!held.hasDisplayName() || !held.getDisplayName()
                    .equals(name)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** BaseContainerBlockEntity.canOpen with its notifications: false when locked against the player. */
    public static boolean canOpen(World world, int x, int y, int z, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        Block block = world.getBlock(x, y, z);
        boolean open = unlocks(lock(te), player.getHeldItem());
        if (open && block instanceof BlockChest) {
            int[][] sides = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
            for (int[] d : sides) {
                if (world.getBlock(x + d[0], y, z + d[1]) == block
                    && !unlocks(lock(world.getTileEntity(x + d[0], y, z + d[1])), player.getHeldItem())) {
                    open = false;
                    break;
                }
            }
        }
        if (open) {
            return true;
        }
        if (player instanceof EntityPlayerMP) {
            SignNet.overlay(
                (EntityPlayerMP) player,
                new ChatComponentTranslation("container.isLocked", displayName(world, x, y, z, block, te)));
        }
        world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "futureold:block.chest.locked", 1.0F, 1.0F);
        return false;
    }

    private static IChatComponent displayName(World world, int x, int y, int z, Block block, TileEntity te) {
        IInventory inv = block instanceof BlockChest ? ((BlockChest) block).func_149951_m(world, x, y, z) : null;
        if (inv == null && te instanceof IInventory) {
            inv = (IInventory) te;
        }
        if (inv == null) {
            return new ChatComponentTranslation(block.getUnlocalizedName() + ".name");
        }
        return inv.hasCustomInventoryName() ? new ChatComponentText(inv.getInventoryName())
            : new ChatComponentTranslation(inv.getInventoryName());
    }

    public static final class Events {

        /** The container's use, as 26.3's useWithoutItem: not when a sneaking player with an item uses the item. */
        @SubscribeEvent(priority = EventPriority.HIGH)
        public void interact(PlayerInteractEvent event) {
            if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.world.isRemote
                || event.isCanceled()) {
                return;
            }
            EntityPlayer player = event.entityPlayer;
            if (player.isSneaking() && player.getHeldItem() != null) {
                return;
            }
            TileEntity te = event.world.getTileEntity(event.x, event.y, event.z);
            if (!(te instanceof IInventory) && lock(te) == null) {
                return;
            }
            boolean locked = lock(te) != null;
            if (!locked && event.world.getBlock(event.x, event.y, event.z) instanceof BlockChest) {
                Block block = event.world.getBlock(event.x, event.y, event.z);
                int[][] sides = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
                for (int[] d : sides) {
                    if (event.world.getBlock(event.x + d[0], event.y, event.z + d[1]) == block
                        && lock(event.world.getTileEntity(event.x + d[0], event.y, event.z + d[1])) != null) {
                        locked = true;
                    }
                }
            }
            if (locked && !canOpen(event.world, event.x, event.y, event.z, player)) {
                event.setCanceled(true);
            }
        }

        /** The placed item's BlockEntityTag.lock, as 26.3's lock component. */
        @SubscribeEvent
        public void placed(BlockEvent.PlaceEvent event) {
            ItemStack stack = event.itemInHand;
            if (stack == null || !stack.hasTagCompound()
                || !stack.getTagCompound()
                    .hasKey("BlockEntityTag", 10)) {
                return;
            }
            NBTTagCompound bet = stack.getTagCompound()
                .getCompoundTag("BlockEntityTag");
            if (!bet.hasKey("lock", 10)) {
                return;
            }
            TileEntity te = event.world.getTileEntity(event.x, event.y, event.z);
            if (te instanceof Holder) {
                ((Holder) te).futureold$setLock(
                    (NBTTagCompound) bet.getCompoundTag("lock")
                        .copy());
                te.markDirty();
            }
        }
    }
}
