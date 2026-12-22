package com.futureold.entity;

import java.util.Random;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;

/** 26.3 sheep on EntitySheep: wool color by biome on spawn, any dye on the wool and 26.3 eye heights. */
public final class Sheeps {

    /** DyeColor's ids (= wool metas) the rules name. */
    private static final int WHITE = 0;
    private static final int PINK = 6;
    private static final int GRAY = 7;
    private static final int LIGHT_GRAY = 8;
    private static final int BROWN = 12;
    private static final int BLACK = 15;

    /** EntityTypes.SHEEP's eye height and Sheep.BABY_DIMENSIONS'. */
    private static final float EYE_HEIGHT = 1.235F;
    private static final float BABY_EYE_HEIGHT = 0.65625F;

    private Sheeps() {}

    /** Spawn wool color by the biome's warm, cold or temperate configuration. */
    public static int spawnColor(EntitySheep sheep) {
        Random random = sheep.worldObj.rand;
        switch (TemperatureVariants.farmAnimalAt(sheep)) {
            case TemperatureVariants.WARM:
                return weighted(random, GRAY, LIGHT_GRAY, WHITE, BLACK, BROWN);
            case TemperatureVariants.COLD:
                return weighted(random, LIGHT_GRAY, GRAY, WHITE, BROWN, BLACK);
            default:
                return weighted(random, BLACK, GRAY, LIGHT_GRAY, BROWN, WHITE);
        }
    }

    /** Weighted pick: the first three weigh 5, the fourth 3, the common one 82 (499 to 1 pink). */
    private static int weighted(Random random, int a, int b, int c, int d, int common) {
        int i = random.nextInt(100);
        if (i < 5) {
            return a;
        }
        if (i < 10) {
            return b;
        }
        if (i < 15) {
            return c;
        }
        if (i < 18) {
            return d;
        }
        return random.nextInt(500) < 499 ? common : PINK;
    }

    /** Sheep.mobInteract's dye branch for every dye, 1.7.10's works for ItemDye only; true if the wool changed. */
    public static boolean dye(EntitySheep sheep, EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        int color = BannerPatterns.dyeColor(held);
        if (color < 0 || !sheep.isEntityAlive() || sheep.getSheared() || sheep.getFleeceColor() == color) {
            return false;
        }
        if (!sheep.worldObj.isRemote) {
            sheep.setFleeceColor(color);
            useDye(sheep, player, held);
        }
        return true;
    }

    /** The dye's sound at the dyed mob and one dye less. */
    static void useDye(Entity mob, EntityPlayer player, ItemStack held) {
        mob.worldObj.playSoundAtEntity(mob, FutureOld.MOD_ID + ":item.dye.use", 1.0F, 1.0F);
        if (!player.capabilities.isCreativeMode && --held.stackSize <= 0) {
            player.destroyCurrentEquippedItem();
        }
    }

    /** EntityTypes.SHEEP's eyes, a lamb's BABY_DIMENSIONS'. */
    public static float eyeHeight(EntitySheep sheep) {
        return sheep.isChild() ? BABY_EYE_HEIGHT : EYE_HEIGHT;
    }
}
