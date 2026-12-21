package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFirework;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Elytra;

/** Firework on a block fires the mod's rocket; while gliding it boosts the player instead. */
@Mixin(ItemFirework.class)
public abstract class MixinItemFirework extends Item {

    @Inject(method = "onItemUse", at = @At("HEAD"), cancellable = true)
    private void futureold$notWhileGliding(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        int side, float hitX, float hitY, float hitZ, CallbackInfoReturnable<Boolean> cir) {
        if (Elytra.isFlying(player)) {
            cir.setReturnValue(false);
            return;
        }
        if (!world.isRemote) {
            double[] off = { 0, 0, 0 };
            int[][] dirs = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
            if (side >= 0 && side < 6) {
                off = new double[] { dirs[side][0] * 0.15D, dirs[side][1] * 0.15D, dirs[side][2] * 0.15D };
            }
            world.spawnEntityInWorld(
                new com.futureold.entity.EntityModFirework(
                    world,
                    x + hitX + off[0],
                    y + hitY + off[1],
                    z + hitZ + off[2],
                    stack,
                    player));
            if (!player.capabilities.isCreativeMode) {
                stack.stackSize--;
            }
        }
        cir.setReturnValue(true);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        return Elytra.useRocket(stack, world, player);
    }
}
