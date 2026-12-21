package com.futureold.mixins.early;

import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySlime;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.FutureOld;

/** Slimes and magma cubes play their jump sound when jumping. */
@Mixin(EntitySlime.class)
public abstract class MixinEntitySlimeSounds {

    @Shadow
    protected abstract String getJumpSound();

    @Shadow
    public abstract int getSlimeSize();

    @Redirect(
        method = "updateEntityActionState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/monster/EntitySlime;getJumpSound()Ljava/lang/String;"))
    private String futureold$jump(EntitySlime self) {
        Class<?> c = self.getClass();
        if (c == EntitySlime.class) {
            return FutureOld.MOD_ID + ":entity.slime.jump" + (getSlimeSize() <= 1 ? "_small" : "");
        }
        // 1.7.10's mob.magmacube.jump is 26.3's entity.magma_cube.jump (vanilla_pack)
        return c == EntityMagmaCube.class ? "mob.magmacube.jump" : getJumpSound();
    }
}
