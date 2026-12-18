package com.futureold.mixins.early;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.storage.WorldInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.WorldDifficulty;

/** The world's own difficulty and its lock in level.dat (WorldDifficulty): read, written, from new settings and copied. */
@Mixin(WorldInfo.class)
public abstract class MixinWorldInfoDifficulty implements WorldDifficulty {

    @Unique
    private EnumDifficulty futureold$difficulty;

    @Unique
    private boolean futureold$locked;

    @Override
    public boolean futureold$locked() {
        return this.futureold$locked;
    }

    @Override
    public void futureold$setLocked(boolean locked) {
        this.futureold$locked = locked;
    }

    @Override
    public EnumDifficulty futureold$difficulty() {
        return this.futureold$difficulty;
    }

    @Override
    public void futureold$setDifficulty(EnumDifficulty difficulty) {
        this.futureold$difficulty = difficulty;
    }

    @Inject(method = "<init>(Lnet/minecraft/nbt/NBTTagCompound;)V", at = @At("RETURN"))
    private void futureold$read(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey(NBT, 99)) {
            this.futureold$difficulty = EnumDifficulty.getDifficultyEnum(tag.getByte(NBT) & 3);
        }
        this.futureold$locked = tag.getBoolean(NBT_LOCKED);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/WorldSettings;Ljava/lang/String;)V", at = @At("RETURN"))
    private void futureold$fromSettings(WorldSettings settings, String name, CallbackInfo ci) {
        this.futureold$difficulty = WorldDifficulty.of(settings);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/storage/WorldInfo;)V", at = @At("RETURN"))
    private void futureold$copy(WorldInfo other, CallbackInfo ci) {
        this.futureold$difficulty = WorldDifficulty.of(other);
        this.futureold$locked = WorldDifficulty.locked(other);
    }

    @Inject(method = "updateTagCompound", at = @At("TAIL"))
    private void futureold$write(NBTTagCompound tag, NBTTagCompound player, CallbackInfo ci) {
        if (this.futureold$difficulty != null) {
            tag.setByte(NBT, (byte) this.futureold$difficulty.getDifficultyId());
        }
        tag.setBoolean(NBT_LOCKED, this.futureold$locked);
    }
}
