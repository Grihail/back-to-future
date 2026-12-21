package com.futureold.mixins.early;

import java.util.Arrays;

import net.minecraft.potion.Potion;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.futureold.FixedIds;

/** Hunger exhaustion 0.005 a tick per level, and room in the potion array for the mod's effects. */
@Mixin(Potion.class)
public abstract class MixinPotion {

    @Shadow
    @Final
    @Mutable
    public static Potion[] potionTypes;

    static {
        if (potionTypes.length <= FixedIds.MAX_POTION) {
            potionTypes = Arrays.copyOf(potionTypes, FixedIds.MAX_POTION + 1);
        }
    }

    @ModifyConstant(method = "performEffect", constant = @Constant(floatValue = 0.025F))
    private float futureold$hunger(float exhaustion) {
        return 0.005F;
    }
}
