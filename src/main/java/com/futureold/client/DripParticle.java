package com.futureold.client;

import net.minecraft.block.material.Material;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/** A drop from pointed dripstone: hangs under the tip, falls, splashes or lingers on the ground. */
final class DripParticle extends EntityFX {

    private final boolean lava;
    /** Crying obsidian's tear: purple, glowing, lands as lava does (26.3's DRIPPING_OBSIDIAN_TEAR). */
    private final boolean tear;
    private int hang = 40;

    DripParticle(World world, double x, double y, double z, boolean lava) {
        this(world, x, y, z, lava ? 1 : 0);
    }

    /** 0 water, 1 lava, 2 crying obsidian's tear. */
    DripParticle(World world, double x, double y, double z, int kind) {
        super(world, x, y, z, 0.0D, 0.0D, 0.0D);
        this.motionX = this.motionY = this.motionZ = 0.0D;
        this.lava = kind != 0;
        this.tear = kind == 2;
        if (this.tear) {
            setRBGColorF(0.51171875F, 0.03125F, 0.890625F);
        } else if (this.lava) {
            setRBGColorF(1.0F, 0.2857143F, 0.083333336F);
        } else {
            setRBGColorF(0.2F, 0.3F, 1.0F);
        }
        setParticleTextureIndex(113);
        setSize(0.01F, 0.01F);
        this.particleGravity = 0.06F;
        this.particleMaxAge = this.hang + (int) (64.0D / (Math.random() * 0.8D + 0.2D));
    }

    @Override
    public int getBrightnessForRender(float partial) {
        return this.lava ? 0xF000F0 : super.getBrightnessForRender(partial);
    }

    @Override
    public float getBrightness(float partial) {
        return this.lava ? 1.0F : super.getBrightness(partial);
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
        if (this.hang > 0) {
            this.hang--;
            if (this.lava && !this.tear) {
                // 26.3's CoolingDripHangParticle
                this.particleGreen = 16.0F / (40 - this.hang + 16);
                this.particleBlue = 4.0F / (40 - this.hang + 8);
            }
            if (this.hang == 0) {
                setParticleTextureIndex(112);
            }
            return;
        }
        this.motionY -= this.particleGravity;
        moveEntity(this.motionX, this.motionY, this.motionZ);
        this.motionX *= 0.98D;
        this.motionY *= 0.98D;
        this.motionZ *= 0.98D;
        if (this.onGround) {
            if (!this.lava) {
                setDead();
                this.worldObj.spawnParticle("splash", this.posX, this.posY, this.posZ, 0.0D, 0.0D, 0.0D);
                return;
            }
            setParticleTextureIndex(114);
            this.particleMaxAge = Math.min(this.particleMaxAge, this.particleAge + 16);
            this.motionX *= 0.7D;
            this.motionZ *= 0.7D;
        }
        Material m = this.worldObj
            .getBlock(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ))
            .getMaterial();
        if (m.isLiquid()) {
            setDead();
        }
    }

}
