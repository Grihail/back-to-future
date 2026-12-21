package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.DarknessClient;

/** Darkness, conduit vision and End flashes in the lightmap; fog color set last for rain and darkness. */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererLightmap {

    @Shadow
    @Final
    private Minecraft mc;
    @Shadow
    @Final
    private DynamicTexture lightmapTexture;
    @Shadow
    @Final
    private int[] lightmapColors;
    @Shadow
    private float bossColorModifier;
    @Shadow
    private float bossColorModifierPrev;
    @Shadow
    private boolean lightmapUpdateNeeded;
    @Shadow
    float torchFlickerX;
    @Shadow
    private float fogColor1;
    @Shadow
    private float fogColorRed;
    @Shadow
    private float fogColorGreen;
    @Shadow
    private float fogColorBlue;

    /** No fog brightness from the camera's light, which went past 1 beyond 16 chunks. */
    @Inject(method = "updateRenderer", at = @At("RETURN"))
    private void futureold$fogBrightness(CallbackInfo ci) {
        this.fogColor1 = 1.0F;
    }

    /** Sky share in fog color as 26.3's, so it stays positive past 16 chunks. */
    @ModifyConstant(method = "updateFogColor", constant = @Constant(floatValue = 16.0F), require = 1, allow = 1)
    private float futureold$skyShare(float sixteen) {
        return Math.max(32.0F, this.mc.gameSettings.renderDistanceChunks);
    }

    /** Bedrock's weather fog's gray first (client/WorldFog), then the darkness. */
    @Inject(method = "updateFogColor", at = @At("RETURN"))
    private void futureold$darknessFog(float partial, CallbackInfo ci) {
        float[] rgb = { this.fogColorRed, this.fogColorGreen, this.fogColorBlue };
        com.futureold.client.WorldFog.weatherFogColor(rgb, this.mc.theWorld, partial);
        float b = DarknessClient.fogScale(partial);
        boolean changed = rgb[0] != this.fogColorRed || rgb[1] != this.fogColorGreen || rgb[2] != this.fogColorBlue;
        if (b < 1.0F || changed) {
            this.fogColorRed = rgb[0] * b;
            this.fogColorGreen = rgb[1] * b;
            this.fogColorBlue = rgb[2] * b;
            org.lwjgl.opengl.GL11.glClearColor(this.fogColorRed, this.fogColorGreen, this.fogColorBlue, 0.0F);
        }
    }

    @Shadow
    private float getNightVisionBrightness(EntityPlayer player, float partial) {
        return 0.0F;
    }

    @Inject(method = "updateLightmap", at = @At("HEAD"), cancellable = true)
    private void futureold$darkness(float partial, CallbackInfo ci) {
        WorldClient world = this.mc.theWorld;
        float blend = DarknessClient.blend(partial);
        if (world == null || this.mc.thePlayer == null) {
            return;
        }
        boolean nightVision = this.mc.thePlayer.isPotionActive(Potion.nightVision);
        float waterVision = !nightVision && com.futureold.entity.ConduitPower.has(this.mc.thePlayer)
            ? com.futureold.client.WaterView.waterVision()
            : 0.0F;
        float flash = com.futureold.client.EndFlashes.skyFactor(partial);
        if (blend <= 0.0F && waterVision <= 0.0F && flash <= 0.0F) {
            return;
        }
        ci.cancel();
        float darknessScale = blend > 0.0F ? DarknessClient.scale(this.mc.thePlayer, blend, partial) : 0.0F;
        float gamma = Math.max(0.0F, this.mc.gameSettings.gammaSetting - blend);
        for (int i = 0; i < 256; ++i) {
            // EntityRenderer.updateLightmap's colors
            float sun = world.getSunBrightness(1.0F) * 0.95F + 0.05F;
            float sky = world.provider.lightBrightnessTable[i / 16] * sun;
            float block = world.provider.lightBrightnessTable[i % 16] * (this.torchFlickerX * 0.1F + 1.5F);
            if (world.lastLightningBolt > 0) {
                sky = world.provider.lightBrightnessTable[i / 16];
            }
            float skyR = sky * (world.getSunBrightness(1.0F) * 0.65F + 0.35F);
            float skyG = sky * (world.getSunBrightness(1.0F) * 0.65F + 0.35F);
            float blockG = block * ((block * 0.6F + 0.4F) * 0.6F + 0.4F);
            float blockB = block * (block * block * 0.6F + 0.4F);
            float r = skyR + block;
            float g = skyG + blockG;
            float b = sky + blockB;
            r = r * 0.96F + 0.03F;
            g = g * 0.96F + 0.03F;
            b = b * 0.96F + 0.03F;
            if (this.bossColorModifier > 0.0F) {
                float f = this.bossColorModifierPrev + (this.bossColorModifier - this.bossColorModifierPrev) * partial;
                r = r * (1.0F - f) + r * 0.7F * f;
                g = g * (1.0F - f) + g * 0.6F * f;
                b = b * (1.0F - f) + b * 0.6F * f;
            }
            if (world.provider.dimensionId == 1) {
                r = 0.22F + block * 0.75F;
                g = 0.28F + blockG * 0.75F;
                b = 0.25F + blockB * 0.75F;
                // The End's flash: its sky light color by the sky factor, as at sky light 15 (none kept here)
                r += com.futureold.client.EndFlashes.SKY_R * flash;
                g += com.futureold.client.EndFlashes.SKY_G * flash;
                b += com.futureold.client.EndFlashes.SKY_B * flash;
            }
            if (nightVision || waterVision > 0.0F) {
                float nv = nightVision ? getNightVisionBrightness(this.mc.thePlayer, partial) : waterVision;
                float m = Math.min(1.0F / r, Math.min(1.0F / g, 1.0F / b));
                r = r * (1.0F - nv) + r * m * nv;
                g = g * (1.0F - nv) + g * m * nv;
                b = b * (1.0F - nv) + b * m * nv;
            }
            // lightmap.fsh: the darkness taken off, clamped, then the brightness (gamma) less the blend
            r = Math.max(0.0F, Math.min(1.0F, r - darknessScale));
            g = Math.max(0.0F, Math.min(1.0F, g - darknessScale));
            b = Math.max(0.0F, Math.min(1.0F, b - darknessScale));
            float ir = 1.0F - r;
            float ig = 1.0F - g;
            float ib = 1.0F - b;
            ir = 1.0F - ir * ir * ir * ir;
            ig = 1.0F - ig * ig * ig * ig;
            ib = 1.0F - ib * ib * ib * ib;
            r = r * (1.0F - gamma) + ir * gamma;
            g = g * (1.0F - gamma) + ig * gamma;
            b = b * (1.0F - gamma) + ib * gamma;
            r = Math.max(0.0F, Math.min(1.0F, r * 0.96F + 0.03F));
            g = Math.max(0.0F, Math.min(1.0F, g * 0.96F + 0.03F));
            b = Math.max(0.0F, Math.min(1.0F, b * 0.96F + 0.03F));
            this.lightmapColors[i] = 255 << 24 | (int) (r * 255.0F) << 16 | (int) (g * 255.0F) << 8 | (int) (b * 255.0F);
        }
        this.lightmapTexture.updateDynamicTexture();
        this.lightmapUpdateNeeded = false;
    }
}
