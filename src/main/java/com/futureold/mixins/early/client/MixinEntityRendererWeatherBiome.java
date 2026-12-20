package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraftforge.client.IRenderHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.client.WeatherBiome;

/** A dimension's own weather renderer draws with 26.3's biomes (client/WeatherBiome). */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererWeatherBiome {

    @Redirect(
        method = "renderRainSnow",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/client/IRenderHandler;render(FLnet/minecraft/client/multiplayer/WorldClient;Lnet/minecraft/client/Minecraft;)V",
            remap = false),
        require = 0)
    private void futureold$weatherBiome(IRenderHandler renderer, float partialTicks, WorldClient world,
        Minecraft mc) {
        WeatherBiome.render(renderer, partialTicks, world, mc);
    }
}
