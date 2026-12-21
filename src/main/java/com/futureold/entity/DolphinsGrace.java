package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Dolphin's Grace: lowers water drag to 0.96 for swimming. */
public final class DolphinsGrace extends Potion {

    public static Potion GRACE;

    private DolphinsGrace(int id) {
        super(id, false, 8954814);
        setPotionName("potion." + FutureOld.MOD_ID + ".dolphins_grace");
    }

    /** Registers the effect (pre-init, after the breath of the nautilus). */
    public static void register() {
        int id = FixedIds.potion("dolphins_grace");
        if (id >= 0) {
            GRACE = FixedIds.made("dolphins_grace", new DolphinsGrace(id));
        }
    }

    public static boolean has(EntityLivingBase e) {
        return GRACE != null && e.isPotionActive(GRACE);
    }

    /** MobEffectInstance(DOLPHINS_GRACE, duration). */
    public static void give(EntityLivingBase e, int duration) {
        if (GRACE != null) {
            e.addPotionEffect(new PotionEffect(GRACE.id, duration, 0));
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
            .bindTexture(new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/dolphins_grace.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
