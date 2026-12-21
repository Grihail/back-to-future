package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/** Sculk particles: vibrations, shrieker rings and the catalyst's soul. */
final class SculkParticles {

    private SculkParticles() {}

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/particle/" + name + ".png");
    }

    private static final ResourceLocation VIBRATION = tex("vibration");
    private static final ResourceLocation SHRIEK = tex("shriek");
    private static final ResourceLocation[] SOUL = new ResourceLocation[11];
    private static final ResourceLocation[] SOUL_SPEED = new ResourceLocation[11];

    static {
        for (int i = 0; i < SOUL.length; i++) {
            SOUL[i] = tex("sculk_soul_" + i);
            SOUL_SPEED[i] = tex("soul_" + i);
        }
    }

    static void vibration(World world, double fx, double fy, double fz, double tx, double ty, double tz, int ticks) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new Vibration(world, fx, fy, fz, tx, ty, tz, ticks));
    }

    /** 26.3's shriek: ten rings, one each 5 ticks. */
    static void shriek(World world, int x, int y, int z) {
        for (int i = 0; i < 10; i++) {
            Minecraft.getMinecraft().effectRenderer.addEffect(new Shriek(world, x + 0.5D, y + 0.5D, z + 0.5D, i * 5));
        }
    }

    static void soul(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new Soul(world, x, y, z));
    }

    /** 26.3's soul particle (EmissiveRisingParticle, not glowing): Soul Speed's. */
    static void soulSpeed(World world, double x, double y, double z, double xa, double ya, double za) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new SoulRising(world, x, y, z, xa, ya, za));
    }

    /** A particle drawn by itself with its own texture, facing the camera. */
    private abstract static class Own extends EntityFX {

        Own(World world, double x, double y, double z) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionY = this.motionZ = 0.0D;
            this.noClip = true;
        }

        @Override
        public int getFXLayer() {
            return 3;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return 0xF000F0;
        }

        /** The texture, and the part of it (v from, v to) drawn now. */
        abstract ResourceLocation texture();

        float v0() {
            return 0.0F;
        }

        float v1() {
            return 1.0F;
        }

        float size() {
            return 0.15F;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(texture());
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
            float s = size();
            float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partial - interpPosX);
            float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partial - interpPosY);
            float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partial - interpPosZ);
            t.startDrawingQuads();
            t.setBrightness(getBrightnessForRender(partial));
            t.setColorRGBA_F(1.0F, 1.0F, 1.0F, this.particleAlpha);
            float v0 = v0();
            float v1 = v1();
            t.addVertexWithUV(x - rx * s - ryz * s, y - rxz * s, z - rz * s - rxy * s, 1, v1);
            t.addVertexWithUV(x - rx * s + ryz * s, y + rxz * s, z - rz * s + rxy * s, 1, v0);
            t.addVertexWithUV(x + rx * s + ryz * s, y + rxz * s, z + rz * s + rxy * s, 0, v0);
            t.addVertexWithUV(x + rx * s - ryz * s, y - rxz * s, z + rz * s - rxy * s, 0, v1);
            t.draw();
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        }
    }

    /** 26.3's VibrationSignalParticle: from its source to the sensor in the ticks it takes, its sprite flickering. */
    private static final class Vibration extends Own {

        private final double fx;
        private final double fy;
        private final double fz;
        private final double tx;
        private final double ty;
        private final double tz;

        Vibration(World world, double fx, double fy, double fz, double tx, double ty, double tz, int ticks) {
            super(world, fx, fy, fz);
            this.fx = fx;
            this.fy = fy;
            this.fz = fz;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.particleMaxAge = Math.max(1, ticks);
        }

        @Override
        ResourceLocation texture() {
            return VIBRATION;
        }

        /** 7 frames of 18 by 18, one each 2 ticks. */
        @Override
        float v0() {
            return (this.particleAge / 2 % 7) / 7.0F;
        }

        @Override
        float v1() {
            return v0() + 1.0F / 7;
        }

        @Override
        float size() {
            return 0.3F;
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
            double t = (double) this.particleAge / this.particleMaxAge;
            this.posX = this.fx + (this.tx - this.fx) * t;
            this.posY = this.fy + (this.ty - this.fy) * t;
            this.posZ = this.fz + (this.tz - this.fz) * t;
        }
    }

    /** 26.3's ShriekParticle: a flat ring rising 0.1 a tick, growing and fading, after its delay. */
    private static final class Shriek extends Own {

        private int delay;

        Shriek(World world, double x, double y, double z, int delay) {
            super(world, x, y, z);
            this.delay = delay;
            this.particleMaxAge = 30;
            this.particleAlpha = 0.0F;
        }

        @Override
        ResourceLocation texture() {
            return SHRIEK;
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.delay > 0) {
                this.delay--;
                return;
            }
            if (this.particleAge++ >= this.particleMaxAge) {
                setDead();
                return;
            }
            this.posY += 0.1D;
            this.particleAlpha = 1.0F - (float) this.particleAge / this.particleMaxAge;
        }

        /** Flat, seen from above and below. */
        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            if (this.delay > 0) {
                return;
            }
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(SHRIEK);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_CULL_FACE);
            float s = 0.85F * (0.4F + (this.particleAge + partial) / this.particleMaxAge * 0.75F);
            float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partial - interpPosX);
            float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partial - interpPosY);
            float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partial - interpPosZ);
            t.startDrawingQuads();
            t.setBrightness(getBrightnessForRender(partial));
            t.setColorRGBA_F(1.0F, 1.0F, 1.0F, this.particleAlpha);
            t.addVertexWithUV(x - s, y, z - s, 0, 0);
            t.addVertexWithUV(x - s, y, z + s, 0, 1);
            t.addVertexWithUV(x + s, y, z + s, 1, 1);
            t.addVertexWithUV(x + s, y, z - s, 1, 0);
            t.draw();
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
    }

    /** 26.3's sculk soul: rising, its 11 sprites in turn. */
    private static final class Soul extends Own {

        Soul(World world, double x, double y, double z) {
            super(world, x, y, z);
            this.motionY = 0.05D;
            this.particleMaxAge = 22;
        }

        @Override
        ResourceLocation texture() {
            return SOUL[Math.min(SOUL.length - 1, this.particleAge / 2)];
        }

        @Override
        float size() {
            return 0.25F;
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
            this.posY += this.motionY;
        }
    }


    /** Rising soul particle of the sculk catalyst. */
    private static final class SoulRising extends Own {

        private final float size;

        SoulRising(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z);
            double xd = xa + (Math.random() * 2.0D - 1.0D) * 0.4D;
            double yd = ya + (Math.random() * 2.0D - 1.0D) * 0.4D;
            double zd = za + (Math.random() * 2.0D - 1.0D) * 0.4D;
            double speed = (Math.random() + Math.random() + 1.0D) * 0.15D;
            double dd = Math.sqrt(xd * xd + yd * yd + zd * zd);
            xd = xd / dd * speed * 0.4D;
            yd = yd / dd * speed * 0.4D + 0.1D;
            zd = zd / dd * speed * 0.4D;
            this.motionX = xd * 0.01D + xa;
            this.motionY = yd * 0.01D + ya;
            this.motionZ = zd * 0.01D + za;
            setPosition(
                x + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.05F,
                y + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.05F,
                z + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.05F);
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            this.particleMaxAge = (int) (8.0D / (this.rand.nextFloat() * 0.8D + 0.2D)) + 4;
            this.size = 0.1F * (this.rand.nextFloat() * 0.5F + 0.5F) * 2.0F * 1.5F;
            this.noClip = false;
        }

        @Override
        ResourceLocation texture() {
            return SOUL_SPEED[Math.min(SOUL_SPEED.length - 1, this.particleAge * (SOUL_SPEED.length - 1) / this.particleMaxAge)];
        }

        @Override
        float size() {
            return this.size;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            int x = net.minecraft.util.MathHelper.floor_double(this.posX);
            int z = net.minecraft.util.MathHelper.floor_double(this.posZ);
            if (!this.worldObj.blockExists(x, net.minecraft.util.MathHelper.floor_double(this.posY), z)) {
                return 0;
            }
            return this.worldObj.getLightBrightnessForSkyBlocks(
                x,
                net.minecraft.util.MathHelper.floor_double(this.posY),
                z,
                0);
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
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.96F;
            this.motionY *= 0.96F;
            this.motionZ *= 0.96F;
            if (this.onGround) {
                this.motionX *= 0.7F;
                this.motionZ *= 0.7F;
            }
        }
    }
}
