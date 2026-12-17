package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Team;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's glowing effect (MobEffects.GLOWING: neutral, color 0x94A061), which 1.7.10 lacks: the spectral arrow gives
 * it. As 26.3's LivingEntity.updateGlowingStatus, the server keeps the entity's shared flag 6 (bit 64 of 1.7.10's
 * watched flags, unused there) set while it has the effect, so every client sees it; the client draws its outline
 * through walls in its team's color (client/GlowingOutline). Its id (FixedIds) is the first free one after the mod's other
 * effects; its icon is 26.3's sprite. 1.7.10 has no "Glowing" entity tag (no /data to set it).
 */
public final class Glowing extends Potion {

    private static final int COLOR = 0x94A061;
    /** Entity.FLAG_GLOWING. */
    public static final int FLAG = 6;

    public static Potion GLOWING;

    private Glowing(int id) {
        super(id, false, COLOR);
        setPotionName("potion." + FutureOld.MOD_ID + ".glowing");
    }

    /** Registers the effect (pre-init, after the mod's other effects). */
    public static void register() {
        int id = FixedIds.potion("glowing");
        if (id >= 0) {
            GLOWING = FixedIds.made("glowing", new Glowing(id));
        }
    }

    /** Entity.isCurrentlyGlowing on a client: the shared flag the server set. */
    public static boolean isGlowing(Entity e) {
        return (e.getDataWatcher()
            .getWatchableObjectByte(0) & 1 << FLAG) != 0;
    }

    /** Entity.getTeamColor: the team's color (the last color code of its prefix in 1.7.10), else white. */
    public static int teamColor(Entity e) {
        if (e instanceof EntityLivingBase) {
            Team team = ((EntityLivingBase) e).getTeam();
            if (team instanceof ScorePlayerTeam) {
                String prefix = ((ScorePlayerTeam) team).getColorPrefix();
                for (int i = prefix.length() - 2; i >= 0; i--) {
                    if (prefix.charAt(i) == '§') {
                        int code = "0123456789abcdef".indexOf(Character.toLowerCase(prefix.charAt(i + 1)));
                        if (code >= 0) {
                            return CHAT_COLORS[code];
                        }
                    }
                }
            }
        }
        return 0xFFFFFF;
    }

    /** ChatFormatting's colors, by code. */
    private static final int[] CHAT_COLORS = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
        0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };

    /** updateGlowingStatus (server): the flag follows the effect. */
    public static final class Ticks {

        @SubscribeEvent
        public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
            EntityLivingBase e = event.entityLiving;
            if (GLOWING == null || e.worldObj.isRemote) {
                return;
            }
            boolean glowing = e.isPotionActive(GLOWING);
            byte flags = e.getDataWatcher()
                .getWatchableObjectByte(0);
            boolean was = (flags & 1 << FLAG) != 0;
            if (glowing != was) {
                e.getDataWatcher()
                    .updateObject(0, (byte) (glowing ? flags | 1 << FLAG : flags & ~(1 << FLAG)));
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
            .bindTexture(new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/glowing.png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
