package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.RecipesArmorDyes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.oredict.RecipeSorter;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.google.gson.Gson;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Armor trims from the smithing table and armor dyeing as in 26.3. */
public final class ArmorTrims {

    public static final class Data {

        /** Pattern -> its template's reference. */
        public Map<String, String> patterns = Collections.emptyMap();
        public Map<String, Material> materials = Collections.emptyMap();
        /** 26.3's equipment asset -> trim material -> the palette on it. */
        public Map<String, Map<String, String>> overrides = Collections.emptyMap();
        public List<String> trimmable = Collections.emptyList();
        public List<String> dyeable = Collections.emptyList();
    }

    public static final class Material {

        public String item;
        public String color;
        public String palette;
    }

    /** DyeColor.textureDiffuseColor by 26.3's names (dyeing's colors). */
    private static final String[] DYE_NAMES = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };
    private static final int[] DYE_TEXTURE = { 16383998, 16351261, 13061821, 3847130, 16701501, 8439583, 15961002,
        4673362, 10329495, 1481884, 8991416, 3949738, 8606770, 6192150, 11546150, 1908001 };

    private static Data data;

    private ArmorTrims() {}

    public static Data data() {
        if (data == null) {
            try (InputStream in = ArmorTrims.class.getResourceAsStream("/assets/futureold/trims.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("trims.json", e);
                data = new Data();
            }
        }
        return data;
    }

    // ------------------------------------------------------------------ what is what

    private static boolean sameItem(String ref, ItemStack stack) {
        ItemStack s = Refs.stack(ref, 1);
        return s != null && stack != null && s.getItem() == stack.getItem();
    }

    /** #trimmable_armor (armor wears: any damage). */
    public static boolean isTrimmable(ItemStack stack) {
        for (String r : data().trimmable) {
            if (sameItem(r, stack)) {
                return true;
            }
        }
        return false;
    }

    /** The pattern a template gives, or null. */
    public static String patternOf(ItemStack template) {
        for (Map.Entry<String, String> e : data().patterns.entrySet()) {
            if (Refs.matchesAny(Collections.singletonList(e.getValue()), template)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** The trim material an item is (PROVIDES_TRIM_MATERIAL), or null. */
    public static String materialOf(ItemStack stack) {
        for (Map.Entry<String, Material> e : data().materials.entrySet()) {
            if (Refs.matchesAny(Collections.singletonList(e.getValue().item), stack)) {
                return e.getKey();
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ the trim on an item

    /** The trim of an item: pattern and material, or null. */
    public static String[] trim(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()
            || !stack.getTagCompound()
                .hasKey("Trim")) {
            return null;
        }
        NBTTagCompound t = stack.getTagCompound()
            .getCompoundTag("Trim");
        String p = t.getString("pattern"), m = t.getString("material");
        return data().patterns.containsKey(p) && data().materials.containsKey(m) ? new String[] { p, m } : null;
    }

    static void setTrim(ItemStack stack, String pattern, String material) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound t = new NBTTagCompound();
        t.setString("pattern", pattern);
        t.setString("material", material);
        stack.getTagCompound()
            .setTag("Trim", t);
    }

    /** A copy of one armor (one item) with a trim of the data's pattern and material. */
    public static ItemStack withTrim(ItemStack base, String pattern, String material) {
        ItemStack out = base.copy();
        out.stackSize = 1;
        setTrim(out, pattern, material);
        return out;
    }

    /** SmithingTrimRecipe.applyTrim: the armor with the trim, or null (no material, or the same trim). */
    public static ItemStack applyTrim(ItemStack template, ItemStack base, ItemStack addition) {
        String pattern = patternOf(template);
        String material = materialOf(addition);
        if (pattern == null || material == null || !isTrimmable(base)) {
            return null;
        }
        String[] had = trim(base);
        if (had != null && had[0].equals(pattern) && had[1].equals(material)) {
            return null;
        }
        return withTrim(base, pattern, material);
    }

    /** 26.3's equipment asset of an armor (whose trim_overrides darken its own material's trim). */
    private static String asset(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemArmor)) {
            return null;
        }
        ItemArmor.ArmorMaterial m = ((ItemArmor) stack.getItem()).getArmorMaterial();
        if (m == ItemModArmor.COPPER) {
            return "copper";
        }
        if (m == ItemModArmor.NETHERITE) {
            return "netherite";
        }
        switch (m) {
            case IRON:
                return "iron";
            case GOLD:
                return "gold";
            case DIAMOND:
                return "diamond";
            case CHAIN:
                return "chainmail";
            case CLOTH:
                return "leather";
            default:
                return ((ItemArmor) stack.getItem()).getArmorMaterial() == ItemModArmor.TURTLE ? "turtle_scute" : null;
        }
    }

    /** The palette of an item's trim: the material's, or the darker one on armor of the same material. */
    public static String palette(ItemStack stack) {
        String[] t = trim(stack);
        if (t == null) {
            return null;
        }
        Map<String, String> over = data().overrides.get(asset(stack));
        if (over != null && over.containsKey(t[1])) {
            return over.get(t[1]);
        }
        return data().materials.get(t[1]).palette;
    }

    /** The trim's texture on the body: humanoid, or humanoid_leggings for the leggings (armor pass 2). */
    public static ResourceLocation texture(ItemStack stack, int pass) {
        String palette = palette(stack);
        if (palette == null) {
            return null;
        }
        return new ResourceLocation(
            FutureOld.MOD_ID,
            "textures/trims/entity/" + (pass == 2 ? "humanoid_leggings" : "humanoid")
                + "/"
                + trim(stack)[0]
                + "_"
                + palette
                + ".png");
    }

    /** ArmorTrim.addToTooltip, after the name. */
    public static final class Tooltip {

        @SubscribeEvent
        public void onTooltip(ItemTooltipEvent event) {
            String[] t = trim(event.itemStack);
            if (t == null || event.toolTip.isEmpty()) {
                return;
            }
            EnumChatFormatting color = nearest(data().materials.get(t[1]).color);
            List<String> lines = new ArrayList<>();
            lines.add(EnumChatFormatting.GRAY + text("smithing_template.upgrade"));
            lines.add(" " + color + text("trim_pattern." + t[0]));
            lines.add(" " + color + text("trim_material." + t[1]));
            event.toolTip.addAll(1, lines);
        }
    }

    private static String text(String key) {
        return StatCollector.translateToLocal(FutureOld.MOD_ID + "." + key);
    }

    /** The nearest of the 16 chat colors to the material's color. */
    private static EnumChatFormatting nearest(String hex) {
        int c = Integer.parseInt(hex.substring(1), 16);
        int[][] palette = { { 0, 0x000000 }, { 1, 0x0000AA }, { 2, 0x00AA00 }, { 3, 0x00AAAA }, { 4, 0xAA0000 },
            { 5, 0xAA00AA }, { 6, 0xFFAA00 }, { 7, 0xAAAAAA }, { 8, 0x555555 }, { 9, 0x5555FF }, { 10, 0x55FF55 },
            { 11, 0x55FFFF }, { 12, 0xFF5555 }, { 13, 0xFF55FF }, { 14, 0xFFFF55 }, { 15, 0xFFFFFF } };
        EnumChatFormatting[] byIndex = { EnumChatFormatting.BLACK, EnumChatFormatting.DARK_BLUE,
            EnumChatFormatting.DARK_GREEN, EnumChatFormatting.DARK_AQUA, EnumChatFormatting.DARK_RED,
            EnumChatFormatting.DARK_PURPLE, EnumChatFormatting.GOLD, EnumChatFormatting.GRAY,
            EnumChatFormatting.DARK_GRAY, EnumChatFormatting.BLUE, EnumChatFormatting.GREEN, EnumChatFormatting.AQUA,
            EnumChatFormatting.RED, EnumChatFormatting.LIGHT_PURPLE, EnumChatFormatting.YELLOW,
            EnumChatFormatting.WHITE };
        int best = 7;
        long bestD = Long.MAX_VALUE;
        for (int[] p : palette) {
            long dr = (c >> 16 & 255) - (p[1] >> 16 & 255), dg = (c >> 8 & 255) - (p[1] >> 8 & 255),
                db = (c & 255) - (p[1] & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestD) {
                bestD = d;
                best = p[0];
            }
        }
        return byIndex[best];
    }

    // ------------------------------------------------------------------ dyeing

    /** A dyeable item (the targets of 26.3's crafting_dye recipes). */
    public static boolean isDyeable(ItemStack stack) {
        for (String r : data().dyeable) {
            if (sameItem(r, stack)) {
                return true;
            }
        }
        return false;
    }

    /** DyeColor.textureDiffuseColor of a #dyes item, or -1. */
    static int dyeTexture(ItemStack stack) {
        if (stack == null) {
            return -1;
        }
        for (Map.Entry<String, String> e : Fireworks.data().dyes.entrySet()) {
            if (Refs.matchesAny(Collections.singletonList(e.getKey()), stack)) {
                for (int i = 0; i < DYE_NAMES.length; i++) {
                    if (DYE_NAMES[i].equals(e.getValue())) {
                        return DYE_TEXTURE[i];
                    }
                }
            }
        }
        return -1;
    }

    /** The dyed color (display.color), or -1 if none. */
    public static int color(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return -1;
        }
        NBTTagCompound display = stack.getTagCompound()
            .getCompoundTag("display");
        return display.hasKey("color", 3) ? display.getInteger("color") : -1;
    }

    static void setColor(ItemStack stack, int color) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey("display", 10)) {
            tag.setTag("display", new NBTTagCompound());
        }
        tag.getCompoundTag("display")
            .setInteger("color", color);
    }

    /** Dyes a dyeable item with these colors; other items stay unchanged. */
    public static ItemStack applyDyes(ItemStack stack, List<Integer> dyeColors) {
        if (!isDyeable(stack)) {
            return stack;
        }
        List<Integer> colors = new ArrayList<>();
        for (int d : dyeColors) {
            colors.add(DYE_TEXTURE[d]);
        }
        ItemStack out = stack.copy();
        out.stackSize = 1;
        setColor(out, applyDyes(color(stack), colors));
        return out;
    }

    /** DyedItemColor.applyDyes. */
    static int applyDyes(int current, List<Integer> dyes) {
        int r = 0, g = 0, b = 0, intensity = 0, count = 0;
        List<Integer> all = new ArrayList<>(dyes);
        if (current >= 0) {
            all.add(0, current);
        }
        for (int c : all) {
            int cr = c >> 16 & 255, cg = c >> 8 & 255, cb = c & 255;
            intensity += Math.max(cr, Math.max(cg, cb));
            r += cr;
            g += cg;
            b += cb;
            count++;
        }
        r /= count;
        g /= count;
        b /= count;
        float average = (float) intensity / count;
        float result = Math.max(r, Math.max(g, b));
        r = (int) (r * average / result);
        g = (int) (g * average / result);
        b = (int) (b * average / result);
        return r << 16 | g << 8 | b;
    }

    /** DyeRecipe (crafting_dye): one dyeable item and dyes. */
    public static final class Dye implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting grid, World world) {
            return getCraftingResult(grid) != null;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting grid) {
            ItemStack target = null;
            List<Integer> dyes = new ArrayList<>();
            int n = 0;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (s == null) {
                    continue;
                }
                n++;
                if (isDyeable(s)) {
                    if (target != null) {
                        return null;
                    }
                    target = s;
                } else {
                    int c = dyeTexture(s);
                    if (c < 0) {
                        return null;
                    }
                    dyes.add(c);
                }
            }
            if (n < 2 || target == null || dyes.isEmpty()) {
                return null;
            }
            ItemStack out = target.copy();
            out.stackSize = 1;
            setColor(out, applyDyes(color(target), dyes));
            return out;
        }

        @Override
        public int getRecipeSize() {
            return 10;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return null;
        }
    }

    /** Call in init: 26.3's dyeing in place of RecipesArmorDyes; the trims' tooltip. */
    @SuppressWarnings("unchecked")
    public static void register() {
        for (Iterator<IRecipe> it = CraftingManager.getInstance()
            .getRecipeList()
            .iterator(); it.hasNext();) {
            if (it.next() instanceof RecipesArmorDyes) {
                it.remove();
            }
        }
        RecipeSorter
            .register(FutureOld.MOD_ID + ":dye", Dye.class, RecipeSorter.Category.SHAPELESS, "after:minecraft:shapeless");
        CraftingManager.getInstance()
            .getRecipeList()
            .add(new Dye());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Tooltip());
    }

    /** A dyeable item of the mod (its armor's color, as ItemArmor.getColor). */
    public static int colorOrDefault(ItemStack stack, int undyed) {
        int c = color(stack);
        return c < 0 ? undyed : c;
    }

    /** For other classes: whether an item is one of 1.7.10's armor items. */
    static boolean isArmor(Item item) {
        return item instanceof ItemArmor;
    }
}
