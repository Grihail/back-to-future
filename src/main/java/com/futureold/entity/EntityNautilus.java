package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.FutureOld;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.ChargeAttack;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Nautilus: an ocean creature that breeds, follows fish, charges and dries out on land. */
public class EntityNautilus extends EntityModNautilus {

    private final Brain<EntityNautilus> brain;

    public EntityNautilus(World world) {
        super(world);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityNautilus>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(EntityModNautilus::isTemptation, 10.0D)));
        this.brain.registerMemories(Memory.ANGRY_AT, Memory.ATTACK_TARGET_COOLDOWN);
        // NautilusAi.getActivities
        this.brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.AnimalPanic<EntityNautilus>(1.6F),
            new Behaviors.LookAtTargetSink<EntityNautilus>(45, 90),
            new Behaviors.MoveToTargetSink<EntityNautilus>(),
            new Behaviors.CountDownCooldownTicks<EntityNautilus>(Memory.TEMPTATION_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityNautilus>(Memory.CHARGE_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityNautilus>(Memory.ATTACK_TARGET_COOLDOWN));
        this.brain.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            1,
            new Behaviors.AnimalMakeLove<EntityNautilus>(EntityNautilus.class, 0.4F, 2),
            2,
            new Behaviors.FollowTemptation<EntityNautilus>(1.3F, mob -> mob.isChild() ? 2.5D : 3.5D),
            3,
            Behaviors.<EntityNautilus>startAttacking(mob -> true, mob -> findNearestValidAttackTarget(mob)),
            4,
            new GateBehavior<EntityNautilus>(
                Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT),
                Collections.emptySet(),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.TRY_ALL,
                Behaviors.<EntityNautilus>swim(1.0F),
                2,
                Behaviors.<EntityNautilus>setWalkTargetFromLookTarget(1.0F, 3),
                3));
        this.brain.addActivity(
            Activity.FIGHT,
            fightConditions(),
            Brain.none(),
            0,
            new ChargeAttack<EntityNautilus>(
                80,
                attackTargetConditions(),
                0.6F,
                2.0F,
                12.0D,
                11.0D,
                FutureOld.MOD_ID + ":entity.nautilus.dash"));
    }

    /** The fight's: an attack target, no tempting player, breed target nor charge cooldown. */
    static Map<Memory<?>, Memory.Status> fightConditions() {
        return Behaviors.mem(
            Memory.ATTACK_TARGET,
            Memory.Status.VALUE_PRESENT,
            Memory.TEMPTING_PLAYER,
            Memory.Status.VALUE_ABSENT,
            Memory.BREED_TARGET,
            Memory.Status.VALUE_ABSENT,
            Memory.CHARGE_COOLDOWN_TICKS,
            Memory.Status.VALUE_ABSENT);
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityNautilus.class, "nautilus", 28, mod, 160, 3, true);
    }

    @Override
    protected Brain<EntityNautilus> brain() {
        return this.brain;
    }

    /** customServerAiStep: the brain, then NautilusAi.updateActivity (fight, else idle). */
    @Override
    protected void tickBrain() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.IDLE));
    }

    /** getBreedOffspring: a baby, tamed by the same owner when this one is tamed. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityNautilus baby = new EntityNautilus(this.worldObj);
        if (isTamed()) {
            baby.setOwnerUUID(getOwnerUUID());
            baby.setTamed(true);
        }
        return baby;
    }

    /** Out of water it loses air and is hurt by drying out; in water its air is full. */
    @Override
    public void onEntityUpdate() {
        int air = getAir();
        super.onEntityUpdate();
        if (!this.worldObj.isRemote) {
            if (isEntityAlive() && !isInWater()) {
                setAir(air - 1);
                if (getAir() <= -20) {
                    setAir(0);
                    attackEntityFrom(DRY_OUT, 2.0F);
                }
            } else {
                setAir(300);
            }
        }
    }

    /** 26.3's dry_out damage type (its death message "dryout"). */
    public static final DamageSource DRY_OUT = new DamageSource("dryout");

    // ------------------------------------------------------------------ sounds

    private String sound(String event) {
        return FutureOld.MOD_ID + ":entity." + (isChild() ? "baby_nautilus." : "nautilus.")
            + event
            + (isUnderWater() ? "" : "_land");
    }

    @Override
    protected String getLivingSound() {
        return sound("ambient");
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    @Override
    protected String getDashSound() {
        return FutureOld.MOD_ID + ":entity.nautilus.dash" + (isUnderWater() ? "" : "_land");
    }

    @Override
    protected String getDashReadySound() {
        return FutureOld.MOD_ID + ":entity.nautilus.dash_ready" + (isUnderWater() ? "" : "_land");
    }

    @Override
    protected void playEatingSound() {
        playSound(
            FutureOld.MOD_ID + ":entity." + (isChild() ? "baby_nautilus" : "nautilus") + ".eat",
            getSoundVolume(),
            getSoundPitch());
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity." + (isChild() ? "baby_nautilus" : "nautilus") + ".swim";
    }

    /** The loot table: killed by a player, a nautilus shell 5% (looting 6%, 1% more a level). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        float chance = looting > 0 ? 0.06F + 0.01F * (looting - 1) : 0.05F;
        if (recentlyHit && this.rand.nextFloat() < chance) {
            entityDropItem(ModItems.stack("nautilus_shell", 1), 0.0F);
        }
    }
}
