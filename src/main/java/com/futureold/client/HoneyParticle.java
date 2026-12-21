package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import com.futureold.FutureOld;

/** Honey and nectar drops: honey drips from a full hive, nectar falls slowly from a bee. */
final class HoneyParticle extends EntityFX {

    private static final int HANG = 0;
    private static final int FALL = 1;
    private static final int LAND = 2;
    private static final int NECTAR = 3;

    private final int stage;
    private final float gravity;

    private HoneyParticle(World world, double x, double y, double z, int stage) {
        super(world, x, y, z, 0.0D, 0.0D, 0.0D);
        this.motionX = this.motionY = this.motionZ = 0.0D;
        this.stage = stage;
        setSize(0.01F, 0.01F);
        float r = this.rand.nextFloat();
        switch (stage) {
            case HANG:
                // DripHangParticle: gravity 0.06 * 0.02, then the honey's * 0.01
                this.gravity = 0.06F * 0.02F * 0.01F;
                this.particleMaxAge = 100;
                setRBGColorF(0.622F, 0.508F, 0.082F);
                setParticleTextureIndex(113);
                break;
            case FALL:
                this.gravity = 0.01F;
                this.particleMaxAge = (int) (64.0D / (r * 0.8D + 0.2D));
                setRBGColorF(0.582F, 0.448F, 0.082F);
                setParticleTextureIndex(112);
                break;
            case LAND:
                this.gravity = 0.06F;
                this.particleMaxAge = (int) (128.0D / (r * 0.8D + 0.2D));
                setRBGColorF(0.522F, 0.408F, 0.082F);
                setParticleTextureIndex(114);
                break;
            default:
                this.gravity = 0.007F;
                this.particleMaxAge = (int) (16.0D / (r * 0.8D + 0.2D));
                setRBGColorF(0.92F, 0.782F, 0.72F);
                setParticleTextureIndex(112);
                break;
        }
    }

    static HoneyParticle hang(World world, double x, double y, double z) {
        return new HoneyParticle(world, x, y, z, HANG);
    }

    static HoneyParticle nectar(World world, double x, double y, double z) {
        return new HoneyParticle(world, x, y, z, NECTAR);
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleMaxAge-- <= 0) {
            setDead();
            if (this.stage == HANG) {
                Minecraft.getMinecraft().effectRenderer
                    .addEffect(new HoneyParticle(this.worldObj, this.posX, this.posY, this.posZ, FALL));
            }
            return;
        }
        this.motionY -= this.gravity;
        moveEntity(this.motionX, this.motionY, this.motionZ);
        if (this.stage == HANG) {
            this.motionX *= 0.02D;
            this.motionY *= 0.02D;
            this.motionZ *= 0.02D;
        } else if (this.onGround && (this.stage == FALL || this.stage == NECTAR)) {
            setDead();
            if (this.stage == FALL) {
                Minecraft.getMinecraft().effectRenderer
                    .addEffect(new HoneyParticle(this.worldObj, this.posX, this.posY, this.posZ, LAND));
                float volume = 0.3F + this.rand.nextFloat() * 0.7F;
                this.worldObj.playSound(
                    this.posX,
                    this.posY,
                    this.posZ,
                    FutureOld.MOD_ID + ":block.beehive.drip",
                    volume,
                    1.0F,
                    false);
            }
            return;
        }
        this.motionX *= 0.98D;
        this.motionY *= 0.98D;
        this.motionZ *= 0.98D;
    }
}
