package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelEnderCrystal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.EndCrystal;

/** End crystal renderer with its base when shown and its beam to its target. */
public class RenderEndCrystal extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        "textures/entity/endercrystal/endercrystal.png");
    private static final ResourceLocation BEAM = new ResourceLocation(
        "textures/entity/endercrystal/endercrystal_beam.png");

    private final ModelBase withBase = new ModelEnderCrystal(0.0F, true);
    private final ModelBase withoutBase = new ModelEnderCrystal(0.0F, false);

    public RenderEndCrystal() {
        this.shadowSize = 0.5F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        EntityEnderCrystal crystal = (EntityEnderCrystal) entity;
        EndCrystal data = EndCrystal.of(crystal);
        float time = crystal.innerRotation + partial;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);
        bindTexture(TEXTURE);
        float bob = MathHelper.sin(time * 0.2F) / 2.0F + 0.5F;
        bob += bob * bob;
        (data.futureold$showsBottom() ? this.withBase : this.withoutBase)
            .render(crystal, 0.0F, time * 3.0F, bob * 0.2F, 0.0F, 0.0F, 0.0625F);
        GL11.glPopMatrix();
        int[] target = data.futureold$getBeamTarget();
        if (target != null) {
            // 26.3's position is the crystal's feet, the top of what holds it: 1.7.10's posY
            double feetY = y;
            float dx = (float) (target[0] + 0.5D - (crystal.prevPosX + (crystal.posX - crystal.prevPosX) * partial));
            float dy = (float) (target[1] + 0.5D - (crystal.prevPosY + (crystal.posY - crystal.prevPosY) * partial));
            float dz = (float) (target[2] + 0.5D - (crystal.prevPosZ + (crystal.posZ - crystal.prevPosZ) * partial));
            GL11.glPushMatrix();
            GL11.glTranslated(x + dx, feetY + dy, z + dz);
            beam(-dx, -dy + crystalY(time), -dz, time);
            GL11.glPopMatrix();
        }
    }

    /** EndCrystalRenderer.getY. */
    private static float crystalY(float time) {
        float hh = MathHelper.sin(time * 0.2F) / 2.0F + 0.5F;
        hh = (hh * hh + hh) * 0.4F;
        return hh - 1.4F;
    }

    /** EnderDragonRenderer.submitCrystalBeams: a cone from narrow (dark) to wide (bright), its texture scrolling. */
    private void beam(float dx, float dy, float dz, float time) {
        float horizontal = MathHelper.sqrt_float(dx * dx + dz * dz);
        float length = MathHelper.sqrt_float(dx * dx + dy * dy + dz * dz);
        GL11.glTranslatef(0.0F, 2.0F, 0.0F);
        GL11.glRotatef((float) (-Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef((float) (-Math.atan2(horizontal, dy) * 180.0D / Math.PI) - 90.0F, 1.0F, 0.0F, 0.0F);
        float v0 = 0.0F - time * 0.01F;
        float v1 = length / 32.0F - time * 0.01F;
        Tessellator t = Tessellator.instance;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_CULL_FACE);
        bindTexture(BEAM);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        t.startDrawingQuads();
        float lastSin = 0.0F;
        float lastCos = 0.75F;
        float lastU = 0.0F;
        for (int i = 1; i <= 8; i++) {
            float sin = MathHelper.sin(i * (float) (Math.PI * 2) / 8.0F) * 0.75F;
            float cos = MathHelper.cos(i * (float) (Math.PI * 2) / 8.0F) * 0.75F;
            float u = i / 8.0F;
            t.setColorOpaque_I(0);
            t.addVertexWithUV(lastSin * 0.2F, lastCos * 0.2F, 0.0D, lastU, v0);
            t.setColorOpaque_I(0xFFFFFF);
            t.addVertexWithUV(lastSin, lastCos, length, lastU, v1);
            t.addVertexWithUV(sin, cos, length, u, v1);
            t.setColorOpaque_I(0);
            t.addVertexWithUV(sin * 0.2F, cos * 0.2F, 0.0D, u, v0);
            lastSin = sin;
            lastCos = cos;
            lastU = u;
        }
        t.draw();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glShadeModel(GL11.GL_FLAT);
        RenderHelper.enableStandardItemLighting();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
