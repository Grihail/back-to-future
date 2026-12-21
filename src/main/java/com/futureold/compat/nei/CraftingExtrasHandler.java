package com.futureold.compat.nei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.block.Archaeology;
import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockDecoratedPot;
import com.futureold.content.Refs;
import com.futureold.item.ArmorTrims;
import com.futureold.item.Fireworks;
import com.futureold.item.ItemLingeringPotion;
import com.futureold.item.ItemShield;
import com.futureold.item.ItemTippedArrow;
import com.futureold.item.ModItems;
import com.futureold.recipe.DecoratedPotRecipe;
import com.futureold.recipe.ShieldDecorationRecipe;
import com.futureold.recipe.TippedArrowRecipe;
import com.futureold.recipe.TransmuteRecipe;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.recipe.ShapedRecipeHandler;

/** NEI handler for the mod's own crafting recipe classes: tipped arrows, dyeing, pots, shields and more. */
public class CraftingExtrasHandler extends ShapedRecipeHandler {

    private final Map<CachedRecipe, Object> groups = new IdentityHashMap<>();

    @Override
    public String getRecipeName() {
        ItemStack table = new ItemStack(net.minecraft.init.Blocks.crafting_table);
        return table.getDisplayName();
    }

    @Override
    public Object getRecipeGroupId(int recipe) {
        return this.groups.get(this.arecipes.get(recipe));
    }

    // ------------------------------------------------------------------ the grid

    private static final Container NO_CONTAINER = new Container() {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }
    };

    /** The crafting table's recipes of a class. */
    private static <T extends IRecipe> List<T> recipes(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Object o : CraftingManager.getInstance()
            .getRecipeList()) {
            if (type.isInstance(o)) {
                out.add(type.cast(o));
            }
        }
        return out;
    }

    /** Adds a grid's recipe if the crafting recipe accepts it. */
    private boolean add(IRecipe recipe, ItemStack[] grid, Object[] shown, Object group, ItemStack ingredient) {
        InventoryCrafting inv = new InventoryCrafting(NO_CONTAINER, 3, 3);
        for (int i = 0; i < grid.length; i++) {
            inv.setInventorySlotContents(i, grid[i] == null ? null : grid[i].copy());
        }
        ItemStack out;
        try {
            out = recipe.matches(inv, null) ? recipe.getCraftingResult(inv) : null;
        } catch (RuntimeException e) {
            out = null;
        }
        if (out == null) {
            return false;
        }
        Object[] items = new Object[9];
        for (int i = 0; i < grid.length; i++) {
            items[i] = shown != null && shown[i] != null ? copies(shown[i]) : grid[i] == null ? null : grid[i].copy();
        }
        CachedShapedRecipe r = new CachedShapedRecipe(3, 3, items, out);
        r.computeVisuals();
        if (ingredient != null) {
            r.setIngredientPermutation(r.ingredients, ingredient);
        }
        this.arecipes.add(r);
        if (group != null) {
            this.groups.put(r, group);
        }
        return true;
    }

    /** Copies of an ore name's items or an item (NEI changes the stacks it shows). */
    private static Object copies(Object o) {
        if (o instanceof ItemStack) {
            return ((ItemStack) o).copy();
        }
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : OreDictionary.getOres((String) o)) {
            out.add(s.copy());
        }
        return out;
    }

    private static ItemStack first(Object o) {
        if (o instanceof ItemStack) {
            return (ItemStack) o;
        }
        List<ItemStack> l = OreDictionary.getOres((String) o);
        return l.isEmpty() ? null : l.get(0);
    }

    private static boolean test(Object ingredient, ItemStack stack) {
        if (ingredient instanceof ItemStack) {
            return OreDictionary.itemMatches((ItemStack) ingredient, stack, false);
        }
        for (ItemStack s : OreDictionary.getOres((String) ingredient)) {
            if (OreDictionary.itemMatches(s, stack, false)) {
                return true;
            }
        }
        return false;
    }

    /** A grid of nine from its first slots. */
    private static ItemStack[] grid(ItemStack... slots) {
        ItemStack[] g = new ItemStack[9];
        System.arraycopy(slots, 0, g, 0, Math.min(9, slots.length));
        return g;
    }

    private static ItemStack stack(String ref) {
        return Refs.stack(ref, 1);
    }

    // ------------------------------------------------------------------ the recipes

    /** Tipped arrows: eight arrows around a lingering potion (null: every potion). */
    private void tipped(ItemStack potion, ItemStack ingredient) {
        List<TippedArrowRecipe> rs = recipes(TippedArrowRecipe.class);
        ItemStack any = ModItems.stack("lingering_potion", 1);
        if (rs.isEmpty() || any == null) {
            return;
        }
        List<ItemStack> potions = new ArrayList<>();
        if (potion != null) {
            potions.add(potion);
        } else {
            lingeringPotions(any.getItem(), potions);
        }
        ItemStack arrow = new ItemStack(Items.arrow);
        for (ItemStack p : potions) {
            ItemStack[] g = new ItemStack[9];
            for (int i = 0; i < 9; i++) {
                g[i] = i == 4 ? p : arrow;
            }
            add(rs.get(0), g, null, "futureold:tipped_arrow", ingredient);
        }
    }

    @SuppressWarnings("unchecked")
    private static void lingeringPotions(Item item, List<ItemStack> out) {
        item.getSubItems(item, null, out);
    }

    /** Transmuting: the item and the material (both null: all; else those taking the given stack). */
    private void transmute(ItemStack result, ItemStack ingredient) {
        for (TransmuteRecipe r : recipes(TransmuteRecipe.class)) {
            if (result != null && !NEIServerUtils.areStacksSameType(r.getRecipeOutput(), result)) {
                continue;
            }
            if (ingredient != null && !test(r.input(), ingredient) && !test(r.material(), ingredient)) {
                continue;
            }
            ItemStack mat = first(r.material());
            if (mat == null) {
                continue;
            }
            // the first input the recipe changes (the result itself would change nothing)
            List<ItemStack> inputs = r.input() instanceof String ? OreDictionary.getOres((String) r.input())
                : Collections.singletonList((ItemStack) r.input());
            for (ItemStack in : inputs) {
                if (add(r, grid(in, mat), new Object[] { r.input(), r.material() }, null, ingredient)) {
                    break;
                }
            }
        }
    }

    /** Decorated pots: the given sides (back, left, right, front), or bricks with each sherd in front. */
    private void pots(ItemStack[] sides, ItemStack ingredient) {
        List<DecoratedPotRecipe> rs = recipes(DecoratedPotRecipe.class);
        ItemStack brick = Archaeology.brick();
        if (rs.isEmpty() || brick == null) {
            return;
        }
        List<ItemStack[]> all = new ArrayList<>();
        if (sides != null) {
            all.add(sides);
        } else {
            for (String ref : Archaeology.data().pot_ingredients) {
                ItemStack s = stack(ref);
                if (s != null && (ingredient == null || NEIServerUtils.areStacksSameTypeCrafting(s, ingredient))) {
                    all.add(new ItemStack[] { brick, brick, brick, s });
                }
            }
        }
        for (ItemStack[] s : all) {
            // back (1, 0), left (0, 1), right (2, 1), front (1, 2)
            add(rs.get(0), grid(null, s[0], null, s[1], null, s[2], null, s[3], null), null, "futureold:pot", ingredient);
        }
    }

    private static ItemStack banner(int color) {
        return stack("futureold:" + BannerPatterns.COLOR_NAMES[color] + "_banner:0");
    }

    /** Shield decoration: a plain shield and the banner (null: the plain banners). */
    private void shields(ItemStack banner, ItemStack ingredient) {
        List<ShieldDecorationRecipe> rs = recipes(ShieldDecorationRecipe.class);
        ItemStack shield = ModItems.stack("shield", 1);
        if (rs.isEmpty() || shield == null) {
            return;
        }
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
        for (ItemStack b : banners) {
            add(rs.get(0), grid(shield, b), null, "futureold:shield", ingredient);
        }
    }

    /** Dyeing: the dyeable items (null: all) with each dye (null: all). */
    private void dyes(ItemStack item, ItemStack dye, ItemStack result, ItemStack ingredient) {
        List<ArmorTrims.Dye> rs = recipes(ArmorTrims.Dye.class);
        if (rs.isEmpty()) {
            return;
        }
        List<ItemStack> items = new ArrayList<>();
        if (item != null) {
            ItemStack i = item.copy();
            i.stackSize = 1;
            items.add(i);
        } else {
            for (String ref : ArmorTrims.data().dyeable) {
                ItemStack s = stack(ref);
                if (s != null) {
                    if (s.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                        s.setItemDamage(0);
                    }
                    items.add(s);
                }
            }
        }
        List<ItemStack> dyes = new ArrayList<>();
        if (dye != null) {
            dyes.add(dye);
        } else {
            for (String ref : Fireworks.data().dyes.keySet()) {
                ItemStack s = stack(ref);
                if (s != null) {
                    dyes.add(s);
                }
            }
        }
        for (ItemStack i : items) {
            for (ItemStack d : dyes) {
                if (result == null) {
                    add(rs.get(0), grid(i, d), null, "futureold:dye:" + Item.getIdFromItem(i.getItem()), ingredient);
                } else {
                    // only the dye that gives the result's color
                    InventoryCrafting inv = new InventoryCrafting(NO_CONTAINER, 3, 3);
                    inv.setInventorySlotContents(0, i.copy());
                    inv.setInventorySlotContents(1, d.copy());
                    ItemStack out = rs.get(0)
                        .getCraftingResult(inv);
                    if (out != null && ItemStack.areItemStackTagsEqual(out, result)) {
                        add(rs.get(0), grid(i, d), null, null, null);
                    }
                }
            }
        }
    }

    /** Explorer map cloning: the map (null: each explorer map) and an empty map. */
    private void maps(ItemStack map, ItemStack ingredient) {
        List<com.futureold.recipe.ExplorerMapCloning> rs = recipes(com.futureold.recipe.ExplorerMapCloning.class);
        if (rs.isEmpty()) {
            return;
        }
        List<ItemStack> maps = new ArrayList<>();
        if (map != null) {
            ItemStack m = map.copy();
            m.stackSize = 1;
            maps.add(m);
        } else {
            for (Object o : Item.itemRegistry) {
                if (o instanceof com.futureold.item.ItemExplorerMap) {
                    maps.add(new ItemStack((Item) o));
                }
            }
        }
        for (ItemStack m : maps) {
            add(rs.get(0), grid(m, new ItemStack(Items.map)), null, "futureold:map_cloning", ingredient);
        }
    }

    // ------------------------------------------------------------------ NEI's queries

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals("crafting")) {
            tipped(null, null);
            transmute(null, null);
            pots(null, null);
            shields(null, null);
            dyes(null, null, null, null);
            maps(null, null);
        } else if (outputId.equals("item")) {
            loadCraftingRecipes((ItemStack) results[0]);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        if (result == null) {
            return;
        }
        // a tipped arrow's damage is its potion's (ModItems.is compares the damage, so only the item here)
        if (result.getItem() instanceof ItemTippedArrow) {
            ItemStack potion = ModItems.stack("lingering_potion", 1);
            potion.setItemDamage(result.getItemDamage());
            tipped(potion, null);
        }
        transmute(result, null);
        ItemStack pot = Refs.stack(Archaeology.data().pot, 1);
        if (pot != null && pot.getItem() == result.getItem()) {
            pots(BlockDecoratedPot.sides(result), null);
        }
        if (result.getItem() instanceof ItemShield && ItemShield.baseColor(result) >= 0) {
            ItemStack b = banner(ItemShield.baseColor(result));
            if (b != null) {
                shields(BannerPatterns.with(b, BannerPatterns.of(result)), null);
            }
        }
        if (result.getItem() instanceof com.futureold.item.ItemExplorerMap) {
            maps(result, null);
        }
        if (ArmorTrims.isDyeable(result) && result.hasTagCompound()) {
            ItemStack plain = result.copy();
            plain.setTagCompound(null);
            dyes(plain, null, result, null);
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        if (ingredient == null) {
            return;
        }
        if (ingredient.getItem() == Items.arrow) {
            tipped(null, ingredient);
        } else if (ingredient.getItem() instanceof ItemLingeringPotion) {
            tipped(ingredient, ingredient);
        }
        transmute(null, ingredient);
        if (Archaeology.isPotIngredient(ingredient)) {
            pots(null, ingredient);
        }
        if (ingredient.getItem() instanceof com.futureold.block.BlockBanner.ItemBanner) {
            shields(ingredient, ingredient);
        } else if (ingredient.getItem() instanceof ItemShield && ItemShield.baseColor(ingredient) < 0) {
            shields(null, ingredient);
        }
        if (ingredient.getItem() instanceof com.futureold.item.ItemExplorerMap) {
            maps(ingredient, ingredient);
        } else if (ingredient.getItem() == Items.map) {
            maps(null, ingredient);
        }
        if (ArmorTrims.isDyeable(ingredient)) {
            dyes(ingredient, null, null, ingredient);
        } else if (Refs.matchesAny(new ArrayList<>(Fireworks.data().dyes.keySet()), ingredient)) {
            ItemStack d = ingredient.copy();
            d.stackSize = 1;
            dyes(null, d, null, ingredient);
        }
    }
}
