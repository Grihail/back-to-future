package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.ModelPart;

/** Squid models, adult and baby; tentacles tilt by the renderer's angle. */
public class ModelSquid extends ModelBase {

    private final ModelPart root;
    private final ModelPart[] tentacles = new ModelPart[8];

    public ModelSquid(boolean baby) {
        this.textureWidth = baby ? 32 : 64;
        this.textureHeight = 32;
        this.root = new ModelPart(this);
        if (baby) {
            this.root.child(
                "body",
                new ModelPart(this).box(0, 0, -4.0F, -5.0F, -4.0F, 8, 10, 8)
                    .pose(0.0F, 13.0F, 0.0F));
        } else {
            this.root.child(
                "body",
                new ModelPart(this).box(0, 0, -6.0F, -8.0F, -6.0F, 12, 16, 12, 0.02F)
                    .pose(0.0F, 8.0F, 0.0F));
        }
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI * 2.0D / 8.0D;
            float r = baby ? 3.0F : 5.0F;
            float x = (float) Math.cos(angle) * r;
            float z = (float) Math.sin(angle) * r;
            float yRot = (float) (i * Math.PI * -2.0D / 8.0D + Math.PI / 2);
            ModelPart tentacle = baby ? new ModelPart(this).box(0, 18, -1.0F, -0.5F, -1.0F, 2, 6, 2)
                .pose(x, 18.5F, z, 0.0F, yRot, 0.0F)
                : new ModelPart(this).box(48, 0, -1.0F, 0.0F, -1.0F, 2, 18, 2)
                    .pose(x, 15.0F, z, 0.0F, yRot, 0.0F);
            this.tentacles[i] = this.root.child("tentacle" + i, tentacle);
        }
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float tentacleAngle, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        for (ModelPart tentacle : this.tentacles) {
            tentacle.xRot = tentacleAngle;
        }
        this.root.render(scale);
    }
}
