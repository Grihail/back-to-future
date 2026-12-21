package com.futureold.compat.nei;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.futureold.block.BlockGrindstone;
import com.futureold.content.Refs;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.ItemList;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;

/** NEI grindstone page showing example repairs and disenchants. */
public class GrindstoneHandler extends TemplateRecipeHandler {

    static final String ID = "futureold.grindstone";
    static final int HEIGHT = 26;
    private static final String REPAIR = "futureold:grindstone:repair", DISENCHANT = "futureold:grindstone:disenchant";

    public final class Recipe extends CachedRecipe {

        final List<PositionedStack> ingredients = new ArrayList<>();
        final PositionedStack result;
        final String group;

        Recipe(ItemStack a, ItemStack b, ItemStack result, String group) {
            this.ingredients.add(new PositionedStack(a.copy(), 31, 5));
            if (b != null) {
                this.ingredients.add(new PositionedStack(b.copy(), 49, 5));
            }
            this.result = new PositionedStack(result, 107, 5);
            this.group = group;
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return this.ingredients;
        }

        @Override
        public PositionedStack getResult() {
            return this.result;
        }
    }

    /** Two worn copies of an item (a damageable one) and their repair. */
    private void repair(ItemStack item) {
        if (item == null || !item.isItemStackDamageable()) {
            return;
        }
        ItemStack worn = item.copy();
        worn.stackSize = 1;
        worn.setItemDamage(worn.getMaxDamage() * 3 / 4);
        ItemStack out = BlockGrindstone.ContainerGrind.result(worn, worn.copy());
        if (out != null) {
            this.arecipes.add(new Recipe(worn, worn, out, REPAIR));
        }
    }

    /** An enchanted item or book and what it gives bare. */
    private void disenchant(ItemStack item) {
        if (item == null || !item.isItemEnchanted() && item.getItem() != Items.enchanted_book) {
            return;
        }
        ItemStack one = item.copy();
        one.stackSize = 1;
        ItemStack out = BlockGrindstone.ContainerGrind.result(one, null);
        if (out != null) {
            this.arecipes.add(new Recipe(one, null, out, DISENCHANT));
        }
    }

    /** NEI's item list (empty until NEI has loaded it). */
    private static List<ItemStack> items() {
        return ItemList.items;
    }

    @Override
    public Object getRecipeGroupId(int recipe) {
        CachedRecipe r = this.arecipes.get(recipe);
        return r instanceof Recipe ? ((Recipe) r).group : null;
    }

    @Override
    public String getRecipeName() {
        ItemStack s = Refs.stack("futureold:grindstone:0", 1);
        return s != null ? s.getDisplayName() : ID;
    }

    @Override
    public String getOverlayIdentifier() {
        return ID;
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/furnace.png";
    }

    @Override
    public void loadTransferRects() {
        this.transferRects.add(new RecipeTransferRect(new Rectangle(76, 5, 24, 17), ID));
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(ID)) {
            for (ItemStack s : items()) {
                repair(s);
            }
            for (ItemStack s : items()) {
                disenchant(s);
            }
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        if (result == null) {
            return;
        }
        repair(result);
        if (result.getItem() == Items.book) {
            for (ItemStack s : items()) {
                if (s.getItem() == Items.enchanted_book) {
                    disenchant(s);
                }
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        repair(ingredient);
        disenchant(ingredient);
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1, 1, 1, 1);
        GuiDraw.changeTexture(getGuiTexture());
        GuiDraw.drawTexturedModalRect(30, 4, 55, 16, 18, 18);
        GuiDraw.drawTexturedModalRect(48, 4, 55, 16, 18, 18);
        GuiDraw.drawTexturedModalRect(76, 5, 79, 34, 24, 17);
        GuiDraw.drawTexturedModalRect(102, 0, 111, 30, 26, 26);
    }

    @Override
    public void drawExtras(int recipe) {
        drawProgressBar(76, 5, 176, 14, 24, 16, 48, 0);
    }
}
