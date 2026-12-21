package com.futureold.compat.nei;

import java.awt.Rectangle;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;

/** NEI handler for a one-item-to-one-item workstation without fuel, drawn like the furnace. */
public abstract class OneToOneHandler extends TemplateRecipeHandler {

    /** The height of a recipe (NEIFutureOldConfig's handler info). */
    static final int HEIGHT = 26;

    public final class Pair extends CachedRecipe {

        final PositionedStack in, out;

        Pair(ItemStack in, ItemStack out) {
            ItemStack i = in.copy();
            i.stackSize = 1;
            this.in = new PositionedStack(i, 43, 5);
            this.out = new PositionedStack(out.copy(), 103, 5);
        }

        @Override
        public PositionedStack getIngredient() {
            return this.in;
        }

        @Override
        public PositionedStack getResult() {
            return this.out;
        }
    }

    /** The handler's id (its recipes' output id, its catalysts' handler). */
    abstract String id();

    /** Inputs and results. */
    abstract List<ItemStack[]> recipes();

    /** The workstation's item. */
    abstract ItemStack station();

    @Override
    public String getRecipeName() {
        ItemStack s = station();
        return s != null ? s.getDisplayName() : id();
    }

    @Override
    public String getOverlayIdentifier() {
        return id();
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/furnace.png";
    }

    @Override
    public void loadTransferRects() {
        this.transferRects.add(new RecipeTransferRect(new Rectangle(70, 5, 24, 17), id()));
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(id())) {
            for (ItemStack[] r : recipes()) {
                this.arecipes.add(new Pair(r[0], r[1]));
            }
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (ItemStack[] r : recipes()) {
            if (NEIServerUtils.areStacksSameType(r[1], result)) {
                this.arecipes.add(new Pair(r[0], r[1]));
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (ItemStack[] r : recipes()) {
            if (NEIServerUtils.areStacksSameTypeCrafting(r[0], ingredient)) {
                Pair p = new Pair(r[0], r[1]);
                p.setIngredientPermutation(Collections.singletonList(p.in), ingredient);
                this.arecipes.add(p);
            }
        }
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1, 1, 1, 1);
        GuiDraw.changeTexture(getGuiTexture());
        GuiDraw.drawTexturedModalRect(42, 4, 55, 16, 18, 18);
        GuiDraw.drawTexturedModalRect(70, 5, 79, 34, 24, 17);
        GuiDraw.drawTexturedModalRect(98, 0, 111, 30, 26, 26);
    }

    @Override
    public void drawExtras(int recipe) {
        drawProgressBar(70, 5, 176, 14, 24, 16, 48, 0);
    }
}
