package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's darkness effect (MobEffects.DARKNESS: harmful, color 0x292721, blending in and out over 22 ticks), which
 * 1.7.10 lacks: the warden and the sculk shrieker give it. Its look is the client's (client/DarknessClient: the light
 * pulsing darker, the fog closing in to 15 blocks and darkening). Its id (FixedIds) is the first free one after levitation's;
 * its icon is 26.3's sprite, drawn by the effect itself. 1.7.10 has no effects without particles: a player in
 * darkness shows its (dark) particles.
 */
public final class Darkness extends Potion {

    private static final int COLOR = 0x292721;
    /** setBlendDuration(22): in, out, and how long before the end it starts going. */
    public static final int BLEND_TICKS = 22;

    public static Potion DARKNESS;

    private Darkness(int id) {
        super(id, true, COLOR);
        setPotionName("potion." + FutureOld.MOD_ID + ".darkness");
    }

    /** Registers the effect (pre-init, after levitation). */
    public static void register() {
        int id = FixedIds.potion("darkness");
        if (id >= 0) {
            DARKNESS = FixedIds.made("darkness", new Darkness(id));
        }
    }

    public static PotionEffect of(net.minecraft.entity.EntityLivingBase e) {
        return DARKNESS == null ? null : e.getActivePotionEffect(DARKNESS);
    }

    /**
     * Warden.applyDarknessAround (MobEffectUtil.addEffectToPlayersAround): 13 s of darkness to the survival and
     * adventure players within the radius that have none, or whose ends within 10 s.
     */
    @SuppressWarnings("unchecked")
    public static void applyAround(World world, double x, double y, double z, Entity source, double radius) {
        if (DARKNESS == null || world.isRemote) {
            return;
        }
        for (EntityPlayer p : (List<EntityPlayer>) world.playerEntities) {
            if (!(p instanceof EntityPlayerMP) || com.futureold.spectator.Spectators.creativeOrSpectator(p)
                || source instanceof net.minecraft.entity.EntityLivingBase
                    && ((net.minecraft.entity.EntityLivingBase) source).isOnSameTeam(p)
                || p.getDistanceSq(x, y, z) >= radius * radius) {
                continue;
            }
            PotionEffect had = of(p);
            if (had == null || had.getDuration() < 200) {
                p.addPotionEffect(new PotionEffect(DARKNESS.id, 260, 0));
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
            .bindTexture(new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/darkness.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
