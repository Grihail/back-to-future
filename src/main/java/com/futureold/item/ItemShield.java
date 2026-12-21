package com.futureold.item;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.entity.Shields;
import com.grihail.modernposes.api.OffhandItem;
import com.grihail.modernposes.api.RaisedBlockItem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Shield: raised with the use key, blocks per entity/Shields, decorated with a banner. */
public class ItemShield extends Item implements OffhandItem, RaisedBlockItem {

    /** A use as long as 26.3's (72000 ticks: until it is let go). */
    private static final int USE_TICKS = 72000;
    private static final String BASE = "Base";

    public ItemShield() {
        setMaxStackSize(1);
        setMaxDamage(336);
    }

    /** The decoration's base color (0 to 15), or -1 for a plain shield. */
    public static int baseColor(ItemStack stack) {
        return stack.hasTagCompound() && stack.getTagCompound()
            .hasKey(BASE) ? stack.getTagCompound()
                .getInteger(BASE) : -1;
    }

    /** Decorates the shield with a banner's color and layers. */
    public static void decorate(ItemStack stack, int color, List<BannerPatterns.Layer> layers) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        }
        stack.getTagCompound()
            .setInteger(BASE, color);
        BannerPatterns.write(stack.getTagCompound(), layers);
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.block;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_TICKS;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!Shields.onCooldown(player)) {
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
        }
        return stack;
    }

    @Override
    public boolean getIsRepairable(ItemStack stack, ItemStack material) {
        // 26.3's wooden_tool_materials: the planks
        int planks = OreDictionary.getOreID("plankWood");
        for (int id : OreDictionary.getOreIDs(material)) {
            if (id == planks) {
                return true;
            }
        }
        return false;
    }

    /** ShieldItem.getName: named by its base color. */
    @Override
    public String getUnlocalizedName(ItemStack stack) {
        int color = baseColor(stack);
        return color < 0 ? getUnlocalizedName() : getUnlocalizedName() + "." + BannerPatterns.COLOR_NAMES[color];
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        for (BannerPatterns.Layer l : BannerPatterns.of(stack)) {
            lines.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocal(
                    FutureOld.MOD_ID + ".banner." + l.pattern + "." + BannerPatterns.COLOR_NAMES[l.color]));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.itemIcon = register.registerIcon(FutureOld.MOD_ID + ":dark_oak_planks");
    }
}
