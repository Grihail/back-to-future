package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.futureold.block.TrialSpawner;

/** Draws the trial spawner's mob spinning inside it, like a spawner. */
public class TrialSpawnerRender extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        if (!(te instanceof TrialSpawner) || te.getWorldObj() == null) {
            return;
        }
        TrialSpawner t = (TrialSpawner) te;
        Entity display = t.getOrCreateDisplayEntity(t.getState());
        if (display == null) {
            return;
        }
        display.setWorld(te.getWorldObj());
        display.setLocationAndAngles(te.xCoord + 0.5D, te.yCoord, te.zCoord + 0.5D, 0.0F, 0.0F);
        float spin = (float) (t.oSpin + (t.spin - t.oSpin) * partial) * 10.0F;
        float scale = 0.53125F;
        float max = Math.max(display.width, display.height);
        if (max > 1.0F) {
            scale /= max;
        }
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 0.4D, z + 0.5D);
        GL11.glRotatef(spin, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.0F, -0.2F, 0.0F);
        GL11.glRotatef(-30.0F, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(scale, scale, scale);
        RenderManager.instance.renderEntityWithPosYaw(display, 0.0D, 0.0D, 0.0D, 0.0F, partial);
        GL11.glPopMatrix();
    }
}
