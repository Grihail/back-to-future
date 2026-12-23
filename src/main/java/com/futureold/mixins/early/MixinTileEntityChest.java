package com.futureold.mixins.early;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Chests;
import com.futureold.entity.EntityCopperGolem;

/** The chest knows its half as 26.4's; copper golems with a chest open count as openers too. */
@Mixin(TileEntityChest.class)
public abstract class MixinTileEntityChest extends TileEntity implements Chests.Half {

    @Shadow
    private int ticksSinceSync;
    @Shadow
    public int numPlayersUsing;
    @Shadow
    public boolean adjacentChestChecked;
    @Unique
    private int futureold$half;

    @Inject(
        method = "updateEntity",
        at = @At(value = "FIELD", target = "Lnet/minecraft/tileentity/TileEntityChest;prevLidAngle:F", opcode = Opcodes.PUTFIELD, ordinal = 0))
    private void futureold$countGolems(CallbackInfo ci) {
        if (!this.worldObj.isRemote && (this.ticksSinceSync + this.xCoord + this.yCoord + this.zCoord) % 200 == 0) {
            this.numPlayersUsing += EntityCopperGolem.openersOf(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Override
    public int futureold$half() {
        return this.futureold$half;
    }

    @Override
    public void futureold$setHalf(int half) {
        this.futureold$half = half;
        updateContainingBlockInfo();
    }

    @Inject(method = "updateEntity", at = @At("HEAD"))
    private void futureold$settle(CallbackInfo ci) {
        if (!this.adjacentChestChecked && !this.worldObj.isRemote) {
            Chests.settle(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Inject(method = "func_145977_a", at = @At("HEAD"), cancellable = true)
    private void futureold$isOtherHalf(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (this.worldObj != null && Chests.applies(getBlockType())) {
            cir.setReturnValue(Chests.isPartner(this.worldObj, this.xCoord, this.yCoord, this.zCoord, x, z));
        }
    }

    /** The client gets no neighbor updates, so a changed or removed chest tells the ones beside it. */
    @Inject(method = "updateContainingBlockInfo", at = @At("TAIL"))
    private void futureold$recheckAround(CallbackInfo ci) {
        if (this.worldObj != null) {
            Chests.recheckAround(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Inject(method = "readFromNBT", at = @At("TAIL"))
    private void futureold$readHalf(NBTTagCompound tag, CallbackInfo ci) {
        this.futureold$half = tag.getByte(Chests.TAG) & 3;
    }

    @Inject(method = "writeToNBT", at = @At("TAIL"))
    private void futureold$writeHalf(NBTTagCompound tag, CallbackInfo ci) {
        if (this.futureold$half != Chests.UNKNOWN) {
            tag.setByte(Chests.TAG, (byte) this.futureold$half);
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        if (!Chests.applies(getBlockType())) {
            return super.getDescriptionPacket();
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByte(Chests.TAG, (byte) this.futureold$half);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        NBTTagCompound tag = packet.func_148857_g();
        if (tag != null && tag.hasKey(Chests.TAG)) {
            futureold$setHalf(tag.getByte(Chests.TAG) & 3);
        }
    }
}
