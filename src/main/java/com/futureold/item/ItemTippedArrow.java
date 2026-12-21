package com.futureold.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionHelper;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import com.futureold.FutureOld;
import com.futureold.entity.Arrows;
import com.futureold.entity.Potions;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Tipped arrow: arrow with potion effects at an eighth duration, tinted head. */
public class ItemTippedArrow extends Item {

    @SideOnly(Side.CLIENT)
    private IIcon head;
    @SideOnly(Side.CLIENT)
    private IIcon base;

    public ItemTippedArrow() {
        setHasSubtypes(true);
        setMaxDamage(0);
    }

    /** A tipped arrow of a splash potion's damage. */
    public static ItemStack of(Item item, int damage, int count) {
        return new ItemStack(item, count, damage);
    }

    // ------------------------------------------------------------------ names

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String custom = ModPotions.customName(stack);
        if (custom != null) {
            return custom;
        }
        int damage = stack.getItemDamage();
        List<PotionEffect> effects = Arrows.effects(stack);
        String potion;
        if (!effects.isEmpty()) {
            potion = ItemLingeringPotion.potionName(effects.get(0)
                .getPotionID());
        } else if (Potions.isWater(damage)) {
            potion = "water";
        } else {
            String prefix = PotionHelper.func_77905_c(damage);
            potion = prefix.substring(prefix.lastIndexOf('.') + 1);
        }
        String key = FutureOld.MOD_ID + ".tipped_arrow.effect." + potion;
        if (potion != null && StatCollector.canTranslate(key)) {
            return StatCollector.translateToLocal(key)
                .trim();
        }
        String what = !effects.isEmpty() ? StatCollector.translateToLocal(effects.get(0)
            .getEffectName()) : StatCollector.translateToLocal(PotionHelper.func_77905_c(damage));
        return StatCollector.translateToLocal(getUnlocalizedName() + ".name")
            .trim() + " ("
            + what.trim()
            + ")";
    }

    /** PotionContents.addPotionTooltip with the item's scale: each effect, its level and its eighth of the time. */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        List<PotionEffect> effects = Arrows.effects(stack);
        if (effects.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("potion.empty")
                .trim());
            return;
        }
        for (PotionEffect e : effects) {
            Potion p = Potion.potionTypes[e.getPotionID()];
            if (p == null) {
                continue;
            }
            String s = StatCollector.translateToLocal(e.getEffectName())
                .trim();
            if (e.getAmplifier() > 0) {
                s += " " + StatCollector.translateToLocal("potion.potency." + e.getAmplifier())
                    .trim();
            }
            PotionEffect scaled = new PotionEffect(
                e.getPotionID(),
                Math.max(MathHelper.floor_float(e.getDuration() * Arrows.TIPPED_DURATION_SCALE), 1),
                e.getAmplifier());
            if (!p.isInstant()) {
                s += " (" + Potion.getDurationString(scaled) + ")";
            }
            lines.add((p.isBadEffect() ? EnumChatFormatting.RED : EnumChatFormatting.BLUE) + s);
        }
    }

    // ------------------------------------------------------------------ looks

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.head = register.registerIcon(FutureOld.MOD_ID + ":tipped_arrow_head");
        this.base = register.registerIcon(FutureOld.MOD_ID + ":tipped_arrow_base");
        this.itemIcon = this.base;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean requiresMultipleRenderPasses() {
        return true;
    }

    /** layer0 the head (tinted), layer1 the base. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        return pass == 0 ? this.head : this.base;
    }

    /** The potion tint (default -13083194, water's) on the head. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getColorFromItemStack(ItemStack stack, int pass) {
        if (pass != 0) {
            return 0xFFFFFF;
        }
        int c = Arrows.color(stack);
        return c == -1 ? Potions.WATER_COLOR : c & 0xFFFFFF;
    }

    /** One of water and of each of vanilla's splash potions, as the lingering potions (item/CreativeOrder). */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(of(item, 16384, 1));
        List<ItemStack> potions = new ArrayList<>();
        Items.potionitem.getSubItems(Items.potionitem, tab, potions);
        for (ItemStack s : potions) {
            if (ItemPotion.isSplash(s.getItemDamage())) {
                list.add(of(item, s.getItemDamage(), 1));
            }
        }
    }
}
