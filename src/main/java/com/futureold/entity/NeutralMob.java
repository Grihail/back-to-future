package com.futureold.entity;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Persistent anger for a ported mob: end time and target, saved; dead players are forgiven. */
public interface NeutralMob {

    long NO_ANGER_END_TIME = -1L;

    long getPersistentAngerEndTime();

    void setPersistentAngerEndTime(long endTime);

    EntityReference getPersistentAngerTarget();

    void setPersistentAngerTarget(EntityReference target);

    /** startPersistentAngerTimer: the mob's anger time from now. */
    void startPersistentAngerTimer();

    default EntityLiving neutralMob() {
        return (EntityLiving) this;
    }

    default void setTimeToRemainAngry(long remainingTime) {
        setPersistentAngerEndTime(neutralMob().worldObj.getTotalWorldTime() + remainingTime);
    }

    default void addPersistentAngerSaveData(NBTTagCompound tag) {
        tag.setLong("anger_end_time", getPersistentAngerEndTime());
        EntityReference.store(getPersistentAngerTarget(), tag, "angry_at");
    }

    /** readPersistentAngerSaveData: on the server the target is whom it is angry at, if found. */
    default void readPersistentAngerSaveData(NBTTagCompound tag) {
        if (tag.hasKey("anger_end_time")) {
            setPersistentAngerEndTime(tag.getLong("anger_end_time"));
        } else if (tag.hasKey("AngerTime")) {
            setTimeToRemainAngry(tag.getInteger("AngerTime"));
        } else {
            setPersistentAngerEndTime(NO_ANGER_END_TIME);
        }
        EntityLiving mob = neutralMob();
        if (mob.worldObj != null && !mob.worldObj.isRemote) {
            setPersistentAngerTarget(EntityReference.read(tag, "angry_at"));
            ((AiMob) mob).ai()
                .setTarget(EntityReference.get(getPersistentAngerTarget(), mob.worldObj));
        }
    }

    /** Keeps the anger on its target, calming when the target dies, time runs out, or in creative and peaceful. */
    default void updatePersistentAnger(boolean stayAngryIfTargetPresent) {
        EntityLiving mob = neutralMob();
        EntityLivingBase previousTarget = mob.getAttackTarget();
        EntityReference persistentAngerTarget = getPersistentAngerTarget();
        if (previousTarget != null && previousTarget.getHealth() <= 0.0F
            && matches(persistentAngerTarget, previousTarget)
            && previousTarget instanceof EntityLiving) {
            stopBeingAngry();
            return;
        }
        EntityLivingBase target = ((AiMob) mob).ai()
            .getTarget();
        if (target != null) {
            boolean newTarget = persistentAngerTarget == null || !matches(persistentAngerTarget, target);
            if (newTarget) {
                setPersistentAngerTarget(EntityReference.of(target));
            }
            if (newTarget || stayAngryIfTargetPresent) {
                startPersistentAngerTimer();
            }
        }
        if (persistentAngerTarget != null && !isAngry()
            && (target == null || !isValidPlayerTarget(target) || !stayAngryIfTargetPresent)) {
            stopBeingAngry();
        }
        EntityLivingBase angry = EntityReference.get(persistentAngerTarget, mob.worldObj);
        if (angry instanceof EntityPlayer && (com.futureold.spectator.Spectators.creativeOrSpectator((EntityPlayer) angry)
            || mob.worldObj.difficultySetting == EnumDifficulty.PEACEFUL)) {
            stopBeingAngry();
        }
    }

    static boolean isValidPlayerTarget(EntityLivingBase target) {
        return target instanceof EntityPlayer && !com.futureold.spectator.Spectators.creativeOrSpectator((EntityPlayer) target)
            && target.worldObj.difficultySetting != EnumDifficulty.PEACEFUL;
    }

    static boolean matches(EntityReference ref, EntityLivingBase e) {
        return ref != null && ref.id()
            .equals(e.getUniqueID());
    }

    /** isAngryAt: one it may attack that it is angry at (no universal anger). */
    default boolean isAngryAt(EntityLivingBase entity) {
        return Goals.canAttack(entity) && matches(getPersistentAngerTarget(), entity);
    }

    default boolean isAngry() {
        long endTime = getPersistentAngerEndTime();
        return endTime > 0L && endTime - neutralMob().worldObj.getTotalWorldTime() > 0L;
    }

    /** playerDied with forgiveDeadPlayers: not angry at that player any more. */
    default void playerDied(EntityPlayer player) {
        if (matches(getPersistentAngerTarget(), player)) {
            stopBeingAngry();
        }
    }

    default void stopBeingAngry() {
        EntityLiving mob = neutralMob();
        mob.setRevengeTarget(null);
        setPersistentAngerTarget(null);
        ((AiMob) mob).ai()
            .setTarget(null);
        setPersistentAngerEndTime(NO_ANGER_END_TIME);
    }

    /** ServerPlayer.tellNeutralMobsThatIDied: the neutral mobs within 32 (10 up and down) of its block. */
    final class Events {

        @SubscribeEvent
        public void onDeath(LivingDeathEvent event) {
            if (!(event.entityLiving instanceof EntityPlayer) || event.entityLiving.worldObj.isRemote) {
                return;
            }
            EntityPlayer player = (EntityPlayer) event.entityLiving;
            double x = Math.floor(player.posX);
            double y = Math.floor(player.posY);
            double z = Math.floor(player.posZ);
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D)
                .expand(32.0D, 10.0D, 32.0D);
            for (Object o : player.worldObj.getEntitiesWithinAABB(EntityLiving.class, box)) {
                if (o instanceof NeutralMob) {
                    ((NeutralMob) o).playerDied(player);
                }
            }
        }
    }
}
