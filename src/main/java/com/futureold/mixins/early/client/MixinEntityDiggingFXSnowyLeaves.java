package com.futureold.mixins.early.client;

import net.minecraft.block.Block;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.client.SnowyLeaves;

/** Pieces of snowy leaves being hit or broken: the frosted sprite and tint of the block itself. */
@Mixin(EntityDiggingFX.class)
public abstract class MixinEntityDiggingFXSnowyLeaves extends EntityFX {

    private MixinEntityDiggingFXSnowyLeaves(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Redirect(
        method = "applyColourMultiplier",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/Block;colorMultiplier(Lnet/minecraft/world/IBlockAccess;III)I"))
    private int futureold$snowyLeaves(Block block, IBlockAccess world, int x, int y, int z) {
        int color = block.colorMultiplier(world, x, y, z);
        int frost = SnowyLeaves.frost(world, block, x, y, z);
        if (frost <= 0) {
            return color;
        }
        IIcon frosted = SnowyLeaves.frosted(this.particleIcon);
        if (frosted == null) {
            return SnowyLeaves.blend(color, frost);
        }
        setParticleIcon(frosted);
        return SnowyLeaves.blendBright(color, frost);
    }
}
