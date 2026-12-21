package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.event.RenderPlayerEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityModMonster;
import com.futureold.entity.EntityThrownTrident;
import com.grihail.modernposes.api.HeldModel;
import com.grihail.modernposes.api.ModernPoses;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Trident rendering: in hand, on mobs, thrown, and the riptide spin. */
public final class TridentRender implements HeldModel, IItemRenderer {

    static final ResourceLocation TEXTURE = new ResourceLocation(FutureOld.MOD_ID, "textures/entity/trident/trident.png");
    private static final ResourceLocation RIPTIDE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/trident/trident_riptide.png");
    private static final ResourceLocation GLINT = new ResourceLocation("textures/misc/enchanted_item_glint.png");

    /** rotation x y z, translation x y z, scale of trident_in_hand.json's displays. */
    private static final float[] THIRD_RIGHT = { 0, 60, 0, 11, 17, -2, 1 };
    private static final float[] THIRD_LEFT = { 0, 60, 0, 3, 17, 12, 1 };
    private static final float[] FIRST_RIGHT = { 0, -90, 25, -3, 17, 1, 1 };
    private static final float[] FIRST_LEFT = { 0, 90, -25, 13, 17, 1, 1 };
    /** And trident_throwing.json's (its first person ones are the same). */
    private static final float[] THROW_THIRD_RIGHT = { 0, 90, 180, 8, -17, 9, 1 };
    private static final float[] THROW_THIRD_LEFT = { 0, 90, 180, 8, -17, -7, 1 };

    private static final Model MODEL = new Model();
    private static final SpinModel SPIN = new SpinModel();

    /** TridentModel.createLayer. */
    private static final class Model extends ModelBase {

        final ModelRenderer pole;

        Model() {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.pole = new ModelRenderer(this, 0, 6);
            this.pole.addBox(-0.5F, 2.0F, -0.5F, 1, 25, 1);
            ModelRenderer base = new ModelRenderer(this, 4, 0);
            base.addBox(-1.5F, 0.0F, -0.5F, 3, 2, 1);
            this.pole.addChild(base);
            ModelRenderer left = new ModelRenderer(this, 4, 3);
            left.addBox(-2.5F, -3.0F, -0.5F, 1, 4, 1);
            this.pole.addChild(left);
            ModelRenderer middle = new ModelRenderer(this, 0, 0);
            middle.addBox(-0.5F, -4.0F, -0.5F, 1, 4, 1);
            this.pole.addChild(middle);
            ModelRenderer right = new ModelRenderer(this, 4, 3);
            right.mirror = true;
            right.addBox(1.5F, -3.0F, -0.5F, 1, 4, 1);
            this.pole.addChild(right);
        }
    }

    /** SpinAttackEffectModel.createLayer: two boxes of 16 x 32 x 16, the second higher (64 x 64). */
    private static final class SpinModel extends ModelBase {

        final ModelRenderer[] boxes = new ModelRenderer[2];

        SpinModel() {
            this.textureWidth = 64;
            this.textureHeight = 64;
            for (int i = 0; i < 2; i++) {
                float yOffset = -3.2F + 9.6F * (i + 1);
                this.boxes[i] = new ModelRenderer(this, 0, 0);
                this.boxes[i].addBox(-8.0F, -16.0F + yOffset, -8.0F, 16, 32, 16);
            }
        }
    }

    // ------------------------------------------------------------------ the model

    /** The model with its glint, in the model's space. */
    static void draw(boolean glint) {
        TextureManager textures = Minecraft.getMinecraft()
            .getTextureManager();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        textures.bindTexture(TEXTURE);
        MODEL.pole.render(0.0625F);
        if (glint) {
            glint(textures);
        }
    }

    /** ItemTransform.apply (left hand fixed), the item's -0.5, the special model's scale 1, -1, -1, the model. */
    private static void display(float[] d, boolean leftFix, boolean glint) {
        GL11.glPushMatrix();
        GL11.glTranslatef((leftFix ? -d[3] : d[3]) / 16.0F, d[4] / 16.0F, d[5] / 16.0F);
        GL11.glRotatef(d[0], 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(leftFix ? -d[1] : d[1], 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(leftFix ? -d[2] : d[2], 0.0F, 0.0F, 1.0F);
        GL11.glScalef(d[6], d[6], d[6]);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        GL11.glScalef(1.0F, -1.0F, -1.0F);
        draw(glint);
        GL11.glPopMatrix();
    }

    /** The enchantment's shimmer over the model (RenderTypes.entitySolidGlint), as 1.7.10's RenderItem draws it. */
    private static void glint(TextureManager textures) {
        GL11.glDepthFunc(GL11.GL_EQUAL);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        textures.bindTexture(GLINT);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE);
        GL11.glColor4f(0.5F * 0.76F, 0.25F * 0.76F, 0.8F * 0.76F, 1.0F);
        long time = Minecraft.getSystemTime();
        for (int pass = 0; pass < 2; pass++) {
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPushMatrix();
            GL11.glScalef(0.125F, 0.125F, 0.125F);
            GL11.glTranslatef((time % (pass == 0 ? 3000L : 4873L)) / (pass == 0 ? 3000.0F : 4873.0F) * 8.0F, 0.0F, 0.0F);
            GL11.glRotatef(pass == 0 ? -50.0F : 10.0F, 0.0F, 0.0F, 1.0F);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            MODEL.pole.render(0.0625F);
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
        }
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ in the hands

    /** A player's hands (Modern Poses). */
    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partialTicks) {
        float[] d;
        if (firstPerson) {
            d = left ? FIRST_LEFT : FIRST_RIGHT;
        } else if (using) {
            d = left ? THROW_THIRD_LEFT : THROW_THIRD_RIGHT;
        } else {
            d = left ? THIRD_LEFT : THIRD_RIGHT;
        }
        display(d, left, stack.hasEffect(0));
    }

    /** In 26.3's item space of a mob's right hand (ItemInHandLayer's): held, or raised to throw while used. */
    public static void inMobHand(ItemStack stack, boolean using) {
        display(using ? THROW_THIRD_RIGHT : THIRD_RIGHT, false, stack.hasEffect(0));
    }

    // ------------------------------------------------------------------ a mob's hand (Forge)

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.EQUIPPED;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return false;
    }

    /** A mob's or an armor stand's hand: 1.7.10's plain item transform undone, then 26.3's ItemInHandLayer. */
    @Override
    public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
        boolean using = data.length > 1 && data[1] instanceof EntityModMonster && ((EntityModMonster) data[1]).isUsingItem();
        GL11.glPushMatrix();
        GL11.glRotatef(-20.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(-60.0F, 0.0F, 0.0F, 1.0F);
        GL11.glScalef(1.0F / 0.375F, 1.0F / 0.375F, 1.0F / 0.375F);
        GL11.glTranslatef(-0.25F, -0.1875F, 0.1875F);
        GL11.glTranslatef(0.0625F, -0.4375F, -0.0625F);
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(1.0F / 16.0F, 2.0F / 16.0F, -10.0F / 16.0F);
        inMobHand(stack, using);
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ the thrown trident

    /** ThrownTridentRenderer: turned to its flight (y - 90, then z + 90). */
    public static final class Thrown extends Render {

        @Override
        public void doRender(Entity e, double x, double y, double z, float yaw, float partial) {
            EntityThrownTrident t = (EntityThrownTrident) e;
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(t.prevRotationYaw + (t.rotationYaw - t.prevRotationYaw) * partial - 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(t.prevRotationPitch + (t.rotationPitch - t.prevRotationPitch) * partial + 90.0F, 0.0F, 0.0F,
                1.0F);
            GL11.glEnable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
            draw(t.isFoil());
            GL11.glDisable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
            GL11.glPopMatrix();
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity e) {
            return TEXTURE;
        }
    }

    // ------------------------------------------------------------------ the riptide's spin

    /** SpinAttackEffectLayer: around a player in the spin pose, in the body's space. */
    @SubscribeEvent
    public void onSpecials(RenderPlayerEvent.Specials.Post event) {
        EntityPlayer p = event.entityPlayer;
        if (!ModernPoses.isSpinAttack(p)) {
            return;
        }
        float age = p.ticksExisted + event.partialRenderTick;
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(RIPTIDE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        for (int i = 0; i < 2; i++) {
            float scale = 0.75F * (i + 1);
            GL11.glPushMatrix();
            GL11.glRotatef(MathHelper.wrapAngleTo180_float(age * -(45 + (i + 1) * 5)), 0.0F, 1.0F, 0.0F);
            GL11.glScalef(scale, scale, scale);
            SPIN.boxes[i].render(0.0625F);
            GL11.glPopMatrix();
        }
    }
}
