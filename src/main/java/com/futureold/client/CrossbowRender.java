package com.futureold.client;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import org.lwjgl.opengl.GL11;

import com.futureold.item.ItemCrossbow;
import com.grihail.modernposes.api.Hand;
import com.grihail.modernposes.api.HeldModel;
import com.grihail.modernposes.api.ModernHands;

/** Crossbow in hand with 26.3's display transforms and charge sprites. */
public final class CrossbowRender implements HeldModel {

    private static final float[] THIRD_RIGHT = { -90, 0, -60, 2, 0.1F, -3, 0.9F, 0.9F, 0.9F };
    private static final float[] THIRD_LEFT = { -90, 0, 30, 2, 0.1F, -3, 0.9F, 0.9F, 0.9F };
    private static final float[] FIRST_RIGHT = { -90, 0, -55, 1.13F, 3.2F, 1.13F, 0.68F, 0.68F, 0.68F };
    private static final float[] FIRST_LEFT = { -90, 0, 35, 1.13F, 3.2F, 1.13F, 0.68F, 0.68F, 0.68F };

    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partial) {
        if (!(stack.getItem() instanceof ItemCrossbow)) {
            return;
        }
        float ticks = -1.0F;
        if (using && holder instanceof EntityPlayer) {
            ticks = ModernHands.useTicks((EntityPlayer) holder, left ? Hand.OFF : Hand.MAIN, partial);
        }
        GL11.glPushMatrix();
        SpearRender.display(firstPerson ? left ? FIRST_LEFT : FIRST_RIGHT : left ? THIRD_LEFT : THIRD_RIGHT, left);
        SpearRender.sprite(((ItemCrossbow) stack.getItem()).icon(stack, ticks), stack.hasEffect(0));
        GL11.glPopMatrix();
    }

    /** In a mob's right hand's item space (ItemInHandLayer's): pulled for the ticks it has charged (below 0: not). */
    public static void inMobHand(ItemStack stack, float chargingTicks) {
        IIcon icon = ((ItemCrossbow) stack.getItem()).icon(stack, chargingTicks);
        SpearRender.display(THIRD_RIGHT, false);
        SpearRender.sprite(icon, stack.hasEffect(0));
    }
}
