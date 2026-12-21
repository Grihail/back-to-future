package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.EntityShulker;

/** Shulker renderer: the shell with a peeking lid and the head inside, colored texture, no shadow. */
public class RenderShulker extends RenderLiving {

    public RenderShulker() {
        super(new Model(), 0.0F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        String color = ((EntityShulker) entity).getColorName();
        return ContainerRenders.texture("entity/shulker/shulker" + (color == null ? "" : "_" + color));
    }

    /** getRenderOffset: off its place while it slides in. */
    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        double[] offset = ((EntityShulker) entity).getRenderPosition(partial);
        if (offset != null) {
            x += offset[0];
            y += offset[1];
            z += offset[2];
        }
        super.doRender(entity, x, y, z, yaw, partial);
    }

    /** setupRotations: the body turned half round more, then up from the attach face about its middle. */
    @Override
    protected void rotateCorpse(EntityLivingBase entity, float age, float bodyYaw, float partial) {
        super.rotateCorpse(entity, age, bodyYaw + 180.0F, partial);
        GL11.glTranslatef(0.0F, 0.5F, 0.0F);
        rotate(((EntityShulker) entity).getAttachFace() ^ 1);
        GL11.glTranslatef(0.0F, -0.5F, 0.0F);
    }

    /** Direction.getRotation of a side (1.7.10's order, which is 26.3's) as GL turns. */
    static void rotate(int side) {
        switch (side) {
            case 0:
                GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
                break;
            case 2:
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
                break;
            case 3:
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                break;
            case 4:
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
                break;
            case 5:
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(-90.0F, 0.0F, 0.0F, 1.0F);
                break;
            default:
                break;
        }
    }

    /** Draws the lid with a polygon offset so it doesn't flicker where it meets the base. */
    static void renderLid(ModelRenderer lid, float scale) {
        GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glPolygonOffset(-1.0F, -1.0F);
        lid.render(scale);
        GL11.glPolygonOffset(0.0F, 0.0F);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
    }

    /** ShulkerModel.createBodyLayer: lid and base on 64 x 64, the head in them. */
    private static final class Model extends ModelBase {

        private final ModelRenderer lid;
        private final ModelRenderer base;
        private final ModelRenderer head;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.lid = new ModelRenderer(this, 0, 0);
            this.lid.addBox(-8.0F, -16.0F, -8.0F, 16, 12, 16);
            this.lid.setRotationPoint(0.0F, 24.0F, 0.0F);
            this.base = new ModelRenderer(this, 0, 28);
            this.base.addBox(-8.0F, -8.0F, -8.0F, 16, 8, 16);
            this.base.setRotationPoint(0.0F, 24.0F, 0.0F);
            this.head = new ModelRenderer(this, 0, 52);
            this.head.addBox(-3.0F, 0.0F, -3.0F, 6, 6, 6);
            this.head.setRotationPoint(0.0F, 12.0F, 0.0F);
        }

        @Override
        public void render(Entity entity, float swing, float swingAmount, float ageInTicks, float headYaw,
            float headPitch, float scale) {
            setRotationAngles(swing, swingAmount, ageInTicks, headYaw, headPitch, scale, entity);
            this.base.render(scale);
            renderLid(this.lid, scale);
            this.head.render(scale);
        }

        /** setupAnim (headYaw is the head's turn from the body). */
        @Override
        public void setRotationAngles(float swing, float swingAmount, float ageInTicks, float headYaw, float headPitch,
            float scale, Entity entity) {
            float partial = ageInTicks - entity.ticksExisted;
            float peekAmount = ((EntityShulker) entity).getClientPeekAmount(partial);
            float bs = (0.5F + peekAmount) * (float) Math.PI;
            float q = -1.0F + MathHelper.sin(bs);
            float extra = 0.0F;
            if (bs > (float) Math.PI) {
                extra = MathHelper.sin(ageInTicks * 0.1F) * 0.7F;
            }
            this.lid.setRotationPoint(0.0F, 16.0F + MathHelper.sin(bs) * 8.0F + extra, 0.0F);
            if (peekAmount > 0.3F) {
                this.lid.rotateAngleY = q * q * q * q * (float) Math.PI * 0.125F;
            } else {
                this.lid.rotateAngleY = 0.0F;
            }
            this.head.rotateAngleX = headPitch * (float) (Math.PI / 180.0D);
            this.head.rotateAngleY = (headYaw - 180.0F) * (float) (Math.PI / 180.0D);
        }
    }
}
