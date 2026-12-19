package com.futureold.entity.spawn;

import java.util.Random;

import net.minecraft.world.World;

/**
 * What natural spawning reads of 26.3's dimension types (dimension_type/*.json) and noise settings: the overworld's,
 * the Nether's (WorldProvider.isHellWorld) and the End's (dimension 1), other dimensions as the overworld.
 */
final class Dimensions {

    private Dimensions() {}

    private static boolean nether(World world) {
        return world.provider.isHellWorld;
    }

    private static boolean end(World world) {
        return world.provider.dimensionId == 1;
    }

    /** ambient_light: 0.1 in the Nether, else 0. */
    static float ambientLight(World world) {
        return nether(world) ? 0.1F : 0.0F;
    }

    /** monster_spawn_block_light_limit: 15 in the Nether, else 0. */
    static int monsterBlockLightLimit(World world) {
        return nether(world) ? 15 : 0;
    }

    /** monster_spawn_light_level sampled: the overworld's uniform 0 to 7, the Nether's 7, the End's 15. */
    static int monsterLightTest(World world, Random random) {
        return nether(world) ? 7 : end(world) ? 15 : random.nextInt(8);
    }

    /** The noise settings' sea_level: 63, the Nether's 32, the End's 0 (the world's y: compat/Height.shift). */
    static int seaLevel(World world) {
        return nether(world) ? 32 : end(world) ? 0 : com.futureold.compat.Height.from26(world, 63);
    }

    /** has_ceiling: the Nether. */
    static boolean hasCeiling(World world) {
        return nether(world);
    }

    /** NoiseGeneratorSettings.disableMobGeneration: the End's. */
    static boolean disablesMobGeneration(World world) {
        return end(world);
    }
}
