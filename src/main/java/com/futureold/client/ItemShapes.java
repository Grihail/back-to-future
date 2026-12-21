package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

/** Stairs and walls as items, turned the way 26.3 shows them. */
public final class ItemShapes {

    private ItemShapes() {}

    public static void stairs(Block block, int meta, RenderBlocks r) {
        boolean was = r.field_152631_f;
        r.field_152631_f = true;
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        r.setRenderBounds(0.0D, 0.0D, 0.0D, 0.5D, 1.0D, 1.0D);
        box(block, meta, r);
        r.setRenderBounds(0.5D, 0.0D, 0.0D, 1.0D, 0.5D, 1.0D);
        box(block, meta, r);
        GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        r.field_152631_f = was;
    }

    /** 26.3's wall_inventory: the post, and the side along north and south. */
    public static void wall(Block block, int meta, RenderBlocks r) {
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        r.setRenderBounds(0.25D, 0.0D, 0.25D, 0.75D, 1.0D, 0.75D);
        box(block, meta, r);
        r.setRenderBounds(0.3125D, 0.0D, 0.0D, 0.6875D, 0.8125D, 1.0D);
        box(block, meta, r);
        r.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
        GL11.glTranslatef(0.5F, 0.5F, 0.5F);
    }

    /** The six faces of the renderer's bounds, lit as an item by their normals. */
    private static void box(Block block, int meta, RenderBlocks r) {
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setNormal(0.0F, -1.0F, 0.0F);
        r.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, r.getBlockIconFromSideAndMetadata(block, 0, meta));
        t.setNormal(0.0F, 1.0F, 0.0F);
        r.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, r.getBlockIconFromSideAndMetadata(block, 1, meta));
        t.setNormal(0.0F, 0.0F, -1.0F);
        r.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, r.getBlockIconFromSideAndMetadata(block, 2, meta));
        t.setNormal(0.0F, 0.0F, 1.0F);
        r.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, r.getBlockIconFromSideAndMetadata(block, 3, meta));
        t.setNormal(-1.0F, 0.0F, 0.0F);
        r.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, r.getBlockIconFromSideAndMetadata(block, 4, meta));
        t.setNormal(1.0F, 0.0F, 0.0F);
        r.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, r.getBlockIconFromSideAndMetadata(block, 5, meta));
        t.draw();
    }

}
