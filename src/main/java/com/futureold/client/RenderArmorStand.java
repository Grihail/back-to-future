package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.ArmorStandPoses;
import com.futureold.entity.EntityArmorStand;

/** Armor stand drawn as in Bedrock, in its pose, with armor and held items. */
final class RenderArmorStand extends RendererLivingEntity {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/armorstand.png");
    private static final float DEG = (float) Math.PI / 180.0F;

    static int poseOf(Entity e) {
        return e instanceof EntityArmorStand ? ((EntityArmorStand) e).getPose() : 0;
    }

    /** The body's rotation about the model's origin (the body's top), as a part's: z, then y, then x. */
    static void rotateBody(int pose) {
        float[] r = ArmorStandPoses.get(pose, ArmorStandPoses.BODY);
        if (r[2] != 0) {
            GL11.glRotatef(r[2], 0.0F, 0.0F, 1.0F);
        }
        if (r[1] != 0) {
            GL11.glRotatef(r[1], 0.0F, 1.0F, 0.0F);
        }
        if (r[0] != 0) {
            GL11.glRotatef(r[0], 1.0F, 0.0F, 0.0F);
        }
    }

    static void pose(ModelRenderer part, int pose, int which) {
        float[] r = ArmorStandPoses.get(pose, which);
        part.rotateAngleX = r[0] * DEG;
        part.rotateAngleY = r[1] * DEG;
        part.rotateAngleZ = r[2] * DEG;
    }

    /** Bedrock's geometry.armor_stand (64 x 64), in Java's model space. */
    static final class Model extends ModelBase {

        final ModelRenderer head;
        final ModelRenderer body;
        final ModelRenderer rightArm;
        final ModelRenderer leftArm;
        final ModelRenderer rightLeg;
        final ModelRenderer leftLeg;
        final ModelRenderer rightStick;
        final ModelRenderer leftStick;
        final ModelRenderer shoulderStick;
        final ModelRenderer basePlate;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.head = part(0, 0, -1, -7, -1, 2, 7, 2, 0, 0, 0);
            this.body = part(0, 26, -6, 0, -1.5F, 12, 3, 3, 0, 0, 0);
            this.rightArm = part(24, 0, -2, -2, -1, 2, 12, 2, -5, 2, 0);
            this.leftArm = part(32, 16, 0, -2, -1, 2, 12, 2, 5, 2, 0);
            this.leftArm.mirror = true;
            this.rightLeg = part(8, 0, -1, 0, -1, 2, 11, 2, -1.9F, 12, 0);
            this.leftLeg = part(40, 16, -1, 0, -1, 2, 11, 2, 1.9F, 12, 0);
            this.leftLeg.mirror = true;
            this.rightStick = part(16, 0, -3, 3, -1, 2, 7, 2, 0, 0, 0);
            this.leftStick = part(48, 16, 1, 3, -1, 2, 7, 2, 0, 0, 0);
            this.shoulderStick = part(0, 48, -4, 10, -1, 8, 2, 2, 0, 0, 0);
            this.basePlate = part(0, 32, -6, 11, -6, 12, 1, 12, 0, 12, 0);
        }

        private ModelRenderer part(int u, int v, float x, float y, float z, int w, int h, int d, float px, float py,
            float pz) {
            ModelRenderer r = new ModelRenderer(this, u, v);
            r.addBox(x, y, z, w, h, d);
            r.setRotationPoint(px, py, pz);
            return r;
        }

        void setPose(int pose) {
            RenderArmorStand.pose(this.head, pose, ArmorStandPoses.HEAD);
            RenderArmorStand.pose(this.leftArm, pose, ArmorStandPoses.LEFT_ARM);
            RenderArmorStand.pose(this.rightArm, pose, ArmorStandPoses.RIGHT_ARM);
            RenderArmorStand.pose(this.leftLeg, pose, ArmorStandPoses.LEFT_LEG);
            RenderArmorStand.pose(this.rightLeg, pose, ArmorStandPoses.RIGHT_LEG);
        }

        @Override
        public void render(Entity e, float f0, float f1, float f2, float f3, float f4, float scale) {
            int pose = poseOf(e);
            setPose(pose);
            this.basePlate.render(scale);
            GL11.glPushMatrix();
            rotateBody(pose);
            for (ModelRenderer r : new ModelRenderer[] { this.head, this.body, this.rightArm, this.leftArm,
                this.rightLeg, this.leftLeg, this.rightStick, this.leftStick, this.shoulderStick }) {
                r.render(scale);
            }
            GL11.glPopMatrix();
        }
    }

    /** Armor on the stand: a biped in the stand's pose. */
    private static final class Armor extends ModelBiped {

        Armor(float grow) {
            super(grow);
        }

        @Override
        public void setRotationAngles(float f0, float f1, float f2, float f3, float f4, float scale, Entity e) {
            int pose = poseOf(e);
            for (ModelRenderer r : new ModelRenderer[] { this.bipedBody }) {
                r.rotateAngleX = r.rotateAngleY = r.rotateAngleZ = 0;
            }
            RenderArmorStand.pose(this.bipedHead, pose, ArmorStandPoses.HEAD);
            RenderArmorStand.pose(this.bipedHeadwear, pose, ArmorStandPoses.HEAD);
            RenderArmorStand.pose(this.bipedLeftArm, pose, ArmorStandPoses.LEFT_ARM);
            RenderArmorStand.pose(this.bipedRightArm, pose, ArmorStandPoses.RIGHT_ARM);
            RenderArmorStand.pose(this.bipedLeftLeg, pose, ArmorStandPoses.LEFT_LEG);
            RenderArmorStand.pose(this.bipedRightLeg, pose, ArmorStandPoses.RIGHT_LEG);
        }

        @Override
        public void render(Entity e, float f0, float f1, float f2, float f3, float f4, float scale) {
            GL11.glPushMatrix();
            rotateBody(poseOf(e));
            super.render(e, f0, f1, f2, f3, f4, scale);
            GL11.glPopMatrix();
        }
    }

    private final Model stand;
    private final Armor chest = new Armor(1.0F);
    private final Armor legs = new Armor(0.5F);

    RenderArmorStand() {
        super(new Model(), 0.0F);
        this.stand = (Model) this.mainModel;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity e) {
        return TEXTURE;
    }

    @Override
    protected void rotateCorpse(EntityLivingBase e, float age, float yaw, float partial) {
        GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        // The shake after a hit (Bedrock's wiggle of the base plate, which carries the rest)
        float t = e.worldObj.getTotalWorldTime() - ((EntityArmorStand) e).lastHit + partial;
        if (t < 5.0F) {
            GL11.glRotatef(MathHelper.sin(t / 1.5F * (float) Math.PI) * 3.0F, 0.0F, 1.0F, 0.0F);
        }
    }

    @Override
    protected boolean func_110813_b(EntityLivingBase e) {
        return false;
    }

    /** The armor passes, as RenderBiped's. */
    @Override
    protected int shouldRenderPass(EntityLivingBase e, int pass, float partial) {
        ItemStack stack = e.getEquipmentInSlot(4 - pass);
        if (stack == null || !(stack.getItem() instanceof ItemArmor)) {
            return -1;
        }
        ItemArmor armor = (ItemArmor) stack.getItem();
        bindTexture(RenderBiped.getArmorResource(e, stack, pass, null));
        ModelBiped model = pass == 2 ? this.legs : this.chest;
        model.bipedHead.showModel = pass == 0;
        model.bipedHeadwear.showModel = pass == 0;
        model.bipedBody.showModel = pass == 1 || pass == 2;
        model.bipedRightArm.showModel = pass == 1;
        model.bipedLeftArm.showModel = pass == 1;
        model.bipedRightLeg.showModel = pass == 2 || pass == 3;
        model.bipedLeftLeg.showModel = pass == 2 || pass == 3;
        model = ForgeHooksClient.getArmorModel(e, stack, pass, model);
        setRenderPassModel(model);
        model.onGround = this.mainModel.onGround;
        model.isRiding = this.mainModel.isRiding;
        model.isChild = this.mainModel.isChild;
        int color = armor.getColor(stack);
        if (color != -1) {
            GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            return stack.isItemEnchanted() ? 31 : 16;
        }
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
        return stack.isItemEnchanted() ? 15 : 1;
    }

    @Override
    protected void func_82408_c(EntityLivingBase e, int pass, float partial) {
        ItemStack stack = e.getEquipmentInSlot(4 - pass);
        if (stack != null && stack.getItem() instanceof ItemArmor) {
            bindTexture(RenderBiped.getArmorResource(e, stack, pass, "overlay"));
            GL11.glColor3f(1.0F, 1.0F, 1.0F);
        }
    }

    /** A block or skull on its head (as RenderBiped.renderEquippedItems) and the items in its hands. */
    @Override
    protected void renderEquippedItems(EntityLivingBase e, float partial) {
        int pose = poseOf(e);
        this.stand.setPose(pose);
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
        ItemStack worn = e.getEquipmentInSlot(4);
        if (worn != null && !(worn.getItem() instanceof ItemArmor)) {
            GL11.glPushMatrix();
            rotateBody(pose);
            this.stand.head.postRender(0.0625F);
            Item item = worn.getItem();
            if (item instanceof ItemBlock) {
                if (is3D(worn) || RenderBlocks.renderItemIn3d(Block.getBlockFromItem(item).getRenderType())) {
                    float s = 0.625F;
                    GL11.glTranslatef(0.0F, -0.25F, 0.0F);
                    GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                    GL11.glScalef(s, -s, -s);
                }
                this.renderManager.itemRenderer.renderItem(e, worn, 0);
            } else if (item == Items.skull) {
                float s = 1.0625F;
                GL11.glScalef(s, -s, -s);
                TileEntitySkullRenderer.field_147536_b
                    .func_152674_a(-0.5F, 0.0F, -0.5F, 1, 180.0F, worn.getItemDamage(), null);
            }
            GL11.glPopMatrix();
        }
        renderInHand(e, e.getHeldItem(), pose, false, partial);
        if (e instanceof EntityArmorStand) {
            renderInHand(e, ((EntityArmorStand) e).getOffhand(), pose, true, partial);
        }
    }

    /** spear_in_hand.json's thirdperson_righthand (as RenderModMonster's). */
    private static final float[] SPEAR_THIRD_RIGHT = { 5, 270, -40, 0, 2, 2, 1.7F, 1.7F, 0.85F };

    /** Draws an item in the stand's hand, as Modern Poses draws a player's. */
    private void renderInHand(EntityLivingBase e, ItemStack held, int pose, boolean left, float partial) {
        if (held == null || held.getItem() == null) {
            return;
        }
        Item item = held.getItem();
        GL11.glPushMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        rotateBody(pose);
        (left ? this.stand.leftArm : this.stand.rightArm).postRender(0.0625F);
        com.grihail.modernposes.api.HeldModel model = com.grihail.modernposes.api.ModernHands.heldModel(held);
        boolean mirrored = left && model == null;
        if (mirrored) {
            GL11.glScalef(-1.0F, 1.0F, 1.0F);
            GL11.glFrontFace(GL11.GL_CW);
        }
        if (pose == ArmorStandPoses.RIPOSTE && !left) {
            // Bedrock's riposte_pose turns the right hand's item round (a shield a quarter), at its rightitem
            GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);
            GL11.glRotatef(item instanceof com.futureold.item.ItemShield ? 90.0F : 180.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0625F, -0.4375F, -0.0625F);
        }
        try {
            if (model != null) {
                toHand(left);
                model.render(held, e, left, false, false, partial);
                return;
            }
            if (item instanceof com.futureold.item.ItemTrident) {
                toHand(false);
                TridentRender.inMobHand(held, false);
                return;
            }
            if (item instanceof com.futureold.item.ItemCrossbow) {
                toHand(false);
                CrossbowRender.inMobHand(held, -1.0F);
                return;
            }
            if (item instanceof com.futureold.item.ItemSpear) {
                toHand(false);
                SpearRender.display(SPEAR_THIRD_RIGHT, false);
                SpearRender.sprite(((com.futureold.item.ItemSpear) item).inHandIcon(), held.hasEffect(0));
                return;
            }
            GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);
            if (item instanceof ItemBlock
                && (is3D(held) || RenderBlocks.renderItemIn3d(Block.getBlockFromItem(item).getRenderType()))) {
                float s = 0.5F * 0.75F;
                GL11.glTranslatef(0.0F, 0.1875F, -0.3125F);
                GL11.glRotatef(20.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(-s, -s, s);
            } else if (item == Items.bow) {
                float s = 0.625F;
                GL11.glTranslatef(0.0F, 0.125F, 0.3125F);
                GL11.glRotatef(-20.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(s, -s, s);
                GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            } else if (item.isFull3D()) {
                float s = 0.625F;
                if (item.shouldRotateAroundWhenRendering()) {
                    GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
                    GL11.glTranslatef(0.0F, -0.125F, 0.0F);
                }
                GL11.glTranslatef(0.0F, 0.1875F, 0.0F);
                GL11.glScalef(s, -s, s);
                GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            } else {
                float s = 0.375F;
                GL11.glTranslatef(0.25F, 0.1875F, -0.1875F);
                GL11.glScalef(s, s, s);
                GL11.glRotatef(60.0F, 0.0F, 0.0F, 1.0F);
                GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(20.0F, 0.0F, 0.0F, 1.0F);
            }
            int passes = item.requiresMultipleRenderPasses() ? item.getRenderPasses(held.getItemDamage()) : 1;
            for (int i = 0; i < passes; i++) {
                int c = item.getColorFromItemStack(held, i);
                GL11.glColor4f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F, 1.0F);
                this.renderManager.itemRenderer.renderItem(e, held, i);
            }
        } finally {
            if (mirrored) {
                GL11.glFrontFace(GL11.GL_CCW);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }

    /** ItemInHandLayer: from the hand (after translateToHand) into the item's space, an adult's. */
    private static void toHand(boolean left) {
        GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef((left ? -1.0F : 1.0F) / 16.0F, 2.0F / 16.0F, -10.0F / 16.0F);
    }

    private static boolean is3D(ItemStack stack) {
        IItemRenderer r = MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED);
        return r != null
            && r.shouldUseRenderHelper(IItemRenderer.ItemRenderType.EQUIPPED, stack, IItemRenderer.ItemRendererHelper.BLOCK_3D);
    }

}
