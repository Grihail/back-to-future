package com.futureold.client;

import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderVillager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityWanderingTrader;
import com.futureold.entity.Villagers;

/** Villager and wandering trader renderer with type, profession and level layers and the crossed-arms item. */
public class RenderVillager26 extends RenderLiving {

    private static final ResourceLocation VILLAGER = texture("villager/villager");
    private static final ResourceLocation VILLAGER_BABY = texture("villager/villager_baby");
    private static final ResourceLocation WANDERING_TRADER = texture("wandering_trader/wandering_trader");

    private final ModelVillager26 adult = new ModelVillager26(false, false);
    private final ModelVillager26 adultNoHat = new ModelVillager26(false, true);
    private final ModelVillager26 baby = new ModelVillager26(true, false);
    private final ModelVillager26 babyNoHat = new ModelVillager26(true, true);
    private final RenderVillager vanilla = new RenderVillager();

    public RenderVillager26() {
        super(new ModelVillager26(false, false), 0.5F);
        this.mainModel = this.adult;
        this.vanilla.setRenderManager(net.minecraft.client.renderer.entity.RenderManager.instance);
    }

    private static ResourceLocation texture(String path) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/" + path + ".png");
    }

    private static boolean foreign(Entity e) {
        return e instanceof EntityVillager && Villagers.foreign(e);
    }

    private static int unhappy(Entity e) {
        return e instanceof EntityWanderingTrader ? ((EntityWanderingTrader) e).getUnhappyCounter()
            : Villagers.getUnhappyCounter(e);
    }

    @Override
    public void doRender(EntityLiving e, double x, double y, double z, float yaw, float partial) {
        if (foreign(e)) {
            this.vanilla.doRender(e, x, y, z, yaw, partial);
            return;
        }
        ModelVillager26 model = e.isChild() ? this.baby : this.adult;
        boolean isUnhappy = unhappy(e) > 0;
        this.adult.unhappy = this.adultNoHat.unhappy = this.baby.unhappy = this.babyNoHat.unhappy = isUnhappy;
        this.mainModel = model;
        super.doRender(e, x, y, z, yaw, partial);
    }

    /** getBedOrientation: the bed's facing (south, west, north, east) of a sleeper, or -1. */
    private static int bedOrientation(EntityLivingBase e) {
        int[] p = e instanceof EntityVillager ? Villagers.sleepingPos(e) : null;
        if (p == null || !(e.worldObj.getBlock(p[0], p[1], p[2]) instanceof net.minecraft.block.BlockBed)) {
            return -1;
        }
        return net.minecraft.block.BlockBed.getDirection(e.worldObj.getBlockMetadata(p[0], p[1], p[2]));
    }

    /** LivingEntityRenderer.submit: a sleeper moved back toward its pillow (its standing eyes less 0.1). */
    @Override
    protected void renderLivingAt(EntityLivingBase e, double x, double y, double z) {
        int dir = bedOrientation(e);
        if (dir >= 0) {
            float headOffset = (e.isChild() ? 0.63F : 1.62F) - 0.1F;
            int[] step = { 0, 1, -1, 0, 0, -1, 1, 0 };
            x -= step[dir * 2] * headOffset;
            z -= step[dir * 2 + 1] * headOffset;
        }
        super.renderLivingAt(e, x, y, z);
    }

    /** setupRotations of a sleeper: turned by its bed (south 90, west 0, north 270, east 180), laid down. */
    @Override
    protected void rotateCorpse(EntityLivingBase e, float age, float yaw, float partial) {
        int dir = bedOrientation(e);
        if (dir < 0) {
            super.rotateCorpse(e, age, yaw, partial);
            return;
        }
        GL11.glRotatef(new float[] { 90.0F, 0.0F, 270.0F, 180.0F }[dir], 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(270.0F, 0.0F, 1.0F, 0.0F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity e) {
        if (e instanceof EntityWanderingTrader) {
            return WANDERING_TRADER;
        }
        return ((EntityLivingBase) e).isChild() ? VILLAGER_BABY : VILLAGER;
    }

    /** The body, then the villager's layers in the same pose. */
    @Override
    protected void renderModel(EntityLivingBase e, float limbSwing, float limbAmount, float age, float headYaw,
        float headPitch, float scale) {
        super.renderModel(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
        if (!(e instanceof EntityVillager) || e.isInvisible()) {
            return;
        }
        boolean isBaby = e.isChild();
        for (VillagerLayers.Layer l : VillagerLayers.of("villager", Villagers.typeId(e), Villagers.professionId(e),
            Villagers.level(e), isBaby)) {
            ModelVillager26 m = l.noHat ? isBaby ? this.babyNoHat : this.adultNoHat : isBaby ? this.baby : this.adult;
            bindTexture(l.texture);
            m.render(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
        }
    }

    /** CrossedArmsItemLayer: in the arms, turned and as an item on the ground. */
    @Override
    protected void renderEquippedItems(EntityLivingBase e, float partial) {
        ItemStack held = e.getHeldItem();
        if (held == null || e.isChild()) {
            return;
        }
        float s = 0.0625F;
        GL11.glPushMatrix();
        ((ModelVillager26) this.mainModel).translateToArms(s);
        GL11.glRotatef((float) Math.toDegrees(0.75F), 1.0F, 0.0F, 0.0F);
        GL11.glScalef(1.07F, 1.07F, 1.07F);
        GL11.glTranslatef(0.0F, 0.13F, -0.34F);
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        // the generated item model's ground transform: 2/16 up, half size, centered
        GL11.glTranslatef(0.0F, 0.125F, 0.0F);
        GL11.glScalef(0.5F, 0.5F, 0.5F);
        GL11.glTranslatef(-0.5F, -0.5F, 0.03125F);
        ItemRenderer r = this.renderManager.itemRenderer;
        r.renderItem(e, held, 0);
        GL11.glPopMatrix();
    }
}
