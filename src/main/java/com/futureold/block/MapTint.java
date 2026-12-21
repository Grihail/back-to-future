package com.futureold.block;

import net.minecraft.world.IBlockAccess;

/** Block whose map tint (Xaero's World Map) differs from its item color; client only. */
public interface MapTint {

    /** The color the top face's texture is multiplied by at this place, 0xFFFFFF for none. */
    int mapTint(IBlockAccess world, int x, int y, int z, int meta);
}
