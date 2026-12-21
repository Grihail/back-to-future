package com.futureold.item;

import net.minecraft.world.World;

import com.futureold.FutureOld;

/** Bone meal growth particles plus the bone meal sound. */
public final class BoneMealSounds {

    private BoneMealSounds() {}

    public static void grown(World world, int event, int x, int y, int z, int data) {
        world.playAuxSFX(event, x, y, z, data);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.bone_meal.use", 1.0F, 1.0F);
    }
}
