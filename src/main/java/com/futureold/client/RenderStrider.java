package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityStrider;

/** Strider: adult or baby model, cold texture and shivering, saddle layer. */
public class RenderStrider extends RenderLiving {

    private static final ResourceLocation STRIDER = texture("strider");
    private static final ResourceLocation STRIDER_BABY = texture("strider_baby");
    private static final ResourceLocation COLD = texture("strider_cold");
    private static final ResourceLocation COLD_BABY = texture("strider_cold_baby");
    private static final ResourceLocation SADDLE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/equipment/strider_saddle/saddle.png");

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/strider/" + name + ".png");
    }

    private final ModelStrider adult = new ModelStrider(false);
    private final ModelStrider baby = new ModelStrider(true);
    private final ModelStrider saddle = new ModelStrider(false);

    public RenderStrider() {
        super(new ModelStrider(false), 0.5F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityStrider s = (EntityStrider) entity;
        if (s.isSuffocating()) {
            return s.isChild() ? COLD_BABY : COLD;
        }
        return s.isChild() ? STRIDER_BABY : STRIDER;
    }

    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float bodyYaw, float partial) {
        if (((EntityStrider) entity).isSuffocating()) {
            bodyYaw += (float) (Math.cos(MathHelper.floor_float(ageInTicks) * 3.25F) * Math.PI * 0.4F);
        }
        super.rotateCorpse(entity, ageInTicks, bodyYaw, partial);
    }

    /** The saddle's layer (a grown one's). */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityStrider s = (EntityStrider) entity;
        if (pass == 0 && s.isSaddled() && !s.isChild()) {
            bindTexture(SADDLE);
            setRenderPassModel(this.saddle);
            return 1;
        }
        return -1;
    }
}
