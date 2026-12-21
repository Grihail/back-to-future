package com.futureold.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BakedModels;
import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.block.BlockCopperChest;
import com.futureold.block.BlockModBed;
import com.futureold.block.BlockShulkerBox;
import com.futureold.block.ModBlocks;

import cpw.mods.fml.client.registry.ClientRegistry;

/** Client renderers for chests, shulker boxes, banners and beds, their items, and the shulker box screen. */
final class ContainerRenders {

    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();

    private ContainerRenders() {}

    static ResourceLocation texture(String path) {
        return TEXTURES.computeIfAbsent(path, p -> new ResourceLocation(FutureOld.MOD_ID, "textures/" + p + ".png"));
    }

    static void register() {
        ClientRegistry.bindTileEntitySpecialRenderer(BlockCopperChest.Tile.class, new Chest());
        ClientRegistry.bindTileEntitySpecialRenderer(BlockShulkerBox.Tile.class, new Shulker());
        ClientRegistry.bindTileEntitySpecialRenderer(BlockBanner.Tile.class, new Banner());
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.BlockItemShelf.Tile.class, new ShelfItems());
        for (Block b : ModBlocks.all()
            .keySet()) {
            Item item = Item.getItemFromBlock(b);
            if (item == null) {
                continue;
            }
            if (b instanceof BlockCopperChest) {
                MinecraftForgeClient.registerItemRenderer(item, new Items(0));
            } else if (b instanceof BlockShulkerBox) {
                MinecraftForgeClient.registerItemRenderer(item, new Items(1));
            }
        }
        for (Item item : BlockBanner.itemsByColor()
            .values()) {
            MinecraftForgeClient.registerItemRenderer(item, new Items(2));
        }
        for (Item item : BlockModBed.itemsByColor()
            .values()) {
            MinecraftForgeClient.registerItemRenderer(item, new Items(3));
        }
        // Vanilla's bed item, drawn as the red bed it puts
        MinecraftForgeClient.registerItemRenderer(net.minecraft.init.Items.bed, new Items(3));
    }

    // ------------------------------------------------------------------ the chest (26.3's ChestModel, y up)

    /** One model box at the given pixel corner, its UVs unwrapped like 1.7.10's ModelBox. */
    private static void cube(Tessellator t, float x0, float y0, float z0, float w, float h, float d, int u, int v) {
        float[] a = { x0 / 16, y0 / 16, z0 / 16 };
        float[] b = { (x0 + w) / 16, (y0 + h) / 16, (z0 + d) / 16 };
        float[][] c = { { a[0], a[1], a[2] }, { b[0], a[1], a[2] }, { b[0], b[1], a[2] }, { a[0], b[1], a[2] },
            { a[0], a[1], b[2] }, { b[0], a[1], b[2] }, { b[0], b[1], b[2] }, { a[0], b[1], b[2] } };
        float u0 = u;
        float u1 = u + d;
        float u2 = u + d + w;
        float u3 = u + d + w + w;
        float u4 = u + d + w + d;
        float u5 = u + d + w + d + w;
        float v0 = v;
        float v1 = v + d;
        float v2 = v + d + h;
        face(t, c, new int[] { 5, 4, 0, 1 }, u1, v0, u2, v1, 0, -1, 0);
        face(t, c, new int[] { 2, 3, 7, 6 }, u2, v1, u3, v0, 0, 1, 0);
        face(t, c, new int[] { 0, 4, 7, 3 }, u0, v1, u1, v2, -1, 0, 0);
        face(t, c, new int[] { 1, 0, 3, 2 }, u1, v1, u2, v2, 0, 0, -1);
        face(t, c, new int[] { 5, 1, 2, 6 }, u2, v1, u4, v2, 1, 0, 0);
        face(t, c, new int[] { 4, 5, 6, 7 }, u4, v1, u5, v2, 0, 0, 1);
    }

    /** 26.3's Polygon: its four corners take (u2, v1), (u1, v1), (u1, v2), (u2, v2). */
    private static void face(Tessellator t, float[][] c, int[] k, float u1, float v1, float u2, float v2, float nx,
        float ny, float nz) {
        float[][] uv = { { u2, v1 }, { u1, v1 }, { u1, v2 }, { u2, v2 } };
        t.setNormal(nx, ny, nz);
        for (int i = 0; i < 4; i++) {
            float[] p = c[k[i]];
            t.addVertexWithUV(p[0], p[1], p[2], uv[i][0] / 64.0F, uv[i][1] / 64.0F);
        }
    }

    /** The chest: single, or a left or right half (type), the lid open by openness (0 to 1). */
    static void drawChest(String texture, int type, float openness) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture("entity/chest/" + texture + (type == 1 ? "_left" : type == 2 ? "_right" : "")));
        // 26.3's ChestRenderer: the lid eases out
        float o = 1.0F - openness;
        o = 1.0F - o * o * o;
        float x0 = type == 2 ? 1 : type == 1 ? 0 : 1;
        float w = type == 0 ? 14 : 15;
        float lock = type == 2 ? 15 : type == 1 ? 0 : 7;
        float lockW = type == 0 ? 2 : 1;
        GL11.glDisable(GL11.GL_CULL_FACE);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        cube(t, x0, 0, 1, w, 10, 14, 0, 19);
        t.draw();
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 9.0F / 16, 1.0F / 16);
        GL11.glRotatef(-o * 90.0F, 1.0F, 0.0F, 0.0F);
        t.startDrawingQuads();
        cube(t, x0, 0, 0, w, 5, 14, 0, 0);
        cube(t, lock, -2, 14, lockW, 4, 1, 0, 0);
        t.draw();
        GL11.glPopMatrix();
        GL11.glEnable(GL11.GL_CULL_FACE);
    }

    private static final class Chest extends TileEntitySpecialRenderer {

        @Override
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
            BlockCopperChest.Tile t = (BlockCopperChest.Tile) te;
            if (!(te.getBlockType() instanceof BlockCopperChest)) {
                return;
            }
            int meta = te.getBlockMetadata();
            float open = t.prevOpenness + (t.openness - t.prevOpenness) * partial;
            BlockCopperChest.Tile other = BlockCopperChest.otherOf(t);
            if (other != null) {
                open = Math.max(open, other.prevOpenness + (other.openness - other.prevOpenness) * partial);
            }
            GL11.glPushMatrix();
            GL11.glTranslated(x + 0.5D, y + 0.5D, z + 0.5D);
            GL11.glRotatef(-(meta & 3) * 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawChest(((BlockCopperChest) te.getBlockType()).texture(meta), other == null ? 0 : t.type, open);
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ the shulker box

    /** 26.3's ShulkerBoxModel (entity-style, y down): base and lid on 64 x 64. */
    private static final class ShulkerModel extends ModelBase {

        final ModelRenderer base;
        final ModelRenderer lid;

        ShulkerModel() {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.base = new ModelRenderer(this, 0, 28);
            this.base.addBox(-8.0F, -8.0F, -8.0F, 16, 8, 16);
            this.base.setRotationPoint(0.0F, 24.0F, 0.0F);
            this.lid = new ModelRenderer(this, 0, 0);
            this.lid.addBox(-8.0F, -16.0F, -8.0F, 16, 12, 16);
            this.lid.setRotationPoint(0.0F, 24.0F, 0.0F);
        }
    }

    private static final ShulkerModel SHULKER = new ShulkerModel();

    /** The box facing a side (vanilla's order), its lid open by progress (0 to 1). */
    static void drawShulker(String color, int facing, float progress) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture("entity/shulker/shulker" + ("none".equals(color) ? "" : "_" + color)));
        GL11.glPushMatrix();
        GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        GL11.glScalef(0.9995F, 0.9995F, 0.9995F);
        // 26.3's Direction.getRotation
        RenderShulker.rotate(facing);
        GL11.glScalef(1.0F, -1.0F, -1.0F);
        GL11.glTranslatef(0.0F, -1.0F, 0.0F);
        SHULKER.lid.rotationPointY = 24.0F - progress * 0.5F * 16.0F;
        SHULKER.lid.rotateAngleY = 270.0F * progress * (float) Math.PI / 180.0F;
        SHULKER.base.render(0.0625F);
        RenderShulker.renderLid(SHULKER.lid, 0.0625F);
        GL11.glPopMatrix();
    }

    private static final class Shulker extends TileEntitySpecialRenderer {

        @Override
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
            if (!(te.getBlockType() instanceof BlockShulkerBox)) {
                return;
            }
            BlockShulkerBox.Tile t = (BlockShulkerBox.Tile) te;
            int meta = te.getBlockMetadata();
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawShulker(
                ((BlockShulkerBox) te.getBlockType()).color(meta),
                meta & 7,
                t.prevProgress + (t.progress - t.prevProgress) * partial);
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ the banner

    /** 26.3's BannerModel and BannerFlagModel (entity-style, y down) on 64 x 64, standing or on a wall. */
    private static final class BannerModel extends ModelBase {

        final ModelRenderer pole;
        final ModelRenderer bar;
        final ModelRenderer flag;

        BannerModel(boolean standing) {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.pole = new ModelRenderer(this, 44, 0);
            this.pole.addBox(-1.0F, -42.0F, -1.0F, 2, 42, 2);
            this.bar = new ModelRenderer(this, 0, 42);
            this.bar.addBox(-10.0F, standing ? -44.0F : -20.5F, standing ? -1.0F : 9.5F, 20, 2, 2);
            this.flag = new ModelRenderer(this, 0, 0);
            this.flag.addBox(-10.0F, 0.0F, -2.0F, 20, 40, 1);
            this.flag.setRotationPoint(0.0F, standing ? -44.0F : -20.5F, standing ? 0.0F : 10.5F);
        }
    }

    private static final BannerModel STANDING = new BannerModel(true);
    private static final BannerModel ON_WALL = new BannerModel(false);

    /** Draws a banner at the block origin, rotated, with its cloth waving and its pattern layers. */
    static void drawBanner(boolean wall, float yRot, int tint, float wave, List<BannerPatterns.Layer> layers) {
        BannerModel m = wall ? ON_WALL : STANDING;
        GL11.glPushMatrix();
        GL11.glTranslatef(0.5F, 0.0F, 0.5F);
        GL11.glRotatef(-yRot, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(0.6666667F, -0.6666667F, -0.6666667F);
        m.flag.rotateAngleX = (-0.0125F + 0.01F * MathHelper.cos((float) (Math.PI * 2) * wave)) * (float) Math.PI;
        Minecraft mc = Minecraft.getMinecraft();
        mc.getTextureManager()
            .bindTexture(texture("entity/banner/banner_base"));
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!wall) {
            m.pole.render(0.0625F);
        }
        m.bar.render(0.0625F);
        m.flag.render(0.0625F);
        // The base layer: the cloth in the dye's color
        mc.getTextureManager()
            .bindTexture(texture("entity/banner/base"));
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glColor4f((tint >> 16 & 255) / 255.0F, (tint >> 8 & 255) / 255.0F, (tint & 255) / 255.0F, 1.0F);
        m.flag.render(0.0625F);
        for (BannerPatterns.Layer l : layers) {
            mc.getTextureManager()
                .bindTexture(texture("entity/banner/" + l.pattern));
            int c = BlockBanner.COLORS[l.color];
            GL11.glColor4f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F, 1.0F);
            m.flag.render(0.0625F);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glPopMatrix();
    }

    private static final class Banner extends TileEntitySpecialRenderer {

        @Override
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
            if (!(te.getBlockType() instanceof BlockBanner)) {
                return;
            }
            BlockBanner b = (BlockBanner) te.getBlockType();
            int meta = te.getBlockMetadata();
            long time = te.getWorldObj() == null ? 0
                : te.getWorldObj()
                    .getTotalWorldTime();
            float wave = (Math.floorMod(te.xCoord * 7L + te.yCoord * 9L + te.zCoord * 13L + time, 100L) + partial)
                / 100.0F;
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            drawBanner(b.isWall(), b.yRot(meta), b.tint(meta), wave, ((BlockBanner.Tile) te).layers);
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ the shelf's items

    /** Draws a shelf's three items along its middle line: blocks as small cubes, other items flat. */
    private static final class ShelfItems extends TileEntitySpecialRenderer {

        private final net.minecraft.client.renderer.RenderBlocks blocks = new net.minecraft.client.renderer.RenderBlocks();

        @Override
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
            com.futureold.block.BlockItemShelf.Tile t = (com.futureold.block.BlockItemShelf.Tile) te;
            float yRot = (te.getBlockMetadata() & 3) * 90.0F;
            for (int i = 0; i < 3; i++) {
                ItemStack s = t.items[i];
                if (s == null || s.getItem() == null) {
                    continue;
                }
                GL11.glPushMatrix();
                GL11.glTranslated(x + 0.5D, y + 0.5D, z + 0.5D);
                // The shelf's model faces north: turned to its facing; slot 0 at the viewer's left
                GL11.glRotatef(180.0F - yRot, 0.0F, 1.0F, 0.0F);
                GL11.glTranslatef((1 - i) * 0.3125F, 0.0F, 0.25F);
                GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                drawItem(s);
                GL11.glPopMatrix();
            }
        }

        private void drawItem(ItemStack s) {
            Minecraft mc = Minecraft.getMinecraft();
            Block b = Block.getBlockFromItem(s.getItem());
            GL11.glEnable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
            if (b != null && b != net.minecraft.init.Blocks.air
                && s.getItemSpriteNumber() == 0
                && net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(b.getRenderType())) {
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                GL11.glScalef(0.25F, 0.25F, 0.25F);
                this.blocks.renderBlockAsItem(b, s.getItemDamage(), 1.0F);
            } else {
                mc.getTextureManager()
                    .bindTexture(
                        s.getItemSpriteNumber() == 0 ? TextureMap.locationBlocksTexture
                            : TextureMap.locationItemsTexture);
                GL11.glScalef(0.375F, 0.375F, 0.375F);
                GL11.glTranslatef(-0.5F, -0.5F, 0.03125F);
                for (int pass = 0; pass < s.getItem()
                    .getRenderPasses(s.getItemDamage()); pass++) {
                    IIcon icon = s.getItem()
                        .getIcon(s, pass);
                    if (icon == null) {
                        continue;
                    }
                    int c = s.getItem()
                        .getColorFromItemStack(s, pass);
                    GL11.glColor4f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F, 1.0F);
                    net.minecraft.client.renderer.ItemRenderer.renderItemIn2D(
                        Tessellator.instance,
                        icon.getMaxU(),
                        icon.getMinV(),
                        icon.getMinU(),
                        icon.getMaxV(),
                        icon.getIconWidth(),
                        icon.getIconHeight(),
                        0.0625F);
                }
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            GL11.glDisable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
        }
    }

    // ------------------------------------------------------------------ the items

    /** Chests (0), shulker boxes (1), banners (2) and beds (3) in 3D, as their blocks. */
    private static final class Items implements IItemRenderer {

        private final int what;

        Items(int what) {
            this.what = what;
        }

        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type != ItemRenderType.FIRST_PERSON_MAP;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            if ((this.what == 3 || this.what == 2) && helper == ItemRendererHelper.INVENTORY_BLOCK) {
                // The bed and the banner in a slot as 26.3 shows them (bedInSlot, bannerInSlot)
                return false;
            }
            return helper == ItemRendererHelper.INVENTORY_BLOCK || helper == ItemRendererHelper.ENTITY_BOBBING
                || helper == ItemRendererHelper.ENTITY_ROTATION;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
            if (this.what == 3 && type == ItemRenderType.INVENTORY) {
                bedInSlot(stack);
                return;
            }
            if (this.what == 2 && type == ItemRenderType.INVENTORY) {
                bannerInSlot(stack);
                return;
            }
            GL11.glPushMatrix();
            // The cut-outs of the sprites (the shulker's lid) stay clear, as in the world
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            boolean centered = type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY;
            if (centered) {
                GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            }
            switch (this.what) {
                case 0: {
                    Block b = Block.getBlockFromItem(stack.getItem());
                    // slot shows south on the left and east on the right, so turn the lock east like the shelf fronts
                    GL11.glTranslatef(0.5F, 0.0F, 0.5F);
                    GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                    GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
                    drawChest(((BlockCopperChest) b).texture(stack.getItemDamage()), 0, 0.0F);
                    break;
                }
                case 1: {
                    Block b = Block.getBlockFromItem(stack.getItem());
                    drawShulker(((BlockShulkerBox) b).color(stack.getItemDamage()), 1, 0.0F);
                    break;
                }
                case 2:
                    // The whole banner (two blocks high) into one
                    GL11.glTranslatef(0.5F, centered ? 0.1F : 0.0F, 0.5F);
                    GL11.glScalef(0.55F, 0.55F, 0.55F);
                    GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
                    drawBanner(
                        false,
                        0.0F,
                        ((BlockBanner.ItemBanner) stack.getItem()).tint(),
                        0.0F,
                        BannerPatterns.of(stack));
                    break;
                default:
                    drawBed(stack);
                    break;
            }
            GL11.glPopMatrix();
        }

        /** Bed item in a slot, drawn with 26.3's template_bed gui transform and cut to the slot. */
        private static void bedInSlot(ItemStack stack) {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_SCISSOR_BIT);
            clipToSlot();
            // Shaded by face as blocks in the world are (GL's item lights do not suit this turned, flipped space)
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glPushMatrix();
            GL11.glTranslatef(8.0F, 8.0F, 100.0F);
            GL11.glScalef(16.0F, -16.0F, 16.0F);
            GL11.glTranslatef(2.0F / 16, 3.0F / 16, 0.0F);
            GL11.glRotatef(30.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(340.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(0.5325F, 0.5325F, 0.5325F);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawBedModel(stack, true);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }

        /** Scissors to the 16 by 16 square at the origin (the slot, in gui units), within any scissors already set. */
        private static void clipToSlot() {
            java.nio.FloatBuffer modelview = org.lwjgl.BufferUtils.createFloatBuffer(16);
            java.nio.FloatBuffer projection = org.lwjgl.BufferUtils.createFloatBuffer(16);
            java.nio.IntBuffer viewport = org.lwjgl.BufferUtils.createIntBuffer(16);
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, modelview);
            GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, projection);
            GL11.glGetInteger(GL11.GL_VIEWPORT, viewport);
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            java.nio.FloatBuffer win = org.lwjgl.BufferUtils.createFloatBuffer(3);
            for (int c = 0; c < 4; c++) {
                win.clear();
                org.lwjgl.util.glu.GLU
                    .gluProject((c & 1) * 16.0F, (c >> 1) * 16.0F, 0.0F, modelview, projection, viewport, win);
                x0 = Math.min(x0, win.get(0));
                x1 = Math.max(x1, win.get(0));
                y0 = Math.min(y0, win.get(1));
                y1 = Math.max(y1, win.get(1));
            }
            int left = Math.round(x0), bottom = Math.round(y0), right = Math.round(x1), top = Math.round(y1);
            if (GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) {
                java.nio.IntBuffer box = org.lwjgl.BufferUtils.createIntBuffer(16);
                GL11.glGetInteger(GL11.GL_SCISSOR_BOX, box);
                left = Math.max(left, box.get(0));
                bottom = Math.max(bottom, box.get(1));
                right = Math.min(right, box.get(0) + box.get(2));
                top = Math.min(top, box.get(1) + box.get(3));
            }
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
        }

        /** Banner item in a slot, drawn with 26.3's template_banner gui transform. */
        private static void bannerInSlot(ItemStack stack) {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glPushMatrix();
            GL11.glTranslatef(8.0F, 8.0F, 100.0F);
            GL11.glScalef(16.0F, -16.0F, 16.0F);
            GL11.glTranslatef(0.0F, -3.25F / 16, 0.0F);
            GL11.glRotatef(30.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(20.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(0.5325F, 0.5325F, 0.5325F);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawBanner(false, 0.0F, ((BlockBanner.ItemBanner) stack.getItem()).tint(), 0.0F, BannerPatterns.of(stack));
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }

        /** In a hand or on the ground: the same model, half size, its middle at the block's. */
        private static void drawBed(ItemStack stack) {
            GL11.glTranslatef(0.5F, 0.25F, 0.5F);
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            GL11.glTranslatef(-0.5F, -0.5F, -1.0F);
            drawBedModel(stack, false);
        }

        /** The head (north-facing, meta 10) at the origin and the foot (meta 2) a block south, as 26.3's item. */
        /** Face shades of the world (down, up, north, south, west, east), for a slot. */
        private static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

        private static void drawBedModel(ItemStack stack, boolean shaded) {
            Block bed = BlockModBed.blockOf(stack.getItem());
            if (bed == null) {
                return;
            }
            String name = ((BakedModels.Holder) bed).modelName();
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            for (int part = 0; part < 2; part++) {
                for (float[] q : BakedModels.quads(name, part == 0 ? 10 : 2)) {
                    IIcon icon = BakedModels.icon((int) q[0]);
                    int shade = q[2] < 0 ? 1 : (int) q[2];
                    if (shaded) {
                        t.setColorOpaque_F(SHADE[shade], SHADE[shade], SHADE[shade]);
                    } else {
                        t.setNormal(
                            net.minecraft.util.Facing.offsetsXForSide[shade],
                            net.minecraft.util.Facing.offsetsYForSide[shade],
                            net.minecraft.util.Facing.offsetsZForSide[shade]);
                    }
                    for (int i = 0; i < 4; i++) {
                        int o = 3 + i * 5;
                        t.addVertexWithUV(
                            q[o],
                            q[o + 1],
                            q[o + 2] + part,
                            icon.getInterpolatedU(q[o + 3]),
                            icon.getInterpolatedV(q[o + 4]));
                    }
                }
            }
            t.draw();
        }
    }

    // ------------------------------------------------------------------ the shulker box's screen

    static final class ShulkerGui extends GuiContainer {

        private static final ResourceLocation BG = texture("gui/container/shulker_box");
        private final BlockShulkerBox.Tile box;
        private final InventoryPlayer player;

        ShulkerGui(InventoryPlayer player, BlockShulkerBox.Tile box) {
            super(new BlockShulkerBox.ContainerBox(player, box));
            this.box = box;
            this.player = player;
            this.ySize = 166;
        }

        @Override
        protected void drawGuiContainerForegroundLayer(int mx, int my) {
            this.fontRendererObj.drawString(I18n.format(this.box.getInventoryName()), 8, 6, 0x404040);
            this.fontRendererObj.drawString(I18n.format(this.player.getInventoryName()), 8, this.ySize - 94, 0x404040);
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.mc.getTextureManager()
                .bindTexture(BG);
            drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        }
    }

}
