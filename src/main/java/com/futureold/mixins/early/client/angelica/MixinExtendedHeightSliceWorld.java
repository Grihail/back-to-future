package com.futureold.mixins.early.client.angelica;

import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.ChunkFade;
import com.futureold.compat.angelica.Slices;

/**
 * ExtendedHeight's biome at a point for a block's color (its BiomeLookup, from the blocks' colorMultiplier) knows the
 * world only behind a World or vanilla's ChunkCache; Angelica's chunk builders draw from its WorldSlice, so the tall
 * grass, double plants, vines and reeds of a world "Default (26.3)" took the column's vanilla pair (Extreme Hills on a
 * whole steep chunk: Terrain26.land) instead of 26.4's biome (worldgen/platform/Biomes3D). The slice's world is that
 * world.
 */
@Pseudo
@Mixin(targets = "io.github.extendedheight.core.BiomeLookup", remap = false)
public abstract class MixinExtendedHeightSliceWorld {

    @Inject(method = "worldOf", at = @At("RETURN"), cancellable = true, require = 0)
    private static void futureold$sliceWorld(IBlockAccess access, CallbackInfoReturnable<World> cir) {
        if (cir.getReturnValue() == null && access != null && ChunkFade.angelica()) {
            World world = Slices.world(access);
            if (world != null) {
                cir.setReturnValue(world);
            }
        }
    }
}
