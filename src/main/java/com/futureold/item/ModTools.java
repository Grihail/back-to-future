package com.futureold.item;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.item.Item;
import net.minecraft.item.Item.ToolMaterial;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraftforge.oredict.OreDictionary;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

/** Copper and netherite tools with 26.3 attack damage. */
public final class ModTools {

    private ModTools() {}

    /** The copper or netherite tool of a 26.3 name, or null. */
    public static Item of(String name) {
        boolean copper = name.startsWith("copper_");
        if (!copper && !name.startsWith("netherite_")) {
            return null;
        }
        ToolMaterial m = copper ? ItemSpear.COPPER : ItemSpear.NETHERITE;
        String repair = copper ? "ingotCopper" : "ingotNetherite";
        switch (name.substring(name.indexOf('_') + 1)) {
            case "sword":
                return new Sword(m, repair, 3.0F);
            case "shovel":
                return new Shovel(m, repair, 1.5F);
            case "pickaxe":
                return new Pickaxe(m, repair, 1.0F);
            case "axe":
                return new Axe(m, repair, copper ? 7.0F : 5.0F);
            case "hoe":
                return new Hoe(m, repair, copper ? -1.0F : -4.0F);
            default:
                return null;
        }
    }

    /** Item.Properties.tool: the item's damage plus the material's bonus, an addition on the player's 1. */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static Multimap damage(java.util.UUID id, ToolMaterial m, float damage) {
        Multimap map = HashMultimap.create();
        float total = damage + m.getDamageVsEntity();
        if (total != 0.0F) {
            map.put(
                SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
                new AttributeModifier(id, "Tool modifier", total, 0));
        }
        return map;
    }

    /** Repairable with the material's ingot (by its ore name, as the spears). */
    private static boolean repairs(String repair, ItemStack material) {
        int wanted = OreDictionary.getOreID(repair);
        for (int id : OreDictionary.getOreIDs(material)) {
            if (id == wanted) {
                return true;
            }
        }
        return false;
    }

    static final class Sword extends ItemSword {

        private final ToolMaterial m;
        private final String repair;
        private final float damage;

        Sword(ToolMaterial m, String repair, float damage) {
            super(m);
            this.m = m;
            this.repair = repair;
            this.damage = damage;
        }

        @Override
        public Multimap getItemAttributeModifiers() {
            return ModTools.damage(field_111210_e, this.m, this.damage);
        }

        /** What mobs weigh a weapon by. */
        @Override
        public float func_150931_i() {
            return this.damage + this.m.getDamageVsEntity();
        }

        @Override
        public boolean getIsRepairable(ItemStack stack, ItemStack material) {
            return repairs(this.repair, material);
        }
    }

    static final class Shovel extends ItemSpade {

        private final ToolMaterial m;
        private final String repair;
        private final float damage;

        Shovel(ToolMaterial m, String repair, float damage) {
            super(m);
            this.m = m;
            this.repair = repair;
            this.damage = damage;
        }

        @Override
        public Multimap getItemAttributeModifiers() {
            return ModTools.damage(field_111210_e, this.m, this.damage);
        }

        @Override
        public boolean getIsRepairable(ItemStack stack, ItemStack material) {
            return repairs(this.repair, material);
        }
    }

    static final class Pickaxe extends ItemPickaxe {

        private final ToolMaterial m;
        private final String repair;
        private final float damage;

        Pickaxe(ToolMaterial m, String repair, float damage) {
            super(m);
            this.m = m;
            this.repair = repair;
            this.damage = damage;
        }

        @Override
        public Multimap getItemAttributeModifiers() {
            return ModTools.damage(field_111210_e, this.m, this.damage);
        }

        @Override
        public boolean getIsRepairable(ItemStack stack, ItemStack material) {
            return repairs(this.repair, material);
        }
    }

    /** An axe to 1.7.10 too: it strips, scrapes copper and disables shields (ItemAxe, as the mod checks). */
    static final class Axe extends ItemAxe {

        private final ToolMaterial m;
        private final String repair;
        private final float damage;

        Axe(ToolMaterial m, String repair, float damage) {
            super(m);
            this.m = m;
            this.repair = repair;
            this.damage = damage;
        }

        @Override
        public Multimap getItemAttributeModifiers() {
            return ModTools.damage(field_111210_e, this.m, this.damage);
        }

        @Override
        public boolean getIsRepairable(ItemStack stack, ItemStack material) {
            return repairs(this.repair, material);
        }
    }

    /** The hoe's damage is -1 + 1 (copper) or -4 + 4 (netherite): nothing on the player's 1, as 1.7.10's hoes. */
    static final class Hoe extends ItemHoe {

        private final String repair;

        Hoe(ToolMaterial m, String repair, float damage) {
            super(m);
            this.repair = repair;
        }

        @Override
        public boolean getIsRepairable(ItemStack stack, ItemStack material) {
            return repairs(this.repair, material);
        }
    }
}
