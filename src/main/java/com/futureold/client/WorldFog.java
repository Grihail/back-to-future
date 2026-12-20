package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.event.EntityViewRenderEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.Darkness;
import com.futureold.compat.Height;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.3's fog in the open (FogRenderer with AtmosphericFogEnvironment), in place of 1.7.10's (linear from 3/4 of the
 * render distance): two fogs, the larger of them —
 * <ul>
 * <li>the environment's, spherical: from the dimension's fog_start_distance to fog_end_distance (0 to 1024; the
 * Nether 10 to 96), the faint blue haze over the whole world, the dragon's fight to 10..96. Rain and snow pull it in
 * as Bedrock's do, not as 26.3's (-160 and -256, faint past 16 chunks): its weather fog (default_fog_setting.json
 * "weather") from 0.23 to 0.7 of the render distance, of gray #666666, which covers the sky too — by 26.3's
 * rainFogMultiplier (the rain eased, the camera's sky light, half where the biome has no precipitation);</li>
 * <li>the render distance's, cylindrical: over its last tenth (4 to 64 blocks).</li>
 * </ul>
 * Only where 1.7.10 gives its normal fog (RenderFogEvent: not in water, lava, powder snow or milk, not blind or in the
 * Darkness — those keep their own, as in 26.3's list). The terrain draws both by its program ({@link TerrainShader},
 * Angelica's patched one); under Angelica the rest of the world too — mobs, other mods' models, particles: its emulated
 * fixed pipeline, by the eye's (spherical) distance (compat/angelica/FfpFog). Without it the rest has GL's one linear
 * fog, set to the one of the two that closes first.
 * The sky keeps 1.7.10's fog; its color, and the fog's, go to the weather's gray ({@link #weatherFogColor},
 * {@link #weatherSkyColor}).
 */
public final class WorldFog {

    /** The world's fog this frame is this one (the terrain programs read it). */
    public static boolean atmospheric;
    public static float envStart;
    public static float envEnd = 1024.0F;
    public static float renderStart;
    public static float renderEnd;
    /** GL's one linear fog this class set: the rest of the world's (see {@link #isGlFog}). */
    private static float glStart, glEnd;
    /** Goes up when the four distances change (Angelica's emulated pipeline then restages its fog: FfpFog). */
    public static int version;
    /**
     * For F3: the fog the terrain was last drawn under (Angelica's pass setup, MixinCeleritasShaderInterface): 26.3's
     * or GL's, GL's mode, start, end and color.
     */
    private static boolean drawnAtmospheric;
    private static int drawnMode;
    private static float drawnStart, drawnEnd;
    private static final java.nio.FloatBuffer DRAWN_COLOR = org.lwjgl.BufferUtils.createFloatBuffer(16);
    private static boolean drawn;

    /** Bedrock's weather fog: its start and end in shares of the render distance, its gray. */
    private static final float WEATHER_START = 0.23F;
    private static final float WEATHER_END = 0.7F;
    private static final float WEATHER_GRAY = 0x66 / 255.0F;

    private static float rainFogMultiplier;
    /** The last fog set up is the open air's, the sky's included (the weather's colors). */
    private static boolean openAir;
    private static long lastNanos;

    /** Every setup of the fog (canceled or not) starts as not this one. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        atmospheric = false;
        openAir = false;
    }

    @SubscribeEvent
    public void onFog(EntityViewRenderEvent.RenderFogEvent event) {
        if (event.entity == null || Darkness.of(event.entity) != null) {
            return;
        }
        openAir = true;
        if (event.fogMode < 0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.theWorld;
        if (world == null) {
            return;
        }
        float partial = (float) event.renderPartialTicks;
        updateRain(world, event.entity, partial);
        boolean nether = world.provider.isHellWorld;
        float start = nether ? 10.0F : 0.0F;
        float end = nether ? 96.0F : 1024.0F;
        float distance = mc.gameSettings.renderDistanceChunks * 16.0F;
        float m = rainFogMultiplier;
        start += (WEATHER_START * distance - start) * m;
        end += (WEATHER_END * distance - end) * m;
        if (dragonFog(world)) {
            start = Math.min(start, 10.0F);
            end = Math.min(end, 96.0F);
        }
        float span = MathHelper.clamp_float(distance / 10.0F, 4.0F, 64.0F);
        if (start != envStart || end != envEnd || distance - span != renderStart || distance != renderEnd) {
            version++;
        }
        envStart = start;
        envEnd = end;
        renderStart = distance - span;
        renderEnd = distance;
        atmospheric = true;
        GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
        if (end <= distance) {
            glStart = start;
            glEnd = end;
        } else {
            glStart = renderStart;
            glEnd = renderEnd;
        }
        GL11.glFogf(GL11.GL_FOG_START, glStart);
        GL11.glFogf(GL11.GL_FOG_END, glEnd);
    }

    /**
     * GL's fog now (its linear start and end) is still the one this class set for 26.3's fog in the open: not another
     * fog set up since, nor a renderer's own (a mod's TESR setting its fog).
     */
    public static boolean isGlFog(float start, float end) {
        return atmospheric && start == glStart && end == glEnd;
    }

    /** 26.3's updateRainFogState, eased by the frame's time in ticks. */
    private static void updateRain(World world, EntityLivingBase camera, float partial) {
        long nanos = System.nanoTime();
        float deltaTicks = lastNanos == 0L ? 0.0F : Math.min(20.0F, (nanos - lastNanos) / 5.0E7F);
        lastNanos = nanos;
        // The camera's block, as 1.7.10's fog finds the block it is in (ActiveRenderInfo)
        Vec3 eye = ActiveRenderInfo.projectViewFromEntity(camera, partial);
        int x = MathHelper.floor_double(eye.xCoord);
        int y = MathHelper.floor_double(eye.yCoord);
        int z = MathHelper.floor_double(eye.zCoord);
        float sky = Height.isOutside(world, y) ? (y < Height.minY(world) ? 0.0F : 15.0F)
            : world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z);
        float skyLight = MathHelper.clamp_float((sky - 8.0F) / 7.0F, 0.0F, 1.0F);
        BiomeGenBase biome = com.futureold.worldgen.platform.Biomes3D.point(world, x, y, z);
        boolean rains = biome.getEnableSnow() || biome.canSpawnLightningBolt();
        float target = world.getRainStrength(partial) * skyLight * (rains ? 1.0F : 0.5F);
        rainFogMultiplier += (target - rainFogMultiplier) * Math.min(1.0F, deltaTicks * 0.2F);
    }

    /**
     * The fog's color toward Bedrock's weather gray by the weather fog (EntityRenderer.updateFogColor's end,
     * MixinEntityRendererLightmap), as dark as the day (1.7.10's fog color by the sun's angle). Only in the open air's
     * fog (the frame before was it): water's and lava's keep theirs.
     */
    public static void weatherFogColor(float[] rgb, World world, float partial) {
        float m = weather();
        if (m <= 0.0F || world == null) {
            return;
        }
        float gray = WEATHER_GRAY * daylight(world, partial);
        for (int i = 0; i < 3; i++) {
            rgb[i] += (gray - rgb[i]) * m;
        }
    }

    /** The sky's color toward the weather fog's gray: Bedrock's weather fog ends before the sky (World.getSkyColor). */
    public static void weatherSkyColor(Vec3 sky, World world, float partial) {
        float m = weather();
        if (m <= 0.0F || world == null) {
            return;
        }
        double gray = WEATHER_GRAY * daylight(world, partial);
        sky.xCoord += (gray - sky.xCoord) * m;
        sky.yCoord += (gray - sky.yCoord) * m;
        sky.zCoord += (gray - sky.zCoord) * m;
    }

    /** The weather fog now, 0..1: in the open air's fog only. */
    private static float weather() {
        return openAir ? rainFogMultiplier : 0.0F;
    }

    /** 1.7.10's daylight on the fog's color (WorldProvider.getFogColor): cos(angle * 2π) * 2 + 0.5, 0..1. */
    private static float daylight(World world, float partial) {
        float angle = world.getCelestialAngle(partial);
        return MathHelper.clamp_float(MathHelper.cos(angle * (float) Math.PI * 2.0F) * 2.0F + 0.5F, 0.0F, 1.0F);
    }

    /** The F3 screen's line (ClientProxy.DebugLines). */
    public static String debug() {
        return String.format(
            java.util.Locale.ROOT,
            "[Fog] %s, weather fog (Bedrock) %.2f, environment %.0f..%.0f, render distance %.0f..%.0f",
            atmospheric ? "open air" : "other",
            rainFogMultiplier,
            envStart,
            envEnd,
            renderStart,
            renderEnd);
    }

    /** Notes the fog the terrain is drawn under now, while F3 is open (its line {@link #drawnDebug}). */
    public static void noteDrawn() {
        if (!Minecraft.getMinecraft().gameSettings.showDebugInfo) {
            return;
        }
        drawn = true;
        drawnAtmospheric = atmospheric;
        drawnMode = GL11.glIsEnabled(GL11.GL_FOG) ? GL11.glGetInteger(GL11.GL_FOG_MODE) : 0;
        drawnStart = GL11.glGetFloat(GL11.GL_FOG_START);
        drawnEnd = GL11.glGetFloat(GL11.GL_FOG_END);
        DRAWN_COLOR.clear();
        GL11.glGetFloat(GL11.GL_FOG_COLOR, DRAWN_COLOR);
    }

    /** The F3 screen's line of the fog the terrain was drawn under, and ExtendedHeight's tint of its color. */
    public static String drawnDebug() {
        String eh = Height.skyFogDebug();
        if (!drawn) {
            return "[Fog drawn] terrain not seen" + eh;
        }
        String mode = switch (drawnMode) {
            case 0 -> "off";
            case GL11.GL_LINEAR -> "linear";
            case GL11.GL_EXP -> "exp";
            case GL11.GL_EXP2 -> "exp2";
            default -> Integer.toString(drawnMode);
        };
        return String.format(
            java.util.Locale.ROOT,
            "[Fog drawn] terrain: %s, GL %s %.0f..%.0f, color %.2f %.2f %.2f %.2f%s",
            drawnAtmospheric ? "26.3's" : "GL's",
            mode,
            drawnStart,
            drawnEnd,
            DRAWN_COLOR.get(0),
            DRAWN_COLOR.get(1),
            DRAWN_COLOR.get(2),
            DRAWN_COLOR.get(3),
            eh);
    }

    /** 26.3's boss overlay that makes world fog: the dragon's (its bar is up). */
    public static boolean dragonFog(World world) {
        if (world == null || BossStatus.statusBarTime <= 0 || BossStatus.bossName == null) {
            return false;
        }
        for (Object o : world.loadedEntityList) {
            if (o instanceof EntityDragon && BossStatus.bossName.equals(
                ((EntityDragon) o).func_145748_c_()
                    .getFormattedText())) {
                return true;
            }
        }
        return false;
    }
}
