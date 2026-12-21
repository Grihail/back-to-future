package com.futureold.entity;

import net.minecraft.world.World;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Wind charge shot by a breeze: radius 3 burst, affects blocks only when mobs may grief. */
public class EntityBreezeWindCharge extends EntityAbstractWindCharge {

    private static final float RADIUS = 3.0F;

    public EntityBreezeWindCharge(World world) {
        super(world);
    }

    /** BreezeWindCharge(breeze, level): at the breeze's middle, its firing height. */
    public EntityBreezeWindCharge(EntityBreeze breeze) {
        super(breeze.worldObj, breeze, breeze.posX, breeze.getFiringYPosition(), breeze.posZ);
    }

    /** 26.3's client tracking range 4 chunks, updates every 10 ticks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityBreezeWindCharge.class, "breeze_wind_charge", 42, mod, 64, 10, true);
    }

    @Override
    protected void explode(double x, double y, double z) {
        WindCharges.burst(this, x, y, z, RADIUS, null, true);
    }
}
