package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Chests;
import com.futureold.entity.EntityCat;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Chests stand side by side and join as 26.4's; a cat sitting on one keeps it shut; opening one angers nearby piglins. */
@Mixin(BlockChest.class)
public abstract class MixinBlockChest extends BlockContainer {

    private MixinBlockChest(Material material) {
        super(material);
    }

    @Inject(
        method = "onBlockActivated",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;displayGUIChest(Lnet/minecraft/inventory/IInventory;)V",
            shift = At.Shift.AFTER))
    private void futureold$angerPiglins(World world, int x, int y, int z, net.minecraft.entity.player.EntityPlayer player,
        int side, float hx, float hy, float hz, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        com.futureold.entity.PiglinAi.angerNearbyPiglins(player, true);
    }

    @Inject(method = "func_149953_o", at = @At("RETURN"), cancellable = true)
    private static void futureold$catOnChest(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && EntityCat.sittingOn(world, x, y, z)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "canPlaceBlockAt", at = @At("HEAD"), cancellable = true)
    private void futureold$placeAnywhere(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (Chests.applies(this)) {
            cir.setReturnValue(true);
        }
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        Chests.clicked(x, y, z, side);
        return super.onBlockPlaced(world, x, y, z, side, hx, hy, hz, meta);
    }

    @Inject(method = "onBlockPlacedBy", at = @At("HEAD"), cancellable = true)
    private void futureold$place(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack,
        CallbackInfo ci) {
        if (!Chests.applies(this)) {
            return;
        }
        Chests.placed(world, x, y, z, placer);
        if (stack.hasDisplayName() && world.getTileEntity(x, y, z) instanceof TileEntityChest chest) {
            chest.func_145976_a(stack.getDisplayName());
        }
        ci.cancel();
    }

    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void futureold$separate(World world, int x, int y, int z, Block block, int meta, CallbackInfo ci) {
        if (Chests.applies(this)) {
            Chests.broken(world, x, y, z, this, meta);
        }
    }

    /** A new chest doesn't turn the ones beside it. */
    @ModifyExpressionValue(
        method = "onBlockAdded",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBlock(III)Lnet/minecraft/block/Block;"))
    private Block futureold$leaveNeighbors(Block neighbor) {
        return neighbor == this && Chests.applies(this) ? Blocks.air : neighbor;
    }

    /** Chests beside that are not the other half are as good as air to the facing and the inventory. */
    @WrapOperation(
        method = { "func_149954_e", "func_149951_m" },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBlock(III)Lnet/minecraft/block/Block;"))
    private Block futureold$otherHalf(World world, int nx, int ny, int nz, Operation<Block> original, World level, int x,
        int y, int z) {
        return futureold$orAir(original.call(world, nx, ny, nz), world, x, y, z, nx, nz);
    }

    @WrapOperation(
        method = "setBlockBoundsBasedOnState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/IBlockAccess;getBlock(III)Lnet/minecraft/block/Block;"))
    private Block futureold$otherHalfBounds(IBlockAccess world, int nx, int ny, int nz, Operation<Block> original,
        IBlockAccess level, int x, int y, int z) {
        return futureold$orAir(original.call(world, nx, ny, nz), world, x, y, z, nx, nz);
    }

    @Unique
    private Block futureold$orAir(Block block, IBlockAccess world, int x, int y, int z, int nx, int nz) {
        return block == this && Chests.applies(this) && !Chests.isPartner(world, x, y, z, nx, nz) ? Blocks.air : block;
    }
}
