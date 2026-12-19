package com.futureold.item;

import java.util.Random;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;

/**
 * 26.3's copper and netherite horse armor (Items.COPPER_HORSE_ARMOR, NETHERITE_HORSE_ARMOR: their ArmorMaterials'
 * body defense 4 and 19, netherite's toughness 3 and knockback resistance 0.1, one to a stack; netherite's does not
 * burn). The horse wears them as vanilla's armor (MixinEntityHorse: armor index {@link #index}, the texture
 * entity/horse/armor/[material], 26.3's laid out for 1.7.10's horse by the generator). 26.3's shears do not take horse
 * armor off here, as they do not take vanilla's.
 * <p>
 * Found where 26.3 puts it, always as often as the iron horse armor beside it (each 26.3 table weighs them the same):
 * the chests of {@link #CHESTS} and the nether fortress (MixinNetherBridgePiece). 26.3's end city has it too; 1.7.10
 * has no end cities.
 */
public class ItemModHorseArmor extends Item {

    /** The horse's armor indexes after vanilla's 0 none, 1 iron, 2 gold, 3 diamond. */
    public static final int COPPER = 4, NETHERITE = 5, LEATHER = 6;
    /** By the armor index: the texture's material, the texture key, ArmorType.BODY defense, toughness, knockback. */
    public static final String[] MATERIALS = { "copper", "netherite", "leather" };
    public static final String[] KEYS = { "coo", "neo", "lea" };
    public static final int[] DEFENSE = { 4, 19, 3 };
    public static final float[] TOUGHNESS = { 0.0F, 3.0F, 0.0F };
    public static final float[] KNOCKBACK = { 0.0F, 0.1F, 0.0F };
    /**
     * The horse's watcher slot of its leather armor's color (MixinEntityHorse). Not 23: Bookshelf's EntityHorseTransformer
     * keeps its horse armor there ("Duplicate id value for 23!", no horse could be made).
     */
    public static final int COLOR_DATA = 29;
    /** DyedItemColor.LEATHER_COLOR: leather horse armor never dyed. */
    public static final int LEATHER_COLOR = 0xA06540;

    public final int index;
    /** 26.3's dungeon, desert pyramid, jungle temple, stronghold corridor and weaponsmith tables. */
    private static final String[] CHESTS = { ChestGenHooks.DUNGEON_CHEST, ChestGenHooks.PYRAMID_DESERT_CHEST,
        ChestGenHooks.PYRAMID_JUNGLE_CHEST, ChestGenHooks.STRONGHOLD_CORRIDOR, ChestGenHooks.VILLAGE_BLACKSMITH };

    public ItemModHorseArmor(int index) {
        this.index = index;
        setMaxStackSize(1);
    }

    /**
     * Leather's (26.3's leather_horse_armor): dyed (item/ArmorTrims' dyeing) and drawn as its two layers, the dyed one and
     * its overlay (on the horse: MixinRenderHorse; its color goes to the clients in the horse's watcher).
     */
    public int dyeColor(net.minecraft.item.ItemStack stack) {
        return this.index == LEATHER ? ArmorTrims.colorOrDefault(stack, LEATHER_COLOR) : -1;
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    private net.minecraft.util.IIcon overlay;

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void registerIcons(net.minecraft.client.renderer.texture.IIconRegister register) {
        super.registerIcons(register);
        if (this.index == LEATHER) {
            this.overlay = register.registerIcon(com.futureold.FutureOld.MOD_ID + ":leather_horse_armor_overlay");
        }
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public boolean requiresMultipleRenderPasses() {
        return this.index == LEATHER;
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public net.minecraft.util.IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        return pass == 1 && this.overlay != null ? this.overlay : super.getIconFromDamageForRenderPass(damage, pass);
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public int getColorFromItemStack(net.minecraft.item.ItemStack stack, int pass) {
        return this.index == LEATHER && pass == 0 ? dyeColor(stack) : 0xFFFFFF;
    }

    /** Toughness (ArmorMaterials' body attributes) of a horse armor index, vanilla's diamond 2 among them. */
    public static float toughness(int index) {
        return index == 3 ? 2.0F : index >= COPPER ? TOUGHNESS[index - COPPER] : 0.0F;
    }

    public static float knockbackResistance(int index) {
        return index >= COPPER ? KNOCKBACK[index - COPPER] : 0.0F;
    }

    /** Call after the items are registered. */
    public static void addLoot(Item armor) {
        for (String c : CHESTS) {
            WeightedRandomChestContent iron = iron(ChestGenHooks.getInfo(c).getItems(new Random()));
            if (iron != null) {
                ChestGenHooks.addItem(c, copper(armor, iron));
            }
        }
    }

    /** The table with the copper armor after the iron's, at its weight (the nether fortress's). */
    public static WeightedRandomChestContent[] withCopper(WeightedRandomChestContent[] table, Item armor) {
        WeightedRandomChestContent iron = iron(table);
        if (iron == null) {
            return table;
        }
        WeightedRandomChestContent[] out = java.util.Arrays.copyOf(table, table.length + 1);
        out[table.length] = copper(armor, iron);
        return out;
    }

    private static WeightedRandomChestContent iron(WeightedRandomChestContent[] table) {
        for (WeightedRandomChestContent w : table) {
            if (w.theItemId != null && w.theItemId.getItem() == Items.iron_horse_armor) {
                return w;
            }
        }
        return null;
    }

    private static WeightedRandomChestContent copper(Item armor, WeightedRandomChestContent iron) {
        return new WeightedRandomChestContent(new ItemStack(armor), 1, 1, iron.itemWeight);
    }
}
