package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.NearestVisibleLivingEntities;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Zoglin: undead hoglin that attacks anything nearby except zoglins and creepers. */
public class EntityZoglin extends EntityMob implements AiMob, BrainMob, HoglinBase, Behaviors.MeleeMob {

    private static final int DATA_BABY_ID = 16;
    private static final float ADULT_WIDTH = 1.3964844F, ADULT_HEIGHT = 1.4F;
    private static final float BABY_WIDTH = 0.75F, BABY_HEIGHT = 0.85F;
    private static final int ATTACK_INTERVAL = 40;
    private static final int BABY_ATTACK_INTERVAL = 15;
    private static final int ATTACK_DURATION = 200;
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 0.4F;

    private final MobAi ai;
    private final Brain<EntityZoglin> brain;
    private int attackAnimationRemainingTicks;

    public EntityZoglin(World world) {
        super(world);
        setSize(ADULT_WIDTH, ADULT_HEIGHT);
        this.isImmuneToFire = true;
        this.experienceValue = 5;
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityZoglin>>asList(new Sensor.NearestLivingEntities<>(), new Sensor.Players<>()));
        addActivities();
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityZoglin.class, "zoglin", 32, mod, 128, 3, true);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    // ------------------------------------------------------------------ the brain

    /** Zoglin.getActivities. */
    private void addActivities() {
        this.brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.LookAtTargetSink<EntityZoglin>(45, 90),
            new Behaviors.MoveToTargetSink<EntityZoglin>());
        this.brain.addActivity(
            Activity.IDLE,
            10,
            Collections.emptyMap(),
            Brain.none(),
            Behaviors.<EntityZoglin>startAttacking(body -> true, EntityZoglin::findNearestValidAttackTarget),
            Behaviors.<EntityZoglin>setEntityLookTargetSometimes(e -> true, 8.0F, 30, 60),
            GateBehavior.<EntityZoglin>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityZoglin>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
                2,
                Behaviors.<EntityZoglin>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3),
                2,
                new Behaviors.DoNothing<EntityZoglin>(30, 60),
                1));
        this.brain.addActivity(
            Activity.FIGHT,
            10,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ATTACK_TARGET),
            Behaviors.<EntityZoglin>setWalkTargetFromAttackTargetIfTargetOutOfReach(1.0F),
            OneShot.<EntityZoglin>triggerIf(EntityZoglin::isAdult, Behaviors.<EntityZoglin>meleeAttack(ATTACK_INTERVAL)),
            OneShot.<EntityZoglin>triggerIf(EntityZoglin::isBaby, Behaviors.<EntityZoglin>meleeAttack(BABY_ATTACK_INTERVAL)),
            Behaviors.<EntityZoglin>stopAttackingIfTargetInvalid());
    }

    /** findNearestValidAttackTarget: the nearest it sees that is not a zoglin nor a creeper and it may attack. */
    private static Optional<EntityLivingBase> findNearestValidAttackTarget(EntityZoglin mob) {
        return mob.brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
            .orElse(new NearestVisibleLivingEntities(mob, Collections.<EntityLivingBase>emptyList()))
            .findClosest(
                target -> !(target instanceof EntityZoglin) && !(target instanceof EntityCreeper)
                    && Sensor.isEntityAttackable(mob, target));
    }

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    @Override
    public EntityLivingBase getAttackTarget() {
        return this.brain == null ? null
            : this.brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    /** Mob.serverAiStep (with the despawn check), the brain and updateActivity in customServerAiStep. */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            updateActivity();
        });
        this.isJumping = this.ai.jumping;
    }

    /** updateActivity: fight, else idle; starting to fight it sounds angry. */
    private void updateActivity() {
        Activity oldActivity = this.brain.getActiveNonCoreActivity()
            .orElse(null);
        this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.IDLE));
        Activity newActivity = this.brain.getActiveNonCoreActivity()
            .orElse(null);
        if (newActivity == Activity.FIGHT && oldActivity != Activity.FIGHT) {
            playAngrySound();
        }
    }

    /** getWalkTargetValue: Monster's (the darker the better: 0.5 less the light's brightness). */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return getBlockPathWeight(x, y, z);
    }

    // ------------------------------------------------------------------ baby, size

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_BABY_ID, (byte) 0);
    }

    /** createAttributes: Monster's (follow range 16), health 40, speed 0.3, knockback resistance 0.6, attack 6. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(40.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3D);
        getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(0.6D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
    }

    /** setBaby: a baby (on the server) hits 0.5. */
    public void setBaby(boolean baby) {
        this.dataWatcher.updateObject(DATA_BABY_ID, (byte) (baby ? 1 : 0));
        if (!this.worldObj.isRemote && baby) {
            getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(0.5D);
        }
    }

    public boolean isBaby() {
        return this.dataWatcher.getWatchableObjectByte(DATA_BABY_ID) != 0;
    }

    public boolean isAdult() {
        return !isBaby();
    }

    @Override
    public boolean isChild() {
        return isBaby();
    }

    /** Eyes at 0.85 of its height; a baby's at 0.625. */
    @Override
    public float getEyeHeight() {
        return isBaby() ? 0.625F : ADULT_HEIGHT * 0.85F;
    }

    /** onSyncedDataUpdated of the baby flag: refreshDimensions; aiStep: the attack animation runs down. */
    @Override
    public void onLivingUpdate() {
        boolean baby = isBaby();
        EntityHoglin.resize(this, baby ? BABY_WIDTH : ADULT_WIDTH, baby ? BABY_HEIGHT : ADULT_HEIGHT);
        if (this.attackAnimationRemainingTicks > 0) {
            this.attackAnimationRemainingTicks--;
        }
        super.onLivingUpdate();
    }

    @Override
    public int getAttackAnimationRemainingTicks() {
        return this.attackAnimationRemainingTicks;
    }

    // ------------------------------------------------------------------ fighting

    /** doHurtTarget: the attack animation (and the client's), its sound, the hit and the throw. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return false;
        }
        this.attackAnimationRemainingTicks = ATTACK_ANIMATION_DURATION;
        this.worldObj.setEntityState(this, (byte) 4);
        makeSound(sound("attack"));
        return HoglinBase.hurtAndThrowTarget(this, (EntityLivingBase) target);
    }

    /** blockedByItem: an adult throws the one whose shield stopped it. */
    @Override
    public void blockedByItem(EntityLivingBase defender) {
        if (!isBaby()) {
            HoglinBase.throwTarget(this, defender);
        }
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 4) {
            this.attackAnimationRemainingTicks = ATTACK_ANIMATION_DURATION;
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** Targets what hurt it for 10 s if it may attack it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean wasHurt = super.attackEntityFrom(source, amount);
        if (wasHurt && !this.worldObj.isRemote && source.getEntity() instanceof EntityLivingBase) {
            EntityLivingBase attacker = (EntityLivingBase) source.getEntity();
            this.ai.hurtBy(source);
            if (Goals.canAttack(attacker)
                && !Behaviors.isOtherTargetMuchFurtherAwayThanCurrentAttackTarget(this, attacker, 4.0D)) {
                this.brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                this.brain.setMemoryWithExpiry(Memory.ATTACK_TARGET, attacker, ATTACK_DURATION);
            }
        }
        return wasHurt;
    }

    /** canBeLeashed: yes (1.7.10 leashes no IMob). */
    @Override
    public boolean allowLeashing() {
        return !getLeashed();
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    /** can_breathe_under_water. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    // ------------------------------------------------------------------ spawning and despawning

    /** finalizeSpawn: a baby one time in 5. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        if (this.worldObj.rand.nextFloat() < PROBABILITY_OF_SPAWNING_AS_BABY) {
            setBaby(true);
        }
        return super.onSpawnWithEgg(groupData);
    }

    /** Monster's removeWhenFarAway, unless leashed or riding (requiresCustomPersistence). */
    @Override
    protected boolean canDespawn() {
        return !getLeashed() && this.ridingEntity == null;
    }

    /** The hoglin's recent hit by a player (lastHurtByPlayerMemoryTime), kept when it turns. */
    void setRecentHit(int recentlyHit, EntityPlayer player) {
        this.recentlyHit = recentlyHit;
        this.attackingPlayer = player;
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.zoglin." + event;
    }

    private void makeSound(String sound) {
        playSound(sound, getSoundVolume(), getSoundPitch());
    }

    private void playAngrySound() {
        makeSound(sound("angry"));
    }

    /** getAmbientSound: angry with a target, else ambient (the server's). */
    @Override
    protected String getLivingSound() {
        if (this.worldObj.isRemote) {
            return null;
        }
        return this.brain.hasMemoryValue(Memory.ATTACK_TARGET) ? sound("angry") : sound("ambient");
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
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {
        playSound(sound("step"), 0.15F, 1.0F);
    }

    // ------------------------------------------------------------------ loot

    /** The loot table: 1 to 3 rotten flesh, 0 to 1 more a level of looting. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = 1 + this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        entityDropItem(new ItemStack(Items.rotten_flesh, n), 0.0F);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsBaby", isBaby());
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setBaby(tag.getBoolean("IsBaby"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
