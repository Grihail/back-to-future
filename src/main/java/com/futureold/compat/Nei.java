package com.futureold.compat;

import net.minecraft.nbt.NBTTagCompound;

import com.futureold.FutureOld;
import com.futureold.Tags;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInterModComms;

/** NEI recipe tab looks, sent as IMC messages without NEI classes. */
public final class Nei {

    private static final String MOD = "NotEnoughItems";

    private Nei() {}

    /** Call in init. */
    public static void register() {
        if (!Loader.isModLoaded(MOD)) {
            return;
        }
        // handler ids (the handlers' overlay identifiers), the tab's item, a recipe's height
        tab("futureold.stonecutting", "futureold:stonecutter:0", 26);
        tab("futureold.campfire", "futureold:campfire:0", 26);
        tab("futureold.blasting", "futureold:blast_furnace:0", 65);
        tab("futureold.smoking", "futureold:smoker:0", 65);
        tab("futureold.smithing", "futureold:cube_28:5", 22);
        tab("futureold.loom", "futureold:loom:0", 26);
        tab("futureold.grindstone", "futureold:grindstone:0", 26);
        tab("futureold.mob_drops", "minecraft:skull:2", 154, false);
        tab("futureold.bartering", "futureold:piglin_spawn_egg:0", 26);
        tab("futureold.trading", "futureold:wandering_trader_spawn_egg:0", 38);
        // handlers sharing NEI's ids ("crafting", "brewing") are found by their class names
        tab("com.futureold.compat.nei.CraftingExtrasHandler", "minecraft:crafting_table", 65);
        tab("com.futureold.compat.nei.LingeringBrewingHandler", "minecraft:brewing_stand", 65);
    }

    private static void tab(String handler, String item, int height) {
        tab(handler, item, height, true);
    }

    /** A tab: its handler, item and a recipe's height; several recipes a page or one. */
    private static void tab(String handler, String item, int height, boolean several) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("handler", handler);
        t.setString("modName", Tags.MOD_NAME);
        t.setString("modId", FutureOld.MOD_ID);
        t.setString("itemName", item);
        t.setInteger("handlerWidth", 166);
        t.setInteger("handlerHeight", height);
        t.setBoolean("multipleWidgetsAllowed", several);
        t.setBoolean("showOverlayButton", false);
        FMLInterModComms.sendMessage(MOD, "registerHandlerInfo", t);
    }
}
