package com.futureold.compat.nei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

import com.futureold.Tags;
import com.futureold.content.Refs;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;
import codechicken.nei.recipe.TemplateRecipeHandler;

/**
 * The mod's NEI plugin, found by NEI by its name (NEI*Config): recipe tabs for the workstations whose recipes are the
 * mod's own (the crafting table's and the furnace's NEI shows itself). The tabs' looks — compat/Nei.
 */
public class NEIFutureOldConfig implements IConfigureNEI {

    @Override
    public void loadConfig() {
        API.registerNEIGuiHandler(new EffectCardsGuiHandler());
        handler(new StonecuttingHandler(), "futureold:stonecutter:0");
        handler(new SmithingHandler(), "futureold:cube_28:5");
        handler(new CookingHandler.Blasting(), "futureold:blast_furnace:0");
        handler(new CookingHandler.Smoking(), "futureold:smoker:0");
        handler(new CampfireHandler(), "futureold:campfire:0", "futureold:soul_campfire:0");
        handler(new LoomHandler(), "futureold:loom:0");
        handler(new GrindstoneHandler(), "futureold:grindstone:0");
        handler(new MobDropsHandler());
        handler(new BarteringHandler(), "futureold:piglin_spawn_egg:0");
        // trading: the job sites, the villager's and the wandering trader's eggs
        List<String> trading = new ArrayList<>();
        for (com.futureold.trade.Trades.Profession p : com.futureold.trade.Trades.data().professions) {
            trading.addAll(p.job_sites);
        }
        trading.add("minecraft:spawn_egg:120");
        trading.add("futureold:wandering_trader_spawn_egg:0");
        handler(new TradingHandler(), trading.toArray(new String[0]));
        // the crafting table's (handler "crafting", whose catalyst the crafter is too) and the brewing stand's
        handler(new CraftingExtrasHandler(), "futureold:crafter:0");
        // NEI has found vanilla's brewing before it loads plugins
        LingeringBrewingHandler.addRecipes();
        LingeringBrewingHandler.addItems();
        handler(new LingeringBrewingHandler());
        CreativeSort.register();
        // the discs and the eggs join NEI's own groups (mixins/late/MixinNEICollapsibleItems)
        API.addCollapsibleGroup("futureold:lingering_potion");
        API.addCollapsibleGroup("futureold:tipped_arrow");
        // the bundle's tooltip with its items (client/BundleClient)
        codechicken.nei.guihook.GuiContainerManager.addTooltipHandler(new BundleTooltipHandler());
    }

    private static void handler(TemplateRecipeHandler h, String... stations) {
        API.registerRecipeHandler(h);
        API.registerUsageHandler(h);
        for (String s : stations) {
            ItemStack station = Refs.stack(s, 1);
            if (station != null) {
                API.addRecipeCatalyst(station, h.getOverlayIdentifier());
            }
        }
    }

    @Override
    public String getName() {
        return Tags.MOD_NAME;
    }

    @Override
    public String getVersion() {
        return Tags.VERSION;
    }
}
