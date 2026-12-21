package com.futureold.item;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import com.futureold.FutureOld;
import com.futureold.client.CompassNeedles;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Recovery compass: points to where its player last died, spins elsewhere. */
public class ItemRecoveryCompass extends Item {

    @SideOnly(Side.CLIENT)
    private IIcon[] needles;

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.needles = new IIcon[32];
        for (int i = 0; i < 32; i++) {
            this.needles[i] = register.registerIcon(String.format("%s:recovery_compass_%02d", FutureOld.MOD_ID, i));
        }
        this.itemIcon = this.needles[16];
    }

    /** In a slot, on the ground or in a frame: the local player's (or the frame's) needle. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconIndex(ItemStack stack) {
        return this.needles[CompassNeedles.RECOVERY.frame(stack, null)];
    }

    /** In a player's hand: that player's needle. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass, EntityPlayer player, ItemStack using, int useRemaining) {
        return this.needles[CompassNeedles.RECOVERY.frame(stack, player)];
    }
}
