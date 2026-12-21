package com.futureold.compat.nei;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import org.lwjgl.opengl.GL11;

import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.content.Refs;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;

/** NEI loom recipes: banner + dye (+ pattern item) gives a new layer; one group per pattern. */
public class LoomHandler extends TemplateRecipeHandler {

    static final String ID = "futureold.loom";
    static final int HEIGHT = 26;

    public final class Recipe extends CachedRecipe {

        final List<PositionedStack> ingredients = new ArrayList<>();
        final PositionedStack result;
        final String pattern;

        Recipe(ItemStack banner, int color, ItemStack patternItem, String pattern, ItemStack result) {
            ItemStack b = banner.copy();
            b.stackSize = 1;
            this.ingredients.add(new PositionedStack(b, 21, 5));
            List<ItemStack> dyes = new ArrayList<>();
            for (ItemStack d : OreDictionary.getOres(BannerPatterns.dyeName(color))) {
                dyes.add(d.copy());
            }
            this.ingredients.add(new PositionedStack(dyes, 39, 5));
            if (patternItem != null) {
                this.ingredients.add(new PositionedStack(patternItem.copy(), 57, 5));
            }
            this.result = new PositionedStack(result, 117, 5);
            this.pattern = pattern;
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

    private static ItemStack banner(int color) {
        return Refs.stack("futureold:" + BannerPatterns.COLOR_NAMES[color] + "_banner:0", 1);
    }

    /** The item a pattern needs, or null for the patterns needing none. */
    private static ItemStack itemFor(String pattern) {
        if (BannerPatterns.selectable(null)
            .contains(pattern)) {
            return null;
        }
        for (Map.Entry<String, List<String>> e : BannerPatterns.patternItems()
            .entrySet()) {
            if (e.getValue()
                .contains(pattern)) {
                return Refs.stack(e.getKey(), 1);
            }
        }
        return null;
    }

    /** Every pattern with its item (null: none needed). */
    private static List<Object[]> patterns() {
        List<Object[]> out = new ArrayList<>();
        for (String p : BannerPatterns.selectable(null)) {
            out.add(new Object[] { p, null });
        }
        for (Map.Entry<String, List<String>> e : BannerPatterns.patternItems()
            .entrySet()) {
            ItemStack item = Refs.stack(e.getKey(), 1);
            if (item != null) {
                for (String p : e.getValue()) {
                    out.add(new Object[] { p, item });
                }
            }
        }
        return out;
    }

    /** ContainerLoom.update: the banner with one more layer, or null when it is full. */
    private void add(ItemStack banner, int color, String pattern, ItemStack item) {
        List<BannerPatterns.Layer> layers = new ArrayList<>(BannerPatterns.of(banner));
        if (banner == null || layers.size() >= BannerPatterns.MAX
            || OreDictionary.getOres(BannerPatterns.dyeName(color))
                .isEmpty()) {
            return;
        }
        layers.add(new BannerPatterns.Layer(pattern, color));
        this.arecipes.add(new Recipe(banner, color, item, pattern, BannerPatterns.with(banner, layers)));
    }

    /** The given banner (null: the plain ones), dye color (-1: all) and pattern item (null: all patterns). */
    private void load(ItemStack banner, int color, ItemStack patternItem) {
        List<ItemStack> banners = new ArrayList<>();
        if (banner != null) {
            banners.add(banner);
        } else {
            for (int c = 0; c < 16; c++) {
                ItemStack b = banner(c);
                if (b != null) {
                    banners.add(b);
                }
            }
        }
        List<String> only = patternItem == null ? null : BannerPatterns.patterns(patternItem);
        for (Object[] p : patterns()) {
            if (only != null && (p[1] == null || !only.contains(p[0]))) {
                continue;
            }
            for (ItemStack b : banners) {
                for (int c = 0; c < 16; c++) {
                    if (color < 0 || color == c) {
                        add(b, c, (String) p[0], (ItemStack) p[1]);
                    }
                }
            }
        }
    }

    @Override
    public Object getRecipeGroupId(int recipe) {
        CachedRecipe r = this.arecipes.get(recipe);
        return r instanceof Recipe ? "futureold:loom:" + ((Recipe) r).pattern : null;
    }

    @Override
    public String getRecipeName() {
        ItemStack s = Refs.stack("futureold:loom:0", 1);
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
        this.transferRects.add(new RecipeTransferRect(new Rectangle(82, 5, 24, 17), ID));
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(ID)) {
            load(null, -1, null);
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        if (result == null || !(result.getItem() instanceof BlockBanner.ItemBanner)) {
            return;
        }
        List<BannerPatterns.Layer> layers = BannerPatterns.of(result);
        if (layers.isEmpty()) {
            return;
        }
        BannerPatterns.Layer last = layers.get(layers.size() - 1);
        ItemStack base = BannerPatterns.with(result, layers.subList(0, layers.size() - 1));
        add(base, last.color, last.pattern, itemFor(last.pattern));
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        if (ingredient == null) {
            return;
        }
        if (ingredient.getItem() instanceof BlockBanner.ItemBanner) {
            load(ingredient, -1, null);
        } else if (BannerPatterns.patterns(ingredient) != null) {
            load(null, -1, ingredient);
        } else if (BannerPatterns.dyeColor(ingredient) >= 0) {
            int color = BannerPatterns.dyeColor(ingredient);
            int before = this.arecipes.size();
            load(null, color, null);
            for (int i = before; i < this.arecipes.size(); i++) {
                this.arecipes.get(i)
                    .setIngredientPermutation(this.arecipes.get(i).getIngredients(), ingredient);
            }
        }
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1, 1, 1, 1);
        GuiDraw.changeTexture(getGuiTexture());
        for (int i = 0; i < 3; i++) {
            GuiDraw.drawTexturedModalRect(20 + 18 * i, 4, 55, 16, 18, 18);
        }
        GuiDraw.drawTexturedModalRect(82, 5, 79, 34, 24, 17);
        GuiDraw.drawTexturedModalRect(112, 0, 111, 30, 26, 26);
    }

    @Override
    public void drawExtras(int recipe) {
        drawProgressBar(82, 5, 176, 14, 24, 16, 48, 0);
    }
}
