package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityFox;

/** Fox renderer: variant texture, sleep and pounce poses, and the item in its mouth. */
public class RenderFox extends RenderLiving {

    /** [variant][asleep][baby]. */
    private static final ResourceLocation[][][] TEXTURES = {
        { { texture("fox"), texture("fox_baby") }, { texture("fox_sleep"), texture("fox_sleep_baby") } },
        { { texture("fox_snow"), texture("fox_snow_baby") },
            { texture("fox_snow_sleep"), texture("fox_snow_sleep_baby") } } };

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/fox/" + name + ".png");
    }

    private final ModelFox adult = new ModelFox(false);
    private final ModelFox baby = new ModelFox(true);
    private RenderItem items;

    public RenderFox() {
        super(new ModelFox(false), 0.4F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        ModelFox model = entity.isChild() ? this.baby : this.adult;
        model.partialTicks = partial;
        this.mainModel = model;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityFox fox = (EntityFox) entity;
        return TEXTURES[fox.getVariant()][fox.isSleeping() ? 1 : 0][fox.isChild() ? 1 : 0];
    }

    /** setupRotations: pouncing or face down, turned by its pitch. */
    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float bodyRot, float partial) {
        super.rotateCorpse(entity, ageInTicks, bodyRot, partial);
        EntityFox fox = (EntityFox) entity;
        if (fox.isPouncing() || fox.isFaceplanted()) {
            float xRot = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partial;
            GL11.glRotatef(-xRot, 1.0F, 0.0F, 0.0F);
        }
    }

    /** FoxHeldItemLayer.submit. */
    @Override
    protected void renderEquippedItems(EntityLivingBase entity, float partial) {
        ItemStack held = entity.getHeldItem();
        if (held == null) {
            return;
        }
        if (this.items == null) {
            this.items = new RenderItem() {

                @Override
                public boolean shouldBob() {
                    return false;
                }

                @Override
                public boolean shouldSpreadItems() {
                    return false;
                }
            };
            this.items.setRenderManager(RenderManager.instance);
        }
        EntityFox fox = (EntityFox) entity;
        ModelFox model = (ModelFox) this.mainModel;
        boolean sleeping = fox.isSleeping();
        boolean isBaby = fox.isChild();
        // the layer's yRot and xRot: the head's turn from the body and its pitch
        float bodyRot = interpolateRotation(entity.prevRenderYawOffset, entity.renderYawOffset, partial);
        float headRot = interpolateRotation(entity.prevRotationYawHead, entity.rotationYawHead, partial);
        float yRot = headRot - bodyRot;
        float xRot = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partial;
        GL11.glPushMatrix();
        GL11.glTranslatef(model.head.x / 16.0F, model.head.y / 16.0F, model.head.z / 16.0F);
        if (isBaby) {
            GL11.glScalef(0.75F, 0.75F, 0.75F);
        }
        GL11.glRotatef(fox.getHeadRollAngle(partial) * (180.0F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(yRot, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(xRot, 1.0F, 0.0F, 0.0F);
        if (isBaby) {
            if (sleeping) {
                GL11.glTranslatef(0.4F, 0.26F, 0.15F);
            } else {
                GL11.glTranslatef(0.06F, 0.26F, -0.5F);
            }
        } else if (sleeping) {
            GL11.glTranslatef(0.46F, 0.26F, 0.22F);
        } else {
            GL11.glTranslatef(0.06F, 0.27F, -0.5F);
        }
        GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
        if (sleeping) {
            GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
        }
        EntityItem shown = new EntityItem(entity.worldObj, 0.0D, 0.0D, 0.0D, held);
        shown.hoverStart = 0.0F;
        this.items.doRender(shown, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
        GL11.glPopMatrix();
    }

    /** RendererLivingEntity's interpolateRotation (private there). */
    private static float interpolateRotation(float from, float to, float partial) {
        float d = to - from;
        while (d < -180.0F) {
            d += 360.0F;
        }
        while (d >= 180.0F) {
            d -= 360.0F;
        }
        return from + partial * d;
    }
}
