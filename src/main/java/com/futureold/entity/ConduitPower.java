package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Conduit power: water breathing, haste and underwater night vision. */
public final class ConduitPower extends Potion {

    public static Potion POWER;

    private ConduitPower(int id) {
        super(id, false, 1950417);
        setPotionName("potion." + FutureOld.MOD_ID + ".conduit_power");
    }

    /** Registers the effect (pre-init, after dolphin's grace). */
    public static void register() {
        int id = FixedIds.potion("conduit_power");
        if (id >= 0) {
            POWER = FixedIds.made("conduit_power", new ConduitPower(id));
        }
    }

    public static boolean has(EntityLivingBase e) {
        return POWER != null && e.isPotionActive(POWER);
    }

    /** MobEffectInstance(CONDUIT_POWER, duration, 0, ambient true, visible true). */
    public static void give(EntityLivingBase e, int duration) {
        if (POWER != null) {
            e.addPotionEffect(new PotionEffect(POWER.id, duration, 0, true));
        }
    }

    /** MobEffectUtil.getDigSpeedAmplification: the greater level of haste and conduit power (-1: neither). */
    public static int digSpeedAmplification(EntityLivingBase e) {
        PotionEffect haste = e.getActivePotionEffect(Potion.digSpeed);
        PotionEffect power = POWER != null ? e.getActivePotionEffect(POWER) : null;
        return Math.max(haste != null ? haste.getAmplifier() : -1, power != null ? power.getAmplifier() : -1);
    }

    /** Uses the greater of haste and conduit power for dig speed. */
    public static final class BreakSpeed {

        @SubscribeEvent
        public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
            EntityLivingBase p = event.entityPlayer;
            if (!has(p)) {
                return;
            }
            PotionEffect haste = p.getActivePotionEffect(Potion.digSpeed);
            int hasteLevel = haste != null ? haste.getAmplifier() : -1;
            int level = digSpeedAmplification(p);
            if (level > hasteLevel) {
                float old = hasteLevel >= 0 ? 1.0F + (hasteLevel + 1) * 0.2F : 1.0F;
                event.newSpeed = event.newSpeed / old * (1.0F + (level + 1) * 0.2F);
            }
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
            .bindTexture(new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/conduit_power.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
