package com.futureold.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.item.ItemSpear;
import com.grihail.modernposes.api.Hand;
import com.grihail.modernposes.api.HeldModel;
import com.grihail.modernposes.api.ModernHands;
import com.grihail.modernposes.api.SpearMotion;

/** Spear in the hands with its stab and charge animations. */
public final class SpearRender implements HeldModel {

    private static final ResourceLocation GLINT = new ResourceLocation("textures/misc/enchanted_item_glint.png");

    /** rotation x y z, translation x y z, scale x y z of spear_in_hand.json. */
    private static final float[] FIRST_RIGHT = { -20, 90, -35, 3.13F, 2, 0.13F, 1.36F, 1.36F, 0.68F };
    private static final float[] FIRST_LEFT = { -20, -90, 35, 3.13F, 2, 0.13F, 1.36F, 1.36F, 0.68F };
    private static final float[] THIRD_RIGHT = { 5, 270, -40, 0, 2, 2, 1.7F, 1.7F, 0.85F };
    private static final float[] THIRD_LEFT = { 5, -270, 40, 0, 2, 2, 1.7F, 1.7F, 0.85F };

    /** Client world tick of each player's last charged hit (LivingEntity.lastKineticHitFeedbackTime). */
    private static final Map<Integer, Long> HIT = new HashMap<>();

    /** A charged hit of this player (SignNet): its sound here, and the spear's jolt. */
    public static void onKineticHit(int entityId) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) {
            return;
        }
        long now = mc.theWorld.getTotalWorldTime();
        Long last = HIT.get(entityId);
        if (last != null && now - last <= 10) {
            return;
        }
        HIT.put(entityId, now);
        net.minecraft.entity.Entity e = mc.theWorld.getEntityByID(entityId);
        if (e instanceof EntityPlayer && ((EntityPlayer) e).getItemInUse() != null
            && ((EntityPlayer) e).getItemInUse()
                .getItem() instanceof ItemSpear) {
            ItemSpear spear = (ItemSpear) ((EntityPlayer) e).getItemInUse()
                .getItem();
            mc.theWorld.playSound(e.posX, e.posY, e.posZ, spear.sound("hit"), 1.0F, 1.0F, false);
        }
    }

    private static float ticksSinceHit(EntityLivingBase e, float partial) {
        Long last = HIT.get(e.getEntityId());
        return last == null ? 1000.0F : e.worldObj.getTotalWorldTime() - last + partial;
    }

    @Override
    public boolean ownSwing(ItemStack stack) {
        return true;
    }

    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partial) {
        if (!(holder instanceof EntityPlayer) || !(stack.getItem() instanceof ItemSpear)) {
            return;
        }
        EntityPlayer p = (EntityPlayer) holder;
        ItemSpear spear = (ItemSpear) stack.getItem();
        Hand hand = left ? Hand.OFF : Hand.MAIN;
        float invert = left ? -1.0F : 1.0F;
        float useTicks = ModernHands.useTicks(p, hand, partial);
        float swing = ModernHands.swingProgress(p, hand, partial);
        float hit = ticksSinceHit(p, partial);
        GL11.glPushMatrix();
        if (firstPerson) {
            if (using && useTicks > 0.0F) {
                firstPersonUse(spear, stack, useTicks, invert, hit);
            } else if (swing > 0.0F) {
                firstPersonAttack(swing, invert);
            }
            display(left ? FIRST_LEFT : FIRST_RIGHT, left);
        } else {
            if (swing > 0.0F && !left) {
                // SpearAnimations.thirdPersonAttackItem
                float d = SpearMotion.stabAttack(swing) - SpearMotion.stabRetract(swing);
                around(-70.0F * d, 1, 0, 0, 0.0F, -0.125F, 0.125F);
                GL11.glTranslatef(0.0F, spear.forwardMovement(stack) * d, 0.0F);
            }
            if (useTicks > 0.0F) {
                thirdPersonUse(spear, stack, useTicks, swing, invert, hit);
            }
            display(left ? THIRD_LEFT : THIRD_RIGHT, left);
        }
        sprite(spear.inHandIcon(), stack.hasEffect(0));
        GL11.glPopMatrix();
    }

    /** SpearAnimations.thirdPersonUseItem. */
    private static void thirdPersonUse(ItemSpear spear, ItemStack stack, float time, float swing, float invert,
        float hitTicks) {
        float attack = SpearMotion.stabAttack(swing), retract = SpearMotion.stabRetract(swing);
        SpearMotion.Use u = new SpearMotion.Use(spear, stack, time);
        float raised = 1.0F - SpearMotion.outBack(1.0F - u.raise);
        float hit = SpearMotion.hitFeedback(hitTicks);
        GL11.glTranslatef(0.0F, -hit * 0.4F, -spear.forwardMovement(stack) * (raised - u.raiseBack) + hit);
        around(-(70.0F * (u.raise - u.raiseBack) - 40.0F * (attack - retract)), 1, 0, 0, 0.0F, -0.03125F, 0.125F);
        around(invert * 90.0F * (u.raise - u.sway + 3.0F * retract + attack), 0, 1, 0, 0.0F, 0.0F, 0.125F);
    }

    /** SpearAnimations.firstPersonUse. */
    private static void firstPersonUse(ItemSpear spear, ItemStack stack, float time, float invert, float hitTicks) {
        SpearMotion.Use u = new SpearMotion.Use(spear, stack, time);
        GL11.glTranslatef(
            invert * (u.raise * 0.15F + u.raiseEnd * -0.05F + u.sway * -0.1F + u.swaySlow * 0.005F),
            u.raise * -0.075F + u.raiseMiddle * 0.075F + u.swayFast * 0.01F,
            u.raiseStart * 0.05F + u.raiseEnd * -0.05F + u.swaySlow * 0.005F);
        around(
            -65.0F * SpearMotion.inOutBack(u.raise) - 35.0F * u.lower + 100.0F * u.raiseBack - 0.5F * u.swayFast,
            1,
            0,
            0,
            0.0F,
            0.1F,
            0.0F);
        around(
            -(invert * (-90.0F * SpearMotion.progress(u.raise, 0.5F, 0.55F) + 90.0F * u.sway + 2.0F * u.swaySlow)),
            0,
            1,
            0,
            invert * 0.15F,
            0.0F,
            0.0F);
        GL11.glTranslatef(0.0F, -SpearMotion.hitFeedback(hitTicks), 0.0F);
    }

    /** SpearAnimations.firstPersonAttack. */
    private static void firstPersonAttack(float attack, float invert) {
        float start = SpearMotion.inOutSine(SpearMotion.progress(attack, 0.0F, 0.05F));
        float middle = SpearMotion.outBack(SpearMotion.progress(attack, 0.05F, 0.2F));
        float end = SpearMotion.inOutExpo(SpearMotion.progress(attack, 0.4F, 1.0F));
        GL11.glTranslatef(invert * 0.1F * (start - middle), -0.075F * (start - end), 0.65F * (start - middle));
        GL11.glRotatef(-70.0F * (start - end), 1.0F, 0.0F, 0.0F);
        GL11.glTranslatef(0.0F, 0.0F, -0.25F * (end - middle));
    }

    /** PoseStack.rotateAround: degrees about an axis through a point. */
    private static void around(float degrees, float ax, float ay, float az, float px, float py, float pz) {
        GL11.glTranslatef(px, py, pz);
        GL11.glRotatef(degrees, ax, ay, az);
        GL11.glTranslatef(-px, -py, -pz);
    }

    /** ItemTransform.apply (the left hand fix for left hands), into the model's 0..1 space. */
    static void display(float[] d, boolean leftFix) {
        GL11.glTranslatef((leftFix ? -d[3] : d[3]) / 16.0F, d[4] / 16.0F, d[5] / 16.0F);
        GL11.glRotatef(d[0], 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(leftFix ? -d[1] : d[1], 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(leftFix ? -d[2] : d[2], 0.0F, 0.0F, 1.0F);
        GL11.glScalef(d[6], d[7], d[8]);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
    }

    /** item/generated: the sprite from z 7.5 to 8.5 px, its edges filled in, with the glint if enchanted. */
    static void sprite(IIcon icon, boolean glint) {
        sprite(icon, glint, TextureMap.locationItemsTexture, 0xFFFFFF);
    }

    /** The same of a sprite of that atlas (a block item's: the blocks'), tinted (a render pass's color). */
    static void sprite(IIcon icon, boolean glint, net.minecraft.util.ResourceLocation atlas, int color) {
        if (icon == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        mc.getTextureManager()
            .bindTexture(atlas);
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, 8.5F / 16.0F);
        GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        Tessellator t = Tessellator.instance;
        ItemRenderer.renderItemIn2D(
            t,
            icon.getMinU(),
            icon.getMinV(),
            icon.getMaxU(),
            icon.getMaxV(),
            icon.getIconWidth(),
            icon.getIconHeight(),
            0.0625F);
        if (glint) {
            // ItemRenderer.renderItem's glint
            GL11.glDepthFunc(GL11.GL_EQUAL);
            GL11.glDisable(GL11.GL_LIGHTING);
            mc.getTextureManager()
                .bindTexture(GLINT);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(768, 1, 1, 0);
            GL11.glColor4f(0.5F * 0.76F, 0.25F * 0.76F, 0.8F * 0.76F, 1.0F);
            for (int pass = 0; pass < 2; pass++) {
                GL11.glMatrixMode(GL11.GL_TEXTURE);
                GL11.glPushMatrix();
                GL11.glScalef(0.125F, 0.125F, 0.125F);
                float shift = (Minecraft.getSystemTime() % (pass == 0 ? 3000L : 4873L))
                    / (pass == 0 ? 3000.0F : 4873.0F)
                    * 8.0F;
                GL11.glTranslatef(shift, 0.0F, 0.0F);
                GL11.glRotatef(pass == 0 ? -50.0F : 10.0F, 0.0F, 0.0F, 1.0F);
                ItemRenderer.renderItemIn2D(t, 0.0F, 0.0F, 1.0F, 1.0F, 256, 256, 0.0625F);
                GL11.glPopMatrix();
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
            }
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        GL11.glPopMatrix();
    }
}
