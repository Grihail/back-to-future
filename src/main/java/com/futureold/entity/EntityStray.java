package com.futureold.entity;

import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The stray: a snowy biome skeleton whose arrows slow; it does not freeze. */
public class EntityStray extends EntityModSkeleton {

    /** 1.7.10's damage of the splash potion of slowness (the tipped arrow's potion, as the lingering potion's). */
    private static final int SLOWNESS_SPLASH = 16394;

    public EntityStray(World world) {
        super(world);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityStray.class, "stray", 47, mod, 128, 3, true);
    }

    @Override
    protected boolean burnsInDaylight() {
        return true;
    }

    /** getArrow: slowness for 600 ticks. */
    @Override
    protected void modifyArrow(EntityArrow arrow) {
        Arrows.addEffect(arrow, new PotionEffect(Potion.moveSlowdown.id, 600));
    }

    /** Needs sky above the highest powder snow, unless in spawns_cold_variants_underground. */
    @Override
    protected boolean seesSkyToSpawn() {
        return Monsters.coldVariantSeesSky(this);
    }

    /** loot_table/entities/stray: with an arrow of slowness. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropSkeletonLoot(recentlyHit, looting, SLOWNESS_SPLASH);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.stray.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.stray.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.stray.death";
    }

    @Override
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.stray.step";
    }
}
