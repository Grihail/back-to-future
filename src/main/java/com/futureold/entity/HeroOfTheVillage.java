package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's hero of the village (MobEffects.HERO_OF_THE_VILLAGE: beneficial, color 4521796), which 1.7.10 lacks: a
 * villager's prices are lower for a hero (Villager.updateSpecialPrices: 0.3 and 0.0625 a level above I of the first
 * cost, at least 1: entity/Villagers) and villagers throw a hero gifts (VillagerAi.GiveGiftToHero). A raid won gives it
 * to the raid's heroes for 40 minutes, of the raid's level (entity/Raid). Its id (FixedIds) is the first free one from 26 (after
 * the mod's others); its icon is 26.3's sprite.
 */
public final class HeroOfTheVillage extends Potion {

    public static Potion HERO;

    private HeroOfTheVillage(int id) {
        super(id, false, 4521796);
        setPotionName("potion." + FutureOld.MOD_ID + ".hero_of_the_village");
    }

    /** Registers the effect (pre-init). */
    public static void register() {
        int id = FixedIds.potion("hero_of_the_village");
        if (id >= 0) {
            HERO = FixedIds.made("hero_of_the_village", new HeroOfTheVillage(id));
        }
    }

    public static boolean isHero(EntityLivingBase e) {
        return HERO != null && e.isPotionActive(HERO);
    }

    /** The effect's level (amplifier), or -1. */
    public static int amplifier(EntityLivingBase e) {
        PotionEffect p = HERO == null ? null : e.getActivePotionEffect(HERO);
        return p == null ? -1 : p.getAmplifier();
    }

    @Override
    public boolean hasStatusIcon() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderInventoryEffect(int x, int y, PotionEffect effect, net.minecraft.client.Minecraft mc) {
        mc.getTextureManager()
            .bindTexture(
                new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/hero_of_the_village.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
