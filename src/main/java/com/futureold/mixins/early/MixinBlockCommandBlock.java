package com.futureold.mixins.early;

import net.minecraft.block.BlockCommandBlock;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The command block faces its placer; facing in meta bits 1-3 as side xor 1, bit 0 is "triggered". */
@Mixin(BlockCommandBlock.class)
public abstract class MixinBlockCommandBlock {

    @Inject(method = "onBlockPlacedBy", at = @At("TAIL"))
    private void futureold$facing(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack,
        CallbackInfo ci) {
        int facing = BlockPistonBase.determineOrientation(world, x, y, z, placer);
        int meta = world.getBlockMetadata(x, y, z) & 1 | (facing ^ 1) << 1;
        world.setBlockMetadataWithNotify(x, y, z, meta, 2);
    }
}
