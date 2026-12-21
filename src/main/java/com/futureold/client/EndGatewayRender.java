package com.futureold.client;

import java.nio.FloatBuffer;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockEndGateway;
import com.futureold.compat.Height;

/** End gateway renderer: its beam and its faces in the end portal look. */
public class EndGatewayRender extends TileEntitySpecialRenderer {

    private static final ResourceLocation BEAM = new ResourceLocation(FutureOld.MOD_ID,
        "textures/entity/end_portal/end_gateway_beam.png");
    private static final ResourceLocation END_SKY = new ResourceLocation("textures/environment/end_sky.png");
    private static final ResourceLocation END_PORTAL = new ResourceLocation("textures/entity/end_portal.png");
    /** DyeColor.MAGENTA, PURPLE's texture diffuse colors. */
    private static final int MAGENTA = 0xC74EBD, PURPLE = 0x8932B8;

    private final Random random = new Random(31100L);
    private final FloatBuffer buffer = GLAllocation.createDirectFloatBuffer(16);

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
        BlockEndGateway.Tile gateway = (BlockEndGateway.Tile) te;
        GL11.glDisable(GL11.GL_LIGHTING);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        if (gateway.spawning() || gateway.coolingDown()) {
            float scale = gateway.spawning() ? gateway.spawnPercent(partialTicks) : gateway.cooldownPercent(partialTicks);
            double distance = gateway.spawning() ? Height.maxY(te.getWorldObj()) + 1 : 50.0D;
            scale = MathHelper.sin(scale * (float) Math.PI);
            int height = MathHelper.floor_double(scale * distance);
            if (height > 0) {
                float time = te.getWorldObj() != null
                    ? Math.floorMod(te.getWorldObj().getTotalWorldTime(), 40) + partialTicks : 0.0F;
                beam(x, y, z, scale, time, -height, height * 2, gateway.spawning() ? MAGENTA : PURPLE, 0.15F, 0.175F);
            }
        }
        faces(gateway, x, y, z);
        GL11.glEnable(GL11.GL_LIGHTING);
    }

    // ------------------------------------------------------------------ the beam

    /** BeaconRenderer.submitBeaconBeam: the solid inner beam turning, the glow around it (alpha 32). */
    private void beam(double x, double y, double z, float scale, float time, int start, int height, int color,
        float solid, float glow) {
        int end = start + height;
        bindTexture(BEAM);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        float r = (color >> 16 & 255) / 255.0F, g = (color >> 8 & 255) / 255.0F, b = (color & 255) / 255.0F;
        float scroll = height < 0 ? time : -time;
        float texVOff = frac(scroll * 0.2F - MathHelper.floor_float(scroll * 0.1F));
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        GL11.glPushMatrix();
        GL11.glRotatef(time * 2.25F - 45.0F, 0.0F, 1.0F, 0.0F);
        float vv2 = -1.0F + texVOff;
        float vv1 = height * scale * (0.5F / solid) + vv2;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(r, g, b, 1.0F);
        part(t, start, end, 0.0F, solid, solid, 0.0F, -solid, 0.0F, 0.0F, -solid, vv1, vv2);
        t.draw();
        GL11.glPopMatrix();
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glDepthMask(false);
        vv1 = height * scale + vv2;
        t.startDrawingQuads();
        t.setColorRGBA_F(r, g, b, 32.0F / 255.0F);
        part(t, start, end, -glow, -glow, glow, -glow, -glow, glow, glow, glow, vv1, vv2);
        t.draw();
        GL11.glPopMatrix();
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_CULL_FACE);
    }

    private static void part(Tessellator t, int start, int end, float wnx, float wnz, float enx, float enz, float wsx,
        float wsz, float esx, float esz, float vv1, float vv2) {
        quad(t, start, end, wnx, wnz, enx, enz, vv1, vv2);
        quad(t, start, end, esx, esz, wsx, wsz, vv1, vv2);
        quad(t, start, end, enx, enz, esx, esz, vv1, vv2);
        quad(t, start, end, wsx, wsz, wnx, wnz, vv1, vv2);
    }

    private static void quad(Tessellator t, int start, int end, float ax, float az, float bx, float bz, float vv1,
        float vv2) {
        t.addVertexWithUV(ax, end, az, 1.0D, vv1);
        t.addVertexWithUV(ax, start, az, 1.0D, vv2);
        t.addVertexWithUV(bx, start, bz, 0.0D, vv2);
        t.addVertexWithUV(bx, end, bz, 0.0D, vv1);
    }

    private static float frac(float f) {
        return f - MathHelper.floor_float(f);
    }

    // ------------------------------------------------------------------ the faces

    /** Axes of each side (Facing order: down, up, north, south, west, east): its normal, then the two across. */
    private static final int[][] AXES = { { 1, 0, 2 }, { 1, 0, 2 }, { 2, 0, 1 }, { 2, 0, 1 }, { 0, 2, 1 }, { 0, 2, 1 } };

    private void faces(BlockEndGateway.Tile gateway, double x, double y, double z) {
        boolean any = false;
        for (int side = 0; side < 6; side++) {
            any |= gateway.shouldRenderFace(side);
        }
        if (!any) {
            return;
        }
        GL11.glDisable(GL11.GL_CULL_FACE);
        for (int side = 0; side < 6; side++) {
            if (gateway.shouldRenderFace(side)) {
                face(side, x, y, z);
            }
        }
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_GEN_S);
        GL11.glDisable(GL11.GL_TEXTURE_GEN_T);
        GL11.glDisable(GL11.GL_TEXTURE_GEN_R);
        GL11.glDisable(GL11.GL_TEXTURE_GEN_Q);
        GL11.glEnable(GL11.GL_CULL_FACE);
    }

    /** The end portal's 16 layers on one face of the gateway. */
    private void face(int side, double x, double y, double z) {
        int[] axes = AXES[side];
        int a = axes[0], u = axes[1], v = axes[2];
        float sign = (side & 1) == 1 ? 1.0F : -1.0F;
        double[] block = { x, y, z };
        double[] cam = { TileEntityRendererDispatcher.staticPlayerX, TileEntityRendererDispatcher.staticPlayerY,
            TileEntityRendererDispatcher.staticPlayerZ };
        float[] object = { ActiveRenderInfo.objectX, ActiveRenderInfo.objectY, ActiveRenderInfo.objectZ };
        // the face's plane from the camera, along its normal (flipped)
        float plane = sign * (float) (block[a] + (sign > 0 ? 1.0D : 0.0D));
        float camU = (float) cam[u], camV = (float) cam[v], camA = sign * (float) cam[a];
        float objU = object[u], objV = object[v], objA = sign * object[a];
        this.random.setSeed(31100L);
        for (int i = 0; i < 16; i++) {
            GL11.glPushMatrix();
            float depth = 16 - i;
            float texScale = 0.0625F;
            float bright = 1.0F / (depth + 1.0F);
            if (i == 0) {
                bindTexture(END_SKY);
                bright = 0.1F;
                depth = 65.0F;
                texScale = 0.125F;
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }
            if (i == 1) {
                bindTexture(END_PORTAL);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
                texScale = 0.5F;
            }
            float f8 = -plane;
            float f9 = f8 + objA;
            float f10 = f8 + depth + objA;
            float f11 = f9 / f10 + plane;
            float[] shift = new float[3];
            shift[u] = camU;
            shift[v] = camV;
            shift[a] = sign * f11;
            GL11.glTranslatef(shift[0], shift[1], shift[2]);
            GL11.glTexGeni(GL11.GL_S, GL11.GL_TEXTURE_GEN_MODE, GL11.GL_OBJECT_LINEAR);
            GL11.glTexGeni(GL11.GL_T, GL11.GL_TEXTURE_GEN_MODE, GL11.GL_OBJECT_LINEAR);
            GL11.glTexGeni(GL11.GL_R, GL11.GL_TEXTURE_GEN_MODE, GL11.GL_OBJECT_LINEAR);
            GL11.glTexGeni(GL11.GL_Q, GL11.GL_TEXTURE_GEN_MODE, GL11.GL_EYE_LINEAR);
            GL11.glTexGen(GL11.GL_S, GL11.GL_OBJECT_PLANE, plane(u, 1.0F));
            GL11.glTexGen(GL11.GL_T, GL11.GL_OBJECT_PLANE, plane(v, 1.0F));
            GL11.glTexGen(GL11.GL_R, GL11.GL_OBJECT_PLANE, plane(3, 1.0F));
            GL11.glTexGen(GL11.GL_Q, GL11.GL_EYE_PLANE, plane(a, sign));
            GL11.glEnable(GL11.GL_TEXTURE_GEN_S);
            GL11.glEnable(GL11.GL_TEXTURE_GEN_T);
            GL11.glEnable(GL11.GL_TEXTURE_GEN_R);
            GL11.glEnable(GL11.GL_TEXTURE_GEN_Q);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glTranslatef(0.0F, (Minecraft.getSystemTime() % 700000L) / 700000.0F, 0.0F);
            GL11.glScalef(texScale, texScale, texScale);
            GL11.glTranslatef(0.5F, 0.5F, 0.0F);
            GL11.glRotatef((i * i * 4321 + i * 9) * 2.0F, 0.0F, 0.0F, 1.0F);
            GL11.glTranslatef(-0.5F, -0.5F, 0.0F);
            GL11.glTranslatef(-camU, -camV, -camA);
            GL11.glTranslatef(objU * depth / f9, objV * depth / f9, -camA);
            float r = this.random.nextFloat() * 0.5F + 0.1F;
            float g = this.random.nextFloat() * 0.5F + 0.4F;
            float b = this.random.nextFloat() * 0.5F + 0.5F;
            if (i == 0) {
                r = g = b = 1.0F;
            }
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.setColorRGBA_F(r * bright, g * bright, b * bright, 1.0F);
            double p = block[a] + (sign > 0 ? 1.0D : 0.0D);
            double u0 = block[u], v0 = block[v];
            vertex(t, a, u, v, p, u0, v0);
            vertex(t, a, u, v, p, u0, v0 + 1.0D);
            vertex(t, a, u, v, p, u0 + 1.0D, v0 + 1.0D);
            vertex(t, a, u, v, p, u0 + 1.0D, v0);
            t.draw();
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
        }
    }

    private static void vertex(Tessellator t, int a, int u, int v, double pa, double pu, double pv) {
        double[] p = new double[3];
        p[a] = pa;
        p[u] = pu;
        p[v] = pv;
        t.addVertex(p[0], p[1], p[2]);
    }

    /** A plane with only one coordinate (3: w). */
    private FloatBuffer plane(int axis, float value) {
        this.buffer.clear();
        for (int i = 0; i < 4; i++) {
            this.buffer.put(i == axis ? value : 0.0F);
        }
        this.buffer.flip();
        return this.buffer;
    }
}
