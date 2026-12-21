package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderPlayerEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityParrot;
import com.futureold.entity.ShoulderParrots;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Parrot renderer with its variant texture, flapping and pose. */
public class RenderParrot extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[EntityParrot.Variant.values().length];

    static {
        // ParrotRenderer.getVariantTexture: the gray one's is parrot_grey
        String[] files = { "parrot_red_blue", "parrot_blue", "parrot_green", "parrot_yellow_blue", "parrot_grey" };
        for (int i = 0; i < files.length; i++) {
            TEXTURES[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/entity/parrot/" + files[i] + ".png");
        }
    }

    private final ModelParrot model;

    public RenderParrot() {
        super(new ModelParrot(), 0.3F);
        this.model = (ModelParrot) this.mainModel;
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        EntityParrot parrot = (EntityParrot) entity;
        float flap = parrot.oFlap + (parrot.flap - parrot.oFlap) * partial;
        float flapSpeed = parrot.oFlapSpeed + (parrot.flapSpeed - parrot.oFlapSpeed) * partial;
        this.model.flapAngle = (MathHelper.sin(flap) + 1.0F) * flapSpeed;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURES[((EntityParrot) entity).getVariant()
            .ordinal()];
    }

    /** Draws parrots sitting on a player's shoulders. */
    public static final class Shoulders {

        private final ModelParrot model = new ModelParrot();

        @SubscribeEvent
        public void onRenderPlayer(RenderPlayerEvent.Specials.Post event) {
            EntityPlayer player = event.entityPlayer;
            int[] parrots = ShoulderParrots.onShoulders(player);
            if (parrots == null) {
                return;
            }
            float partial = event.partialRenderTick;
            float bodyRot = interpolateRotation(player.prevRenderYawOffset, player.renderYawOffset, partial);
            float headRot = interpolateRotation(player.prevRotationYawHead, player.rotationYawHead, partial);
            float yRot = MathHelper.wrapAngleTo180_float(headRot - bodyRot);
            float xRot = player.prevRotationPitch + (player.rotationPitch - player.prevRotationPitch) * partial;
            float walkSpeed = Math.min(
                player.prevLimbSwingAmount + (player.limbSwingAmount - player.prevLimbSwingAmount) * partial,
                1.0F);
            float walkPos = player.limbSwing - player.limbSwingAmount * (1.0F - partial);
            float ageInTicks = player.ticksExisted + partial;
            this.model.flapAngle = 0.0F;
            for (int side = 0; side < 2; side++) {
                int variant = parrots[side];
                if (variant < 0) {
                    continue;
                }
                GL11.glPushMatrix();
                GL11.glTranslatef(side == 0 ? 0.4F : -0.4F, player.isSneaking() ? -1.3F : -1.5F, 0.0F);
                Minecraft.getMinecraft().renderEngine.bindTexture(TEXTURES[variant]);
                this.model.renderPose(ModelParrot.Pose.ON_SHOULDER, walkPos, walkSpeed, ageInTicks, yRot, xRot, 0.0625F);
                GL11.glPopMatrix();
            }
        }

        private static float interpolateRotation(float prev, float now, float partial) {
            float d = MathHelper.wrapAngleTo180_float(now - prev);
            return prev + partial * d;
        }
    }
}
