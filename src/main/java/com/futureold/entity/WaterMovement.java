package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

import com.futureold.item.ModEnchantments;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 26.3's LivingEntity.travelInWater, where 1.7.10's moves differ: the water movement efficiency (Depth Strider on the
 * feet, a third a level; half of it off the ground) brings the water's drag toward 0.546 and the push of the input
 * toward the walking speed, and dolphin's grace makes the drag 0.96 (entity/DolphinsGrace):
 * <pre>
 * slowDown = sprinting ? 0.9 : 0.8;  speed = 0.02;
 * slowDown += (0.546 - slowDown) * efficiency;  speed += (getSpeed() - speed) * efficiency;
 * if (dolphin's grace) slowDown = 0.96;   // sideways only, the vertical stays 0.8
 * </pre>
 * 1.7.10's own water move (EntityLivingBase.moveEntityWithHeading: input 0.02, 0.04 for the new AI, drag 0.8) takes it
 * there (MixinEntityLivingBase: {@link #speed}, {@link #slowDown}); with neither, it is left as it is. A player's
 * swimming is Modern Poses' (input 0.02, drag 0.8, 0.9 sprinting), which its client runs in place of 1.7.10's: after
 * the move ({@link Ticks}) its motion is brought to 26.3's.
 */
public final class WaterMovement {

    /** The entity whose 1.7.10 water move ran last, and its age then (the own player's: Modern Poses' did not). */
    private static java.lang.ref.WeakReference<EntityLivingBase> vanillaMover = new java.lang.ref.WeakReference<>(null);
    private static int vanillaTick;

    private WaterMovement() {}

    /** Attributes.WATER_MOVEMENT_EFFICIENCY: Depth Strider's level / 3 (at most 1), halved off the ground. */
    public static float efficiency(EntityLivingBase e) {
        float f = Math.min(1.0F, ModEnchantments.level(ModEnchantments.DEPTH_STRIDER, e.getEquipmentInSlot(1)) / 3.0F);
        return e.onGround ? f : f * 0.5F;
    }

    /** The input's push in 1.7.10's water move (its base 0.02 or 0.04). */
    public static float speed(EntityLivingBase e, float base) {
        // read only for the own player (Ticks): the client's
        if (e.worldObj.isRemote) {
            if (vanillaMover.get() != e) {
                // weak: the mob would keep its world (and the server) after the world is left
                vanillaMover = new java.lang.ref.WeakReference<>(e);
            }
            vanillaTick = e.ticksExisted;
        }
        float f = efficiency(e);
        return f > 0.0F ? base + (e.getAIMoveSpeed() - base) * f : base;
    }

    /** The sideways drag of 1.7.10's water move (its 0.8). */
    public static double slowDown(EntityLivingBase e, double base) {
        float f = efficiency(e);
        boolean grace = DolphinsGrace.has(e);
        if (f <= 0.0F && !grace) {
            return base;
        }
        return grace ? 0.96F : slowDown26(e, f);
    }

    private static float slowDown26(EntityLivingBase e, float efficiency) {
        float s = e.isSprinting() ? 0.9F : 0.8F;
        return s + (0.54600006F - s) * efficiency;
    }

    /**
     * The own player's swimming by Modern Poses (its client moves it; Modern Poses ran in place of 1.7.10's move):
     * the drag Modern Poses gave brought to 26.3's, and the rest of the input's push (26.3's speed over its 0.02) added
     * as if pushed before the drag.
     */
    public static final class Ticks {

        @SubscribeEvent
        public void onTick(TickEvent.PlayerTickEvent event) {
            EntityPlayer p = event.player;
            if (event.phase != TickEvent.Phase.END || !p.worldObj.isRemote
                || !com.futureold.FutureOld.proxy.isOwnPlayer(p)
                || p.ridingEntity != null
                || p.capabilities.isFlying
                || !p.isInWater()
                || vanillaMover.get() == p && vanillaTick == p.ticksExisted) {
                return;
            }
            float f = efficiency(p);
            boolean grace = DolphinsGrace.has(p);
            if (f <= 0.0F && !grace) {
                return;
            }
            double drag = p.isSprinting() ? 0.9D : 0.8D;
            double slowDown = grace ? 0.96F : slowDown26(p, f);
            p.motionX *= slowDown / drag;
            p.motionZ *= slowDown / drag;
            if (f > 0.0F) {
                float extra = (p.getAIMoveSpeed() - 0.02F) * f;
                p.moveFlying(p.moveStrafing, p.moveForward, (float) (extra * slowDown));
            }
        }
    }
}
