package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.OpenSounds;

/** Door, trapdoor and gate event 1003 carries whether it is now open, for the right sound. */
@Mixin(World.class)
public abstract class MixinWorldOpenSounds {

    @Inject(method = "playAuxSFXAtEntity", at = @At("HEAD"), cancellable = true)
    private void futureold$openSound(EntityPlayer player, int type, int x, int y, int z, int data, CallbackInfo ci) {
        if (type != OpenSounds.EVENT || data != 0) {
            return;
        }
        World self = (World) (Object) this;
        int state = OpenSounds.data(self, x, y, z);
        if (state != 0) {
            ci.cancel();
            self.playAuxSFXAtEntity(player, type, x, y, z, state);
        }
    }
}
