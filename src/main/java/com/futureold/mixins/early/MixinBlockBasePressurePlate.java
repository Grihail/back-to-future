package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockPressurePlateWeighted;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.FutureOld;

/** Pressure plate items a pixel high on the floor, and vanilla plates click with 26.3's set sounds. */
@Mixin(BlockBasePressurePlate.class)
public abstract class MixinBlockBasePressurePlate {

    @Inject(method = "setBlockBoundsForItemRender", at = @At("HEAD"), cancellable = true)
    private void futureold$thin(CallbackInfo ci) {
        float p = 1.0F / 16;
        ((Block) (Object) this).setBlockBounds(p, 0.0F, p, 1.0F - p, p, 1.0F - p);
        ci.cancel();
    }

    @Redirect(
        method = "func_150062_a",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V"))
    private void futureold$click(World world, double x, double y, double z, String sound, float volume, float pitch) {
        Block self = (Block) (Object) this;
        String set = self instanceof BlockPressurePlateWeighted ? "metal_pressure_plate"
            : self.getMaterial() == Material.wood ? "wooden_pressure_plate" : "stone_pressure_plate";
        // 1.7.10: 0.6 for pressed, 0.5 for let go
        world.playSoundEffect(
            x,
            y,
            z,
            FutureOld.MOD_ID + ":block." + set + (pitch > 0.55F ? ".click_on" : ".click_off"),
            1.0F,
            1.0F);
    }
}
