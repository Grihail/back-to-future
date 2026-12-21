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

/** Xaero's World Map tints grass, leaves and water by the 26.3 biome at each pixel. */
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
