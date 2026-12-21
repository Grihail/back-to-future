package com.futureold.item;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.FutureOld;
import com.futureold.entity.Spears;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.grihail.modernposes.api.KineticItem;
import com.grihail.modernposes.api.StabItem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Spears: jab on attack, charge on use; a sword to 1.7.10 so weapon enchantments apply. */
public class ItemSpear extends ItemSword implements KineticItem, StabItem {

    /** 26.3's copper and netherite tool materials (harvest level, uses, speed, damage bonus, enchantability). */
    public static final ToolMaterial COPPER = EnumHelper.addToolMaterial("FUTUREOLD_COPPER", 1, 190, 5.0F, 1.0F, 13);
    public static final ToolMaterial NETHERITE = EnumHelper
        .addToolMaterial("FUTUREOLD_NETHERITE", 4, 2031, 9.0F, 4.0F, 15);

    private static final int USE_TICKS = 72000;
    /** KineticWeapon: contact cooldown 10 ticks, forward movement 0.38. */
    public static final int CONTACT_COOLDOWN = 10;
    private static final float FORWARD = 0.38F;

    public final String kind;
    private final float bonus;
    public final boolean wood;
    /** attackDuration, damageMultiplier, delay, dismount time and threshold, knockback ..., damage ... */
    private final float attackDuration, damageMultiplier, delay, dismountTime, dismountThreshold, knockbackTime,
        knockbackThreshold, damageTime, damageThreshold;
    private final String repair;
    @SideOnly(Side.CLIENT)
    private IIcon inHand;

    /** By 26.3's Items: WOODEN_SPEAR ... NETHERITE_SPEAR. */
    public static ItemSpear of(String name) {
        switch (name) {
            case "wooden_spear":
                return new ItemSpear(
                    name,
                    ToolMaterial.WOOD,
                    "plankWood",
                    0.65F,
                    0.7F,
                    0.75F,
                    5.0F,
                    14.0F,
                    10.0F,
                    5.1F,
                    15.0F,
                    4.6F);
            case "stone_spear":
                return new ItemSpear(
                    name,
                    ToolMaterial.STONE,
                    "cobblestone",
                    0.75F,
                    0.82F,
                    0.7F,
                    4.5F,
                    13.0F,
                    9.0F,
                    5.1F,
                    13.75F,
                    4.6F);
            case "copper_spear":
                return new ItemSpear(
                    name,
                    COPPER,
                    "ingotCopper",
                    0.85F,
                    0.82F,
                    0.65F,
                    4.0F,
                    12.0F,
                    8.25F,
                    5.1F,
                    12.5F,
                    4.6F);
            case "iron_spear":
                return new ItemSpear(
                    name,
                    ToolMaterial.IRON,
                    "ingotIron",
                    0.95F,
                    0.95F,
                    0.6F,
                    2.5F,
                    11.0F,
                    6.75F,
                    5.1F,
                    11.25F,
                    4.6F);
            case "golden_spear":
                return new ItemSpear(
                    name,
                    ToolMaterial.GOLD,
                    "ingotGold",
                    0.95F,
                    0.7F,
                    0.7F,
                    3.5F,
                    13.0F,
                    8.5F,
                    5.1F,
                    13.75F,
                    4.6F);
            case "diamond_spear":
                return new ItemSpear(
                    name,
                    ToolMaterial.EMERALD,
                    "gemDiamond",
                    1.05F,
                    1.075F,
                    0.5F,
                    3.0F,
                    10.0F,
                    6.5F,
                    5.1F,
                    10.0F,
                    4.6F);
            default:
                return new ItemSpear(
                    name,
                    NETHERITE,
                    "ingotNetherite",
                    1.15F,
                    1.2F,
                    0.4F,
                    2.5F,
                    9.0F,
                    5.5F,
                    5.1F,
                    8.75F,
                    4.6F);
        }
    }

    private ItemSpear(String kind, ToolMaterial material, String repair, float attackDuration, float damageMultiplier,
        float delay, float dismountTime, float dismountThreshold, float knockbackTime, float knockbackThreshold,
        float damageTime, float damageThreshold) {
        super(material);
        this.kind = kind;
        this.bonus = material.getDamageVsEntity();
        this.wood = material == ToolMaterial.WOOD;
        this.repair = repair;
        this.attackDuration = attackDuration;
        this.damageMultiplier = damageMultiplier;
        this.delay = delay;
        this.dismountTime = dismountTime;
        this.dismountThreshold = dismountThreshold;
        this.knockbackTime = knockbackTime;
        this.knockbackThreshold = knockbackThreshold;
        this.damageTime = damageTime;
        this.damageThreshold = damageThreshold;
    }

    // ------------------------------------------------------------------ 26.3's numbers

    /** SwingAnimation(STAB, attackDuration * 20): also the jab's cooldown (its minimum attack charge is 1). */
    @Override
    public int swingTicks(ItemStack stack) {
        return (int) (this.attackDuration * 20.0F);
    }

    @Override
    public int delayTicks(ItemStack stack) {
        return (int) (this.delay * 20.0F);
    }

    @Override
    public int dismountTicks(ItemStack stack) {
        return (int) (this.dismountTime * 20.0F);
    }

    @Override
    public int knockbackTicks(ItemStack stack) {
        return (int) (this.knockbackTime * 20.0F);
    }

    @Override
    public int damageTicks(ItemStack stack) {
        return (int) (this.damageTime * 20.0F);
    }

    @Override
    public float forwardMovement(ItemStack stack) {
        return FORWARD;
    }

    public float damageMultiplier() {
        return this.damageMultiplier;
    }

    public float dismountThreshold() {
        return this.dismountThreshold;
    }

    public float knockbackThreshold() {
        return this.knockbackThreshold;
    }

    public float damageThreshold() {
        return this.damageThreshold;
    }

    /** Its sounds: the wooden spear's own, the others' shared. */
    public String sound(String what) {
        return FutureOld.MOD_ID + ":item." + (this.wood ? "spear_wood." : "spear.") + what;
    }

    // ------------------------------------------------------------------ the item

    /** The material's bonus on the player's 1 (26.3: 0 + attackDamageBonus); no attack speed in 1.7.10. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public Multimap getItemAttributeModifiers() {
        Multimap map = HashMultimap.create();
        map.put(
            SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
            new AttributeModifier(field_111210_e, "Weapon modifier", this.bonus, 0));
        return map;
    }

    @Override
    public float func_150931_i() {
        return this.bonus;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.none;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_TICKS;
    }

    /** Item.use with a KineticWeapon: the charge starts, with its sound. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        if (!world.isRemote) {
            Spears.startCharge(player);
            world.playSoundAtEntity(player, sound("use"), 1.0F, 1.0F);
        }
        return stack;
    }

    @Override
    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
        if (!player.worldObj.isRemote) {
            Spears.charge(player, stack, this, count);
        }
    }

    /** No tool: every block as by hand, no wear from digging (26.3's spears have no Tool component). */
    @Override
    public float func_150893_a(ItemStack stack, net.minecraft.block.Block block) {
        return 1.0F;
    }

    @Override
    public boolean func_150897_b(net.minecraft.block.Block block) {
        return false;
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, net.minecraft.block.Block block, int x, int y, int z,
        EntityLivingBase entity) {
        return false;
    }

    @Override
    public boolean getIsRepairable(ItemStack stack, ItemStack material) {
        int wanted = OreDictionary.getOreID(this.repair);
        for (int id : OreDictionary.getOreIDs(material)) {
            if (id == wanted) {
                return true;
            }
        }
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.itemIcon = register.registerIcon(FutureOld.MOD_ID + ":" + this.kind);
        this.inHand = register.registerIcon(FutureOld.MOD_ID + ":" + this.kind + "_in_hand");
    }

    /** The sprite drawn in the hands (26.3's items/<spear>.json: *_in_hand in hand contexts). */
    @SideOnly(Side.CLIENT)
    public IIcon inHandIcon() {
        return this.inHand;
    }
}
