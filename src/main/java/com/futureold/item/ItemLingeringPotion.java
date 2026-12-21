package com.futureold.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.EntityLingeringPotion;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Lingering potion: thrown into a cloud of its effects at a quarter duration. */
public class ItemLingeringPotion extends ItemPotion {

    public static final float DURATION_SCALE = 0.25F;
    /** 1.7.10's effects -> 26.3's potions, for the names. */
    private static final Map<Integer, String> POTIONS = new HashMap<>();

    static {
        POTIONS.put(Potion.moveSpeed.id, "swiftness");
        POTIONS.put(Potion.moveSlowdown.id, "slowness");
        POTIONS.put(Potion.damageBoost.id, "strength");
        POTIONS.put(Potion.heal.id, "healing");
        POTIONS.put(Potion.harm.id, "harming");
        POTIONS.put(Potion.jump.id, "leaping");
        POTIONS.put(Potion.regeneration.id, "regeneration");
        POTIONS.put(Potion.fireResistance.id, "fire_resistance");
        POTIONS.put(Potion.waterBreathing.id, "water_breathing");
        POTIONS.put(Potion.invisibility.id, "invisibility");
        POTIONS.put(Potion.nightVision.id, "night_vision");
        POTIONS.put(Potion.weakness.id, "weakness");
        POTIONS.put(Potion.poison.id, "poison");
    }

    @SideOnly(Side.CLIENT)
    private IIcon bottle;

    /** 26.3's potion name of a 1.7.10 effect (the first effect of a potion), or null. */
    public static String potionName(int effectId) {
        return POTIONS.get(effectId);
    }

    public ItemLingeringPotion() {
        setMaxStackSize(1);
    }

    /** A lingering potion of a splash potion's damage. */
    public static ItemStack of(Item item, int damage) {
        return new ItemStack(item, 1, damage);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        world.playSoundAtEntity(
            player,
            FutureOld.MOD_ID + ":entity.lingering_potion.throw",
            0.5F,
            0.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
        if (!world.isRemote) {
            world.spawnEntityInWorld(new EntityLingeringPotion(world, player, stack.copy()));
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return stack;
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        return stack;
    }

    // ------------------------------------------------------------------ names

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String custom = ModPotions.customName(stack);
        if (custom != null) {
            return custom;
        }
        int damage = stack.getItemDamage();
        List<?> effects = getEffects(damage);
        String potion;
        if (effects != null && !effects.isEmpty()) {
            potion = POTIONS.get(((PotionEffect) effects.get(0)).getPotionID());
        } else if (com.futureold.entity.Potions.isWater(damage)) {
            potion = "water";
        } else {
            String prefix = PotionHelper.func_77905_c(damage);
            potion = prefix.substring(prefix.lastIndexOf('.') + 1);
        }
        String key = FutureOld.MOD_ID + ".lingering_potion.effect." + potion;
        if (potion != null && StatCollector.canTranslate(key)) {
            return StatCollector.translateToLocal(key)
                .trim();
        }
        // An effect or a kind 26.3 has no lingering potion of: 1.7.10's way (its prefix or effect, then the name)
        String what = effects != null && !effects.isEmpty()
            ? StatCollector.translateToLocal(((PotionEffect) effects.get(0)).getEffectName())
            : StatCollector.translateToLocal(PotionHelper.func_77905_c(damage));
        return StatCollector.translateToLocal(getUnlocalizedName() + ".name")
            .trim() + " ("
            + what.trim()
            + ")";
    }

    /** Vanilla's lines, the effects' times a quarter (PotionContents.addPotionTooltip with the item's scale). */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        List<String> own = new ArrayList<>();
        super.addInformation(stack, player, own, advanced);
        List<?> effects = getEffects(stack);
        if (effects != null) {
            for (int i = 0; i < effects.size() && i < own.size(); i++) {
                PotionEffect e = (PotionEffect) effects.get(i);
                Potion p = Potion.potionTypes[e.getPotionID()];
                String s = StatCollector.translateToLocal(e.getEffectName())
                    .trim();
                if (e.getAmplifier() > 0) {
                    s += " " + StatCollector.translateToLocal("potion.potency." + e.getAmplifier())
                        .trim();
                }
                PotionEffect scaled = new PotionEffect(
                    e.getPotionID(),
                    Math.max((int) Math.floor(e.getDuration() * DURATION_SCALE), 1),
                    e.getAmplifier());
                if (scaled.getDuration() > 20) {
                    s += " (" + Potion.getDurationString(scaled) + ")";
                }
                own.set(i, (p.isBadEffect() ? EnumChatFormatting.RED : EnumChatFormatting.GRAY) + s);
            }
        }
        lines.addAll(own);
    }

    // ------------------------------------------------------------------ looks

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.bottle = register.registerIcon(FutureOld.MOD_ID + ":lingering_potion");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int damage) {
        return this.bottle;
    }

    /** The bottle over vanilla's overlay (26.3's potion_overlay, MixinItemPotionIcons), as vanilla's potions. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        return pass == 0 ? ItemPotion.func_94589_d("overlay") : this.bottle;
    }

    /** No glint, as 26.3's potions. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean hasEffect(ItemStack stack) {
        return false;
    }

    /** A lingering one of water and of each of vanilla's splash potions. */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(of(item, 16384));
        List<ItemStack> potions = new ArrayList<>();
        Items.potionitem.getSubItems(Items.potionitem, tab, potions);
        for (ItemStack s : potions) {
            if (isSplash(s.getItemDamage())) {
                list.add(of(item, s.getItemDamage()));
            }
        }
    }

}
