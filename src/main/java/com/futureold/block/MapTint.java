package com.futureold.block;

import net.minecraft.world.IBlockAccess;

/**
 * A block of the mod whose top face a map (Xaero's World Map, mixins/late/MixinXaeroBlockTints) tints otherwise than
 * its item color says: the map takes a block tinted by the item color (getRenderColor) and leaves one white there
 * untinted, but leaf litter's is white and its texture is tinted by the dry foliage, mangrove leaves' is a constant
 * and theirs by the biome's foliage. Client only.
 */
public interface MapTint {

    /** The color the top face's texture is multiplied by at this place, 0xFFFFFF for none. */
    int mapTint(IBlockAccess world, int x, int y, int z, int meta);
}
