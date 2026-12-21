package com.futureold.client;

import net.minecraft.client.model.ModelBook;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.block.BlockLectern;

/** Draws the open book on a lectern that has one. */
public class LecternRender extends TileEntitySpecialRenderer {

    private static final ResourceLocation BOOK = new ResourceLocation("textures/entity/enchanting_table_book.png");
    private final ModelBook book = new ModelBook();

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        int meta = te.getBlockMetadata();
        if (!BlockLectern.hasBook(meta)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 1.0625D, z + 0.5D);
        GL11.glRotatef(-BlockLectern.clockwiseYRot(meta), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(67.5F, 0.0F, 0.0F, 1.0F);
        GL11.glTranslatef(0.0F, -0.125F, 0.0F);
        bindTexture(BOOK);
        GL11.glEnable(GL11.GL_CULL_FACE);
        this.book.render(null, 0.0F, 0.1F, 0.9F, 1.2F, 0.0F, 0.0625F);
        GL11.glPopMatrix();
    }
}
