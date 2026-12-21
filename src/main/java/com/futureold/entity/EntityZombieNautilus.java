package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.ChargeAttack;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Zombie nautilus: undead nautilus that burns in daylight unless armored; ridden by drowned. */
public class EntityZombieNautilus extends EntityModNautilus {

    public static final int TEMPERATE = 0;
    public static final int WARM = 1;
    private static final int DATA_VARIANT = 21;

    private final Brain<EntityZombieNautilus> brain;

    public EntityZombieNautilus(World world) {
        super(world);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityZombieNautilus>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(EntityModNautilus::isTemptation, 10.0D)));
        this.brain.registerMemories(Memory.ANGRY_AT, Memory.ATTACK_TARGET_COOLDOWN);
        // ZombieNautilusAi.getActivities
        this.brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.LookAtTargetSink<EntityZombieNautilus>(45, 90),
            new Behaviors.MoveToTargetSink<EntityZombieNautilus>(),
            new Behaviors.CountDownCooldownTicks<EntityZombieNautilus>(Memory.TEMPTATION_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityZombieNautilus>(Memory.CHARGE_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityZombieNautilus>(Memory.ATTACK_TARGET_COOLDOWN));
        this.brain.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            1,
            new Behaviors.FollowTemptation<EntityZombieNautilus>(0.9F, mob -> mob.isChild() ? 2.5D : 3.5D),
            2,
            Behaviors.<EntityZombieNautilus>startAttacking(mob -> true, mob -> findNearestValidAttackTarget(mob)),
            3,
            new GateBehavior<EntityZombieNautilus>(
                Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT),
                Collections.emptySet(),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.TRY_ALL,
                Behaviors.<EntityZombieNautilus>swim(1.0F),
                2,
                Behaviors.<EntityZombieNautilus>setWalkTargetFromLookTarget(1.0F, 3),
                3));
        this.brain.addActivity(
            Activity.FIGHT,
            EntityNautilus.fightConditions(),
            Brain.none(),
            0,
            new ChargeAttack<EntityZombieNautilus>(
                80,
                attackTargetConditions(),
                0.5F,
                2.0F,
                12.0D,
                11.0D,
                FutureOld.MOD_ID + ":entity.zombie_nautilus.dash"));
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityZombieNautilus.class, "zombie_nautilus", 29, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_VARIANT, (byte) TEMPERATE);
    }

    public int getVariant() {
        return this.dataWatcher.getWatchableObjectByte(DATA_VARIANT);
    }

    public void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_VARIANT, (byte) variant);
    }

    /** createAttributes: AbstractNautilus's with speed 1.1. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(1.1F);
    }

    @Override
    protected Brain<EntityZombieNautilus> brain() {
        return this.brain;
    }

    @Override
    protected void tickBrain() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.IDLE));
    }

    /** canBeABaby: never; no offspring. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return null;
    }

    @Override
    public void setGrowingAge(int age) {
        super.setGrowingAge(Math.max(0, age));
    }

    @Override
    protected net.minecraft.entity.EnumCreatureType category() {
        return net.minecraft.entity.EnumCreatureType.monster;
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    /** canBeLeashed: not aggravated, nor ridden by a mob. */
    @Override
    protected boolean canBeLeashedNow() {
        return !(this.riddenByEntity instanceof EntityLiving) && super.canBeLeashedNow();
    }

    /** It breathes air (no drying out): can_breathe_under_water lets it breathe in water too. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /** Burns in daylight unless wearing its armor. */
    @Override
    public void onLivingUpdate() {
        if (this.worldObj.isDaytime() && !this.worldObj.isRemote) {
            float br = getBrightness(1.0F);
            if (br > 0.5F && this.rand.nextFloat() * 30.0F < (br - 0.4F) * 2.0F
                && !isWet()
                && this.worldObj.canBlockSeeTheSky(
                    MathHelper.floor_double(this.posX),
                    MathHelper.floor_double(this.posY + getEyeHeight()),
                    MathHelper.floor_double(this.posZ))
                && getBodyArmor() == null) {
                setFire(8);
            }
        }
        super.onLivingUpdate();
    }

    /** finalizeSpawn: the warm variant in its biomes, else temperate. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        int biome = com.futureold.worldgen.platform.Biomes3D.point(this.worldObj, MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY), MathHelper.floor_double(this.posZ)).biomeID;
        setVariant(data().coral.contains(biome) ? WARM : TEMPERATE);
        return super.onSpawnWithEgg(groupData);
    }

    // ------------------------------------------------------------------ sounds and drops

    private String sound(String event) {
        return FutureOld.MOD_ID + ":entity.zombie_nautilus." + event + (isUnderWater() ? "" : "_land");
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
        return sound("dash");
    }

    @Override
    protected String getDashReadySound() {
        return sound("dash_ready");
    }

    @Override
    protected void playEatingSound() {
        playSound(FutureOld.MOD_ID + ":entity.zombie_nautilus.eat", getSoundVolume(), getSoundPitch());
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity.zombie_nautilus.swim";
    }

    /** The loot table: killed by a player, 0 to 3 rotten flesh (and 0 to looting more). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        if (!recentlyHit) {
            return;
        }
        int n = this.rand.nextInt(4) + Math.round(looting * this.rand.nextFloat());
        if (n > 0) {
            entityDropItem(new ItemStack(Items.rotten_flesh, n), 0.0F);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("variant", getVariant() == WARM ? "minecraft:warm" : "minecraft:temperate");
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setVariant("minecraft:warm".equals(tag.getString("variant")) ? WARM : TEMPERATE);
    }
}
