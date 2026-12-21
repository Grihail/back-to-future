package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.compat.Height;
import com.futureold.worldgen.platform.Biomes3D;
import com.futureold.worldgen.platform.LegacyBiome;

/** Biome fog color blended around the camera, as in 26.3. */
public final class BiomeFog {

    /** GaussianSampler.GAUSSIAN_SAMPLE_KERNEL. */
    private static final double[] KERNEL = { 0.0, 1.0, 4.0, 6.0, 4.0, 1.0, 0.0 };

    private BiomeFog() {}

    /** The fog's color now (World.getFogColor), or null for 1.7.10's. */
    public static Vec3 fogColor(World world, float partial) {
        boolean nether = false;
        if (!Biomes3D.is26(world)) {
            nether = world != null && world.provider instanceof net.minecraft.world.WorldProviderHell
                && com.futureold.worldgen.platform.WorldTypes26.is26(world);
            if (!nether) {
                return null;
            }
        }
        EntityLivingBase camera = Minecraft.getMinecraft().renderViewEntity;
        if (camera == null) {
            return null;
        }
        Vec3 eye = ActiveRenderInfo.projectViewFromEntity(camera, partial);
        double qx = eye.xCoord * 0.25 - 0.5, qy = eye.yCoord * 0.25 - 0.5, qz = eye.zCoord * 0.25 - 0.5;
        int ix = MathHelper.floor_double(qx), iy = MathHelper.floor_double(qy), iz = MathHelper.floor_double(qz);
        double rx = qx - ix, ry = qy - iy, rz = qz - iz;
        double r = 0.0, g = 0.0, b = 0.0, total = 0.0;
        for (int z = 0; z < 6; z++) {
            double wz = lerp(rz, KERNEL[z + 1], KERNEL[z]);
            for (int x = 0; x < 6; x++) {
                double wx = lerp(rx, KERNEL[x + 1], KERNEL[x]);
                for (int y = 0; y < 6; y++) {
                    double w = wx * wz * lerp(ry, KERNEL[y + 1], KERNEL[y]);
                    if (w <= 0.0) {
                        continue;
                    }
                    BiomeGenBase biome = Height.biome(world, (ix - 2 + x) << 2, (iy - 2 + y) << 2, (iz - 2 + z) << 2);
                    // a column not known yet: 1.7.10's Nether fog (26.3's nether_wastes) or the overworld's
                    int c = biome instanceof LegacyBiome ? ((LegacyBiome) biome).fog : nether ? 0x330808 : LegacyBiome.defaultFog;
                    r += w * (c >> 16 & 255);
                    g += w * (c >> 8 & 255);
                    b += w * (c & 255);
                    total += w;
                }
            }
        }
        if (total <= 0.0) {
            return null;
        }
        if (nether) {
            double n = 255.0 * total;
            return Vec3.createVectorHelper(r / n, g / n, b / n);
        }
        // WorldProvider.getFogColor's time of day on this color in place of its C0D8FF
        float day = MathHelper.clamp_float(
            MathHelper.cos(world.getCelestialAngle(partial) * (float) Math.PI * 2.0F) * 2.0F + 0.5F,
            0.0F,
            1.0F);
        double s = 255.0 * total;
        return Vec3.createVectorHelper(
            r / s * (day * 0.94F + 0.06F),
            g / s * (day * 0.94F + 0.06F),
            b / s * (day * 0.91F + 0.09F));
    }

    /** The biome at this point in a 26.3 world, or the column's. */
    public static BiomeGenBase biomeAt(BiomeGenBase column, int x, int y, int z) {
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null) {
            return column;
        }
        BiomeGenBase b = Biomes3D.at(world, x, y, z);
        return b != null ? b : column;
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }
}
