package com.futureold.mixins.early;

import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.EntityAreaEffectCloud;
import com.futureold.entity.PotionEffects26;

/** A creeper leaves a cloud of its effects on exploding, and a fire charge ignites it. */
@Mixin(EntityCreeper.class)
public abstract class MixinEntityCreeper {

    @Inject(method = "func_146077_cc", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/monster/EntityCreeper;setDead()V"))
    private void futureold$explode(CallbackInfo ci) {
        EntityCreeper self = (EntityCreeper) (Object) this;
        java.util.Collection<?> effects = self.getActivePotionEffects();
        if (!effects.isEmpty()) {
            EntityAreaEffectCloud cloud = new EntityAreaEffectCloud(self.worldObj, self.posX, self.posY, self.posZ);
            cloud.setRadius(2.5F);
            cloud.setRadiusOnUse(-0.5F);
            cloud.setWaitTime(10);
            cloud.setDuration(300);
            cloud.setPotionDurationScale(0.25F);
            cloud.setRadiusPerTick(-2.5F / 300);
            for (Object o : effects) {
                cloud.addEffect(new PotionEffect((PotionEffect) o));
            }
            self.worldObj.spawnEntityInWorld(cloud);
        }
        PotionEffects26.onKilled(self);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$fireCharge(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack == null || stack.getItem() != Items.fire_charge) {
            return;
        }
        EntityCreeper self = (EntityCreeper) (Object) this;
        self.worldObj.playSoundAtEntity(self, com.futureold.FutureOld.MOD_ID + ":item.firecharge.use", 1.0F, self.getRNG().nextFloat() * 0.4F + 0.8F);
        player.swingItem();
        if (!self.worldObj.isRemote) {
            self.func_146079_cb();
            if (!player.capabilities.isCreativeMode && --stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
        cir.setReturnValue(true);
    }
}
