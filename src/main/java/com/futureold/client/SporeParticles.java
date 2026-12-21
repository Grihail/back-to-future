package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

/** Spore blossom particles: falling spores and spores floating around. */
final class SporeParticles {

    private SporeParticles() {}

    static void spawn(World world, int x, int y, int z, Random random) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.effectRenderer.addEffect(new Falling(world, x + random.nextDouble(), y + 0.7D, z + random.nextDouble()));
        for (int i = 0; i < 14; i++) {
            int ax = x + random.nextInt(21) - 10;
            int ay = y - random.nextInt(10);
            int az = z + random.nextInt(21) - 10;
            if (!world.getBlock(ax, ay, az)
                .isNormalCube()) {
                mc.effectRenderer.addEffect(
                    new Air(world, ax + random.nextDouble(), ay + random.nextDouble(), az + random.nextDouble()));
            }
        }
    }

    /** 26.3's DripParticle of the falling spore: down slowly (gravity 0.005), gone on the ground. */
    private static final class Falling extends EntityFX {

        Falling(World world, double x, double y, double z) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionY = this.motionZ = 0.0D;
            setRBGColorF(0.32F, 0.5F, 0.22F);
            setParticleTextureIndex(112);
            setSize(0.01F, 0.01F);
            this.particleGravity = 0.005F;
            this.particleMaxAge = (int) (64.0F / (0.1F + this.rand.nextFloat() * 0.8F));
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge || this.onGround) {
                setDead();
                return;
            }
            this.motionY -= 0.04D * this.particleGravity;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.98D;
            this.motionY *= 0.98D;
            this.motionZ *= 0.98D;
        }
    }

    /** 26.3's SuspendedParticle of the spore in the air: a small speck that drifts down for 25 to 50 seconds. */
    private static final class Air extends EntityFX {

        Air(World world, double x, double y, double z) {
            super(world, x, y - 0.125D, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionZ = 0.0D;
            this.motionY = -0.8D * 0.02D;
            setRBGColorF(0.32F, 0.5F, 0.22F);
            setParticleTextureIndex(0);
            setSize(0.01F, 0.01F);
            this.particleScale *= this.rand.nextFloat() * 0.6F + 0.2F;
            this.particleGravity = 0.01F;
            this.particleMaxAge = 500 + this.rand.nextInt(501);
            this.noClip = true;
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) {
                setDead();
                return;
            }
            this.motionY -= 0.04D * this.particleGravity;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionY *= 0.98D;
        }
    }

}
