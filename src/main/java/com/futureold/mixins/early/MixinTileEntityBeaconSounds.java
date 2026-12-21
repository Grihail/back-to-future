package com.futureold.mixins.early;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBeacon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.FutureOld;

/** Beacon sounds: ambient hum while active, activate and deactivate, and power select. */
@Mixin(TileEntityBeacon.class)
public abstract class MixinTileEntityBeaconSounds extends TileEntity {

    @Shadow
    private boolean field_146015_k;

    @Unique
    private boolean futureold$wasActive;

    @Inject(method = "func_146003_y", at = @At("HEAD"))
    private void futureold$before(CallbackInfo ci) {
        this.futureold$wasActive = this.field_146015_k;
    }

    @Inject(method = "func_146003_y", at = @At("TAIL"))
    private void futureold$after(CallbackInfo ci) {
        if (this.worldObj.isRemote) {
            return;
        }
        if (this.field_146015_k) {
            if (!this.futureold$wasActive) {
                futureold$play("activate");
            }
            // 26.3 hums the tick it comes on too
            futureold$play("ambient");
        } else if (this.futureold$wasActive) {
            futureold$play("deactivate");
        }
    }

    /** BeaconBlockEntity$1.set(DATA_PRIMARY): the window's confirm, with a beam. */
    @Inject(method = "setPrimaryEffect", at = @At("HEAD"))
    private void futureold$powerSelect(int effect, CallbackInfo ci) {
        if (this.worldObj != null && !this.worldObj.isRemote && this.field_146015_k) {
            futureold$play("power_select");
        }
    }

    /** BeaconBlockEntity.setRemoved: removed (broken or replaced), not unloaded. */
    @Override
    public void invalidate() {
        if (this.worldObj != null && !this.worldObj.isRemote && !this.tileEntityInvalid) {
            futureold$play("deactivate");
        }
        super.invalidate();
    }

    @Unique
    private void futureold$play(String sound) {
        this.worldObj.playSoundEffect(
            this.xCoord + 0.5D,
            this.yCoord + 0.5D,
            this.zCoord + 0.5D,
            FutureOld.MOD_ID + ":block.beacon." + sound,
            1.0F,
            1.0F);
    }
}
