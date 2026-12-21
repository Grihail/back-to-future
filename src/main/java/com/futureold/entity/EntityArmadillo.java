package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.BodyRotationControl;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ItemBrush;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Armadillo: rolls up into its shell when scared, sheds scutes, scares spiders. */
public class EntityArmadillo extends EntityModAnimal implements BrainMob {

    public static final float BABY_SCALE = 0.6F;
    public static final float MAX_HEAD_ROTATION_EXTENT = 32.5F;
    private static final float ADULT_WIDTH = 0.7F, ADULT_HEIGHT = 0.65F, ADULT_EYE_HEIGHT = 0.26F;
    private static final float BABY_EYE_HEIGHT = 0.21875F;
    private static final double SCARE_DISTANCE_HORIZONTAL = 7.0D;
    private static final double SCARE_DISTANCE_VERTICAL = 2.0D;
    /** AgeableMobGroupData(true)'s chance of a baby after a group's first. */
    private static final float GROUP_BABY_SPAWN_CHANCE = 0.05F;
    /** The entity event of a peek. */
    private static final byte PEEK_EVENT = 64;

    // ArmadilloAi
    private static final float SPEED_MULTIPLIER_WHEN_PANICKING = 2.0F;
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 1.0F;
    private static final float SPEED_MULTIPLIER_WHEN_TEMPTED = 1.25F;
    private static final float SPEED_MULTIPLIER_WHEN_FOLLOWING_ADULT = 1.25F;
    private static final float SPEED_MULTIPLIER_WHEN_MAKING_LOVE = 1.0F;
    private static final double DEFAULT_CLOSE_ENOUGH_DIST = 2.0D;
    private static final double BABY_CLOSE_ENOUGH_DIST = 1.0D;
    /** ARMADILLO_SCARE_DETECTED: its scan rate and the danger's time to live. */
    private static final int SCARE_CHECK_RATE = 5;
    private static final int DANGER_TIME_TO_LIVE = 80;

    /** ArmadilloState, its id the DataWatcher's byte. */
    private static final int DATA_ARMADILLO_STATE = 16;

    public enum State {

        IDLE("idle", false, 0) {

            @Override
            public boolean shouldHideInShell(long ticksInState) {
                return false;
            }
        },
        ROLLING("rolling", true, 10) {

            @Override
            public boolean shouldHideInShell(long ticksInState) {
                return ticksInState > 5L;
            }
        },
        SCARED("scared", true, 50) {

            @Override
            public boolean shouldHideInShell(long ticksInState) {
                return true;
            }
        },
        UNROLLING("unrolling", true, 30) {

            @Override
            public boolean shouldHideInShell(long ticksInState) {
                return ticksInState < 26L;
            }
        };

        public final String serializedName;
        private final boolean isThreatened;
        private final int animationDuration;

        State(String name, boolean isThreatened, int animationDuration) {
            this.serializedName = name;
            this.isThreatened = isThreatened;
            this.animationDuration = animationDuration;
        }

        public abstract boolean shouldHideInShell(long ticksInState);

        public boolean isThreatened() {
            return this.isThreatened;
        }

        public int animationDuration() {
            return this.animationDuration;
        }

        /** BY_ID (OutOfBoundsStrategy.ZERO). */
        static State byId(int id) {
            State[] all = values();
            return id >= 0 && id < all.length ? all[id] : IDLE;
        }

        /** CODEC: by its name, IDLE for one it doesn't know. */
        static State byName(String name) {
            for (State s : values()) {
                if (s.serializedName.equals(name)) {
                    return s;
                }
            }
            return IDLE;
        }
    }

    private final Brain<EntityArmadillo> brain;
    private final BodyRotationControl bodyControl;
    private long inStateTicks;
    /** The client's last state: its change starts the count again (onSyncedDataUpdated). */
    private State lastState = State.IDLE;
    public final AnimationState rollOutAnimationState = new AnimationState();
    public final AnimationState rollUpAnimationState = new AnimationState();
    public final AnimationState peekAnimationState = new AnimationState();
    private int scuteTime;
    private boolean peekReceivedClient;

    public EntityArmadillo(World world) {
        super(world);
        setSize(ADULT_WIDTH, ADULT_HEIGHT);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.navigation.setCanFloat(true);
        // Animal's
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.ai.setPathfindingMalus(PathType.POWDER_SNOW, -1.0F);
        this.ai.setPathfindingMalus(PathType.ON_TOP_OF_POWDER_SNOW, -1.0F);
        this.bodyControl = new BodyRotationControl(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityArmadillo>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(EntityArmadillo::isFood, 10.0D),
                new Sensor.Adult<>(),
                new Sensor.MobSensor<EntityArmadillo>(
                    SCARE_CHECK_RATE,
                    EntityArmadillo::isScaredBy,
                    EntityArmadillo::canStayRolledUp,
                    Memory.DANGER_DETECTED_RECENTLY,
                    DANGER_TIME_TO_LIVE)));
        addActivities();
        this.scuteTime = pickNextScuteDropTime();
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityArmadillo.class, "armadillo", 53, mod, 160, 3, true);
    }

    // ------------------------------------------------------------------ the armadillo's data

    public static final class Data {

        /** armadillo_food (items), armadillo_spawnable_on (blocks), the shed and brushed off items: references. */
        public List<String> food = Collections.emptyList();
        public List<String> spawnable_on = Collections.emptyList();
        public List<String> shed = Collections.emptyList();
        public List<String> brush = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityArmadillo.class.getResourceAsStream("/assets/futureold/armadillos.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("armadillos.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** armadillo_food: the spider eye. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    // ------------------------------------------------------------------ attributes, size

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_ARMADILLO_STATE, (byte) State.IDLE.ordinal());
    }

    /** createAttributes: Animal's (follow range 16, tempt range 10), health 12, speed 0.14. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.14F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    /** getDefaultDimensions: a baby's BABY_DIMENSIONS (0.6 of the adult's). */
    @Override
    public void setScaleForAge(boolean child) {
        float scale = child ? BABY_SCALE : 1.0F;
        EntityHoglin.resize(this, ADULT_WIDTH * scale, ADULT_HEIGHT * scale);
    }

    @Override
    public float getEyeHeight() {
        return isChild() ? BABY_EYE_HEIGHT : ADULT_EYE_HEIGHT;
    }

    /** getAgeScale: a baby's 0.6. */
    public float getAgeScale() {
        return isChild() ? BABY_SCALE : 1.0F;
    }

    // ------------------------------------------------------------------ the state

    public State getState() {
        return State.byId(this.dataWatcher.getWatchableObjectByte(DATA_ARMADILLO_STATE));
    }

    /** switchToState: a new one starts the count again (SynchedEntityData.set calls onSyncedDataUpdated on change). */
    public void switchToState(State state) {
        if (state != getState()) {
            this.dataWatcher.updateObject(DATA_ARMADILLO_STATE, (byte) state.ordinal());
            this.inStateTicks = 0L;
        }
    }

    public boolean isScared() {
        return getState() != State.IDLE;
    }

    public boolean shouldHideInShell() {
        return getState().shouldHideInShell(this.inStateTicks);
    }

    public boolean shouldSwitchToScaredState() {
        return getState() == State.ROLLING && this.inStateTicks > State.ROLLING.animationDuration();
    }

    /** isScaredBy: in its box grown 7 about and 2 up and down, the undead, what last hurt it, a sprinting or riding player. */
    public boolean isScaredBy(EntityLivingBase livingEntity) {
        if (!this.boundingBox.expand(SCARE_DISTANCE_HORIZONTAL, SCARE_DISTANCE_VERTICAL, SCARE_DISTANCE_HORIZONTAL)
            .intersectsWith(livingEntity.boundingBox)) {
            return false;
        } else if (livingEntity.isEntityUndead()) {
            return true;
        } else if (getAITarget() == livingEntity) {
            return true;
        } else if (livingEntity instanceof EntityPlayer) {
            return livingEntity.isSprinting() || livingEntity.ridingEntity != null;
        }
        return false;
    }

    /** canStayRolledUp: not panicking, in a liquid, leashed, riding or ridden. */
    public boolean canStayRolledUp() {
        return !isPanicking() && !isInLiquid() && !getLeashed() && this.ridingEntity == null && this.riddenByEntity == null;
    }

    private boolean isInLiquid() {
        return isInWater() || handleLavaMovement();
    }

    /** rollUp: it stops, falls out of love, and rolls (its sound, a vibration). */
    public void rollUp() {
        if (!isScared()) {
            stopInPlace();
            resetInLove();
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this); // entity_action
            makeSound(sound("roll"));
            switchToState(State.ROLLING);
        }
    }

    /** rollOut: idle again (its sound, a vibration). */
    public void rollOut() {
        if (isScared()) {
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this); // entity_action
            makeSound(sound("unroll_finish"));
            switchToState(State.IDLE);
        }
    }

    /** Mob.stopInPlace: no path, no input, no motion. */
    private void stopInPlace() {
        this.ai.navigation.stop();
        this.moveStrafing = 0.0F;
        this.ai.yya = 0.0F;
        this.ai.setSpeed(0.0F);
        this.motionX = 0.0D;
        this.motionY = 0.0D;
        this.motionZ = 0.0D;
    }

    // ------------------------------------------------------------------ the brain (ArmadilloAi)

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    /** ARMADILLO_ROLLING_OUT: with no danger left, a scared one rolls out. */
    private static OneShot<EntityArmadillo> rollingOut() {
        return OneShot.create(
            Behaviors.mem(Memory.DANGER_DETECTED_RECENTLY, Memory.Status.VALUE_ABSENT),
            (OneShot.Trigger<EntityArmadillo>) (level, body, timestamp) -> {
                if (body.isScared()) {
                    body.rollOut();
                    return true;
                }
                return false;
            });
    }

    /** ArmadilloAi.getActivities. */
    private void addActivities() {
        Brain<EntityArmadillo> b = this.brain;
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityArmadillo>(0.8F),
            new ArmadilloPanic(SPEED_MULTIPLIER_WHEN_PANICKING),
            new Behaviors.LookAtTargetSink<EntityArmadillo>(45, 90),
            new Behaviors.MoveToTargetSink<EntityArmadillo>() {

                /** ArmadilloAi$1: not while scared. */
                @Override
                protected boolean checkExtraStartConditions(World level, EntityArmadillo body) {
                    return !body.isScared() && super.checkExtraStartConditions(level, body);
                }
            },
            new Behaviors.CountDownCooldownTicks<EntityArmadillo>(Memory.TEMPTATION_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityArmadillo>(Memory.GAZE_COOLDOWN_TICKS),
            rollingOut());
        b.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            0,
            Behaviors.<EntityArmadillo>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            1,
            new Behaviors.AnimalMakeLove<EntityArmadillo>(EntityArmadillo.class, SPEED_MULTIPLIER_WHEN_MAKING_LOVE, 1),
            2,
            GateBehavior.<EntityArmadillo>runOne(
                Collections.emptyMap(),
                new Behaviors.FollowTemptation<EntityArmadillo>(
                    mob -> SPEED_MULTIPLIER_WHEN_TEMPTED,
                    mob -> mob.isChild() ? BABY_CLOSE_ENOUGH_DIST : DEFAULT_CLOSE_ENOUGH_DIST,
                    false),
                1,
                Behaviors.<EntityArmadillo>babyFollowAdult(5, 16, SPEED_MULTIPLIER_WHEN_FOLLOWING_ADULT),
                1),
            3,
            new Behaviors.RandomLookAround<EntityArmadillo>(150, 250, 30.0F, 0.0F, 0.0F),
            4,
            GateBehavior.<EntityArmadillo>runOne(
                Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT),
                Behaviors.<EntityArmadillo>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
                1,
                Behaviors.<EntityArmadillo>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3),
                1,
                new Behaviors.DoNothing<EntityArmadillo>(30, 60),
                1));
        b.addActivity(
            Activity.PANIC,
            Behaviors.mem(
                Memory.DANGER_DETECTED_RECENTLY,
                Memory.Status.VALUE_PRESENT,
                Memory.IS_PANICKING,
                Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            new ArmadilloBallUp());
    }

    /** ArmadilloPanic: AnimalPanic of panic_environmental_causes that rolls it out first. */
    private static final class ArmadilloPanic extends Behaviors.AnimalPanic<EntityArmadillo> {

        ArmadilloPanic(float speedMultiplier) {
            super(speedMultiplier, Goals::isPanicEnvironmentalCause);
        }

        @Override
        protected void start(World level, EntityArmadillo armadillo, long timestamp) {
            armadillo.rollOut();
            super.start(level, armadillo, timestamp);
        }
    }

    /** Rolls up when threatened, peeks out while danger is near, unrolls when it's gone. */
    private static final class ArmadilloBallUp extends Behavior<EntityArmadillo> {

        private static final int BALL_UP_STAY_IN_STATE = 5 * 60 * 20;
        private static final int TICKS_DELAY_TO_DETERMINE_IF_DANGER_IS_STILL_AROUND = 5;
        private static final int DANGER_DETECTED_RECENTLY_DANGER_THRESHOLD = 75;
        private int nextPeekTimer;
        private boolean dangerWasAround;

        ArmadilloBallUp() {
            super(Collections.emptyMap(), BALL_UP_STAY_IN_STATE);
        }

        @Override
        protected void tick(World level, EntityArmadillo body, long timestamp) {
            super.tick(level, body, timestamp);
            if (this.nextPeekTimer > 0) {
                this.nextPeekTimer--;
            }
            if (body.shouldSwitchToScaredState()) {
                body.switchToState(State.SCARED);
                if (body.onGround) {
                    body.playSound(sound("land"), 1.0F, 1.0F);
                }
            } else {
                State state = body.getState();
                long dangerTickCounter = body.brain.getTimeUntilExpiry(Memory.DANGER_DETECTED_RECENTLY);
                boolean dangerIsAround = dangerTickCounter > DANGER_DETECTED_RECENTLY_DANGER_THRESHOLD;
                if (dangerIsAround != this.dangerWasAround) {
                    this.nextPeekTimer = pickNextPeekTimer(body);
                }
                this.dangerWasAround = dangerIsAround;
                if (state == State.SCARED) {
                    if (this.nextPeekTimer == 0 && body.onGround && dangerIsAround) {
                        level.setEntityState(body, PEEK_EVENT);
                        this.nextPeekTimer = pickNextPeekTimer(body);
                    }
                    if (dangerTickCounter < State.UNROLLING.animationDuration()) {
                        body.playSound(sound("unroll_start"), 1.0F, 1.0F);
                        body.switchToState(State.UNROLLING);
                    }
                } else if (state == State.UNROLLING && dangerTickCounter > State.UNROLLING.animationDuration()) {
                    body.switchToState(State.SCARED);
                }
            }
        }

        /** 50 ticks and 100 to 400 more (nextIntBetweenInclusive). */
        private int pickNextPeekTimer(EntityArmadillo body) {
            return State.SCARED.animationDuration() + 100 + body.rand.nextInt(301);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityArmadillo body) {
            return body.onGround && !body.isInLiquid();
        }

        @Override
        protected boolean canStillUse(World level, EntityArmadillo body, long timestamp) {
            return body.getState()
                .isThreatened();
        }

        @Override
        protected void start(World level, EntityArmadillo body, long timestamp) {
            body.rollUp();
        }

        @Override
        protected void stop(World level, EntityArmadillo body, long timestamp) {
            if (!body.canStayRolledUp()) {
                body.rollOut();
            }
        }
    }

    /** Runs the brain, then sheds a scute when it's time. */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.PANIC, Activity.IDLE));
        if (isEntityAlive() && --this.scuteTime <= 0 && shouldDropLoot()) {
            if (dropAll(data().shed)) {
                playSound(sound("scute_drop"), 1.0F, (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 14, this); // entity_place
            }
            this.scuteTime = pickNextScuteDropTime();
        }
    }

    /** 5 to 10 minutes. */
    private int pickNextScuteDropTime() {
        return this.rand.nextInt(20 * 60 * 5) + 20 * 60 * 5;
    }

    /** LivingEntity.shouldDropLoot: not a baby, doMobLoot. */
    private boolean shouldDropLoot() {
        return !isChild() && this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobLoot");
    }

    /** spawnAtLocation of each item of the table (one roll of its one entry); whether anything dropped. */
    private boolean dropAll(List<String> items) {
        boolean dropped = false;
        for (String ref : items) {
            ItemStack stack = Refs.stack(ref, 1);
            if (stack != null) {
                entityDropItem(stack, 0.0F);
                dropped = true;
            }
        }
        return dropped;
    }

    @Override
    public int getMaxHeadYRot() {
        return isScared() ? 0 : 32;
    }

    // ------------------------------------------------------------------ tick and rotation

    /** tick: the client's animations by the state; a scared one's head kept to its body; the count. */
    @Override
    public void onUpdate() {
        if (this.worldObj.isRemote) {
            State state = getState();
            if (state != this.lastState) {
                this.lastState = state;
                this.inStateTicks = 0L;
            }
        }
        super.onUpdate();
        if (this.worldObj.isRemote) {
            setupAnimationStates();
        }
        if (isScared()) {
            clampHeadRotationToBody();
        }
        this.inStateTicks++;
    }

    /** Mob.clampHeadRotationToBody: the head within its turn of the body. */
    private void clampHeadRotationToBody() {
        float limit = getMaxHeadYRot();
        float headYRot = this.rotationYawHead;
        float delta = MathHelper.wrapAngleTo180_float(this.renderYawOffset - headYRot);
        float targetDelta = MathHelper.clamp_float(delta, -limit, limit);
        this.rotationYawHead = headYRot + delta - targetDelta;
    }

    /** Armadillo$1 (its BodyRotationControl): the body does not turn while it is scared. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        if (!isScared()) {
            this.bodyControl.clientTick();
        }
        return walked;
    }

    private void setupAnimationStates() {
        switch (getState()) {
            case IDLE:
                this.rollOutAnimationState.stop();
                this.rollUpAnimationState.stop();
                this.peekAnimationState.stop();
                break;
            case ROLLING:
                this.rollOutAnimationState.stop();
                this.rollUpAnimationState.startIfStopped(this.ticksExisted);
                this.peekAnimationState.stop();
                break;
            case SCARED:
                this.rollOutAnimationState.stop();
                this.rollUpAnimationState.stop();
                if (this.peekReceivedClient) {
                    this.peekAnimationState.stop();
                    this.peekReceivedClient = false;
                }
                if (this.inStateTicks == 0L) {
                    this.peekAnimationState.start(this.ticksExisted);
                    this.peekAnimationState.fastForward(State.SCARED.animationDuration(), 1.0F);
                } else {
                    this.peekAnimationState.startIfStopped(this.ticksExisted);
                }
                break;
            case UNROLLING:
                this.rollOutAnimationState.startIfStopped(this.ticksExisted);
                this.rollUpAnimationState.stop();
                this.peekAnimationState.stop();
                break;
        }
    }

    /** handleEntityEvent: 64 is a peek (its animation again, its sound). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == PEEK_EVENT && this.worldObj.isRemote) {
            this.peekReceivedClient = true;
            this.worldObj.playSound(this.posX, this.posY, this.posZ, sound("peek"), 1.0F, 1.0F, false);
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ hurting

    /** hurtServer: rolled up, (damage - 1) / 2 (none below 0, as LivingEntity.hurtServer). */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote && isScared()) {
            amount = Math.max((amount - 1.0F) / 2.0F, 0.0F);
        }
        return super.attackEntityFrom(source, amount);
    }

    /** Hurt by something living it rolls up; environmental damage makes it unroll. */
    @Override
    protected void damageEntity(DamageSource source, float amount) {
        super.damageEntity(source, amount);
        if (this.worldObj.isRemote || isEntityInvulnerable() || getHealth() <= 0.0F) {
            return;
        }
        if (source.getEntity() instanceof EntityLivingBase) {
            this.brain.setMemoryWithExpiry(Memory.DANGER_DETECTED_RECENTLY, Boolean.TRUE, DANGER_TIME_TO_LIVE);
            if (canStayRolledUp()) {
                rollUp();
            }
        } else if (Goals.isPanicEnvironmentalCause(source)) {
            rollOut();
        }
    }

    // ------------------------------------------------------------------ interaction and breeding

    /** A brush takes a scute off an adult; scared, it ignores everything else. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (held != null && held.getItem() instanceof ItemBrush && brushOffScute()) {
            if (!this.worldObj.isRemote) {
                held.damageItem(16, player);
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            return true;
        }
        return !isScared() && super.interact(player);
    }

    /** brushOffScute: an adult's brush/armadillo items, its sound and a vibration; whether it was brushed. */
    public boolean brushOffScute() {
        if (isChild()) {
            return false;
        }
        if (!this.worldObj.isRemote) {
            dropAll(data().brush);
            playSound(sound("brush"), 1.0F, 1.0F);
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, this); // entity_interact
        }
        return true;
    }

    /** canFallInLove: not while scared. */
    @Override
    protected boolean canFallInLove() {
        return super.canFallInLove() && !isScared();
    }

    @Override
    protected void playEatingSound() {
        if (!this.worldObj.isRemote) {
            makeSound(sound("eat"));
        }
    }

    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityArmadillo(this.worldObj);
    }

    // ------------------------------------------------------------------ spawning

    /** finalizeSpawn: AgeableMob's (after a group's first, one time in 20 a baby). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= GROUP_BABY_SPAWN_CHANCE) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** Spawns on armadillo_spawnable_on in enough light, with room to stand. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        return ModBlocks.isAnyBlock(data().spawnable_on, this.worldObj, x, y - 1, z)
            && this.worldObj.getFullBlockLightValue(x, y, z) > 8
            && this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    // ------------------------------------------------------------------ moving and water

    /** travel: only the server moves it (the client follows its positions); the client's walk animation. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateWalkAnimation();
            return;
        }
        super.moveEntityWithHeading(strafe, forward);
    }

    /** updateWalkAnimation: towards four times the distance moved (at most 1), 0.4 of the way a tick. */
    private void updateWalkAnimation() {
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float distance = MathHelper.sqrt_double(dx * dx + dz * dz);
        float targetSpeed = this.ridingEntity == null && isEntityAlive() ? Math.min(distance * 4.0F, 1.0F) : 0.0F;
        this.prevLimbSwingAmount = this.limbSwingAmount;
        this.limbSwingAmount += (targetSpeed - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** Uses 26.3's water check for a baby, since 1.7.10's misses one this short. */
    @Override
    public boolean handleWaterMovement() {
        if (!isChild() || !Goals.touchesWater(this)) {
            return super.handleWaterMovement();
        }
        if (!this.inWater && this.ticksExisted > 0) {
            float f = MathHelper.sqrt_double(
                this.motionX * this.motionX * 0.2D + this.motionY * this.motionY + this.motionZ * this.motionZ * 0.2D)
                * 0.2F;
            playSound(
                getSplashSound(),
                Math.min(f, 1.0F),
                1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.4F);
        }
        this.fallDistance = 0.0F;
        this.inWater = true;
        extinguish();
        return true;
    }

    // ------------------------------------------------------------------ sounds

    static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.armadillo." + event;
    }

    /** LivingEntity.makeSound: at its volume and voice pitch (a baby's higher). */
    private void makeSound(String sound) {
        playSound(sound, getSoundVolume(), getSoundPitch());
    }

    @Override
    protected String getLivingSound() {
        return isScared() ? null : sound("ambient");
    }

    @Override
    protected String getHurtSound() {
        return isScared() ? sound("hurt_reduced") : sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    /** playStepSound: at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(sound("step"), 0.15F, 1.0F);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("state", getState().serializedName);
        tag.setInteger("scute_time", this.scuteTime);
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        switchToState(State.byName(tag.getString("state")));
        if (tag.hasKey("scute_time")) {
            this.scuteTime = tag.getInteger("scute_time");
        }
        this.brain.load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ dispensers

    /** The dispenser's brush (DispenseItemBehavior's): an armadillo before it brushed (16 uses), else it fails. */
    public static void registerDispensing(Item brush) {
        BlockDispenser.dispenseBehaviorRegistry.putObject(brush, new IBehaviorDispenseItem() {

            @Override
            public ItemStack dispense(IBlockSource source, ItemStack stack) {
                EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
                int x = source.getXInt() + facing.getFrontOffsetX();
                int y = source.getYInt() + facing.getFrontOffsetY();
                int z = source.getZInt() + facing.getFrontOffsetZ();
                World world = source.getWorld();
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
                boolean success = false;
                for (Object o : world.getEntitiesWithinAABB(EntityArmadillo.class, box)) {
                    if (((EntityArmadillo) o).brushOffScute()) {
                        if (stack.attemptDamageItem(16, world.rand)) {
                            stack.stackSize--;
                            stack.setItemDamage(0);
                        }
                        success = true;
                        break;
                    }
                }
                // OptionalDispenseItemBehavior: its click or fail sound, then the smoke
                world.playAuxSFX(success ? 1000 : 1001, source.getXInt(), source.getYInt(), source.getZInt(), 0);
                world.playAuxSFX(
                    2000,
                    source.getXInt(),
                    source.getYInt(),
                    source.getZInt(),
                    facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
                return stack;
            }
        });
    }

    // ------------------------------------------------------------------ spiders

    /** Spiders flee armadillos that are not rolled up. */
    public static final class SpiderAvoid {

        private static final float MAX_DIST = 6.0F;
        private static final double WALK_SPEED_MODIFIER = 1.0D, SPRINT_SPEED_MODIFIER = 1.2D;
        private static final Map<EntitySpider, SpiderAvoid> RUNNING = new WeakHashMap<>();

        private final EntityArmadillo toAvoid;
        private final PathEntity path;

        private SpiderAvoid(EntityArmadillo toAvoid, PathEntity path) {
            this.toAvoid = toAvoid;
            this.path = path;
        }

        /** The spider's AI step while it flees; false: its own runs. */
        public static boolean tick(EntitySpider spider) {
            SpiderAvoid running = RUNNING.get(spider);
            if (running == null && spider.ticksExisted % 2 == 0) {
                running = canUse(spider);
                if (running != null) {
                    RUNNING.put(spider, running);
                }
            }
            if (running == null) {
                return false;
            }
            if (running.path.isFinished() || !running.followPath(spider)) {
                // stop: the spider's own path again
                RUNNING.remove(spider);
                spider.setPathToEntity(null);
                return false;
            }
            return true;
        }

        private static SpiderAvoid canUse(EntitySpider spider) {
            EntityArmadillo nearest = null;
            double best = -1.0D;
            for (Object o : spider.worldObj
                .getEntitiesWithinAABB(EntityArmadillo.class, spider.boundingBox.expand(MAX_DIST, 3.0D, MAX_DIST))) {
                EntityArmadillo a = (EntityArmadillo) o;
                double d = a.getDistanceSqToEntity(spider);
                // TargetingConditions.forCombat().range(6): alive, in range, seen
                if (a.isScared() || !a.isEntityAlive() || d >= MAX_DIST * MAX_DIST || !spider.canEntityBeSeen(a)) {
                    continue;
                }
                if (best == -1.0D || d < best) {
                    best = d;
                    nearest = a;
                }
            }
            if (nearest == null) {
                return null;
            }
            Vec3 pos = RandomPositionGenerator.findRandomTargetBlockAwayFrom(
                spider,
                16,
                7,
                Vec3.createVectorHelper(nearest.posX, nearest.posY, nearest.posZ));
            if (pos == null || nearest.getDistanceSq(pos.xCoord, pos.yCoord, pos.zCoord) < best) {
                return null;
            }
            PathEntity path = spider.worldObj.getEntityPathToXYZ(
                spider,
                MathHelper.floor_double(pos.xCoord),
                MathHelper.floor_double(pos.yCoord),
                MathHelper.floor_double(pos.zCoord),
                16.0F,
                true,
                false,
                false,
                true);
            return path != null ? new SpiderAvoid(nearest, path) : null;
        }

        /** EntityCreature.updateEntityActionState's following of a path, at the goal's speed; false when done. */
        private boolean followPath(EntitySpider spider) {
            int feetY = MathHelper.floor_double(spider.boundingBox.minY + 0.5D);
            boolean inLiquid = spider.isInWater() || spider.handleLavaMovement();
            spider.rotationPitch = 0.0F;
            Vec3 next = this.path.getPosition(spider);
            double reach = spider.width * 2.0F;
            while (next != null && next.squareDistanceTo(spider.posX, next.yCoord, spider.posZ) < reach * reach) {
                this.path.incrementPathIndex();
                next = this.path.isFinished() ? null : this.path.getPosition(spider);
            }
            spider.setJumping(false);
            if (next == null) {
                return false;
            }
            double speedModifier = spider.getDistanceSqToEntity(this.toAvoid) < 49.0D ? SPRINT_SPEED_MODIFIER
                : WALK_SPEED_MODIFIER;
            double dx = next.xCoord - spider.posX;
            double dz = next.zCoord - spider.posZ;
            float yaw = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
            float turn = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(yaw - spider.rotationYaw), -30.0F, 30.0F);
            spider.rotationYaw += turn;
            spider.moveForward = (float) (spider.getEntityAttribute(SharedMonsterAttributes.movementSpeed)
                .getAttributeValue() * speedModifier);
            spider.moveStrafing = 0.0F;
            if (next.yCoord - feetY > 0.0D || spider.isCollidedHorizontally
                || inLiquid && spider.getRNG().nextFloat() < 0.8F) {
                spider.setJumping(true);
            }
            return true;
        }
    }
}
