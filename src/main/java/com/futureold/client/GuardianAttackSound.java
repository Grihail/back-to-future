package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityGuardian;

/** Guardian beam loop sound; stops when the guardian loses its target. */
public final class GuardianAttackSound extends MovingSound {

    private final EntityGuardian guardian;
    private boolean hadTarget;
    private int waited;

    private GuardianAttackSound(EntityGuardian guardian) {
        super(new ResourceLocation(FutureOld.MOD_ID, "entity.guardian.attack"));
        this.guardian = guardian;
        this.field_147666_i = ISound.AttenuationType.NONE;
        this.repeat = true;
        this.field_147665_h = 0;
        this.xPosF = (float) guardian.posX;
        this.yPosF = (float) guardian.posY;
        this.zPosF = (float) guardian.posZ;
        // canStartSilent: 1.7.10 does not start a sound at no volume
        this.volume = 1.0E-4F;
        this.field_147663_c = 0.7F;
    }

    /** Entity event 21 (the client's packet handler, not within the sounds' update). */
    public static void play(EntityGuardian guardian) {
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(new GuardianAttackSound(guardian));
    }

    @Override
    public void update() {
        boolean has = this.guardian.hasActiveAttackTarget();
        if (has) {
            this.hadTarget = true;
        }
        if (this.guardian.isDead || this.hadTarget && !has || !this.hadTarget && ++this.waited > 20) {
            this.donePlaying = true;
            return;
        }
        this.xPosF = (float) this.guardian.posX;
        this.yPosF = (float) this.guardian.posY;
        this.zPosF = (float) this.guardian.posZ;
        float scale = this.guardian.getAttackAnimationScale(0.0F);
        this.volume = Math.max(1.0E-4F, 0.0F + 1.0F * scale * scale);
        this.field_147663_c = 0.7F + 0.5F * scale;
    }
}
