package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's breath of the nautilus (MobEffects.BREATH_OF_THE_NAUTILUS: beneficial, color 65518), which 1.7.10 lacks: a
 * nautilus gives it to its rider. Under water its holder's air neither runs out (MobEffectUtil.hasWaterBreathing:
 * MixinEntityLivingBase.decreaseAirSupply) nor fills (shouldEffectsRefillAirsupply), as 1.7.10's water breathing
 * keeps it. Its id (FixedIds) is the first free one after darkness's; its icon is 26.3's sprite.
 */
public final class BreathOfTheNautilus extends Potion {

    public static Potion BREATH;

    private BreathOfTheNautilus(int id) {
        super(id, false, 65518);
        setPotionName("potion." + FutureOld.MOD_ID + ".breath_of_the_nautilus");
    }

    /** Registers the effect (pre-init, after darkness). */
    public static void register() {
        int id = FixedIds.potion("breath_of_the_nautilus");
        if (id >= 0) {
            BREATH = FixedIds.made("breath_of_the_nautilus", new BreathOfTheNautilus(id));
        }
    }

    public static boolean has(EntityLivingBase e) {
        return BREATH != null && e.isPotionActive(BREATH);
    }

    /** MobEffectInstance(BREATH_OF_THE_NAUTILUS, duration, 0, ambient, visible, showIcon). */
    public static void give(EntityLivingBase e, int duration) {
        if (BREATH != null) {
            e.addPotionEffect(new PotionEffect(BREATH.id, duration, 0, true));
        }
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
                new net.minecraft.util.ResourceLocation(
                    FutureOld.MOD_ID,
                    "textures/mob_effect/breath_of_the_nautilus.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
