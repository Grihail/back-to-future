package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.client.anim.ModelPart;

/** Llama spit: seven small cubes turned by its yaw and pitch. */
public class RenderLlamaSpit extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/llama/llama_spit.png");

    private final Model model = new Model();

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        GL11.glPushMatrix();
        GL11.glTranslated(x, y + 0.15F, z);
        float yRot = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * partial;
        float xRot = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partial;
        GL11.glRotatef(yRot - 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(xRot, 0.0F, 0.0F, 1.0F);
        bindEntityTexture(entity);
        this.model.render(entity, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    private static final class Model extends ModelBase {

        private final ModelPart root;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 32;
            this.root = new ModelPart(this);
            this.root.child(
                "main",
                new ModelPart(this).box(0, 0, -4.0F, 0.0F, 0.0F, 2, 2, 2)
                    .box(0, 0, 0.0F, -4.0F, 0.0F, 2, 2, 2)
                    .box(0, 0, 0.0F, 0.0F, -4.0F, 2, 2, 2)
                    .box(0, 0, 0.0F, 0.0F, 0.0F, 2, 2, 2)
                    .box(0, 0, 2.0F, 0.0F, 0.0F, 2, 2, 2)
                    .box(0, 0, 0.0F, 2.0F, 0.0F, 2, 2, 2)
                    .box(0, 0, 0.0F, 0.0F, 2.0F, 2, 2, 2)
                    .pose(0.0F, 0.0F, 0.0F));
        }

        @Override
        public void render(Entity entity, float a, float b, float c, float d, float e, float scale) {
            this.root.render(scale);
        }
    }
}
