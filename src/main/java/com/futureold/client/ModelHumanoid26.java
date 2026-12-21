package com.futureold.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.futureold.entity.EntityModMonster;
import com.futureold.entity.EntityModSkeleton;
import com.futureold.entity.EntityModZombie;
import com.futureold.item.ItemSpear;

/** 26.3 humanoid model for the mod's zombies, skeletons and piglins on top of ModelBiped. */
public class ModelHumanoid26 extends ModelBiped {

    public enum Kind {
        ZOMBIE, SKELETON, PIGLIN
    }

    private static final float PI = (float) Math.PI;

    protected final Kind kind;
    /** Parts rendered besides ModelBiped's (the baby armor's waist). */
    protected final List<ModelRenderer> extra = new ArrayList<>();
    private ModelRenderer[] parts;
    private float[][] base;

    // the render state (set by the renderer for each draw)
    public boolean aggressive;
    public boolean baby;
    public boolean mainHandEmpty = true;
    public boolean holdingBow;
    public ItemStack spear;
    public boolean usingItem;
    public float useTicks;
    public float sinceKineticHit = 1000.0F;
    public boolean passenger;
    /** DrownedRenderer.getArmPose: an aggressive drowned's trident raised (THROW_TRIDENT). */
    public boolean throwTrident;
    /** A drowned's swimAmount (DrownedModel.setupSwimAnimation). */
    public float swimAmount;
    public boolean sheared;
    /** The bogged's mushrooms on the head (BoggedModel), hidden when it is sheared. */
    protected ModelRenderer mushrooms;
    /** A piglin's ears (none on its armor) and their angle at rest (adult 30, baby 5 degrees). */
    protected ModelRenderer rightEar;
    protected ModelRenderer leftEar;
    protected float earAngleDeg = 30.0F;
    /** A piglin's arm pose and its crossbow's charge time (PiglinRenderState). */
    public com.futureold.entity.EntityModPiglin.PiglinArmPose piglinPose = com.futureold.entity.EntityModPiglin.PiglinArmPose.DEFAULT;
    public float maxCrossbowChargeDuration = 25.0F;

    /** HumanoidModel.createMesh with a deformation (64 wide, the texture's height): the body and adult armor. */
    public ModelHumanoid26(Kind kind, float inflate, int textureHeight) {
        super(inflate, 0.0F, 64, textureHeight);
        this.kind = kind;
        rememberPose();
    }

    /** For the other layers: no parts yet (the maker builds them, then rememberPose). */
    protected ModelHumanoid26(Kind kind, int textureHeight, boolean empty) {
        super(0.0F, 0.0F, 64, textureHeight);
        this.kind = kind;
    }

    /** The layer's pose, which each draw starts from (resetPose). */
    protected final void rememberPose() {
        this.parts = new ModelRenderer[] { this.bipedHead, this.bipedHeadwear, this.bipedBody, this.bipedRightArm,
            this.bipedLeftArm, this.bipedRightLeg, this.bipedLeftLeg };
        this.base = new float[this.parts.length][];
        for (int i = 0; i < this.parts.length; i++) {
            ModelRenderer p = this.parts[i];
            this.base[i] = new float[] { p.rotationPointX, p.rotationPointY, p.rotationPointZ, p.rotateAngleX,
                p.rotateAngleY, p.rotateAngleZ };
        }
    }

    private void resetPose() {
        for (int i = 0; i < this.parts.length; i++) {
            ModelRenderer p = this.parts[i];
            float[] b = this.base[i];
            p.rotationPointX = b[0];
            p.rotationPointY = b[1];
            p.rotationPointZ = b[2];
            p.rotateAngleX = b[3];
            p.rotateAngleY = b[4];
            p.rotateAngleZ = b[5];
        }
    }

    protected static ModelRenderer part(ModelBiped model, int u, int v) {
        ModelRenderer r = new ModelRenderer(model, u, v);
        r.setTextureSize(model.textureWidth, model.textureHeight);
        return r;
    }

    /** The state of a monster for this draw (all its models). */
    public void setState(EntityModMonster e, float partial) {
        ItemStack held = e.getHeldItem();
        this.aggressive = e.isAggressive();
        this.baby = e instanceof EntityModZombie && ((EntityModZombie) e).isBaby();
        this.mainHandEmpty = held == null;
        this.holdingBow = held != null && held.getItem() == net.minecraft.init.Items.bow;
        this.spear = held != null && held.getItem() instanceof ItemSpear ? held : null;
        this.usingItem = e.isUsingItem();
        this.useTicks = this.usingItem ? e.clientUseTicks + partial : 0.0F;
        this.sinceKineticHit = e.ticksSinceKineticHit + partial;
        this.passenger = e.ridingEntity != null;
        this.throwTrident = e instanceof com.futureold.entity.EntityDrowned && this.aggressive
            && held != null
            && held.getItem() instanceof com.futureold.item.ItemTrident;
        this.swimAmount = e instanceof com.futureold.entity.EntityDrowned
            ? ((com.futureold.entity.EntityDrowned) e).getSwimAmount(partial)
            : 0.0F;
        this.sheared = e instanceof com.futureold.entity.EntityBogged && ((com.futureold.entity.EntityBogged) e).isSheared();
        if (e instanceof com.futureold.entity.EntityModPiglin) {
            com.futureold.entity.EntityModPiglin p = (com.futureold.entity.EntityModPiglin) e;
            this.baby = p.isBaby();
            this.piglinPose = p.getArmPose();
            ItemStack use = held != null && held.getItem() instanceof com.futureold.item.ItemCrossbow ? held : null;
            this.maxCrossbowChargeDuration = use != null ? com.futureold.item.Crossbows.chargeDuration(use) : 25.0F;
        }
        this.isChild = false;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(Entity e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale) {
        setRotationAngles(limbSwing, limbAmount, age, headYaw, headPitch, scale, e);
        this.bipedHead.render(scale);
        this.bipedBody.render(scale);
        this.bipedRightArm.render(scale);
        this.bipedLeftArm.render(scale);
        this.bipedRightLeg.render(scale);
        this.bipedLeftLeg.render(scale);
        this.bipedHeadwear.render(scale);
        for (ModelRenderer r : this.extra) {
            r.render(scale);
        }
    }

    // ------------------------------------------------------------------ HumanoidModel.setupAnim

    @Override
    public void setRotationAngles(float pos, float speed, float age, float headYaw, float headPitch, float scale,
        Entity entity) {
        resetPose();
        ModelRenderer head = this.bipedHead, rightArm = this.bipedRightArm, leftArm = this.bipedLeftArm,
            rightLeg = this.bipedRightLeg, leftLeg = this.bipedLeftLeg;
        head.rotateAngleX = headPitch * PI / 180.0F;
        head.rotateAngleY = headYaw * PI / 180.0F;
        rightArm.rotateAngleX = MathHelper.cos(pos * 0.6662F + PI) * 2.0F * speed * 0.5F;
        leftArm.rotateAngleX = MathHelper.cos(pos * 0.6662F) * 2.0F * speed * 0.5F;
        rightLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F) * 1.4F * speed;
        leftLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F + PI) * 1.4F * speed;
        rightLeg.rotateAngleY = 0.005F;
        leftLeg.rotateAngleY = -0.005F;
        rightLeg.rotateAngleZ = 0.005F;
        leftLeg.rotateAngleZ = -0.005F;
        if (this.passenger || this.isRiding) {
            rightArm.rotateAngleX += -PI / 5.0F;
            leftArm.rotateAngleX += -PI / 5.0F;
            rightLeg.rotateAngleX = -1.4137167F;
            rightLeg.rotateAngleY = PI / 10.0F;
            rightLeg.rotateAngleZ = 0.07853982F;
            leftLeg.rotateAngleX = -1.4137167F;
            leftLeg.rotateAngleY = -PI / 10.0F;
            leftLeg.rotateAngleZ = -0.07853982F;
        }
        // The arm using its item takes the lead, else the off hand's pose
        if (this.usingItem) {
            poseRightArm();
            if (!rightPoseAffectsOffhand()) {
                leftArm.rotateAngleY = 0.0F;
            }
        } else {
            leftArm.rotateAngleY = 0.0F;
            poseRightArm();
        }
        setupAttackAnimation(age);
        bob(rightArm, age, 1.0F);
        bob(leftArm, age, -1.0F);
        if (this.kind == Kind.SKELETON) {
            skeletonAnim(age);
        }
        if (this.swimAmount > 0.0F) {
            drownedSwim(age, this.swimAmount);
        }
        if (this.mushrooms != null) {
            this.mushrooms.showModel = !this.sheared;
        }
        if (this.kind == Kind.PIGLIN) {
            piglinAnim(pos, speed, age);
        }
        copy(head, this.bipedHeadwear);
    }

    /** Piglin ears and arm poses. */
    private void piglinAnim(float pos, float speed, float age) {
        if (this.rightEar != null) {
            float defaultAngle = this.earAngleDeg * PI / 180.0F;
            float frequency = age * 0.1F + pos * 0.5F;
            float amplitude = 0.08F + speed * 0.4F;
            this.leftEar.rotateAngleZ = -defaultAngle - MathHelper.cos(frequency * 1.2F) * amplitude;
            this.rightEar.rotateAngleZ = defaultAngle + MathHelper.cos(frequency) * amplitude;
        }
        ModelRenderer head = this.bipedHead, rightArm = this.bipedRightArm, leftArm = this.bipedLeftArm;
        switch (this.piglinPose) {
            case DANCING: {
                float dancePos = age / 60.0F;
                if (this.rightEar != null) {
                    this.rightEar.rotateAngleZ = PI / 6.0F + PI / 180.0F * MathHelper.sin(dancePos * 30.0F) * 10.0F;
                    this.leftEar.rotateAngleZ = -PI / 6.0F - PI / 180.0F * MathHelper.cos(dancePos * 30.0F) * 10.0F;
                }
                head.rotationPointX += MathHelper.sin(dancePos * 10.0F);
                head.rotationPointY += MathHelper.sin(dancePos * 40.0F) + 0.4F;
                rightArm.rotateAngleZ = PI / 180.0F * (70.0F + MathHelper.cos(dancePos * 40.0F) * 10.0F);
                leftArm.rotateAngleZ = rightArm.rotateAngleZ * -1.0F;
                rightArm.rotationPointY += MathHelper.sin(dancePos * 40.0F) * 0.5F - 0.5F;
                leftArm.rotationPointY += MathHelper.sin(dancePos * 40.0F) * 0.5F + 0.5F;
                this.bipedBody.rotationPointY += MathHelper.sin(dancePos * 40.0F) * 0.35F;
                break;
            }
            case ATTACKING_WITH_MELEE_WEAPON:
                if (this.onGround == 0.0F) {
                    // holdWeaponHigh
                    rightArm.rotateAngleX = -1.8F;
                }
                break;
            case CROSSBOW_HOLD:
                // AnimationUtils.animateCrossbowHold
                rightArm.rotateAngleY = -0.3F + head.rotateAngleY;
                leftArm.rotateAngleY = 0.6F + head.rotateAngleY;
                rightArm.rotateAngleX = -PI / 2.0F + head.rotateAngleX + 0.1F;
                leftArm.rotateAngleX = -1.5F + head.rotateAngleX;
                break;
            case CROSSBOW_CHARGE: {
                // AnimationUtils.animateCrossbowCharge
                rightArm.rotateAngleY = -0.8F;
                rightArm.rotateAngleX = -0.97079635F;
                leftArm.rotateAngleX = rightArm.rotateAngleX;
                float useTicks = clamp(this.useTicks, 0.0F, this.maxCrossbowChargeDuration);
                float lerpAlpha = useTicks / this.maxCrossbowChargeDuration;
                leftArm.rotateAngleY = 0.4F + lerpAlpha * (0.85F - 0.4F);
                leftArm.rotateAngleX = leftArm.rotateAngleX + lerpAlpha * (-PI / 2.0F - leftArm.rotateAngleX);
                break;
            }
            case ADMIRING_ITEM:
                head.rotateAngleX = 0.5F;
                head.rotateAngleY = 0.0F;
                leftArm.rotateAngleY = 0.5F;
                leftArm.rotateAngleX = -0.9F;
                break;
            default:
                break;
        }
    }

    /** AnimationUtils.swingWeaponDown (the right arm the main one), with bobArms. */
    private void swingWeaponDown(float attackTime, float age) {
        ModelRenderer rightArm = this.bipedRightArm, leftArm = this.bipedLeftArm;
        float attack2 = MathHelper.sin(attackTime * PI);
        float attack = MathHelper.sin((1.0F - (1.0F - attackTime) * (1.0F - attackTime)) * PI);
        rightArm.rotateAngleZ = 0.0F;
        leftArm.rotateAngleZ = 0.0F;
        rightArm.rotateAngleY = PI / 20.0F;
        leftArm.rotateAngleY = -PI / 20.0F;
        rightArm.rotateAngleX = -1.8849558F + MathHelper.cos(age * 0.09F) * 0.15F;
        leftArm.rotateAngleX = -0.0F + MathHelper.cos(age * 0.19F) * 0.5F;
        rightArm.rotateAngleX += attack2 * 2.2F - attack * 0.4F;
        leftArm.rotateAngleX += attack2 * 1.2F - attack * 0.4F;
        bob(rightArm, age, 1.0F);
        bob(leftArm, age, -1.0F);
    }

    /** DrownedModel.setupSwimAnimation: the arms up over the head, waving, the legs kicking, the head straight. */
    private void drownedSwim(float age, float swimAmount) {
        ModelRenderer r = this.bipedRightArm, l = this.bipedLeftArm;
        r.rotateAngleX = rotLerpRad(swimAmount, r.rotateAngleX, -PI * 4.0F / 5.0F)
            + swimAmount * 0.35F * MathHelper.sin(0.1F * age);
        l.rotateAngleX = rotLerpRad(swimAmount, l.rotateAngleX, -PI * 4.0F / 5.0F)
            - swimAmount * 0.35F * MathHelper.sin(0.1F * age);
        r.rotateAngleZ = rotLerpRad(swimAmount, r.rotateAngleZ, -0.15F);
        l.rotateAngleZ = rotLerpRad(swimAmount, l.rotateAngleZ, 0.15F);
        this.bipedLeftLeg.rotateAngleX -= swimAmount * 0.55F * MathHelper.sin(0.1F * age);
        this.bipedRightLeg.rotateAngleX += swimAmount * 0.55F * MathHelper.sin(0.1F * age);
        this.bipedHead.rotateAngleX = 0.0F;
    }

    /** Mth.rotLerpRad. */
    private static float rotLerpRad(float a, float from, float to) {
        float diff = to - from;
        while (diff < -PI) {
            diff += 2.0F * PI;
        }
        while (diff >= PI) {
            diff -= 2.0F * PI;
        }
        return from + a * diff;
    }

    private enum Pose {
        EMPTY, BOW_AND_ARROW, SPEAR, THROW_TRIDENT
    }

    /** The main arm's pose: HumanoidMobRenderer's spear (or a stab), the skeleton's drawn bow, else empty. */
    private Pose rightPose() {
        if (this.spear != null) {
            return Pose.SPEAR;
        }
        if (this.throwTrident) {
            return Pose.THROW_TRIDENT;
        }
        if (this.kind == Kind.SKELETON && this.aggressive && this.holdingBow) {
            return Pose.BOW_AND_ARROW;
        }
        return Pose.EMPTY;
    }

    private boolean rightPoseAffectsOffhand() {
        return rightPose() == Pose.BOW_AND_ARROW;
    }

    private void poseRightArm() {
        ModelRenderer head = this.bipedHead, rightArm = this.bipedRightArm, leftArm = this.bipedLeftArm;
        switch (rightPose()) {
            case EMPTY:
                rightArm.rotateAngleY = 0.0F;
                break;
            case BOW_AND_ARROW:
                rightArm.rotateAngleY = -0.1F + head.rotateAngleY;
                leftArm.rotateAngleY = 0.1F + head.rotateAngleY + 0.4F;
                rightArm.rotateAngleX = -PI / 2.0F + head.rotateAngleX;
                leftArm.rotateAngleX = -PI / 2.0F + head.rotateAngleX;
                break;
            case SPEAR:
                spearHandUse(rightArm, head);
                break;
            case THROW_TRIDENT:
                rightArm.rotateAngleX = rightArm.rotateAngleX * 0.5F - PI;
                rightArm.rotateAngleY = 0.0F;
                break;
        }
    }

    /** setupAttackAnimation: the body turned with the swing, the arm a whack or (a spear's) stab; then the kind's. */
    private void setupAttackAnimation(float age) {
        float swing = this.onGround;
        if (swing > 0.0F && this.kind == Kind.PIGLIN
            && this.piglinPose == com.futureold.entity.EntityModPiglin.PiglinArmPose.ATTACKING_WITH_MELEE_WEAPON) {
            // PiglinModel.setupAttackAnimation
            swingWeaponDown(swing, age);
            return;
        }
        if (swing > 0.0F) {
            ModelRenderer body = this.bipedBody, rightArm = this.bipedRightArm, leftArm = this.bipedLeftArm;
            float ageScale = this.baby ? 0.5F : 1.0F;
            body.rotateAngleY = MathHelper.sin(MathHelper.sqrt_float(swing) * PI * 2.0F) * 0.2F;
            rightArm.rotationPointZ = MathHelper.sin(body.rotateAngleY) * 5.0F * ageScale;
            rightArm.rotationPointX = -MathHelper.cos(body.rotateAngleY) * 5.0F * ageScale;
            leftArm.rotationPointZ = -MathHelper.sin(body.rotateAngleY) * 5.0F * ageScale;
            leftArm.rotationPointX = MathHelper.cos(body.rotateAngleY) * 5.0F * ageScale;
            rightArm.rotateAngleY += body.rotateAngleY;
            leftArm.rotateAngleY += body.rotateAngleY;
            leftArm.rotateAngleX += body.rotateAngleY;
            if (this.spear != null) {
                // SpearAnimations.thirdPersonAttackHand
                rightArm.rotateAngleY -= body.rotateAngleY;
                leftArm.rotateAngleY -= body.rotateAngleY;
                leftArm.rotateAngleX -= body.rotateAngleY;
                float prepare = inOutSine(progress(swing, 0.0F, 0.05F));
                float attack = inQuad(progress(swing, 0.05F, 0.2F));
                float retract = inOutExpo(progress(swing, 0.4F, 1.0F));
                rightArm.rotateAngleX += (90.0F * prepare - 120.0F * attack + 30.0F * retract) * PI / 180.0F;
            } else {
                float aa = MathHelper.sin(outQuart(swing) * PI);
                float bb = MathHelper.sin(swing * PI) * -(this.bipedHead.rotateAngleX - 0.7F) * 0.75F;
                rightArm.rotateAngleX -= aa * 1.2F + bb;
                rightArm.rotateAngleY += body.rotateAngleY * 2.0F;
                rightArm.rotateAngleZ += MathHelper.sin(swing * PI) * -0.4F;
            }
        }
        if (this.kind == Kind.ZOMBIE) {
            animateZombieArms();
        }
    }

    /** Zombie arms raised, higher when aggressive. */
    private void animateZombieArms() {
        if (this.spear != null) {
            return;
        }
        boolean raiseArms = !this.baby || this.mainHandEmpty;
        float armDrop = raiseArms ? -PI / (this.aggressive ? 1.5F : 2.25F) : 0.0F;
        float attackY = (raiseArms ? 1.0F : -1.0F) * MathHelper.sin(this.onGround * PI);
        float attackX = MathHelper.sin((1.0F - (1.0F - this.onGround) * (1.0F - this.onGround)) * PI);
        float xRot = armDrop + attackY * 1.2F - attackX * 0.4F;
        float yRot = 0.1F - attackY * 0.6F;
        if (!this.throwTrident) {
            this.bipedRightArm.rotateAngleX = xRot;
            this.bipedRightArm.rotateAngleY = raiseArms ? -yRot : yRot;
            this.bipedRightArm.rotateAngleZ = 0.0F;
        }
        this.bipedLeftArm.rotateAngleX = xRot;
        this.bipedLeftArm.rotateAngleY = raiseArms ? yRot : -yRot;
        this.bipedLeftArm.rotateAngleZ = 0.0F;
    }

    /** SkeletonModel.setupAnim: fighting without a bow, both arms swing forward. */
    private void skeletonAnim(float age) {
        if (this.aggressive && !this.holdingBow) {
            float swing2 = MathHelper.sin(this.onGround * PI);
            float swing = MathHelper.sin((1.0F - (1.0F - this.onGround) * (1.0F - this.onGround)) * PI);
            ModelRenderer r = this.bipedRightArm, l = this.bipedLeftArm;
            r.rotateAngleZ = 0.0F;
            l.rotateAngleZ = 0.0F;
            r.rotateAngleY = -(0.1F - swing2 * 0.6F);
            l.rotateAngleY = 0.1F - swing2 * 0.6F;
            r.rotateAngleX = -PI / 2.0F;
            l.rotateAngleX = -PI / 2.0F;
            r.rotateAngleX -= swing2 * 1.2F - swing * 0.4F;
            l.rotateAngleX -= swing2 * 1.2F - swing * 0.4F;
            bob(r, age, 1.0F);
            bob(l, age, -1.0F);
        }
    }

    /** AnimationUtils.bobModelPart. */
    private static void bob(ModelRenderer part, float age, float scale) {
        part.rotateAngleZ += scale * (MathHelper.cos(age * 0.09F) * 0.05F + 0.05F);
        part.rotateAngleX += scale * (MathHelper.sin(age * 0.067F) * 0.05F);
    }

    private static void copy(ModelRenderer from, ModelRenderer to) {
        to.rotateAngleX = from.rotateAngleX;
        to.rotateAngleY = from.rotateAngleY;
        to.rotateAngleZ = from.rotateAngleZ;
        to.rotationPointX = from.rotationPointX;
        to.rotationPointY = from.rotationPointY;
        to.rotationPointZ = from.rotationPointZ;
    }

    // ------------------------------------------------------------------ spears (SpearAnimations)

    /** SpearAnimations.thirdPersonHandUse (the right arm). */
    private void spearHandUse(ModelRenderer arm, ModelRenderer head) {
        arm.rotateAngleY = -0.1F + head.rotateAngleY;
        arm.rotateAngleX = -PI / 2.0F + head.rotateAngleX + 0.8F;
        arm.rotateAngleY = PI / 180.0F * clamp(180.0F / PI * arm.rotateAngleY, -60.0F, 60.0F);
        arm.rotateAngleX = PI / 180.0F * clamp(180.0F / PI * arm.rotateAngleX, -120.0F, 30.0F);
        if (this.useTicks > 0.0F && this.usingItem) {
            UseParams p = new UseParams((ItemSpear) this.spear.getItem(), this.spear, this.useTicks);
            arm.rotateAngleY += -p.swayScaleFast * PI / 180.0F * p.swayIntensity * 1.0F;
            arm.rotateAngleZ += -p.swayScaleSlow * PI / 180.0F * p.swayIntensity * 0.5F;
            arm.rotateAngleX += PI / 180.0F
                * (-40.0F * p.raiseProgressStart + 30.0F * p.raiseProgressMiddle - 20.0F * p.raiseProgressEnd
                    + 20.0F * p.lowerProgress + 10.0F * p.raiseBackProgress + 0.6F * p.swayScaleSlow * p.swayIntensity);
        }
    }

    /** SpearAnimations.UseParams.fromKineticWeapon. */
    public static final class UseParams {

        public final float raiseProgress, raiseProgressStart, raiseProgressMiddle, raiseProgressEnd, swayProgress,
            lowerProgress, raiseBackProgress, swayIntensity, swayScaleSlow, swayScaleFast;

        public UseParams(ItemSpear spear, ItemStack stack, float time) {
            int finishRaisingTick = spear.delayTicks(stack);
            int finishSwayingTick = spear.dismountTicks(stack) + finishRaisingTick;
            int startSwayingTick = finishSwayingTick - 20;
            int finishLoweringTick = spear.knockbackTicks(stack) + finishRaisingTick;
            int startLoweringTick = finishLoweringTick - 40;
            int finishRaisingBackTick = spear.damageTicks(stack) + finishRaisingTick;
            this.raiseProgress = progress(time, 0.0F, finishRaisingTick);
            this.raiseProgressStart = progress(this.raiseProgress, 0.0F, 0.5F);
            this.raiseProgressMiddle = progress(this.raiseProgress, 0.5F, 0.8F);
            this.raiseProgressEnd = progress(this.raiseProgress, 0.8F, 1.0F);
            this.swayProgress = progress(time, startSwayingTick, finishSwayingTick);
            this.lowerProgress = outCubic(inOutElastic(progress(time - 20.0F, startLoweringTick, finishLoweringTick)));
            this.raiseBackProgress = progress(time, finishRaisingBackTick - 5, finishRaisingBackTick);
            this.swayIntensity = 2.0F * outCirc(this.swayProgress) - 2.0F * inCirc(this.raiseBackProgress);
            this.swayScaleSlow = MathHelper.sin(time * 19.0F * PI / 180.0F) * this.swayIntensity;
            this.swayScaleFast = MathHelper.sin(time * 30.0F * PI / 180.0F) * this.swayIntensity;
        }
    }

    // ------------------------------------------------------------------ 26.3's Ease and Mth

    static float clamp(float v, float min, float max) {
        return v < min ? min : v > max ? max : v;
    }

    /** SpearAnimations.progress: Mth.inverseLerp, clamped. */
    static float progress(float time, float start, float end) {
        return clamp((time - start) / (end - start), 0.0F, 1.0F);
    }

    static float inQuad(float x) {
        return x * x;
    }

    static float inOutSine(float x) {
        return -(MathHelper.cos(PI * x) - 1.0F) / 2.0F;
    }

    static float outBack(float x) {
        float t = x - 1.0F;
        return 1.0F + 2.70158F * t * t * t + 1.70158F * t * t;
    }

    static float outQuart(float x) {
        float t = (1.0F - x) * (1.0F - x);
        return 1.0F - t * t;
    }

    static float outCubic(float x) {
        float t = 1.0F - x;
        return 1.0F - t * t * t;
    }

    static float inOutExpo(float x) {
        if (x < 0.5F) {
            return x == 0.0F ? 0.0F : (float) (Math.pow(2.0D, 20.0D * x - 10.0D) / 2.0D);
        }
        return x == 1.0F ? 1.0F : (float) ((2.0D - Math.pow(2.0D, -20.0D * x + 10.0D)) / 2.0D);
    }

    static float outCirc(float x) {
        return (float) Math.sqrt(1.0F - (x - 1.0F) * (x - 1.0F));
    }

    static float inCirc(float x) {
        return (float) -Math.sqrt(1.0F - x * x) + 1.0F;
    }

    static float inOutElastic(float x) {
        if (x == 0.0F) {
            return 0.0F;
        }
        if (x == 1.0F) {
            return 1.0F;
        }
        double sin = Math.sin((20.0D * x - 11.125D) * (float) Math.PI * 4.0F / 9.0F);
        return x < 0.5F ? (float) (-(Math.pow(2.0D, 20.0D * x - 10.0D) * sin) / 2.0D)
            : (float) (Math.pow(2.0D, -20.0D * x + 10.0D) * sin / 2.0D + 1.0D);
    }

    // ------------------------------------------------------------------ the layers

    /** SkeletonModel.createSingleModelDualBodyLayer (the parched): thin limbs inside a second, wider layer. */
    public static ModelHumanoid26 parched() {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.SKELETON, 64, true);
        m.bipedBody = part(m, 16, 16);
        m.bipedBody.addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4);
        m.bipedBody.setTextureOffset(28, 0)
            .addBox(-4.0F, 10.0F, -2.0F, 8, 1, 4);
        m.bipedBody.setTextureOffset(16, 48)
            .addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4, 0.025F);
        m.bipedHead = part(m, 0, 0);
        m.bipedHead.addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8);
        m.bipedHead.setTextureOffset(0, 32)
            .addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8, 0.2F);
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedRightArm = part(m, 40, 16);
        m.bipedRightArm.addBox(-1.0F, -2.0F, -1.0F, 2, 12, 2);
        m.bipedRightArm.setTextureOffset(42, 33)
            .addBox(-1.55F, -2.025F, -1.5F, 3, 12, 3);
        m.bipedRightArm.setRotationPoint(-5.5F, 2.0F, 0.0F);
        m.bipedLeftArm = part(m, 56, 16);
        m.bipedLeftArm.addBox(-1.0F, -2.0F, -1.0F, 2, 12, 2);
        m.bipedLeftArm.setTextureOffset(40, 48)
            .addBox(-1.45F, -2.025F, -1.5F, 3, 12, 3);
        m.bipedLeftArm.setRotationPoint(5.5F, 2.0F, 0.0F);
        m.bipedRightLeg = part(m, 0, 16);
        m.bipedRightLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2);
        m.bipedRightLeg.setTextureOffset(0, 49)
            .addBox(-1.5F, 0.0F, -1.5F, 3, 12, 3);
        m.bipedRightLeg.setRotationPoint(-2.0F, 12.0F, 0.0F);
        m.bipedLeftLeg = part(m, 0, 16);
        m.bipedLeftLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2);
        m.bipedLeftLeg.setTextureOffset(4, 49)
            .addBox(-1.5F, 0.0F, -1.5F, 3, 12, 3);
        m.bipedLeftLeg.setRotationPoint(2.0F, 12.0F, 0.0F);
        m.rememberPose();
        return m;
    }

    /** Skeleton model: humanoid head and body with thin limbs. */
    public static ModelHumanoid26 skeleton() {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.SKELETON, 32, true);
        ModelBiped humanoid = new ModelBiped(0.0F, 0.0F, 64, 32);
        m.bipedHead = humanoid.bipedHead;
        m.bipedHeadwear = humanoid.bipedHeadwear;
        m.bipedBody = humanoid.bipedBody;
        m.bipedRightArm = part(m, 40, 16);
        m.bipedRightArm.addBox(-1.0F, -2.0F, -1.0F, 2, 12, 2);
        m.bipedRightArm.setRotationPoint(-5.0F, 2.0F, 0.0F);
        m.bipedLeftArm = part(m, 40, 16);
        m.bipedLeftArm.mirror = true;
        m.bipedLeftArm.addBox(-1.0F, -2.0F, -1.0F, 2, 12, 2);
        m.bipedLeftArm.setRotationPoint(5.0F, 2.0F, 0.0F);
        m.bipedRightLeg = part(m, 0, 16);
        m.bipedRightLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2);
        m.bipedRightLeg.setRotationPoint(-2.0F, 12.0F, 0.0F);
        m.bipedLeftLeg = part(m, 0, 16);
        m.bipedLeftLeg.mirror = true;
        m.bipedLeftLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2);
        m.bipedLeftLeg.setRotationPoint(2.0F, 12.0F, 0.0F);
        m.rememberPose();
        return m;
    }

    /** BoggedModel.createBodyLayer: the skeleton's, with six mushroom planes on the head (shown unless sheared). */
    public static ModelHumanoid26 bogged() {
        ModelHumanoid26 m = skeleton();
        m.mushrooms = part(m, 0, 0);
        m.bipedHead.addChild(m.mushrooms);
        mushroom(m, 50, 16, -3.0F, 3.0F, -8.0F, 3.0F, 0.0F, PI / 4.0F, 0.0F);
        mushroom(m, 50, 16, -3.0F, 3.0F, -8.0F, 3.0F, 0.0F, PI * 3.0F / 4.0F, 0.0F);
        mushroom(m, 50, 22, -3.0F, -3.0F, -8.0F, -3.0F, 0.0F, PI / 4.0F, 0.0F);
        mushroom(m, 50, 22, -3.0F, -3.0F, -8.0F, -3.0F, 0.0F, PI * 3.0F / 4.0F, 0.0F);
        mushroom(m, 50, 28, -4.0F, -2.0F, -1.0F, 4.0F, -PI / 2.0F, 0.0F, PI / 4.0F);
        mushroom(m, 50, 28, -4.0F, -2.0F, -1.0F, 4.0F, -PI / 2.0F, 0.0F, PI * 3.0F / 4.0F);
        return m;
    }

    /** A mushroom plane of 6 x 4 (from y {@code top}) at its place and turn. */
    private static void mushroom(ModelHumanoid26 m, int u, int v, float top, float x, float y, float z, float xRot,
        float yRot, float zRot) {
        ModelRenderer r = part(m, u, v);
        r.addBox(-3.0F, top, 0.0F, 6, 4, 0);
        r.setRotationPoint(x, y, z);
        r.rotateAngleX = xRot;
        r.rotateAngleY = yRot;
        r.rotateAngleZ = zRot;
        m.mushrooms.addChild(r);
    }

    /** Drowned model: humanoid with its own left arm and leg. */
    public static ModelHumanoid26 drowned(float g) {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.ZOMBIE, g, 64);
        m.bipedLeftArm = part(m, 32, 48);
        m.bipedLeftArm.addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4, g);
        m.bipedLeftArm.setRotationPoint(5.0F, 2.0F, 0.0F);
        m.bipedLeftLeg = part(m, 16, 48);
        m.bipedLeftLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, g);
        m.bipedLeftLeg.setRotationPoint(1.9F, 12.0F, 0.0F);
        m.rememberPose();
        return m;
    }

    /** BabyZombieModel.createBodyLayer. */
    public static ModelHumanoid26 babyZombie() {
        return babyZombie(0.0F);
    }

    /** BabyZombieModel.createBodyLayer of a deformation (the head keeps its own; BabyDrownedModel's outer 0.25). */
    public static ModelHumanoid26 babyZombie(float g) {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.ZOMBIE, 64, true);
        m.bipedBody = part(m, 16, 16);
        m.bipedBody.addBox(-2.0F, -2.5F, -1.0F, 4, 5, 2, g);
        m.bipedBody.setRotationPoint(0.0F, 17.5F, 0.0F);
        m.bipedHead = part(m, 3, 3);
        m.bipedHead.addBox(-3.0F, -6.25F, -3.0F, 6, 6, 6);
        m.bipedHead.setTextureOffset(35, 3)
            .addBox(-3.0F, -6.15F, -3.0F, 6, 6, 6, 0.25F);
        m.bipedHead.setRotationPoint(0.0F, 15.25F, 0.0F);
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedHeadwear.setRotationPoint(0.0F, 15.25F, 0.0F);
        m.bipedRightArm = part(m, 36, 16);
        m.bipedRightArm.addBox(-1.0F, -0.5F, -1.0F, 2, 5, 2, g);
        m.bipedRightArm.setRotationPoint(-3.0F, 15.5F, 0.0F);
        m.bipedLeftArm = part(m, 28, 16);
        m.bipedLeftArm.addBox(-1.0F, -0.5F, -1.0F, 2, 5, 2, g);
        m.bipedLeftArm.setRotationPoint(3.0F, 15.5F, 0.0F);
        m.bipedRightLeg = part(m, 8, 16);
        m.bipedRightLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 4, 2, g);
        m.bipedRightLeg.setRotationPoint(-1.0F, 20.0F, 0.0F);
        m.bipedLeftLeg = part(m, 0, 16);
        m.bipedLeftLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 4, 2, g);
        m.bipedLeftLeg.setRotationPoint(1.0F, 20.0F, 0.0F);
        m.rememberPose();
        return m;
    }

    /** Baby armor model for a slot. */
    public static ModelHumanoid26 babyArmor(int slot) {
        return babyArmor(Kind.ZOMBIE, slot, new float[] { -0.1F, 0.5F, 0.3F }, new float[] { -0.1F, 0.3F, 0.3F }, 0.0F,
            0.0F);
    }

    /** Baby armor model with given inflation and arm offset. */
    public static ModelHumanoid26 babyArmor(Kind kind, int slot, float[] outer, float[] inner, float armX, float armY) {
        ModelHumanoid26 m = new ModelHumanoid26(kind, 64, true);
        float[] g = slot == 2 ? inner : outer;
        float gx = g[0], gy = g[1], gz = g[2];
        m.bipedHead = part(m, 0, 0);
        m.bipedHead.setRotationPoint(0.0F, 15.0F, 0.0F);
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedHeadwear.setRotationPoint(0.0F, 15.0F, 0.0F);
        m.bipedBody = part(m, 0, 0);
        m.bipedBody.setRotationPoint(0.0F, 18.0F, 0.0F);
        ModelRenderer waist = part(m, 0, 0);
        waist.setRotationPoint(0.0F, 19.0F, 0.0F);
        m.bipedRightArm = part(m, 0, 0);
        m.bipedRightArm.setRotationPoint(-3.5F - armX, 15.5F + armY, 0.0F);
        m.bipedLeftArm = part(m, 0, 0);
        m.bipedLeftArm.setRotationPoint(3.5F + armX, 15.5F + armY, 0.0F);
        // the mesh's "left_leg" is at +1.5, its "right_leg" at -1.5 (each with the other's foot, as 26.3 names them)
        m.bipedLeftLeg = part(m, 0, 0);
        m.bipedLeftLeg.setRotationPoint(1.5F, 20.0F, 0.5F);
        m.bipedRightLeg = part(m, 0, 0);
        m.bipedRightLeg.setRotationPoint(-1.5F, 20.0F, 0.5F);
        switch (slot) {
            case 0:
                FloatCube.add(m.bipedHead, 0, 0, -4.5F, -7.0F, -4.5F, 9, 8, 8, gx, gy, gz, false);
                break;
            case 1:
                FloatCube.add(m.bipedBody, 0, 17, -3.0F, -3.0F, -1.5F, 6, 5, 3, gx, gy, gz, false);
                FloatCube.add(m.bipedRightArm, 30, 25, -1.0F, 0.0F, -1.53F, 2, 5, 3, gx, gy, gz, false);
                FloatCube.add(m.bipedLeftArm, 30, 17, -1.0F, 0.0F, -1.53F, 2, 5, 3, gx, gy, gz, false);
                break;
            case 2:
                FloatCube.add(waist, 0, 36, -3.0F, -1.2F, -1.49F, 5.9F, 2, 2.9F, gx - 0.1F, gy - 0.1F, gz - 0.1F, false);
                FloatCube
                    .add(m.bipedLeftLeg, 18, 24, -2.0F, -0.2F, -2.0F, 3, 4, 3, gx - 0.1F, gy - 0.1F, gz - 0.1F, false);
                FloatCube
                    .add(m.bipedRightLeg, 18, 17, -1.0F, -0.2F, -2.0F, 3, 4, 3, gx - 0.1F, gy - 0.1F, gz - 0.1F, false);
                m.extra.add(waist);
                break;
            default:
                ModelRenderer rightFoot = part(m, 0, 0);
                FloatCube.add(rightFoot, 0, 25, -2.0F, 2.9F, -2.0F, 3, 1, 3, gx, gy, gz, false);
                m.bipedLeftLeg.addChild(rightFoot);
                ModelRenderer leftFoot = part(m, 0, 0);
                FloatCube.add(leftFoot, 0, 29, -1.0F, 2.9F, -2.0F, 3, 1, 3, gx, gy, gz, true);
                m.bipedRightLeg.addChild(leftFoot);
                break;
        }
        m.rememberPose();
        return m;
    }

    /** Adult piglin model. */
    public static ModelHumanoid26 adultPiglin() {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.PIGLIN, 64, true);
        m.bipedHead = part(m, 0, 0);
        m.bipedHead.addBox(-5.0F, -8.0F, -4.0F, 10, 8, 8);
        m.bipedHead.setTextureOffset(31, 1)
            .addBox(-2.0F, -4.0F, -5.0F, 4, 4, 1);
        m.bipedHead.setTextureOffset(2, 4)
            .addBox(2.0F, -2.0F, -5.0F, 1, 2, 1);
        m.bipedHead.setTextureOffset(2, 0)
            .addBox(-3.0F, -2.0F, -5.0F, 1, 2, 1);
        m.leftEar = part(m, 51, 6);
        m.leftEar.addBox(0.0F, 0.0F, -2.0F, 1, 5, 4);
        m.leftEar.setRotationPoint(4.5F, -6.0F, 0.0F);
        m.leftEar.rotateAngleZ = -PI / 6.0F;
        m.bipedHead.addChild(m.leftEar);
        m.rightEar = part(m, 39, 6);
        m.rightEar.addBox(-1.0F, 0.0F, -2.0F, 1, 5, 4);
        m.rightEar.setRotationPoint(-4.5F, -6.0F, 0.0F);
        m.rightEar.rotateAngleZ = PI / 6.0F;
        m.bipedHead.addChild(m.rightEar);
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedBody = part(m, 16, 16);
        m.bipedBody.addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4);
        m.bipedRightArm = part(m, 40, 16);
        m.bipedRightArm.addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4);
        m.bipedRightArm.setTextureOffset(40, 32)
            .addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4, 0.25F);
        m.bipedRightArm.setRotationPoint(-5.0F, 2.0F, 0.0F);
        m.bipedLeftArm = part(m, 32, 48);
        m.bipedLeftArm.addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4);
        m.bipedLeftArm.setTextureOffset(48, 48)
            .addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4, 0.25F);
        m.bipedLeftArm.setRotationPoint(5.0F, 2.0F, 0.0F);
        m.bipedRightLeg = part(m, 0, 16);
        m.bipedRightLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4);
        m.bipedRightLeg.setTextureOffset(0, 32)
            .addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, 0.25F);
        m.bipedRightLeg.setRotationPoint(-1.9F, 12.0F, 0.0F);
        m.bipedLeftLeg = part(m, 16, 48);
        m.bipedLeftLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4);
        m.bipedLeftLeg.setTextureOffset(0, 48)
            .addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, 0.25F);
        m.bipedLeftLeg.setRotationPoint(1.9F, 12.0F, 0.0F);
        m.earAngleDeg = 30.0F;
        m.rememberPose();
        return m;
    }

    /** BabyPiglinModel.createBodyLayer (64 x 64): its own small body, head with a snout, ears at 5 degrees. */
    public static ModelHumanoid26 babyPiglin() {
        ModelHumanoid26 m = new ModelHumanoid26(Kind.PIGLIN, 64, true);
        m.bipedBody = part(m, 0, 13);
        m.bipedBody.addBox(-3.0F, -3.0F, -1.0F, 6, 5, 3);
        m.bipedBody.setRotationPoint(0.0F, 18.0F, -0.5F);
        m.bipedHead = part(m, 21, 30);
        m.bipedHead.addBox(-1.5F, -3.0F, -4.5F, 3, 3, 1);
        m.bipedHead.setTextureOffset(0, 0)
            .addBox(-4.5F, -6.0F, -3.5F, 9, 6, 7);
        m.bipedHead.setRotationPoint(0.0F, 15.0F, 0.0F);
        m.bipedHeadwear = part(m, 0, 0);
        m.bipedHeadwear.setRotationPoint(0.0F, 15.0F, 0.0F);
        m.leftEar = part(m, 0, 0);
        m.leftEar.setRotationPoint(4.2F, -4.0F, 0.0F);
        ModelRenderer leftR1 = part(m, 0, 21);
        leftR1.addBox(-0.5F, -3.0F, -2.0F, 1, 6, 4);
        leftR1.setRotationPoint(1.0F, 1.75F, 0.0F);
        leftR1.rotateAngleZ = -0.6109F;
        m.leftEar.addChild(leftR1);
        m.bipedHead.addChild(m.leftEar);
        m.rightEar = part(m, 0, 0);
        m.rightEar.setRotationPoint(-4.2F, -4.0F, 0.0F);
        ModelRenderer rightR1 = part(m, 18, 13);
        rightR1.addBox(-0.5F, -3.0F, -2.0F, 1, 6, 4);
        rightR1.setRotationPoint(-1.0F, 1.75F, 0.0F);
        rightR1.rotateAngleZ = 0.6109F;
        m.rightEar.addChild(rightR1);
        m.bipedHead.addChild(m.rightEar);
        m.bipedLeftArm = part(m, 28, 13);
        m.bipedLeftArm.addBox(-1.0F, 0.0F, -1.5F, 2, 5, 3);
        m.bipedLeftArm.setRotationPoint(4.0F, 15.0F, 0.0F);
        m.bipedRightArm = part(m, 10, 30);
        m.bipedRightArm.addBox(-1.0F, 0.0F, -1.5F, 2, 5, 3);
        m.bipedRightArm.setRotationPoint(-4.0F, 15.0F, 0.0F);
        m.bipedRightLeg = part(m, 22, 23);
        m.bipedRightLeg.addBox(-1.5F, 0.0F, -1.5F, 3, 4, 3);
        m.bipedRightLeg.setRotationPoint(-1.5F, 20.0F, 0.0F);
        m.bipedLeftLeg = part(m, 10, 23);
        m.bipedLeftLeg.addBox(-1.5F, 0.0F, -1.5F, 3, 4, 3);
        m.bipedLeftLeg.setRotationPoint(1.5F, 20.0F, 0.0F);
        m.earAngleDeg = 5.0F;
        m.rememberPose();
        return m;
    }

    /** AbstractPiglinModel.createBabyArmorMeshSet(0.7, 0.7, arms 0.5 out and 0.5 up) of a slot. */
    public static ModelHumanoid26 babyPiglinArmor(int slot) {
        return babyArmor(Kind.PIGLIN, slot, new float[] { 0.7F, 0.7F, 0.7F }, new float[] { 0.7F, 0.7F, 0.7F }, 0.5F,
            -0.5F);
    }
}
