package com.futureold.entity;

import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.event.entity.player.PlayerEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Mining fatigue by 26.3's formula: speed times 0.3 to the power of the level. */
public final class MiningFatigue {

    @SubscribeEvent
    public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        PotionEffect effect = event.entityPlayer.getActivePotionEffect(Potion.digSlowdown);
        if (effect == null) {
            return;
        }
        int amplifier = effect.getAmplifier();
        float old = 1.0F - (amplifier + 1) * 0.2F;
        if (old > 0.0F) {
            event.newSpeed = event.newSpeed / old * (float) Math.pow(0.3D, amplifier + 1);
        }
    }
}
