package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.potion.PotionEffect;

/** Turns one mob into another in its place, copying position, equipment, effects, name and so on. */
public final class Conversion {

    private Conversion() {}

    /** The equipment's drop chances are set by the old one (its own protected field). */
    public interface DropChances {

        float dropChance(int slot);
    }

    public static void single(EntityLiving from, EntityLiving to, boolean keepEquipment) {
        if (from.isDead) {
            return;
        }
        Entity rootPassenger = from.riddenByEntity;
        to.setLocationAndAngles(from.posX, from.posY, from.posZ, from.rotationYaw, from.rotationPitch);
        to.motionX = from.motionX;
        to.motionY = from.motionY;
        to.motionZ = from.motionZ;
        if (keepEquipment) {
            for (int slot = 0; slot < 5; slot++) {
                if (from.getEquipmentInSlot(slot) != null) {
                    to.setCurrentItemOrArmor(slot, from.getEquipmentInSlot(slot));
                    from.setCurrentItemOrArmor(slot, null);
                    if (from instanceof DropChances) {
                        to.setEquipmentDropChance(slot, ((DropChances) from).dropChance(slot));
                    }
                }
            }
        }
        to.fallDistance = from.fallDistance;
        to.hurtTime = from.hurtTime;
        to.renderYawOffset = from.renderYawOffset;
        to.rotationYawHead = from.rotationYawHead;
        to.onGround = from.onGround;
        Entity leashHolder = from.getLeashedToEntity();
        if (leashHolder != null) {
            from.clearLeashed(false, false);
            to.setLeashedToEntity(leashHolder, false);
        }
        // convertCommon
        to.setAbsorptionAmount(from.getAbsorptionAmount());
        for (Object o : from.getActivePotionEffects()) {
            to.addPotionEffect(new PotionEffect((PotionEffect) o));
        }
        if (from.isChild()) {
            if (to instanceof EntityZoglin) {
                ((EntityZoglin) to).setBaby(true);
            } else if (to instanceof EntityModZombie) {
                ((EntityModZombie) to).setBaby(true);
            } else if (to instanceof net.minecraft.entity.monster.EntityZombie) {
                ((net.minecraft.entity.monster.EntityZombie) to).setChild(true);
            }
        }
        if (from instanceof net.minecraft.entity.EntityAgeable && to instanceof net.minecraft.entity.EntityAgeable) {
            ((net.minecraft.entity.EntityAgeable) to).setGrowingAge(((net.minecraft.entity.EntityAgeable) from).getGrowingAge());
        }
        if (from.isNoDespawnRequired()) {
            to.func_110163_bv();
        }
        if (from.hasCustomNameTag()) {
            to.setCustomNameTag(from.getCustomNameTag());
        }
        to.setAlwaysRenderNameTag(from.getAlwaysRenderNameTag());
        to.hurtResistantTime = from.hurtResistantTime;
        to.timeUntilPortal = from.timeUntilPortal;
        from.worldObj.spawnEntityInWorld(to);
        if (rootPassenger != null) {
            rootPassenger.mountEntity(null);
            rootPassenger.mountEntity(to);
        }
        Entity vehicle = from.ridingEntity;
        if (vehicle != null) {
            from.mountEntity(null);
            to.mountEntity(vehicle);
        }
        from.setDead();
    }
}
