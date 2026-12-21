package com.futureold.client;

import net.minecraft.client.particle.EntityAuraFX;
import net.minecraft.world.World;

/** Dolphin speed particle: a blue town aura that lives half as long. */
public class DolphinSpeedParticle extends EntityAuraFX {

    public DolphinSpeedParticle(World world, double x, double y, double z) {
        super(world, x, y, z, 0.0D, 0.0D, 0.0D);
        setRBGColorF(0.3F, 0.5F, 1.0F);
        setAlphaF(1.0F - this.rand.nextFloat() * 0.7F);
        this.particleMaxAge /= 2;
    }
}
