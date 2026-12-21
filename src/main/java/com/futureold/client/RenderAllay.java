package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/** Allay renderer: translucent, fully lit, with the held item in its right hand. */
public class RenderAllay extends RenderLiving {

    private static final ResourceLocation ALLAY_TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/allay/allay.png");

    private final ModelAllay allayModel;

    public RenderAllay() {
        super(new ModelAllay(), 0.4F);
        this.allayModel = (ModelAllay) this.mainModel;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity e) {
        return ALLAY_TEXTURE;
    }

    /** entityTranslucent: blended. */
    @Override
    protected void renderModel(EntityLivingBase e, float limbSwing, float limbAmount, float age, float headYaw,
        float headPitch, float scale) {
        bindEntityTexture(e);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
        this.mainModel.render(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
    }

    @Override
    protected void renderEquippedItems(EntityLivingBase e, float partial) {
        ItemStack held = e.getHeldItem();
        if (held == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        // translateToHand
        this.allayModel.root.postRender(0.0625F);
        this.allayModel.body.postRender(0.0625F);
        GL11.glTranslatef(0.0F, 0.0625F, 0.1875F);
        GL11.glRotatef(this.allayModel.rightArm.rotateAngleX * (180.0F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
        GL11.glScalef(0.7F, 0.7F, 0.7F);
        GL11.glTranslatef(0.0625F, 0.0F, 0.0F);
        // ItemInHandLayer: into the item's space
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(1.0F / 16.0F, 2.0F / 16.0F, -10.0F / 16.0F);
        RenderCopperGolem.drawHeld(this.renderManager, e, held);
        GL11.glPopMatrix();
    }
}
