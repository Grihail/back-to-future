package com.futureold.mixins.early;

import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.storage.WorldInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.WorldDifficulty;

/** The difficulty a new world is made with (WorldDifficulty): the creation screen's, or a copied world's. */
@Mixin(WorldSettings.class)
public abstract class MixinWorldSettingsDifficulty implements WorldDifficulty {

    @Unique
    private EnumDifficulty futureold$difficulty;

    @Override
    public EnumDifficulty futureold$difficulty() {
        return this.futureold$difficulty;
    }

    @Override
    public void futureold$setDifficulty(EnumDifficulty difficulty) {
        this.futureold$difficulty = difficulty;
    }

    @Inject(method = "<init>(Lnet/minecraft/world/storage/WorldInfo;)V", at = @At("RETURN"))
    private void futureold$copy(WorldInfo info, CallbackInfo ci) {
        this.futureold$difficulty = WorldDifficulty.of(info);
    }
}
