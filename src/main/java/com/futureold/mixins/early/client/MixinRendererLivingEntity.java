package com.futureold.mixins.early.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.client.TrimRender;
import com.futureold.compat.Cpm;

/** Shaking for converting and frozen mobs, and armor trims over worn armor. */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity {

    @Unique
    private int futureold$pass, futureold$result;

    @org.spongepowered.asm.mixin.injection.ModifyVariable(
        method = "rotateCorpse",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 1)
    private float futureold$shake(float yaw, EntityLivingBase e, float age) {
        return com.futureold.entity.VanillaConversions.isConverting(e)
            || com.futureold.block.BlockPowderSnow.fullyFrozen(e)
                ? yaw + (float) (Math.cos(net.minecraft.util.MathHelper.floor_float(age) * 3.25F) * Math.PI * 0.4F)
            : yaw;
    }
    @Unique
    private EntityLivingBase futureold$entity;

    @Redirect(
        method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;shouldRenderPass(Lnet/minecraft/entity/EntityLivingBase;IF)I"))
    private int futureold$pass(RendererLivingEntity self, EntityLivingBase e, int pass, float partial) {
        int j = ((AccessorRendererLivingEntity) self).futureold$shouldRenderPass(e, pass, partial);
        this.futureold$entity = e;
        this.futureold$pass = pass;
        this.futureold$result = j;
        return j;
    }

    /** The renderer is one for the game: the mob drawn last must not keep its world after it is left. */
    @org.spongepowered.asm.mixin.injection.Inject(
        method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V",
        at = @At("RETURN"))
    private void futureold$forget(EntityLivingBase e, double x, double y, double z, float yaw, float partial,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        this.futureold$entity = null;
    }

    // Armor pass hook: vanilla's model render, or CPM's in its place
    @org.spongepowered.asm.mixin.injection.Group(name = "futureold$armor", min = 1, max = 1)
    @Redirect(
        method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V",
            ordinal = 0))
    private void futureold$armor(ModelBase model, Entity e, float a, float b, float c, float d, float f, float g) {
        model.render(e, a, b, c, d, f, g);
        this.futureold$trimArmor(model, a, b, c, d, f, g);
    }

    @org.spongepowered.asm.mixin.injection.Group(name = "futureold$armor", min = 1, max = 1)
    @Redirect(
        method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V",
        at = @At(value = "INVOKE", target = CPM_PASS, ordinal = 0, remap = false))
    private void futureold$armorCpm(ModelBase model, Entity e, float a, float b, float c, float d, float f, float g,
        RendererLivingEntity renderer, int pass) {
        Cpm.renderPass(model, e, a, b, c, d, f, g, renderer, pass);
        this.futureold$trimArmor(model, a, b, c, d, f, g);
    }

    @org.spongepowered.asm.mixin.injection.Group(name = "futureold$overlay", min = 1, max = 1)
    @Redirect(
        method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V",
            ordinal = 1))
    private void futureold$overlay(ModelBase model, Entity e, float a, float b, float c, float d, float f, float g) {
        model.render(e, a, b, c, d, f, g);
        this.futureold$trimOverlay(model, a, b, c, d, f, g);
    }

    @org.spongepowered.asm.mixin.injection.Group(name = "futureold$overlay", min = 1, max = 1)
    @Redirect(
        method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V",
        at = @At(value = "INVOKE", target = CPM_PASS, ordinal = 1, remap = false))
    private void futureold$overlayCpm(ModelBase model, Entity e, float a, float b, float c, float d, float f, float g,
        RendererLivingEntity renderer, int pass) {
        Cpm.renderPass(model, e, a, b, c, d, f, g, renderer, pass);
        this.futureold$trimOverlay(model, a, b, c, d, f, g);
    }

    @Unique
    private void futureold$trimArmor(ModelBase model, float a, float b, float c, float d, float f, float g) {
        if ((this.futureold$result & 240) != 16) {
            TrimRender.trim(this.futureold$entity, this.futureold$pass, this.futureold$result, model, a, b, c, d, f, g);
        }
    }

    @Unique
    private void futureold$trimOverlay(ModelBase model, float a, float b, float c, float d, float f, float g) {
        TrimRender.trim(this.futureold$entity, this.futureold$pass, this.futureold$result, model, a, b, c, d, f, g);
    }

    private static final String CPM_PASS = "L" + Cpm.HOOKS
        + ";renderPass(Lnet/minecraft/client/model/ModelBase;Lnet/minecraft/entity/Entity;FFFFFF"
        + "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;I)V";
}
