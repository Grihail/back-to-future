package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.waterlog.Waterlog;

/** Draws each particle before or after water depending on its medium, and rain and snow after water. */
public final class ParticleOrder {

    /** {@code -Dfutureold.particleOrder=false}: vanilla's order (every particle before the water). */
    private static final boolean ON = !"false".equals(System.getProperty("futureold.particleOrder"));

    /** The call after the water has run (so the one before may leave particles to it). */
    private static boolean hooked;
    /** Drawing the particles after the water now. */
    private static boolean after;
    /** The camera is in water this frame. */
    private static boolean cameraInWater;

    private ParticleOrder() {}

    /** The start of a frame (EntityRenderer.renderWorld). */
    public static void beginFrame(Entity view) {
        cameraInWater = view != null && view.worldObj != null
            && inWater(view.worldObj, view.posX, view.boundingBox.minY + view.getEyeHeight(), view.posZ);
    }

    /** Whether the particle is drawn in the call now going on. */
    public static boolean shouldRender(EntityFX fx) {
        if (!hooked) {
            return true;
        }
        boolean same = inWater(fx.worldObj, fx.posX, fx.posY, fx.posZ) == cameraInWater;
        return after == same;
    }

    /** Marks the pass after the water; false on the first frame, true after. */
    public static boolean startAfter() {
        if (!ON) {
            return false;
        }
        if (!hooked) {
            hooked = true;
            return false;
        }
        after = true;
        return true;
    }

    public static void endAfter() {
        after = false;
    }

    /** Drawing the weather after the water now (its own call is not skipped). */
    private static boolean weatherNow;

    /** Whether vanilla's call of the weather, before the water, is skipped: it is drawn after it this frame. */
    public static boolean skipWeather() {
        return ON && hooked && !cameraInWater && !weatherNow;
    }

    /** Whether the weather is drawn in the call after the water (it was skipped before it). */
    public static boolean weatherAfter() {
        return ON && hooked && !cameraInWater;
    }

    public static void weather(boolean now) {
        weatherNow = now;
    }

    /** Under the water's surface at a place (as Entity.isInsideOfMaterial), or in a waterlogged block. */
    private static boolean inWater(World world, double x, double y, double z) {
        int bx = MathHelper.floor_double(x);
        int by = MathHelper.floor_double(y);
        int bz = MathHelper.floor_double(z);
        Block b = world.getBlock(bx, by, bz);
        if (b.getMaterial() == Material.water) {
            float top = by + 1 - (BlockLiquid.getLiquidHeightPercent(world.getBlockMetadata(bx, by, bz)) - 0.11111111F);
            return y < top;
        }
        return Waterlog.isWaterlogged(world, bx, by, bz);
    }
}
