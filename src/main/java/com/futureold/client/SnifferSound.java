package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntitySniffer;

/**
 * 26.3's SnifferSoundInstance: the digging sound (entity.sniffer.digging, once, fading linearly) at the sniffer, while
 * it digs or searches (canPlayDiggingSound), at 1 and pitch 1.
 */
public final class SnifferSound extends MovingSound {

    private final EntitySniffer sniffer;

    private SnifferSound(EntitySniffer sniffer) {
        super(new ResourceLocation(FutureOld.MOD_ID, "entity.sniffer.digging"));
        this.sniffer = sniffer;
        this.field_147666_i = ISound.AttenuationType.LINEAR;
        this.repeat = false;
        this.field_147665_h = 0;
        this.xPosF = (float) sniffer.posX;
        this.yPosF = (float) sniffer.posY;
        this.zPosF = (float) sniffer.posZ;
        this.volume = 1.0F;
        this.field_147663_c = 1.0F;
    }

    /** Entity event 63 (the client's packet handler, not within the sounds' update). */
    public static void play(EntitySniffer sniffer) {
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(new SnifferSound(sniffer));
    }

    @Override
    public void update() {
        if (this.sniffer.isDead || !this.sniffer.canPlayDiggingSound()) {
            this.donePlaying = true;
            return;
        }
        this.xPosF = (float) this.sniffer.posX;
        this.yPosF = (float) this.sniffer.posY;
        this.zPosF = (float) this.sniffer.posZ;
        this.volume = 1.0F;
        this.field_147663_c = 1.0F;
    }
}
