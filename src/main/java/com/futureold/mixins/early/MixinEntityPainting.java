package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.Paintings;

/** Paintings: 26.3 variant choice, variant saved beside Motive, break sound. */
@Mixin(EntityPainting.class)
public abstract class MixinEntityPainting extends EntityHanging {

    private MixinEntityPainting(World world) {
        super(world);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/World;IIII)V", at = @At("RETURN"))
    private void futureold$choose(World world, int x, int y, int z, int direction, CallbackInfo ci) {
        Paintings.choose((EntityPainting) (Object) this, direction, this.rand);
    }

    @Inject(method = "writeEntityToNBT", at = @At("HEAD"))
    private void futureold$writeVariant(NBTTagCompound tag, CallbackInfo ci) {
        Paintings.Variant v = Paintings.of(((EntityPainting) (Object) this).art);
        if (v != null) {
            tag.setString("variant", "minecraft:" + v.id);
        }
    }

    /** Before EntityHanging's, which places it by its size. */
    @Inject(
        method = "readEntityFromNBT",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityHanging;readEntityFromNBT(Lnet/minecraft/nbt/NBTTagCompound;)V"))
    private void futureold$readVariant(NBTTagCompound tag, CallbackInfo ci) {
        net.minecraft.entity.item.EntityPainting.EnumArt art = Paintings.byId(tag.getString("variant"));
        if (art != null) {
            ((EntityPainting) (Object) this).art = art;
        }
    }

    @Inject(method = "onBroken", at = @At("HEAD"))
    private void futureold$breakSound(Entity breaker, CallbackInfo ci) {
        if (!this.worldObj.isRemote) {
            this.playSound(Paintings.BREAK_SOUND, 1.0F, 1.0F);
        }
    }
}
