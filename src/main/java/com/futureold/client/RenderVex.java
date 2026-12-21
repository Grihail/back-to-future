package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityVex;

/** Translucent full-bright vex renderer with the held item in its right hand. */
public class RenderVex extends RenderLiving {

    private static final ResourceLocation VEX = new ResourceLocation(FutureOld.MOD_ID, "textures/entity/illager/vex.png");
    private static final ResourceLocation VEX_CHARGING = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/illager/vex_charging.png");
    /** item/handheld's thirdperson_righthand: rotation 0, -90, 55, translation 0, 4, 0.5, scale 0.85. */
    private static final float[] THIRD_RIGHT = { 0, -90, 55, 0, 4, 0.5F, 0.85F, 0.85F, 0.85F };

    private final ModelVex vexModel;

    public RenderVex() {
        super(new ModelVex(), 0.3F);
        this.vexModel = (ModelVex) this.mainModel;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity e) {
        return e instanceof EntityVex && ((EntityVex) e).isCharging() ? VEX_CHARGING : VEX;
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
        // translateToHand: the root, the body, the arm; 0.55 the size, the main arm's offset
        this.vexModel.root.postRender(0.0625F);
        this.vexModel.body.postRender(0.0625F);
        this.vexModel.rightArm.postRender(0.0625F);
        GL11.glScalef(0.55F, 0.55F, 0.55F);
        GL11.glTranslatef(0.046875F, -0.15625F, 0.078125F);
        // ItemInHandLayer: into the item's space
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(1.0F / 16.0F, 0.125F, -0.625F);
        if (held.getItem()
            .requiresMultipleRenderPasses() || held.getItem() instanceof net.minecraft.item.ItemBlock) {
            this.renderManager.itemRenderer.renderItem(e, held, 0);
        } else {
            SpearRender.display(THIRD_RIGHT, false);
            SpearRender.sprite(held.getIconIndex(), held.hasEffect(0));
        }
        GL11.glPopMatrix();
    }
}
