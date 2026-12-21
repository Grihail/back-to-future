package com.futureold.mixins.early;

import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandomChestContent;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.item.ItemModHorseArmor;
import com.futureold.item.ModItems;

/** Adds copper horse armor to the nether fortress chest table. */
@Mixin(targets = "net.minecraft.world.gen.structure.StructureNetherBridgePieces$Piece")
public abstract class MixinNetherBridgePiece {

    @Shadow
    @Final
    @Mutable
    protected static WeightedRandomChestContent[] field_111019_a;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void futureold$copperHorseArmor(CallbackInfo ci) {
        ItemStack armor = ModItems.stack("copper_horse_armor", 1);
        if (armor != null) {
            field_111019_a = ItemModHorseArmor.withCopper(field_111019_a, armor.getItem());
        }
    }
}
