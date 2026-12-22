package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Trapdoors as in 26.3: placed on any face without support, the item lying at the bottom. */
@Mixin(BlockTrapDoor.class)
public abstract class MixinBlockTrapDoor extends Block {

    /** The way the player looks (south, west, north, east) -> the facing, which is the opposite. */
    @Unique
    private static final int[] FUTUREOLD$FACING_OF_LOOK = { 0, 3, 1, 2 };

    /** Set on a floor or ceiling: the facing comes from the player, in onBlockPlacedBy. */
    @Unique
    private boolean futureold$facePlayer;

    protected MixinBlockTrapDoor(Material material) {
        super(material);
    }

    @Inject(method = "setBlockBoundsForItemRender", at = @At("HEAD"), cancellable = true)
    private void futureold$bottom(CallbackInfo ci) {
        this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.1875F, 1.0F);
        ci.cancel();
    }

    @Inject(method = "canPlaceBlockOnSide", at = @At("HEAD"), cancellable = true)
    private void futureold$anyFace(World world, int x, int y, int z, int side, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(this.canPlaceBlockAt(world, x, y, z));
    }

    @Inject(method = "onBlockPlaced", at = @At("HEAD"), cancellable = true)
    private void futureold$placed(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta,
        CallbackInfoReturnable<Integer> cir) {
        this.futureold$facePlayer = side < 2;
        if (side < 2) {
            // Under a ceiling: the upper half
            cir.setReturnValue(side == 0 ? 8 : 0);
        } else {
            cir.setReturnValue((side - 2) | (hy > 0.5F ? 8 : 0));
        }
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (this.futureold$facePlayer) {
            this.futureold$facePlayer = false;
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            world.setBlockMetadataWithNotify(
                x,
                y,
                z,
                world.getBlockMetadata(x, y, z) & ~3 | FUTUREOLD$FACING_OF_LOOK[look],
                2);
        }
    }

    /** Opens and closes by redstone only: losing the block behind no longer breaks it. */
    @Inject(method = "onNeighborBlockChange", at = @At("HEAD"), cancellable = true)
    private void futureold$noSupport(World world, int x, int y, int z, Block neighbor, CallbackInfo ci) {
        ci.cancel();
        if (!world.isRemote) {
            boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
            if (powered || neighbor.canProvidePower()) {
                ((BlockTrapDoor) (Object) this).func_150120_a(world, x, y, z, powered);
            }
        }
    }
}
