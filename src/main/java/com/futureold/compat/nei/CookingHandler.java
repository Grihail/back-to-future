package com.futureold.compat.nei;

import java.awt.Rectangle;
import java.util.List;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;

import com.futureold.content.Refs;
import com.futureold.recipe.Workstations;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.recipe.FurnaceRecipeHandler;

/** Blast furnace and smoker recipes in NEI: the furnace handler, twice as fast. */
public abstract class CookingHandler extends FurnaceRecipeHandler {

    /** Blast furnace (true) or smoker. */
    abstract boolean blast();

    abstract String id();

    private List<ItemStack[]> recipes() {
        return Workstations.cookingRecipes(blast());
    }

    private SmeltingPair pair(ItemStack[] r) {
        return new SmeltingPair(r[0].copy(), r[1].copy());
    }

    @Override
    public String getRecipeName() {
        ItemStack s = Refs.stack(blast() ? "futureold:blast_furnace:0" : "futureold:smoker:0", 1);
        return s != null ? s.getDisplayName() : id();
    }

    @Override
    public String getOverlayIdentifier() {
        return id();
    }

    /** No transfer rects on the furnace's screen (the mod's furnaces use it too). */
    @Override
    public Class<? extends GuiContainer> getGuiClass() {
        return null;
    }

    /** The arrow's rect, which NEI opens for the workstation's item (the furnace's is "smelting"). */
    @Override
    public String specifyTransferRect() {
        return id();
    }

    @Override
    public void loadTransferRects() {
        this.transferRects.add(new RecipeTransferRect(new Rectangle(50, 23, 18, 18), "fuel"));
        this.transferRects.add(new RecipeTransferRect(new Rectangle(74, 23, 24, 18), id()));
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(id())) {
            for (ItemStack[] r : recipes()) {
                this.arecipes.add(pair(r));
            }
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (ItemStack[] r : recipes()) {
            if (NEIServerUtils.areStacksSameType(r[1], result)) {
                this.arecipes.add(pair(r));
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (ItemStack[] r : recipes()) {
            if (NEIServerUtils.areStacksSameTypeCrafting(r[0], ingredient)) {
                SmeltingPair p = pair(r);
                p.setIngredientPermutation(p.getIngredients(), ingredient);
                this.arecipes.add(p);
            }
        }
    }

    @Override
    public void drawExtras(int recipe) {
        drawProgressBar(51, 25, 176, 0, 14, 14, 48, 7);
        drawProgressBar(74, 23, 176, 14, 24, 16, 24, 0);
    }

    public static class Blasting extends CookingHandler {

        static final String ID = "futureold.blasting";

        @Override
        boolean blast() {
            return true;
        }

        @Override
        String id() {
            return ID;
        }
    }

    public static class Smoking extends CookingHandler {

        static final String ID = "futureold.smoking";

        @Override
        boolean blast() {
            return false;
        }

        @Override
        String id() {
            return ID;
        }
    }
}
