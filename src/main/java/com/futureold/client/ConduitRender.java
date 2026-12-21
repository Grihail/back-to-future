package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.block.BlockConduit;

/** Conduit renderer: the shell when inactive; cage, wind and eye when active. */
public final class ConduitRender extends TileEntitySpecialRenderer {

    private static final ResourceLocation SHELL = texture("base");
    private static final ResourceLocation CAGE = texture("cage");
    private static final ResourceLocation WIND = texture("wind");
    private static final ResourceLocation VERTICAL_WIND = texture("wind_vertical");
    private static final ResourceLocation OPEN_EYE = texture("open_eye");
    private static final ResourceLocation CLOSED_EYE = texture("closed_eye");
    /** wind.png.mcmeta: frames 32 high in a 704-high strip, 3 ticks each. */
    private static final int WIND_FRAMES = 22;
    private static final int WIND_FRAMETIME = 3;

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/conduit/" + name + ".png");
    }

    /** One of 26.3's layers: a single box on its own texture size. */
    private static ModelRenderer part(int width, int height, float x, float y, float z, int w, int h, int d,
        float grow) {
        ModelBase base = new ModelBase() {};
        base.textureWidth = width;
        base.textureHeight = height;
        ModelRenderer part = new ModelRenderer(base, 0, 0);
        part.addBox(x, y, z, w, h, d, grow);
        return part;
    }

    /** createEyeLayer, createWindLayer, createShellLayer, createCageLayer. */
    private static final ModelRenderer EYE = part(16, 16, -4.0F, -4.0F, 0.0F, 8, 8, 0, 0.01F);
    private static final ModelRenderer WIND_PART = part(64, 32, -8.0F, -8.0F, -8.0F, 16, 16, 16, 0.0F);
    static final ModelRenderer SHELL_PART = part(32, 16, -3.0F, -3.0F, -3.0F, 6, 6, 6, 0.0F);
    private static final ModelRenderer CAGE_PART = part(32, 16, -4.0F, -4.0F, -4.0F, 8, 8, 8, 0.0F);

    private static void bind(ResourceLocation texture) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture);
    }

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        BlockConduit.Tile tile = (BlockConduit.Tile) te;
        boolean active = tile.isActive();
        float activeRotation = tile.getActiveRotation(active ? partial : 0.0F);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!active) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            // rotateDegrees of the rotation in radians, as 26.3 does
            GL11.glRotatef(activeRotation, 0.0F, 1.0F, 0.0F);
            bind(SHELL);
            SHELL_PART.render(0.0625F);
            GL11.glPopMatrix();
        } else {
            float rotation = activeRotation * (180.0F / (float) Math.PI);
            float animTime = tile.tickCount + partial;
            int animationPhase = tile.tickCount / 66 % 3;
            float hh = MathHelper.sin(animTime * 0.1F) / 2.0F + 0.5F;
            hh = hh * hh + hh;
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            // the cage, about the axis (0.5, 1, 0.5)
            GL11.glPushMatrix();
            GL11.glTranslatef(0.5F, 0.3F + hh * 0.2F, 0.5F);
            GL11.glRotatef(rotation, 0.5F, 1.0F, 0.5F);
            bind(CAGE);
            CAGE_PART.render(0.0625F);
            GL11.glPopMatrix();
            // the wind
            ResourceLocation wind = animationPhase == 1 ? VERTICAL_WIND : WIND;
            int frame = (int) (te.getWorldObj()
                .getTotalWorldTime() / WIND_FRAMETIME % WIND_FRAMES);
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, (float) frame / WIND_FRAMES, 0.0F);
            GL11.glScalef(1.0F, 1.0F / WIND_FRAMES, 1.0F);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            bind(wind);
            GL11.glPushMatrix();
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            if (animationPhase == 1) {
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
            } else if (animationPhase == 2) {
                GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
            }
            WIND_PART.render(0.0625F);
            GL11.glPopMatrix();
            // rotationXYZ(pi, 0, pi): half a turn about Y
            GL11.glPushMatrix();
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            GL11.glScalef(0.875F, 0.875F, 0.875F);
            GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
            WIND_PART.render(0.0625F);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            // the eye faces the camera
            GL11.glPushMatrix();
            GL11.glTranslatef(0.5F, 0.3F + hh * 0.2F, 0.5F);
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            GL11.glRotatef(180.0F - RenderManager.instance.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-RenderManager.instance.playerViewX, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
            GL11.glScalef(1.3333334F, 1.3333334F, 1.3333334F);
            bind(tile.isHunting() ? OPEN_EYE : CLOSED_EYE);
            EYE.render(0.0625F);
            GL11.glPopMatrix();
        }
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glPopMatrix();
    }

    /** The conduit item: its shell, scaled to a block. */
    public static final class ItemShell implements IItemRenderer {

        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type != ItemRenderType.FIRST_PERSON_MAP;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            return helper == ItemRendererHelper.INVENTORY_BLOCK || helper == ItemRendererHelper.ENTITY_BOBBING
                || helper == ItemRendererHelper.ENTITY_ROTATION
                || helper == ItemRendererHelper.BLOCK_3D
                || helper == ItemRendererHelper.EQUIPPED_BLOCK;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
            GL11.glPushMatrix();
            float scale;
            switch (type) {
                case INVENTORY:
                    scale = 1.6F;
                    break;
                case ENTITY:
                    scale = 2.0F;
                    break;
                case EQUIPPED:
                    GL11.glTranslatef(0.5F, 0.5F, 0.5F);
                    scale = 1.3333334F;
                    break;
                default:
                    GL11.glTranslatef(0.5F, 0.5F, 0.5F);
                    scale = 2.0F;
                    break;
            }
            GL11.glScalef(scale, scale, scale);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            bind(SHELL);
            SHELL_PART.render(0.0625F);
            GL11.glPopMatrix();
        }
    }
}
