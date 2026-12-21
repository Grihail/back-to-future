package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.advancement.Triggers;

/** Fires item_used_on_block when using an item on a block actually did something. */
@Mixin(ItemInWorldManager.class)
public abstract class MixinItemInWorldManagerAdvancements {

    @Unique
    private ItemStack futureold$used;

    @Inject(method = "activateBlockOrUseItem", at = @At("HEAD"))
    private void futureold$before(EntityPlayer player, World world, ItemStack stack, int x, int y, int z, int side,
        float hx, float hy, float hz, CallbackInfoReturnable<Boolean> cir) {
        this.futureold$used = stack == null ? null : stack.copy();
    }

    @Inject(method = "activateBlockOrUseItem", at = @At("RETURN"))
    private void futureold$after(EntityPlayer player, World world, ItemStack stack, int x, int y, int z, int side,
        float hx, float hy, float hz, CallbackInfoReturnable<Boolean> cir) {
        ItemStack used = this.futureold$used;
        this.futureold$used = null;
        if (cir.getReturnValueZ()) {
            Triggers.itemOnBlock(player, "item_used_on_block", world, x, y, z, used);
        }
    }
}
