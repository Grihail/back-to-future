package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockCampfire;

/** Campfire client side: the foods on it and its smoke. */
final class CampfireRender extends TileEntitySpecialRenderer {

    private static final ResourceLocation[] SMOKE = new ResourceLocation[12];

    static {
        for (int i = 0; i < SMOKE.length; i++) {
            SMOKE[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/big_smoke_" + i + ".png");
        }
    }

    private EntityItem shown;

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        if (!(te instanceof BlockCampfire.Tile)) {
            return;
        }
        BlockCampfire.Tile t = (BlockCampfire.Tile) te;
        int facing = te.getBlockMetadata() & 3;
        for (int i = 0; i < 4; i++) {
            ItemStack s = t.items[i];
            if (s == null) {
                continue;
            }
            if (this.shown == null || this.shown.worldObj != te.getWorldObj()) {
                this.shown = new EntityItem(te.getWorldObj());
            }
            this.shown.setEntityItemStack(s);
            this.shown.hoverStart = 0.0F;
            GL11.glPushMatrix();
            GL11.glTranslated(x + 0.5D, y + 0.44921875D, z + 0.5D);
            GL11.glRotatef(-((facing + i) % 4) * 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(-0.3125F, -0.3125F, 0.0F);
            GL11.glScalef(0.75F, 0.75F, 0.75F);
            RenderItem.renderInFrame = true;
            RenderManager.instance.renderEntityWithPosYaw(this.shown, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
            RenderItem.renderInFrame = false;
            GL11.glPopMatrix();
        }
    }

    /** 26.3's makeParticles: a puff over the fire (douse: the putting out's, shorter, and some small smoke). */
    static void smoke(World world, int x, int y, int z, boolean signal, boolean douse) {
        Random r = world.rand;
        double px = x + 0.5D + r.nextDouble() / 3.0D * (r.nextBoolean() ? 1 : -1);
        double py = y + r.nextDouble() + r.nextDouble();
        double pz = z + 0.5D + r.nextDouble() / 3.0D * (r.nextBoolean() ? 1 : -1);
        Minecraft.getMinecraft().effectRenderer.addEffect(new Smoke(world, px, py, pz, signal, douse));
        if (douse) {
            world.spawnParticle(
                "smoke",
                x + 0.5D + r.nextDouble() / 4.0D * (r.nextBoolean() ? 1 : -1),
                y + 0.4D,
                z + 0.5D + r.nextDouble() / 4.0D * (r.nextBoolean() ? 1 : -1),
                0.0D,
                0.005D,
                0.0D);
        }
    }

    private static final class Smoke extends EntityFX {

        Smoke(World world, double x, double y, double z, boolean signal, boolean douse) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = 0.0D;
            this.motionY = 0.07D;
            this.motionZ = 0.0D;
            this.particleScale = 3.0F * (this.rand.nextFloat() * 0.5F + 0.5F) * 2.0F;
            this.particleMaxAge = signal ? this.rand.nextInt(50) + 280 : this.rand.nextInt(50) + 80;
            if (douse) {
                this.particleMaxAge = this.rand.nextInt(20) + 40;
            }
            this.particleGravity = 3.0E-6F;
            this.particleAlpha = signal ? 0.95F : 0.9F;
            this.noClip = true;
        }

        @Override
        public int getFXLayer() {
            return 3;
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ < this.particleMaxAge && this.particleAlpha > 0.0F) {
                this.motionX += this.rand.nextFloat() / 5000.0F * (this.rand.nextBoolean() ? 1 : -1);
                this.motionZ += this.rand.nextFloat() / 5000.0F * (this.rand.nextBoolean() ? 1 : -1);
                this.motionY -= this.particleGravity;
                moveEntity(this.motionX, this.motionY, this.motionZ);
                if (this.particleAge >= this.particleMaxAge - 60 && this.particleAlpha > 0.01F) {
                    this.particleAlpha -= 0.015F;
                }
            } else {
                setDead();
            }
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            int frame = Math.min(SMOKE.length - 1, this.particleAge * SMOKE.length / Math.max(1, this.particleMaxAge));
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(SMOKE[frame]);
            // drawn like vanilla particles: blended, no depth write
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
            float s = 0.1F * this.particleScale;
            float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partial - interpPosX);
            float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partial - interpPosY);
            float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partial - interpPosZ);
            t.startDrawingQuads();
            t.setBrightness(getBrightnessForRender(partial));
            t.setColorRGBA_F(1.0F, 1.0F, 1.0F, this.particleAlpha);
            t.addVertexWithUV(x - rx * s - ryz * s, y - rxz * s, z - rz * s - rxy * s, 1, 1);
            t.addVertexWithUV(x - rx * s + ryz * s, y + rxz * s, z - rz * s + rxy * s, 1, 0);
            t.addVertexWithUV(x + rx * s + ryz * s, y + rxz * s, z + rz * s + rxy * s, 0, 0);
            t.addVertexWithUV(x + rx * s - ryz * s, y - rxz * s, z + rz * s - rxy * s, 0, 1);
            t.draw();
            GL11.glDepthMask(true);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        }
    }

}
