package com.futureold.client;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.grihail.modernposes.api.HeldModel;

/** Mace in hand with 26.3's larger handheld transforms. */
public class MaceRender implements HeldModel {

    /** rotation x, y, z, translation x, y, z, scale x, y, z (models/item/handheld_mace.json). */
    private static final float[] FIRST_RIGHT = { 0, -90, 25, 0, 3, 0.8F, 0.9F, 0.9F, 0.9F };
    private static final float[] FIRST_LEFT = { 0, 90, -25, 0, 3, 0.8F, 0.9F, 0.9F, 0.9F };
    private static final float[] THIRD_RIGHT = { 0, -90, 55, 0, 4, 1, 1, 1, 1 };
    private static final float[] THIRD_LEFT = { 0, 90, -55, 0, 4, 1, 1, 1, 1 };

    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partial) {
        float[] d = firstPerson ? left ? FIRST_LEFT : FIRST_RIGHT : left ? THIRD_LEFT : THIRD_RIGHT;
        GL11.glPushMatrix();
        SpearRender.display(d, left);
        SpearRender.sprite(stack.getIconIndex(), stack.hasEffect(0));
        GL11.glPopMatrix();
    }
}
