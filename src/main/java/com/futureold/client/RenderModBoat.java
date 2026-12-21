package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityModBoat;

/** Boats and rafts, with or without a chest, with paddles and the hit shake. */
public final class RenderModBoat extends Render {

    private static final class Model extends ModelBase {

        final ModelRenderer[] body;
        final ModelRenderer[] paddles = new ModelRenderer[2];
        /** 26.3's water_patch: the top of the hull, drawn into the depth only, hides the water inside. */
        ModelRenderer waterPatch;

        Model(boolean raft, boolean chest) {
            this.textureWidth = 128;
            this.textureHeight = chest ? 128 : 64;
            java.util.List<ModelRenderer> parts = new java.util.ArrayList<>();
            float pi = (float) Math.PI;
            if (raft) {
                ModelRenderer bottom = part(0, 0, 0, -2.1F, 1, pi / 2, 0, 0);
                bottom.addBox(-14, -11, -4, 28, 20, 4);
                bottom.setTextureOffset(0, 0);
                bottom.addBox(-14, -9, -8, 28, 16, 4);
                parts.add(bottom);
                this.paddles[0] = paddle(0, 24, -1.001F, 3, -4, 9, 0);
                this.paddles[1] = paddle(40, 24, 0.001F, 3, -4, -9, pi);
            } else {
                ModelRenderer bottom = part(0, 0, 0, 3, 1, pi / 2, 0, 0);
                bottom.addBox(-14, -9, -3, 28, 16, 3);
                parts.add(bottom);
                parts.add(box(0, 19, -13, -7, -1, 18, 6, 2, -15, 4, 4, 0, pi * 3 / 2, 0));
                parts.add(box(0, 27, -8, -7, -1, 16, 6, 2, 15, 4, 0, 0, pi / 2, 0));
                parts.add(box(0, 35, -14, -7, -1, 28, 6, 2, 0, 4, -9, 0, pi, 0));
                parts.add(box(0, 43, -14, -7, -1, 28, 6, 2, 0, 4, 9, 0, 0, 0));
                this.waterPatch = box(0, 0, -14, -9, -3, 28, 16, 3, 0, -3, 1, pi / 2, 0, 0);
                this.paddles[0] = paddle(62, 0, -1.001F, 3, -5, 9, 0);
                this.paddles[1] = paddle(62, 20, 0.001F, 3, -5, -9, pi);
            }
            if (chest) {
                float dy = raft ? -5.1F : 0.0F;
                parts.add(box(0, 76, 0, 0, 0, 12, 8, 12, -2, -5 + dy, -6, 0, -pi / 2, 0));
                parts.add(box(0, 59, 0, 0, 0, 12, 4, 12, -2, -9 + dy, -6, 0, -pi / 2, 0));
                parts.add(box(0, 59, 0, 0, 0, 2, 4, 1, -1, -6 + dy, -1, 0, -pi / 2, 0));
            }
            this.body = parts.toArray(new ModelRenderer[0]);
        }

        private ModelRenderer part(int u, int v, float px, float py, float pz, float rx, float ry, float rz) {
            ModelRenderer r = new ModelRenderer(this, u, v);
            r.setRotationPoint(px, py, pz);
            r.rotateAngleX = rx;
            r.rotateAngleY = ry;
            r.rotateAngleZ = rz;
            return r;
        }

        private ModelRenderer box(int u, int v, float x, float y, float z, int w, int h, int d, float px, float py,
            float pz, float rx, float ry, float rz) {
            ModelRenderer r = part(u, v, px, py, pz, rx, ry, rz);
            r.addBox(x, y, z, w, h, d);
            return r;
        }

        private ModelRenderer paddle(int u, int v, float bladeX, float px, float py, float pz, float ry) {
            ModelRenderer r = part(u, v, px, py, pz, 0, ry, (float) (Math.PI / 16));
            r.addBox(-1, 0, -5, 2, 2, 18);
            r.addBox(bladeX, -3, 8, 1, 6, 7);
            return r;
        }

        /** 26.3's animatePaddle. */
        void row(int side, float time) {
            ModelRenderer p = this.paddles[side];
            p.rotateAngleX = clampedLerp(-(float) Math.PI / 3, -(float) Math.PI / 12, (MathHelper.sin(-time) + 1) / 2);
            p.rotateAngleY = clampedLerp(
                -(float) Math.PI / 4,
                (float) Math.PI / 4,
                (MathHelper.sin(-time + 1.0F) + 1) / 2);
            if (side == 1) {
                p.rotateAngleY = (float) Math.PI - p.rotateAngleY;
            }
        }

        private static float clampedLerp(float a, float b, float t) {
            return t < 0 ? a : t > 1 ? b : a + (b - a) * t;
        }

        void draw() {
            for (ModelRenderer r : this.body) {
                r.render(0.0625F);
            }
            this.paddles[0].render(0.0625F);
            this.paddles[1].render(0.0625F);
        }
    }

    private final Model[] models = { new Model(false, false), new Model(false, true), new Model(true, false),
        new Model(true, true) };

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        EntityModBoat boat = (EntityModBoat) entity;
        LeashRender.renderBoat(boat, x, y, z, partial);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y + 0.375D, z);
        GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        float hurt = boat.hurtTime() - partial;
        float damage = Math.max(0.0F, boat.damage() - partial);
        if (hurt > 0.0F) {
            GL11.glRotatef(MathHelper.sin(hurt) * hurt * damage / 10.0F * boat.hurtDir(), 1.0F, 0.0F, 0.0F);
        }
        // Rocking over a bubble column (26.3's BoatRenderer: about the axis (1, 0, 1))
        float bubble = boat.bubbleAngle(partial);
        if (bubble != 0.0F) {
            GL11.glRotatef(bubble, 1.0F, 0.0F, 1.0F);
        }
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        bindEntityTexture(entity);
        Model model = this.models[(boat.isRaft() ? 2 : 0) + (boat.chest ? 1 : 0)];
        model.row(0, boat.rowingTime(0, partial));
        model.row(1, boat.rowingTime(1, partial));
        model.draw();
        GL11.glPopMatrix();
        // its passengers before its water patch, which would hide what is drawn after it below the rim
        drawRiders(boat, partial);
        if (model.waterPatch != null) {
            float hurtAngle = hurt > 0.0F ? MathHelper.sin(hurt) * hurt * damage / 10.0F * boat.hurtDir() : 0.0F;
            PATCHES.add(new Patch(model.waterPatch, x, y, z, yaw, hurtAngle, bubble));
            drawPatches();
        }
    }

    /** Set while a boat draws its passengers (MixinRenderManager lets them through then only). */
    public static boolean drawingRiders;

    /** Whether an entity sits in a boat (drawn by its boat, not in the world's run of entities). */
    public static boolean inBoat(Entity e) {
        return EntityModBoat.inBoat(e);
    }

    private static void drawRiders(EntityModBoat boat, float partial) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        drawingRiders = true;
        try {
            for (Entity rider : new Entity[] { boat.riddenByEntity, boat.backRider() }) {
                if (rider == null || rider == mc.renderViewEntity && mc.gameSettings.thirdPersonView == 0
                    && !mc.renderViewEntity.isPlayerSleeping()) {
                    continue;
                }
                net.minecraft.client.renderer.entity.RenderManager.instance.renderEntitySimple(rider, partial);
            }
        } finally {
            drawingRiders = false;
        }
    }

    /** A boat's water patch to draw once all the entities are drawn. */
    private static final class Patch {

        final net.minecraft.client.model.ModelRenderer part;
        final double x, y, z;
        final float yaw, hurt, bubble;

        Patch(net.minecraft.client.model.ModelRenderer part, double x, double y, double z, float yaw, float hurt,
            float bubble) {
            this.part = part;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.hurt = hurt;
            this.bubble = bubble;
        }
    }

    private static final java.util.List<Patch> PATCHES = new java.util.ArrayList<>();

    /** Draws the water patches after the passengers, so they don't hide the passengers' lower parts. */
    private static void drawPatches() {
        if (PATCHES.isEmpty()) {
            return;
        }
        // all its faces (the passengers' drawing leaves faces culled, and at some angles the patch was not drawn)
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_CULL_FACE);
        // no texture or alpha test, or a passenger's clear pixels would cut holes in the patch
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColorMask(false, false, false, false);
        for (Patch p : PATCHES) {
            GL11.glPushMatrix();
            GL11.glTranslated(p.x, p.y + 0.375D, p.z);
            GL11.glRotatef(180.0F - p.yaw, 0.0F, 1.0F, 0.0F);
            if (p.hurt != 0.0F) {
                GL11.glRotatef(p.hurt, 1.0F, 0.0F, 0.0F);
            }
            if (p.bubble != 0.0F) {
                GL11.glRotatef(p.bubble, 1.0F, 0.0F, 1.0F);
            }
            GL11.glScalef(-1.0F, -1.0F, 1.0F);
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            p.part.render(0.0625F);
            GL11.glPopMatrix();
        }
        GL11.glColorMask(true, true, true, true);
        GL11.glPopAttrib();
        if (cull) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
        PATCHES.clear();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityModBoat boat = (EntityModBoat) entity;
        return new ResourceLocation(
            FutureOld.MOD_ID,
            "textures/entity/" + (boat.chest ? "chest_boat/" : "boat/") + EntityModBoat.TYPES[boat.type] + ".png");
    }

}
