package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.client.anim.NautilusAnimation;
import com.futureold.entity.EntityModNautilus;

/** Nautilus model, with its zombie corals, armor and saddle variants. */
public class ModelNautilus extends ModelBase {

    public enum Kind {
        ADULT,
        BABY,
        CORAL,
        ARMOR,
        SADDLE
    }

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart corals;
    private final KeyframeAnimation swimAnimation;

    public ModelNautilus(Kind kind) {
        boolean baby = kind == Kind.BABY;
        this.textureWidth = baby ? 64 : 128;
        this.textureHeight = baby ? 64 : 128;
        this.root = new ModelPart(this);
        ModelPart nautilus;
        if (baby) {
            // NautilusModel.createBabyBodyLayer
            nautilus = this.root.child("root", part().pose(-0.5F, 28.0F, -0.5F));
            nautilus.child(
                "shell",
                part().box(0, 0, -6.0F, -4.0F, -1.0F, 7, 4, 7)
                    .box(0, 11, -6.0F, 0.0F, -1.0F, 7, 4, 9)
                    .box(23, 11, -6.0F, 0.0F, 5.0F, 7, 4, 0)
                    .pose(3.0F, -8.0F, -2.0F));
            this.body = nautilus.child(
                "body",
                part().box(0, 24, -2.5F, -3.01F, -1.0F, 5, 4, 7)
                    .box(0, 35, -2.5F, -3.01F, 4.1F, 5, 4, 0)
                    .pose(0.5F, -5.0F, 3.0F));
            this.body.child(
                "upper_mouth",
                part().box(24, 24, -2.5F, -1.0F, 0.0F, 5, 2, 2, -0.001F)
                    .pose(0.0F, -2.01F, 3.9F));
            this.body.child(
                "inner_mouth",
                part().box(24, 32, -1.5F, -1.0F, -1.0F, 3, 2, 2)
                    .pose(0.0F, -1.01F, 4.9F));
            this.body.child(
                "lower_mouth",
                part().box(24, 28, -2.5F, -1.0F, 0.0F, 5, 2, 2, -0.001F)
                    .pose(0.0F, -0.01F, 3.9F));
            this.corals = null;
        } else {
            // NautilusModel.createBodyMesh, its shell as the kind makes it
            nautilus = this.root.child("root", part().pose(0.0F, 29.0F, -6.0F));
            ModelPart shell;
            if (kind == Kind.SADDLE) {
                shell = part().box(0, 0, -7.0F, -10.0F, -7.0F, 14, 10, 16, 0.2F);
            } else {
                float g = kind == Kind.ARMOR ? 0.01F : 0.0F;
                shell = part().box(0, 0, -7.0F, -10.0F, -7.0F, 14, 10, 16, g)
                    .box(0, 26, -7.0F, 0.0F, -7.0F, 14, 8, 20, g)
                    .box(48, 26, -7.0F, 0.0F, 6.0F, 14, 8, 0);
            }
            nautilus.child("shell", shell.pose(0.0F, -13.0F, 5.0F));
            this.body = nautilus.child(
                "body",
                part().box(0, 54, -5.0F, -4.51F, -3.0F, 10, 8, 14)
                    .box(0, 76, -5.0F, -4.51F, 7.0F, 10, 8, 0)
                    .pose(0.0F, -8.5F, 12.3F));
            this.body.child(
                "upper_mouth",
                part().box(54, 54, -5.0F, -2.0F, 0.0F, 10, 4, 4, -0.001F)
                    .pose(0.0F, -2.51F, 7.0F));
            this.body.child(
                "inner_mouth",
                part().box(54, 70, -3.0F, -2.0F, -0.5F, 6, 4, 4)
                    .pose(0.0F, -0.51F, 7.5F));
            this.body.child(
                "lower_mouth",
                part().box(54, 62, -5.0F, -1.98F, 0.0F, 10, 4, 4, -0.001F)
                    .pose(0.0F, 1.49F, 7.0F));
            this.corals = kind == Kind.CORAL ? corals(shell) : null;
        }
        this.swimAnimation = NautilusAnimation.SWIMMING.bake(this.root);
    }

    /** ZombieNautilusCoralModel.createBodyLayer: four corals on the shell. */
    private ModelPart corals(ModelPart shell) {
        float q = 0.7854F;
        ModelPart corals = shell.child("corals", part().pose(8.0F, 4.5F, -8.0F));
        ModelPart yellow = corals.child("yellow_coral", part().pose(0.0F, -11.0F, 11.0F));
        yellow.child(
            "yellow_coral_second",
            part().box(0, 85, -4.5F, -3.5F, 0.0F, 6, 8, 0)
                .pose(0.0F, 0.0F, 2.0F, 0.0F, -q, 0.0F));
        yellow.child(
            "yellow_coral_first",
            part().box(0, 85, -4.5F, -3.5F, 0.0F, 6, 8, 0)
                .pose(0.0F, 0.0F, 0.0F, 0.0F, q, 0.0F));
        ModelPart pink = corals.child(
            "pink_coral",
            part().box(-8, 94, -4.5F, 4.5F, 0.0F, 6, 0, 8)
                .pose(-12.5F, -18.0F, 11.0F));
        pink.child(
            "pink_coral_second",
            part().box(-8, 94, -3.0F, 0.0F, -4.0F, 6, 0, 8)
                .pose(-1.5F, 4.5F, 4.0F, 0.0F, 0.0F, 1.5708F));
        ModelPart blue = corals.child("blue_coral", part().pose(-14.0F, 0.0F, 5.5F));
        blue.child(
            "blue_second",
            part().box(0, 102, -3.5F, -5.5F, 0.0F, 5, 10, 0)
                .pose(0.0F, 0.0F, -2.0F, 0.0F, q, 0.0F));
        blue.child(
            "blue_first",
            part().box(0, 102, -3.5F, -5.5F, 0.0F, 5, 10, 0)
                .pose(0.0F, 0.0F, 0.0F, 0.0F, -q, 0.0F));
        ModelPart red = corals.child("red_coral", part().pose(0.0F, 0.0F, 0.0F));
        red.child(
            "red_coral_second",
            part().box(0, 112, -2.5F, -5.5F, 0.0F, 4, 10, 0)
                .pose(-0.5F, -1.0F, 1.5F, 0.0F, -0.829F, 0.0F));
        red.child(
            "red_coral_first",
            part().box(0, 112, -4.5F, -5.5F, 0.0F, 6, 10, 0)
                .pose(0.0F, 0.0F, 0.0F, 0.0F, q, 0.0F));
        return corals;
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        // applyBodyRotation
        float yRot = MathHelper.clamp_float(headYaw, -10.0F, 10.0F);
        float xRot = MathHelper.clamp_float(headPitch, -10.0F, 10.0F);
        this.body.yRot = yRot * (float) (Math.PI / 180.0D);
        this.body.xRot = xRot * (float) (Math.PI / 180.0D);
        this.swimAnimation.applyWalk(limbSwing + ageInTicks / 5.0F, limbSwingAmount + 0.2F, 2.0F, 3.0F);
        if (this.corals != null) {
            this.corals.visible = !(entity instanceof EntityModNautilus)
                || ((EntityModNautilus) entity).getBodyArmor() == null;
        }
        this.root.render(scale);
    }
}
