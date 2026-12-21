package com.futureold.compat.nei;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import org.lwjgl.opengl.GL11;

import com.futureold.content.Refs;
import com.futureold.item.ArmorTrims;
import com.futureold.recipe.Smithing;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;

/** NEI smithing recipes; each trim pattern is one group, not hundreds of cards. */
public class SmithingHandler extends TemplateRecipeHandler {

    static final String ID = "futureold.smithing";
    static final int HEIGHT = 22;
    private static final String TEXTURE = "futureold:textures/gui/container/smithing.png";
    /** Where the piece of the screen (5, 45)-(117, 67) is drawn: its slots and arrow. */
    private static final int X = 27;

    /** pattern -> template, material -> its item, the trimmable armors (read once). */
    private static Map<String, ItemStack> templates, materials;
    private static List<ItemStack> armors;

    public final class Recipe extends CachedRecipe {

        final List<PositionedStack> ingredients;
        final PositionedStack result;
        /** The trim's pattern, or null. */
        final String pattern;

        Recipe(List<ItemStack> template, List<ItemStack> base, List<ItemStack> addition, ItemStack result,
            String pattern) {
            this.ingredients = Arrays.asList(
                new PositionedStack(template, X + 3, 3),
                new PositionedStack(base, X + 21, 3),
                new PositionedStack(addition, X + 39, 3));
            this.result = new PositionedStack(result, X + 93, 3);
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

    /** An item or an ore dictionary name as copied stacks (NEI changes the stacks it shows). */
    private static List<ItemStack> stacks(Object ingredient) {
        List<ItemStack> out = new ArrayList<>();
        if (ingredient instanceof String) {
            for (ItemStack s : OreDictionary.getOres((String) ingredient)) {
                out.add(s.copy());
            }
        } else {
            out.add(((ItemStack) ingredient).copy());
        }
        return out;
    }

    private static synchronized void loadTrims() {
        if (armors != null) {
            return;
        }
        ArmorTrims.Data d = ArmorTrims.data();
        templates = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : d.patterns.entrySet()) {
            ItemStack s = Refs.stack(e.getValue(), 1);
            if (s != null) {
                templates.put(e.getKey(), s);
            }
        }
        materials = new LinkedHashMap<>();
        for (Map.Entry<String, ArmorTrims.Material> e : d.materials.entrySet()) {
            ItemStack s = Refs.stack(e.getValue().item, 1);
            if (s != null) {
                materials.put(e.getKey(), s);
            }
        }
        List<ItemStack> list = new ArrayList<>();
        for (String r : d.trimmable) {
            ItemStack s = Refs.stack(r, 1);
            if (s != null) {
                if (s.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    s.setItemDamage(0);
                }
                list.add(s);
            }
        }
        armors = list;
    }

    /** A recipe of the ingredients (items or ore names), or null when an ore name has no items. */
    private Recipe recipe(Object template, Object base, Object addition, ItemStack result, String pattern) {
        List<ItemStack> t = stacks(template), b = stacks(base), a = stacks(addition);
        return t.isEmpty() || b.isEmpty() || a.isEmpty() ? null : new Recipe(t, b, a, result.copy(), pattern);
    }

    private void add(Recipe r) {
        if (r != null) {
            this.arecipes.add(r);
        }
    }

    /** Smithing.matches: the same item, any damage for one that wears. */
    private static boolean matches(PositionedStack slot, ItemStack stack) {
        for (ItemStack s : slot.items) {
            if (NEIServerUtils.areStacksSameTypeCrafting(s, stack)
                || s.getItem() == stack.getItem() && stack.isItemStackDamageable()) {
                return true;
            }
        }
        return false;
    }

    /** The trims of the pattern and the material (null: any) on the base (null: every trimmable armor). */
    private void addTrims(String pattern, String material, ItemStack base) {
        loadTrims();
        List<ItemStack> bases = armors;
        if (base != null) {
            ItemStack b = base.copy();
            b.stackSize = 1;
            bases = java.util.Collections.singletonList(b);
        }
        for (Map.Entry<String, ItemStack> p : templates.entrySet()) {
            if (pattern != null && !pattern.equals(p.getKey())) {
                continue;
            }
            for (Map.Entry<String, ItemStack> m : materials.entrySet()) {
                if (material != null && !material.equals(m.getKey())) {
                    continue;
                }
                for (ItemStack b : bases) {
                    String[] had = ArmorTrims.trim(b);
                    if (had == null || !had[0].equals(p.getKey()) || !had[1].equals(m.getKey())) {
                        add(recipe(p.getValue(), b, m.getValue(), ArmorTrims.withTrim(b, p.getKey(), m.getKey()), p.getKey()));
                    }
                }
            }
        }
    }

    @Override
    public String getRecipeName() {
        ItemStack s = Refs.stack("futureold:cube_28:5", 1);
        return s != null ? s.getDisplayName() : ID;
    }

    @Override
    public String getOverlayIdentifier() {
        return ID;
    }

    @Override
    public String getGuiTexture() {
        return TEXTURE;
    }

    @Override
    public Object getRecipeGroupId(int recipe) {
        CachedRecipe r = this.arecipes.get(recipe);
        return r instanceof Recipe && ((Recipe) r).pattern != null ? "futureold:trim:" + ((Recipe) r).pattern : null;
    }

    @Override
    public void loadTransferRects() {
        this.transferRects.add(new RecipeTransferRect(new Rectangle(X + 58, 2, 28, 18), ID));
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(ID)) {
            for (Smithing.Recipe r : Smithing.all()) {
                add(recipe(r.template, r.base, r.addition, r.result, null));
            }
            addTrims(null, null, null);
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (Smithing.Recipe r : Smithing.all()) {
            if (NEIServerUtils.areStacksSameType(r.result, result)) {
                add(recipe(r.template, r.base, r.addition, r.result, null));
            }
        }
        String[] trim = ArmorTrims.trim(result);
        if (trim != null && ArmorTrims.isTrimmable(result)) {
            loadTrims();
            ItemStack base = result.copy();
            base.stackSize = 1;
            NBTTagCompound tag = base.getTagCompound();
            tag.removeTag("Trim");
            if (tag.hasNoTags()) {
                base.setTagCompound(null);
            }
            ItemStack template = templates.get(trim[0]), material = materials.get(trim[1]);
            if (template != null && material != null) {
                add(recipe(template, base, material, ArmorTrims.withTrim(base, trim[0], trim[1]), trim[0]));
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (Smithing.Recipe r : Smithing.all()) {
            Recipe recipe = recipe(r.template, r.base, r.addition, r.result, null);
            if (recipe == null) {
                continue;
            }
            for (PositionedStack slot : recipe.ingredients) {
                if (matches(slot, ingredient)) {
                    recipe.setIngredientPermutation(java.util.Collections.singletonList(slot), ingredient);
                    this.arecipes.add(recipe);
                    break;
                }
            }
        }
        String pattern = ArmorTrims.patternOf(ingredient);
        if (pattern != null) {
            addTrims(pattern, null, null);
        }
        String material = ArmorTrims.materialOf(ingredient);
        if (material != null) {
            addTrims(null, material, null);
        }
        if (ArmorTrims.isTrimmable(ingredient)) {
            addTrims(null, null, ingredient);
        }
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1, 1, 1, 1);
        GuiDraw.changeTexture(TEXTURE);
        GuiDraw.drawTexturedModalRect(X, 0, 5, 45, 112, 22);
    }
}
