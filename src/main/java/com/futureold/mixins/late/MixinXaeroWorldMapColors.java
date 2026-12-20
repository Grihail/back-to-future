package com.futureold.mixins.late;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.XaeroPos;
import com.futureold.worldgen.platform.Biomes3D;

/**
 * Xaero's World Map (and the minimap, which shows its chunks) tints grass, leaves and water of a pixel as the game
 * does in a world "Default (26.3)": by 26.3's biome at the pixel (worldgen/platform/Biomes3D), 3×3 averaged as
 * BlockGrass.colorMultiplier, not by the vanilla pair other mods are given. getBiomeColor(type 0 grass, 1 foliage,
 * 2 water, the pixel's position at its height, its tile, the world) runs whenever a region's texture is built, so
 * pixels written before take the colors too; where the client has no 26.3 biomes (a chunk it has not got) Xaero's own
 * stays, by the biome it stored (MixinXaeroMapBiomes).
 */
@Pseudo
@Mixin(targets = "xaero.map.MapWriter", remap = false)
public abstract class MixinXaeroWorldMapColors {

    private static final ThreadLocal<int[]> futureold$xyz = ThreadLocal.withInitial(() -> new int[3]);

    @Inject(method = "getBiomeColor", at = @At("HEAD"), cancellable = true, require = 0)
    private void futureold$biome26(int type, @Coerce Object pos, @Coerce Object tile, World world,
        CallbackInfoReturnable<Integer> cir) {
        if (world == null || pos == null || !Biomes3D.has26(world)) {
            return;
        }
        int[] xyz = futureold$xyz.get();
        if (!XaeroPos.read(pos, xyz)) {
            return;
        }
        int x = xyz[0], y = xyz[1], z = xyz[2];
        int r = 0, g = 0, b = 0;
        for (int o = -1; o < 2; o++) {
            for (int p = -1; p < 2; p++) {
                BiomeGenBase biome = Biomes3D.at(world, x + o, y, z + p);
                if (biome == null) {
                    return;
                }
                int c = type == 0 ? biome.getBiomeGrassColor(x + o, y, z + p)
                    : type == 1 ? biome.getBiomeFoliageColor(x + o, y, z + p) : biome.getWaterColorMultiplier();
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
        }
        cir.setReturnValue((r / 9 & 255) << 16 | (g / 9 & 255) << 8 | b / 9 & 255);
    }
}
