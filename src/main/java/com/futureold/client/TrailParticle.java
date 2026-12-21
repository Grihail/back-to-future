package com.futureold.client;

import java.util.Random;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

/** 26.3's trail particle: a speck that flies to its target over its lifetime, of one color. */
final class TrailParticle extends EntityFX {

    private final double tx;
    private final double ty;
    private final double tz;

    private TrailParticle(World world, double x, double y, double z, double tx, double ty, double tz, int color,
        int lifetime) {
        super(world, x, y, z, 0.0D, 0.0D, 0.0D);
        this.motionX = this.motionY = this.motionZ = 0.0D;
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        setRBGColorF((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
        setParticleTextureIndex(0);
        this.particleScale *= 0.5F;
        this.particleMaxAge = Math.max(1, lifetime);
        this.noClip = true;
    }

    /** One sent by the server (a creaking heart's): from the place to the target, of the color, over the lifetime. */
    static TrailParticle of(World world, double x, double y, double z, double tx, double ty, double tz, int color,
        int lifetime) {
        return new TrailParticle(world, x, y, z, tx, ty, tz, color, lifetime);
    }

    /** Eyeblossom open/close particle trail: orange when opening, grey when closing. */
    static TrailParticle eyeblossom(World world, int x, int y, int z, boolean open) {
        Random r = world.rand;
        double cx = x + 0.5D;
        double cy = y + 0.5D;
        double cz = z + 0.5D;
        double scale = 0.5D + r.nextDouble();
        double dx = (r.nextDouble() - 0.5D) * scale;
        double dy = (r.nextDouble() + 1.0D) * scale;
        double dz = (r.nextDouble() - 0.5D) * scale;
        return new TrailParticle(
            world,
            cx,
            cy,
            cz,
            cx + dx,
            cy + dy,
            cz + dz,
            open ? 0xFC7812 : 0x5F5F5F,
            (int) (20.0D * scale));
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        int left = this.particleMaxAge - this.particleAge++;
        if (left <= 0) {
            setDead();
            return;
        }
        double d = 1.0D / left;
        setPosition(
            this.posX + (this.tx - this.posX) * d,
            this.posY + (this.ty - this.posY) * d,
            this.posZ + (this.tz - this.posZ) * d);
    }

}
