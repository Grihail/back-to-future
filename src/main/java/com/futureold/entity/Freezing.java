package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** 26.4 freezing effect: freezes like powder snow; touching fire removes it. */
public final class Freezing {

    private Freezing() {}

    /** Under the freezing effect (on a client: its own player's, or a mob's sent by Levitation.sync). */
    public static boolean has(EntityLivingBase e) {
        return PotionEffects26.FREEZING != null && e.isPotionActive(PotionEffects26.FREEZING);
    }

    /** True if the entity is immune to freezing. */
    public static boolean immune(EntityLivingBase e) {
        return EntityTags.is(e, "immune_to_freezing") || e instanceof EntityHorse && ((EntityHorse) e).getHorseType() >= 3;
    }

    /** LivingEntity.canBeAffected: freezing on an immune_to_freezing mob. */
    public static boolean immuneTo(EntityLivingBase e, PotionEffect effect) {
        return PotionEffects26.FREEZING != null && effect.getPotionID() == PotionEffects26.FREEZING.id && immune(e);
    }

    /** Not 26.3: touching fire, the effect goes (on the server: the clients learn of it). */
    public static void touchedFire(EntityLivingBase e) {
        if (!e.worldObj.isRemote && has(e)) {
            e.removePotionEffect(PotionEffects26.FREEZING.id);
        }
    }

    public static final class Events {

        @SubscribeEvent
        public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
            EntityLivingBase e = event.entityLiving;
            if (!has(e)) {
                return;
            }
            if (!e.worldObj.isRemote) {
                if (e.worldObj.func_147470_e(e.boundingBox.contract(0.001D, 0.001D, 0.001D))) {
                    touchedFire(e);
                }
                return;
            }
            // LivingEntity.tickEffects: one of the effects' particles, freezing's one of them
            int bound = e.isInvisible() ? 15 : 4;
            int ambient = e.getDataWatcher()
                .getWatchableObjectByte(8) > 0 ? 5 : 1;
            int effects = Math.max(1, e.getActivePotionEffects()
                .size());
            if (e.getRNG()
                .nextInt(bound * ambient) == 0
                && e.getRNG()
                    .nextInt(effects) == 0) {
                FutureOld.proxy.freezingParticle(
                    e.worldObj,
                    e.posX + (2.0D * e.getRNG()
                        .nextDouble() - 1.0D) * e.width * 0.5D,
                    e.boundingBox.minY + e.height * e.getRNG()
                        .nextDouble(),
                    e.posZ + (2.0D * e.getRNG()
                        .nextDouble() - 1.0D) * e.width * 0.5D);
            }
        }
    }
}
