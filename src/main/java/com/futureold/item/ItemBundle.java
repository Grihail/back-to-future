package com.futureold.item;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Bundle: holds a mix of items, filled and emptied by clicks, emptied by using it. */
public class ItemBundle extends Item {

    /** DyeColor's order; -1 for the plain bundle. */
    public static final String[] COLORS = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };

    public final int color;
    @SideOnly(Side.CLIENT)
    private IIcon openBack;
    @SideOnly(Side.CLIENT)
    private IIcon openFront;

    public ItemBundle(int color) {
        this.color = color;
        setMaxStackSize(1);
    }

    /** By its 26.3 id (bundle, white_bundle, ...), or null. */
    public static ItemBundle of(String id) {
        if ("bundle".equals(id)) {
            return new ItemBundle(-1);
        }
        if (!id.endsWith("_bundle")) {
            return null;
        }
        int i = java.util.Arrays.asList(COLORS)
            .indexOf(id.substring(0, id.length() - "_bundle".length()));
        return i < 0 ? null : new ItemBundle(i);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        if (world.isRemote) {
            // InteractionResult.SUCCESS: the client swings
            player.swingItem();
        }
        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return Bundles.USE_TICKS;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.none;
    }

    @Override
    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
        // the server, and the client of the player using it (the others' clients see it used too)
        if (!player.worldObj.isRemote || FutureOld.proxy.isOwnPlayer(player)) {
            Bundles.useTick(stack, player, count);
        }
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        return stack;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        super.registerIcons(register);
        this.openBack = register.registerIcon(getIconString() + "_open_back");
        this.openFront = register.registerIcon(getIconString() + "_open_front");
    }

    /** The open bundle's back and front (bundle_open_back, bundle_open_front), drawn about its selected item. */
    @SideOnly(Side.CLIENT)
    public IIcon openIcon(boolean front) {
        return front ? this.openFront : this.openBack;
    }
}
