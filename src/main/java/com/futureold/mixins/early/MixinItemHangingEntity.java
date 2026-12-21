package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemHangingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.Paintings;

/** A painting item of a variant places that painting if it fits, with a placement sound. */
@Mixin(ItemHangingEntity.class)
public abstract class MixinItemHangingEntity {

    @Shadow
    private EntityHanging createHangingEntity(World world, int x, int y, int z, int direction) {
        throw new AbstractMethodError();
    }

    @Redirect(
        method = "onItemUse",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/item/ItemHangingEntity;createHangingEntity(Lnet/minecraft/world/World;IIII)Lnet/minecraft/entity/EntityHanging;"))
    private EntityHanging futureold$variant(ItemHangingEntity self, World world, int x, int y, int z, int direction,
        ItemStack stack, EntityPlayer player, World world2, int x2, int y2, int z2, int side, float hitX, float hitY,
        float hitZ) {
        EntityHanging e = this.createHangingEntity(world, x, y, z, direction);
        if (e instanceof EntityPainting) {
            Paintings.applyItem((EntityPainting) e, stack, direction);
        }
        return e;
    }

    @Redirect(
        method = "onItemUse",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;spawnEntityInWorld(Lnet/minecraft/entity/Entity;)Z"))
    private boolean futureold$placeSound(World world, Entity e) {
        if (e instanceof EntityPainting) {
            e.playSound(Paintings.PLACE_SOUND, 1.0F, 1.0F);
        }
        return world.spawnEntityInWorld(e);
    }
}
