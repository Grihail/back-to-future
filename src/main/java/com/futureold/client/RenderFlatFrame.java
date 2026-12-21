package com.futureold.client;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderItemInFrameEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.EntityFlatFrame;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Item frame on a floor or ceiling: vanilla's wall frame turned to lie on the block. */
public final class RenderFlatFrame extends Render {

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        EntityFlatFrame f = (EntityFlatFrame) entity;
        // A glow one by the glow item frame's renderer (its back)
        Render vanilla = RenderManager.instance.getEntityClassRenderObject(
            f.glow ? com.futureold.entity.EntityGlowItemFrame.class : EntityItemFrame.class);
        GL11.glPushMatrix();
        GL11.glTranslated(
            x + f.field_146063_b + 0.5D - f.posX,
            y + f.cellY() - f.posY,
            z + f.field_146062_d + 0.5D - f.posZ);
        // The wall's way (south) turned down (up under a ceiling); the item's top south (north) before the turn
        GL11.glRotatef(f.ceiling ? 180.0F - 90.0F * f.turn : -90.0F * f.turn, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(f.ceiling ? -90.0F : 90.0F, 1.0F, 0.0F, 0.0F);
        float saved = f.rotationYaw;
        f.rotationYaw = 0.0F;
        // Vanilla's renderer puts the frame at the middle of the place north of its tile: here, the origin
        vanilla.doRender(
            f,
            f.posX - f.field_146063_b - 0.5D,
            f.posY - f.field_146064_c - 0.5D,
            f.posZ - (f.field_146062_d - 1) - 0.5D,
            0.0F,
            partial);
        f.rotationYaw = saved;
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }

    /** Draws the item 1/32 higher, as 26.3 does on a floor, so nearby blocks don't cover it. */
    @SubscribeEvent
    public void onItemInFrame(RenderItemInFrameEvent event) {
        if (event.entityItemFrame instanceof EntityFlatFrame) {
            // Out of the frame (vanilla's matrix here: z toward the viewer)
            GL11.glTranslatef(0.0F, 0.0F, 0.03125F);
        }
    }

}
