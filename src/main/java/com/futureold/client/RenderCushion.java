package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityCushion;

/** Cushion: a 16 x 4 x 16 pad, with its name when looked at. */
final class RenderCushion extends Render {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[16];

    static {
        for (int i = 0; i < 16; i++) {
            TEXTURES[i] = new ResourceLocation(
                FutureOld.MOD_ID,
                "textures/entity/cushion/" + EntityCushion.COLORS[i] + "_cushion.png");
        }
    }

    private final ModelRenderer pad;

    RenderCushion() {
        ModelBase model = new ModelBase() {};
        model.textureWidth = 64;
        model.textureHeight = 64;
        this.pad = new ModelRenderer(model, 0, 0);
        this.pad.addBox(-31.0F, -4.0F, -1.0F, 16, 4, 16, -0.005F);
        this.pad.setRotationPoint(23.0F, 4.0F, -7.0F);
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        EntityCushion cushion = (EntityCushion) entity;
        bindEntityTexture(entity);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        // Its direction's turn (of 90 degrees), then upside down as entity models are
        float turn = (MathHelper.floor_double(entity.rotationYaw / 90.0F + 0.5D) & 3) * 90.0F;
        GL11.glRotatef(180.0F - turn, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        GL11.glTranslatef(0.0F, -0.25F, 0.0F);
        this.pad.render(0.0625F);
        GL11.glPopMatrix();
        String name = cushion.getName();
        if (!name.isEmpty() && this.renderManager.field_147941_i == entity && Minecraft.isGuiEnabled()) {
            func_147906_a(entity, name, x, y, z, 64);
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURES[((EntityCushion) entity).getColor()];
    }

}
