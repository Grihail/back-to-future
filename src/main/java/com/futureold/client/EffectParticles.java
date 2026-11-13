package com.futureold.client;

import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityBreakingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.Potions;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 26.3's particles of potions and of the things around them, with its sprites: a thrown potion's splash (level events
 * 2002 and 2007, with its sound), the dragon's breath (DragonBreathParticle; 2006, the fireball's burst), the chorus
 * fruit's teleport (2017 and the eater's 46), and the golden dandelion's glints (SimpleVerticalParticle, AgeableMob's
 * makeAgeLockedParticle: one each 2 ticks for 2 s over the baby). The server sends them as the mod's level events
 * (Potions, drawn through MixinRenderGlobal) and, for the glints, a message.
 */
public final class EffectParticles {

    private static final ResourceLocation GLINT = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/glint.png");
    private static final ResourceLocation NAUTILUS = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/particle/nautilus.png");
    private static final ResourceLocation[] BREATH = new ResourceLocation[3];
    /** The end rod's sprites, as particles/end_rod.json lists them (glitter_7 to glitter_0). */
    private static final ResourceLocation[] GLITTER = new ResourceLocation[8];

    static {
        for (int i = 0; i < BREATH.length; i++) {
            BREATH[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/generic_" + (5 + i) + ".png");
        }
        for (int i = 0; i < GLITTER.length; i++) {
            GLITTER[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/glitter_" + (7 - i) + ".png");
        }
    }

    /** The babies showing their lock: entity id -> ticks left (negative: locked, its glints falling). */
    private static final Map<Integer, Integer> LOCKS = new ConcurrentHashMap<>();

    static void ageLock(int entity, boolean locked) {
        LOCKS.put(entity, locked ? -40 : 40);
    }

    static void dragonBreath(World world, double x, double y, double z, double vx, double vy, double vz, float power) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new DragonBreath(world, x, y, z, vx, vy, vz, power));
    }

    static void reversePortal(World world, double x, double y, double z, double vx, double vy, double vz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new ReversePortal(world, x, y, z, vx, vy, vz));
    }

    /**
     * ReversePortalParticle (a PortalParticle): purple, of the generic sprites (1.7.10's particle sheet, as its
     * portal particle), 1.5 times a portal particle's size shrinking with age, moving by its speed times its age's part,
     * 60-61 ticks; it lights itself up as it ages (getLightCoords).
     */
    private static final class ReversePortal extends net.minecraft.client.particle.EntityFX {

        ReversePortal(World world, double x, double y, double z, double vx, double vy, double vz) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = vx;
            this.motionY = vy;
            this.motionZ = vz;
            this.posX = this.prevPosX = x;
            this.posY = this.prevPosY = y;
            this.posZ = this.prevPosZ = z;
            this.particleScale = (this.rand.nextFloat() * 0.2F + 0.5F) * 1.5F;
            float br = this.rand.nextFloat() * 0.6F + 0.4F;
            this.particleRed = br * 0.9F;
            this.particleGreen = br * 0.3F;
            this.particleBlue = br;
            this.particleMaxAge = (int) (this.rand.nextFloat() * 2.0F) + 60;
            this.noClip = true;
            setParticleTextureIndex(this.rand.nextInt(8));
        }

        @Override
        public void renderParticle(net.minecraft.client.renderer.Tessellator t, float partial, float rx, float rxz,
            float rz, float ryz, float rxy) {
            float scale = this.particleScale;
            this.particleScale = scale * (1.0F - (this.particleAge + partial) / (this.particleMaxAge * 1.5F));
            super.renderParticle(t, partial, rx, rxz, rz, ryz, rxy);
            this.particleScale = scale;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            int light = super.getBrightnessForRender(partial);
            float f = (float) this.particleAge / this.particleMaxAge;
            f *= f;
            f *= f;
            int block = Math.min(240, (light & 255) + (int) (f * 15.0F * 16.0F));
            return light & 0xFFFF0000 | block;
        }

        @Override
        public float getBrightness(float partial) {
            float f = (float) this.particleAge / this.particleMaxAge;
            f *= f;
            f *= f;
            return Math.min(1.0F, super.getBrightness(partial) * (1.0F - f) + f);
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
            float part = (float) this.particleAge / this.particleMaxAge;
            this.posX += this.motionX * part;
            this.posY += this.motionY * part;
            this.posZ += this.motionZ * part;
        }
    }

    static void firefly(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new Firefly(world, x, y, z));
    }

    static void nautilus(World world, double x, double y, double z, double dx, double dy, double dz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new FlyTowardsPosition(world, x, y, z, dx, dy, dz));
    }

    /** GustSeedParticle.Provider: GUST_EMITTER_LARGE (3 across, 7 ticks, each tick) or SMALL (1, 3, each third). */
    static void gustEmitter(World world, double x, double y, double z, boolean large) {
        Minecraft.getMinecraft().effectRenderer
            .addEffect(large ? new GustSeed(world, x, y, z, 3.0D, 7, 0) : new GustSeed(world, x, y, z, 1.0D, 3, 2));
    }

    static void endRod(World world, double x, double y, double z, double vx, double vy, double vz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new EndRod(world, x, y, z, vx, vy, vz));
    }

    /**
     * The mod's global events (MixinRenderGlobal.broadcastSound): 1038, END_PORTAL_SPAWN, heard 2 blocks from the
     * camera on its way to the portal. Whether it was one.
     */
    public static boolean globalEvent(World world, int type, int x, int y, int z) {
        if (type != 1038) {
            return false;
        }
        net.minecraft.entity.EntityLivingBase camera = Minecraft.getMinecraft().renderViewEntity;
        if (camera != null) {
            double dx = x + 0.5D - camera.posX, dy = y + 0.5D - camera.posY, dz = z + 0.5D - camera.posZ;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double sx = camera.posX, sy = camera.posY, sz = camera.posZ;
            if (d > 0.0D) {
                sx += dx / d * 2.0D;
                sy += dy / d * 2.0D;
                sz += dz / d * 2.0D;
            }
            world.playSound(sx, sy, sz, FutureOld.MOD_ID + ":block.end_portal.spawn", 1.0F, 1.0F, false);
        }
        return true;
    }

    /** The mod's level events (MixinRenderGlobal): whether it was one. */
    public static boolean levelEvent(World world, int type, int x, int y, int z, int data) {
        Random random = world.rand;
        switch (type) {
            case Potions.SPLASH:
            case Potions.INSTANT_SPLASH:
                splash(world, type == Potions.INSTANT_SPLASH ? "instantSpell" : "spell", x, y, z, data, random);
                world.playSound(
                    x + 0.5D,
                    y + 0.5D,
                    z + 0.5D,
                    FutureOld.MOD_ID + ":entity.splash_potion.break",
                    1.0F,
                    random.nextFloat() * 0.1F + 0.9F,
                    false);
                return true;
            case Potions.DRAGON_BREATH:
                for (int i = 0; i < 200; i++) {
                    float dist = random.nextFloat() * 4.0F;
                    float angle = random.nextFloat() * (float) (Math.PI * 2);
                    double vx = MathHelper.cos(angle) * dist;
                    double vy = 0.01D + random.nextDouble() * 0.5D;
                    double vz = MathHelper.sin(angle) * dist;
                    dragonBreath(world, x + vx * 0.1D, y + 0.3D, z + vz * 0.1D, vx, vy, vz, dist);
                }
                if (data == 1) {
                    world.playSound(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        FutureOld.MOD_ID + ":entity.dragon_fireball.explode",
                        1.0F,
                        random.nextFloat() * 0.1F + 0.9F,
                        false);
                }
                return true;
            case Potions.TELEPORT:
                teleport(world, x, y, z, data, random);
                return true;
            case Potions.SHULKER_TELEPORT:
                singleBlockTeleportationParticles(
                    world,
                    x,
                    y,
                    z,
                    x + (data >> 16 & 255) - 8,
                    y + (data >> 8 & 255) - 8,
                    z + (data & 255) - 8,
                    random);
                return true;
            case com.futureold.block.BlockBrushable.BRUSHING_DONE: {
                // The brushing's sound (the block's), the breaking's pieces
                net.minecraft.block.Block b = net.minecraft.block.Block.getBlockById(data & 4095);
                if (b instanceof com.futureold.block.BlockBrushable) {
                    world.playSound(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        ((com.futureold.block.BlockBrushable) b).brushSound(),
                        1.0F,
                        1.0F,
                        false);
                }
                Minecraft.getMinecraft().effectRenderer.addBlockDestroyEffects(x, y, z, b, data >> 12 & 255);
                return true;
            }
            case com.futureold.block.BlockSnifferEgg.EGG_CRACK:
                eggCrack(world, x, y, z, random);
                return true;
            case com.futureold.block.BlockDecoratedPot.DUST_PLUME:
                for (int i = 0; i < 7; i++) {
                    Minecraft.getMinecraft().effectRenderer.addEffect(new DustPlume(world, x + 0.5D, y + 1.2D, z + 0.5D));
                }
                return true;
            case 2001:
                return potShatters(world, x, y, z, data);
            case 1503:
                // END_PORTAL_FRAME_FILL: its sound and 16 smoke over the eye
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.end_portal_frame.fill", 1.0F,
                    1.0F, false);
                for (int i = 0; i < 16; i++) {
                    world.spawnParticle(
                        "smoke",
                        x + (5.0D + random.nextDouble() * 6.0D) / 16.0D,
                        y + 0.8125D,
                        z + (5.0D + random.nextDouble() * 6.0D) / 16.0D,
                        0.0D,
                        0.0D,
                        0.0D);
                }
                return true;
            case com.futureold.entity.EntityPhantom.BITE:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":entity.phantom.bite", 0.3F,
                    random.nextFloat() * 0.1F + 0.9F, false);
                return true;
            case com.futureold.entity.DragonFight.GROWL:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":entity.ender_dragon.growl", 64.0F,
                    0.8F + random.nextFloat() * 0.3F, false);
                return true;
            case com.futureold.block.Jukebox.NOTE:
                // JukeboxSongPlayer.spawnMusicParticles: a note 1.2 over the jukebox's middle, its color random
                world.spawnParticle("note", x + 0.5D, y + 1.2D, z + 0.5D, data / 24.0D, 0.0D, 0.0D);
                return true;
            case com.futureold.entity.WardenAi.SONIC_BOOM_RING:
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new SonicBoom(
                        world,
                        x + (data >> 20 & 1023) / 1023.0D,
                        y + (data >> 10 & 1023) / 1023.0D,
                        z + (data & 1023) / 1023.0D));
                return true;
            default:
                return false;
        }
    }

    /**
     * A decorated pot broken cracked (SoundType.DECORATED_POT_CRACKED): the shatter sound for its break. Others'
     * breakings come cracked from the server; the player's own is told by the tool it breaks with.
     */
    private static boolean potShatters(World world, int x, int y, int z, int data) {
        net.minecraft.block.Block b = net.minecraft.block.Block.getBlockById(data & 4095);
        if (!(b instanceof com.futureold.block.BlockDecoratedPot)) {
            return false;
        }
        int meta = data >> 12 & 255;
        Minecraft mc = Minecraft.getMinecraft();
        boolean mine = mc.thePlayer != null && mc.objectMouseOver != null
            && mc.objectMouseOver.typeOfHit == net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK
            && mc.objectMouseOver.blockX == x
            && mc.objectMouseOver.blockY == y
            && mc.objectMouseOver.blockZ == z
            && com.futureold.block.BlockDecoratedPot.shatters(mc.thePlayer);
        if ((meta & com.futureold.block.BlockDecoratedPot.CRACKED) == 0 && !mine) {
            return false;
        }
        world.playSound(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.decorated_pot.shatter",
            (b.stepSound.getVolume() + 1.0F) / 2.0F,
            b.stepSound.getPitch() * 0.8F,
            false);
        mc.effectRenderer.addBlockDestroyEffects(x, y, z, b, meta);
        return true;
    }

    /**
     * DustPlumeParticle (a BaseAshSmokeParticle): rising grey dust of the smoke's sprites (generic_7 to _0 by age),
     * 0.75 of a particle's size growing in, 7 ticks / (0.2..1), its gravity and drag lessening each tick.
     */
    private static final class DustPlume extends net.minecraft.client.particle.EntityFX {

        private float gravity = 0.5F;
        private float friction = 0.96F;

        DustPlume(World world, double x, double y, double z) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX *= 0.7D;
            this.motionY = this.motionY * 0.6D + 0.15D;
            this.motionZ *= 0.7D;
            float shift = this.rand.nextFloat() * 0.2F;
            this.particleRed = (12235202 >> 16 & 255) / 255.0F - shift;
            this.particleGreen = (12235202 >> 8 & 255) / 255.0F - shift;
            this.particleBlue = (12235202 & 255) / 255.0F - shift;
            this.particleScale *= 0.75F;
            this.particleMaxAge = Math.max(1, (int) (7.0D / (this.rand.nextFloat() * 0.8D + 0.2D)));
            this.noClip = true;
            setParticleTextureIndex(7);
        }

        @Override
        public void onUpdate() {
            this.gravity *= 0.88F;
            this.friction *= 0.92F;
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) {
                setDead();
                return;
            }
            setParticleTextureIndex(7 - this.particleAge * 8 / this.particleMaxAge);
            this.motionY -= 0.04D * this.gravity;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= this.friction;
            this.motionY *= this.friction;
            this.motionZ *= this.friction;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            float base = this.particleScale;
            this.particleScale = base * MathHelper.clamp_float((this.particleAge + partial) / this.particleMaxAge * 32.0F,
                0.0F, 1.0F);
            super.renderParticle(t, partial, rx, rxz, rz, ryz, rxy);
            this.particleScale = base;
        }
    }

    /** potionSplashParticles: 8 bits of a splash bottle, 100 of the potion's color going out. */
    private static void splash(World world, String particle, int x, int y, int z, int color, Random random) {
        double px = x + 0.5D;
        double pz = z + 0.5D;
        for (int i = 0; i < 8; i++) {
            Minecraft.getMinecraft().effectRenderer.addEffect(
                new EntityBreakingFX(
                    world,
                    px,
                    y,
                    pz,
                    random.nextGaussian() * 0.15D,
                    random.nextDouble() * 0.2D,
                    random.nextGaussian() * 0.15D,
                    Items.potionitem,
                    16384));
        }
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        for (int i = 0; i < 100; i++) {
            double dist = random.nextDouble() * 4.0D;
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double vx = Math.cos(angle) * dist;
            double vy = 0.01D + random.nextDouble() * 0.5D;
            double vz = Math.sin(angle) * dist;
            EntityFX fx = Minecraft.getMinecraft().renderGlobal
                .doSpawnParticle(particle, px + vx * 0.1D, y + 0.3D, pz + vz * 0.1D, vx, vy, vz);
            if (fx != null) {
                float bright = 0.75F + random.nextFloat() * 0.25F;
                fx.setRBGColorF(r * bright, g * bright, b * bright);
                fx.multiplyVelocity((float) dist);
            }
        }
    }

    /** singleBlockTeleportationParticles from the old place to the new, and the eater's own (entity event 46). */
    private static void teleport(World world, int x, int y, int z, int data, Random random) {
        int tx = x + (data >> 16 & 255) - 127;
        int ty = y + (data >> 8 & 255) - 127;
        int tz = z + (data & 255) - 127;
        singleBlockTeleportationParticles(world, x, y, z, tx, ty, tz, random);
        // A player's size, from where it was to where it is (it is the eater's)
        for (int i = 0; i < 128; i++) {
            double d = i / 127.0D;
            world.spawnParticle(
                "portal",
                x + 0.5D + (tx - x) * d + (random.nextDouble() - 0.5D) * 0.6D * 2.0D,
                y + (ty - y) * d + random.nextDouble() * 1.8D,
                z + 0.5D + (tz - z) * d + (random.nextDouble() - 0.5D) * 0.6D * 2.0D,
                (random.nextFloat() - 0.5F) * 0.2F,
                (random.nextFloat() - 0.5F) * 0.2F,
                (random.nextFloat() - 0.5F) * 0.2F);
        }
    }

    /** singleBlockTeleportationParticles: 128 portal particles along the way between two blocks. */
    private static void singleBlockTeleportationParticles(World world, int x, int y, int z, int tx, int ty, int tz,
        Random random) {
        for (int i = 0; i < 128; i++) {
            double d = random.nextDouble();
            float vx = (random.nextFloat() - 0.5F) * 0.2F;
            float vy = (random.nextFloat() - 0.5F) * 0.2F;
            float vz = (random.nextFloat() - 0.5F) * 0.2F;
            world.spawnParticle(
                "portal",
                tx + (x - tx) * d + (random.nextDouble() - 0.5D) + 0.5D,
                ty + (y - ty) * d + random.nextDouble() - 0.5D,
                tz + (z - tz) * d + (random.nextDouble() - 0.5D) + 0.5D,
                vx,
                vy,
                vz);
        }
    }

    /** The glints over the babies whose lock just changed. */
    public static final class Ticks {

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            World world = Minecraft.getMinecraft().theWorld;
            if (event.phase != TickEvent.Phase.END || world == null
                || LOCKS.isEmpty()
                || Minecraft.getMinecraft()
                    .isGamePaused()) {
                return;
            }
            for (Iterator<Map.Entry<Integer, Integer>> it = LOCKS.entrySet()
                .iterator(); it.hasNext();) {
                Map.Entry<Integer, Integer> e = it.next();
                int left = e.getValue();
                boolean locked = left < 0;
                left = Math.abs(left);
                Entity mob = world.getEntityByID(e.getKey());
                if (mob == null || left <= 0) {
                    it.remove();
                    continue;
                }
                if (left % 2 == 0) {
                    double px = mob.posX + mob.width * (2.0D * world.rand.nextDouble() - 1.0D);
                    double py = mob.boundingBox.minY + mob.height * (2.0D * world.rand.nextDouble() - 1.0D) * 0.2D
                        + mob.height
                        + (locked ? 0.2D : 0.0D);
                    double pz = mob.posZ + mob.width * (2.0D * world.rand.nextDouble() - 1.0D);
                    Minecraft.getMinecraft().effectRenderer.addEffect(new Glint(world, px, py, pz, !locked));
                }
                left--;
                e.setValue(locked ? -left : left);
            }
        }
    }

    // ------------------------------------------------------------------ the particles

    /** A particle with its own texture, facing the camera, colored. */
    private abstract static class Own extends EntityFX {

        Own(World world, double x, double y, double z) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionY = this.motionZ = 0.0D;
        }

        @Override
        public int getFXLayer() {
            return 3;
        }

        abstract ResourceLocation texture();

        float size(float partial) {
            return 0.1F * this.particleScale;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(texture());
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            // Drawn among the lit particles, where vanilla leaves the items' lighting on: a flat quad would be shaded
            // by it, darker than 26.3's; blended as 26.3's translucent ones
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

    /** GustSeedParticle: unseen; every (delay + 1) ticks of its life three gusts about it, spread by the scale. */
    private static final class GustSeed extends EntityFX {

        private final double scale;
        private final int tickDelayInBetween;

        GustSeed(World world, double x, double y, double z, double scale, int lifetime, int tickDelayInBetween) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionY = this.motionZ = 0.0D;
            this.scale = scale;
            this.particleMaxAge = lifetime;
            this.tickDelayInBetween = tickDelayInBetween;
        }

        @Override
        public void onUpdate() {
            if (this.particleAge % (this.tickDelayInBetween + 1) == 0) {
                for (int i = 0; i < 3; i++) {
                    double x = this.posX + (this.rand.nextDouble() - this.rand.nextDouble()) * this.scale;
                    double y = this.posY + (this.rand.nextDouble() - this.rand.nextDouble()) * this.scale;
                    double z = this.posZ + (this.rand.nextDouble() - this.rand.nextDouble()) * this.scale;
                    Minecraft.getMinecraft().effectRenderer.addEffect(new Gust(this.worldObj, x, y, z));
                }
            }
            if (this.particleAge++ == this.particleMaxAge) {
                setDead();
            }
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {}
    }

    /** GustParticle: 12 to 15 ticks, a quad of 1 at full light, its sprite by age (gust_0 to gust_11). */
    private static final class Gust extends Own {

        private static final ResourceLocation[] SPRITES = new ResourceLocation[12];

        static {
            for (int i = 0; i < SPRITES.length; i++) {
                SPRITES[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/gust_" + i + ".png");
            }
        }

        Gust(World world, double x, double y, double z) {
            super(world, x, y, z);
            this.particleMaxAge = 12 + this.rand.nextInt(4);
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            setSize(1.0F, 1.0F);
            this.noClip = true;
        }

        @Override
        ResourceLocation texture() {
            return SPRITES[Math.min(SPRITES.length - 1, this.particleAge * SPRITES.length / this.particleMaxAge)];
        }

        @Override
        float size(float partial) {
            return 1.0F;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return 15 << 20 | 15 << 4;
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) {
                setDead();
            }
        }
    }

    /**
     * ParticleUtils.spawnParticlesOnBlockFaces of egg crack (LevelEvent.PARTICLES_EGG_CRACK): on each face 3 to 6,
     * 0.55 off the middle, anywhere across it, moving along it by -0.5 to 0.5 each way.
     */
    private static void eggCrack(World world, int x, int y, int z, Random random) {
        int[][] faces = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
        for (int[] f : faces) {
            int n = 3 + random.nextInt(4);
            for (int i = 0; i < n; i++) {
                double sx = -0.5D + random.nextDouble(), sy = -0.5D + random.nextDouble(),
                    sz = -0.5D + random.nextDouble();
                double px = x + 0.5D + (f[0] == 0 ? -0.5D + random.nextDouble() : f[0] * 0.55D);
                double py = y + 0.5D + (f[1] == 0 ? -0.5D + random.nextDouble() : f[1] * 0.55D);
                double pz = z + 0.5D + (f[2] == 0 ? -0.5D + random.nextDouble() : f[2] * 0.55D);
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new EggCrack(
                        world,
                        px,
                        py,
                        pz,
                        f[0] == 0 ? sx : 0.0D,
                        f[1] == 0 ? sy : 0.0D,
                        f[2] == 0 ? sz : 0.0D));
            }
        }
    }

    /**
     * SuspendedTownParticle of EggCrackProvider: the glint sprite, white, 0.5 to 1.1 of a particle's size; the speed
     * given spread as a particle's (Particle's constructor) and slowed to 0.02 of it, then by 0.99 a tick, through
     * blocks and without gravity, for 20 / (0.2..1) ticks.
     */
    private static final class EggCrack extends Own {

        EggCrack(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z);
            double vx = xa + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
            double vy = ya + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
            double vz = za + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
            double speed = (this.rand.nextFloat() + this.rand.nextFloat() + 1.0F) * 0.15F;
            double dd = Math.sqrt(vx * vx + vy * vy + vz * vz);
            this.motionX = vx / dd * speed * 0.4F * 0.02F;
            this.motionY = (vy / dd * speed * 0.4F + 0.1F) * 0.02F;
            this.motionZ = vz / dd * speed * 0.4F * 0.02F;
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            setSize(0.02F, 0.02F);
            this.particleScale *= this.rand.nextFloat() * 0.6F + 0.5F;
            this.particleMaxAge = (int) (20.0D / (this.rand.nextFloat() * 0.8D + 0.2D));
        }

        @Override
        ResourceLocation texture() {
            return GLINT;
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
            this.posX += this.motionX;
            this.posY += this.motionY;
            this.posZ += this.motionZ;
            this.motionX *= 0.99D;
            this.motionY *= 0.99D;
            this.motionZ *= 0.99D;
        }
    }

    /** SimpleVerticalParticle: no gravity, rising (reset) or falling (pause) 0.03 a tick for 8 ticks. */
    private static final class Glint extends Own {

        Glint(World world, double x, double y, double z, boolean upwards) {
            super(world, x, y, z);
            this.particleGravity = 0.0F;
            this.motionY = upwards ? 0.03D : -0.03D;
            this.particleScale *= this.rand.nextFloat() * 0.6F + 0.5F;
            this.particleMaxAge = 8;
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
        }

        @Override
        ResourceLocation texture() {
            return GLINT;
        }
    }

    /**
     * SonicBoomParticle (a HugeExplosionParticle): 16 ticks, its sprite by age, 1.5 across, a grey of 0.4 to 1,
     * fully lit.
     */
    private static final class SonicBoom extends Own {

        private static final ResourceLocation[] SPRITES = new ResourceLocation[16];

        static {
            for (int i = 0; i < SPRITES.length; i++) {
                SPRITES[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/sonic_boom_" + i + ".png");
            }
        }

        SonicBoom(World world, double x, double y, double z) {
            super(world, x, y, z);
            this.particleMaxAge = 16;
            float col = this.rand.nextFloat() * 0.6F + 0.4F;
            this.particleRed = this.particleGreen = this.particleBlue = col;
            this.noClip = true;
        }

        @Override
        ResourceLocation texture() {
            return SPRITES[Math.min(SPRITES.length - 1, this.particleAge * SPRITES.length / this.particleMaxAge)];
        }

        @Override
        float size(float partial) {
            return 1.5F;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return 15 << 20 | 15 << 4;
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) {
                setDead();
            }
        }
    }

    /**
     * FireflyParticle: 10 to 15 s, three quarters the size, drifting (a new random way now and then), slowed by 0.96
     * a tick, gone in a block; it fades in and out, and so does its light.
     */
    private static final class Firefly extends Own {

        private static final ResourceLocation TEXTURE = new ResourceLocation(
            FutureOld.MOD_ID,
            "textures/particle/firefly.png");

        Firefly(World world, double x, double y, double z) {
            super(world, x, y, z);
            this.particleScale *= 0.75F;
            this.particleMaxAge = 200 + this.rand.nextInt(101);
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            this.particleAlpha = 0.0F;
        }

        @Override
        ResourceLocation texture() {
            return TEXTURE;
        }

        private float progress(float age) {
            return Math.max(0.0F, Math.min(1.0F, age / this.particleMaxAge));
        }

        private static float fade(float p, float in, float out) {
            return p >= 1.0F - in ? (1.0F - p) / in : p <= out ? p / out : 1.0F;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return (int) (255.0F * fade(progress(this.particleAge + partial), 0.1F, 0.3F));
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
            double oy = this.motionY;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (oy != this.motionY && this.motionY == 0.0D) {
                // speedUpWhenYMotionIsBlocked
                this.motionX *= 1.1D;
                this.motionZ *= 1.1D;
            }
            this.motionX *= 0.96D;
            this.motionY *= 0.96D;
            this.motionZ *= 0.96D;
            if (this.onGround) {
                this.motionX *= 0.7D;
                this.motionZ *= 0.7D;
            }
            if (!this.worldObj.isAirBlock(
                net.minecraft.util.MathHelper.floor_double(this.posX),
                net.minecraft.util.MathHelper.floor_double(this.posY),
                net.minecraft.util.MathHelper.floor_double(this.posZ))) {
                setDead();
                return;
            }
            this.particleAlpha = fade(progress(this.particleAge), 0.3F, 0.5F);
            if (this.rand.nextFloat() > 0.95F || this.particleAge == 1) {
                this.motionX = -0.05F + 0.1F * this.rand.nextFloat();
                this.motionY = -0.05F + 0.1F * this.rand.nextFloat();
                this.motionZ = -0.05F + 0.1F * this.rand.nextFloat();
            }
        }
    }

    /**
     * EndRodParticle (SimpleAnimatedParticle): 3 to 3.6 s, three quarters the size, falling a little (gravity 0.0125),
     * slowing by 0.91 a tick, through blocks, fully lit; its sprite by age, and past half its life fading out toward
     * 0xF2DEC9.
     */
    /**
     * FlyTowardsPositionParticle of the nautilus sprite (ParticleTypes.NAUTILUS, a conduit's): from (x, y, z) + d to
     * (x, y, z) over 30 to 39 ticks, dropping 1.2 at the end; grey-blue, lit up the more the older (its block light).
     */
    private static final class FlyTowardsPosition extends Own {

        private final double xStart;
        private final double yStart;
        private final double zStart;
        private final double xd;
        private final double yd;
        private final double zd;

        FlyTowardsPosition(World world, double x, double y, double z, double xd, double yd, double zd) {
            super(world, x, y, z);
            this.xd = xd;
            this.yd = yd;
            this.zd = zd;
            this.xStart = x;
            this.yStart = y;
            this.zStart = z;
            this.prevPosX = this.posX = x + xd;
            this.prevPosY = this.posY = y + yd;
            this.prevPosZ = this.posZ = z + zd;
            this.particleScale = this.rand.nextFloat() * 0.5F + 0.2F;
            float br = this.rand.nextFloat() * 0.6F + 0.4F;
            this.particleRed = 0.9F * br;
            this.particleGreen = 0.9F * br;
            this.particleBlue = br;
            this.noClip = true;
            this.particleMaxAge = (int) (this.rand.nextFloat() * 10.0F) + 30;
        }

        @Override
        ResourceLocation texture() {
            return NAUTILUS;
        }

        /** LightCoordsUtil.addSmoothBlockEmission: the block light raised by (age / lifetime)^4. */
        @Override
        public int getBrightnessForRender(float partial) {
            int light = super.getBrightnessForRender(partial);
            float b = (float) this.particleAge / this.particleMaxAge;
            b *= b;
            b *= b;
            int block = light & 0xFFFF;
            block = Math.min(240, block + (int) (b * 15.0F * 16.0F));
            return light & 0xFFFF0000 | block;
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
            float pos = (float) this.particleAge / this.particleMaxAge;
            pos = 1.0F - pos;
            float pp = 1.0F - pos;
            pp *= pp;
            pp *= pp;
            this.posX = this.xStart + this.xd * pos;
            this.posY = this.yStart + this.yd * pos - pp * 1.2F;
            this.posZ = this.zStart + this.zd * pos;
        }
    }

    private static final class EndRod extends Own {

        private static final float FADE_R = 0xF2 / 255.0F;
        private static final float FADE_G = 0xDE / 255.0F;
        private static final float FADE_B = 0xC9 / 255.0F;

        EndRod(World world, double x, double y, double z, double vx, double vy, double vz) {
            super(world, x, y, z);
            this.motionX = vx;
            this.motionY = vy;
            this.motionZ = vz;
            this.particleGravity = 0.0125F;
            this.particleScale *= 0.75F;
            this.particleMaxAge = 60 + this.rand.nextInt(12);
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            this.noClip = true;
        }

        @Override
        ResourceLocation texture() {
            return GLITTER[this.particleAge * (GLITTER.length - 1) / this.particleMaxAge];
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return 15 << 20 | 15 << 4;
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
            // move: the box only, no collision
            this.boundingBox.offset(this.motionX, this.motionY, this.motionZ);
            this.posX = (this.boundingBox.minX + this.boundingBox.maxX) / 2.0D;
            this.posY = this.boundingBox.minY;
            this.posZ = (this.boundingBox.minZ + this.boundingBox.maxZ) / 2.0D;
            this.motionX *= 0.91D;
            this.motionY *= 0.91D;
            this.motionZ *= 0.91D;
            if (this.particleAge > this.particleMaxAge / 2) {
                this.particleAlpha = 1.0F - ((float) this.particleAge - this.particleMaxAge / 2) / this.particleMaxAge;
                this.particleRed += (FADE_R - this.particleRed) * 0.2F;
                this.particleGreen += (FADE_G - this.particleGreen) * 0.2F;
                this.particleBlue += (FADE_B - this.particleBlue) * 0.2F;
            }
        }
    }

    /**
     * DragonBreathParticle: purple, three quarters the size, growing in at first, slowing by 0.96 a tick; on the ground
     * it rises slowly; its sprite by age (generic_5 to 7). Its power sets its speed out (Particle.setPower).
     */
    private static final class DragonBreath extends Own {

        private boolean hitGround;

        DragonBreath(World world, double x, double y, double z, double vx, double vy, double vz, float power) {
            super(world, x, y, z);
            this.motionX = vx * power;
            this.motionY = (vy - 0.1D) * power + 0.1D;
            this.motionZ = vz * power;
            this.particleRed = 0.7176471F + this.rand.nextFloat() * (0.8745098F - 0.7176471F);
            this.particleGreen = 0.0F;
            this.particleBlue = 0.8235294F + this.rand.nextFloat() * (0.9764706F - 0.8235294F);
            this.particleScale *= 0.75F;
            this.particleMaxAge = (int) (20.0D / (this.rand.nextFloat() * 0.8D + 0.2D));
            this.noClip = true;
        }

        @Override
        ResourceLocation texture() {
            return BREATH[Math.min(BREATH.length - 1, this.particleAge * (BREATH.length - 1) / this.particleMaxAge)];
        }

        @Override
        float size(float partial) {
            return super.size(partial)
                * MathHelper.clamp_float((this.particleAge + partial) / this.particleMaxAge * 32.0F, 0.0F, 1.0F);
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
            if (this.onGround) {
                this.motionY = 0.0D;
                this.hitGround = true;
            }
            if (this.hitGround) {
                this.motionY += 0.002D;
            }
            double y0 = this.posY;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.posY == y0) {
                this.motionX *= 1.1D;
                this.motionZ *= 1.1D;
            }
            this.motionX *= 0.96D;
            this.motionZ *= 0.96D;
            if (this.hitGround) {
                this.motionY *= 0.96D;
            }
        }
    }

}
