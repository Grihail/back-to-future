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
import com.futureold.block.BlockTrialSpawner;
import com.futureold.block.TrialSpawner;
import com.futureold.block.Vault;

/** Trial spawner particles and level events 3011-3014 and 3019-3021, with their sounds. */
final class TrialSpawnerParticles {

    private static final ResourceLocation TRIAL_OMEN = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/particle/trial_omen.png");
    private static final ResourceLocation OMINOUS_SPAWNING = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/particle/ominous_spawning.png");
    private static final ResourceLocation VAULT_CONNECTION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/particle/vault_connection.png");
    private static final ResourceLocation[][] DETECTION = new ResourceLocation[2][5];

    static {
        for (int i = 0; i < 5; i++) {
            DETECTION[0][i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/trial_spawner_detection_" + i + ".png");
            DETECTION[1][i] = new ResourceLocation(
                FutureOld.MOD_ID,
                "textures/particle/trial_spawner_detection_ominous_" + i + ".png");
        }
    }

    private TrialSpawnerParticles() {}

    /** One of the particles (TrialSpawner's kinds). */
    static void particle(World world, int kind, double x, double y, double z, double vx, double vy, double vz) {
        EntityFX fx;
        switch (kind) {
            case TrialSpawner.SMALL_FLAME:
                fx = new SmallFlame(world, x, y, z);
                fx.motionX += vx;
                fx.motionY += vy;
                fx.motionZ += vz;
                break;
            case TrialSpawner.SOUL_FIRE_FLAME:
                if (BlockTrialSpawner.soulFlame == null) {
                    return;
                }
                fx = new TorchFlame(world, x, y, z, BlockTrialSpawner.soulFlame);
                fx.motionX += vx;
                fx.motionY += vy;
                fx.motionZ += vz;
                break;
            case TrialSpawner.TRIAL_OMEN:
                fx = new Spell(world, x, y, z, vx, vy, vz, TRIAL_OMEN);
                break;
            case TrialSpawner.DETECTED_PLAYER:
            case TrialSpawner.DETECTED_PLAYER_OMINOUS:
                fx = new Detection(world, x, y, z, vx, vy, vz, kind == TrialSpawner.DETECTED_PLAYER_OMINOUS);
                break;
            case TrialSpawner.OMINOUS_SPAWNING:
                fx = new OminousSpawning(world, x, y, z, vx, vy, vz);
                break;
            case TrialSpawner.VAULT_CONNECTION:
                fx = new VaultConnection(world, x, y, z, vx, vy, vz);
                break;
            default:
                return;
        }
        Minecraft.getMinecraft().effectRenderer.addEffect(fx);
    }

    private static void flame(World world, int flame, double x, double y, double z, double vx, double vy, double vz) {
        if (flame == TrialSpawner.FLAME_OMINOUS) {
            particle(world, TrialSpawner.SOUL_FIRE_FLAME, x, y, z, vx, vy, vz);
        } else {
            world.spawnParticle("flame", x, y, z, vx, vy, vz);
        }
    }

    private static void sound(World world, int x, int y, int z, String event, float volume, Random random) {
        world.playSound(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.trial_spawner." + event,
            volume,
            (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F,
            true);
    }

    /** The level events: whether it was one. */
    static boolean levelEvent(World world, int type, int x, int y, int z, int data) {
        Random random = world.rand;
        switch (type) {
            case TrialSpawner.SPAWN_PARTICLES:
                spawnParticles(world, x, y, z, random, data);
                return true;
            case TrialSpawner.SPAWN_MOB:
                sound(world, x, y, z, "spawn_mob", 1.0F, random);
                spawnParticles(world, x, y, z, random, data);
                return true;
            case TrialSpawner.DETECT_PLAYER:
                sound(world, x, y, z, "detect_player", 1.0F, random);
                detectPlayerParticles(world, x, y, z, random, data, TrialSpawner.DETECTED_PLAYER);
                return true;
            case TrialSpawner.EJECT_ITEM:
                sound(world, x, y, z, "eject_item", 1.0F, random);
                ejectItemParticles(world, x, y, z, random);
                return true;
            case TrialSpawner.DETECT_PLAYER_OMINOUS:
                sound(world, x, y, z, "detect_player", 1.0F, random);
                detectPlayerParticles(world, x, y, z, random, data, TrialSpawner.DETECTED_PLAYER_OMINOUS);
                return true;
            case TrialSpawner.BECOME_OMINOUS:
                sound(world, x, y, z, "ominous_activate", data == 0 ? 0.3F : 1.0F, random);
                detectPlayerParticles(world, x, y, z, random, 0, TrialSpawner.DETECTED_PLAYER_OMINOUS);
                for (int i = 0; i < 20; i++) {
                    double px = x + 0.5D + (random.nextDouble() - 0.5D) * 2.0D;
                    double py = y + 0.5D + (random.nextDouble() - 0.5D) * 2.0D;
                    double pz = z + 0.5D + (random.nextDouble() - 0.5D) * 2.0D;
                    double vx = random.nextGaussian() * 0.02D;
                    double vy = random.nextGaussian() * 0.02D;
                    double vz = random.nextGaussian() * 0.02D;
                    particle(world, TrialSpawner.TRIAL_OMEN, px, py, pz, vx, vy, vz);
                    particle(world, TrialSpawner.SOUL_FIRE_FLAME, px, py, pz, vx, vy, vz);
                }
                return true;
            case TrialSpawner.SPAWN_ITEM:
                sound(world, x, y, z, "spawn_item", 1.0F, random);
                spawnParticles(world, x, y, z, random, data);
                return true;
            case Vault.ACTIVATE: {
                // VaultBlockEntity.Client.emitActivationParticles and the activate sound
                net.minecraft.tileentity.TileEntity te = world.getTileEntity(x, y, z);
                if (te instanceof Vault) {
                    Vault vault = (Vault) te;
                    vault.emitConnectionParticles();
                    int flame = data == 0 ? TrialSpawner.SMALL_FLAME : TrialSpawner.SOUL_FIRE_FLAME;
                    for (int i = 0; i < 20; i++) {
                        double[] p = vault.randomPosInsideCage(random);
                        world.spawnParticle("smoke", p[0], p[1], p[2], 0.0D, 0.0D, 0.0D);
                        particle(world, flame, p[0], p[1], p[2], 0.0D, 0.0D, 0.0D);
                    }
                    world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.vault.activate", 1.0F,
                        (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F, true);
                }
                return true;
            }
            case Vault.DEACTIVATE: {
                // emitDeactivationParticles (in its cage's middle) and the deactivate sound
                int flame = data == 0 ? TrialSpawner.SMALL_FLAME : TrialSpawner.SOUL_FIRE_FLAME;
                for (int i = 0; i < 20; i++) {
                    double px = x + 0.4D + random.nextDouble() * 0.2D;
                    double py = y + 0.4D + random.nextDouble() * 0.2D;
                    double pz = z + 0.4D + random.nextDouble() * 0.2D;
                    particle(world, flame, px, py, pz, random.nextGaussian() * 0.02D, random.nextGaussian() * 0.02D,
                        random.nextGaussian() * 0.02D);
                }
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.vault.deactivate", 1.0F,
                    (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F, true);
                return true;
            }
            case Vault.EJECT_PARTICLES:
                ejectItemParticles(world, x, y, z, random);
                return true;
            default:
                return false;
        }
    }

    /** addEjectItemParticles: 20 small flames and smoke in its middle. */
    private static void ejectItemParticles(World world, int x, int y, int z, Random random) {
        for (int i = 0; i < 20; i++) {
            double px = x + 0.4D + random.nextDouble() * 0.2D;
            double py = y + 0.4D + random.nextDouble() * 0.2D;
            double pz = z + 0.4D + random.nextDouble() * 0.2D;
            double vx = random.nextGaussian() * 0.02D;
            double vy = random.nextGaussian() * 0.02D;
            double vz = random.nextGaussian() * 0.02D;
            particle(world, TrialSpawner.SMALL_FLAME, px, py, pz, vx, vy, vz * 0.25D);
            world.spawnParticle("smoke", px, py, pz, vx, vy, vz);
        }
    }

    /** addSpawnParticles: 20 smoke and flames in the 2 blocks about its middle. */
    private static void spawnParticles(World world, int x, int y, int z, Random random, int flame) {
        for (int i = 0; i < 20; i++) {
            double px = x + 0.5D + (random.nextDouble() - 0.5D) * 2.0D;
            double py = y + 0.5D + (random.nextDouble() - 0.5D) * 2.0D;
            double pz = z + 0.5D + (random.nextDouble() - 0.5D) * 2.0D;
            world.spawnParticle("smoke", px, py, pz, 0.0D, 0.0D, 0.0D);
            flame(world, flame, px, py, pz, 0.0D, 0.0D, 0.0D);
        }
    }

    /** addDetectPlayerParticles: 30 and 5 more a player (up to 10) about its block's lower part. */
    private static void detectPlayerParticles(World world, int x, int y, int z, Random random, int players, int kind) {
        for (int i = 0; i < 30 + Math.min(players, 10) * 5; i++) {
            double sx = (2.0F * random.nextFloat() - 1.0F) * 0.65D;
            double sz = (2.0F * random.nextFloat() - 1.0F) * 0.65D;
            particle(world, kind, x + 0.5D + sx, y + 0.1D + random.nextFloat() * 0.8D, z + 0.5D + sz, 0.0D, 0.0D, 0.0D);
        }
    }

    // ------------------------------------------------------------------ the particles

    /** A particle of its own texture, facing the camera (or only turning about the vertical), blended. */
    private abstract static class Textured extends EntityFX {

        Textured(World world, double x, double y, double z, double vx, double vy, double vz) {
            super(world, x, y, z, vx, vy, vz);
        }

        @Override
        public int getFXLayer() {
            return 3;
        }

        abstract ResourceLocation texture();

        float size(float partial) {
            return 0.1F * this.particleScale;
        }

        /** FacingCameraMode.LOOKAT_Y. */
        boolean upright() {
            return false;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            if (upright()) {
                rxz = 1.0F;
                ryz = 0.0F;
                rxy = 0.0F;
            }
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(texture());
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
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

        /** LightCoordsUtil.withBlock(light, 15). */
        static int fullBlockLight(int light) {
            return light & 0xFFFF0000 | 240;
        }
    }

    /** Trial omen spell particle drifting up and fading in. */
    private static final class Spell extends Textured {

        private final ResourceLocation texture;

        Spell(World world, double x, double y, double z, double xa, double ya, double za, ResourceLocation texture) {
            super(world, x, y, z, 0.5D - Math.random(), ya, 0.5D - Math.random());
            this.texture = texture;
            this.motionY *= 0.2F;
            if (xa == 0.0D && za == 0.0D) {
                this.motionX *= 0.1F;
                this.motionZ *= 0.1F;
            }
            this.particleScale *= 0.75F;
            this.particleMaxAge = (int) (8.0D / (this.rand.nextFloat() * 0.8D + 0.2D));
            this.noClip = true;
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            this.particleAlpha = 1.0F;
        }

        @Override
        ResourceLocation texture() {
            return this.texture;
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
            this.motionY -= 0.04D * -0.1D;
            double oy = this.posY;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.posY == oy) {
                this.motionX *= 1.1D;
                this.motionZ *= 1.1D;
            }
            this.motionX *= 0.96D;
            this.motionY *= 0.96D;
            this.motionZ *= 0.96D;
        }
    }

    /** Trial spawner detection particle: rises, grows and is fully lit. */
    private static final class Detection extends Textured {

        private final ResourceLocation[] sprites;

        Detection(World world, double x, double y, double z, double xa, double ya, double za, boolean ominous) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.sprites = DETECTION[ominous ? 1 : 0];
            this.motionX = this.motionX * 0.0D + xa;
            this.motionY = this.motionY * 0.9D + ya;
            this.motionZ = this.motionZ * 0.0D + za;
            this.particleScale *= 0.75F * 1.5F;
            float r = 0.5F + this.rand.nextFloat() * 0.5F;
            this.particleMaxAge = Math.max((int) (8.0F / r * 1.5F), 1);
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            this.particleAlpha = 1.0F;
        }

        @Override
        ResourceLocation texture() {
            int i = this.particleAge * (this.sprites.length - 1) / this.particleMaxAge;
            return this.sprites[MathHelper.clamp_int(i, 0, this.sprites.length - 1)];
        }

        @Override
        float size(float partial) {
            return super.size(partial)
                * MathHelper.clamp_float((this.particleAge + partial) / this.particleMaxAge * 32.0F, 0.0F, 1.0F);
        }

        @Override
        boolean upright() {
            return true;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return fullBlockLight(super.getBrightnessForRender(partial));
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
            this.motionY -= 0.04D * -0.1D;
            double oy = this.posY;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.posY == oy) {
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
        }
    }

    /** Ominous spawning particle flying straight in, from blue to white. */
    private static final class OminousSpawning extends Textured {

        private final double xStart, yStart, zStart, xd, yd, zd;

        OminousSpawning(World world, double x, double y, double z, double xd, double yd, double zd) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionY = this.motionZ = 0.0D;
            this.xd = xd;
            this.yd = yd;
            this.zd = zd;
            this.xStart = x;
            this.yStart = y;
            this.zStart = z;
            this.prevPosX = this.posX = x + xd;
            this.prevPosY = this.posY = y + yd;
            this.prevPosZ = this.posZ = z + zd;
            float scale = 3.0F + world.rand.nextFloat() * 2.0F;
            this.particleScale = (this.rand.nextFloat() * 0.5F + 0.2F) * scale;
            this.noClip = true;
            this.particleMaxAge = (int) (this.rand.nextFloat() * 5.0F) + 25;
            color(0.0F);
        }

        private void color(float t) {
            this.particleRed = (0x45 + (int) Math.floor(t * (0xFF - 0x45))) / 255.0F;
            this.particleGreen = (0xAE + (int) Math.floor(t * (0xFF - 0xAE))) / 255.0F;
            this.particleBlue = (0xFE + (int) Math.floor(t * (0xFF - 0xFE))) / 255.0F;
            this.particleAlpha = 1.0F;
        }

        @Override
        ResourceLocation texture() {
            return OMINOUS_SPAWNING;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return fullBlockLight(super.getBrightnessForRender(partial));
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
            float age = (float) this.particleAge / this.particleMaxAge;
            float pos = 1.0F - age;
            this.posX = this.xStart + this.xd * pos;
            this.posY = this.yStart + this.yd * pos;
            this.posZ = this.zStart + this.zd * pos;
            color(age);
        }
    }

    /** Vault connection particle flying to its target and sinking at the end. */
    private static final class VaultConnection extends Textured {

        private final double xStart, yStart, zStart, xd, yd, zd;

        VaultConnection(World world, double x, double y, double z, double xd, double yd, double zd) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionY = this.motionZ = 0.0D;
            this.xd = xd;
            this.yd = yd;
            this.zd = zd;
            this.xStart = x;
            this.yStart = y;
            this.zStart = z;
            this.prevPosX = this.posX = x + xd;
            this.prevPosY = this.posY = y + yd;
            this.prevPosZ = this.posZ = z + zd;
            this.particleScale = (this.rand.nextFloat() * 0.5F + 0.2F) * 1.5F;
            float br = this.rand.nextFloat() * 0.6F + 0.4F;
            this.particleRed = 0.9F * br;
            this.particleGreen = 0.9F * br;
            this.particleBlue = br;
            this.noClip = true;
            this.particleMaxAge = (int) (this.rand.nextFloat() * 10.0F) + 30;
            this.particleAlpha = 0.0F;
        }

        @Override
        ResourceLocation texture() {
            return VAULT_CONNECTION;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return fullBlockLight(super.getBrightnessForRender(partial));
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            // LifetimeAlpha(0, 0.6, 0.25, 1): clampedLerp(inverseLerp(age / lifetime, 0.25, 1), 0, 0.6)
            float age = (this.particleAge + partial) / this.particleMaxAge;
            this.particleAlpha = MathHelper.clamp_float((age - 0.25F) / 0.75F, 0.0F, 1.0F) * 0.6F;
            super.renderParticle(t, partial, rx, rxz, rz, ryz, rxy);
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
            float pos = 1.0F - (float) this.particleAge / this.particleMaxAge;
            float pp = 1.0F - pos;
            pp *= pp;
            pp *= pp;
            this.posX = this.xStart + this.xd * pos;
            this.posY = this.yStart + this.yd * pos - pp * 1.2F;
            this.posZ = this.zStart + this.zd * pos;
        }
    }
}
