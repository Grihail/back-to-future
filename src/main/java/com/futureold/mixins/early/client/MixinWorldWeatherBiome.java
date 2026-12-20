package com.futureold.mixins.early.client;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.WeatherBiome;

/** The client world's biome is 26.3's while a dimension's own weather renderer draws (client/WeatherBiome). */
@Mixin(World.class)
public abstract class MixinWorldWeatherBiome {

    @Inject(method = "getBiomeGenForCoords", at = @At("HEAD"), cancellable = true)
    private void futureold$weatherBiome(int x, int z, CallbackInfoReturnable<BiomeGenBase> cir) {
        BiomeGenBase biome = WeatherBiome.at((World) (Object) this, x, z);
        if (biome != null) {
            cir.setReturnValue(biome);
        }
    }
}
