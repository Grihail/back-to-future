package com.futureold.item;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Wolf armor item: repaired with armadillo scutes, can be dyed. */
public class ItemWolfArmor extends Item {

    @SideOnly(Side.CLIENT)
    private IIcon overlay;

    public ItemWolfArmor() {
        setMaxStackSize(1);
        setMaxDamage(64);
    }

    @Override
    public boolean getIsRepairable(ItemStack stack, ItemStack material) {
        ItemStack scute = ModItems.stack("armadillo_scute", 1);
        return scute != null && material != null
            && material.getItem() == scute.getItem()
            && material.getItemDamage() == scute.getItemDamage();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        super.registerIcons(register);
        this.overlay = register.registerIcon(FutureOld.MOD_ID + ":wolf_armor_overlay");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean requiresMultipleRenderPasses() {
        return true;
    }

    /** Undyed: the armor alone (wolf_armor); dyed: its overlay in the color over it (wolf_armor_dyed). */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass) {
        return pass == 1 && ArmorTrims.color(stack) >= 0 ? this.overlay : this.itemIcon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getColorFromItemStack(ItemStack stack, int pass) {
        int c = ArmorTrims.color(stack);
        return pass == 1 && c >= 0 ? c : 0xFFFFFF;
    }
}
