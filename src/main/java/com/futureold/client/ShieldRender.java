package com.futureold.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.entity.Shields;
import com.futureold.item.ItemShield;
import com.grihail.modernposes.api.HeldModel;

/** Shield model with its banner layers and glint, drawn in hand and as an item. */
public final class ShieldRender implements IItemRenderer, HeldModel {

    private static final ResourceLocation BASE = texture("shield_base");
    private static final ResourceLocation COLOR = texture("base");
    private static final ResourceLocation PLAIN = texture("shield_base_nopattern");
    private static final ResourceLocation GLINT = new ResourceLocation("textures/misc/enchanted_item_glint.png");

    /** rotation x y z, translation x y z, scale of a display of shield.json. */
    private static final float[] THIRD_RIGHT = { 0, 90, 0, 10, 6, -4, 1 };
    private static final float[] THIRD_LEFT = { 0, 90, 0, 10, 6, 12, 1 };
    private static final float[] FIRST_RIGHT = { 0, 180, 5, -10, 1.75F, -10, 1.25F };
    private static final float[] FIRST_LEFT = { 0, 180, 5, 10, 0, -10, 1.25F };
    private static final float[] GUI = { 15, -25, -5, 2, 3, 0, 0.65F };
    private static final float[] FIXED = { 0, 180, 0, -4.5F, 4.5F, -5, 0.55F };
    private static final float[] GROUND = { 0, 0, 0, 2, 4, 2, 0.25F };
    /** And of shield_blocking.json. */
    private static final float[] BLOCK_THIRD_RIGHT = { 45, 155, 0, -3.49F, 11, -2, 1 };
    private static final float[] BLOCK_THIRD_LEFT = { 45, 155, 0, 11.51F, 7, 2.5F, 1 };
    private static final float[] BLOCK_FIRST_RIGHT = { 0, 180, -5, -15, 3.25F, -11, 1.25F };
    private static final float[] BLOCK_FIRST_LEFT = { 0, 180, -5, 5, 5, -11, 1.25F };

    private static final Model MODEL = new Model();

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/shield/" + name + ".png");
    }

    private static final class Model extends ModelBase {

        final ModelRenderer plate;
        final ModelRenderer handle;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.plate = new ModelRenderer(this, 0, 0);
            this.plate.addBox(-6.0F, -11.0F, -2.0F, 12, 22, 1);
            this.handle = new ModelRenderer(this, 26, 0);
            this.handle.addBox(-1.0F, -3.0F, -1.0F, 2, 6, 6);
        }
    }

    // ------------------------------------------------------------------ the model

    /** ItemTransform.apply, then the model (ShieldSpecialRenderer's scale 1, -1, -1). */
    private static void display(float[] d, boolean leftFix, ItemStack stack) {
        GL11.glPushMatrix();
        GL11.glTranslatef((leftFix ? -d[3] : d[3]) / 16.0F, d[4] / 16.0F, d[5] / 16.0F);
        GL11.glRotatef(d[0], 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(leftFix ? -d[1] : d[1], 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(leftFix ? -d[2] : d[2], 0.0F, 0.0F, 1.0F);
        GL11.glScalef(d[6], d[6], d[6]);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        GL11.glScalef(1.0F, -1.0F, -1.0F);
        draw(stack);
        GL11.glPopMatrix();
    }

    private static void draw(ItemStack stack) {
        int base = ItemShield.baseColor(stack);
        List<BannerPatterns.Layer> layers = BannerPatterns.of(stack);
        boolean patterned = base >= 0 || !layers.isEmpty();
        TextureManager textures = Minecraft.getMinecraft()
            .getTextureManager();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        textures.bindTexture(patterned ? BASE : PLAIN);
        MODEL.plate.render(0.0625F);
        MODEL.handle.render(0.0625F);
        if (patterned) {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            tint(BlockBanner.COLORS[Math.max(base, 0)]);
            textures.bindTexture(COLOR);
            MODEL.plate.render(0.0625F);
            for (BannerPatterns.Layer l : layers) {
                tint(BlockBanner.COLORS[l.color]);
                textures.bindTexture(texture(l.pattern));
                MODEL.plate.render(0.0625F);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(GL11.GL_BLEND);
        }
        if (stack.hasEffect(0)) {
            glint(textures);
        }
    }

    private static void tint(int c) {
        GL11.glColor4f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F, 1.0F);
    }

    /** The enchantment's shimmer over the model, as 1.7.10's RenderItem draws it over items. */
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
            GL11.glTranslatef(
                (time % (pass == 0 ? 3000L : 4873L)) / (pass == 0 ? 3000.0F : 4873.0F) * 8.0F,
                0.0F,
                0.0F);
            GL11.glRotatef(pass == 0 ? -50.0F : 10.0F, 0.0F, 0.0F, 1.0F);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            MODEL.plate.render(0.0625F);
            MODEL.handle.render(0.0625F);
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

    // ------------------------------------------------------------------ in the hands (Modern Poses)

    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partialTicks) {
        float[] d;
        if (firstPerson) {
            d = using ? (left ? BLOCK_FIRST_LEFT : BLOCK_FIRST_RIGHT) : (left ? FIRST_LEFT : FIRST_RIGHT);
        } else {
            d = using ? (left ? BLOCK_THIRD_LEFT : BLOCK_THIRD_RIGHT) : (left ? THIRD_LEFT : THIRD_RIGHT);
        }
        display(d, left, stack);
    }

    // ------------------------------------------------------------------ everywhere else (Forge)

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY || type == ItemRenderType.EQUIPPED;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return type == ItemRenderType.ENTITY
            && (helper == ItemRendererHelper.ENTITY_BOBBING || helper == ItemRendererHelper.ENTITY_ROTATION);
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
        switch (type) {
            case INVENTORY:
                slot(stack);
                break;
            case ENTITY:
                GL11.glDisable(GL11.GL_CULL_FACE);
                display(RenderItem.renderInFrame ? FIXED : GROUND, false, stack);
                GL11.glEnable(GL11.GL_CULL_FACE);
                break;
            case EQUIPPED:
                onMob(stack);
                break;
            default:
                break;
        }
    }

    /** A mob's or an armor stand's hand: 1.7.10's plain item transform undone, then 26.3's ItemInHandLayer. */
    private static void onMob(ItemStack stack) {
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
        display(THIRD_RIGHT, false, stack);
        GL11.glPopMatrix();
    }

    /** In a slot with shield.json's gui transform (as ContainerRenders' bed: unlit, the flipped space uncull'd). */
    private static void slot(ItemStack stack) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glPushMatrix();
        GL11.glTranslatef(8.0F, 8.0F, 100.0F);
        GL11.glScalef(16.0F, -16.0F, 16.0F);
        display(GUI, false, stack);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
        cooldownSweep();
    }

    /** 26.3's cooldown over the item in a slot: a white veil, falling as the shield comes back. */
    private static void cooldownSweep() {
        net.minecraft.client.entity.EntityClientPlayerMP p = Minecraft.getMinecraft().thePlayer;
        float left = p == null ? 0.0F : Shields.cooldownLeft(p);
        if (left <= 0.0F) {
            return;
        }
        int top = (int) Math.floor(16.0F * (1.0F - left));
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertex(0, 16, 200);
        t.addVertex(16, 16, 200);
        t.addVertex(16, top, 200);
        t.addVertex(0, top, 200);
        t.draw();
        GL11.glPopAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
