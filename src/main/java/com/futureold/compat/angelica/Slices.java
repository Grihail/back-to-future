package com.futureold.compat.angelica;

import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.gtnewhorizons.angelica.api.IBlockAccessExtended;

/**
 * The world behind Angelica's copy of blocks its chunk builders draw from (its WorldSlice, an IBlockAccessExtended of
 * its API), or null.
 */
public final class Slices {

    private Slices() {}

    public static World world(IBlockAccess access) {
        return access instanceof IBlockAccessExtended slice ? slice.getWorld() : null;
    }
}
