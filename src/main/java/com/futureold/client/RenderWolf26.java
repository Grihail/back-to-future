package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockBanner;
import com.futureold.entity.Wolves;

/** Wolf renderer: adult or pup model, variant texture, darker when wet, armor and collar layers. */
public class RenderWolf26 extends RenderLiving {

    /** By variant, then wild, tame, angry, then the pup's three. */
    private static final ResourceLocation[][] TEXTURES = new ResourceLocation[Wolves.VARIANTS.length][6];
    private static final ResourceLocation COLLAR = texture("wolf_collar");
    private static final ResourceLocation COLLAR_BABY = texture("wolf_collar_baby");

    static {
        String[] kinds = { "", "_tame", "_angry", "_baby", "_tame_baby", "_angry_baby" };
        for (int v = 0; v < Wolves.VARIANTS.length; v++) {
            // WolfVariants.register: the pale one's files are the wolf's
            String file = v == 0 ? "wolf" : "wolf_" + Wolves.VARIANTS[v];
            for (int k = 0; k < kinds.length; k++) {
                TEXTURES[v][k] = texture(file + kinds[k]);
            }
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/wolf/" + name + ".png");
    }

    private final ModelWolf26 adult = new ModelWolf26(false, 0.0F);
    private final ModelWolf26 baby = new ModelWolf26(true, 0.0F);

    public RenderWolf26() {
        super(new ModelWolf26(false, 0.0F), 0.5F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        ModelWolf26 model = entity.isChild() ? this.baby : this.adult;
        model.partial = partial;
        this.mainModel = model;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    /** Wolf.getTexture: tame, else angry, else wild; of the adult's or the pup's assets. */
    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityWolf wolf = (EntityWolf) entity;
        int kind = wolf.isTamed() ? 1 : wolf.isAngry() ? 2 : 0;
        return TEXTURES[Wolves.variant(wolf)][kind + (wolf.isChild() ? 3 : 0)];
    }

    /** Draws the wolf darker while wet, then its armor in the same pose. */
    @Override
    protected void renderModel(EntityLivingBase e, float a, float b, float c, float d, float f, float g) {
        EntityWolf wolf = (EntityWolf) e;
        float shade = wolf.getWolfShaking() ? Math.min(wolf.getShadingWhileShaking(((ModelWolf26) this.mainModel).partial), 1.0F)
            : 1.0F;
        GL11.glColor4f(shade, shade, shade, 1.0F);
        super.renderModel(e, a, b, c, d, f, g);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        WolfArmorRender.render(wolf, a, b, c, d, f, g, ((ModelWolf26) this.mainModel).partial);
    }

    /** WolfCollarLayer: a tame wolf's, not an invisible one's, tinted (DyeColor's texture color). */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityWolf wolf = (EntityWolf) entity;
        if (pass == 0 && wolf.isTamed() && !wolf.isInvisible()) {
            bindTexture(wolf.isChild() ? COLLAR_BABY : COLLAR);
            int color = BlockBanner.COLORS[wolf.getCollarColor()];
            GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            setRenderPassModel(this.mainModel);
            return 1;
        }
        if (pass == 1) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        return -1;
    }
}
