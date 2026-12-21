package com.futureold.mixins.early;

import net.minecraft.block.BlockNote;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.NoteBlocks;

/** Note block with 26.3 instruments; a head is placed on top instead of tuning. */
@Mixin(BlockNote.class)
public abstract class MixinBlockNote {

    @Inject(method = "onBlockEventReceived", at = @At("HEAD"), cancellable = true)
    private void futureold$triggerEvent(World world, int x, int y, int z, int instrument, int note,
        CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(NoteBlocks.triggerEvent(world, x, y, z, instrument, note));
    }

    @Inject(method = "onBlockActivated", at = @At("HEAD"), cancellable = true)
    private void futureold$headOnTop(World world, int x, int y, int z, EntityPlayer player, int side, float hx,
        float hy, float hz, CallbackInfoReturnable<Boolean> cir) {
        if (NoteBlocks.placesOnTop(player.getCurrentEquippedItem(), side)) {
            cir.setReturnValue(false);
        }
    }
}
