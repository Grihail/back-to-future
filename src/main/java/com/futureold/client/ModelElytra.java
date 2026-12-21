package com.futureold.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;

import com.futureold.entity.Elytra;

/** Elytra wings on the back, spread by the flight, drawn as the armor model so they get the glint. */
public class ModelElytra extends ModelBiped {

    private static final float PI = (float) Math.PI;

    /** From setLivingAnimations, which the renderer calls before render (setRotationAngles gets no partial ticks). */
    private float partialTicks = 1.0F;

    private static final Map<Entity, Anim> ANIM = new WeakHashMap<>();

    private final ModelRenderer leftWing;
    private final ModelRenderer rightWing;

    public ModelElytra() {
        super(0.0F, 0.0F, 64, 32);
        this.leftWing = new ModelRenderer(this, 22, 0);
        this.leftWing.addBox(-10.0F, 0.0F, 0.0F, 10, 20, 2, 1.0F);
        this.leftWing.setRotationPoint(5.0F, 0.0F, 2.0F);
        this.rightWing = new ModelRenderer(this, 22, 0);
        this.rightWing.mirror = true;
        this.rightWing.addBox(0.0F, 0.0F, 0.0F, 10, 20, 2, 1.0F);
        this.rightWing.setRotationPoint(-5.0F, 0.0F, 2.0F);
    }

    @Override
    public void setLivingAnimations(net.minecraft.entity.EntityLivingBase entity, float swing, float amount,
        float partial) {
        this.partialTicks = partial;
    }

    @Override
    public void render(Entity entity, float swing, float amount, float age, float headYaw, float pitch, float scale) {
        setRotationAngles(swing, amount, age, headYaw, pitch, scale, entity);
        this.leftWing.render(scale);
        this.rightWing.render(scale);
    }

    @Override
    public void setRotationAngles(float swing, float amount, float age, float headYaw, float pitch, float scale,
        Entity entity) {
        this.isSneak = entity != null && entity.isSneaking();
        super.setRotationAngles(swing, amount, age, headYaw, pitch, scale, entity);
        Anim a = ANIM.computeIfAbsent(entity, k -> new Anim());
        a.catchUp(entity);
        // 26.3 lowers the wings by 3 px with the crouching body (body.y += 3.2); here they follow the body's pivot
        this.leftWing.rotationPointY = this.isSneak ? Math.max(0.0F, this.bipedBody.rotationPointY - 0.2F) : 0.0F;
        this.leftWing.rotateAngleX = a.x(partialTicks);
        this.leftWing.rotateAngleZ = a.z(partialTicks);
        this.leftWing.rotateAngleY = a.y(partialTicks);
        this.rightWing.rotateAngleY = -this.leftWing.rotateAngleY;
        this.rightWing.rotationPointY = this.leftWing.rotationPointY;
        this.rightWing.rotateAngleX = this.leftWing.rotateAngleX;
        this.rightWing.rotateAngleZ = -this.leftWing.rotateAngleZ;
    }

    /** ElytraAnimationState: the wings ease toward their spread for gliding, crouching or standing, 0.3 a tick. */
    private static final class Anim {

        float rotX = PI / 12.0F, rotY, rotZ = -PI / 12.0F, oldX = rotX, oldY, oldZ = rotZ;
        int tick = Integer.MIN_VALUE;

        /** Ticks it once per tick of the entity (it is drawn more often than it ticks). */
        void catchUp(Entity e) {
            if (e == null || this.tick == e.ticksExisted) {
                return;
            }
            boolean first = this.tick == Integer.MIN_VALUE || Math.abs(e.ticksExisted - this.tick) > 20;
            this.tick = e.ticksExisted;
            this.oldX = this.rotX;
            this.oldY = this.rotY;
            this.oldZ = this.rotZ;
            float tx, ty, tz;
            if (Elytra.isFlying(e)) {
                float ratio = 1.0F;
                double mx = e.posX - e.lastTickPosX, my = e.posY - e.lastTickPosY, mz = e.posZ - e.lastTickPosZ;
                if (my < 0.0D) {
                    double len = Math.sqrt(mx * mx + my * my + mz * mz);
                    ratio = 1.0F - (float) Math.pow(-my / len, 1.5D);
                }
                tx = PI / 12.0F + ratio * (PI / 9.0F - PI / 12.0F);
                tz = -PI / 12.0F + ratio * (-PI / 2.0F + PI / 12.0F);
                ty = 0.0F;
            } else if (e.isSneaking()) {
                tx = PI * 2.0F / 9.0F;
                tz = -PI / 4.0F;
                ty = 0.08726646F;
            } else {
                tx = PI / 12.0F;
                tz = -PI / 12.0F;
                ty = 0.0F;
            }
            this.rotX += (tx - this.rotX) * 0.3F;
            this.rotY += (ty - this.rotY) * 0.3F;
            this.rotZ += (tz - this.rotZ) * 0.3F;
            if (first) {
                this.oldX = this.rotX;
                this.oldY = this.rotY;
                this.oldZ = this.rotZ;
            }
        }

        float x(float partial) {
            return this.oldX + (this.rotX - this.oldX) * partial;
        }

        float y(float partial) {
            return this.oldY + (this.rotY - this.oldY) * partial;
        }

        float z(float partial) {
            return this.oldZ + (this.rotZ - this.oldZ) * partial;
        }
    }
}
