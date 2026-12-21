package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.EntityOminousItemSpawner;

/** Ominous item spawner renderer: its item grows in and spins at full light. */
public class RenderOminousItemSpawner extends Render {

    private static final float ROTATION_SPEED = 40.0F;
    private static final int TICKS_SCALING = 50;

    private EntityItem shown;

    public RenderOminousItemSpawner() {
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        ItemStack item = ((EntityOminousItemSpawner) entity).getItem();
        if (item == null) {
            return;
        }
        if (this.shown == null || this.shown.worldObj != entity.worldObj) {
            this.shown = new EntityItem(entity.worldObj);
        }
        this.shown.setEntityItemStack(item);
        this.shown.hoverStart = 0.0F;
        this.shown.age = 0;
        float age = entity.ticksExisted + partial;
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        if (age <= TICKS_SCALING) {
            float s = Math.min(age, TICKS_SCALING) / TICKS_SCALING;
            GL11.glScalef(s, s, s);
        }
        GL11.glRotatef(MathHelper.wrapAngleTo180_float(age * ROTATION_SPEED), 0.0F, 1.0F, 0.0F);
        float bx = OpenGlHelper.lastBrightnessX, by = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        boolean frame = RenderItem.renderInFrame;
        RenderItem.renderInFrame = false;
        RenderManager.instance.renderEntityWithPosYaw(this.shown, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
        RenderItem.renderInFrame = frame;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, bx, by);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationItemsTexture;
    }
}
