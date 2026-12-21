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

/** Potion and related particles from the mod's level events: splashes, dragon breath, chorus teleports, glints. */
public final class EffectParticles {

    private static final ResourceLocation GLINT = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/glint.png");
    private static final ResourceLocation NAUTILUS = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/particle/nautilus.png");
    private static final ResourceLocation[] BREATH = new ResourceLocation[3];
    private static final ResourceLocation GLOW = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/glow.png");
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

    static void glowSquidGlow(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new GlowSquidGlow(world, x, y, z));
    }

    static void dragonBreath(World world, double x, double y, double z, double vx, double vy, double vz, float power) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new DragonBreath(world, x, y, z, vx, vy, vz, power));
    }

    static void reversePortal(World world, double x, double y, double z, double vx, double vy, double vz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new ReversePortal(world, x, y, z, vx, vy, vz));
    }

    /** Reverse portal particle: purple, shrinks with age, lights itself up as it ages. */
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

    static void sneeze(World world, double x, double y, double z, double vx, double vy, double vz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new Sneeze(world, x, y, z, vx, vy, vz));
    }

    /** Sneeze particle: a green puff that grows in and drifts. */
    private static final class Sneeze extends net.minecraft.client.particle.EntityFX {

        Sneeze(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = this.motionX * 0.1D + xa;
            this.motionY = this.motionY * 0.1D + ya;
            this.motionZ = this.motionZ * 0.1D + za;
            this.particleRed = 0.22F;
            this.particleGreen = 1.0F;
            this.particleBlue = 0.53F;
            this.particleAlpha = 0.4F;
            this.particleScale *= 1.875F;
            int baseLifetime = (int) (8.0D / (this.rand.nextFloat() * 0.8D + 0.3D));
            this.particleMaxAge = (int) Math.max(baseLifetime * 2.5F, 1.0F);
            this.noClip = true;
            sprite();
        }

        private void sprite() {
            setParticleTextureIndex(7 - this.particleAge * 7 / Math.max(1, this.particleMaxAge));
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
            this.motionX *= 0.96D;
            this.motionY *= 0.96D;
            this.motionZ *= 0.96D;
            sprite();
            net.minecraft.entity.player.EntityPlayer player = this.worldObj
                .getClosestPlayer(this.posX, this.posY, this.posZ, 2.0D);
            if (player != null) {
                double playerY = player.boundingBox.minY;
                if (this.posY > playerY) {
                    this.posY = this.posY + (playerY - this.posY) * 0.2D;
                    this.motionY = this.motionY + (player.motionY - this.motionY) * 0.2D;
                    setPosition(this.posX, this.posY, this.posZ);
                }
            }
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

    static void endRod(World world, double x, double y, double z, double vx, double vy, double vz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new EndRod(world, x, y, z, vx, vy, vz));
    }

    /** Handles the mod's global level events; returns whether it was one. */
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

    /** LevelEventHandler's 3003 to 3005: wax on, wax off and a scrape of copper's weathering. */
    public static final int WAX_ON = 3003, WAX_OFF = 3004, SCRAPE = 3005;

    /** Spawns 3-5 glints on each face of the block. */
    private static void waxParticles(World world, int x, int y, int z, int kind, Random random) {
        int[][] faces = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
        for (int[] f : faces) {
            int n = 3 + random.nextInt(3);
            for (int i = 0; i < n; i++) {
                double sx = -0.5D + random.nextDouble(), sy = -0.5D + random.nextDouble(),
                    sz = -0.5D + random.nextDouble();
                double px = x + 0.5D + (f[0] == 0 ? -0.5D + random.nextDouble() : f[0] * 0.55D);
                double py = y + 0.5D + (f[1] == 0 ? -0.5D + random.nextDouble() : f[1] * 0.55D);
                double pz = z + 0.5D + (f[2] == 0 ? -0.5D + random.nextDouble() : f[2] * 0.55D);
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new WaxGlow(
                        world,
                        px,
                        py,
                        pz,
                        f[0] == 0 ? sx : 0.0D,
                        f[1] == 0 ? sy : 0.0D,
                        f[2] == 0 ? sz : 0.0D,
                        kind));
            }
        }
    }

    /** The mod's level events (MixinRenderGlobal): whether it was one. */
    public static boolean levelEvent(World world, int type, int x, int y, int z, int data) {
        Random random = world.rand;
        switch (type) {
            case WAX_ON:
            case WAX_OFF:
            case SCRAPE:
                waxParticles(world, x, y, z, type, random);
                return true;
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
            case com.futureold.entity.Raids.VILLAGER_SWEAT: {
                // A villager in a raid sweats (26.3's addParticlesAroundSelf(SPLASH)): the entity by its id
                net.minecraft.entity.Entity e = world.getEntityByID(data);
                if (e != null) {
                    for (int i = 0; i < 5; i++) {
                        world.spawnParticle(
                            "splash",
                            e.posX + (2.0D * random.nextDouble() - 1.0D) * e.width,
                            e.boundingBox.minY + random.nextDouble() * e.height + 1.0D,
                            e.posZ + (2.0D * random.nextDouble() - 1.0D) * e.width,
                            random.nextGaussian() * 0.02D,
                            random.nextGaussian() * 0.02D,
                            random.nextGaussian() * 0.02D);
                    }
                }
                return true;
            }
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
            case com.futureold.block.BlockStrawBed.DESTROY_PARTICLES:
                // Level.addDestroyBlockEffect without the breaking's sound
                Minecraft.getMinecraft().effectRenderer.addBlockDestroyEffects(
                    x,
                    y,
                    z,
                    net.minecraft.block.Block.getBlockById(data & 4095),
                    data >> 12 & 255);
                return true;
            case com.futureold.block.BlockSnifferEgg.EGG_CRACK:
                eggCrack(world, x, y, z, random);
                return true;
            case com.futureold.block.BlockDecoratedPot.DUST_PLUME:
                for (int i = 0; i < 7; i++) {
                    Minecraft.getMinecraft().effectRenderer.addEffect(new DustPlume(world, x + 0.5D, y + 1.2D, z + 0.5D));
                }
                return true;
            case com.futureold.entity.PotionEffects26.ANIMATION_SPAWN_COBWEB:
                // 10 poofs in the block and the cobweb's placing sound
                for (int i = 0; i < 10; i++) {
                    world.spawnParticle(
                        "explode",
                        x + random.nextDouble(),
                        y + random.nextDouble(),
                        z + random.nextDouble(),
                        random.nextGaussian() * 0.02D,
                        random.nextGaussian() * 0.02D,
                        random.nextGaussian() * 0.02D);
                }
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.cobweb.place", 1.0F,
                    (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F, true);
                return true;
            case 2001:
                return potShatters(world, x, y, z, data);
            case 1000:
                // 1.7.10's random.click for all three: 26.3's dispenser sounds
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.dispenser.dispense", 1.0F,
                    1.0F, false);
                return true;
            case 1001:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.dispenser.fail", 1.0F, 1.2F,
                    false);
                return true;
            case 1002:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.dispenser.launch", 1.0F,
                    1.2F, false);
                return true;
            case com.futureold.block.OpenSounds.EVENT: {
                // a door, trapdoor or gate: its set's sound, by whether the server saw it open (block/OpenSounds)
                if (data != com.futureold.block.OpenSounds.OPEN && data != com.futureold.block.OpenSounds.CLOSED) {
                    return false;
                }
                String sound = com.futureold.block.OpenSounds
                    .sound(world, x, y, z, data == com.futureold.block.OpenSounds.OPEN);
                if (sound == null) {
                    return false;
                }
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, sound, 1.0F, random.nextFloat() * 0.1F + 0.9F, false);
                return true;
            }
            case 1009:
                // 1.7.10's ghast fireball at 2.0: its blaze and fire charge dispensers are 26.3's 1018 (BLAZE_SHOOT)
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":entity.blaze.shoot", 2.0F,
                    (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F, false);
                return true;
            case com.futureold.entity.VanillaSounds.FIREWORK_SHOOT:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":entity.firework_rocket.shoot", 1.0F,
                    1.2F, false);
                return true;
            case com.futureold.entity.VanillaSounds.WITHER_BREAK_BLOCK:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":entity.wither.break_block", 2.0F,
                    (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F, false);
                return true;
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
            case com.futureold.block.BlockEndGateway.SPAWN_EVENT:
                // END_GATEWAY_SPAWN: an explosion emitter and the gateway's sound
                world.spawnParticle("hugeexplosion", x + 0.5D, y + 0.5D, z + 0.5D, 0.0D, 0.0D, 0.0D);
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.end_gateway.spawn", 10.0F,
                    (1.0F + (random.nextFloat() - random.nextFloat()) * 0.2F) * 0.7F, false);
                return true;
            case com.futureold.entity.DragonFight.GROWL:
                world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":entity.ender_dragon.growl", 64.0F,
                    0.8F + random.nextFloat() * 0.3F, false);
                return true;
            case com.futureold.item.Maces.SMASH_PARTICLES:
                smashAttack(world, x, y, z, data, random);
                return true;
            case 1005:
                // Jukebox start/stop: parrots within 3 dance or stop
                com.futureold.entity.EntityParrot.recordPlayingNearby(world, x, y, z, data != 0);
                return false;
            case com.futureold.block.Jukebox.STOP_PLAY:
                com.futureold.entity.EntityParrot.recordPlayingNearby(world, x, y, z, false);
                return true;
            case com.futureold.block.Jukebox.NOTE:
                // A music note over the jukebox, one block higher when it sits under a chest
                world.spawnParticle("note", x + 0.5D, y + 1.2D + ((data & 4) != 0 ? 1.0D : 0.0D), z + 0.5D,
                    (data & 3) / 24.0D, 0.0D, 0.0D);
                return true;
            case com.futureold.item.ItemTotem.TOTEM_EVENT: {
                // Totem: particles for 30 ticks, its sound, and the totem in front of the own player's eyes
                Entity e = world.getEntityByID(data);
                if (e != null) {
                    Minecraft mc = Minecraft.getMinecraft();
                    mc.effectRenderer.addEffect(new TotemEmitter(world, e, 30));
                    world.playSound(
                        e.posX,
                        e.boundingBox.minY,
                        e.posZ,
                        FutureOld.MOD_ID + ":item.totem.use",
                        1.0F,
                        1.0F,
                        false);
                    net.minecraft.item.ItemStack totem = e == mc.thePlayer ? findTotem(mc.thePlayer) : null;
                    if (totem != null) {
                        TotemActivation.display(totem);
                    }
                }
                return true;
            }
            case com.futureold.entity.Squids.INK: {
                net.minecraft.entity.Entity e = world.getEntityByID(data);
                if (e instanceof net.minecraft.entity.passive.EntitySquid) {
                    boolean glow = e instanceof com.futureold.entity.EntityGlowSquid;
                    com.futureold.entity.Squids.inkParticles(
                        (net.minecraft.entity.passive.EntitySquid) e,
                        (px, py, pz, vx, vy, vz) -> Minecraft.getMinecraft().effectRenderer
                            .addEffect(new SquidInk(world, px, py, pz, vx, vy, vz, glow)));
                }
                return true;
            }
            case com.futureold.entity.WardenAi.SONIC_BOOM_RING:
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new SonicBoom(
                        world,
                        x + (data >> 20 & 1023) / 1023.0D,
                        y + (data >> 10 & 1023) / 1023.0D,
                        z + (data & 1023) / 1023.0D));
                return true;
            default:
                return TrialSpawnerParticles.levelEvent(world, type, x, y, z, data);
        }
    }

    /** Plays the shatter sound when a decorated pot breaks cracked. */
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

    /** Dust plume particle: rising grey dust that slows each tick. */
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

    /** Mace smash: dust pillars around the block. */
    private static void smashAttack(World world, int x, int y, int z, int count, Random random) {
        net.minecraft.block.Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        double cx = x + 0.5D, cy = y + 1.0D, cz = z + 0.5D;
        for (int i = 0; i < count / 3.0F; i++) {
            dustPillar(world, block, meta, x, y, z, cx + random.nextGaussian() / 2.0D, cy,
                cz + random.nextGaussian() / 2.0D, random.nextGaussian() * 0.2F, random);
        }
        for (int i = 0; i < count / 1.5F; i++) {
            dustPillar(world, block, meta, x, y, z, cx + 3.5D * Math.cos(i) + random.nextGaussian() / 2.0D, cy,
                cz + 3.5D * Math.sin(i) + random.nextGaussian() / 2.0D, random.nextGaussian() * 0.05F, random);
        }
    }

    /** A dust pillar particle of the block's terrain texture. */
    private static void dustPillar(World world, net.minecraft.block.Block block, int meta, int bx, int by, int bz,
        double x, double y, double z, double rise, Random random) {
        if (block.getMaterial() == net.minecraft.block.material.Material.air
            || block == net.minecraft.init.Blocks.piston_extension) {
            return;
        }
        DustPillar p = new DustPillar(world, x, y, z, block, meta, random.nextInt(20) + 20);
        p.applyColourMultiplier(bx, by, bz);
        p.motionX = random.nextGaussian() / 30.0D;
        p.motionY = rise + random.nextGaussian() / 2.0D;
        p.motionZ = random.nextGaussian() / 30.0D;
        Minecraft.getMinecraft().effectRenderer.addEffect(p);
    }

    /** A terrain particle of a block (1.7.10's digging one) living as long as told. */
    private static final class DustPillar extends net.minecraft.client.particle.EntityDiggingFX {

        DustPillar(World world, double x, double y, double z, net.minecraft.block.Block block, int meta, int life) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D, block, meta);
            this.particleMaxAge = life;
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
            // Turn lighting off so the flat quad isn't shaded darker, and blend it as translucent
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

    /** ClientPacketListener.findTotem: a totem in a hand (the main one first), else a new one. */
    private static net.minecraft.item.ItemStack findTotem(net.minecraft.entity.player.EntityPlayer p) {
        net.minecraft.item.ItemStack main = p.getHeldItem();
        if (main != null && main.getItem() instanceof com.futureold.item.ItemTotem) {
            return main;
        }
        net.minecraft.item.ItemStack off = com.grihail.modernposes.api.ModernHands.offhandEnabled()
            ? com.grihail.modernposes.api.ModernHands.getOffhand(p)
            : null;
        if (off != null && off.getItem() instanceof com.futureold.item.ItemTotem) {
            return off;
        }
        return com.futureold.item.ModItems.stack("totem_of_undying", 1);
    }

    /** Invisible emitter that sprays totem particles out of an entity for its life. */
    private static final class TotemEmitter extends EntityFX {

        private final Entity entity;
        private int life;
        private final int lifeTime;

        TotemEmitter(World world, Entity entity, int lifeTime) {
            super(world, entity.posX, entity.boundingBox.minY + entity.height * 0.5D, entity.posZ, 0.0D, 0.0D, 0.0D);
            this.entity = entity;
            this.lifeTime = lifeTime;
            onUpdate();
        }

        @Override
        public void onUpdate() {
            for (int i = 0; i < 16; i++) {
                double xa = this.rand.nextFloat() * 2.0F - 1.0F;
                double ya = this.rand.nextFloat() * 2.0F - 1.0F;
                double za = this.rand.nextFloat() * 2.0F - 1.0F;
                if (!(xa * xa + ya * ya + za * za > 1.0D)) {
                    double x = this.entity.posX + this.entity.width * (xa / 4.0D);
                    double y = this.entity.boundingBox.minY + this.entity.height * (0.5D + ya / 4.0D);
                    double z = this.entity.posZ + this.entity.width * (za / 4.0D);
                    Minecraft.getMinecraft().effectRenderer
                        .addEffect(new Totem(this.worldObj, x, y, z, xa, ya + 0.2D, za));
                }
            }
            this.life++;
            if (this.life >= this.lifeTime) {
                setDead();
            }
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {}
    }

    /** Totem particle: green or yellow glitter that falls, bounces off the first block and fades. */
    private static final class Totem extends Own {

        private boolean stoppedByCollision;

        Totem(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z);
            this.motionX = xa;
            this.motionY = ya;
            this.motionZ = za;
            this.particleGravity = 1.25F;
            this.particleScale *= 0.75F;
            this.particleMaxAge = 60 + this.rand.nextInt(12);
            if (this.rand.nextInt(4) == 0) {
                setRBGColorF(
                    0.6F + this.rand.nextFloat() * 0.2F,
                    0.6F + this.rand.nextFloat() * 0.3F,
                    this.rand.nextFloat() * 0.2F);
            } else {
                setRBGColorF(
                    0.1F + this.rand.nextFloat() * 0.2F,
                    0.4F + this.rand.nextFloat() * 0.3F,
                    this.rand.nextFloat() * 0.2F);
            }
        }

        @Override
        ResourceLocation texture() {
            return GLITTER[Math.min(GLITTER.length - 1, this.particleAge * (GLITTER.length - 1) / this.particleMaxAge)];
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
            move(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.6D;
            this.motionY *= 0.6D;
            this.motionZ *= 0.6D;
            if (this.onGround) {
                this.motionX *= 0.7F;
                this.motionZ *= 0.7F;
            }
            if (this.particleAge > this.particleMaxAge / 2) {
                this.particleAlpha = 1.0F - ((float) this.particleAge - this.particleMaxAge / 2) / this.particleMaxAge;
            }
        }

        /** Particle.move: the block boxes it meets (y, then x, then z); once stopped falling it moves no more. */
        private void move(double xa, double ya, double za) {
            if (this.stoppedByCollision) {
                return;
            }
            double ox = xa;
            double oy = ya;
            double oz = za;
            if ((xa != 0.0D || ya != 0.0D || za != 0.0D) && xa * xa + ya * ya + za * za < 10000.0D) {
                java.util.List<?> boxes = this.worldObj
                    .getCollidingBoundingBoxes(this, this.boundingBox.addCoord(xa, ya, za));
                for (Object b : boxes) {
                    ya = ((net.minecraft.util.AxisAlignedBB) b).calculateYOffset(this.boundingBox, ya);
                }
                this.boundingBox.offset(0.0D, ya, 0.0D);
                for (Object b : boxes) {
                    xa = ((net.minecraft.util.AxisAlignedBB) b).calculateXOffset(this.boundingBox, xa);
                }
                this.boundingBox.offset(xa, 0.0D, 0.0D);
                for (Object b : boxes) {
                    za = ((net.minecraft.util.AxisAlignedBB) b).calculateZOffset(this.boundingBox, za);
                }
                this.boundingBox.offset(0.0D, 0.0D, za);
            } else {
                this.boundingBox.offset(xa, ya, za);
            }
            this.posX = (this.boundingBox.minX + this.boundingBox.maxX) / 2.0D;
            this.posY = this.boundingBox.minY;
            this.posZ = (this.boundingBox.minZ + this.boundingBox.maxZ) / 2.0D;
            if (Math.abs(oy) >= 1.0E-5F && Math.abs(ya) < 1.0E-5F) {
                this.stoppedByCollision = true;
            }
            this.onGround = oy != ya && oy < 0.0D;
            if (ox != xa) {
                this.motionX = 0.0D;
            }
            if (oz != za) {
                this.motionZ = 0.0D;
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

    /** Spawns egg crack particles on each face of the block. */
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

    /** Egg crack particle: a white glint drifting slowly without gravity. */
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

    /** Sonic boom particle: a grey animated ring, fully lit. */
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

    /** Firefly particle: drifts randomly and fades its glow in and out. */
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

    /** Particle flying from an offset into a point, like the conduit's nautilus particles. */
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

    /** Dragon breath particle: purple, slows down, rises slowly on the ground. */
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

    /** Squid ink particle: black or glowing puff that slows down and sinks in air. */
    private static final class SquidInk extends net.minecraft.client.particle.EntityFX {

        SquidInk(World world, double x, double y, double z, double vx, double vy, double vz, boolean glow) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.particleScale = 5.0F;
            this.particleAlpha = 1.0F;
            if (glow) {
                this.particleRed = 0.2F;
                this.particleGreen = 0.8F;
                this.particleBlue = 0.6F;
            } else {
                this.particleRed = this.particleGreen = this.particleBlue = 0.0F;
            }
            this.particleMaxAge = (int) (0.5F * 12.0F / (this.rand.nextFloat() * 0.8F + 0.2F));
            this.noClip = true;
            this.motionX = vx;
            this.motionY = vy;
            this.motionZ = vz;
            sprite();
        }

        /** SpriteSet.get(age, lifetime) of the 8 sprites listed from generic_7. */
        private void sprite() {
            setParticleTextureIndex(7 - this.particleAge * 7 / Math.max(1, this.particleMaxAge));
        }

        @Override
        public int getBrightnessForRender(float partial) {
            return 0xF000F0;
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
            this.motionX *= 0.92D;
            this.motionY *= 0.92D;
            this.motionZ *= 0.92D;
            sprite();
            if (this.particleAge > this.particleMaxAge / 2) {
                this.particleAlpha = 1.0F - ((float) this.particleAge - this.particleMaxAge / 2) / this.particleMaxAge;
            }
            if (this.worldObj.isAirBlock(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ))) {
                this.motionY -= 0.0074F;
            }
        }
    }

    /** Glow particle base: glow sprite, through blocks, getting brighter with age. */
    private abstract static class GlowParticle extends Own {

        GlowParticle(World world, double x, double y, double z) {
            super(world, x, y, z);
        }

        @Override
        ResourceLocation texture() {
            return GLOW;
        }

        @Override
        public int getBrightnessForRender(float partial) {
            int light = super.getBrightnessForRender(partial);
            float b = Math.max(0.0F, Math.min(1.0F, (this.particleAge + partial) / this.particleMaxAge));
            int block = Math.min((light & 0xFFFF) + (int) (b * 240.0F), 240);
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
            double y0 = this.posY;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.posY == y0) {
                // speedUpWhenYMotionIsBlocked
                this.motionX *= 1.1D;
                this.motionZ *= 1.1D;
            }
            this.motionX *= 0.96D;
            this.motionY *= 0.96D;
            this.motionZ *= 0.96D;
        }
    }

    /** Glow squid glint: pale green or dark teal, drifting and getting brighter. */
    private static final class GlowSquidGlow extends GlowParticle {

        GlowSquidGlow(World world, double x, double y, double z) {
            super(world, x, y, z);
            // Particle(level, x, y, z, xa, ya, za)
            double xd = 0.5D - this.rand.nextDouble() + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
            double yd = (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
            double zd = 0.5D - this.rand.nextDouble() + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
            double speed = (this.rand.nextFloat() + this.rand.nextFloat() + 1.0F) * 0.15F;
            double dd = Math.sqrt(xd * xd + yd * yd + zd * zd);
            this.motionX = xd / dd * speed * 0.4F;
            this.motionY = yd / dd * speed * 0.4F + 0.1F;
            this.motionZ = zd / dd * speed * 0.4F;
            this.particleScale *= 0.75F;
            this.noClip = true;
            if (this.rand.nextBoolean()) {
                this.particleRed = 0.6F;
                this.particleGreen = 1.0F;
                this.particleBlue = 0.8F;
            } else {
                this.particleRed = 0.08F;
                this.particleGreen = 0.4F;
                this.particleBlue = 0.4F;
            }
            this.particleAlpha = 1.0F;
            this.motionY *= 0.2F;
            this.motionX *= 0.1F;
            this.motionZ *= 0.1F;
            this.particleMaxAge = (int) (8.0D / (this.rand.nextDouble() * 0.8D + 0.2D));
        }
    }

    /** WaxOnProvider, WaxOffProvider and ScrapeProvider of GlowParticle: speeds 0.01 of the given, 10 to 40 ticks. */
    private static final class WaxGlow extends GlowParticle {

        WaxGlow(World world, double x, double y, double z, double vx, double vy, double vz, int kind) {
            super(world, x, y, z);
            this.particleScale *= 0.75F;
            this.noClip = true;
            this.particleAlpha = 1.0F;
            this.particleGravity = 0.0F;
            if (kind == WAX_ON) {
                this.particleRed = 0.91F;
                this.particleGreen = 0.55F;
                this.particleBlue = 0.08F;
            } else if (kind == WAX_OFF) {
                this.particleRed = 1.0F;
                this.particleGreen = 0.9F;
                this.particleBlue = 1.0F;
            } else if (this.rand.nextBoolean()) {
                this.particleRed = 0.29F;
                this.particleGreen = 0.58F;
                this.particleBlue = 0.51F;
            } else {
                this.particleRed = 0.43F;
                this.particleGreen = 0.77F;
                this.particleBlue = 0.62F;
            }
            double sideways = kind == SCRAPE ? 0.01D : 0.005D;
            this.motionX = vx * sideways;
            this.motionY = vy * 0.01D;
            this.motionZ = vz * sideways;
            this.particleMaxAge = this.rand.nextInt(30) + 10;
        }
    }
}
