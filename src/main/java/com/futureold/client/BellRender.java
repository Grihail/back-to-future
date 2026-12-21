package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockBell;

/** Bell body renderer, swinging toward the side it was hit from while ringing. */
public class BellRender extends TileEntitySpecialRenderer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/bell/bell_body.png");

    private static final class Model extends ModelBase {

        final ModelRenderer body;

        Model() {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.body = new ModelRenderer(this, 0, 0);
            this.body.addBox(-3.0F, -6.0F, -3.0F, 6, 7, 6);
            this.body.setRotationPoint(8.0F, 12.0F, 8.0F);
            ModelRenderer base = new ModelRenderer(this, 0, 13);
            base.addBox(4.0F, 4.0F, 4.0F, 8, 2, 8);
            base.setRotationPoint(-8.0F, -12.0F, -8.0F);
            this.body.addChild(base);
        }
    }

    private final Model model = new Model();

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        if (!(te instanceof BlockBell.Tile)) {
            return;
        }
        BlockBell.Tile t = (BlockBell.Tile) te;
        float ticks = t.ticks + partial;
        float xRot = 0.0F, zRot = 0.0F;
        if (t.shaking) {
            float baseRot = MathHelper.sin(ticks / (float) Math.PI) / (4.0F + ticks / 3.0F);
            switch (t.clickDirection) {
                case 2:
                    xRot = -baseRot;
                    break;
                case 3:
                    xRot = baseRot;
                    break;
                case 5:
                    zRot = -baseRot;
                    break;
                case 4:
                    zRot = baseRot;
                    break;
                default:
                    break;
            }
        }
        this.model.body.rotateAngleX = xRot;
        this.model.body.rotateAngleZ = zRot;
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        bindTexture(TEXTURE);
        this.model.body.render(1.0F / 16.0F);
        GL11.glPopMatrix();
    }
}
