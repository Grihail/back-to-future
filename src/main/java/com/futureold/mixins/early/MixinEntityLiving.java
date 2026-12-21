package com.futureold.mixins.early;

import java.util.Random;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ModItems;

/** Leash rules (no angry wolves, dying mobs drop leads, empty knots go) and 26.3's six armor tiers. */
@Mixin(EntityLiving.class)
public abstract class MixinEntityLiving {

    /** Gives spawning chickens, pigs, cows and wolves their 26.3 variants. */
    @Inject(method = "onSpawnWithEgg", at = @At("RETURN"), cancellable = true)
    private void futureold$variants(net.minecraft.entity.IEntityLivingData data,
        CallbackInfoReturnable<net.minecraft.entity.IEntityLivingData> cir) {
        if ((Object) this instanceof net.minecraft.entity.passive.EntityChicken) {
            com.futureold.entity.Chickens.finalizeSpawn((net.minecraft.entity.passive.EntityChicken) (Object) this);
        } else if ((Object) this instanceof net.minecraft.entity.passive.EntityPig) {
            com.futureold.entity.Pigs.finalizeSpawn((net.minecraft.entity.passive.EntityPig) (Object) this);
        } else if ((Object) this instanceof net.minecraft.entity.passive.EntityCow) {
            // a cow's (entity/Cows; a mooshroom, a cow in 1.7.10, has none)
            com.futureold.entity.Cows.finalizeSpawn((net.minecraft.entity.passive.EntityCow) (Object) this);
        } else if ((Object) this instanceof EntityWolf) {
            cir.setReturnValue(com.futureold.entity.Wolves.finalizeSpawn((EntityWolf) (Object) this, cir.getReturnValue()));
        }
    }


    @Inject(method = "allowLeashing", at = @At("HEAD"), cancellable = true)
    private void futureold$angryWolf(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof EntityWolf && ((EntityWolf) (Object) this).isAngry()) {
            cir.setReturnValue(false);
        }
    }

    /** The holder a leash is being taken off (clearLeashed). */
    @org.spongepowered.asm.mixin.Unique
    private net.minecraft.entity.Entity futureold$oldHolder;

    /** A dying leashed mob drops its lead; one tied to a happy ghast tells it. */
    @Inject(method = "updateLeashedState", at = @At("HEAD"))
    private void futureold$dyingDropsLead(CallbackInfo ci) {
        EntityLiving self = (EntityLiving) (Object) this;
        if (self.getLeashed() && self.getHealth() <= 0.0F) {
            self.clearLeashed(true, true);
        }
        if (self.getLeashed() && !self.worldObj.isRemote
            && self.getLeashedToEntity() instanceof com.futureold.entity.EntityHappyGhast) {
            ((com.futureold.entity.EntityHappyGhast) self.getLeashedToEntity()).notifyLeashHolder(self);
        }
    }

    @Inject(method = "clearLeashed", at = @At("HEAD"))
    private void futureold$leashOff(boolean sendPacket, boolean dropLead, CallbackInfo ci) {
        this.futureold$oldHolder = ((EntityLiving) (Object) this).getLeashedToEntity();
    }

    /** LeashFenceKnotEntity.notifyLeasheeRemoved: a knot holding nothing more is gone. */
    @Inject(method = "clearLeashed", at = @At("RETURN"))
    private void futureold$knotFreed(boolean sendPacket, boolean dropLead, CallbackInfo ci) {
        net.minecraft.entity.Entity old = this.futureold$oldHolder;
        this.futureold$oldHolder = null;
        if (old instanceof net.minecraft.entity.EntityLeashKnot) {
            com.futureold.entity.EntityFenceRope
                .knotReleased((net.minecraft.entity.EntityLeashKnot) old, (EntityLiving) (Object) this);
        }
    }

    @Inject(method = "addRandomArmor", at = @At("HEAD"), cancellable = true)
    private void futureold$armorTiers(CallbackInfo ci) {
        EntityLiving mob = (EntityLiving) (Object) this;
        World world = mob.worldObj;
        Random random = mob.getRNG();
        ci.cancel();
        if (random.nextFloat() >= 0.15F * world.func_147462_b(mob.posX, mob.posY, mob.posZ)) {
            return;
        }
        int tier = random.nextInt(3);
        for (int i = 1; i <= 3; i++) {
            if (random.nextFloat() < 0.1087F) {
                tier++;
            }
        }
        float partial = world.difficultySetting == EnumDifficulty.HARD ? 0.1F : 0.25F;
        // Head (slot 4) to feet (slot 1)
        for (int slot = 4; slot >= 1; slot--) {
            if (slot < 4 && random.nextFloat() < partial) {
                break;
            }
            if (mob.getEquipmentInSlot(slot) == null) {
                ItemStack armor = armor(slot, tier);
                if (armor != null) {
                    mob.setCurrentItemOrArmor(slot, armor);
                }
            }
        }
    }

    /** Mob.getEquipmentForSlot: copper is tier 1, vanilla's tiers come after it. */
    private static ItemStack armor(int slot, int tier) {
        if (tier == 1) {
            return ModItems.stack("copper_" + new String[] { "boots", "leggings", "chestplate", "helmet" }[slot - 1], 1);
        }
        Item item = EntityLiving.getArmorItemForSlot(slot, tier == 0 ? 0 : tier - 1);
        return item == null ? null : new ItemStack(item);
    }

    /** Mob.dropCustomDeathLoot: equipment with Curse of Vanishing is never dropped (item/ModEnchantments). */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "dropEquipment",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLiving;getEquipmentInSlot(I)Lnet/minecraft/item/ItemStack;"))
    private ItemStack futureold$noVanishingDrop(EntityLiving self, int slot) {
        return com.futureold.item.ModEnchantments.droppedEquipment(self, slot);
    }
}
