package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityHappyGhast;

/** Happy ghast model with ropes and harness (goggles down while ridden); tentacles swing. */
public class ModelHappyGhast extends ModelBase {

    public enum Kind {
        BODY,
        ROPES,
        HARNESS
    }

    private static final float BODY_SQUEEZE = 0.9375F;

    private final Kind kind;
    private final ModelPart root;
    private ModelPart body;
    private final ModelPart[] tentacles = new ModelPart[9];
    private ModelPart goggles;

    public ModelHappyGhast(Kind kind, boolean baby) {
        this.kind = kind;
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (kind == Kind.HARNESS) {
            // HappyGhastHarnessModel.createHarnessLayer
            this.root.child("harness", part().box(0, 0, -8.0F, -16.0F, -8.0F, 16, 16, 16)
                .pose(0.0F, 24.0F, 0.0F));
            this.goggles = this.root.child(
                "goggles",
                part().box(0, 32, -8.0F, -2.5F, -2.5F, 16, 5, 5, 0.15F)
                    .pose(0.0F, 14.0F, -5.5F));
        } else {
            // HappyGhastModel.createBodyLayer (ropes: CubeDeformation 0.2)
            float g = kind == Kind.ROPES ? 0.2F : 0.0F;
            this.body = this.root.child("body", part().box(0, 0, -8.0F, -8.0F, -8.0F, 16, 16, 16, g)
                .pose(0.0F, 16.0F, 0.0F));
            if (baby) {
                this.body.child(
                    "inner_body",
                    part().box(0, 32, -8.0F, -16.0F, -8.0F, 16, 16, 16, g - 0.5F)
                        .pose(0.0F, 8.0F, 0.0F));
            }
            float[][] t = { { -3.75F, -5.0F, 5 }, { 1.25F, -5.0F, 7 }, { 6.25F, -5.0F, 4 }, { -6.25F, 0.0F, 5 },
                { -1.25F, 0.0F, 5 }, { 3.75F, 0.0F, 7 }, { -3.75F, 5.0F, 8 }, { 1.25F, 5.0F, 8 }, { 6.25F, 5.0F, 5 } };
            for (int i = 0; i < 9; i++) {
                this.tentacles[i] = this.body.child(
                    "tentacle" + i,
                    part().box(0, 0, -1.0F, 0.0F, -1.0F, 2, (int) t[i][2], 2, g)
                        .pose(t[i][0], 7.0F, t[i][1]));
            }
        }
        // MeshTransformer.scaling(4), then for a ghastling BABY_TRANSFORMER (its harness's twice)
        float[] pose = scaling(0.0F, 1.0F, 4.0F);
        if (baby) {
            pose = scaling(pose[0], pose[1], EntityHappyGhast.BABY_SCALE);
            if (kind == Kind.HARNESS) {
                pose = scaling(pose[0], pose[1], EntityHappyGhast.BABY_SCALE);
            }
        }
        this.root.y = pose[0];
        this.root.xScale = pose[1];
        this.root.yScale = pose[1];
        this.root.zScale = pose[1];
    }

    /** MeshTransformer.scaling on the root's pose {y, scale}: scaled, then moved 24.016 * (1 - factor) down. */
    private static float[] scaling(float y, float scale, float factor) {
        return new float[] { y * factor + 24.016F * (1.0F - factor), scale * factor };
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale, entity);
        this.root.render(scale);
    }

    @Override
    public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale, Entity entity) {
        EntityHappyGhast g = (EntityHappyGhast) entity;
        if (this.kind == Kind.HARNESS) {
            if (g.riddenByEntity != null) {
                this.goggles.xRot = 0.0F;
                this.goggles.y = 14.0F;
            } else {
                this.goggles.xRot = -0.7854F;
                this.goggles.y = 9.0F;
            }
            return;
        }
        float s = g.getBodyItem() != null ? BODY_SQUEEZE : 1.0F;
        this.body.xScale = s;
        this.body.yScale = s;
        this.body.zScale = s;
        // GhastModel.animateTentacles
        for (int i = 0; i < this.tentacles.length; i++) {
            this.tentacles[i].xRot = 0.2F * MathHelper.sin(ageInTicks * 0.3F + i) + 0.4F;
        }
    }
}
