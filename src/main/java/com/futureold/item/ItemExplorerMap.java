package com.futureold.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.storage.MapData;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Explorer map item: a regular 1.7.10 map marking a structure, clonable but not extendable. */
public class ItemExplorerMap extends ItemMap {

    /** The stack's item name of 26.3 (item_name, as set_name gives an abandoned camp's maps): a translation key. */
    public static final String ITEM_NAME = "futureold:ItemName";

    public ItemExplorerMap() {
        super();
    }

    /** SetNameFunction on item_name: the stack's name the key's text (futureold.<key> in the lang). */
    public static void setItemName(ItemStack stack, String key) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        }
        stack.getTagCompound()
            .setString(ITEM_NAME, key);
    }

    /** Its item name when it has one (not a custom name: not italic, an anvil renames it as any other). */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (stack.hasTagCompound() && stack.getTagCompound()
            .hasKey(ITEM_NAME, 8)) {
            return StatCollector.translateToLocal(
                "futureold." + stack.getTagCompound()
                    .getString(ITEM_NAME));
        }
        return super.getItemStackDisplayName(stack);
    }

    /** MapId.addToTooltip: its id (unless named), and its scale when advanced; an unknown one when not sent yet. */
    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> lines, boolean advanced) {
        MapData data = getMapData(stack, player.worldObj);
        if (data == null) {
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("futureold.filled_map.unknown"));
            return;
        }
        if (!stack.hasDisplayName()) {
            lines.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocalFormatted("futureold.filled_map.id", stack.getItemDamage()));
        }
        if (advanced) {
            int scale = Math.min(data.scale, 4);
            lines.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted("futureold.filled_map.scale", 1 << scale));
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted("futureold.filled_map.level", scale, 4));
        }
    }
}
