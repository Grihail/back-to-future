package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityHappyGhast;
import com.futureold.item.ItemHarness;

/** Happy ghast renderer with its harness and ropes. */
public class RenderHappyGhast extends RenderLiving {

    private static final ResourceLocation GHAST = texture("happy_ghast");
    private static final ResourceLocation GHAST_BABY = texture("happy_ghast_baby");
    private static final ResourceLocation ROPES = texture("happy_ghast_ropes");
    private static final ResourceLocation[] HARNESS = new ResourceLocation[ItemHarness.COLORS.length];

    static {
        for (int i = 0; i < HARNESS.length; i++) {
            HARNESS[i] = new ResourceLocation(
                FutureOld.MOD_ID,
                "textures/entity/equipment/happy_ghast_body/" + ItemHarness.COLORS[i] + "_harness.png");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/ghast/" + name + ".png");
    }

    private final ModelHappyGhast adult = new ModelHappyGhast(ModelHappyGhast.Kind.BODY, false);
    private final ModelHappyGhast baby = new ModelHappyGhast(ModelHappyGhast.Kind.BODY, true);
    private final ModelHappyGhast ropes = new ModelHappyGhast(ModelHappyGhast.Kind.ROPES, false);
    private final ModelHappyGhast babyRopes = new ModelHappyGhast(ModelHappyGhast.Kind.ROPES, true);
    private final ModelHappyGhast harness = new ModelHappyGhast(ModelHappyGhast.Kind.HARNESS, false);
    private final ModelHappyGhast babyHarness = new ModelHappyGhast(ModelHappyGhast.Kind.HARNESS, true);

    public RenderHappyGhast() {
        super(new ModelHappyGhast(ModelHappyGhast.Kind.BODY, false), 2.0F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        boolean child = entity.isChild();
        this.mainModel = child ? this.baby : this.adult;
        this.shadowSize = 2.0F * (child ? EntityHappyGhast.BABY_SCALE : 1.0F);
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLiving) entity).isChild() ? GHAST_BABY : GHAST;
    }

    /** The layers: its harness, then its ropes. */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityHappyGhast g = (EntityHappyGhast) entity;
        ItemStack body = g.getBodyItem();
        if (!ItemHarness.is(body)) {
            return -1;
        }
        if (pass == 0) {
            bindTexture(HARNESS[((ItemHarness) body.getItem()).color]);
            setRenderPassModel(g.isChild() ? this.babyHarness : this.harness);
            return 1;
        }
        if (pass == 1 && g.isLeashHolder()) {
            bindTexture(ROPES);
            setRenderPassModel(g.isChild() ? this.babyRopes : this.ropes);
            return 1;
        }
        return -1;
    }
}
