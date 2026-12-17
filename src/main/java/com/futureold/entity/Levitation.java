package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's levitation effect (MobEffects.LEVITATION: harmful, color 0xCEFFFF), which 1.7.10 lacks: the shulker's
 * bullet gives it. A falling body under it is not pulled down but goes up toward 0.05 a tick a level
 * (LivingEntity.travelInAir: the vertical speed moves a fifth of the way there each tick, MixinEntityLivingBase,
 * and the bee's and the frog's own travel) and does not fall (its fall distance kept at 0); a mob's levitation is
 * sent to the clients that see it, which move it too. Its id (FixedIds) is 1.9's (25), or the first free one if another mod took
 * it;
 * its icon is 26.3's sprite, drawn by the effect itself (1.7.10's icons are one sheet).
 */
public final class Levitation extends Potion {

    /** 1.9's id of levitation. */
    private static final int ID = 25;
    private static final int COLOR = 0xCEFFFF;

    public static Potion LEVITATION;

    private Levitation(int id) {
        super(id, true, COLOR);
        setPotionName("potion." + FutureOld.MOD_ID + ".levitation");
    }

    /** Registers the effect (pre-init: before what is saved in a world is read). */
    public static void register() {
        int id = FixedIds.potion("levitation", ID, 32);
        if (id >= 0) {
            LEVITATION = FixedIds.made("levitation", new Levitation(id));
        }
    }

    /** The entity's levitation, or null. */
    public static PotionEffect of(EntityLivingBase e) {
        return LEVITATION == null ? null : e.getActivePotionEffect(LEVITATION);
    }

    /**
     * What 1.7.10's travel takes off the vertical speed in the air instead of gravity (0.08): under levitation, a fifth
     * of the way from the speed to 0.05 a level (LivingEntity.travelInAir).
     */
    public static double gravity(EntityLivingBase e, double gravity) {
        PotionEffect levitation = of(e);
        if (levitation == null) {
            // slow falling's (getEffectiveGravity), which levitation's lift goes before
            return PotionEffects26.gravity(e, gravity);
        }
        return -(0.05D * (levitation.getAmplifier() + 1) - e.motionY) * 0.2D;
    }

    /**
     * A mob's levitation, put on (or changed) or taken off on the server, sent to the players that see it: 1.7.10's
     * clients move mobs themselves (with gravity) between the server's positions, and learn of others' effects only
     * when they start seeing them. A player knows its own.
     */
    public static void sync(EntityLivingBase e, PotionEffect effect, boolean on) {
        if ((LEVITATION == null || effect.getPotionID() != LEVITATION.id) && !PotionEffects26.moves(
            effect.getPotionID()) || e.worldObj.isRemote
            || e instanceof net.minecraft.entity.player.EntityPlayer) {
            return;
        }
        ((net.minecraft.world.WorldServer) e.worldObj).getEntityTracker()
            .func_151247_a(
                e,
                on ? new net.minecraft.network.play.server.S1DPacketEntityEffect(e.getEntityId(), effect)
                    : new net.minecraft.network.play.server.S1EPacketRemoveEntityEffect(e.getEntityId(), effect));
    }

    @Override
    public boolean hasStatusIcon() {
        return false;
    }

    /** Its 26.3 sprite where 1.7.10 draws an effect's icon. */
    @Override
    @SideOnly(Side.CLIENT)
    public void renderInventoryEffect(int x, int y, PotionEffect effect, net.minecraft.client.Minecraft mc) {
        mc.getTextureManager()
            .bindTexture(
                new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/levitation.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
