package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderPlayerEvent;

import com.futureold.entity.Elytra;
import com.futureold.item.ItemElytra;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** The own glide's wind (LocalPlayer: when the flag comes on) and no cape over elytra (26.3's CapeLayer). */
public class ElytraEvents {

    private boolean wasFlying;
    /** The glide's wind while it plays: never more than one (each holds a channel of the sound system). */
    private ElytraSound wind;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // played out, or the world left (its sounds stopped): let it go (it holds the player, and the player its world)
        if (this.wind != null && (this.wind.isDonePlaying() || mc.thePlayer == null)) {
            this.wind = null;
        }
        if (mc.thePlayer == null) {
            this.wasFlying = false;
            return;
        }
        if (com.futureold.entity.Shields.clientDisabled > 0) {
            com.futureold.entity.Shields.setCooldown(mc.thePlayer, com.futureold.entity.Shields.clientDisabled);
            com.futureold.entity.Shields.clientDisabled = 0;
            mc.thePlayer.clearItemInUse();
        }
        boolean flying = Elytra.isFlying(mc.thePlayer);
        if (flying && !this.wasFlying && this.wind == null) {
            this.wind = new ElytraSound(mc.thePlayer);
            mc.getSoundHandler()
                .playSound(this.wind);
        }
        this.wasFlying = flying;
    }

    @SubscribeEvent
    public void onSpecials(RenderPlayerEvent.Specials.Pre event) {
        ItemStack chest = event.entityPlayer.getEquipmentInSlot(3);
        if (chest != null && chest.getItem() instanceof ItemElytra) {
            event.renderCape = false;
        }
    }

    /** The elytra's texture: the player's cape if it has one shown (26.3's WingsLayer), else 26.3's elytra. */
    static String texture(net.minecraft.entity.Entity e) {
        if (e instanceof net.minecraft.client.entity.AbstractClientPlayer) {
            net.minecraft.client.entity.AbstractClientPlayer p = (net.minecraft.client.entity.AbstractClientPlayer) e;
            if (p.func_152122_n() && !((EntityPlayer) p).getHideCape()) {
                return p.getLocationCape()
                    .toString();
            }
        }
        return com.futureold.FutureOld.MOD_ID + ":textures/entity/elytra.png";
    }
}
