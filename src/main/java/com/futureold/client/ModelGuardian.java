package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import org.lwjgl.opengl.GL11;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityGuardian;
import com.grihail.modernposes.api.ModernPoses;
import com.grihail.modernposes.api.PoseSize;

/** Guardian model: spikes move, eye follows its target, tail beats. */
public class ModelGuardian extends ModelBase {

    private static final float[] SPIKE_X_ROT = { 1.75F, 0.25F, 0.0F, 0.0F, 0.5F, 0.5F, 0.5F, 0.5F, 1.25F, 0.75F, 0.0F,
        0.0F };
    private static final float[] SPIKE_Y_ROT = { 0.0F, 0.0F, 0.0F, 0.0F, 0.25F, 1.75F, 1.25F, 0.75F, 0.0F, 0.0F, 0.0F,
        0.0F };
    private static final float[] SPIKE_Z_ROT = { 0.0F, 0.0F, 0.25F, 1.75F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.75F,
        1.25F };
    private static final float[] SPIKE_X = { 0.0F, 0.0F, 8.0F, -8.0F, -8.0F, 8.0F, 8.0F, -8.0F, 0.0F, 0.0F, 8.0F,
        -8.0F };
    private static final float[] SPIKE_Y = { -8.0F, -8.0F, -8.0F, -8.0F, 0.0F, 0.0F, 0.0F, 0.0F, 8.0F, 8.0F, 8.0F,
        8.0F };
    private static final float[] SPIKE_Z = { 8.0F, -8.0F, 0.0F, 0.0F, -8.0F, -8.0F, 8.0F, 8.0F, 8.0F, -8.0F, 0.0F,
        0.0F };
    public static final float ELDER_GUARDIAN_SCALE = 2.35F;

    private final float scale;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart eye;
    private final ModelPart[] spikeParts = new ModelPart[12];
    private final ModelPart[] tailParts = new ModelPart[3];
    private float partialTicks;

    public ModelGuardian(boolean elder) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.scale = elder ? ELDER_GUARDIAN_SCALE : 1.0F;
        this.root = new ModelPart(this);
        // createBodyLayer
        this.head = this.root.child(
            "head",
            part().box(0, 0, -6.0F, 10.0F, -8.0F, 12, 12, 16)
                .box(0, 28, -8.0F, 10.0F, -6.0F, 2, 12, 12)
                .boxMirrored(0, 28, 6.0F, 10.0F, -6.0F, 2, 12, 12)
                .box(16, 40, -6.0F, 8.0F, -6.0F, 12, 2, 12)
                .box(16, 40, -6.0F, 22.0F, -6.0F, 12, 2, 12));
        for (int i = 0; i < 12; i++) {
            this.spikeParts[i] = this.head.child(
                "spike" + i,
                part().box(0, 0, -1.0F, -4.5F, -1.0F, 2, 9, 2)
                    .pose(
                        getSpikeX(i, 0.0F, 0.0F),
                        getSpikeY(i, 0.0F, 0.0F),
                        getSpikeZ(i, 0.0F, 0.0F),
                        (float) Math.PI * SPIKE_X_ROT[i],
                        (float) Math.PI * SPIKE_Y_ROT[i],
                        (float) Math.PI * SPIKE_Z_ROT[i]));
        }
        this.eye = this.head.child(
            "eye",
            part().box(8, 0, -1.0F, 15.0F, 0.0F, 2, 2, 1)
                .pose(0.0F, 0.0F, -8.25F));
        this.tailParts[0] = this.head.child("tail0", part().box(40, 0, -2.0F, 14.0F, 7.0F, 4, 4, 8));
        this.tailParts[1] = this.tailParts[0].child(
            "tail1",
            part().box(0, 54, 0.0F, 14.0F, 0.0F, 3, 3, 7)
                .pose(-1.5F, 0.5F, 14.0F));
        this.tailParts[2] = this.tailParts[1].child(
            "tail2",
            part().box(41, 32, 0.0F, 14.0F, 0.0F, 2, 2, 6)
                .box(25, 19, 1.0F, 10.5F, 3.0F, 1, 9, 9)
                .pose(0.5F, 0.5F, 6.0F));
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void setLivingAnimations(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partial) {
        this.partialTicks = partial;
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        setupAnim((EntityGuardian) entity, ageInTicks, headYaw, headPitch);
        renderRoot(scale);
    }

    /** The model as its layer has it (ElderGuardianParticle: no animation). */
    public void renderDefault(float scale) {
        this.root.resetPoseAll();
        renderRoot(scale);
    }

    /** The root, scaled for an elder about 24.016 down (where the feet are). */
    private void renderRoot(float scale) {
        if (this.scale != 1.0F) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, 24.016F * (1.0F - this.scale) * scale, 0.0F);
            GL11.glScalef(this.scale, this.scale, this.scale);
            this.root.render(scale);
            GL11.glPopMatrix();
        } else {
            this.root.render(scale);
        }
    }

    private void setupAnim(EntityGuardian guardian, float ageInTicks, float headYaw, float headPitch) {
        float a = this.partialTicks;
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        float withdrawal = (1.0F - guardian.getSpikesAnimation(a)) * 0.55F;
        for (int i = 0; i < 12; i++) {
            this.spikeParts[i].x = getSpikeX(i, ageInTicks, withdrawal);
            this.spikeParts[i].y = getSpikeY(i, ageInTicks, withdrawal);
            this.spikeParts[i].z = getSpikeZ(i, ageInTicks, withdrawal);
        }
        // GuardianRenderer.extractRenderState: its target, else the camera's entity
        Entity lookAt = guardian.hasActiveAttackTarget() ? guardian.getActiveAttackTarget()
            : Minecraft.getMinecraft().renderViewEntity;
        if (lookAt != null) {
            Vec3 eyePosition = eyePosition(guardian, a);
            Vec3 lookAtPosition = eyePosition(lookAt, a);
            Vec3 viewVector = guardian.viewVector(a);
            this.eye.y = lookAtPosition.yCoord - eyePosition.yCoord > 0.0D ? 0.0F : 1.0F;
            viewVector = Vec3.createVectorHelper(viewVector.xCoord, 0.0D, viewVector.zCoord);
            Vec3 delta = Vec3
                .createVectorHelper(
                    eyePosition.xCoord - lookAtPosition.xCoord,
                    0.0D,
                    eyePosition.zCoord - lookAtPosition.zCoord)
                .normalize();
            delta.rotateAroundY((float) (Math.PI / 2.0D));
            double dot = viewVector.dotProduct(delta);
            this.eye.x = MathHelper.sqrt_float((float) Math.abs(dot)) * 2.0F * (float) Math.signum(dot);
        }
        this.eye.visible = true;
        float swim = guardian.getTailAnimation(a);
        this.tailParts[0].yRot = MathHelper.sin(swim) * (float) Math.PI * 0.05F;
        this.tailParts[1].yRot = MathHelper.sin(swim) * (float) Math.PI * 0.1F;
        this.tailParts[2].yRot = MathHelper.sin(swim) * (float) Math.PI * 0.15F;
    }

    /** Entity.getEyePosition(partial): its feet between the ticks, up by its eyes (a player's by its pose). */
    static Vec3 eyePosition(Entity e, float a) {
        double feet = e.lastTickPosY + (e.posY - e.lastTickPosY) * a - e.yOffset;
        return Vec3.createVectorHelper(
            e.lastTickPosX + (e.posX - e.lastTickPosX) * a,
            feet + eyeHeight(e),
            e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * a);
    }

    /** getEyeHeight of 26.3: 1.7.10's players say 0.12 (their posY is their eyes on the own client). */
    static double eyeHeight(Entity e) {
        if (e instanceof EntityPlayer) {
            PoseSize pose = ModernPoses.pose(e);
            return pose != null ? pose.eye : 1.62D;
        }
        return e.getEyeHeight();
    }

    private static float getSpikeOffset(int spike, float ageInTicks, float withdrawal) {
        return 1.0F + MathHelper.cos(ageInTicks * 1.5F + spike) * 0.01F - withdrawal;
    }

    private static float getSpikeX(int spike, float ageInTicks, float withdrawal) {
        return SPIKE_X[spike] * getSpikeOffset(spike, ageInTicks, withdrawal);
    }

    private static float getSpikeY(int spike, float ageInTicks, float withdrawal) {
        return 16.0F + SPIKE_Y[spike] * getSpikeOffset(spike, ageInTicks, withdrawal);
    }

    private static float getSpikeZ(int spike, float ageInTicks, float withdrawal) {
        return SPIKE_Z[spike] * getSpikeOffset(spike, ageInTicks, withdrawal);
    }
}
