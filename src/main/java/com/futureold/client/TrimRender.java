package com.futureold.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.item.ArmorTrims;

/** Draws armor trims on worn armor and on armor items. */
public final class TrimRender {

    private static final String[] SLOTS = { "helmet", "chestplate", "leggings", "boots" };
    private static final String[] PALETTES = { "amethyst", "copper", "copper_darker", "diamond", "diamond_darker",
        "emerald", "gold", "gold_darker", "iron", "iron_darker", "lapis", "netherite", "netherite_darker", "quartz",
        "redstone", "resin" };
    /** Palette -> the overlay of each piece (by armor type). */
    private static final Map<String, IIcon[]> ICONS = new HashMap<>();

    private TrimRender() {}

    /** The armor pass that was drawn (it returned more than 0) gets its trim over it. */
    public static void trim(EntityLivingBase e, int pass, int result, ModelBase model, float a, float b, float c,
        float d, float f, float g) {
        if (e == null || result <= 0 || pass < 0 || pass > 3) {
            return;
        }
        // 26.3 draws no trims on a baby's armor (EquipmentLayerRenderer: HUMANOID_BABY)
        if (e instanceof com.futureold.entity.EntityModZombie && ((com.futureold.entity.EntityModZombie) e).isBaby()) {
            return;
        }
        ItemStack stack = e.getEquipmentInSlot(4 - pass);
        if (stack == null || !(stack.getItem() instanceof ItemArmor)) {
            return;
        }
        ResourceLocation tex = ArmorTrims.texture(stack, pass);
        if (tex == null) {
            return;
        }
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(tex);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        model.render(e, a, b, c, d, f, g);
    }

    /** The overlays of every palette, into the items' atlas. */
    public static void registerIcons(IIconRegister register) {
        for (String palette : PALETTES) {
            IIcon[] icons = new IIcon[4];
            for (int i = 0; i < 4; i++) {
                icons[i] = register.registerIcon(FutureOld.MOD_ID + ":trims/" + SLOTS[i] + "_trim_" + palette);
            }
            ICONS.put(palette, icons);
        }
    }

    /** The trim's overlay of an armor item, or null. */
    public static IIcon icon(ItemStack stack) {
        String palette = ArmorTrims.palette(stack);
        IIcon[] icons = palette == null ? null : ICONS.get(palette);
        int type = ((ItemArmor) stack.getItem()).armorType;
        return icons == null || type < 0 || type > 3 ? null : icons[type];
    }
}
