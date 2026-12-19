package com.futureold.mixins.late;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NEI's plain spawner item names no mob in its tooltip ({@link MixinNEIItemMobSpawner}); client only. */
@Mixin(targets = "codechicken.nei.ItemMobSpawner")
public abstract class MixinNEIItemMobSpawnerClient {

    @Inject(method = "addInformation", at = @At("HEAD"), cancellable = true)
    private void futureold$noMob(ItemStack stack, EntityPlayer player, List<String> lines, boolean advanced,
        CallbackInfo ci) {
        if (stack.getItemDamage() == 0) {
            ci.cancel();
        }
    }
}
