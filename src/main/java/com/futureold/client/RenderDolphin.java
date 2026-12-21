package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/** Dolphin renderer: adult or baby model and the item it carries in its mouth. */
public class RenderDolphin extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/dolphin/dolphin.png");
    private static final ResourceLocation BABY = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/dolphin/dolphin_baby.png");

    private final ModelDolphin adult = new ModelDolphin(false);
    private final ModelDolphin baby = new ModelDolphin(true);
    private RenderItem items;

    public RenderDolphin() {
        super(new ModelDolphin(false), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLiving) entity).isChild() ? BABY : TEXTURE;
    }

    /** DolphinCarryingItemLayer.submit. */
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
        float xRot = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partial;
        float angle = MathHelper.abs(xRot) / 60.0F;
        GL11.glPushMatrix();
        if (xRot < 0.0F) {
            GL11.glTranslatef(0.0F, 1.0F - angle * 0.5F, -1.0F + angle * 0.5F);
        } else {
            GL11.glTranslatef(0.0F, 1.0F + angle * 0.8F, -1.0F + angle * 0.2F);
        }
        // the model's space is upside down
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        EntityItem shown = new EntityItem(entity.worldObj, 0.0D, 0.0D, 0.0D, held);
        shown.hoverStart = 0.0F;
        this.items.doRender(shown, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
        GL11.glPopMatrix();
    }
}
