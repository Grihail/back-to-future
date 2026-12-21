package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.Water;
import com.futureold.block.WaterEvents;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Client bubble columns: pushes the own player and spawns bubbles, whirls and sounds around them. */
public final class BubbleEffects {

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Random random = new Random();
    /** 26.3's BubbleColumnAmbientSoundHandler: in a column the tick before, and the first tick of a world. */
    private boolean wasInColumn;
    private boolean firstTick = true;
    private World lastWorld;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        EntityPlayer p = this.mc.thePlayer;
        World world = this.mc.theWorld;
        if (event.phase != TickEvent.Phase.START || p == null || world == null || this.mc.isGamePaused()) {
            return;
        }
        if (p.isInWater()) {
            WaterEvents.push(p);
        }
        enterSound(world, p);
        int px = MathHelper.floor_double(p.posX);
        int py = MathHelper.floor_double(p.posY);
        int pz = MathHelper.floor_double(p.posZ);
        for (int i = 0; i < 667; i++) {
            int x = px + this.random.nextInt(16) - this.random.nextInt(16);
            int y = py + this.random.nextInt(16) - this.random.nextInt(16);
            int z = pz + this.random.nextInt(16) - this.random.nextInt(16);
            if (Water.isSource(world, x, y, z)) {
                animate(world, x, y, z);
            }
        }
    }

    /** Going into a column: a sound of its kind, once (none for the spectator, at a world's first tick). */
    private void enterSound(World world, EntityPlayer p) {
        if (world != this.lastWorld) {
            this.lastWorld = world;
            this.firstTick = true;
        }
        // 26.3's box: the player's, 0.4 shorter at the top and the bottom
        int c = 0;
        int y0 = MathHelper.floor_double(p.boundingBox.minY + 0.4D + 1.0E-6D);
        int y1 = MathHelper.floor_double(p.boundingBox.maxY - 0.4D - 1.0E-6D);
        int x0 = MathHelper.floor_double(p.boundingBox.minX + 1.0E-6D);
        int x1 = MathHelper.floor_double(p.boundingBox.maxX - 1.0E-6D);
        int z0 = MathHelper.floor_double(p.boundingBox.minZ + 1.0E-6D);
        int z1 = MathHelper.floor_double(p.boundingBox.maxZ - 1.0E-6D);
        for (int x = x0; x <= x1 && c == 0; x++) {
            for (int y = y0; y <= y1 && c == 0; y++) {
                for (int z = z0; z <= z1 && c == 0; z++) {
                    if (Water.isSource(world, x, y, z)) {
                        c = WaterEvents.column(world, x, y, z);
                    }
                }
            }
        }
        if (c != 0 && !this.wasInColumn && !this.firstTick) {
            world.playSound(
                p.posX,
                p.posY,
                p.posZ,
                FutureOld.MOD_ID + ":block.bubble_column." + (c < 0 ? "whirlpool_inside" : "upwards_inside"),
                1.0F,
                1.0F,
                false);
        }
        this.wasInColumn = c != 0;
        this.firstTick = false;
    }

    private void animate(World world, int x, int y, int z) {
        int c = WaterEvents.column(world, x, y, z);
        if (c == 0) {
            return;
        }
        Random r = this.random;
        if (c < 0) {
            this.mc.effectRenderer.addEffect(new CurrentDown(world, x + 0.5D, y + 0.8D, z));
            if (r.nextInt(200) == 0) {
                sound(world, x, y, z, "whirlpool_ambient");
            }
        } else {
            this.mc.effectRenderer.addEffect(new ColumnUp(world, x + 0.5D, y, z + 0.5D, 0.0D, 0.04D, 0.0D));
            this.mc.effectRenderer.addEffect(
                new ColumnUp(world, x + r.nextFloat(), y + r.nextFloat(), z + r.nextFloat(), 0.0D, 0.04D, 0.0D));
            if (r.nextInt(200) == 0) {
                sound(world, x, y, z, "upwards_ambient");
            }
        }
    }

    private void sound(World world, int x, int y, int z, String name) {
        world.playSound(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.bubble_column." + name,
            0.2F + this.random.nextFloat() * 0.2F,
            0.9F + this.random.nextFloat() * 0.15F,
            false);
    }

    /** Bubble column up particle: rises faster and longer than the vanilla bubble, gone out of water. */
    private static final class ColumnUp extends EntityFX {

        ColumnUp(World world, double x, double y, double z, double xa, double ya, double za) {
            super(world, x, y, z);
            this.particleGravity = -0.125F;
            setSize(0.02F, 0.02F);
            this.particleScale *= this.rand.nextFloat() * 0.6F + 0.2F;
            this.motionX = xa * 0.2F + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.02F;
            this.motionY = ya * 0.2F + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.02F;
            this.motionZ = za * 0.2F + (this.rand.nextFloat() * 2.0F - 1.0F) * 0.02F;
            this.particleMaxAge = (int) (40.0D / (this.rand.nextFloat() * 0.8D + 0.2D));
            setParticleTextureIndex(32);
        }

        /** Particle.tick with friction 0.85, then the water check. */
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
            this.motionX *= 0.85F;
            this.motionY *= 0.85F;
            this.motionZ *= 0.85F;
            if (this.onGround) {
                this.motionX *= 0.7F;
                this.motionZ *= 0.7F;
            }
            if (!Water.has(
                this.worldObj,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ))) {
                setDead();
            }
        }
    }

    /** 26.3's WaterCurrentDownParticle: a bubble whirling down, gone out of water. */
    private static final class CurrentDown extends EntityFX {

        private float angle;

        CurrentDown(World world, double x, double y, double z) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.particleMaxAge = (int) (Math.random() * 60.0D) + 30;
            this.noClip = true;
            this.motionX = 0.0D;
            this.motionY = -0.05D;
            this.motionZ = 0.0D;
            setSize(0.02F, 0.02F);
            this.particleScale *= this.rand.nextFloat() * 0.6F + 0.2F;
            this.particleGravity = 0.002F;
            setParticleTextureIndex(32);
            this.angle = (float) (Math.random() * Math.PI * 2);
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
            this.motionX += 0.6F * MathHelper.cos(this.angle);
            this.motionZ += 0.6F * MathHelper.sin(this.angle);
            this.motionX *= 0.07F;
            this.motionZ *= 0.07F;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (!Water.has(
                this.worldObj,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ)) || this.onGround) {
                setDead();
            }
            this.angle += 0.08F;
        }
    }

}
