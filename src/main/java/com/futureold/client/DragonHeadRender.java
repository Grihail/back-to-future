package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.event.RenderPlayerEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.block.BlockDragonHead;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Dragon and piglin heads on blocks, in hand and worn, animated while powered. */
public final class DragonHeadRender extends TileEntitySpecialRenderer implements IItemRenderer {

    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/enderdragon/dragon.png");
    private static final ResourceLocation PIGLIN_TEXTURE = new ResourceLocation(
        com.futureold.FutureOld.MOD_ID,
        "textures/entity/piglin/piglin.png");

    /** Piglin head model with snout, tusks and flapping ears. */
    private static final class PiglinModel extends ModelBase {

        final ModelRenderer head;
        final ModelRenderer leftEar;
        final ModelRenderer rightEar;

        PiglinModel() {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.head = new ModelRenderer(this, 0, 0);
            this.head.addBox(-5.0F, -8.0F, -4.0F, 10, 8, 8);
            this.head.setTextureOffset(31, 1)
                .addBox(-2.0F, -4.0F, -5.0F, 4, 4, 1);
            this.head.setTextureOffset(2, 4)
                .addBox(2.0F, -2.0F, -5.0F, 1, 2, 1);
            this.head.setTextureOffset(2, 0)
                .addBox(-3.0F, -2.0F, -5.0F, 1, 2, 1);
            this.leftEar = new ModelRenderer(this, 51, 6);
            this.leftEar.addBox(0.0F, 0.0F, -2.0F, 1, 5, 4);
            this.leftEar.setRotationPoint(4.5F, -6.0F, 0.0F);
            this.head.addChild(this.leftEar);
            this.rightEar = new ModelRenderer(this, 39, 6);
            this.rightEar.addBox(-1.0F, 0.0F, -2.0F, 1, 5, 4);
            this.rightEar.setRotationPoint(-4.5F, -6.0F, 0.0F);
            this.head.addChild(this.rightEar);
        }

        void render(float animation, float yaw) {
            this.head.rotateAngleY = yaw * (float) Math.PI / 180.0F;
            this.head.rotateAngleX = 0.0F;
            this.leftEar.rotateAngleZ = (float) -(Math.cos(animation * (float) Math.PI * 0.2F * 1.2F) + 2.5D) * 0.2F;
            this.rightEar.rotateAngleZ = (float) (Math.cos(animation * (float) Math.PI * 0.2F) + 2.5D) * 0.2F;
            this.head.render(0.0625F);
        }
    }

    private final PiglinModel piglinModel = new PiglinModel();

    /** 26.3's DragonHeadModel.createHeadLayer (256 x 256). */
    private static final class Model extends ModelBase {

        final ModelRenderer head;
        final ModelRenderer jaw;

        Model() {
            this.textureWidth = 256;
            this.textureHeight = 256;
            setTextureOffset("head.upperlip", 176, 44);
            setTextureOffset("head.upperhead", 112, 30);
            setTextureOffset("head.scale", 0, 0);
            setTextureOffset("head.nostril", 112, 0);
            setTextureOffset("jaw.jaw", 176, 65);
            this.head = new ModelRenderer(this, "head");
            this.head.addBox("upperlip", -6.0F, -1.0F, -24.0F, 12, 5, 16);
            this.head.addBox("upperhead", -8.0F, -8.0F, -10.0F, 16, 16, 16);
            this.head.mirror = true;
            this.head.addBox("scale", -5.0F, -12.0F, -4.0F, 2, 4, 6);
            this.head.addBox("nostril", -5.0F, -3.0F, -22.0F, 2, 2, 4);
            this.head.mirror = false;
            this.head.addBox("scale", 3.0F, -12.0F, -4.0F, 2, 4, 6);
            this.head.addBox("nostril", 3.0F, -3.0F, -22.0F, 2, 2, 4);
            this.jaw = new ModelRenderer(this, "jaw");
            this.jaw.setRotationPoint(0.0F, 4.0F, -8.0F);
            this.jaw.addBox("jaw", -6.0F, 0.0F, -16.0F, 12, 4, 16);
            this.head.addChild(this.jaw);
        }

        void render(float animation, float yaw) {
            this.jaw.rotateAngleX = (float) (Math.sin(animation * Math.PI * 0.2D) + 1.0D) * 0.2F;
            this.head.rotateAngleY = yaw * (float) Math.PI / 180.0F;
            this.head.rotateAngleX = 0.0F;
            GL11.glTranslatef(0.0F, -0.374375F, 0.0F);
            GL11.glScalef(0.75F, 0.75F, 0.75F);
            this.head.render(0.0625F);
        }
    }

    private final Model model = new Model();

    /** The dragon's head with its base at (x, y, z), turned by yaw (as 1.7.10's skulls on a floor). */
    void head(double x, double y, double z, float yaw, float animation) {
        head(false, x, y, z, yaw, animation);
    }

    /** The dragon's or the piglin's head with its base at (x, y, z), turned by yaw. */
    void head(boolean piglin, double x, double y, double z, float yaw, float animation) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(piglin ? PIGLIN_TEXTURE : TEXTURE);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glTranslated(x, y, z);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        if (piglin) {
            this.piglinModel.render(animation, yaw);
        } else {
            this.model.render(animation, yaw);
        }
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ the block

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        BlockDragonHead.Tile tile = (BlockDragonHead.Tile) te;
        int meta = te.getBlockMetadata();
        float animation = tile.progress(partial);
        BlockDragonHead block = te.getBlockType() instanceof BlockDragonHead ? (BlockDragonHead) te.getBlockType()
            : null;
        boolean piglin = block != null && block.isPiglin();
        if (block == null || !block.isWall()) {
            head(piglin, x + 0.5D, y, z + 0.5D, meta * 360 / 16.0F, animation);
            return;
        }
        // On a wall (facing south, west, north, east), as 1.7.10's skulls
        switch (meta & 3) {
            case 0:
                head(piglin, x + 0.5D, y + 0.25D, z + 0.26D, 180.0F, animation);
                break;
            case 1:
                head(piglin, x + 0.74D, y + 0.25D, z + 0.5D, 270.0F, animation);
                break;
            case 2:
                head(piglin, x + 0.5D, y + 0.25D, z + 0.74D, 0.0F, animation);
                break;
            default:
                head(piglin, x + 0.26D, y + 0.25D, z + 0.5D, 90.0F, animation);
                break;
        }
    }

    // ------------------------------------------------------------------ the item

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return true;
    }

    /** Not as a block: on the head the player renderer leaves it to {@link #onPlayerSpecials}. */
    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.INVENTORY_BLOCK || helper == ItemRendererHelper.ENTITY_BOBBING
            || helper == ItemRendererHelper.ENTITY_ROTATION;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        GL11.glPushMatrix();
        if (net.minecraft.block.Block.getBlockFromItem(item.getItem()) instanceof BlockDragonHead
            && ((BlockDragonHead) net.minecraft.block.Block.getBlockFromItem(item.getItem())).isPiglin()) {
            // The piglin's as the other heads (SkullItemRender: template_skull)
            if (type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY) {
                GL11.glScalef(1.6F, 1.6F, 1.6F);
                head(true, 0.0D, -0.25D, 0.0D, 90.0F, 0.0F);
            } else {
                head(true, 0.5D, 0.25D, 0.5D, 135.0F, 0.0F);
            }
            GL11.glPopMatrix();
            return;
        }
        // As the other heads (SkullItemRender), the dragon's being twice as big drawn at 3/4
        if (type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY) {
            // the head at 26.3's GUI size, centered in the slot, facing east
            GL11.glScalef(0.96F, 0.96F, 0.96F);
            head(-0.375D, -0.375D, 0.0D, 90.0F, 0.0F);
        } else {
            GL11.glTranslatef(0.5F, 0.25F, 0.5F);
            GL11.glScalef(0.75F, 0.75F, 0.75F);
            head(0.0D, 0.0D, 0.0D, 135.0F, 0.0F);
        }
        GL11.glPopMatrix();
    }

    /** Worn: as 1.7.10 draws a worn skull, a little bigger (26.3's 1.1875). */
    @SubscribeEvent
    public void onPlayerSpecials(RenderPlayerEvent.Specials.Pre event) {
        boolean dragon = BlockDragonHead.ItemDragonHead.worn(event.entityPlayer);
        if (!dragon && !BlockDragonHead.ItemDragonHead.worn(event.entityPlayer, "piglin_head")) {
            return;
        }
        GL11.glPushMatrix();
        event.renderer.modelBipedMain.bipedHead.postRender(0.0625F);
        GL11.glScalef(1.1875F, -1.1875F, -1.1875F);
        head(!dragon, 0.0D, 0.0D, 0.0D, 180.0F, 0.0F);
        GL11.glPopMatrix();
    }

}
