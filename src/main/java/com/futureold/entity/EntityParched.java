package com.futureold.entity;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Parched: a desert skeleton that doesn't burn by day and shoots arrows of weakness. */
public class EntityParched extends EntityModSkeleton {

    /** 1.7.10's damage of the splash potion of weakness (the tipped arrow's potion, as the lingering potion's). */
    private static final int WEAKNESS_SPLASH = 16392;

    public EntityParched(World world) {
        super(world);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityParched.class, "parched", 35, mod, 128, 3, true);
    }

    /** createAttributes: AbstractSkeleton's, health 16. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(16.0D);
    }

    @Override
    protected int getHardAttackInterval() {
        return 50;
    }

    @Override
    protected int getAttackInterval() {
        return 70;
    }

    /** getArrow: weakness for 600 ticks. */
    @Override
    protected void modifyArrow(EntityArrow arrow) {
        Arrows.addEffect(arrow, new PotionEffect(Potion.weakness.id, 600));
    }

    /** canBeAffected: not by weakness. */
    @Override
    public boolean isPotionApplicable(PotionEffect effect) {
        return effect.getPotionID() != Potion.weakness.id && super.isPotionApplicable(effect);
    }

    /** loot_table/entities/parched: with an arrow of weakness. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropSkeletonLoot(recentlyHit, looting, WEAKNESS_SPLASH);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.parched.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.parched.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.parched.death";
    }

    @Override
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.parched.step";
    }
}
