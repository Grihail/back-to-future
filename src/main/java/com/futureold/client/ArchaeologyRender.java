package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.Archaeology;
import com.futureold.block.BlockBrushable;
import com.futureold.block.BlockDecoratedPot;
import com.futureold.client.anim.ModelPart;
import com.grihail.modernposes.api.HeldModel;

/** Client side of archaeology: brushed block contents, the decorated pot and the brush in hand. */
final class ArchaeologyRender {

    private ArchaeologyRender() {}

    // ------------------------------------------------------------------ suspicious blocks

    /** BrushableBlockRenderer. */
    static final class Brushable extends TileEntitySpecialRenderer {

        @Override
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
            BlockBrushable.Tile tile = (BlockBrushable.Tile) te;
            int dust = tile.getBlockMetadata() & 3;
            int side = tile.hitDirection();
            ItemStack item = tile.item();
            if (dust == 0 || side < 0 || item == null || item.getItem() == null) {
                return;
            }
            // translations: out of the brushed face by how far the brushing is
            float off = dust / 10.0F * 0.75F;
            float tx = 0.5F, ty = 0.0F, tz = 0.5F;
            switch (side) {
                case 5:
                    tx = 0.73F + off;
                    break;
                case 4:
                    tx = 0.25F - off;
                    break;
                case 1:
                    ty = 0.25F + off;
                    break;
                case 0:
                    ty = -0.23F - off;
                    break;
                case 2:
                    tz = 0.25F - off;
                    break;
                default:
                    tz = 0.73F + off;
                    break;
            }
            // Lit as the block it faces
            int light = te.getWorldObj()
                .getLightBrightnessForSkyBlocks(
                    te.xCoord + Facing.offsetsXForSide[side],
                    te.yCoord + Facing.offsetsYForSide[side],
                    te.zCoord + Facing.offsetsZForSide[side],
                    0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
            GL11.glPushMatrix();
            GL11.glTranslated(x, y + 0.5D, z);
            GL11.glTranslatef(tx, ty, tz);
            GL11.glRotatef(75.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((side == 4 || side == 5 ? 90 : 0) + 11, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            fixed(item);
            GL11.glPopMatrix();
        }
    }

    /** An item in the FIXED context: a block as block.json shows it (half its size), else its sprite turned round. */
    static void fixed(ItemStack stack) {
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (stack.getItem() instanceof ItemBlock && RenderBlocks.renderItemIn3d(
            Block.getBlockFromItem(stack.getItem())
                .getRenderType())) {
            mc.getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            RenderBlocks.getInstance()
                .renderBlockAsItem(Block.getBlockFromItem(stack.getItem()), stack.getItemDamage(), 1.0F);
            return;
        }
        IIcon icon = stack.getIconIndex();
        if (icon == null) {
            return;
        }
        mc.getTextureManager()
            .bindTexture(mc.getTextureManager()
                .getResourceLocation(stack.getItemSpriteNumber()));
        // item/generated's fixed: turned 180 about y; the sprite from z 7.5 to 8.5 px of the 0..1 model
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, 8.5F / 16.0F - 0.5F);
        int c = stack.getItem()
            .getColorFromItemStack(stack, 0);
        GL11.glColor4f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F, 1.0F);
        ItemRenderer.renderItemIn2D(
            Tessellator.instance,
            icon.getMinU(),
            icon.getMinV(),
            icon.getMaxU(),
            icon.getMaxV(),
            icon.getIconWidth(),
            icon.getIconHeight(),
            0.0625F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ the decorated pot

    private static ResourceLocation potTexture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/decorated_pot/" + name + ".png");
    }

    private static final ResourceLocation BASE = potTexture("decorated_pot_base");
    private static final ResourceLocation BLANK_SIDE = potTexture("decorated_pot_side");

    /** DecoratedPotRenderer's layers: the base (32x32: neck, top, bottom) and the sides (16x16, their north face). */
    private static final class PotModel {

        final ModelPart neck, top, bottom;
        /** back, left, right, front. */
        final ModelPart[] sides = new ModelPart[4];

        PotModel() {
            ModelBase base = new ModelBase() {};
            base.textureWidth = 32;
            base.textureHeight = 32;
            float pi = (float) Math.PI;
            this.neck = new ModelPart(base).box(0, 0, 4.0F, 17.0F, 4.0F, 8, 3, 8, -0.1F)
                .box(0, 5, 5.0F, 20.0F, 5.0F, 6, 1, 6, 0.2F)
                .pose(0.0F, 37.0F, 16.0F, pi, 0.0F, 0.0F);
            this.top = new ModelPart(base).box(-14, 13, 0.0F, 0.0F, 0.0F, 14, 0, 14)
                .pose(1.0F, 16.0F, 1.0F, 0.0F, 0.0F, 0.0F);
            this.bottom = new ModelPart(base).box(-14, 13, 0.0F, 0.0F, 0.0F, 14, 0, 14)
                .pose(1.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F);
            ModelBase side = new ModelBase() {};
            side.textureWidth = 16;
            side.textureHeight = 16;
            float[][] poses = { { 15, 16, 1, 0, 0, pi }, { 1, 16, 1, 0, -pi / 2, pi }, { 15, 16, 15, 0, pi / 2, pi },
                { 1, 16, 15, pi, 0, 0 } };
            for (int i = 0; i < 4; i++) {
                float[] p = poses[i];
                this.sides[i] = new ModelPart(side).box(1, 0, 0.0F, 0.0F, 0.0F, 14, 16, 0)
                    .pose(p[0], p[1], p[2], p[3], p[4], p[5]);
            }
        }

        // The pot's sides are flat planes, so draw them culled to show only the outer face
        void render(ItemStack[] decorations) {
            boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            int face = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
            GL11.glEnable(GL11.GL_CULL_FACE);
            // A mirroring matrix (a slot's scale(1, 1, -1)) turns the faces' winding over: then the front faces go
            GL11.glCullFace(mirrored() ? GL11.GL_FRONT : GL11.GL_BACK);
            draw(decorations);
            GL11.glCullFace(face);
            if (!cull) {
                GL11.glDisable(GL11.GL_CULL_FACE);
            }
        }

        private static final java.nio.FloatBuffer MATRIX = org.lwjgl.BufferUtils.createFloatBuffer(16);

        /** Whether projection times modelview mirrors the picture. */
        private static boolean mirrored() {
            return det(GL11.GL_MODELVIEW_MATRIX) * det(GL11.GL_PROJECTION_MATRIX) > 0.0F;
        }

        private static float det(int matrix) {
            MATRIX.clear();
            GL11.glGetFloat(matrix, MATRIX);
            float a = MATRIX.get(0), b = MATRIX.get(4), c = MATRIX.get(8);
            float d = MATRIX.get(1), e = MATRIX.get(5), f = MATRIX.get(9);
            float g = MATRIX.get(2), h = MATRIX.get(6), i = MATRIX.get(10);
            return a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
        }

        private void draw(ItemStack[] decorations) {
            Minecraft mc = Minecraft.getMinecraft();
            mc.getTextureManager()
                .bindTexture(BASE);
            float s = 1.0F / 16.0F;
            this.neck.render(s);
            this.top.render(s);
            this.bottom.render(s);
            for (int i = 0; i < 4; i++) {
                String pattern = Archaeology.pattern(decorations[i]);
                mc.getTextureManager()
                    .bindTexture(pattern == null ? BLANK_SIDE : potTexture(pattern + "_pottery_pattern"));
                this.sides[i].render(s);
            }
        }
    }

    private static PotModel potModel;

    private static PotModel potModel() {
        if (potModel == null) {
            potModel = new PotModel();
        }
        return potModel;
    }

    /** DecoratedPotRenderer.submit: turned to its facing, wobbling, drawn. */
    static final class Pot extends TileEntitySpecialRenderer {

        @Override
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
            BlockDecoratedPot.Tile pot = (BlockDecoratedPot.Tile) te;
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            // modelTransformation: 180 - the facing's y rotation about the middle
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            GL11.glRotatef(180.0F - pot.facing() * 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            int style = pot.wobbleStyle;
            if (style >= 0) {
                float p = (te.getWorldObj()
                    .getTotalWorldTime() - pot.wobbleStartedAtTick + partial) / BlockDecoratedPot.WOBBLE_TICKS[style];
                if (p >= 0.0F && p <= 1.0F) {
                    if (style == BlockDecoratedPot.POSITIVE) {
                        float t = p * (float) (Math.PI * 2);
                        float tiltX = -1.5F * (MathHelper.cos(t) + 0.5F) * MathHelper.sin(t / 2.0F);
                        around(tiltX * 0.015625F, 1, 0);
                        around(MathHelper.sin(t) * 0.015625F, 0, 1);
                    } else {
                        float turn = MathHelper.sin(-p * 3.0F * (float) Math.PI) * 0.125F * (1.0F - p);
                        aroundY(turn);
                    }
                }
            }
            potModel().render(pot.sides());
            GL11.glPopMatrix();
        }

        /** rotateAround (0.5, 0, 0.5): radians about x or z. */
        private static void around(float radians, int ax, int az) {
            GL11.glTranslatef(0.5F, 0.0F, 0.5F);
            GL11.glRotatef(radians * (180.0F / (float) Math.PI), ax, 0.0F, az);
            GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
        }

        private static void aroundY(float radians) {
            GL11.glTranslatef(0.5F, 0.0F, 0.5F);
            GL11.glRotatef(radians * (180.0F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
        }
    }

    /** The decorated pot's item renderer with the item's sides. */
    static final class PotItem implements IItemRenderer {

        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type != ItemRenderType.FIRST_PERSON_MAP;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            // Held as a block is (1.7.10's block transforms, centered)
            return helper == ItemRendererHelper.INVENTORY_BLOCK || helper == ItemRendererHelper.ENTITY_BOBBING
                || helper == ItemRendererHelper.ENTITY_ROTATION
                || helper == ItemRendererHelper.BLOCK_3D
                || helper == ItemRendererHelper.EQUIPPED_BLOCK;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
            GL11.glPushMatrix();
            if (type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY) {
                GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            }
            potModel().render(BlockDecoratedPot.sides(stack));
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ the brush

    /** brush.json (item/generated's firstperson_righthand); the sweep while brushing is Modern Poses'. */
    static final class Brush implements HeldModel {

        private static final float[] FIRST_RIGHT = { 0, -90, 25, 1.13F, 3.2F, 1.13F, 0.68F, 0.68F, 0.68F };
        private static final float[] FIRST_LEFT = { 55, -85, 0, 8.0F, 0.5F, -5.5F, 1, 1, 1 };
        private static final float[] THIRD_RIGHT = { 0, 0, 45, 0, 4, 0, 0.9F, 0.9F, 0.9F };
        private static final float[] THIRD_LEFT = { 0, 0, -45, 0, 4, 0, 0.9F, 0.9F, 0.9F };

        @Override
        public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
            float partial) {
            GL11.glPushMatrix();
            float[] d = firstPerson ? left ? FIRST_LEFT : FIRST_RIGHT : left ? THIRD_LEFT : THIRD_RIGHT;
            SpearRender.display(d, left);
            SpearRender.sprite(stack.getIconIndex(), stack.hasEffect(0));
            GL11.glPopMatrix();
        }
    }
}
