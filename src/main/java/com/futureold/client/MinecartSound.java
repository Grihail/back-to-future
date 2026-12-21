package com.futureold.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSoundMinecart;
import net.minecraft.entity.item.EntityMinecart;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Minecart rolling sound that holds a channel only while the cart moves. */
@SideOnly(Side.CLIENT)
public final class MinecartSound extends MovingSoundMinecart {

    /** Silent ticks after which the sound gives its channel back. */
    private static final int SILENT_TICKS = 20;

    /** The sound of each cart that had one: the sound manager drops a sound it could not play, then it is started again. */
    private static final Map<EntityMinecart, MinecartSound> SOUNDS = new WeakHashMap<>();

    private final EntityMinecart cart;
    private int silent;
    private long updatedAt;

    private MinecartSound(EntityMinecart cart) {
        super(cart);
        this.cart = cart;
    }

    /** Each client tick of a minecart: its sound starts when it moves and has none playing. */
    public static void tick(EntityMinecart cart) {
        if (cart.isDead || cart.motionX * cart.motionX + cart.motionZ * cart.motionZ < 0.01 * 0.01) {
            return;
        }
        long now = cart.worldObj.getTotalWorldTime();
        MinecartSound sound = SOUNDS.get(cart);
        // the manager ticks a sound it plays every tick; one not updated lately was dropped (no channel)
        if (sound != null && !sound.isDonePlaying() && now - sound.updatedAt <= 2) {
            return;
        }
        sound = new MinecartSound(cart);
        // its volume from the cart's speed now, not PositionedSound's full one
        sound.update();
        SOUNDS.put(cart, sound);
        Minecraft.getMinecraft().getSoundHandler().playSound(sound);
    }

    @Override
    public void update() {
        super.update();
        this.updatedAt = this.cart.worldObj.getTotalWorldTime();
        if (this.volume > 0.0F) {
            this.silent = 0;
        } else if (++this.silent > SILENT_TICKS) {
            this.donePlaying = true;
        }
    }
}
