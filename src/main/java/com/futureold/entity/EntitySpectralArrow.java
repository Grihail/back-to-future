package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Spectral arrow: gives 10 seconds of glowing to what it hits. */
public class EntitySpectralArrow extends EntityArrow {

    private static final int DEFAULT_DURATION = 200;

    private int duration = DEFAULT_DURATION;

    public EntitySpectralArrow(World world) {
        super(world);
    }

    public EntitySpectralArrow(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    public EntitySpectralArrow(World world, EntityLivingBase shooter, float velocity) {
        super(world, shooter, velocity);
    }

    /** 26.3's client tracking range: 4 chunks, updated every 20 ticks (as 1.7.10's arrow, with its velocity). */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntitySpectralArrow.class, "spectral_arrow", 33, mod, 64, 20, true);
    }

    /** tick: the effect particle (SpellParticleOption EFFECT, white) while not in the ground (1.7.10's spell). */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote && !((Arrows.Tippable) this).futureold$inGround()) {
            this.worldObj.spawnParticle("spell", this.posX, this.posY, this.posZ, 0.0D, 0.0D, 0.0D);
        }
    }

    /** doPostHurtEffects: glowing for its duration (from Arrows.postHurt). */
    void glow(EntityLivingBase target) {
        if (Glowing.GLOWING != null) {
            target.addPotionEffect(new PotionEffect(Glowing.GLOWING.id, this.duration, 0));
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Duration", this.duration);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.duration = tag.hasKey("Duration") ? tag.getInteger("Duration") : DEFAULT_DURATION;
    }
}
