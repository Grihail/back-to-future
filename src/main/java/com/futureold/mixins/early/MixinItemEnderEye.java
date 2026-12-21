package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemEnderEye;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eye of ender in a frame plays sound and smoke for those near; a completed portal is heard by all. */
@Mixin(ItemEnderEye.class)
public abstract class MixinItemEnderEye {

    @Unique
    private static final int FUTUREOLD$FRAME_FILL = 1503;
    @Unique
    private static final int FUTUREOLD$PORTAL_SPAWN = 1038;

    /** The portal blocks put by this use: the smallest and largest x and z, and y (server only). */
    @Unique
    private int futureold$minX, futureold$minZ, futureold$maxX, futureold$maxZ, futureold$y;
    @Unique
    private boolean futureold$portal;

    @Inject(
        method = "onItemUse",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;func_147453_f(IIILnet/minecraft/block/Block;)V"))
    private void futureold$fill(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, CallbackInfoReturnable<Boolean> cir) {
        world.playAuxSFX(FUTUREOLD$FRAME_FILL, x, y, z, 0);
        this.futureold$portal = false;
    }

    @Redirect(
        method = "onItemUse",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;setBlock(IIILnet/minecraft/block/Block;II)Z"))
    private boolean futureold$portalBlock(World world, int x, int y, int z, Block block, int meta, int flags) {
        if (!world.isAirBlock(x, y, z)) {
            world.func_147480_a(x, y, z, true);
        }
        if (!this.futureold$portal) {
            this.futureold$portal = true;
            this.futureold$minX = this.futureold$maxX = x;
            this.futureold$minZ = this.futureold$maxZ = z;
            this.futureold$y = y;
        } else {
            this.futureold$minX = Math.min(this.futureold$minX, x);
            this.futureold$maxX = Math.max(this.futureold$maxX, x);
            this.futureold$minZ = Math.min(this.futureold$minZ, z);
            this.futureold$maxZ = Math.max(this.futureold$maxZ, z);
        }
        return world.setBlock(x, y, z, block, meta, flags);
    }

    @Redirect(
        method = "onItemRightClick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;playSoundAtEntity(Lnet/minecraft/entity/Entity;Ljava/lang/String;FF)V"))
    private void futureold$launch(World world, Entity player, String name, float volume, float pitch) {
        world.playSoundAtEntity(player, com.futureold.FutureOld.MOD_ID + ":entity.ender_eye.launch", 1.0F,
            0.33F + world.rand.nextFloat() * 0.17F);
    }

    @Redirect(
        method = "onItemRightClick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;playAuxSFXAtEntity(Lnet/minecraft/entity/player/EntityPlayer;IIIII)V"))
    private void futureold$noBow(World world, EntityPlayer player, int type, int x, int y, int z, int data) {}

    @Inject(method = "onItemUse", at = @At("RETURN"))
    private void futureold$portalSpawn(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, CallbackInfoReturnable<Boolean> cir) {
        if (this.futureold$portal && !world.isRemote) {
            this.futureold$portal = false;
            world.playBroadcastSound(
                FUTUREOLD$PORTAL_SPAWN,
                (this.futureold$minX + this.futureold$maxX) / 2,
                this.futureold$y,
                (this.futureold$minZ + this.futureold$maxZ) / 2,
                0);
        }
    }
}
