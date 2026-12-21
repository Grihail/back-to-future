package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityDrowned;
import com.futureold.entity.EntityModMonster;
import com.futureold.entity.EntityModZombie;
import com.futureold.item.ItemModArmor;
import com.futureold.item.ItemSpear;
import com.futureold.item.ItemTrident;

/** Renderer for the mod's zombies, skeletons and piglins: adult or baby models, armor, outer layers, held items. */
public class RenderModMonster extends RenderBiped {

    private final ModelHumanoid26 adult;
    private final ModelHumanoid26 baby;
    private ModelHumanoid26 outer;
    private ModelHumanoid26 inner;
    private final ModelHumanoid26[] babyArmor = new ModelHumanoid26[4];
    private final ResourceLocation texture;
    private final ResourceLocation babyTexture;
    private final float adultScale;
    private final boolean skeleton;
    private ModelHumanoid26 outerLayer;
    private ModelHumanoid26 babyOuterLayer;
    private ResourceLocation outerTexture;
    private ResourceLocation babyOuterTexture;

    /** A renderer of an adult model (and a baby one, or null) with their textures (paths in the mod's assets). */
    public RenderModMonster(ModelHumanoid26 adult, ModelHumanoid26 baby, ModelHumanoid26.Kind kind, String texture,
        String babyTexture, float adultScale) {
        super(adult, 0.5F);
        this.adult = adult;
        this.baby = baby;
        this.skeleton = kind == ModelHumanoid26.Kind.SKELETON;
        boolean piglin = kind == ModelHumanoid26.Kind.PIGLIN;
        this.outer = new ModelHumanoid26(kind, piglin ? 1.02F : 1.0F, 32);
        this.inner = new ModelHumanoid26(kind, 0.5F, 32);
        this.field_82423_g = this.outer;
        this.field_82425_h = this.inner;
        for (int i = 0; i < 4; i++) {
            this.babyArmor[i] = piglin ? ModelHumanoid26.babyPiglinArmor(i) : ModelHumanoid26.babyArmor(i);
        }
        this.texture = new ResourceLocation(FutureOld.MOD_ID, texture);
        this.babyTexture = babyTexture == null ? null : new ResourceLocation(FutureOld.MOD_ID, babyTexture);
        this.adultScale = adultScale;
    }

    /** An outer layer (its baby one, or null) over the body, with its textures (paths in the mod's assets). */
    public RenderModMonster withOuterLayer(ModelHumanoid26 adult, ModelHumanoid26 baby, String texture,
        String babyTexture) {
        this.outerLayer = adult;
        this.babyOuterLayer = baby;
        this.outerTexture = new ResourceLocation(FutureOld.MOD_ID, texture);
        this.babyOuterTexture = babyTexture == null ? null : new ResourceLocation(FutureOld.MOD_ID, babyTexture);
        return this;
    }

    /** The armor's models (outer and inner) of the kind's own (the zombie villager's). */
    public RenderModMonster withArmor(ModelHumanoid26 outer, ModelHumanoid26 inner) {
        this.outer = outer;
        this.inner = inner;
        this.field_82423_g = outer;
        this.field_82425_h = inner;
        return this;
    }

    protected static boolean isBaby(Entity e) {
        return e instanceof EntityModZombie && ((EntityModZombie) e).isBaby()
            || e instanceof com.futureold.entity.EntityModPiglin && ((com.futureold.entity.EntityModPiglin) e).isBaby();
    }

    @Override
    public void doRender(EntityLiving e, double x, double y, double z, float yaw, float partial) {
        boolean baby = isBaby(e) && this.baby != null;
        ModelHumanoid26 main = baby ? this.baby : this.adult;
        this.mainModel = main;
        this.modelBipedMain = main;
        if (e instanceof EntityModMonster) {
            EntityModMonster m = (EntityModMonster) e;
            main.setState(m, partial);
            this.outer.setState(m, partial);
            this.inner.setState(m, partial);
            for (ModelHumanoid26 a : this.babyArmor) {
                a.setState(m, partial);
            }
            if (this.outerLayer != null) {
                this.outerLayer.setState(m, partial);
            }
            if (this.babyOuterLayer != null) {
                this.babyOuterLayer.setState(m, partial);
            }
        }
        super.doRender(e, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityLiving e) {
        return isBaby(e) && this.babyTexture != null ? this.babyTexture : this.texture;
    }

    /** The adult layer's scale (the husk's MeshTransformer.scaling(1.0625)). */
    @Override
    protected void preRenderCallback(EntityLivingBase e, float partial) {
        if (!isBaby(e) && this.adultScale != 1.0F) {
            GL11.glScalef(this.adultScale, this.adultScale, this.adultScale);
        }
    }

    /** A converting zombie shakes and a swimming drowned tilts along its look. */
    @Override
    protected void rotateCorpse(EntityLivingBase e, float age, float yaw, float partial) {
        if (e instanceof EntityModZombie
            && (((EntityModZombie) e).isUnderWaterConverting() || ((EntityModZombie) e).isFreezingConverting())
            || e instanceof com.futureold.entity.EntityModPiglin && ((com.futureold.entity.EntityModPiglin) e).isConverting()
            || e instanceof com.futureold.entity.EntityZombieVillager
                && ((com.futureold.entity.EntityZombieVillager) e).isConverting()) {
            yaw += (float) (Math.cos(MathHelper.floor_float(age) * 3.25F) * Math.PI * 0.4F);
        }
        super.rotateCorpse(e, age, yaw, partial);
        if (e instanceof EntityDrowned) {
            float swimAmount = ((EntityDrowned) e).getSwimAmount(partial);
            if (swimAmount > 0.0F) {
                float pitch = e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * partial;
                float half = e.height / 2.0F;
                GL11.glTranslatef(0.0F, half, 0.0F);
                GL11.glRotatef(swimAmount * (-10.0F - pitch), 1.0F, 0.0F, 0.0F);
                GL11.glTranslatef(0.0F, -half, 0.0F);
            }
        }
    }

    /** The body, then its outer layer in the same pose (RenderLayer.coloredCutoutModelCopyLayerRender). */
    @Override
    protected void renderModel(EntityLivingBase e, float limbSwing, float limbAmount, float age, float headYaw,
        float headPitch, float scale) {
        super.renderModel(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
        boolean baby = isBaby(e);
        ModelHumanoid26 layer = baby ? this.babyOuterLayer : this.outerLayer;
        ResourceLocation tex = baby ? this.babyOuterTexture : this.outerTexture;
        if (layer == null || tex == null || e.isInvisible()) {
            return;
        }
        layer.onGround = this.mainModel.onGround;
        layer.isRiding = this.mainModel.isRiding;
        layer.isChild = false;
        bindTexture(tex);
        layer.render(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
    }

    // ------------------------------------------------------------------ armor

    /** A baby's armor: 26.3's baby armor model in humanoid_baby's texture of its material (leather dyed). */
    @Override
    protected int shouldRenderPass(EntityLiving e, int pass, float partial) {
        if (!isBaby(e)) {
            return super.shouldRenderPass(e, pass, partial);
        }
        ItemStack stack = e.func_130225_q(3 - pass);
        if (stack == null || !(stack.getItem() instanceof ItemArmor)) {
            return -1;
        }
        ItemArmor armor = (ItemArmor) stack.getItem();
        bindTexture(babyArmorTexture(armor, false));
        setRenderPassModel(this.babyArmor[pass]);
        int color = armor.getColor(stack);
        if (color != -1) {
            GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            return stack.isItemEnchanted() ? 31 : 16;
        }
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
        return stack.isItemEnchanted() ? 15 : 1;
    }

    /** The dyed leather's overlay of a baby's armor. */
    @Override
    protected void func_82408_c(EntityLiving e, int pass, float partial) {
        if (!isBaby(e)) {
            super.func_82408_c(e, pass, partial);
            return;
        }
        ItemStack stack = e.func_130225_q(3 - pass);
        if (stack != null && stack.getItem() instanceof ItemArmor) {
            bindTexture(babyArmorTexture((ItemArmor) stack.getItem(), true));
            GL11.glColor3f(1.0F, 1.0F, 1.0F);
        }
    }

    /** EquipmentAssets of the armor (26.3's names), its humanoid_baby texture. */
    private static ResourceLocation babyArmorTexture(ItemArmor armor, boolean overlay) {
        String material;
        if (armor instanceof ItemModArmor) {
            material = ((ItemModArmor) armor).material();
        } else {
            switch (armor.getArmorMaterial()) {
                case CLOTH:
                    material = "leather";
                    break;
                case CHAIN:
                    material = "chainmail";
                    break;
                case GOLD:
                    material = "gold";
                    break;
                case DIAMOND:
                    material = "diamond";
                    break;
                default:
                    material = "iron";
                    break;
            }
        }
        return new ResourceLocation(
            FutureOld.MOD_ID,
            "textures/entity/equipment/humanoid_baby/" + material + (overlay ? "_overlay" : "") + ".png");
    }

    // ------------------------------------------------------------------ held items

    @Override
    protected void renderEquippedItems(EntityLiving e, float partial) {
        ItemStack held = e.getHeldItem();
        boolean spear = held != null && held.getItem() instanceof ItemSpear;
        boolean trident = held != null && held.getItem() instanceof ItemTrident;
        boolean crossbow = held != null && held.getItem() instanceof com.futureold.item.ItemCrossbow;
        float armX = this.modelBipedMain.bipedRightArm.rotationPointX;
        if (this.skeleton) {
            this.modelBipedMain.bipedRightArm.rotationPointX += 1.0F;
        }
        if (trident) {
            e.setCurrentItemOrArmor(0, null);
            try {
                super.renderEquippedItems(e, partial);
            } finally {
                e.setCurrentItemOrArmor(0, held);
            }
            GL11.glPushMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            toHand(e);
            TridentRender.inMobHand(held, e instanceof EntityModMonster && ((EntityModMonster) e).isUsingItem());
            GL11.glPopMatrix();
        } else if (crossbow) {
            e.setCurrentItemOrArmor(0, null);
            try {
                super.renderEquippedItems(e, partial);
            } finally {
                e.setCurrentItemOrArmor(0, held);
            }
            GL11.glPushMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            toHand(e);
            float charging = e instanceof com.futureold.entity.EntityModPiglin
                && ((com.futureold.entity.EntityModPiglin) e).isChargingCrossbow()
                    ? ((EntityModMonster) e).clientUseTicks + partial
                    : -1.0F;
            CrossbowRender.inMobHand(held, charging);
            GL11.glPopMatrix();
        } else if (spear) {
            // 1.7.10's hand without the spear (its head item), then the spear as 26.3 holds it
            e.setCurrentItemOrArmor(0, null);
            try {
                super.renderEquippedItems(e, partial);
            } finally {
                e.setCurrentItemOrArmor(0, held);
            }
            renderSpear(e, held, partial);
        } else {
            super.renderEquippedItems(e, partial);
        }
        this.modelBipedMain.bipedRightArm.rotationPointX = armX;
        if (e instanceof EntityDrowned && ((EntityDrowned) e).getOffhand() != null) {
            renderOffhand(e, ((EntityDrowned) e).getOffhand());
        }
        if (e instanceof com.futureold.entity.EntityModPiglin
            && ((com.futureold.entity.EntityModPiglin) e).getOffhand() != null) {
            renderOffhand(e, ((com.futureold.entity.EntityModPiglin) e).getOffhand());
        }
    }

    /** Draws a held spear with its stab and charge animations. */
    private void renderSpear(EntityLiving e, ItemStack stack, float partial) {
        ItemSpear spear = (ItemSpear) stack.getItem();
        ModelHumanoid26 model = (ModelHumanoid26) this.modelBipedMain;
        GL11.glPushMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        toHand(e);
        float swing = model.onGround;
        float forward = spear.forwardMovement(stack);
        if (swing > 0.0F) {
            float attack = ModelHumanoid26.inQuad(ModelHumanoid26.progress(swing, 0.05F, 0.2F));
            float retract = ModelHumanoid26.inOutExpo(ModelHumanoid26.progress(swing, 0.4F, 1.0F));
            around(-70.0F * (attack - retract), 1, 0, 0, 0.0F, -0.125F, 0.125F);
            GL11.glTranslatef(0.0F, forward * (attack - retract), 0.0F);
        }
        if (model.useTicks != 0.0F) {
            float attack = ModelHumanoid26.inQuad(ModelHumanoid26.progress(swing, 0.05F, 0.2F));
            float retract = ModelHumanoid26.inOutExpo(ModelHumanoid26.progress(swing, 0.4F, 1.0F));
            ModelHumanoid26.UseParams p = new ModelHumanoid26.UseParams(spear, stack, model.useTicks);
            float raised = 1.0F - ModelHumanoid26.outBack(1.0F - p.raiseProgress);
            float hit = hitFeedback(model.sinceKineticHit);
            GL11.glTranslatef(0.0F, -hit * 0.4F, -forward * (raised - p.raiseBackProgress) + hit);
            around(
                -(70.0F * (p.raiseProgress - p.raiseBackProgress) - 40.0F * (attack - retract)),
                1,
                0,
                0,
                0.0F,
                -0.03125F,
                0.125F);
            around(90.0F * (p.raiseProgress - p.swayProgress + 3.0F * retract + attack), 0, 1, 0, 0.0F, 0.0F, 0.125F);
        }
        SpearRender.display(SPEAR_THIRD_RIGHT, false);
        SpearRender.sprite(spear.inHandIcon(), stack.hasEffect(0));
        GL11.glPopMatrix();
    }

    /** Draws the off-hand item by mirroring the right-hand drawing onto the left arm. */
    private void renderOffhand(EntityLiving e, ItemStack stack) {
        GL11.glPushMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.modelBipedMain.bipedLeftArm.postRender(0.0625F);
        GL11.glTranslatef(0.0625F, 0.4375F, 0.0625F);
        GL11.glScalef(-1.0F, 1.0F, 1.0F);
        float s = 0.375F;
        GL11.glTranslatef(0.25F, 0.1875F, -0.1875F);
        GL11.glScalef(s, s, s);
        GL11.glRotatef(60.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(20.0F, 0.0F, 0.0F, 1.0F);
        this.renderManager.itemRenderer.renderItem(e, stack, 0);
        GL11.glPopMatrix();
    }

    /** ItemInHandLayer: from the right hand (translateToHand) into the item's space (a baby's offset less). */
    private void toHand(EntityLiving e) {
        boolean baby = isBaby(e);
        this.modelBipedMain.bipedRightArm.postRender(0.0625F);
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef((baby ? 0.0F : 1.0F) / 16.0F, (baby ? 1.0F : 2.0F) / 16.0F, (baby ? -4.5F : -10.0F) / 16.0F);
    }

    /** spear_in_hand.json's thirdperson_righthand. */
    private static final float[] SPEAR_THIRD_RIGHT = { 5, 270, -40, 0, 2, 2, 1.7F, 1.7F, 0.85F };

    /** SpearAnimations.hitFeedbackAmount. */
    private static float hitFeedback(float ticksSince) {
        return 0.4F * (ModelHumanoid26.outQuart(ModelHumanoid26.progress(ticksSince, 1.0F, 3.0F))
            - ModelHumanoid26.inOutSine(ModelHumanoid26.progress(ticksSince, 3.0F, 10.0F)));
    }

    /** PoseStack.rotateAround. */
    private static void around(float degrees, float ax, float ay, float az, float px, float py, float pz) {
        GL11.glTranslatef(px, py, pz);
        GL11.glRotatef(degrees, ax, ay, az);
        GL11.glTranslatef(-px, -py, -pz);
    }
}
