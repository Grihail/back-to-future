package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.EntityGlowItemFrame;

/** Item frame sounds, plus the glow item frame's own sounds and drop. */
@Mixin(EntityItemFrame.class)
public abstract class MixinEntityItemFrame {

    private void futureold$play(String sound) {
        Entity self = (Entity) (Object) this;
        if (!self.worldObj.isRemote) {
            self.playSound(EntityGlowItemFrame.sound(self, sound), 1.0F, 1.0F);
        }
    }

    @Inject(method = "onBroken", at = @At("HEAD"))
    private void futureold$broken(Entity breaker, CallbackInfo ci) {
        futureold$play("break");
    }

    @Inject(method = "attackEntityFrom", at = @At("HEAD"))
    private void futureold$hit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        EntityItemFrame self = (EntityItemFrame) (Object) this;
        if (!self.isEntityInvulnerable() && !self.isDead && self.getDisplayedItem() != null) {
            futureold$play("remove_item");
        }
    }

    @Inject(method = "interactFirst", at = @At("HEAD"))
    private void futureold$use(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        EntityItemFrame self = (EntityItemFrame) (Object) this;
        if (self.getDisplayedItem() != null) {
            futureold$play("rotate_item");
        } else if (player.getHeldItem() != null) {
            futureold$play("add_item");
        }
    }

    /** An explorer map (item/ItemExplorerMap) taken out of the frame loses the frame's mark, as a filled map. */
    @Redirect(
        method = "removeFrameFromMap",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;getItem()Lnet/minecraft/item/Item;", ordinal = 0))
    private Item futureold$explorerMapAsMap(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof com.futureold.item.ItemExplorerMap ? net.minecraft.init.Items.filled_map : item;
    }

    /** func_146065_b's dropped frame: ItemFrame.getFrameItemStack. */
    @Redirect(
        method = "func_146065_b",
        at = @At(value = "NEW", target = "(Lnet/minecraft/item/Item;)Lnet/minecraft/item/ItemStack;"))
    private ItemStack futureold$frameItem(Item item) {
        return EntityGlowItemFrame.frameItem((Entity) (Object) this);
    }
}
