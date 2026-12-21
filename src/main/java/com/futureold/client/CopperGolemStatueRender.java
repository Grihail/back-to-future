package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.block.BlockCopperGolemStatue;

/** Copper golem statue renderer: the pose model with the golem's texture, facing its way. */
public final class CopperGolemStatueRender extends TileEntitySpecialRenderer {

    private static ModelCopperGolem[] models;

    /** The four poses' models (standing is the golem's own layer). */
    static ModelCopperGolem model(int pose) {
        if (models == null) {
            ModelCopperGolem.Layer[] layers = ModelCopperGolem.Layer.values();
            models = new ModelCopperGolem[layers.length];
            for (int i = 0; i < layers.length; i++) {
                models[i] = new ModelCopperGolem(layers[i], true);
            }
        }
        return models[pose & 3];
    }

    static ResourceLocation texture(Block block) {
        String name = block instanceof BlockCopperGolemStatue ? ((BlockCopperGolemStatue) block).texture()
            : "copper_golem";
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/copper_golem/" + name + ".png");
    }

    /** The model in the statue's space (setupAnim: turned over), scaled to blocks. */
    static void draw(Block block, int pose) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture(block));
        ModelCopperGolem m = model(pose);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        m.setupAnim(null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        m.root.render(0.0625F);
    }

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        Block block = te.getBlockType();
        int meta = te.getBlockMetadata();
        GL11.glPushMatrix();
        // modelTransformation: to the bottom middle, turned by the facing's opposite's yRot
        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        int opposite = BlockCopperGolemStatue.facing(meta) + 2 & 3;
        GL11.glRotatef(-opposite * 90.0F, 0.0F, 1.0F, 0.0F);
        draw(block, BlockCopperGolemStatue.pose(meta));
        GL11.glPopMatrix();
    }

    /** The statue's item renderer: in slots and on the ground as 26.3, held like a block. */
    public static final class Item implements IItemRenderer {

        /** template_copper_golem_statue's gui and ground: rotation, translation (pixels), scale. */
        private static final float[] GUI = { 30, 45, 180, 0, 2, 0, 0.55F, 0.55F, 0.55F };
        private static final float[] GROUND = { 0, 0, 180, 0, 0, 0, 0.35F, 0.35F, 0.35F };

        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type != ItemRenderType.FIRST_PERSON_MAP;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            return helper == ItemRendererHelper.ENTITY_BOBBING || helper == ItemRendererHelper.ENTITY_ROTATION
                || helper == ItemRendererHelper.BLOCK_3D
                || helper == ItemRendererHelper.EQUIPPED_BLOCK;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
            Block block = Block.getBlockFromItem(stack.getItem());
            int pose = BlockCopperGolemStatue.poseOf(stack);
            GL11.glPushMatrix();
            switch (type) {
                case INVENTORY:
                    // GuiGraphics' item: the slot's middle, 16 pixels a block, y up
                    GL11.glEnable(GL11.GL_LIGHTING);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glTranslatef(8.0F, 8.0F, 0.0F);
                    GL11.glScalef(16.0F, -16.0F, 16.0F);
                    display(GUI);
                    special(block, pose);
                    GL11.glDisable(GL11.GL_LIGHTING);
                    break;
                case ENTITY:
                    // 1.7.10 draws a 3D item's block at a quarter
                    GL11.glScalef(4.0F, 4.0F, 4.0F);
                    display(GROUND);
                    special(block, pose);
                    break;
                default:
                    // Held as a block: the block's space from its corner
                    GL11.glTranslatef(0.5F, 0.0F, 0.5F);
                    draw(block, pose);
                    break;
            }
            GL11.glPopMatrix();
        }

        /** ItemTransform.apply, then its translate(-0.5, -0.5, -0.5). */
        private static void display(float[] d) {
            GL11.glTranslatef(d[3] / 16.0F, d[4] / 16.0F, d[5] / 16.0F);
            GL11.glRotatef(d[0], 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(d[1], 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(d[2], 0.0F, 0.0F, 1.0F);
            GL11.glScalef(d[6], d[7], d[8]);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        }

        /** The special model's transformation, then the model. */
        private static void special(Block block, int pose) {
            GL11.glTranslatef(0.5F, 1.5F, 0.5F);
            GL11.glScalef(1.0F, -1.0F, -1.0F);
            draw(block, pose);
        }
    }
}
