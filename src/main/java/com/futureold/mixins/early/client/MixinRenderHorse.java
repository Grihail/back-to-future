package com.futureold.mixins.early.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RenderHorse;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.FutureOld;
import com.futureold.item.ItemModHorseArmor;

/** Draws leather horse armor over the horse in its dye color. */
@Mixin(RenderHorse.class)
public abstract class MixinRenderHorse extends RenderLiving {

    private static final ResourceLocation FUTUREOLD$LEATHER = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/horse/armor/leather.png");
    private static final ResourceLocation FUTUREOLD$OVERLAY = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/horse/armor/leather_overlay.png");

    private MixinRenderHorse(ModelBase model, float shadow) {
        super(model, shadow);
    }

    @Inject(
        method = "renderModel(Lnet/minecraft/entity/passive/EntityHorse;FFFFFF)V",
        at = @At("RETURN"))
    private void futureold$leather(EntityHorse horse, float a, float b, float c, float d, float e, float f,
        CallbackInfo ci) {
        if (horse.isInvisible() || horse.func_110241_cb() != ItemModHorseArmor.LEATHER) {
            return;
        }
        int color = horse.getDataWatcher()
            .getWatchableObjectInt(ItemModHorseArmor.COLOR_DATA);
        if (color < 0) {
            color = ItemModHorseArmor.LEATHER_COLOR;
        }
        bindTexture(FUTUREOLD$LEATHER);
        GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
        this.mainModel.render(horse, a, b, c, d, e, f);
        bindTexture(FUTUREOLD$OVERLAY);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mainModel.render(horse, a, b, c, d, e, f);
    }
}
