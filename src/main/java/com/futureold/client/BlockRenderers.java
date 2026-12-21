package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCauldron;
import net.minecraft.block.BlockStairs;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.init.Blocks;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import com.futureold.block.BakedModels;
import com.futureold.block.BlockChain;
import com.futureold.block.BlockGlowLichen;
import com.futureold.block.BlockLavaCauldron;
import com.futureold.block.BlockModPlant;
import com.futureold.block.BlockModStairs;
import com.futureold.block.BlockPowderSnow;
import com.futureold.block.BlockPowderSnowCauldron;
import com.futureold.block.CaveBlocks;
import com.futureold.block.ModBlocks;
import com.gtnewhorizons.angelica.api.ThreadSafeISBRH;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.client.registry.RenderingRegistry;

/** Client renderers for blocks 1.7.10 cannot draw: buds, flat veins, chains and more. */
public final class BlockRenderers {

    private BlockRenderers() {}

    static void register() {
        CaveBlocks.budRenderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Bud(CaveBlocks.budRenderType));
        BlockGlowLichen.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Face(BlockGlowLichen.renderType));
        BlockChain.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Chain(BlockChain.renderType));
        BlockLavaCauldron.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new LavaCauldron(BlockLavaCauldron.renderType));
        BakedModels.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Model(BakedModels.renderType));
        BlockModPlant.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Cross(BlockModPlant.renderType));
        BlockPowderSnow.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Inside(BlockPowderSnow.renderType));
        BlockModStairs.renderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Stairs(BlockModStairs.renderType));
        com.futureold.block.TrialSpawners.spawnerRenderType = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new Cage(com.futureold.block.TrialSpawners.spawnerRenderType));
    }

    /** Vanilla spawner with inner faces, so the far side of the cage shows through. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Cage implements ISimpleBlockRenderingHandler {

        /** The model's shades: down, up, north, south, west, east. */
        private static final float[] FACE_SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

        private final int id;

        Cage(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            renderer.setRenderBoundsFromBlock(block);
            boolean drawn = renderer.renderStandardBlock(block, x, y, z);
            Tessellator t = Tessellator.instance;
            int light = block.getMixedBrightnessForBlock(world, x, y, z);
            int color = block.colorMultiplier(world, x, y, z);
            float r = (color >> 16 & 255) / 255.0F;
            float g = (color >> 8 & 255) / 255.0F;
            float b = (color & 255) / 255.0F;
            boolean inside = renderer.renderFromInside;
            renderer.renderFromInside = true;
            for (int side = 0; side < 6; side++) {
                // cube_all_inner_faces: each inner face's cullface is the side opposite it
                int opposite = side ^ 1;
                if (!renderer.renderAllFaces && !block.shouldSideBeRendered(
                    world,
                    x + Facing.offsetsXForSide[opposite],
                    y + Facing.offsetsYForSide[opposite],
                    z + Facing.offsetsZForSide[opposite],
                    opposite)) {
                    continue;
                }
                float c = FACE_SHADE[side];
                t.setBrightness(light);
                t.setColorOpaque_F(r * c, g * c, b * c);
                IIcon icon = renderer.getBlockIcon(block, world, x, y, z, side);
                switch (side) {
                    case 0:
                        renderer.renderFaceYNeg(block, x, y, z, icon);
                        break;
                    case 1:
                        renderer.renderFaceYPos(block, x, y, z, icon);
                        break;
                    case 2:
                        renderer.renderFaceZNeg(block, x, y, z, icon);
                        break;
                    case 3:
                        renderer.renderFaceZPos(block, x, y, z, icon);
                        break;
                    case 4:
                        renderer.renderFaceXNeg(block, x, y, z, icon);
                        break;
                    default:
                        renderer.renderFaceXPos(block, x, y, z, icon);
                        break;
                }
                drawn = true;
            }
            renderer.renderFromInside = inside;
            return drawn;
        }

        /** The plain cube, as vanilla draws a block's item. */
        @Override
        public void renderInventoryBlock(Block block, int meta, int modelId, RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            block.setBlockBoundsForItemRender();
            renderer.setRenderBoundsFromBlock(block);
            org.lwjgl.opengl.GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            float[][] normals = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
            for (int side = 0; side < 6; side++) {
                t.startDrawingQuads();
                t.setNormal(normals[side][0], normals[side][1], normals[side][2]);
                IIcon icon = renderer.getBlockIconFromSideAndMetadata(block, side, meta);
                switch (side) {
                    case 0:
                        renderer.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, icon);
                        break;
                    case 1:
                        renderer.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, icon);
                        break;
                    case 2:
                        renderer.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, icon);
                        break;
                    case 3:
                        renderer.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, icon);
                        break;
                    case 4:
                        renderer.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, icon);
                        break;
                    default:
                        renderer.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, icon);
                        break;
                }
                t.draw();
            }
            org.lwjgl.opengl.GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return true;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Full block also drawn from inside, so powder snow's sides show from within it. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Inside implements ISimpleBlockRenderingHandler {

        private final int id;

        Inside(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            renderer.setRenderBoundsFromBlock(block);
            boolean drawn = renderer.renderStandardBlock(block, x, y, z);
            renderer.renderFromInside = true;
            renderer.renderStandardBlock(block, x, y, z);
            renderer.renderFromInside = false;
            return drawn;
        }

        @Override
        public void renderInventoryBlock(Block block, int meta, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Stairs item with sprites placed by position, so sides are not mirrored. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Stairs implements ISimpleBlockRenderingHandler {

        private final int id;

        Stairs(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            return renderer.renderBlockStairs((BlockStairs) block, x, y, z);
        }

        @Override
        public void renderInventoryBlock(Block block, int meta, int modelId, RenderBlocks r) {
            ItemShapes.stairs(block, meta, r);
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return true;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Crossed-square plants, with an optional glowing overlay at full light. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Cross implements ISimpleBlockRenderingHandler {

        private final int id;

        Cross(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            int meta = world.getBlockMetadata(x, y, z);
            int color = block.colorMultiplier(world, x, y, z);
            t.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            t.setColorOpaque_F((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            renderer.drawCrossedSquares(renderer.getBlockIconFromSideAndMetadata(block, 0, meta), x, y, z, 1.0F);
            IIcon glow = block instanceof BlockModPlant ? ((BlockModPlant) block).glow(meta) : null;
            if (glow != null && !renderer.hasOverrideBlockTexture()) {
                t.setBrightness(15 << 20 | 15 << 4);
                t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
                renderer.drawCrossedSquares(glow, x, y, z, 1.0F);
            }
            return true;
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Crossed planes of a bud on the face it grows from; meta is its direction. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Bud implements ISimpleBlockRenderingHandler {

        private final int id;

        Bud(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            t.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            IIcon icon = block.getIcon(0, 0);
            int facing = world.getBlockMetadata(x, y, z) % 6;
            plane(t, icon, x, y, z, facing, 0.0D, 0.0D, 1.0D, 1.0D);
            plane(t, icon, x, y, z, facing, 0.0D, 1.0D, 1.0D, 0.0D);
            return true;
        }

        /** A plane from (p0, q0) to (p1, q1) across the face, standing along the growth direction. */
        private static void plane(Tessellator t, IIcon icon, int x, int y, int z, int facing, double p0, double q0,
            double p1, double q1) {
            double minU = icon.getMinU();
            double maxU = icon.getMaxU();
            double minV = icon.getMinV();
            double maxV = icon.getMaxV();
            // base (u = 0) to tip (u = 1); the top of the texture is the tip
            for (int side = 0; side < 2; side++) {
                double[][] corners = { { 0, p0, q0, minU, maxV }, { 1, p0, q0, minU, minV }, { 1, p1, q1, maxU, minV },
                    { 0, p1, q1, maxU, maxV } };
                for (int i = 0; i < 4; i++) {
                    double[] c = corners[side == 0 ? i : 3 - i];
                    double u = c[0];
                    double p = c[1];
                    double q = c[2];
                    double px;
                    double py;
                    double pz;
                    switch (facing) {
                        case 0:
                            px = p;
                            py = 1.0D - u;
                            pz = q;
                            break;
                        case 1:
                            px = p;
                            py = u;
                            pz = q;
                            break;
                        case 2:
                            px = p;
                            py = q;
                            pz = 1.0D - u;
                            break;
                        case 3:
                            px = p;
                            py = q;
                            pz = u;
                            break;
                        case 4:
                            px = 1.0D - u;
                            py = p;
                            pz = q;
                            break;
                        default:
                            px = u;
                            py = p;
                            pz = q;
                            break;
                    }
                    t.addVertexWithUV(x + px, y + py, z + pz, c[3], c[4]);
                }
            }
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** A flat quad against the face of the cell that holds the block (meta: down, up, north, south, west, east). */
    @ThreadSafeISBRH(perThread = false)
    private static final class Face implements ISimpleBlockRenderingHandler {

        private static final double E = 0.003D;
        private final int id;

        Face(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            t.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            IIcon icon = block.getIcon(0, 0);
            int mask = ((BlockGlowLichen) block).mask(world.getBlockMetadata(x, y, z));
            for (int side = 0; side < 6; side++) {
                if ((mask & 1 << side) != 0) {
                    face(t, icon, x, y, z, side);
                }
            }
            return true;
        }

        /** A quad against the given face of the cell, seen from both sides. */
        private static void face(Tessellator t, IIcon icon, int x, int y, int z, int side) {
            double[][] corners = { { 0, 0 }, { 0, 1 }, { 1, 1 }, { 1, 0 } };
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < 4; i++) {
                    double[] c = corners[pass == 0 ? i : 3 - i];
                    double a = c[0];
                    double b = c[1];
                    double px;
                    double py;
                    double pz;
                    double v;
                    switch (side) {
                        case 0:
                            px = a;
                            py = E;
                            pz = b;
                            v = b;
                            break;
                        case 1:
                            px = a;
                            py = 1.0D - E;
                            pz = b;
                            v = b;
                            break;
                        case 2:
                            px = a;
                            py = b;
                            pz = E;
                            v = 1.0D - b;
                            break;
                        case 3:
                            px = a;
                            py = b;
                            pz = 1.0D - E;
                            v = 1.0D - b;
                            break;
                        case 4:
                            px = E;
                            py = b;
                            pz = a;
                            v = 1.0D - b;
                            break;
                        default:
                            px = 1.0D - E;
                            py = b;
                            pz = a;
                            v = 1.0D - b;
                            break;
                    }
                    t.addVertexWithUV(
                        x + px,
                        y + py,
                        z + pz,
                        icon.getInterpolatedU(a * 16.0D),
                        icon.getInterpolatedV(v * 16.0D));
                }
            }
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Chain: two crossed strips along the axis in meta. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Chain implements ISimpleBlockRenderingHandler {

        private static final double D = 1.5D / 16.0D * Math.sqrt(0.5D);
        private final int id;

        Chain(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            t.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            IIcon icon = block.getIcon(0, 0);
            int axis = world.getBlockMetadata(x, y, z);
            strip(t, icon, x, y, z, axis, 0.5D - D, 0.5D - D, 0.5D + D, 0.5D + D, 0.0D);
            strip(t, icon, x, y, z, axis, 0.5D - D, 0.5D + D, 0.5D + D, 0.5D - D, 3.0D);
            return true;
        }

        /** A strip across (p0, q0)-(p1, q1) of the cross-section, along the whole axis, seen from both sides. */
        private static void strip(Tessellator t, IIcon icon, int x, int y, int z, int axis, double p0, double q0,
            double p1, double q1, double u) {
            double u0 = icon.getInterpolatedU(u);
            double u1 = icon.getInterpolatedU(u + 3.0D);
            double v0 = icon.getMinV();
            double v1 = icon.getMaxV();
            // (p, q, along the axis, u, v)
            double[][] corners = { { p0, q0, 0, u0, v1 }, { p0, q0, 1, u0, v0 }, { p1, q1, 1, u1, v0 },
                { p1, q1, 0, u1, v1 } };
            for (int side = 0; side < 2; side++) {
                for (int i = 0; i < 4; i++) {
                    double[] c = corners[side == 0 ? i : 3 - i];
                    double px;
                    double py;
                    double pz;
                    switch (axis) {
                        case 1:
                            px = c[2];
                            py = c[0];
                            pz = c[1];
                            break;
                        case 2:
                            px = c[0];
                            py = c[1];
                            pz = c[2];
                            break;
                        default:
                            px = c[0];
                            py = c[2];
                            pz = c[1];
                            break;
                    }
                    t.addVertexWithUV(x + px, y + py, z + pz, c[3], c[4]);
                }
            }
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Baked quads at a place in one light, shaded by the side they look to (a plant in a flower pot: block/Pots). */
    public static void drawQuads(float[][] quads, double x, double y, double z, int light) {
        Tessellator t = Tessellator.instance;
        t.setBrightness(light);
        for (float[] q : quads) {
            int shade = (int) q[2];
            float c = shade < 0 ? 1.0F : Model.SHADE[shade];
            t.setColorOpaque_F(c, c, c);
            Model.quad(t, q, x, y, z);
        }
    }

    /** Block drawn from its baked 26.3 model, culled and shaded like vanilla. */
    @ThreadSafeISBRH(perThread = false)
    private static final class Model implements ISimpleBlockRenderingHandler {

        private static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };
        private final int id;

        Model(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            String name = ((BakedModels.Holder) block).modelName();
            int own = block.getMixedBrightnessForBlock(world, x, y, z);
            double dx = 0;
            double dz = 0;
            if (block instanceof BakedModels.Offset) {
                dx = ((BakedModels.Offset) block).offsetX(x, y, z);
                dz = ((BakedModels.Offset) block).offsetZ(x, y, z);
            }
            float[][] all;
            if (block instanceof BakedModels.Keyed) {
                java.util.List<float[]> list = new java.util.ArrayList<>();
                for (String key : ((BakedModels.Keyed) block).modelKeys(world, x, y, z)) {
                    java.util.Collections.addAll(list, BakedModels.quads(name, key));
                }
                all = list.toArray(new float[0][]);
            } else {
                all = BakedModels.quads(name, world.getBlockMetadata(x, y, z));
            }
            boolean angelica = AngelicaLight.active();
            // The tinted faces' color (the faces with a tint index: grass, dry foliage)
            int tint = block.colorMultiplier(world, x, y, z);
            float tr = (tint >> 16 & 255) / 255.0F;
            float tg = (tint >> 8 & 255) / 255.0F;
            float tb = (tint & 255) / 255.0F;
            // Vanilla's smooth lighting, as it lights blocks (the option on, for blocks giving no light)
            boolean smooth = !angelica && net.minecraft.client.Minecraft.isAmbientOcclusionEnabled()
                && block.getLightValue() == 0;
            for (float[] q : all) {
                int cull = (int) q[1];
                int light = own;
                if (cull >= 0) {
                    int nx = x + Facing.offsetsXForSide[cull];
                    int ny = y + Facing.offsetsYForSide[cull];
                    int nz = z + Facing.offsetsZForSide[cull];
                    if (!renderer.renderAllFaces && !block.shouldSideBeRendered(world, nx, ny, nz, cull)) {
                        continue;
                    }
                    light = block.getMixedBrightnessForBlock(world, nx, ny, nz);
                }
                int shade = (int) q[2];
                // Angelica lights quads shaded by their own side; others keep their shade
                boolean byAngelica = angelica && shade >= 0 && shade == facing(q);
                float c = shade < 0 || byAngelica ? 1.0F : SHADE[shade];
                if (angelica) {
                    AngelicaLight.mark(t, byAngelica);
                }
                float r = q.length > 23 ? c * tr : c;
                float g = q.length > 23 ? c * tg : c;
                float b = q.length > 23 ? c * tb : c;
                int f = facing(q);
                if (smooth && shade >= 0 && shade == f) {
                    SmoothLight sl = this.smoothLight.get();
                    sl.face(world, block, x, y, z, f, onSide(q, f));
                    smoothQuad(t, q, x + dx, y, z + dz, sl, r, g, b);
                    continue;
                }
                t.setBrightness(light);
                t.setColorOpaque_F(r, g, b);
                quad(t, q, x + dx, y, z + dz);
            }
            if (angelica) {
                AngelicaLight.mark(t, false);
            }
            return true;
        }

        private final ThreadLocal<SmoothLight> smoothLight = ThreadLocal.withInitial(SmoothLight::new);

        /** The quad lies on that side of its block (all its corners in the side's plane). */
        private static boolean onSide(float[] q, int f) {
            int axis = f <= 1 ? 1 : f <= 3 ? 2 : 0;
            float edge = f % 2 == 0 ? 0.0F : 1.0F;
            for (int i = 0; i < 4; i++) {
                if (Math.abs(q[3 + i * 5 + axis] - edge) > 1.0E-4F) {
                    return false;
                }
            }
            return true;
        }

        /** A quad lit vertex by vertex. */
        private static void smoothQuad(Tessellator t, float[] q, double x, double y, double z, SmoothLight sl, float r,
            float g, float b) {
            IIcon icon = BakedModels.icon((int) q[0]);
            for (int i = 0; i < 4; i++) {
                int o = 3 + i * 5;
                float px = q[o];
                float py = q[o + 1];
                float pz = q[o + 2];
                float a = sl.aoAt(px, py, pz);
                t.setBrightness(sl.lightAt(px, py, pz));
                t.setColorOpaque_F(r * a, g * a, b * a);
                t.addVertexWithUV(
                    x + px,
                    y + py,
                    z + pz,
                    icon.getInterpolatedU(q[o + 3]),
                    icon.getInterpolatedV(q[o + 4]));
            }
        }

        /** The side a quad looks to, from its corners (down, up, north, south, west, east). */
        private static int facing(float[] q) {
            float ax = q[8] - q[3];
            float ay = q[9] - q[4];
            float az = q[10] - q[5];
            float bx = q[13] - q[3];
            float by = q[14] - q[4];
            float bz = q[15] - q[5];
            float nx = ay * bz - az * by;
            float ny = az * bx - ax * bz;
            float nz = ax * by - ay * bx;
            float mx = Math.abs(nx);
            float my = Math.abs(ny);
            float mz = Math.abs(nz);
            if (my >= mx && my >= mz) {
                return ny < 0 ? 0 : 1;
            }
            if (mz >= mx) {
                return nz < 0 ? 2 : 3;
            }
            return nx < 0 ? 4 : 5;
        }

        private static void quad(Tessellator t, float[] q, double x, double y, double z) {
            IIcon icon = BakedModels.icon((int) q[0]);
            for (int i = 0; i < 4; i++) {
                int o = 3 + i * 5;
                t.addVertexWithUV(
                    x + q[o],
                    y + q[o + 1],
                    z + q[o + 2],
                    icon.getInterpolatedU(q[o + 3]),
                    icon.getInterpolatedV(q[o + 4]));
            }
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
            Tessellator t = Tessellator.instance;
            String name = ((BakedModels.Holder) block).modelName();
            org.lwjgl.opengl.GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            t.startDrawingQuads();
            // item model by damage, one shared model, or the block's at the item's meta
            float[][] item = BakedModels.quads(name, "item/" + metadata);
            if (item.length == 0) {
                item = BakedModels.quads(name, "item");
            }
            for (float[] q : item.length > 0 ? item : BakedModels.quads(name, metadata)) {
                // The item is lit by GL from the normals
                int shade = q[2] < 0 ? 1 : (int) q[2];
                t.setNormal(
                    Facing.offsetsXForSide[shade],
                    Facing.offsetsYForSide[shade],
                    Facing.offsetsZForSide[shade]);
                quad(t, q, 0, 0, 0);
            }
            t.draw();
            org.lwjgl.opengl.GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return true;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

    /** Cauldron of lava, milk or powder snow: vanilla's empty cauldron plus the content's top. */
    @ThreadSafeISBRH(perThread = false)
    private static final class LavaCauldron implements ISimpleBlockRenderingHandler {

        private final int id;

        LavaCauldron(int id) {
            this.id = id;
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
            RenderBlocks renderer) {
            // Vanilla's cauldron but for its water (renderBlockCauldron draws water by the meta, here the lava's level)
            BlockCauldron c = (BlockCauldron) Blocks.cauldron;
            renderer.renderStandardBlock(c, x, y, z);
            Tessellator w = Tessellator.instance;
            w.setBrightness(c.getMixedBrightnessForBlock(world, x, y, z));
            w.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            IIcon side = c.getBlockTextureFromSide(2);
            float wall = 0.125F;
            renderer.renderFaceXPos(c, x - 1.0F + wall, y, z, side);
            renderer.renderFaceXNeg(c, x + 1.0F - wall, y, z, side);
            renderer.renderFaceZPos(c, x, y, z - 1.0F + wall, side);
            renderer.renderFaceZNeg(c, x, y, z + 1.0F - wall, side);
            IIcon inner = BlockCauldron.getCauldronIcon("inner");
            renderer.renderFaceYPos(c, x, y - 1.0F + 0.25F, z, inner);
            renderer.renderFaceYNeg(c, x, y + 1.0F - 0.75F, z, inner);
            Tessellator t = Tessellator.instance;
            IIcon lava = Blocks.lava.getIcon(1, 0);
            t.setBrightness(15 << 20 | 15 << 4);
            t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            // content top is 6 pixels up plus 3 per level; lava at full light
            boolean milk = block instanceof com.futureold.block.BlockMilkCauldron;
            boolean snow = block instanceof BlockPowderSnowCauldron;
            IIcon top = milk ? com.futureold.block.BlockMilk.instance.getIcon(1, 0)
                : snow ? ModBlocks.get("powder_snow")
                    .getIcon(1, 0) : Blocks.lava.getIcon(1, 0);
            if (milk || snow) {
                t.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            } else {
                t.setBrightness(15 << 20 | 15 << 4);
            }
            t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            int meta = world.getBlockMetadata(x, y, z);
            int level = milk ? 3 : snow ? BlockPowderSnowCauldron.level(meta) : BlockLavaCauldron.level(meta);
            double h = y + (6.0D + 3.0D * level) / 16;
            double a = 2.0D / 16;
            double b = 14.0D / 16;
            t.addVertexWithUV(x + a, h, z + a, top.getInterpolatedU(2), top.getInterpolatedV(2));
            t.addVertexWithUV(x + a, h, z + b, top.getInterpolatedU(2), top.getInterpolatedV(14));
            t.addVertexWithUV(x + b, h, z + b, top.getInterpolatedU(14), top.getInterpolatedV(14));
            t.addVertexWithUV(x + b, h, z + a, top.getInterpolatedU(14), top.getInterpolatedV(2));
            return true;
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return this.id;
        }
    }

}
