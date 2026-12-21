package com.futureold.mixins.early;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPane;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Fences;

/** Panes and bars join panes, bars, walls and full faces, and a lone one is a post. */
@Mixin(BlockPane.class)
public abstract class MixinBlockPane {

    /** Forge's method: no remapping. */
    @Inject(method = "canPaneConnectTo", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$connects(IBlockAccess world, int x, int y, int z, ForgeDirection dir,
        CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(Fences.paneConnects(world, x, y, z, dir));
    }

    @Inject(method = "addCollisionBoxesToList", at = @At("HEAD"), cancellable = true)
    private void futureold$boxes(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity entity, CallbackInfo ci) {
        int sides = Fences.paneSides((BlockPane) (Object) this, world, x, y, z);
        for (AxisAlignedBB box : Fences.paneBoxes(sides, x, y, z)) {
            if (box != null && mask.intersectsWith(box)) {
                list.add(box);
            }
        }
        ci.cancel();
    }

    @Inject(method = "setBlockBoundsBasedOnState", at = @At("HEAD"), cancellable = true)
    private void futureold$bounds(IBlockAccess world, int x, int y, int z, CallbackInfo ci) {
        int sides = Fences.paneSides((BlockPane) (Object) this, world, x, y, z);
        float a = 7.0F / 16;
        float b = 9.0F / 16;
        ((Block) (Object) this).setBlockBounds(
            (sides & 8) != 0 ? 0 : a,
            0,
            (sides & 1) != 0 ? 0 : a,
            (sides & 2) != 0 ? 1 : b,
            1,
            (sides & 4) != 0 ? 1 : b);
        ci.cancel();
    }
}
