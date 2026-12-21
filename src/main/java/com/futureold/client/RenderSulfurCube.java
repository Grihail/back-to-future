package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.futureold.FutureOld;
import com.futureold.entity.EntitySulfurCube;

/** Sulfur cube renderer: translucent outer cube, inner cube or held block, swelling while its fuse burns. */
public class RenderSulfurCube extends RenderLiving {

    private static final ResourceLocation OUTER = tex("sulfur_cube_outer");
    private static final ResourceLocation OUTER_SMALL = tex("sulfur_cube_outer_small");
    private static final ResourceLocation INNER = tex("sulfur_cube_inner");
    private static final ResourceLocation INNER_SMALL = tex("sulfur_cube_inner_small");

    private final ModelSulfurCube cube;
    private final RenderBlocks blocks = new RenderBlocks();
    /** The frame's partial tick (renderModel is not given it). */
    private float partial;

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/sulfur_cube/" + name + ".png");
    }

    public RenderSulfurCube() {
        super(new ModelSulfurCube(), 0.25F);
        this.cube = (ModelSulfurCube) this.mainModel;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity e) {
        return ((EntitySulfurCube) e).isChild() ? OUTER_SMALL : OUTER;
    }

    @Override
    public void doRender(EntityLiving e, double x, double y, double z, float yaw, float partial) {
        // getShadowRadius: a quarter of its size
        this.shadowSize = 0.25F * ((EntitySulfurCube) e).getSize();
        super.doRender(e, x, y, z, yaw, partial);
    }

    /** fuseRemainingTicks. */
    private static float fuseRemaining(EntitySulfurCube c, float partial) {
        return c.isPrimed() ? c.getFuse() - partial + 1.0F : 0.0F;
    }

    @Override
    protected void preRenderCallback(EntityLivingBase e, float partial) {
        EntitySulfurCube c = (EntitySulfurCube) e;
        this.partial = partial;
        boolean baby = c.isChild();
        // downscaleSlightly
        GL11.glScalef(0.999F, 0.999F, 0.999F);
        GL11.glTranslatef(0.0F, 0.001F, 0.0F);
        // applySizeAndSquish (no squish while it holds a block)
        float size = c.getSize();
        float squish = c.oSquish + (c.squish - c.oSquish) * partial;
        float ss = c.hasBodyItem() ? 0.0F : squish / (size * 0.5F + 1.0F);
        float w = 1.0F / (ss + 1.0F);
        GL11.glScalef(w * size, 1.0F / w * size, w * size);
        float fuse = fuseRemaining(c, partial);
        if (fuse < 10.0F && fuse > 0.0F) {
            // TntRenderer.getSwellAmount
            float g = MathHelper.clamp_float(1.0F - fuse / 10.0F, 0.0F, 1.0F);
            g *= g;
            g *= g;
            float s = 1.0F + g * 0.3F;
            GL11.glScalef(s, s, s);
        }
        float vOffset = baby ? 1.24F : 0.98F;
        float extraDownscale = baby ? 1.0F : 0.5F;
        float onePixelUpIfVisible = (c.isInvisible() ? 0.0F : 1.0F) / 16.0F;
        GL11.glScalef(extraDownscale, extraDownscale, extraDownscale);
        GL11.glTranslatef(0.0F, vOffset - onePixelUpIfVisible, 0.0F);
        // 26.3 moves the model by 1.501 after this, 1.7.10 by 1.5078125
        GL11.glTranslatef(0.0F, 1.5078125F - 1.501F, 0.0F);
    }

    @Override
    protected void renderModel(EntityLivingBase e, float limbSwing, float limbAmount, float age, float headYaw,
        float headPitch, float scale) {
        EntitySulfurCube c = (EntitySulfurCube) e;
        boolean baby = c.isChild();
        boolean invisible = c.isInvisible();
        ItemStack body = c.getBodyItem();
        Block block = body != null && body.getItem() instanceof ItemBlock ? ((ItemBlock) body.getItem()).field_150939_a
            : null;
        if (block != null) {
            float fuse = fuseRemaining(c, this.partial);
            boolean lit = fuse > 0.0F && (int) (fuse / 5.0F) % 2 == 0;
            int meta = body.getItem()
                .getMetadata(body.getItemDamage());
            GL11.glPushMatrix();
            GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
            if (baby) {
                GL11.glScalef(0.5F, 0.5F, 0.5F);
            }
            // translate(-0.5, -0.518, -0.5) of a block from 0 to 1 (1.7.10 draws it about its center)
            GL11.glTranslatef(0.0F, -0.018F, 0.0F);
            bindTexture(TextureMap.locationBlocksTexture);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (RenderBlocks.renderItemIn3d(block.getRenderType())) {
                this.blocks.renderBlockAsItem(block, meta, 1.0F);
                if (lit) {
                    GL11.glDisable(GL11.GL_TEXTURE_2D);
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL11.glEnable(GL11.GL_BLEND);
                    OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.75F);
                    boolean tint = this.blocks.useInventoryTint;
                    this.blocks.useInventoryTint = false;
                    this.blocks.renderBlockAsItem(block, meta, 1.0F);
                    this.blocks.useInventoryTint = tint;
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glEnable(GL11.GL_LIGHTING);
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                } else if (hurt(c)) {
                    boolean tint = this.blocks.useInventoryTint;
                    this.blocks.useInventoryTint = false;
                    redOverlay(() -> this.blocks.renderBlockAsItem(block, meta, 1.0F));
                    this.blocks.useInventoryTint = tint;
                }
            }
            GL11.glPopMatrix();
        }
        if (invisible) {
            return;
        }
        // entityTranslucent
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (block == null) {
            bindTexture(baby ? INNER_SMALL : INNER);
            this.cube.renderInner(baby, scale);
            if (hurt(c)) {
                redOverlay(() -> this.cube.renderInner(baby, scale));
            }
        }
        bindEntityTexture(e);
        this.cube.renderOuter(baby, scale);
        if (hurt(c)) {
            redOverlay(() -> this.cube.renderOuter(baby, scale));
        }
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
    }

    /** LivingEntityRenderState.hasRedOverlay. */
    private static boolean hurt(EntityLivingBase e) {
        return e.hurtTime > 0 || e.deathTime > 0;
    }

    /** Red hurt tint over what was just drawn, only where it has pixels, so the see-through cube stays clean. */
    private static void redOverlay(Runnable draw) {
        GL11.glDepthFunc(GL11.GL_EQUAL);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL13.GL_COMBINE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_RGB, GL11.GL_REPLACE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_RGB, GL13.GL_PRIMARY_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_ALPHA, GL11.GL_MODULATE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_ALPHA, GL11.GL_TEXTURE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE1_ALPHA, GL13.GL_PRIMARY_COLOR);
        GL11.glColor4f(1.0F, 0.0F, 0.0F, 1.0F - 178.0F / 255.0F);
        draw.run();
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
    }
}
