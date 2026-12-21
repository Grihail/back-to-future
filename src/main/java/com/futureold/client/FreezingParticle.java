package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/** Freezing particle: a small snowflake that drifts, falls slowly and spins down. */
final class FreezingParticle extends EntityFX {

    private static ResourceLocation[] sprites;

    private final ResourceLocation sprite;
    private final float rotSpeed;
    private final float quadSize;
    private float roll;
    private float oRoll;
    private boolean landed;

    FreezingParticle(World world, double x, double y, double z) {
        super(world, x, y, z, 0.0D, 0.0D, 0.0D);
        if (sprites == null) {
            sprites = new ResourceLocation[6];
            for (int i = 0; i < 6; i++) {
                sprites[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/freezing_" + i + ".png");
            }
        }
        this.sprite = sprites[this.rand.nextInt(sprites.length)];
        this.motionX = (this.rand.nextFloat() * 2.0F - 1.0F) * 0.01F;
        this.motionY = (this.rand.nextFloat() * 2.0F - 1.0F) * 0.01F * 0.25F;
        this.motionZ = (this.rand.nextFloat() * 2.0F - 1.0F) * 0.01F;
        // Particle's quadSize (0.1 * (0.5 to 1) * 2), times 0.81
        this.quadSize = 0.1F * (this.rand.nextFloat() * 0.5F + 0.5F) * 2.0F * 0.80999994F;
        int baseLifetime = (int) (32.0D / (this.rand.nextFloat() * 0.8D + 0.2D));
        this.particleMaxAge = (int) Math.max(baseLifetime * 0.9F, 10.0F);
        this.rotSpeed = (this.rand.nextFloat() - 0.5F) * 0.1F;
        this.roll = this.oRoll = this.rotSpeed * 5.0F;
        this.particleRed = this.particleGreen = this.particleBlue = this.particleAlpha = 1.0F;
        this.noClip = false;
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
        this.oRoll = this.roll;
        this.roll += (float) Math.PI * this.rotSpeed * 2.0F * (float) Math.exp(this.particleAge / -8.0F);
        if (this.onGround && !this.landed) {
            this.particleMaxAge = this.particleAge + 20;
            this.landed = true;
        }
        moveEntity(this.motionX, this.motionY, this.motionZ);
        this.motionY -= 0.003F;
        this.motionY = Math.max(this.motionY, -0.14F);
    }

    @Override
    public int getFXLayer() {
        return 3;
    }

    @Override
    public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(this.sprite);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        float s = this.quadSize;
        float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partial - interpPosX);
        float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partial - interpPosY);
        float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partial - interpPosZ);
        // The billboard's right (rx, 0, rz) and up (ryz, rxz, rxy), turned by the roll about the view
        float angle = this.oRoll + (this.roll - this.oRoll) * partial;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float ax = (rx * cos + ryz * sin) * s;
        float ay = (rxz * sin) * s;
        float az = (rz * cos + rxy * sin) * s;
        float bx = (-rx * sin + ryz * cos) * s;
        float by = (rxz * cos) * s;
        float bz = (-rz * sin + rxy * cos) * s;
        t.startDrawingQuads();
        t.setBrightness(getBrightnessForRender(partial));
        t.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha);
        t.addVertexWithUV(x - ax - bx, y - ay - by, z - az - bz, 1, 1);
        t.addVertexWithUV(x - ax + bx, y - ay + by, z - az + bz, 1, 0);
        t.addVertexWithUV(x + ax + bx, y + ay + by, z + az + bz, 0, 0);
        t.addVertexWithUV(x + ax - bx, y + ay - by, z + az - bz, 0, 1);
        t.draw();
        if (lighting) {
            GL11.glEnable(GL11.GL_LIGHTING);
        }
        if (blend) {
            GL11.glEnable(GL11.GL_BLEND);
        }
    }
}
