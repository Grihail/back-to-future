package com.futureold.compat.nei;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.item.ItemSuspiciousStew;
import com.futureold.trade.Enchantments26;
import com.futureold.trade.Trades;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.TemplateRecipeHandler;

/** NEI trading tab: villager and wandering trader trades with costs, results and who makes them. */
public class TradingHandler extends TemplateRecipeHandler {

    static final String ID = "futureold.trading";
    static final int HEIGHT = 38;

    public final class Recipe extends CachedRecipe {

        final List<PositionedStack> ingredients = new ArrayList<>();
        final PositionedStack result;
        final String set;
        final String title;
        final List<String> tips;

        Recipe(String set, String title, Trades.Trade t) {
            this.set = set;
            this.title = title;
            this.tips = new ArrayList<>();
            ItemStack a = cost(t.wants);
            if (a != null) {
                this.ingredients.add(new PositionedStack(a, 21, 14));
            }
            ItemStack b = t.additional_wants == null ? null : cost(t.additional_wants);
            if (b != null) {
                this.ingredients.add(new PositionedStack(b, 47, 14));
            }
            this.result = new PositionedStack(results(t), 117, 14);
            this.tips.add(StatCollector.translateToLocalFormatted("futureold.nei.trade.uses", range(t.max_uses)));
            if (!set.startsWith("wandering_trader")) {
                this.tips.add(StatCollector.translateToLocalFormatted("futureold.nei.trade.xp", range(t.xp)));
            }
            if (t.types != null) {
                List<String> names = new ArrayList<>();
                for (String type : t.types) {
                    names.add(StatCollector.translateToLocal("futureold.villager_type." + type));
                }
                this.tips.add(StatCollector.translateToLocalFormatted("futureold.nei.trade.types", String.join(", ", names)));
            }
        }

        private List<ItemStack> results(Trades.Trade t) {
            List<ItemStack> out = new ArrayList<>();
            ItemStack base = Refs.stack(t.gives.item, Math.max(1, Trades.getInt(t.gives.count, new java.util.Random(0), 1)));
            if (base == null) {
                return out;
            }
            for (JsonObject m : t.modifiers) {
                String type = m.get("type")
                    .getAsString();
                switch (type) {
                    case "enchant_with_levels":
                        this.tips.add(EnumChatFormatting.YELLOW + StatCollector
                            .translateToLocalFormatted("futureold.nei.trade.enchanted", range(m.get("levels"))));
                        break;
                    case "enchant_randomly":
                        this.tips.add(EnumChatFormatting.YELLOW
                            + StatCollector.translateToLocal("futureold.nei.trade.enchant_random"));
                        for (String n : stringList(m)) {
                            Enchantment e = Enchantments26.byName(n);
                            if (e != null) {
                                ItemStack s = new ItemStack(Items.enchanted_book);
                                Items.enchanted_book.addEnchantment(s, new EnchantmentData(e, e.getMaxLevel()));
                                out.add(s);
                            }
                        }
                        break;
                    case "set_random_dyes":
                        this.tips.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal("futureold.nei.trade.dyed"));
                        break;
                    case "exploration_map":
                        this.tips.add(
                            EnumChatFormatting.YELLOW + StatCollector.translateToLocal("futureold.nei.trade.explorer_map"));
                        break;
                    case "set_stew_effect":
                        for (JsonElement e : m.getAsJsonArray("effects")) {
                            ItemStack s = base.copy();
                            Spec.StewEffect effect = new Spec.StewEffect();
                            effect.id = e.getAsJsonObject()
                                .get("id")
                                .getAsString();
                            boolean instant = e.getAsJsonObject()
                                .has("instant")
                                && e.getAsJsonObject()
                                    .get("instant")
                                    .getAsBoolean();
                            effect.duration = Trades.getInt(e.getAsJsonObject()
                                .get("duration"), new java.util.Random(0), 0) * (instant ? 1 : 20);
                            ItemSuspiciousStew.setEffects(s, Collections.singletonList(effect));
                            out.add(s);
                        }
                        break;
                    case "set_random_potion":
                        // the potions by name (item/ModPotions: 1.7.10's damage, or the mod's)
                        for (JsonElement d : m.getAsJsonArray("potions")) {
                            ItemStack s = com.futureold.item.ModPotions.withPotion(base.copy(), d.getAsString());
                            if (s != null) {
                                out.add(s);
                            }
                        }
                        break;
                    default:
                        break;
                }
            }
            if (out.isEmpty()) {
                out.add(base);
            }
            return out;
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return getCycledIngredients(TradingHandler.this.cycleticks / 20, this.ingredients);
        }

        @Override
        public PositionedStack getResult() {
            this.result.setPermutationToRender(TradingHandler.this.cycleticks / 20 % this.result.items.length);
            return this.result;
        }
    }

    private static List<String> stringList(JsonObject m) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : m.getAsJsonArray("options")) {
            out.add(e.getAsString());
        }
        return out;
    }

    /** A provider's value, or its range ("min-max" of a uniform). */
    private static String range(JsonElement p) {
        if (p == null || p.isJsonNull()) {
            return "1";
        }
        if (p.isJsonPrimitive()) {
            return p.getAsString();
        }
        JsonObject o = p.getAsJsonObject();
        if (o.get("type")
            .getAsString()
            .endsWith("uniform")) {
            return range(o.get("min")) + "-" + range(o.get("max"));
        }
        return "?";
    }

    /** A cost's item at its count (at least 1: an enchanted book's price is all its additional cost). */
    private static ItemStack cost(Trades.Cost c) {
        return Refs.stack(c.item, Math.max(1, Trades.getInt(c.count, new java.util.Random(0), 1)));
    }

    /** The title of a trade set: the profession and its level's name, or the wandering trader. */
    private static String title(String set) {
        if (set.startsWith("wandering_trader")) {
            return StatCollector.translateToLocal("entity.futureold.wandering_trader.name");
        }
        int slash = set.indexOf('/');
        String profession = set.substring(0, slash);
        String level = set.substring(set.lastIndexOf('_') + 1);
        return StatCollector.translateToLocalFormatted(
            "futureold.merchant.title",
            StatCollector.translateToLocal("futureold.villager." + profession),
            StatCollector.translateToLocal("futureold.merchant.level." + level));
    }

    private void all(java.util.function.Predicate<Recipe> keep) {
        List<String> keys = new ArrayList<>(Trades.data().sets.keySet());
        Collections.sort(keys);
        for (String key : keys) {
            String t = title(key);
            for (Trades.Trade trade : Trades.data().sets.get(key).trades) {
                Recipe r = new Recipe(key, t, trade);
                if (r.result.items.length > 0 && keep.test(r)) {
                    this.arecipes.add(r);
                }
            }
        }
    }

    @Override
    public Object getRecipeGroupId(int recipe) {
        CachedRecipe r = this.arecipes.get(recipe);
        return r instanceof Recipe ? "futureold:trade:" + ((Recipe) r).set : null;
    }

    @Override
    public String getRecipeName() {
        return StatCollector.translateToLocal("futureold.nei.trading");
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
        this.transferRects.add(new RecipeTransferRect(new Rectangle(82, 14, 24, 17), ID));
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals(ID)) {
            all(r -> true);
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        all(r -> {
            for (ItemStack s : r.result.items) {
                if (NEIServerUtils.areStacksSameTypeCrafting(s, result)) {
                    return true;
                }
            }
            return false;
        });
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        all(r -> {
            for (PositionedStack p : r.ingredients) {
                if (NEIServerUtils.areStacksSameTypeCrafting(p.item, ingredient)) {
                    return true;
                }
            }
            return false;
        });
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1, 1, 1, 1);
        GuiDraw.changeTexture(getGuiTexture());
        GuiDraw.drawTexturedModalRect(20, 13, 55, 16, 18, 18);
        CachedRecipe r = this.arecipes.get(recipe);
        if (r instanceof Recipe && ((Recipe) r).ingredients.size() > 1) {
            GuiDraw.drawTexturedModalRect(46, 13, 55, 16, 18, 18);
        }
        GuiDraw.drawTexturedModalRect(82, 14, 79, 34, 24, 17);
        GuiDraw.drawTexturedModalRect(112, 9, 111, 30, 26, 26);
    }

    @Override
    public void drawExtras(int recipe) {
        CachedRecipe r = this.arecipes.get(recipe);
        if (r instanceof Recipe) {
            String t = ((Recipe) r).title;
            GuiDraw.drawStringC(t, 83, 1, 0x404040, false);
        }
    }

    /** The trade's uses, experience and villager types under its result's name. */
    @Override
    public List<String> handleItemTooltip(GuiRecipe<?> gui, ItemStack stack, List<String> currenttip, int recipe) {
        currenttip = super.handleItemTooltip(gui, stack, currenttip, recipe);
        if (stack == null || recipe >= this.arecipes.size()) {
            return currenttip;
        }
        CachedRecipe c = this.arecipes.get(recipe);
        if (c instanceof Recipe && ((Recipe) c).result.contains(stack)) {
            currenttip.addAll(((Recipe) c).tips);
        }
        return currenttip;
    }
}
