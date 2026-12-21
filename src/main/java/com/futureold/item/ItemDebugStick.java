package com.futureold.item;

import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Debug stick: cycles a block's properties from its meta, for creative operators. */
public class ItemDebugStick extends Item {

    private static final String TAG = "DebugProperty";

    public ItemDebugStick() {
        this.setMaxStackSize(1);
        this.setFull3D();
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean hasEffect(ItemStack stack, int pass) {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.itemIcon = register.registerIcon("stick");
    }

    /** useOn: the selected property's next value (the client only swings). */
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        return !(player instanceof EntityPlayerMP) || handleInteraction((EntityPlayerMP) player, world, x, y, z, true,
            stack);
    }

    /** canDestroyBlock: false, on both sides. */
    @Override
    public boolean onBlockStartBreak(ItemStack stack, int x, int y, int z, EntityPlayer player) {
        return true;
    }

    /** canDestroyBlock on the server: the attacked block's next property; the block stays. */
    public static final class Events {

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK
                || !(event.entityPlayer instanceof EntityPlayerMP)) {
                return;
            }
            ItemStack stack = event.entityPlayer.getHeldItem();
            if (stack == null || !(stack.getItem() instanceof ItemDebugStick)) {
                return;
            }
            handleInteraction(
                (EntityPlayerMP) event.entityPlayer,
                event.world,
                event.x,
                event.y,
                event.z,
                false,
                stack);
            event.setCanceled(true);
        }
    }

    /** handleInteraction: cycle the selected property's value, or select the next property. */
    static boolean handleInteraction(EntityPlayerMP player, World world, int x, int y, int z, boolean cycle,
        ItemStack stack) {
        if (!player.capabilities.isCreativeMode || !player.canCommandSenderUseCommand(2, "")) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        DebugStates.Table table = DebugStates.of(block);
        DebugStates.State state = table == null ? null : table.state(meta);
        String key;
        List<String> properties;
        if (state != null) {
            key = table.borrowed ? registryName(block) : "minecraft:" + state.name;
            properties = table.properties(state);
        } else {
            key = registryName(block);
            properties = Collections.singletonList(DebugStates.META);
        }
        if (properties.isEmpty()) {
            message(player, new ChatComponentTranslation("item.minecraft.debug_stick.empty", key));
            return false;
        }
        NBTTagCompound selected = stack.getTagCompound() == null ? null
            : stack.getTagCompound()
                .getCompoundTag(TAG);
        String property = selected == null ? null : selected.getString(key);
        if (!properties.contains(property)) {
            property = null;
        }
        boolean backward = player.isSneaking();
        if (cycle) {
            if (property == null) {
                property = properties.get(0);
            }
            int next = state == null ? (meta + (backward ? 15 : 1)) & 15 : table.cycle(state, property, backward);
            int light = block.getLightValue(world, x, y, z);
            int opacity = block.getLightOpacity(world, x, y, z);
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            if (block.getLightValue(world, x, y, z) != light || block.getLightOpacity(world, x, y, z) != opacity) {
                world.func_147451_t(x, y, z);
            }
            message(
                player,
                new ChatComponentTranslation("item.minecraft.debug_stick.update", property, value(table, next, property)));
        } else {
            property = backward ? previous(properties, property) : next(properties, property);
            if (stack.getTagCompound() == null) {
                stack.setTagCompound(new NBTTagCompound());
            }
            NBTTagCompound tag = stack.getTagCompound()
                .getCompoundTag(TAG);
            tag.setString(key, property);
            stack.getTagCompound()
                .setTag(TAG, tag);
            message(
                player,
                new ChatComponentTranslation("item.minecraft.debug_stick.select", property, value(table, meta, property)));
        }
        return true;
    }

    /** getNameHelper: a meta's value of a property. */
    private static String value(DebugStates.Table table, int meta, String property) {
        DebugStates.State s = table == null || DebugStates.META.equals(property) ? null : table.state(meta);
        return s == null ? String.valueOf(meta) : s.props.get(property);
    }

    /** Util.findNextInIterable: the one after current (the first after the last, or for none). */
    private static String next(List<String> list, String current) {
        int i = current == null ? -1 : list.indexOf(current);
        return i < 0 || i + 1 >= list.size() ? list.get(0) : list.get(i + 1);
    }

    /** Util.findPreviousInIterable: the one before current (the last before the first, or for none). */
    private static String previous(List<String> list, String current) {
        int i = current == null ? -1 : list.indexOf(current);
        return i <= 0 ? list.get(list.size() - 1) : list.get(i - 1);
    }

    private static String registryName(Block block) {
        Object name = Block.blockRegistry.getNameForObject(block);
        return name == null ? String.valueOf(block.getUnlocalizedName()) : name.toString();
    }

    private static void message(EntityPlayerMP player, IChatComponent message) {
        SignNet.overlay(player, message);
    }
}
