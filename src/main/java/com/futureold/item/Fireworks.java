package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.RecipeFireworks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.oredict.RecipeSorter;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.entity.EntityModFirework;
import com.google.gson.Gson;

/** Firework recipes, dispenser rockets and creative tab rockets. */
public final class Fireworks {

    /** fireworks.json: 26.3's dyes (reference -> its color) and skulls. */
    public static final class Data {

        public Map<String, String> dyes = Collections.emptyMap();
        public List<String> skulls = Collections.emptyList();
    }

    /** DyeColor.fireworkColor, by 26.3's names. */
    private static final String[] DYE_NAMES = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };
    private static final int[] DYE_COLORS = { 15790320, 15435844, 12801229, 6719955, 14602026, 4312372, 14188952,
        4408131, 11250603, 2651799, 8073150, 2437522, 5320730, 3887386, 11743532, 1973019 };

    /** FireworkExplosion.Shape: small_ball, large_ball, star, creeper, burst (1.7.10's Type). */
    private static final int LARGE_BALL = 1, STAR = 2, CREEPER = 3, BURST = 4;

    private static Data data;

    private Fireworks() {}

    public static Data data() {
        if (data == null) {
            try (InputStream in = Fireworks.class.getResourceAsStream("/assets/futureold/fireworks.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("fireworks.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** The firework color of a dye of #dyes, or -1. */
    static int dyeColor(ItemStack stack) {
        if (stack == null) {
            return -1;
        }
        for (Map.Entry<String, String> e : data().dyes.entrySet()) {
            if (Refs.matchesAny(Collections.singletonList(e.getKey()), stack)) {
                for (int i = 0; i < DYE_NAMES.length; i++) {
                    if (DYE_NAMES[i].equals(e.getValue())) {
                        return DYE_COLORS[i];
                    }
                }
            }
        }
        return -1;
    }

    private static boolean is(ItemStack s, net.minecraft.item.Item item) {
        return s != null && s.getItem() == item;
    }

    /** FireworkStarRecipe's shapes, or -1. */
    private static int shape(ItemStack s) {
        if (is(s, Items.fire_charge)) {
            return LARGE_BALL;
        }
        if (is(s, Items.gold_nugget)) {
            return STAR;
        }
        if (is(s, Items.feather)) {
            return BURST;
        }
        if (s != null && Refs.matchesAny(data().skulls, s)) {
            return CREEPER;
        }
        return -1;
    }

    private static int[] ints(List<Integer> list) {
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    private static int count(InventoryCrafting grid) {
        int n = 0;
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            if (grid.getStackInSlot(i) != null) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ recipes

    /** FireworkRocketRecipe: one paper, 1 to 3 gunpowder (the flight), any firework stars: three rockets. */
    public static final class Rocket implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting grid, World world) {
            if (count(grid) < 2) {
                return false;
            }
            boolean shell = false;
            int fuel = 0;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (s == null) {
                    continue;
                }
                if (is(s, Items.paper)) {
                    if (shell) {
                        return false;
                    }
                    shell = true;
                } else if (is(s, Items.gunpowder)) {
                    if (++fuel > 3) {
                        return false;
                    }
                } else if (!is(s, Items.firework_charge)) {
                    return false;
                }
            }
            return shell && fuel >= 1;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting grid) {
            NBTTagList explosions = new NBTTagList();
            int fuel = 0;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (is(s, Items.gunpowder)) {
                    fuel++;
                } else if (is(s, Items.firework_charge) && s.hasTagCompound()
                    && s.getTagCompound()
                        .hasKey("Explosion")) {
                            explosions.appendTag(
                                s.getTagCompound()
                                    .getCompoundTag("Explosion")
                                    .copy());
                        }
            }
            return rocket(fuel, explosions, 3);
        }

        @Override
        public int getRecipeSize() {
            return 10;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return new ItemStack(Items.fireworks, 3);
        }
    }

    /** A rocket of this flight and these explosions. */
    static ItemStack rocket(int flight, NBTTagList explosions, int count) {
        ItemStack out = new ItemStack(Items.fireworks, count);
        NBTTagCompound fireworks = new NBTTagCompound();
        fireworks.setByte("Flight", (byte) flight);
        if (explosions.tagCount() > 0) {
            fireworks.setTag("Explosions", explosions);
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Fireworks", fireworks);
        out.setTagCompound(tag);
        return out;
    }

    /** Firework star recipe: gunpowder, dyes, and an optional shape, diamond and glowstone. */
    public static final class Star implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting grid, World world) {
            if (count(grid) < 2) {
                return false;
            }
            boolean fuel = false, dye = false, shape = false, trail = false, twinkle = false;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (s == null) {
                    continue;
                }
                if (is(s, Items.glowstone_dust)) {
                    if (twinkle) {
                        return false;
                    }
                    twinkle = true;
                } else if (is(s, Items.diamond)) {
                    if (trail) {
                        return false;
                    }
                    trail = true;
                } else if (is(s, Items.gunpowder)) {
                    if (fuel) {
                        return false;
                    }
                    fuel = true;
                } else if (dyeColor(s) >= 0) {
                    dye = true;
                } else {
                    if (shape(s) < 0 || shape) {
                        return false;
                    }
                    shape = true;
                }
            }
            return fuel && dye;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting grid) {
            int type = 0;
            boolean twinkle = false, trail = false;
            List<Integer> colors = new ArrayList<>();
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (s == null) {
                    continue;
                }
                int sh = shape(s);
                if (sh >= 0) {
                    type = sh;
                } else if (is(s, Items.glowstone_dust)) {
                    twinkle = true;
                } else if (is(s, Items.diamond)) {
                    trail = true;
                } else if (dyeColor(s) >= 0) {
                    colors.add(dyeColor(s));
                }
            }
            NBTTagCompound explosion = new NBTTagCompound();
            explosion.setByte("Type", (byte) type);
            explosion.setIntArray("Colors", ints(colors));
            if (trail) {
                explosion.setBoolean("Trail", true);
            }
            if (twinkle) {
                explosion.setBoolean("Flicker", true);
            }
            ItemStack out = new ItemStack(Items.firework_charge);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("Explosion", explosion);
            out.setTagCompound(tag);
            return out;
        }

        @Override
        public int getRecipeSize() {
            return 10;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return new ItemStack(Items.firework_charge);
        }
    }

    /** FireworkStarFadeRecipe: a firework star and dyes: the star fading to their colors. */
    public static final class Fade implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting grid, World world) {
            if (count(grid) < 2) {
                return false;
            }
            boolean dye = false, target = false;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (s == null) {
                    continue;
                }
                if (dyeColor(s) >= 0) {
                    dye = true;
                } else {
                    if (!is(s, Items.firework_charge) || target) {
                        return false;
                    }
                    target = true;
                }
            }
            return target && dye;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting grid) {
            List<Integer> colors = new ArrayList<>();
            ItemStack target = null;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack s = grid.getStackInSlot(i);
                if (dyeColor(s) >= 0) {
                    colors.add(dyeColor(s));
                } else if (is(s, Items.firework_charge)) {
                    target = s;
                }
            }
            if (target == null || colors.isEmpty()) {
                return null;
            }
            ItemStack out = target.copy();
            out.stackSize = 1;
            NBTTagCompound tag = out.hasTagCompound() ? out.getTagCompound() : new NBTTagCompound();
            // FireworkExplosion.DEFAULT (a small ball of no colors) when the star had none
            NBTTagCompound explosion = tag.hasKey("Explosion") ? tag.getCompoundTag("Explosion") : new NBTTagCompound();
            if (!explosion.hasKey("Colors")) {
                explosion.setIntArray("Colors", new int[0]);
            }
            explosion.setIntArray("FadeColors", ints(colors));
            tag.setTag("Explosion", explosion);
            out.setTagCompound(tag);
            return out;
        }

        @Override
        public int getRecipeSize() {
            return 10;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return new ItemStack(Items.firework_charge);
        }
    }

    // ------------------------------------------------------------------ the dispenser

    /** ProjectileDispenseBehavior with FireworkRocketItem's config. */
    static final class Dispense extends BehaviorDefaultDispenseItem {

        @Override
        protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            EnumFacing f = BlockDispenser.func_149937_b(source.getBlockMetadata());
            double out = 0.5000099999997474D;
            ItemStack one = stack.copy();
            one.stackSize = 1;
            EntityModFirework rocket = EntityModFirework.shotAtAngle(
                source.getWorld(),
                source.getX() + f.getFrontOffsetX() * out,
                source.getY() + f.getFrontOffsetY() * out,
                source.getZ() + f.getFrontOffsetZ() * out,
                one);
            rocket.shoot(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ(), 0.5F, 1.0F);
            source.getWorld()
                .spawnEntityInWorld(rocket);
            stack.splitStack(1);
            return stack;
        }

        /** LevelEvent 1004, the rocket's shooting sound (VanillaSounds.FIREWORK_SHOOT: 1.7.10 takes 1004). */
        @Override
        protected void playDispenseSound(IBlockSource source) {
            source.getWorld()
                .playAuxSFX(
                    com.futureold.entity.VanillaSounds.FIREWORK_SHOOT,
                    source.getXInt(),
                    source.getYInt(),
                    source.getZInt(),
                    0);
        }
    }

    // ------------------------------------------------------------------ creative

    /** generateFireworksAllDurations: rockets of flight 1, 2, 3 (CRAFTABLE_DURATIONS), no explosions. */
    public static List<ItemStack> allDurations() {
        List<ItemStack> out = new ArrayList<>();
        for (int flight = 1; flight <= 3; flight++) {
            out.add(rocket(flight, new NBTTagList(), 1));
        }
        return out;
    }

    /** Call in init: 26.3's recipes in place of RecipeFireworks, the dispenser's shot. */
    @SuppressWarnings("unchecked")
    public static void register() {
        for (Iterator<IRecipe> it = CraftingManager.getInstance()
            .getRecipeList()
            .iterator(); it.hasNext();) {
            if (it.next() instanceof RecipeFireworks) {
                it.remove();
            }
        }
        RecipeSorter.register(
            FutureOld.MOD_ID + ":firework_rocket",
            Rocket.class,
            RecipeSorter.Category.SHAPELESS,
            "after:minecraft:shapeless");
        RecipeSorter.register(
            FutureOld.MOD_ID + ":firework_star",
            Star.class,
            RecipeSorter.Category.SHAPELESS,
            "after:minecraft:shapeless");
        RecipeSorter.register(
            FutureOld.MOD_ID + ":firework_star_fade",
            Fade.class,
            RecipeSorter.Category.SHAPELESS,
            "after:minecraft:shapeless");
        CraftingManager.getInstance()
            .getRecipeList()
            .add(new Rocket());
        CraftingManager.getInstance()
            .getRecipeList()
            .add(new Star());
        CraftingManager.getInstance()
            .getRecipeList()
            .add(new Fade());
        BlockDispenser.dispenseBehaviorRegistry.putObject(Items.fireworks, new Dispense());
    }
}
