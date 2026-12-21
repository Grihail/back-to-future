package com.futureold.entity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.Node;
import com.futureold.entity.ai.NodeEvaluator;
import com.futureold.entity.ai.PathFinder;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Warden: blind, hears vibrations, gets angry, roars, sonic booms and melees. */
public class EntityWarden extends EntityCreature implements AiMob, BrainMob, IMob, Behaviors.MeleeMob {

    /** Pose: standing, emerging, digging, roaring, sniffing. */
    public static final int STANDING = 0, EMERGING = 1, DIGGING = 2, ROARING = 3, SNIFFING = 4;
    private static final int DATA_ANGER = 16;
    private static final int DATA_POSE = 17;
    private static final int LISTENER_RADIUS = 16;

    /** The live wardens of all worlds, which hear vibrations (Vibrations.emit). */
    private static final Set<EntityWarden> LISTENERS = Collections.newSetFromMap(new WeakHashMap<>());

    private final MobAi ai;
    private final Brain<EntityWarden> brain;
    private AngerManagement angerManagement;

    private int tendrilAnimation, tendrilAnimationO, heartAnimation, heartAnimationO;
    public final AnimationState roarAnimationState = new AnimationState();
    public final AnimationState sniffAnimationState = new AnimationState();
    public final AnimationState emergeAnimationState = new AnimationState();
    public final AnimationState diggingAnimationState = new AnimationState();
    public final AnimationState attackAnimationState = new AnimationState();
    public final AnimationState sonicBoomAnimationState = new AnimationState();
    private int lastPose = -1;

    /** The vibration of this tick it will hear (the nearest), and the one on its way to it. */
    private double heardDistance = -1.0D;
    private long heardTick;
    private double[] heardPos;
    private Entity heardSource, heardOwner;
    private long travelArrival = -1L;
    private double[] travelPos;
    private Entity travelSource, travelOwner;

    public EntityWarden(World world) {
        super(world);
        setSize(0.9F, 2.9F);
        this.isImmuneToFire = true;
        this.experienceValue = 5;
        this.angerManagement = new AngerManagement(this::canTargetEntity, world.rand);
        this.ai = new MobAi(this);
        this.ai.moveControl = new com.futureold.entity.ai.MoveControl(this.ai);
        this.ai.lookControl = new com.futureold.entity.ai.LookControl(this.ai);
        this.ai.navigation = new Navigation(this.ai);
        this.ai.navigation.setCanFloat(true);
        this.ai.setPathfindingMalus(PathType.UNPASSABLE_RAIL, 0.0F);
        this.ai.setPathfindingMalus(PathType.DAMAGING, 8.0F);
        this.ai.setPathfindingMalus(PathType.POWDER_SNOW, 8.0F);
        this.ai.setPathfindingMalus(PathType.LAVA, 8.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, 0.0F);
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0.0F);
        this.brain = new Brain<>(world, java.util.Arrays.<Sensor<? super EntityWarden>>asList(new WardenAi.EntitySensor()));
        this.brain.registerMemories(Memory.RECENT_PROJECTILE, Memory.TOUCH_COOLDOWN, Memory.VIBRATION_COOLDOWN);
        WardenAi.addActivities(this, this.brain);
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityWarden.class, "warden", 20, mod, 256, 3, true);
    }

    /** An event the live wardens of the world may hear (Vibrations). */
    public static void hear(World world, double x, double y, double z, Entity source) {
        if (LISTENERS.isEmpty()) {
            return;
        }
        for (EntityWarden w : new java.util.ArrayList<>(LISTENERS)) {
            if (w.worldObj == world && !w.isDead) {
                w.offerVibration(x, y, z, source);
            }
        }
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    Brain<EntityWarden> getWardenBrain() {
        return this.brain;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_ANGER, 0);
        this.dataWatcher.addObject(DATA_POSE, (byte) STANDING);
    }

    /** createAttributes: Monster's, health 500, speed 0.3, knockback resistance 1, attack 30, follow range 24. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(500.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3D);
        getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(1.0D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(24.0D);
    }

    // ------------------------------------------------------------------ pose

    public int getPose() {
        return this.dataWatcher.getWatchableObjectByte(DATA_POSE);
    }

    public void setPose(int pose) {
        this.dataWatcher.updateObject(DATA_POSE, (byte) pose);
        refreshDimensions();
    }

    public boolean isDiggingOrEmerging() {
        int pose = getPose();
        return pose == DIGGING || pose == EMERGING;
    }

    /** getDefaultDimensions: 1 high while digging or coming up. */
    private void refreshDimensions() {
        float h = isDiggingOrEmerging() ? 1.0F : 2.9F;
        if (this.height != h) {
            setSize(0.9F, h);
        }
    }

    @Override
    public float getEyeHeight() {
        return this.height * 0.85F;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote) {
            if (this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
                setDead();
                return;
            }
            LISTENERS.add(this);
            tickVibration();
            if (isNoDespawnRequired()) {
                WardenAi.setDigCooldown(this);
            }
        }
        refreshDimensions();
        super.onUpdate();
        if (this.worldObj.isRemote) {
            if (this.ticksExisted % heartBeatDelay() == 0) {
                this.heartAnimation = 10;
                this.worldObj.playSound(
                    this.posX,
                    this.posY,
                    this.posZ,
                    FutureOld.MOD_ID + ":entity.warden.heartbeat",
                    5.0F,
                    getSoundPitch(),
                    false);
            }
            this.tendrilAnimationO = this.tendrilAnimation;
            if (this.tendrilAnimation > 0) {
                this.tendrilAnimation--;
            }
            this.heartAnimationO = this.heartAnimation;
            if (this.heartAnimation > 0) {
                this.heartAnimation--;
            }
            int pose = getPose();
            if (pose != this.lastPose) {
                // onSyncedDataUpdated of the pose
                this.lastPose = pose;
                if (pose == EMERGING) {
                    this.emergeAnimationState.start(this.ticksExisted);
                } else if (pose == DIGGING) {
                    this.diggingAnimationState.start(this.ticksExisted);
                } else if (pose == ROARING) {
                    this.roarAnimationState.start(this.ticksExisted);
                } else if (pose == SNIFFING) {
                    this.sniffAnimationState.start(this.ticksExisted);
                }
            }
            if (pose == EMERGING) {
                diggingParticles(this.emergeAnimationState);
            } else if (pose == DIGGING) {
                diggingParticles(this.diggingAnimationState);
            }
        }
    }

    @Override
    public void setDead() {
        super.setDead();
        LISTENERS.remove(this);
    }

    /** customServerAiStep: the brain, darkness every 6 s, the anger every second, the activity. */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            if ((this.ticksExisted + getEntityId()) % 120 == 0) {
                Darkness.applyAround(this.worldObj, this.posX, this.posY, this.posZ, this, 20.0D);
            }
            if (this.ticksExisted % 20 == 0) {
                this.angerManagement.tick(this.worldObj, this::canTargetEntity);
                syncClientAngerLevel();
            }
            WardenAi.updateActivity(this.brain);
        });
        this.isJumping = this.ai.jumping;
    }

    /** 30 ticks a beat calm, 10 angry. */
    private int heartBeatDelay() {
        float anger = (float) getClientAngerLevel() / AngerManagement.ANGRY;
        return 40 - MathHelper.floor_float(MathHelper.clamp_float(anger, 0.0F, 1.0F) * 30.0F);
    }

    public float getTendrilAnimation(float partial) {
        return (this.tendrilAnimationO + (this.tendrilAnimation - this.tendrilAnimationO) * partial) / 10.0F;
    }

    public float getHeartAnimation(float partial) {
        return (this.heartAnimationO + (this.heartAnimation - this.heartAnimationO) * partial) / 10.0F;
    }

    /** clientDiggingParticles: the first 4.5 s, 30 bits of the block it stands on a tick. */
    private void diggingParticles(AnimationState state) {
        if (state.getTimeInMillis(this.ticksExisted) >= 4500L) {
            return;
        }
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY - 0.2D);
        int z = MathHelper.floor_double(this.posZ);
        Block below = this.worldObj.getBlock(x, y, z);
        if (below.getRenderType() == -1 || below == Blocks.air) {
            return;
        }
        int meta = this.worldObj.getBlockMetadata(x, y, z);
        for (int i = 0; i < 30; i++) {
            this.worldObj.spawnParticle(
                "blockcrack_" + Block.getIdFromBlock(below) + "_" + meta,
                this.posX + (this.rand.nextFloat() * 1.4F - 0.7F),
                this.posY,
                this.posZ + (this.rand.nextFloat() * 1.4F - 0.7F),
                0.0D,
                0.0D,
                0.0D);
        }
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 4) {
            this.roarAnimationState.stop();
            this.attackAnimationState.start(this.ticksExisted);
        } else if (id == 61) {
            this.tendrilAnimation = 10;
        } else if (id == 62) {
            this.sonicBoomAnimationState.start(this.ticksExisted);
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ anger

    public int getClientAngerLevel() {
        return this.dataWatcher.getWatchableObjectInt(DATA_ANGER);
    }

    private void syncClientAngerLevel() {
        this.dataWatcher.updateObject(DATA_ANGER, getActiveAnger());
    }

    private EntityLivingBase getTarget() {
        return this.brain.getMemory(Memory.ATTACK_TARGET)
            .orElse(null);
    }

    private int getActiveAnger() {
        return this.angerManagement.getActiveAnger(getTarget());
    }

    /** AngerLevel.isAngry. */
    boolean isAngry() {
        return AngerManagement.isAngry(getActiveAnger());
    }

    /** AngerLevel's sounds: calm, agitated (40), angry (80). */
    private String angerSound(boolean listening) {
        int anger = getActiveAnger();
        String level = anger >= AngerManagement.ANGRY ? "angry" : anger >= AngerManagement.AGITATED ? "agitated" : "calm";
        if (listening) {
            return FutureOld.MOD_ID + ":entity.warden." + (level.equals("calm") ? "listening" : "listening_angry");
        }
        return FutureOld.MOD_ID + ":entity.warden." + (level.equals("calm") ? "ambient" : level);
    }

    void clearAnger(Entity entity) {
        this.angerManagement.clearAnger(entity);
    }

    void increaseAngerAt(Entity entity) {
        increaseAngerAt(entity, 35, true);
    }

    void increaseAngerAt(Entity entity, int amount, boolean playSound) {
        if (!canTargetEntity(entity)) {
            return;
        }
        WardenAi.setDigCooldown(this);
        boolean maybeSwitchTarget = !(getTarget() instanceof EntityPlayer);
        int newAnger = this.angerManagement.increaseAnger(entity, amount);
        if (entity instanceof EntityPlayer && maybeSwitchTarget && AngerManagement.isAngry(newAnger)) {
            this.brain.eraseMemory(Memory.ATTACK_TARGET);
        }
        if (playSound && getPose() != ROARING) {
            playSound(angerSound(true), 10.0F, getSoundPitch());
        }
    }

    /** getEntityAngryAt: when angry, the top suspect it may target. */
    EntityLivingBase getEntityAngryAt() {
        return isAngry() ? this.angerManagement.getActiveEntity() : null;
    }

    void startFighting(EntityLivingBase target) {
        this.brain.eraseMemory(Memory.ROAR_TARGET);
        this.brain.setMemory(Memory.ATTACK_TARGET, target);
        this.brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
        WardenAi.SonicBoom.setCooldown(this, 200);
    }

    /** True if the warden may target this entity. */
    public boolean canTargetEntity(Entity entity) {
        if (!(entity instanceof EntityLivingBase) || entity.worldObj != this.worldObj) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        return !(living instanceof EntityPlayer && ((EntityPlayer) living).capabilities.disableDamage)
            && !isOnSameTeam(living)
            && !(living instanceof EntityArmorStand)
            && !(living instanceof EntityWarden)
            && !living.isEntityInvulnerable()
            && living.getHealth() > 0.0F
            && !living.isDead;
    }

    /** closerThan(entity, across, up or down). */
    boolean closerThan(Entity e, double horizontal, double vertical) {
        double dx = e.posX - this.posX;
        double dz = e.posZ - this.posZ;
        return dx * dx + dz * dz < horizontal * horizontal && Math.abs(e.posY - this.posY) < vertical;
    }

    // ------------------------------------------------------------------ hearing (VibrationSystem)

    /** Listener.handleGameEvent: an event within 16 it may hear, nearer than the others of the tick, not behind wool. */
    void offerVibration(double x, double y, double z, Entity source) {
        if (this.isDead || getHealth() <= 0.0F
            || this.brain.hasMemoryValue(Memory.VIBRATION_COOLDOWN)
            || isDiggingOrEmerging()
            || this.travelArrival >= 0) {
            return;
        }
        Entity owner = owner(source);
        if (source instanceof EntityLivingBase && !canTargetEntity(source)) {
            return;
        }
        double ey = this.posY + getEyeHeight();
        double d = (x - this.posX) * (x - this.posX) + (y - ey) * (y - ey) + (z - this.posZ) * (z - this.posZ);
        if (d > LISTENER_RADIUS * LISTENER_RADIUS || this.heardDistance >= 0.0D && d >= this.heardDistance) {
            return;
        }
        if (com.futureold.block.Vibrations.occludedBetween(this.worldObj, x, y, z, this.posX, ey, this.posZ)) {
            return;
        }
        this.heardDistance = d;
        this.heardTick = this.worldObj.getTotalWorldTime();
        this.heardPos = new double[] { x, y, z };
        this.heardSource = source;
        this.heardOwner = owner;
    }

    /** A projectile's shooter. */
    private static Entity owner(Entity source) {
        if (source instanceof EntityArrow) {
            return ((EntityArrow) source).shootingEntity;
        }
        if (source instanceof EntityThrowable) {
            return ((EntityThrowable) source).getThrower();
        }
        if (source instanceof EntityFireball) {
            return ((EntityFireball) source).shootingEntity;
        }
        return null;
    }

    /** VibrationSystem.Ticker: the vibration starts its way the next tick and arrives a tick a block later. */
    private void tickVibration() {
        long now = this.worldObj.getTotalWorldTime();
        if (this.heardDistance >= 0.0D && this.travelArrival < 0 && this.heardTick < now) {
            int ticks = MathHelper.floor_double(Math.sqrt(this.heardDistance));
            this.travelArrival = now + Math.max(ticks, 1) - 1;
            this.travelPos = this.heardPos;
            this.travelSource = this.heardSource;
            this.travelOwner = this.heardOwner;
            FutureOld.proxy.vibrationTo(
                this.worldObj,
                this.heardPos[0],
                this.heardPos[1],
                this.heardPos[2],
                this.posX,
                this.posY + getEyeHeight(),
                this.posZ,
                Math.max(1, ticks));
            this.heardDistance = -1.0D;
            this.heardSource = this.heardOwner = null;
        }
        if (this.travelArrival >= 0 && now >= this.travelArrival) {
            this.travelArrival = -1;
            onReceiveVibration(this.travelPos, this.travelSource, this.travelOwner);
            this.travelSource = this.travelOwner = null;
        }
    }

    /** Vibration heard: tendrils click, anger rises and it goes to investigate. */
    private void onReceiveVibration(double[] pos, Entity source, Entity owner) {
        if (this.isDead || getHealth() <= 0.0F) {
            return;
        }
        this.brain.setMemoryWithExpiry(Memory.VIBRATION_COOLDOWN, Boolean.TRUE, 40L);
        this.worldObj.setEntityState(this, (byte) 61);
        playSound(FutureOld.MOD_ID + ":entity.warden.tendril_clicks", 5.0F, getSoundPitch());
        int[] suspicious = { MathHelper.floor_double(pos[0]), MathHelper.floor_double(pos[1]),
            MathHelper.floor_double(pos[2]) };
        if (owner != null) {
            if (getDistanceSqToEntity(owner) < 30.0D * 30.0D) {
                if (this.brain.hasMemoryValue(Memory.RECENT_PROJECTILE)) {
                    if (canTargetEntity(owner)) {
                        suspicious = WardenAi.blockPos(owner);
                    }
                    increaseAngerAt(owner);
                } else {
                    increaseAngerAt(owner, 10, true);
                }
            }
            this.brain.setMemoryWithExpiry(Memory.RECENT_PROJECTILE, Boolean.TRUE, 100L);
        } else if (source != null) {
            increaseAngerAt(source);
        }
        if (!isAngry()) {
            EntityLivingBase active = this.angerManagement.getActiveEntity();
            if (owner != null || active == null || active == source) {
                WardenAi.setDisturbanceLocation(this, suspicious);
            }
        }
    }

    // ------------------------------------------------------------------ fighting and being hurt

    /** doHurtTarget: its attack (the client's swing), 30 and a knockback of 1.5 (half of it a push), no boom for 2 s. */
    @Override
    public boolean doHurtTarget(Entity target) {
        this.worldObj.setEntityState(this, (byte) 4);
        playSound(FutureOld.MOD_ID + ":entity.warden.attack_impact", 10.0F, getSoundPitch());
        WardenAi.SonicBoom.setCooldown(this, 40);
        boolean hurt = this.ai.doHurtTarget(target);
        if (hurt && target instanceof EntityLivingBase) {
            float yaw = this.rotationYaw * (float) Math.PI / 180.0F;
            Armor.knockback((EntityLivingBase) target, 1.5D * 0.5D, MathHelper.sin(yaw), -MathHelper.cos(yaw));
            this.motionX *= 0.6D;
            this.motionZ *= 0.6D;
        }
        return hurt;
    }

    /** Invulnerable while digging or emerging; an attacker angers it and may become its target. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isDiggingOrEmerging() && !source.canHarmInCreative()) {
            return false;
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (!this.worldObj.isRemote && !isDiggingOrEmerging()) {
            Entity attacker = source.getEntity();
            if (attacker != null) {
                increaseAngerAt(attacker, AngerManagement.ANGRY + 20, false);
            }
            if (!this.brain.hasMemoryValue(Memory.ATTACK_TARGET) && attacker instanceof EntityLivingBase
                && (source.getSourceOfDamage() == attacker || getDistanceSqToEntity(attacker) < 25.0D)) {
                startFighting((EntityLivingBase) attacker);
            }
        }
        return hurt;
    }

    /** doPush: what it bumps into angers it (once a second) and is where it looks. */
    @Override
    protected void collideWithEntity(Entity entity) {
        if (!this.worldObj.isRemote && !this.brain.hasMemoryValue(Memory.TOUCH_COOLDOWN)) {
            this.brain.setMemoryWithExpiry(Memory.TOUCH_COOLDOWN, Boolean.TRUE, 20L);
            increaseAngerAt(entity);
            WardenAi.setDisturbanceLocation(this, WardenAi.blockPos(entity));
        }
        super.collideWithEntity(entity);
    }

    @Override
    public boolean canBePushed() {
        return !isDiggingOrEmerging() && super.canBePushed();
    }

    /** canRide: nothing. */
    @Override
    public void mountEntity(Entity entity) {
        if (entity == null) {
            super.mountEntity(null);
        }
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    /** Its loot table: a sculk catalyst. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Block catalyst = com.futureold.block.ModBlocks.get("sculk_catalyst");
        if (catalyst != null) {
            entityDropItem(
                new net.minecraft.item.ItemStack(catalyst, 1, com.futureold.block.ModBlocks.metaOf("sculk_catalyst")),
                0.0F);
        }
    }

    // ------------------------------------------------------------------ spawning

    /** finalizeSpawn: it will not dig back in for a minute. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        this.brain.setMemoryWithExpiry(Memory.DIG_COOLDOWN, Boolean.TRUE, 1200L);
        return super.onSpawnWithEgg(data);
    }

    /** finalizeSpawn of EntitySpawnReason.TRIGGERED (a shrieker's): it comes up out of the ground. */
    public void emerge() {
        setPose(EMERGING);
        this.brain.setMemoryWithExpiry(Memory.IS_EMERGING, Boolean.TRUE, WardenAi.EMERGE_DURATION);
        playSound(FutureOld.MOD_ID + ":entity.warden.agitated", 5.0F, 1.0F);
    }

    /** checkSpawnObstruction: no entity, liquid nor block in its place. */
    public boolean canSpawnHere() {
        return this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected float getSoundVolume() {
        return 4.0F;
    }

    @Override
    protected String getLivingSound() {
        return getPose() != ROARING && !isDiggingOrEmerging() ? angerSound(false) : null;
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.warden.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.warden.death";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(FutureOld.MOD_ID + ":entity.warden.step", 10.0F, 1.0F);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setTag("anger", this.angerManagement.save());
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.angerManagement = new AngerManagement(this::canTargetEntity, this.rand);
        this.angerManagement.load(tag.getCompoundTag("anger"));
        this.brain.load(tag.getCompoundTag("Brain"));
        syncClientAngerLevel();
    }

    // ------------------------------------------------------------------ navigation

    /** Warden's navigation: on the ground, its path's lengths measured across only (Warden.1.1's distance). */
    private static final class Navigation extends GroundPathNavigation {

        Navigation(MobAi ai) {
            super(ai);
        }

        @Override
        protected PathFinder createPathFinder(NodeEvaluator nodeEvaluator, int maxVisitedNodes) {
            return new PathFinder(nodeEvaluator, maxVisitedNodes) {

                @Override
                protected float distance(Node from, Node to) {
                    return from.distanceToXZ(to);
                }
            };
        }
    }
}
