package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ChunkCoordinates;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;
import com.futureold.block.BlockStrawBed;
import com.futureold.block.RespawnAnchors;
import com.futureold.entity.Shields;
import com.futureold.item.ItemBundle;
import com.futureold.item.ItemHoneyBottle;

/**
 * The honey bottle sounds as 26.3's when drunk (1.7.10 plays random.drink for every drink). A bed spawn set (a bed,
 * /spawnpoint) replaces the respawn anchor's point, as 26.3 keeps one respawn point (block/RespawnAnchors). A bundle
 * being emptied stays in use when its stack is replaced by the server's copy (26.3's LivingEntity.updatingUsingItem
 * keeps using the same item; 1.7.10 stops when the stack is another object). The straw bed (block/BlockStrawBed):
 * one lies in it lower (getSleepHeight), and its sleeper's waking (LivingEntity.stopSleeping: onStopSleeping) takes it
 * away and sets no spawn point (its rule's can_set_spawn never; the anchor stays). A hit of no damage from a weapon of
 * knocks_back_players_even_with_zero_damage (a snowball, Shields.knocksBackPlayers) still hurts the player, so it
 * knocks them back (26.4's Player.hurtServer; 1.7.10 gave up on any hit of 0).
 */
@Mixin(EntityPlayer.class)
public abstract class MixinEntityPlayer {

    @Shadow
    private ItemStack itemInUse;

    @Shadow
    public InventoryPlayer inventory;

    @Redirect(
        method = "updateItemUse",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;playSound(Ljava/lang/String;FF)V"))
    private void futureold$drinkSound(EntityPlayer self, String sound, float volume, float pitch) {
        ItemStack using = this.itemInUse; // getItemInUse() is client-only
        if (using != null && using.getItem() instanceof ItemHoneyBottle) {
            sound = FutureOld.MOD_ID + ":item.honey_bottle.drink";
        }
        self.playSound(sound, volume, pitch);
    }

    @Inject(method = "onUpdate", at = @At("HEAD"))
    private void futureold$sameBundle(CallbackInfo ci) {
        // a crossbow too: charged, the server sends its new stack, and the client let go of it, so the held key shot it
        // and charged it again and again
        if (this.itemInUse != null && (this.itemInUse.getItem() instanceof ItemBundle
            || this.itemInUse.getItem() instanceof com.futureold.item.ItemCrossbow)) {
            ItemStack held = this.inventory.getCurrentItem();
            if (held != null && held != this.itemInUse && held.getItem() == this.itemInUse.getItem()) {
                this.itemInUse = held;
            }
        }
    }

    /** attackEntityFrom's source knocks back with no damage (from its head to its check of 0). */
    @Unique
    private boolean futureold$zeroKnock;

    @Inject(method = "attackEntityFrom", at = @At("HEAD"))
    private void futureold$zeroKnockSource(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        this.futureold$zeroKnock = Shields.knocksBackPlayers(source);
    }

    /** The third 0 of attackEntityFrom is its "amount == 0: return false" (after the health's and peaceful's). */
    @ModifyConstant(method = "attackEntityFrom", constant = @Constant(floatValue = 0.0F, ordinal = 2))
    private float futureold$zeroKnock(float zero) {
        return this.futureold$zeroKnock ? -1.0F : zero;
    }

    /** Waking up from a straw bed (wakeUpPlayer, from its head to its return). */
    @Unique
    private boolean futureold$strawBed;

    @Inject(method = "setSpawnChunk(Lnet/minecraft/util/ChunkCoordinates;Z)V", at = @At("HEAD"), cancellable = true)
    private void futureold$bedSpawn(ChunkCoordinates at, boolean forced, CallbackInfo ci) {
        if (this.futureold$strawBed) {
            ci.cancel();
            return;
        }
        if (at != null) {
            RespawnAnchors.forget((EntityPlayer) (Object) this);
        }
    }

    @Inject(
        method = "setSpawnChunk(Lnet/minecraft/util/ChunkCoordinates;ZI)V",
        at = @At("HEAD"),
        remap = false,
        cancellable = true)
    private void futureold$bedSpawnIn(ChunkCoordinates at, boolean forced, int dimension, CallbackInfo ci) {
        if (this.futureold$strawBed) {
            ci.cancel();
            return;
        }
        if (at != null) {
            RespawnAnchors.forget((EntityPlayer) (Object) this);
        }
    }

    @Inject(method = "wakeUpPlayer", at = @At("HEAD"))
    private void futureold$wakeInStraw(boolean immediately, boolean updateWorld, boolean setSpawn, CallbackInfo ci) {
        EntityPlayer self = (EntityPlayer) (Object) this;
        ChunkCoordinates p = self.playerLocation;
        this.futureold$strawBed = p != null
            && self.worldObj.getBlock(p.posX, p.posY, p.posZ) instanceof BlockStrawBed;
    }

    @Inject(method = "wakeUpPlayer", at = @At("RETURN"))
    private void futureold$leaveStraw(boolean immediately, boolean updateWorld, boolean setSpawn, CallbackInfo ci) {
        if (!this.futureold$strawBed) {
            return;
        }
        this.futureold$strawBed = false;
        EntityPlayer self = (EntityPlayer) (Object) this;
        ChunkCoordinates p = self.playerLocation;
        if (!self.worldObj.isRemote && p != null) {
            BlockStrawBed.left(self.worldObj, p.posX, p.posY, p.posZ);
        }
    }

    @Inject(method = "sleepInBedAt", at = @At("RETURN"))
    private void futureold$lowStraw(int x, int y, int z, CallbackInfoReturnable<EntityPlayer.EnumStatus> cir) {
        EntityPlayer self = (EntityPlayer) (Object) this;
        if (cir.getReturnValue() == EntityPlayer.EnumStatus.OK
            && self.worldObj.getBlock(x, y, z) instanceof BlockStrawBed) {
            self.setPosition(self.posX, self.posY - BlockStrawBed.SLEEP_LOWER, self.posZ);
        }
    }
}
