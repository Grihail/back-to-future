package com.futureold.item;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor;
import net.minecraftforge.common.util.EnumHelper;

import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Elytra: chest item for gliding, worn only by gliding, mended with phantom membranes. */
public class ItemElytra extends ItemArmor implements ISpecialArmor {

    /** 432 = 27 times 1.7.10's chest slot factor 16; no protection, no enchanting. */
    private static final ArmorMaterial MATERIAL = EnumHelper
        .addArmorMaterial("FUTUREOLD_ELYTRA", 27, new int[] { 0, 0, 0, 0 }, 0);

    @SideOnly(Side.CLIENT)
    private IIcon broken;
    @SideOnly(Side.CLIENT)
    private Object model;

    public ItemElytra() {
        super(MATERIAL, 0, 1);
        setMaxDamage(432);
    }

    /** repairable(PHANTOM_MEMBRANE): mended with phantom membranes in the anvil. */
    @Override
    public boolean getIsRepairable(ItemStack stack, ItemStack material) {
        return com.futureold.item.ModItems.is(material, "phantom_membrane");
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    /** Swaps with the chest's item, as 26.3's equippable items do (vanilla's armor only goes on an empty slot). */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        ItemStack worn = player.getCurrentArmor(2);
        player.setCurrentItemOrArmor(3, stack.copy());
        if (worn != null) {
            return worn;
        }
        stack.stackSize = 0;
        return stack;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        super.registerIcons(register);
        this.broken = register.registerIcon(FutureOld.MOD_ID + ":elytra_broken");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int damage) {
        return damage >= getMaxDamage() - 1 ? this.broken : this.itemIcon;
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, int slot, String type) {
        return FutureOld.proxy.elytraTexture(entity);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModelBiped getArmorModel(EntityLivingBase entity, ItemStack stack, int slot) {
        if (this.model == null) {
            this.model = new com.futureold.client.ModelElytra();
        }
        return (ModelBiped) this.model;
    }

    @Override
    public ArmorProperties getProperties(EntityLivingBase entity, ItemStack armor, DamageSource source, double damage,
        int slot) {
        return new ArmorProperties(0, 0.0D, 0);
    }

    @Override
    public int getArmorDisplay(EntityPlayer player, ItemStack armor, int slot) {
        return 0;
    }

    @Override
    public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {}
}
