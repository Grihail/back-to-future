package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.compat.Height;
import com.futureold.worldgen.platform.LegacyBiome;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Nether biome particles in the air (ash, white ash, spores) in a "Default (26.3)" world. */
public final class AmbientParticles {

    private final Random random = new Random();

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.isGamePaused() || mc.theWorld == null || mc.thePlayer == null
            || !com.futureold.worldgen.platform.WorldTypes26.is26(mc.theWorld)) {
            return;
        }
        int x = MathHelper.floor_double(mc.thePlayer.posX), y = MathHelper.floor_double(mc.thePlayer.posY),
            z = MathHelper.floor_double(mc.thePlayer.posZ);
        for (int i = 0; i < 667; i++) {
            tick(mc, mc.theWorld, x, y, z, 16);
            tick(mc, mc.theWorld, x, y, z, 32);
        }
    }

    /** doAnimateTick's ambient particles: a random block within r. */
    private void tick(Minecraft mc, WorldClient world, int xt, int yt, int zt, int r) {
        int x = xt + this.random.nextInt(r) - this.random.nextInt(r);
        int y = yt + this.random.nextInt(r) - this.random.nextInt(r);
        int z = zt + this.random.nextInt(r) - this.random.nextInt(r);
        if (y < Height.minY(world) || y > Height.maxY(world) || world.getBlock(x, y, z)
            .isNormalCube()) {
            return;
        }
        BiomeGenBase b = Height.biome(world, x, y, z);
        if (!(b instanceof LegacyBiome biome) || biome.ambientParticles.length == 0) {
            return;
        }
        for (int i = 0; i < biome.ambientParticles.length; i++) {
            if (this.random.nextFloat() <= biome.ambientChances[i]) {
                add(mc, world, biome.ambientParticles[i], x + this.random.nextDouble(), y + this.random.nextDouble(),
                    z + this.random.nextDouble());
            }
        }
    }

    /** LevelRenderer.addParticle (not forced): within 32 of the camera, by the particle setting. */
    private void add(Minecraft mc, World world, String type, double x, double y, double z) {
        if (mc.renderViewEntity == null || mc.renderViewEntity.getDistanceSq(x, y, z) > 1024.0D) {
            return;
        }
        int setting = mc.gameSettings.particleSetting;
        if (setting == 1 && this.random.nextInt(3) == 0) {
            setting = 2;
        }
        if (setting > 1) {
            return;
        }
        EntityFX fx;
        switch (type) {
            case "ash":
                fx = new Ash(world, x, y, z, 0.0D, 0.0D, 0.0D, 0.5F, 0.1F);
                break;
            case "white_ash": {
                // WhiteAshParticle.Provider
                double xa = this.random.nextFloat() * -1.9 * this.random.nextFloat() * 0.1;
                double ya = this.random.nextFloat() * -0.5 * this.random.nextFloat() * 0.1 * 5.0;
                double za = this.random.nextFloat() * -1.9 * this.random.nextFloat() * 0.1;
                fx = new Ash(world, x, y, z, xa, ya, za, 0.0F, 0.0125F);
                fx.setRBGColorF(0xBA / 255.0F, 0xB1 / 255.0F, 0xC2 / 255.0F);
                break;
            }
            case "crimson_spore":
                fx = new Spore(world, x, y, z, this.random.nextGaussian() * 1.0E-6F, this.random.nextGaussian() * 1.0E-4F,
                    this.random.nextGaussian() * 1.0E-6F);
                fx.setRBGColorF(0.9F, 0.4F, 0.5F);
                break;
            case "warped_spore":
                fx = new Spore(world, x, y, z, 0.0D, this.random.nextFloat() * -1.9 * this.random.nextFloat() * 0.1, 0.0D);
                fx.setRBGColorF(0.1F, 0.1F, 0.3F);
                break;
            default:
                return;
        }
        mc.effectRenderer.addEffect(fx);
    }

    /** 26.3's Particle.tick with its friction, gravity and physics (1.7.10's EntityFX has them fixed). */
    private abstract static class Particle26 extends EntityFX {

        float friction = 0.98F;
        boolean speedUpWhenYMotionIsBlocked;

        Particle26(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z, xa, ya, za);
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
            double y0 = this.posY;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.speedUpWhenYMotionIsBlocked && this.posY == y0) {
                this.motionX *= 1.1D;
                this.motionZ *= 1.1D;
            }
            this.motionX *= this.friction;
            this.motionY *= this.friction;
            this.motionZ *= this.friction;
            if (this.onGround) {
                this.motionX *= 0.7D;
                this.motionZ *= 0.7D;
            }
        }
    }

    /** BaseAshSmokeParticle as AshParticle and WhiteAshParticle make it (direction 0.1, -0.1, 0.1, lifetime 20). */
    private static final class Ash extends Particle26 {

        Ash(World world, double x, double y, double z, double xa, double ya, double za, float colorRandom, float gravity) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.friction = 0.96F;
            this.particleGravity = gravity;
            this.speedUpWhenYMotionIsBlocked = true;
            this.motionX = this.motionX * 0.1F + xa;
            this.motionY = this.motionY * -0.1F + ya;
            this.motionZ = this.motionZ * 0.1F + za;
            float col = this.rand.nextFloat() * colorRandom;
            setRBGColorF(col, col, col);
            this.particleScale *= 0.75F;
            this.particleMaxAge = Math.max((int) (20 / (this.rand.nextFloat() * 0.8D + 0.2D)), 1);
            this.noClip = true;
        }

        /** getQuadSize: grows over the first 32nd of its life. */
        @Override
        public void renderParticle(Tessellator tessellator, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            float scale = this.particleScale;
            this.particleScale = scale * MathHelper.clamp_float((this.particleAge + partial) / this.particleMaxAge * 32.0F, 0.0F, 1.0F);
            super.renderParticle(tessellator, partial, rx, rxz, rz, ryz, rxy);
            this.particleScale = scale;
        }
    }

    /** SuspendedParticle (its spore providers): an eighth lower, small, no gravity nor friction. */
    private static final class Spore extends Particle26 {

        Spore(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y - 0.125D, z, xa, ya, za);
            setSize(0.01F, 0.01F);
            this.particleScale *= this.rand.nextFloat() * 0.6F + 0.6F;
            this.particleMaxAge = (int) (16.0D / (this.rand.nextFloat() * 0.8D + 0.2D));
            this.noClip = true;
            this.friction = 1.0F;
            this.particleGravity = 0.0F;
        }
    }
}
