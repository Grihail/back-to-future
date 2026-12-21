package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityParrot;

/** Parrot model and its poses: standing, flying, on a shoulder, sitting and partying. */
public class ModelParrot extends ModelBase {

    public enum Pose {
        FLYING,
        STANDING,
        SITTING,
        PARTY,
        ON_SHOULDER
    }

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart tail;
    private final ModelPart leftWing;
    private final ModelPart rightWing;
    private final ModelPart head;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;
    /** The frame's flap angle (ParrotRenderState.flapAngle), set by the renderer. */
    float flapAngle;

    public ModelParrot() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        this.root = new ModelPart(this);
        this.root.child(
            "body",
            part().box(2, 8, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                .pose(0.0F, 16.5F, -3.0F, 0.4937F, 0.0F, 0.0F));
        this.root.child(
            "tail",
            part().box(22, 1, -1.5F, -1.0F, -1.0F, 3, 4, 1)
                .pose(0.0F, 21.07F, 1.16F, 1.015F, 0.0F, 0.0F));
        this.root.child(
            "left_wing",
            part().box(19, 8, -0.5F, 0.0F, -1.5F, 1, 5, 3)
                .pose(1.5F, 16.94F, -2.76F, -0.6981F, (float) -Math.PI, 0.0F));
        this.root.child(
            "right_wing",
            part().box(19, 8, -0.5F, 0.0F, -1.5F, 1, 5, 3)
                .pose(-1.5F, 16.94F, -2.76F, -0.6981F, (float) -Math.PI, 0.0F));
        ModelPart headPart = part().box(2, 2, -1.0F, -1.5F, -1.0F, 2, 3, 2)
            .pose(0.0F, 15.69F, -2.76F);
        headPart.child(
            "head2",
            part().box(10, 0, -1.0F, -0.5F, -2.0F, 2, 1, 4)
                .pose(0.0F, -2.0F, -1.0F));
        headPart.child(
            "beak1",
            part().box(11, 7, -0.5F, -1.0F, -0.5F, 1, 2, 1)
                .pose(0.0F, -0.5F, -1.5F));
        headPart.child(
            "beak2",
            part().box(16, 7, -0.5F, 0.0F, -0.5F, 1, 2, 1)
                .pose(0.0F, -1.75F, -2.45F));
        headPart.child(
            "feather",
            part().box(2, 18, 0.0F, -4.0F, -2.0F, 0, 5, 4)
                .pose(0.0F, -2.15F, 0.15F, -0.2214F, 0.0F, 0.0F));
        this.root.child("head", headPart);
        this.root.child(
            "left_leg",
            part().box(14, 18, -0.5F, 0.0F, -0.5F, 1, 2, 1)
                .pose(1.0F, 22.0F, -1.05F, -0.0299F, 0.0F, 0.0F));
        this.root.child(
            "right_leg",
            part().box(14, 18, -0.5F, 0.0F, -0.5F, 1, 2, 1)
                .pose(-1.0F, 22.0F, -1.05F, -0.0299F, 0.0F, 0.0F));
        this.body = this.root.getChild("body");
        this.tail = this.root.getChild("tail");
        this.leftWing = this.root.getChild("left_wing");
        this.rightWing = this.root.getChild("right_wing");
        this.head = this.root.getChild("head");
        this.leftLeg = this.root.getChild("left_leg");
        this.rightLeg = this.root.getChild("right_leg");
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** ParrotModel.getPose. */
    static Pose poseOf(EntityParrot parrot) {
        if (parrot.isPartyParrot()) {
            return Pose.PARTY;
        }
        if (parrot.isInSittingPose()) {
            return Pose.SITTING;
        }
        return parrot.isFlying() ? Pose.FLYING : Pose.STANDING;
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        renderPose(poseOf((EntityParrot) entity), limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
    }

    /** setupAnim in a pose, then the model. */
    void renderPose(Pose pose, float walkPos, float walkSpeed, float ageInTicks, float yRot, float xRot, float scale) {
        this.root.resetPoseAll();
        setupAnim(pose, walkPos, walkSpeed, ageInTicks, yRot, xRot);
        this.root.render(scale);
    }

    /** ParrotModel.setupAnim (its switch's falling through kept). */
    private void setupAnim(Pose pose, float walkPos, float walkSpeed, float ageInTicks, float yRot, float xRot) {
        prepare(pose);
        this.head.xRot = xRot * (float) (Math.PI / 180.0D);
        this.head.yRot = yRot * (float) (Math.PI / 180.0D);
        switch (pose) {
            case SITTING:
                break;
            case PARTY: {
                float xPos = MathHelper.cos(ageInTicks);
                float yPos = MathHelper.sin(ageInTicks);
                this.head.x += xPos;
                this.head.y += yPos;
                this.head.xRot = 0.0F;
                this.head.yRot = 0.0F;
                this.head.zRot = MathHelper.sin(ageInTicks) * 0.4F;
                this.body.x += xPos;
                this.body.y += yPos;
                this.leftWing.zRot = -0.0873F - this.flapAngle;
                this.leftWing.x += xPos;
                this.leftWing.y += yPos;
                this.rightWing.zRot = 0.0873F + this.flapAngle;
                this.rightWing.x += xPos;
                this.rightWing.y += yPos;
                this.tail.x += xPos;
                this.tail.y += yPos;
                break;
            }
            case STANDING:
                this.leftLeg.xRot = this.leftLeg.xRot + MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
                this.rightLeg.xRot = this.rightLeg.xRot
                    + MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
                // falls through
            default: {
                float bobbingBody = this.flapAngle * 0.3F;
                this.head.y += bobbingBody;
                this.tail.xRot = this.tail.xRot + MathHelper.cos(walkPos * 0.6662F) * 0.3F * walkSpeed;
                this.tail.y += bobbingBody;
                this.body.y += bobbingBody;
                this.leftWing.zRot = -0.0873F - this.flapAngle;
                this.leftWing.y += bobbingBody;
                this.rightWing.zRot = 0.0873F + this.flapAngle;
                this.rightWing.y += bobbingBody;
                this.leftLeg.y += bobbingBody;
                this.rightLeg.y += bobbingBody;
            }
        }
    }

    private void prepare(Pose pose) {
        switch (pose) {
            case FLYING:
                this.leftLeg.xRot += (float) (Math.PI * 2.0D / 9.0D);
                this.rightLeg.xRot += (float) (Math.PI * 2.0D / 9.0D);
                break;
            case SITTING:
                this.head.y += 1.9F;
                this.tail.xRot += (float) (Math.PI / 6.0D);
                this.tail.y += 1.9F;
                this.body.y += 1.9F;
                this.leftWing.zRot = -0.0873F;
                this.leftWing.y += 1.9F;
                this.rightWing.zRot = 0.0873F;
                this.rightWing.y += 1.9F;
                this.leftLeg.y += 1.9F;
                this.rightLeg.y += 1.9F;
                this.leftLeg.xRot += (float) (Math.PI / 2.0D);
                this.rightLeg.xRot += (float) (Math.PI / 2.0D);
                break;
            case PARTY:
                this.leftLeg.zRot = (float) (-Math.PI / 9.0D);
                this.rightLeg.zRot = (float) (Math.PI / 9.0D);
                break;
            default:
                break;
        }
    }
}
