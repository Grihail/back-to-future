package com.futureold.block;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Ominous banner: a white banner with eight layers, its own name and hidden layers, marked "Ominous". */
public final class OminousBanner {

    /** The mark of the ominous banner's item_name, tooltip_display and rarity. */
    public static final String TAG = "Ominous";

    /** getBannerComponentPatch's layers, the colors by BannerPatterns.COLOR_NAMES. */
    public static final List<BannerPatterns.Layer> LAYERS = Collections.unmodifiableList(
        Arrays.asList(
            new BannerPatterns.Layer("rhombus", 9),
            new BannerPatterns.Layer("stripe_bottom", 8),
            new BannerPatterns.Layer("stripe_center", 7),
            new BannerPatterns.Layer("border", 8),
            new BannerPatterns.Layer("stripe_middle", 15),
            new BannerPatterns.Layer("half_horizontal", 8),
            new BannerPatterns.Layer("circle", 8),
            new BannerPatterns.Layer("border", 15)));

    private OminousBanner() {}

    private static Item white() {
        return BlockBanner.itemsByColor()
            .get("white");
    }

    /** Raid.getOminousBannerInstance: one ominous banner (null without the white banner). */
    public static ItemStack create() {
        Item white = white();
        if (white == null) {
            return null;
        }
        return mark(BannerPatterns.with(new ItemStack(white), LAYERS));
    }

    /** The stack with the ominous banner's mark. */
    public static ItemStack mark(ItemStack banner) {
        NBTTagCompound tag = banner.hasTagCompound() ? banner.getTagCompound() : new NBTTagCompound();
        tag.setBoolean(TAG, true);
        banner.setTagCompound(tag);
        return banner;
    }

    /** Whether a stack has the ominous banner's name, rarity and hidden layers. */
    public static boolean isMarked(ItemStack s) {
        return s != null && s.hasTagCompound()
            && s.getTagCompound()
                .getBoolean(TAG);
    }

    /** True if the stack is exactly the ominous banner. */
    public static boolean matches(ItemStack s) {
        if (s == null || s.stackSize != 1 || s.getItem() != white() || !s.hasTagCompound()) {
            return false;
        }
        ItemStack template = create();
        return template != null && template.getItemDamage() == s.getItemDamage()
            && template.getTagCompound()
                .equals(s.getTagCompound());
    }
}
