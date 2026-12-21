package com.futureold.item;

import java.util.Map;

import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionHelper;

import cpw.mods.fml.relauncher.ReflectionHelper;

/** Potion of leaping brewed from a rabbit's foot, using 1.7.10's potion bits. */
public final class RabbitFoot {

    /** The foot's change of a potion's bits (1.8's rabbitFootEffect). */
    public static final String EFFECT = "+0+1-2+3&4-4+13";

    private RabbitFoot() {}

    /** Call in pre-init: jump boost is the potion of bits 11 (1.8's requirement), with levels. */
    @SuppressWarnings("unchecked")
    public static void register() {
        Map<Integer, String> requirements = ReflectionHelper
            .getPrivateValue(PotionHelper.class, null, "potionRequirements", "field_77927_l");
        Map<Integer, String> amplifiers = ReflectionHelper
            .getPrivateValue(PotionHelper.class, null, "potionAmplifiers", "field_77928_m");
        requirements.put(Potion.jump.getId(), "0 & 1 & !2 & 3 & 3+6");
        amplifiers.put(Potion.jump.getId(), "5");
    }
}
