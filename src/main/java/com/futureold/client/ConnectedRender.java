package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockStainedGlassPane;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.BlockTripWire;
import net.minecraft.block.BlockWall;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.init.Blocks;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.block.BakedModels;
import com.futureold.block.BlockModPane;
import com.futureold.block.Fences;

/** Walls, panes and bars drawn with 26.3 shapes, vanilla's too. */
public final class ConnectedRender {

    private static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };
    private static final ForgeDirection[] SIDES = { ForgeDirection.NORTH, ForgeDirection.EAST, ForgeDirection.SOUTH,
        ForgeDirection.WEST };

    private ConnectedRender() {}

    // ------------------------------------------------------------------ walls

    /** The sides (north 1, east 2, south 4, west 8) a wall at (x, y, z) joins. */
    private static int wallSides(BlockWall wall, IBlockAccess world, int x, int y, int z) {
        int out = 0;
        Fences.at(x, y, z);
        for (int k = 0; k < 4; k++) {
            ForgeDirection d = SIDES[k];
            if (wall.canConnectWallTo(world, x + d.offsetX, y, z + d.offsetZ)) {
                out |= 1 << k;
            }
        }
        Fences.done();
        return out;
    }

    /** 26.3's WallBlock.shouldRaisePost. */
    private static boolean post(int sides, int tall, Block above, boolean aboveCovers, boolean aboveRaised) {
        if (above instanceof BlockWall && aboveRaised) {
            return true;
        }
        boolean n = (sides & 1) != 0;
        boolean e = (sides & 2) != 0;
        boolean s = (sides & 4) != 0;
        boolean w = (sides & 8) != 0;
        if (sides == 0 || n != s || e != w) {
            return true;
        }
        if ((tall & 5) == 5 || (tall & 10) == 10) {
            return false;
        }
        return above instanceof BlockTorch || above instanceof BlockSign
            || above instanceof BlockBasePressurePlate
            || above instanceof BlockTripWire
            || aboveCovers;
    }

    private static boolean straight(int sides) {
        return sides == 5 || sides == 10;
    }

    public static boolean wall(RenderBlocks r, BlockWall wall, int x, int y, int z) {
        IBlockAccess world = r.blockAccess;
        int sides = wallSides(wall, world, x, y, z);
        Block above = world.getBlock(x, y + 1, z);
        boolean covers = above.isSideSolid(world, x, y + 1, z, ForgeDirection.DOWN);
        int aboveSides = above instanceof BlockWall ? wallSides((BlockWall) above, world, x, y + 1, z) : 0;
        // A side is tall under a full face, or under a wall going the same way
        int tall = covers ? sides : sides & aboveSides;
        boolean aboveRaised = above instanceof BlockWall && !straight(aboveSides);
        boolean post = post(sides, tall, above, covers, aboveRaised);
        if (post) {
            box(r, wall, x, y, z, 4, 0, 4, 12, 16, 12);
        }
        // With a post the sides start at its faces: overlapping faces would flicker (1.7.10 lights each box apart)
        int[][] arms = post ? new int[][] { { 5, 0, 11, 4 }, { 12, 5, 16, 11 }, { 5, 12, 11, 16 }, { 0, 5, 4, 11 } }
            : new int[][] { { 5, 0, 11, 8 }, { 8, 5, 16, 11 }, { 5, 8, 11, 16 }, { 0, 5, 8, 11 } };
        for (int k = 0; k < 4; k++) {
            if ((sides & 1 << k) != 0) {
                int[] a = arms[k];
                box(r, wall, x, y, z, a[0], 0, a[1], a[2], (tall & 1 << k) != 0 ? 16 : 14, a[3]);
            }
        }
        return true;
    }

    /** A box in pixels, drawn as vanilla draws a block (light, textures by position as 26.3's uvlock). */
    private static void box(RenderBlocks r, Block b, int x, int y, int z, int x0, int y0, int z0, int x1, int y1,
        int z1) {
        r.setRenderBounds(x0 / 16.0D, y0 / 16.0D, z0 / 16.0D, x1 / 16.0D, y1 / 16.0D, z1 / 16.0D);
        r.renderStandardBlock(b, x, y, z);
    }

    // ------------------------------------------------------------------ panes and bars

    public static boolean pane(RenderBlocks r, BlockPane pane, int x, int y, int z) {
        IBlockAccess world = r.blockAccess;
        boolean bars = pane == Blocks.iron_bars || pane instanceof BlockModPane;
        int sides = Fences.paneSides(pane, world, x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        IIcon main = r.getBlockIcon(pane, world, x, y, z, 2);
        IIcon edge;
        if (r.hasOverrideBlockTexture()) {
            edge = r.overrideBlockTexture;
        } else if (pane instanceof BlockStainedGlassPane) {
            edge = ((BlockStainedGlassPane) pane).func_150104_b(meta);
        } else {
            edge = pane.func_150097_e();
        }
        IIcon[] icons = { main, edge };
        int color = pane.colorMultiplier(world, x, y, z);
        float cr = (color >> 16 & 255) / 255.0F;
        float cg = (color >> 8 & 255) / 255.0F;
        float cb = (color & 255) / 255.0F;
        Tessellator t = Tessellator.instance;
        int own = pane.getMixedBrightnessForBlock(world, x, y, z);
        for (BakedModels.Part part : BakedModels.parts(bars ? "bars" : "pane")) {
            if ((sides & part.mask) != part.value) {
                continue;
            }
            for (float[] q : part.quads) {
                int cull = (int) q[1];
                int light = own;
                if (cull >= 0) {
                    int nx = x + Facing.offsetsXForSide[cull];
                    int ny = y + Facing.offsetsYForSide[cull];
                    int nz = z + Facing.offsetsZForSide[cull];
                    if (!r.renderAllFaces && !pane.shouldSideBeRendered(world, nx, ny, nz, cull)) {
                        continue;
                    }
                    light = pane.getMixedBrightnessForBlock(world, nx, ny, nz);
                }
                float c = q[2] < 0 ? 1.0F : SHADE[(int) q[2]];
                t.setBrightness(light);
                t.setColorOpaque_F(cr * c, cg * c, cb * c);
                IIcon icon = icons[(int) q[0]];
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
        }
        return true;
    }

}
