package com.futureold.client;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.grihail.modernposes.api.HeldModel;

/** Goat horn in hand: its display transforms, held up to the mouth while tooting. */
public class GoatHornRender implements HeldModel {

    /** rotation x, y, z, translation x, y, z, scale x, y, z (models/item/goat_horn.json). */
    private static final float[] FIRST_RIGHT = { 0, -90, 25, 1.13F, 3.2F, 1.13F, 0.68F, 0.68F, 0.68F };
    private static final float[] FIRST_LEFT = { 0, 90, -25, 1.13F, 3.2F, 1.13F, 0.68F, 0.68F, 0.68F };
    private static final float[] THIRD_RIGHT = { 0, 180, 0, 0, 3, 1, 0.55F, 0.55F, 0.55F };
    private static final float[] THIRD_LEFT = { 0, 0, 0, 0, 3, 1, 0.55F, 0.55F, 0.55F };
    /** models/item/tooting_goat_horn.json. */
    private static final float[] TOOTING_FIRST_RIGHT = { 0, -55, -5, -1, -2.5F, -7.5F, 1, 1, 1 };
    private static final float[] TOOTING_FIRST_LEFT = { 0, 115, 5, 0, -2.5F, -7.5F, 1, 1, 1 };
    private static final float[] TOOTING_THIRD_RIGHT = { 0, -125, 0, -1, 2, 2, 0.5F, 0.5F, 0.5F };
    private static final float[] TOOTING_THIRD_LEFT = { 0, 55, 0, -1, 2, 2, 0.5F, 0.5F, 0.5F };

    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partial) {
        float[] d;
        if (using) {
            d = firstPerson ? left ? TOOTING_FIRST_LEFT : TOOTING_FIRST_RIGHT
                : left ? TOOTING_THIRD_LEFT : TOOTING_THIRD_RIGHT;
        } else {
            d = firstPerson ? left ? FIRST_LEFT : FIRST_RIGHT : left ? THIRD_LEFT : THIRD_RIGHT;
        }
        GL11.glPushMatrix();
        SpearRender.display(d, left);
        SpearRender.sprite(stack.getIconIndex(), stack.hasEffect(0));
        GL11.glPopMatrix();
    }
}
