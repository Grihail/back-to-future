package com.futureold.mixins.early;

import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemEnderPearl;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;

/** Ender pearls can be thrown in creative and have a 1 s cooldown. */
@Mixin(ItemEnderPearl.class)
public abstract class MixinItemEnderPearl {

    private static final String FUTUREOLD$COOLDOWN = FutureOld.MOD_ID + ":ender_pearl_cooldown";

    @Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true)
    private void futureold$use(ItemStack stack, World world, EntityPlayer player,
        CallbackInfoReturnable<ItemStack> cir) {
        cir.setReturnValue(stack);
        long now = world.getTotalWorldTime();
        if (now < player.getEntityData()
            .getLong(FUTUREOLD$COOLDOWN)) {
            return;
        }
        player.getEntityData()
            .setLong(FUTUREOLD$COOLDOWN, now + 20);
        world.playSoundAtEntity(player, FutureOld.MOD_ID + ":entity.ender_pearl.throw", 0.5F, 0.4F / (world.rand.nextFloat() * 0.4F + 0.8F));
        if (!world.isRemote) {
            world.spawnEntityInWorld(new EntityEnderPearl(world, player));
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
    }
}
