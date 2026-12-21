package com.futureold.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.futureold.FutureOld;

/** Smithing templates: tooltip and empty-slot icons; netherite upgrade and the eighteen armor trims. */
public class ItemSmithingTemplate extends Item {

    /** The netherite upgrade's empty icons (createNetheriteUpgradeIconList; no nautilus armor in the mod). */
    private static final String[] UPGRADE_BASE = { "helmet", "sword", "chestplate", "pickaxe", "leggings", "axe",
        "boots", "hoe", "shovel", "spear" };
    private static final String[] UPGRADE_ADDITION = { "ingot" };
    /** createTrimmableArmorIconList, createTrimmableMaterialIconList. */
    private static final String[] TRIM_BASE = { "helmet", "chestplate", "leggings", "boots" };
    private static final String[] TRIM_ADDITION = { "ingot", "redstone_dust", "lapis_lazuli", "quartz", "diamond",
        "emerald", "amethyst_shard" };

    private final String kind;

    /** @param trim an armor trim's template, else the netherite upgrade */
    public ItemSmithingTemplate(boolean trim) {
        this.kind = trim ? "armor_trim" : "netherite_upgrade";
    }

    public String[] baseIcons() {
        return this.kind.equals("armor_trim") ? TRIM_BASE : UPGRADE_BASE;
    }

    public String[] additionIcons() {
        return this.kind.equals("armor_trim") ? TRIM_ADDITION : UPGRADE_ADDITION;
    }

    /** getBaseSlotDescription. */
    public String baseSlotDescription() {
        return text("smithing_template." + this.kind + ".base_slot_description");
    }

    /** getAdditionSlotDescription. */
    public String additionsSlotDescription() {
        return text("smithing_template." + this.kind + ".additions_slot_description");
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        String gray = EnumChatFormatting.GRAY.toString(), blue = EnumChatFormatting.BLUE.toString();
        lines.add(gray + text("smithing_template"));
        lines.add("");
        lines.add(gray + text("smithing_template.applies_to"));
        lines.add(" " + blue + text("smithing_template." + this.kind + ".applies_to"));
        lines.add(gray + text("smithing_template.ingredients"));
        lines.add(" " + blue + text("smithing_template." + this.kind + ".ingredients"));
    }

    public static String text(String key) {
        return StatCollector.translateToLocal(FutureOld.MOD_ID + "." + key);
    }
}
