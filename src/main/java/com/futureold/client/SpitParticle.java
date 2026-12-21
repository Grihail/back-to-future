package com.futureold.client;

import net.minecraft.client.particle.EntityExplodeFX;
import net.minecraft.world.World;

/** Llama spit particle: the explode particle with gravity 0.5, so it falls. */
public class SpitParticle extends EntityExplodeFX {

    public SpitParticle(World world, double x, double y, double z, double vx, double vy, double vz) {
        super(world, x, y, z, vx, vy, vz);
    }

    /** SingleQuadParticle.tick: down by 0.04 times the gravity, slowed by 0.9 (0.7 more on the ground). */
    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleAge++ >= this.particleMaxAge) {
            setDead();
        }
        setParticleTextureIndex(7 - this.particleAge * 8 / this.particleMaxAge);
        this.motionY -= 0.04D * 0.5D;
        moveEntity(this.motionX, this.motionY, this.motionZ);
        this.motionX *= 0.9D;
        this.motionY *= 0.9D;
        this.motionZ *= 0.9D;
        if (this.onGround) {
            this.motionX *= 0.7D;
            this.motionZ *= 0.7D;
        }
    }
}
