package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockPotentSulfur;

/** Potent sulfur particles: bubbles, noxious gas and the geyser. */
public final class SulfurParticles {

    private SulfurParticles() {}

    private static final Random RANDOM = new Random();
    private static final ResourceLocation[] BUBBLE = frames("bubble_white", 0);
    private static final ResourceLocation[] GAS = frames("noxious_gas", 8);
    private static final ResourceLocation[] BASE = frames("geyser_base", 8);
    private static final ResourceLocation[] POOF = frames("geyser_poof", 8);
    private static final ResourceLocation[] PLUME = frames("geyser_plume", 8);

    private static ResourceLocation[] frames(String name, int count) {
        if (count == 0) {
            return new ResourceLocation[] {
                new ResourceLocation(FutureOld.MOD_ID, "textures/particle/" + name + ".png") };
        }
        ResourceLocation[] out = new ResourceLocation[count];
        for (int i = 0; i < count; i++) {
            out[i] = new ResourceLocation(FutureOld.MOD_ID, String.format("textures/particle/%s_%02d.png", name, i + 1));
        }
        return out;
    }

    /** Adds a particle, thinned by the particle setting and distance to the camera. */
    private static void add(EntityFX fx, boolean alwaysVisible, boolean overrideLimiter) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!overrideLimiter) {
            int level = mc.gameSettings.particleSetting;
            if (alwaysVisible && level == 2 && RANDOM.nextInt(10) == 0) {
                level = 1;
            }
            if (level == 1 && RANDOM.nextInt(3) == 0) {
                level = 2;
            }
            if (mc.renderViewEntity == null || mc.renderViewEntity.getDistanceSq(fx.posX, fx.posY, fx.posZ) > 1024.0D
                || level == 2) {
                return;
            }
        }
        mc.effectRenderer.addEffect(fx);
    }

    /** PotentSulfurBlock.spawnBubbleParticlesAt: addAlwaysVisibleParticle(SULFUR_BUBBLES). */
    public static void bubble(World world, double x, double y, double z) {
        add(new Bubble(world, x, y, z, 0.0D, 0.0D), true, false);
    }

    /** spawnNoxiousGasCloudParticle: addParticle(NOXIOUS_GAS_CLOUD) at the source's middle. */
    public static void gasCloud(World world, double x, double y, double z) {
        add(new GasCloud(world, x, y, z), false, false);
    }

    /** spawnGeyserParticle: addParticle(GEYSER), which overrides the limiter. */
    public static void geyser(World world, double x, double y, double z, int waterBlocks) {
        add(new Eruption(world, x, y, z, waterBlocks), false, true);
    }

    // ------------------------------------------------------------------ the particles' base

    /** Base particle with physics and a quad sprite of its own texture. */
    private abstract static class Quad extends EntityFX {

        float friction = 0.98F;
        float gravity;
        boolean speedUpWhenYMotionIsBlocked;
        boolean hasPhysics = true;
        boolean stoppedByCollision;
        float quadSize;
        ResourceLocation sprite;

        /** Particle(level, x, y, z): no motion. */
        Quad(World world, double x, double y, double z) {
            super(world, x, y, z);
            this.quadSize = 0.1F * this.particleScale;
            // 26.3's y is the bottom of its box (1.7.10's particle sits half its height lower)
            this.yOffset = 0.0F;
            setPosition(x, y, z);
        }

        /** Particle(level, x, y, z, xa, ya, za): a random motion about it, as 1.7.10's. */
        Quad(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z, xa, ya, za);
            this.quadSize = 0.1F * this.particleScale;
            // 26.3's y is the bottom of its box (1.7.10's particle sits half its height lower)
            this.yOffset = 0.0F;
            setPosition(x, y, z);
        }

        /** setSpriteFromAge. */
        void spriteFromAge(ResourceLocation[] frames) {
            if (!this.isDead) {
                this.sprite = frames[this.particleAge * (frames.length - 1) / this.particleMaxAge];
            }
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
            this.motionY -= 0.04D * this.gravity;
            move(this.motionX, this.motionY, this.motionZ);
            if (this.speedUpWhenYMotionIsBlocked && this.posY == this.prevPosY) {
                this.motionX *= 1.1D;
                this.motionZ *= 1.1D;
            }
            this.motionX *= this.friction;
            this.motionY *= this.friction;
            this.motionZ *= this.friction;
            if (this.onGround) {
                this.motionX *= 0.7F;
                this.motionZ *= 0.7F;
            }
        }

        void move(double xa, double ya, double za) {
            if (this.stoppedByCollision) {
                return;
            }
            double x0 = this.posX, y0 = this.posY, z0 = this.posZ;
            this.noClip = !(this.hasPhysics && xa * xa + ya * ya + za * za < 100.0D);
            double mx = this.motionX, my = this.motionY, mz = this.motionZ;
            moveEntity(xa, ya, za);
            this.motionX = mx;
            this.motionY = my;
            this.motionZ = mz;
            double dx = this.posX - x0, dy = this.posY - y0, dz = this.posZ - z0;
            boolean blockedY = Math.abs(dy - ya) > 1.0E-7D;
            if (Math.abs(ya) >= 1.0E-5F && Math.abs(dy) < 1.0E-5F) {
                this.stoppedByCollision = true;
            }
            this.onGround = blockedY && ya < 0.0D;
            if (Math.abs(dx - xa) > 1.0E-7D) {
                this.motionX = 0.0D;
            }
            if (Math.abs(dz - za) > 1.0E-7D) {
                this.motionZ = 0.0D;
            }
        }

        /** getQuadSize. */
        float size(float partial) {
            return this.quadSize;
        }

        @Override
        public int getFXLayer() {
            return 3;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            if (this.sprite == null) {
                return;
            }
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(this.sprite);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            // Drawn among the lit particles, where vanilla leaves the items' lighting on
            boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            float s = size(partial);
            float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partial - interpPosX);
            float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partial - interpPosY);
            float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partial - interpPosZ);
            t.startDrawingQuads();
            t.setBrightness(getBrightnessForRender(partial));
            t.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha);
            t.addVertexWithUV(x - rx * s - ryz * s, y - rxz * s, z - rz * s - rxy * s, 1, 1);
            t.addVertexWithUV(x - rx * s + ryz * s, y + rxz * s, z - rz * s + rxy * s, 1, 0);
            t.addVertexWithUV(x + rx * s + ryz * s, y + rxz * s, z + rz * s + rxy * s, 0, 0);
            t.addVertexWithUV(x + rx * s - ryz * s, y - rxz * s, z + rz * s - rxy * s, 0, 1);
            t.draw();
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            if (!blend) {
                GL11.glDisable(GL11.GL_BLEND);
            }
        }
    }

    /** NoRenderParticle: an emitter, lifetime 20. */
    private abstract static class Emitter extends Quad {

        Emitter(World world, double x, double y, double z) {
            super(world, x, y, z);
            this.particleMaxAge = 20;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {}
    }

    /** Ash-like smoke: grey, grows early, sprite by age. */
    private static class AshSmoke extends Quad {

        private final ResourceLocation[] frames;

        AshSmoke(World world, double x, double y, double z, float dirX, float dirY, float dirZ, double xa, double ya,
            double za, float scale, ResourceLocation[] frames, float colorRandom, int maxLifetime, float gravity,
            boolean hasPhysics) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.friction = 0.96F;
            this.gravity = gravity;
            this.speedUpWhenYMotionIsBlocked = true;
            this.frames = frames;
            this.motionX = this.motionX * dirX + xa;
            this.motionY = this.motionY * dirY + ya;
            this.motionZ = this.motionZ * dirZ + za;
            float col = this.rand.nextFloat() * colorRandom;
            setRBGColorF(col, col, col);
            this.quadSize *= 0.75F * scale;
            this.particleMaxAge = Math.max((int) (maxLifetime / (this.rand.nextFloat() * 0.8D + 0.2D) * scale), 1);
            this.hasPhysics = hasPhysics;
            spriteFromAge(frames);
        }

        @Override
        float size(float partial) {
            return this.quadSize
                * MathHelper.clamp_float((this.particleAge + partial) / this.particleMaxAge * 32.0F, 0.0F, 1.0F);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            spriteFromAge(this.frames);
        }
    }

    // ------------------------------------------------------------------ the particles

    /** Sulfur bubble: rises in water and pops when it leaves the water or stops. */
    private static final class Bubble extends Quad {

        private final double yStart, yEnd;
        private final float sizeStart;
        private double yPrev;

        Bubble(World world, double x, double y, double z, double xa, double za) {
            super(world, x, y, z);
            this.gravity = -0.04F;
            this.friction = 0.85F;
            setSize(0.02F, 0.02F);
            setPosition(x, y, z);
            this.motionX = xa * 0.2F + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.02F;
            this.motionZ = za * 0.2F + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.02F;
            this.sizeStart = 0.02F + 0.02F * this.rand.nextFloat();
            this.quadSize = this.sizeStart;
            this.particleMaxAge = Integer.MAX_VALUE;
            this.yStart = this.posY;
            this.yEnd = this.posY + 4.0D - 1.0D;
            this.yPrev = y;
            this.sprite = BUBBLE[0];
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            if (!this.isDead && !BlockPotentSulfur.waterSource(
                this.worldObj,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ))) {
                setDead();
            }
            if (!this.isDead && this.posY >= this.yEnd) {
                setDead();
            }
            if (!this.isDead && this.posY <= this.yPrev) {
                setDead();
            }
            this.motionX += wiggle();
            this.motionZ += wiggle();
            move(this.motionX, 0.0D, this.motionZ);
            float progress = (float) ((this.posY - this.yStart) / (this.yEnd - this.yStart));
            this.quadSize = this.sizeStart + progress * (0.15F - this.sizeStart);
            this.yPrev = this.posY;
        }

        private double wiggle() {
            return this.rand.nextFloat() * 0.003F * (this.rand.nextBoolean() ? 1 : -1) * 0.5D;
        }
    }

    /** NoxiousGasParticle: white, rising a little, fading out over the second half of its life. */
    private static final class Gas extends AshSmoke {

        private final float fadeOutStart;

        Gas(World world, double x, double y, double z) {
            super(world, x, y, z, 0.1F, 0.1F, 0.1F, 0.0D, 0.0D, 0.0D, 3.0F, GAS, 0.3F, 5, -0.02F, true);
            setRBGColorF(1.0F, 1.0F, 1.0F);
            this.particleMaxAge = (int) (6.0D / (this.rand.nextFloat() * 0.5D + 0.5D) * 3.0F);
            this.fadeOutStart = this.particleMaxAge / 2.0F;
            spriteFromAge(GAS);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            if (this.particleAge > this.fadeOutStart) {
                float since = this.particleAge - this.fadeOutStart;
                setAlphaF((this.particleMaxAge - since) / this.particleMaxAge);
            }
        }
    }

    /** NoxiousGasCloudParticle: every other tick, a gas particle where it reaches, up to 3 about the source. */
    private static final class GasCloud extends Emitter {

        GasCloud(World world, double x, double y, double z) {
            super(world, x, y, z);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            if (this.particleAge % 2 != 0) {
                return;
            }
            int sx = MathHelper.floor_double(this.posX);
            int sy = MathHelper.floor_double(this.posY);
            int sz = MathHelper.floor_double(this.posZ);
            Random r = this.rand;
            double hx = r.nextFloat() - 0.5F, hz = r.nextFloat() - 0.5F;
            double len = Math.sqrt(hx * hx + hz * hz);
            if (len < 1.0E-4D) {
                hx = hz = 0.0D;
            } else {
                hx /= len;
                hz /= len;
            }
            float distance = r.nextFloat() * 3.0F;
            double px = sx + 0.5D + hx * distance;
            double py = sy + 0.5D - 0.25D;
            double pz = sz + 0.5D + hz * distance;
            if (BlockPotentSulfur.reachedByGas(this.worldObj, sx, sy, sz, px, py, pz)) {
                add(new Gas(this.worldObj, px, py, pz), true, false);
            }
        }
    }

    /** Geyser eruption: base puffs, a water plume and poofs for a second. */
    private static final class Eruption extends Emitter {

        private final int waterBlocks;

        Eruption(World world, double x, double y, double z, int waterBlocks) {
            super(world, x, y, z);
            this.waterBlocks = waterBlocks;
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            World w = this.worldObj;
            if (this.particleAge % 2 == 0) {
                for (int i = 0; i < 2; i++) {
                    add(base(w, BASE, 1.5F), false, true);
                }
            }
            for (int i = 0; i < this.waterBlocks + 2; i++) {
                // GeyserPlumeParticle.Provider
                add(
                    new Plume(
                        w,
                        this.posX + (this.rand.nextFloat() - 0.5F) * 0.2F,
                        this.posY + this.rand.nextFloat(),
                        this.posZ + (this.rand.nextFloat() - 0.5F) * 0.2F,
                        this.waterBlocks),
                    false,
                    true);
            }
            if (this.particleAge % 10 == 0) {
                for (int i = 0; i < 20; i++) {
                    add(base(w, POOF, 2.0F), false, true);
                }
            }
        }

        /** GeyserBaseParticle.Provider: about the emitter, a little above. */
        private EntityFX base(World w, ResourceLocation[] frames, float impulse) {
            return new Base(
                w,
                this.posX + (this.rand.nextFloat() - 0.5F) * 0.5F,
                this.posY + (this.rand.nextFloat() - 0.5F) * 0.5F + 0.2F,
                this.posZ + (this.rand.nextFloat() - 0.5F) * 0.5F,
                this.waterBlocks,
                impulse,
                frames);
        }
    }

    /** GeyserBaseParticle (base and poof): a white puff bursting out and up, bigger over more water. */
    private static final class Base extends AshSmoke {

        Base(World world, double x, double y, double z, int waterBlocks, float impulseBase, ResourceLocation[] frames) {
            super(world, x, y, z, impulseBase + 0.25F * waterBlocks, impulseBase + 0.25F * waterBlocks,
                impulseBase + 0.25F * waterBlocks, 0.0D, 0.0D, 0.0D, 3.0F + 0.125F * waterBlocks, frames, 0.0F, 0, 0.0F,
                true);
            this.friction = 0.725F;
            setRBGColorF(1.0F, 1.0F, 1.0F);
            this.motionY = Math.abs(this.motionY);
            this.particleMaxAge = (int) (25.0F * (0.8F + 0.2F * world.rand.nextFloat()));
            spriteFromAge(frames);
        }
    }

    /** Geyser plume: shoots up by the water depth, slows near the top and spreads. */
    private static final class Plume extends Quad {

        private final double startY, maxY;
        private final float initialPropulsion, sprayX, sprayZ, minSize, maxSize;
        private boolean done;

        Plume(World world, double x, double y, double z, int waterBlocks) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            int plumeHeight = 5 * Math.max(1, waterBlocks);
            this.hasPhysics = true;
            this.speedUpWhenYMotionIsBlocked = true;
            this.particleMaxAge = plumeHeight * 5;
            this.motionY = 0.0D;
            this.startY = y;
            this.maxY = this.startY + plumeHeight - 1.0D;
            this.sprayX = (world.rand.nextFloat() - 0.5F) * 0.2F;
            this.sprayZ = (world.rand.nextFloat() - 0.5F) * 0.2F;
            this.friction = 1.0F;
            this.initialPropulsion = (waterBlocks == 1 ? 1.5F : 1.0F) * plumeHeight * 1.45F;
            this.gravity = -this.initialPropulsion;
            float randomized = this.quadSize * 0.75F;
            this.minSize = randomized * (2.0F + plumeHeight / 8.0F);
            this.maxSize = randomized * (3.0F + plumeHeight / 8.0F);
            this.quadSize = this.minSize;
            spriteFromAge(PLUME);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            if (!this.done && (this.motionY < 0.0D || this.posY > this.maxY || this.posY == this.prevPosY)) {
                this.particleMaxAge = Math.min(this.particleMaxAge, this.particleAge + 5);
                this.friction = 0.0F;
                this.done = true;
            }
            double linear = Math.max(0.0D, Math.min(1.0D, (this.posY - this.startY) / (this.maxY - this.startY)));
            this.gravity = this.initialPropulsion * (float) Math.pow(linear, 3.0D) * 0.12F;
            this.motionX = linear * this.sprayX;
            this.motionZ = linear * this.sprayZ;
            spriteFromAge(PLUME);
            this.quadSize = this.minSize + (float) (linear * (this.maxSize - this.minSize));
        }
    }
}
