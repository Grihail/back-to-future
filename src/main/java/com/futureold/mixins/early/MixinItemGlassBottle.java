package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemGlassBottle;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.EntityAreaEffectCloud;
import com.futureold.item.ModItems;

/** A bottle near a dragon breath cloud fills with dragon's breath. */
@Mixin(ItemGlassBottle.class)
public abstract class MixinItemGlassBottle {

    @Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true)
    private void futureold$dragonBreath(ItemStack stack, World world, EntityPlayer player,
        CallbackInfoReturnable<ItemStack> cir) {
        if (world.isRemote) {
            return;
        }
        for (Object o : world
            .getEntitiesWithinAABB(EntityAreaEffectCloud.class, player.boundingBox.expand(2.0D, 2.0D, 2.0D))) {
            EntityAreaEffectCloud cloud = (EntityAreaEffectCloud) o;
            if (cloud.isEntityAlive() && cloud.ownedByDragon()) {
                cloud.setRadius(cloud.getRadius() - 0.5F);
                world.playSoundEffect(
                    player.posX,
                    player.posY,
                    player.posZ,
                    com.futureold.FutureOld.MOD_ID + ":item.bottle.fill_dragonbreath",
                    1.0F,
                    1.0F);
                cir.setReturnValue(filled(stack, player, ModItems.stack("dragon_breath", 1)));
                return;
            }
        }
    }

    /** ItemUtils.createFilledResult: one bottle less, the new item given (in creative, only if the player has none). */
    private static ItemStack filled(ItemStack stack, EntityPlayer player, ItemStack into) {
        if (player.capabilities.isCreativeMode) {
            if (!player.inventory.hasItemStack(into)) {
                player.inventory.addItemStackToInventory(into);
            }
            return stack;
        }
        if (--stack.stackSize <= 0) {
            return into;
        }
        if (!player.inventory.addItemStackToInventory(into)) {
            player.dropPlayerItemWithRandomChoice(into, false);
        }
        return stack;
    }
}
