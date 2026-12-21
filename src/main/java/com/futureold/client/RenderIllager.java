package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.entity.EntityModIllager;
import com.futureold.entity.EntityModMonster;
import com.futureold.entity.EntityPillager;
import com.futureold.entity.EntitySpellcasterIllager;
import com.futureold.item.ItemCrossbow;

/** Illager renderer: banner on the head, crossbow by charge, held items shown only when relevant. */
public class RenderIllager extends RenderBiped {

    private final ModelIllager model;
    private final ResourceLocation texture;
    /** Whether the held item is shown (ItemInHandLayer's own of a renderer), or null for always. */
    private java.util.function.Predicate<EntityLiving> heldShown;

    public RenderIllager(ModelIllager model, String texture) {
        super(model, 0.5F);
        this.model = model;
        this.texture = new ResourceLocation(FutureOld.MOD_ID, texture);
    }

    /** The held item shown only while aggressive (the vindicator's). */
    public RenderIllager heldOnlyWhenAggressive() {
        this.heldShown = e -> e instanceof EntityModMonster && ((EntityModMonster) e).isAggressive();
        return this;
    }

    /** The held item shown only while casting (the evoker's). */
    public RenderIllager heldOnlyWhenCasting() {
        this.heldShown = e -> e instanceof EntitySpellcasterIllager && ((EntitySpellcasterIllager) e).isCastingSpell();
        return this;
    }

    @Override
    public void doRender(EntityLiving e, double x, double y, double z, float yaw, float partial) {
        if (e instanceof EntityModIllager) {
            this.model.setState((EntityModIllager) e, partial);
        }
        super.doRender(e, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityLiving e) {
        return this.texture;
    }

    /** LayerDefinitions' villagerLikeScale (MeshTransformer.scaling(0.9375)). */
    @Override
    protected void preRenderCallback(EntityLivingBase e, float partial) {
        GL11.glScalef(0.9375F, 0.9375F, 0.9375F);
    }

    /** No armor layer. */
    @Override
    protected int shouldRenderPass(EntityLiving e, int pass, float partial) {
        return -1;
    }

    @Override
    protected void renderEquippedItems(EntityLiving e, float partial) {
        ItemStack held = e.getHeldItem();
        if (held != null && this.heldShown != null && !this.heldShown.test(e)) {
            e.setCurrentItemOrArmor(0, null);
            try {
                super.renderEquippedItems(e, partial);
            } finally {
                e.setCurrentItemOrArmor(0, held);
            }
        } else if (held != null && held.getItem() instanceof ItemCrossbow) {
            e.setCurrentItemOrArmor(0, null);
            try {
                super.renderEquippedItems(e, partial);
            } finally {
                e.setCurrentItemOrArmor(0, held);
            }
            GL11.glPushMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            toHand();
            float charging = e instanceof EntityPillager && ((EntityPillager) e).isChargingCrossbow()
                ? ((EntityPillager) e).clientUseTicks + partial
                : -1.0F;
            CrossbowRender.inMobHand(held, charging);
            GL11.glPopMatrix();
        } else {
            super.renderEquippedItems(e, partial);
        }
        ItemStack head = e.getEquipmentInSlot(4);
        if (head != null && head.getItem() instanceof BlockBanner.ItemBanner) {
            renderHeadBanner(head);
        }
    }

    /** Draws a banner worn on the head. */
    private void renderHeadBanner(ItemStack banner) {
        GL11.glPushMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.model.bipedHead.postRender(0.0625F);
        GL11.glTranslatef(0.0F, -0.25F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(0.625F, -0.625F, -0.625F);
        GL11.glTranslatef(0.0F, 1.0F, 0.4375F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(1.5F, 1.5F, 1.5F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        ContainerRenders.drawBanner(
            false,
            0.0F,
            ((BlockBanner.ItemBanner) banner.getItem()).tint(),
            0.0F,
            BannerPatterns.of(banner));
        GL11.glPopMatrix();
    }

    /** ItemInHandLayer: from the right hand (IllagerModel.translateToHand) into the item's space. */
    private void toHand() {
        this.model.bipedRightArm.postRender(0.0625F);
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(1.0F / 16.0F, 2.0F / 16.0F, -10.0F / 16.0F);
    }
}
