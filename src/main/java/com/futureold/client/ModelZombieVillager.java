package com.futureold.client;

import net.minecraft.client.model.ModelRenderer;

/** Zombie villager model on the humanoid base, with hat and no-hat layers. */
final class ModelZombieVillager extends ModelHumanoid26 {

    private ModelZombieVillager() {
        super(Kind.ZOMBIE, 64, true);
    }

    /** ZombieVillagerModel.createBodyLayer (64 x 64). */
    static ModelHumanoid26 adult(boolean noHat) {
        ModelZombieVillager m = new ModelZombieVillager();
        m.bipedHead = part(m, 0, 0);
        if (!noHat) {
            m.bipedHead.addBox(-4.0F, -10.0F, -4.0F, 8, 10, 8);
            m.bipedHead.setTextureOffset(24, 0)
                .addBox(-1.0F, -3.0F, -6.0F, 2, 4, 2);
            ModelRenderer hat = part(m, 32, 0);
            hat.addBox(-4.0F, -10.0F, -4.0F, 8, 10, 8, 0.5F);
            ModelRenderer rim = part(m, 30, 47);
            rim.addBox(-8.0F, -8.0F, -6.0F, 16, 16, 1);
            rim.rotateAngleX = (float) (-Math.PI / 2.0D);
            hat.addChild(rim);
            m.bipedHead.addChild(hat);
        }
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedBody = part(m, 16, 20);
        m.bipedBody.addBox(-4.0F, 0.0F, -3.0F, 8, 12, 6);
        m.bipedBody.setTextureOffset(0, 38)
            .addBox(-4.0F, 0.0F, -3.0F, 8, 20, 6, 0.05F);
        m.bipedRightArm = part(m, 44, 22);
        m.bipedRightArm.addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4);
        m.bipedRightArm.setRotationPoint(-5.0F, 2.0F, 0.0F);
        m.bipedLeftArm = part(m, 44, 22);
        m.bipedLeftArm.mirror = true;
        m.bipedLeftArm.addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4);
        m.bipedLeftArm.setRotationPoint(5.0F, 2.0F, 0.0F);
        m.bipedRightLeg = part(m, 0, 22);
        m.bipedRightLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4);
        m.bipedRightLeg.setRotationPoint(-2.0F, 12.0F, 0.0F);
        m.bipedLeftLeg = part(m, 0, 22);
        m.bipedLeftLeg.mirror = true;
        m.bipedLeftLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4);
        m.bipedLeftLeg.setRotationPoint(2.0F, 12.0F, 0.0F);
        m.rememberPose();
        return m;
    }

    /** BabyZombieVillagerModel.createBodyLayer (64 x 64). */
    static ModelHumanoid26 baby(boolean noHat) {
        ModelZombieVillager m = new ModelZombieVillager();
        m.bipedBody = part(m, 0, 15);
        m.bipedBody.addBox(-2.0F, -2.75F, -1.5F, 4, 5, 3);
        m.bipedBody.setTextureOffset(16, 22)
            .addBox(-2.0F, -2.75F, -1.5F, 4, 6, 3, 0.1F);
        m.bipedBody.setRotationPoint(0.0F, 18.75F, 0.0F);
        m.bipedHead = part(m, 0, 0);
        m.bipedHead.setRotationPoint(0.0F, 16.0F, 0.0F);
        if (!noHat) {
            m.bipedHead.addBox(-4.0F, -8.0F, -3.5F, 8, 8, 7);
            ModelRenderer hat = part(m, 0, 31);
            hat.addBox(-4.0F, -4.0F, -3.5F, 8, 8, 7, 0.3F);
            hat.setRotationPoint(0.0F, -4.0F, 0.0F);
            m.bipedHead.addChild(hat);
            ModelRenderer rim = part(m, 0, 46);
            rim.addBox(-7.0F, -0.5F, -6.0F, 14, 1, 12);
            rim.setRotationPoint(0.0F, -4.5F, 0.0F);
            m.bipedHead.addChild(rim);
            ModelRenderer nose = part(m, 23, 0);
            nose.addBox(-1.0F, -1.0F, -0.5F, 2, 2, 1);
            nose.setRotationPoint(0.0F, -1.0F, -4.0F);
            m.bipedHead.addChild(nose);
        }
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedHeadwear.setRotationPoint(0.0F, 16.0F, 0.0F);
        m.bipedRightArm = part(m, 24, 15);
        m.bipedRightArm.addBox(-1.0F, -0.5F, -1.0F, 2, 5, 2);
        m.bipedRightArm.setRotationPoint(-3.0F, 15.5F, 0.0F);
        m.bipedLeftArm = part(m, 16, 15);
        m.bipedLeftArm.addBox(-1.0F, -0.5F, -1.0F, 2, 5, 2);
        m.bipedLeftArm.setRotationPoint(3.0F, 15.5F, 0.0F);
        m.bipedRightLeg = part(m, 8, 23);
        m.bipedRightLeg.addBox(-1.0F, -0.5F, -1.0F, 2, 3, 2);
        m.bipedRightLeg.setRotationPoint(-1.0F, 21.5F, 0.0F);
        m.bipedLeftLeg = part(m, 0, 23);
        m.bipedLeftLeg.addBox(-1.0F, -0.5F, -1.0F, 2, 3, 2);
        m.bipedLeftLeg.setRotationPoint(1.0F, 21.5F, 0.0F);
        m.rememberPose();
        return m;
    }

    /** createBaseArmorMesh (64 x 32): HumanoidModel's armor with the head's box two higher, body and legs 0.1 more. */
    static ModelHumanoid26 armor(float g) {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.ZOMBIE, g, 32);
        m.bipedHead = part(m, 0, 0);
        m.bipedHead.addBox(-4.0F, -10.0F, -4.0F, 8, 8, 8, g);
        m.bipedBody = part(m, 16, 16);
        m.bipedBody.addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4, g + 0.1F);
        m.bipedRightLeg = part(m, 0, 16);
        m.bipedRightLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, g + 0.1F);
        m.bipedRightLeg.setRotationPoint(-2.0F, 12.0F, 0.0F);
        m.bipedLeftLeg = part(m, 0, 16);
        m.bipedLeftLeg.mirror = true;
        m.bipedLeftLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, g + 0.1F);
        m.bipedLeftLeg.setRotationPoint(2.0F, 12.0F, 0.0F);
        m.rememberPose();
        return m;
    }
}
