package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeHooks;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.BodyRotationControl;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The camel: rideable by two, dashes on the jump bar, sits and stands, eats cactus; brain from CamelAi. */
public class EntityCamel extends EntityModAnimal implements BrainMob, SeatVehicle {

    public static final int GUI = 10;
    public static final float BABY_SCALE = 0.6F;
    public static final int DASH_COOLDOWN_TICKS = 55;
    public static final int MAX_HEAD_Y_ROT = 30;
    private static final float RUNNING_SPEED_BONUS = 0.1F;
    private static final float DASH_VERTICAL_MOMENTUM = 1.4285F;
    private static final float DASH_HORIZONTAL_MOMENTUM = 22.2222F;
    public static final int SITDOWN_DURATION_TICKS = 40;
    public static final int STANDUP_DURATION_TICKS = 52;
    private static final int IDLE_MINIMAL_DURATION_TICKS = 80;
    private static final float SITTING_HEIGHT_DIFFERENCE = 1.43F;
    private static final float WIDTH = 1.7F;
    private static final float HEIGHT = 2.375F;
    private static final int MAX_PASSENGERS = 2;

    private static final int DATA_DASH = 16;
    private static final int DATA_POSE_TICK_HIGH = 17;
    private static final int DATA_POSE_TICK_LOW = 18;
    private static final int DATA_SADDLE = 19;

    public final AnimationState sitAnimationState = new AnimationState();
    public final AnimationState sitPoseAnimationState = new AnimationState();
    public final AnimationState sitUpAnimationState = new AnimationState();
    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState dashAnimationState = new AnimationState();

    private final Brain<EntityCamel> brain;
    private final BodyRotationControl bodyControl;
    private int dashCooldown;
    private int idleAnimationTimeout;
    /** AbstractHorse's. */
    protected float playerJumpPendingScale;
    private boolean eating;
    private int eatingCounter;
    private int temper;
    private boolean tame = true;
    private boolean bred;
    /** The dash flag as it was last tick (onSyncedDataUpdated on the client). */
    private boolean lastDash;
    /** The passengers' seats, the second's (server). */
    private final List<EntityBoatSeat> seats = new ArrayList<>();
    /** The camel's own walk animation (WalkAnimationState: its target speed and position scale). */
    private float walkSpeed;

    public EntityCamel(World world) {
        super(world);
        setSize(WIDTH, HEIGHT);
        // Attributes.STEP_HEIGHT: 1.5
        this.stepHeight = 1.5F;
        this.ai.moveControl = new CamelMoveControl();
        this.ai.lookControl = new CamelLookControl();
        GroundPathNavigation navigation = new GroundPathNavigation(this.ai);
        navigation.setCanFloat(true);
        navigation.setCanWalkOverFences(true);
        this.ai.navigation = navigation;
        this.bodyControl = new BodyRotationControl(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityCamel>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(this::isFood, 10.0D),
                new Sensor.Adult<>()));
        addActivities(this.brain);
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityCamel.class, "camel", 44, mod, 160, 3, true);
    }

    // ------------------------------------------------------------------ the camel's data

    public static final class Data {

        /** camel_food, camel_husk_food (references). */
        public List<String> food = Collections.emptyList();
        public List<String> husk_food = Collections.emptyList();
        /** camels_spawnable_on, camel_sand_step_sound_blocks (references). */
        public List<String> spawnable_on = Collections.emptyList();
        public List<String> sand_step = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityCamel.class.getResourceAsStream("/assets/futureold/camels.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("camels.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** isFood: camel_food (cactus). */
    public boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return stack != null && isFood(stack);
    }

    // ------------------------------------------------------------------ synced data

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_DASH, (byte) 0);
        this.dataWatcher.addObject(DATA_POSE_TICK_HIGH, 0);
        this.dataWatcher.addObject(DATA_POSE_TICK_LOW, 0);
        this.dataWatcher.addObjectByDataType(DATA_SADDLE, 5);
    }

    public boolean isDashing() {
        return this.dataWatcher.getWatchableObjectByte(DATA_DASH) != 0;
    }

    public void setDashing(boolean dashing) {
        if (dashing != isDashing()) {
            this.dataWatcher.updateObject(DATA_DASH, (byte) (dashing ? 1 : 0));
            onDashChanged();
        }
    }

    /** onSyncedDataUpdated(DASH): the cooldown starts if it was over. */
    private void onDashChanged() {
        if (this.ticksExisted > 0) {
            this.dashCooldown = this.dashCooldown == 0 ? DASH_COOLDOWN_TICKS : this.dashCooldown;
        }
        this.lastDash = isDashing();
    }

    /** LAST_POSE_CHANGE_TICK: the game time of its last pose change, less than 0 while it sits. */
    public long lastPoseChangeTick() {
        return (long) this.dataWatcher.getWatchableObjectInt(DATA_POSE_TICK_HIGH) << 32
            | this.dataWatcher.getWatchableObjectInt(DATA_POSE_TICK_LOW) & 0xFFFFFFFFL;
    }

    public void resetLastPoseChangeTick(long syncedPoseTickTime) {
        this.dataWatcher.updateObject(DATA_POSE_TICK_HIGH, (int) (syncedPoseTickTime >> 32));
        this.dataWatcher.updateObject(DATA_POSE_TICK_LOW, (int) syncedPoseTickTime);
        refreshDimensions();
    }

    private void resetLastPoseChangeTickToFullStand(long currentTime) {
        resetLastPoseChangeTick(Math.max(0L, currentTime - STANDUP_DURATION_TICKS - 1L));
    }

    public ItemStack getSaddle() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_SADDLE);
    }

    public boolean isSaddled() {
        return getSaddle() != null;
    }

    /** setItemSlot(SADDLE), with onEquipItem: its saddle sound and EQUIP (5) or UNEQUIP (4), of one in the world. */
    public void setSaddle(ItemStack stack) {
        ItemStack old = getSaddle();
        this.dataWatcher.updateObject(DATA_SADDLE, stack == null ? null : stack.copy());
        if (stack == null) {
            this.dataWatcher.setObjectWatched(DATA_SADDLE);
        }
        if (this.worldObj == null || this.worldObj.isRemote || this.ticksExisted == 0 || !this.addedToChunk
            || (old == null) == (stack == null)) {
            return;
        }
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, stack != null ? 5 : 4, this);
        if (stack != null) {
            playSound(getSaddleSound(), 1.0F, 1.0F);
        }
    }

    /** canUseSlot(SADDLE): alive, grown and tamed. */
    public boolean canUseSaddleSlot() {
        return isEntityAlive() && !isChild() && isTamed();
    }

    // ------------------------------------------------------------------ attributes, size and pose

    /** createAttributes: AbstractHorse's (follow range 16), health 32, speed 0.09. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(32.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.09F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    /** Attributes.JUMP_STRENGTH: 0.42. */
    protected double jumpStrength() {
        return 0.42F;
    }

    private double movementSpeed() {
        return getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
    }

    /** getDefaultDimensions: standing or sitting, grown or a baby. */
    private float[] dimensions(boolean sitting) {
        if (isChild()) {
            return sitting ? new float[] { 0.95F, 0.425F } : new float[] { 0.95F, 1.4F };
        }
        return sitting ? new float[] { WIDTH, HEIGHT - SITTING_HEIGHT_DIFFERENCE } : new float[] { WIDTH, HEIGHT };
    }

    /** refreshDimensions: by its pose (sitting while the pose tick is under 0) and age. */
    private void refreshDimensions() {
        float[] d = dimensions(isCamelSitting());
        EntityHoglin.resize(this, d[0], d[1]);
    }

    @Override
    public void setScaleForAge(boolean child) {
        refreshDimensions();
    }

    @Override
    public float getEyeHeight() {
        boolean sitting = isCamelSitting();
        if (isChild()) {
            return sitting ? 0.41F : 1.38F;
        }
        return sitting ? 0.845F : 2.275F;
    }

    /** getAgeScale: a baby's 0.6. */
    public float getAgeScale() {
        return isChild() ? BABY_SCALE : 1.0F;
    }

    public boolean isCamelSitting() {
        return lastPoseChangeTick() < 0L;
    }

    public boolean isCamelVisuallySitting() {
        return getPoseTime() < 0L != isCamelSitting();
    }

    public boolean isInPoseTransition() {
        long poseTime = getPoseTime();
        return poseTime < (isCamelSitting() ? SITDOWN_DURATION_TICKS : STANDUP_DURATION_TICKS);
    }

    private boolean isVisuallySittingDown() {
        return isCamelSitting() && getPoseTime() < SITDOWN_DURATION_TICKS && getPoseTime() >= 0L;
    }

    public long getPoseTime() {
        return this.worldObj.getTotalWorldTime() - Math.abs(lastPoseChangeTick());
    }

    public boolean refuseToMove() {
        return isCamelSitting() || isInPoseTransition();
    }

    /** canCamelChangePose: its box of the other pose would not be in blocks (wouldNotSuffocateAtTargetPose). */
    public boolean canCamelChangePose() {
        float[] d = dimensions(!isCamelSitting());
        double w = d[0] / 2.0D - 1.0E-7D;
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            this.posX - w,
            this.boundingBox.minY + 1.0E-7D,
            this.posZ - w,
            this.posX + w,
            this.boundingBox.minY + d[1] - 1.0E-7D,
            this.posZ + w);
        return this.worldObj.func_147461_a(box)
            .isEmpty();
    }

    /** sitDown: its sit sound, ENTITY_ACTION. */
    public void sitDown() {
        if (!isCamelSitting()) {
            playSound(getSitDownSound(), getSoundVolume(), getSoundPitch());
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
            resetLastPoseChangeTick(-this.worldObj.getTotalWorldTime());
        }
    }

    /** standUp: its stand sound, ENTITY_ACTION. */
    public void standUp() {
        if (isCamelSitting()) {
            playSound(getStandUpSound(), getSoundVolume(), getSoundPitch());
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
            resetLastPoseChangeTick(this.worldObj.getTotalWorldTime());
        }
    }

    /** standUpInstantly: standing as if long since. */
    public void standUpInstantly() {
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
        resetLastPoseChangeTickToFullStand(this.worldObj.getTotalWorldTime());
    }

    // ------------------------------------------------------------------ brain

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    /** CamelAi.getActivities: core and idle. */
    private static void addActivities(Brain<EntityCamel> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityCamel>(0.8F),
            new CamelPanic(4.0F),
            new Behaviors.LookAtTargetSink<EntityCamel>(45, 90),
            new Behaviors.MoveToTargetSink<EntityCamel>(),
            new Behaviors.CountDownCooldownTicks<EntityCamel>(Memory.TEMPTATION_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityCamel>(Memory.GAZE_COOLDOWN_TICKS));
        brain.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            0,
            Behaviors.<EntityCamel>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            1,
            new Behaviors.AnimalMakeLove<EntityCamel>(EntityCamel.class),
            2,
            GateBehavior.<EntityCamel>runOne(
                Collections.emptyMap(),
                new Behaviors.FollowTemptation<EntityCamel>(
                    camel -> 2.5F,
                    camel -> camel.isChild() ? 2.5D : 3.5D,
                    false),
                1,
                OneShot.<EntityCamel>triggerIf(
                    camel -> !camel.refuseToMove(),
                    Behaviors.<EntityCamel>babyFollowAdult(5, 16, 2.5F)),
                1),
            3,
            new Behaviors.RandomLookAround<EntityCamel>(150, 250, 30.0F, 0.0F, 0.0F),
            4,
            GateBehavior.<EntityCamel>runOne(
                Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT),
                OneShot.<EntityCamel>triggerIf(
                    camel -> !camel.refuseToMove(),
                    Behaviors.<EntityCamel>stroll(2.0F, true)),
                1,
                OneShot.<EntityCamel>triggerIf(
                    camel -> !camel.refuseToMove(),
                    Behaviors.<EntityCamel>setWalkTargetFromLookTarget(2.0F, 3)),
                1,
                new RandomSitting(20),
                1,
                new Behaviors.DoNothing<EntityCamel>(30, 60),
                1));
    }

    /** customServerAiStep: the brain, then its activity (idle). */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(Collections.singletonList(Activity.IDLE));
    }

    /** CamelAi.CamelPanic: not while a mob steers it; it stands up at once. */
    private static final class CamelPanic extends Behaviors.AnimalPanic<EntityCamel> {

        CamelPanic(float speedMultiplier) {
            super(speedMultiplier);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityCamel body) {
            return super.checkExtraStartConditions(level, body) && !body.isMobControlled();
        }

        @Override
        protected void start(World level, EntityCamel camel, long timestamp) {
            camel.standUpInstantly();
            super.start(level, camel, timestamp);
        }
    }

    /** Random sitting: once the pose has been held long enough, sits down or stands up where it fits. */
    private static final class RandomSitting extends Behavior<EntityCamel> {

        private final int minimalPoseTicks;

        RandomSitting(int minimalPoseTimeSec) {
            super(Collections.emptyMap());
            this.minimalPoseTicks = minimalPoseTimeSec * 20;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityCamel body) {
            return !body.isInWater() && body.getPoseTime() >= this.minimalPoseTicks
                && !body.getLeashed()
                && body.onGround
                && body.getControllingPassenger() == null
                && body.canCamelChangePose();
        }

        @Override
        protected void start(World level, EntityCamel body, long timestamp) {
            if (body.isCamelSitting()) {
                body.standUp();
            } else if (!body.isPanicking()) {
                body.sitDown();
            }
        }
    }

    /** CamelMoveControl: told to move while it sits (not leashed, not getting up, room to), it stands up. */
    private final class CamelMoveControl extends MoveControl {

        CamelMoveControl() {
            super(EntityCamel.this.ai);
        }

        @Override
        public void tick() {
            EntityCamel camel = EntityCamel.this;
            if (this.operation == Operation.MOVE_TO && !camel.getLeashed()
                && camel.isCamelSitting()
                && !camel.isInPoseTransition()
                && camel.canCamelChangePose()) {
                camel.standUp();
            }
            super.tick();
        }
    }

    /** CamelLookControl: none while it has a controlling passenger. */
    private final class CamelLookControl extends LookControl {

        CamelLookControl() {
            super(EntityCamel.this.ai);
        }

        @Override
        public void tick() {
            if (EntityCamel.this.getControllingPassenger() == null) {
                super.tick();
            }
        }
    }

    @Override
    public int getMaxHeadYRot() {
        return MAX_HEAD_Y_ROT;
    }

    /** CamelBodyRotationControl: its body does not turn while it will not move. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        if (!refuseToMove()) {
            this.bodyControl.clientTick();
        }
        return walked;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onUpdate() {
        if (this.worldObj.isRemote && isDashing() != this.lastDash) {
            onDashChanged();
        }
        super.onUpdate();
        refreshDimensions();
        // Camel.tick
        if (!this.worldObj.isRemote && isDashing() && this.dashCooldown < 50
            && (this.onGround || isInWater() || handleLavaMovement() || this.ridingEntity != null)) {
            setDashing(false);
        }
        if (this.dashCooldown > 0) {
            this.dashCooldown--;
            if (this.dashCooldown == 0 && !this.worldObj.isRemote) {
                playSound(getDashReadySound(), 1.0F, 1.0F);
            }
        }
        if (this.worldObj.isRemote) {
            setupAnimationStates();
        }
        if (refuseToMove()) {
            clampHeadRotationToBody();
        }
        if (!this.worldObj.isRemote && isCamelSitting() && isInWater()) {
            standUpInstantly();
        }
        if (!this.worldObj.isRemote) {
            tickPassengers();
        }
    }

    /** setupAnimationStates: the idle animation every 4 to 6 s, the sitting ones by its pose, the dash's. */
    private void setupAnimationStates() {
        if (this.idleAnimationTimeout <= 0) {
            this.idleAnimationTimeout = this.rand.nextInt(40) + IDLE_MINIMAL_DURATION_TICKS;
            this.idleAnimationState.start(this.ticksExisted);
        } else {
            this.idleAnimationTimeout--;
        }
        if (isCamelVisuallySitting()) {
            this.sitUpAnimationState.stop();
            this.dashAnimationState.stop();
            if (isVisuallySittingDown()) {
                this.sitAnimationState.startIfStopped(this.ticksExisted);
                this.sitPoseAnimationState.stop();
            } else {
                this.sitAnimationState.stop();
                this.sitPoseAnimationState.startIfStopped(this.ticksExisted);
            }
        } else {
            this.sitAnimationState.stop();
            this.sitPoseAnimationState.stop();
            this.dashAnimationState.animateWhen(isDashing(), this.ticksExisted);
            this.sitUpAnimationState.animateWhen(isInPoseTransition() && getPoseTime() >= 0L, this.ticksExisted);
        }
    }

    /** Mob.clampHeadRotationToBody. */
    private void clampHeadRotationToBody() {
        float max = getMaxHeadYRot();
        float headYRot = this.rotationYawHead;
        float delta = MathHelper.wrapAngleTo180_float(this.renderYawOffset - headYRot);
        float clamped = MathHelper.clamp_float(delta, -max, max);
        this.rotationYawHead = headYRot + delta - clamped;
    }

    /** Heals now and then and sometimes "eats grass" on a grass block. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote && isEntityAlive()) {
            if (this.rand.nextInt(900) == 0 && this.deathTime == 0) {
                heal(1.0F);
            }
            if (!this.eating && passengerCount() == 0
                && this.rand.nextInt(300) == 0
                && this.worldObj.getBlock(
                    MathHelper.floor_double(this.posX),
                    MathHelper.floor_double(this.posY) - 1,
                    MathHelper.floor_double(this.posZ)) == net.minecraft.init.Blocks.grass) {
                this.eating = true;
            }
            if (this.eating && ++this.eatingCounter > 50) {
                this.eatingCounter = 0;
                this.eating = false;
            }
        }
    }

    /** isImmobile: dying, or eating. */
    @Override
    protected boolean isMovementBlocked() {
        return super.isMovementBlocked() || this.eating;
    }

    /** isPushable: not with riders. */
    @Override
    public boolean canBePushed() {
        return passengerCount() == 0 && !refuseToMove();
    }

    @Override
    public boolean isOnLadder() {
        return false;
    }

    // ------------------------------------------------------------------ movement

    /** The first player on it while saddled, else the first mob on it. */
    @Override
    public EntityLivingBase getControllingPassenger() {
        Entity first = this.riddenByEntity;
        if (isSaddled() && first instanceof EntityPlayer) {
            return (EntityPlayer) first;
        }
        // non_controlling_rider: slimes, magma cubes, sulfur cubes
        if (first instanceof EntityLiving && !(first instanceof EntitySlime) && !(first instanceof EntitySulfurCube)) {
            return (EntityLiving) first;
        }
        return null;
    }

    /** isMobControlled: a camel's never (a camel husk's when a mob is first on it). */
    public boolean isMobControlled() {
        return false;
    }

    /** Moves on the server only, by the rider's input when steered; floats up in liquids when ridden. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateWalkAnimation();
            return;
        }
        EntityLivingBase controller = getControllingPassenger();
        if (controller instanceof EntityPlayer && isEntityAlive()) {
            EntityPlayer player = (EntityPlayer) controller;
            float[] input = getRiddenInput(player);
            tickRidden(player, input);
            float speed = getRiddenSpeed(player);
            setAIMoveSpeed(speed);
            // getFlyingSpeed: a tenth of its speed while a player steers
            this.jumpMovementFactor = speed * 0.1F;
            strafe = input[0];
            forward = input[1];
        }
        if (refuseToMove() && this.onGround) {
            this.motionX = 0.0D;
            this.motionZ = 0.0D;
            strafe = 0.0F;
            forward = 0.0F;
        }
        super.moveEntityWithHeading(strafe, forward);
        floatInLiquidWhileRidden();
        updateWalkAnimation();
    }

    /** floatInLiquidWhileRidden: deeper than 0.4 in water or lava with riders, up by 0.04. */
    private void floatInLiquidWhileRidden() {
        if (passengerCount() > 0 && (isInWater() || handleLavaMovement()) && fluidHeight() > 0.4D) {
            this.motionY += 0.04F;
        }
    }

    /** getFluidHeight: how far above its feet the liquid it is in reaches. */
    private double fluidHeight() {
        AxisAlignedBB b = this.boundingBox;
        int x0 = MathHelper.floor_double(b.minX), x1 = MathHelper.floor_double(b.maxX);
        int y0 = MathHelper.floor_double(b.minY), y1 = MathHelper.floor_double(b.maxY);
        int z0 = MathHelper.floor_double(b.minZ), z1 = MathHelper.floor_double(b.maxZ);
        double top = Double.NEGATIVE_INFINITY;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    Block block = this.worldObj.getBlock(x, y, z);
                    if (block.getMaterial()
                        .isLiquid()) {
                        int meta = this.worldObj.getBlockMetadata(x, y, z);
                        top = Math.max(top, y + 1 - BlockLiquid.getLiquidHeightPercent(meta));
                    }
                }
            }
        }
        return top - b.minY;
    }

    /** The rider's input: none while it can't move, sideways at half, backward at a quarter. */
    private float[] getRiddenInput(EntityPlayer controller) {
        if (refuseToMove()) {
            return new float[] { 0.0F, 0.0F };
        }
        float sideways = controller.moveStrafing * 0.5F;
        float forward = controller.moveForward;
        if (forward <= 0.0F) {
            forward *= 0.25F;
        }
        return new float[] { sideways, forward };
    }

    /** getRiddenSpeed: its speed, 0.1 more while its rider sprints and its dash is ready. */
    private float getRiddenSpeed(EntityPlayer controller) {
        float movementBonus = controller.isSprinting() && getJumpCooldown() == 0 ? RUNNING_SPEED_BONUS : 0.0F;
        return (float) movementSpeed() + movementBonus;
    }

    /** Turns to the rider's look, makes a pending dash and stands up when going forward. */
    private void tickRidden(EntityPlayer controller, float[] input) {
        float xRot = refuseToMove() ? this.rotationPitch : controller.rotationPitch * 0.5F;
        float yRot = refuseToMove() ? this.rotationYaw : controller.rotationYaw;
        this.rotationYaw = yRot % 360.0F;
        this.rotationPitch = xRot % 360.0F;
        this.prevRotationYaw = this.renderYawOffset = this.rotationYawHead = this.rotationYaw;
        if (this.onGround) {
            if (this.playerJumpPendingScale > 0.0F && !this.isJumping) {
                executeRidersJump(this.playerJumpPendingScale);
            }
            this.playerJumpPendingScale = 0.0F;
        }
        if (controller.moveForward > 0.0F && isCamelSitting() && !isInPoseTransition()) {
            standUp();
        }
    }

    /** The dash: forward and up by the charge, then the cooldown starts. */
    private void executeRidersJump(float amount) {
        double jumpMomentum = getJumpPower();
        float yaw = this.rotationYaw * (float) (Math.PI / 180.0D);
        double h = DASH_HORIZONTAL_MOMENTUM * amount * movementSpeed();
        this.motionX += -MathHelper.sin(yaw) * h;
        this.motionY += DASH_VERTICAL_MOMENTUM * amount * jumpMomentum;
        this.motionZ += MathHelper.cos(yaw) * h;
        this.dashCooldown = DASH_COOLDOWN_TICKS;
        setDashing(true);
        this.velocityChanged = true;
    }

    /** LivingEntity.getJumpPower: its jump strength, and jump boost's 0.1 a level. */
    private double getJumpPower() {
        double power = jumpStrength();
        if (isPotionActive(Potion.jump)) {
            power += 0.1F * (getActivePotionEffect(Potion.jump).getAmplifier() + 1);
        }
        return power;
    }

    /** canJump: saddled, not sitting or getting up. */
    public boolean canJump() {
        return !refuseToMove() && isSaddled();
    }

    /** The rider released the jump bar: starts the dash if saddled, ready and on the ground. */
    public void onRiderJump(int jumpAmount) {
        if (!canJump() || jumpAmount <= 0) {
            return;
        }
        if (isSaddled() && this.dashCooldown <= 0 && this.onGround) {
            this.playerJumpPendingScale = jumpAmount >= 90 ? 1.0F : 0.4F + 0.4F * jumpAmount / 90.0F;
        }
        playSound(getDashingSound(), getSoundVolume(), getSoundPitch());
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
        setDashing(true);
    }

    public int getJumpCooldown() {
        return this.dashCooldown;
    }

    /** Walk animation: towards six times the distance moved, 0 while sitting or dashing. */
    private void updateWalkAnimation() {
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float distance = MathHelper.sqrt_double(dx * dx + dz * dz);
        float targetSpeed = !isCamelSitting() && !this.dashAnimationState.isStarted() ? Math.min(distance * 6.0F, 1.0F)
            : 0.0F;
        this.prevLimbSwingAmount = this.limbSwingAmount;
        this.limbSwingAmount += (targetSpeed - this.limbSwingAmount) * 0.2F;
        this.limbSwing += this.limbSwingAmount;
    }

    // ------------------------------------------------------------------ passengers

    /** The passengers in 26.3's order: the first, then the one on its seat (server). */
    @Override
    public List<Entity> passengers() {
        List<Entity> out = new ArrayList<>(MAX_PASSENGERS);
        if (this.riddenByEntity != null) {
            out.add(this.riddenByEntity);
        }
        for (EntityBoatSeat s : this.seats) {
            if (!s.isDead && s.riddenByEntity != null) {
                out.add(s.riddenByEntity);
            }
        }
        return out;
    }

    /** getPassengers().size(); the client knows only its first (isVehicle). */
    public int passengerCount() {
        if (this.worldObj.isRemote) {
            return this.riddenByEntity != null ? 1 : 0;
        }
        return passengers().size();
    }

    /** Whether the entity rides it (first or on its seat). */
    public boolean carries(Entity e) {
        return e != null && (e.ridingEntity == this
            || e.ridingEntity instanceof EntityBoatSeat && ((EntityBoatSeat) e.ridingEntity).vehicle() == this);
    }

    /** startRiding (canAddPassenger: two at most): first if free, else on a seat. */
    @Override
    public void addPassenger(Entity rider) {
        if (rider.ridingEntity != null || passengerCount() >= MAX_PASSENGERS) {
            return;
        }
        if (this.riddenByEntity == null) {
            rider.mountEntity(this);
        } else {
            EntityBoatSeat s = new EntityBoatSeat(this, passengerCount());
            placeSeat(s);
            this.worldObj.spawnEntityInWorld(s);
            this.seats.add(s);
            rider.mountEntity(s);
        }
    }

    /** The second comes forward when the first got off (26.3's passenger list); the seat knows its place. */
    private void tickPassengers() {
        this.seats.removeIf(s -> s.isDead || s.riddenByEntity == null);
        if (this.riddenByEntity == null && !this.seats.isEmpty()) {
            EntityBoatSeat first = this.seats.remove(0);
            Entity rider = first.riddenByEntity;
            first.setDead();
            rider.mountEntity(this);
            if (this.worldObj instanceof WorldServer) {
                ((WorldServer) this.worldObj).getEntityTracker()
                    .func_151247_a(rider, new net.minecraft.network.play.server.S1BPacketEntityAttach(0, rider, this));
            }
        }
        for (int i = 0; i < this.seats.size(); i++) {
            this.seats.get(i)
                .setIndex(i + 1);
        }
    }

    /** The riders' height offset as it sits down and gets up. */
    private double getBodyAnchorAnimationYOffset(boolean isFront, float partialTicks, float height, float scale) {
        double ageSitYOffset = isChild() ? 0.09375D : 0.375D;
        double baseSitOffset = height - ageSitYOffset;
        float sittingHeightDifference = scale * SITTING_HEIGHT_DIFFERENCE;
        float verticalDrop = sittingHeightDifference - scale * 0.2F;
        float bottomPoint = sittingHeightDifference - verticalDrop;
        boolean isInTransition = isInPoseTransition();
        boolean isSitting = isCamelSitting();
        if (isInTransition) {
            int animationDuration = isSitting ? SITDOWN_DURATION_TICKS : STANDUP_DURATION_TICKS;
            int halfPoint;
            float flexPointOffset;
            if (isSitting) {
                halfPoint = 28;
                flexPointOffset = isFront ? 0.5F : 0.1F;
            } else {
                halfPoint = isFront ? 24 : 32;
                flexPointOffset = isFront ? 0.6F : 0.35F;
            }
            float poseTime = MathHelper.clamp_float(getPoseTime() + partialTicks, 0.0F, animationDuration);
            boolean isFirstPart = poseTime < halfPoint;
            float part = isFirstPart ? poseTime / halfPoint : (poseTime - halfPoint) / (animationDuration - halfPoint);
            float flexPoint = sittingHeightDifference - flexPointOffset * verticalDrop;
            baseSitOffset += isSitting
                ? lerp(part, isFirstPart ? sittingHeightDifference : flexPoint, isFirstPart ? flexPoint : bottomPoint)
                : lerp(
                    part,
                    isFirstPart ? bottomPoint - sittingHeightDifference : bottomPoint - flexPoint,
                    isFirstPart ? bottomPoint - flexPoint : 0.0F);
        }
        if (isSitting && !isInTransition) {
            baseSitOffset += bottomPoint;
        }
        return baseSitOffset;
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    /** Where a passenger sits: front or back place, turned with the camel. */
    private double[] attachment(int index, Entity passenger, int count) {
        boolean driver = index == 0;
        float scale = getAgeScale();
        float offset = 0.5F;
        double height = getBodyAnchorAnimationYOffset(driver, 0.0F, this.height, scale);
        if (count > 1) {
            if (!driver) {
                offset = -0.7F;
            }
            if (passenger instanceof EntityAnimal) {
                offset += 0.2F;
            }
        }
        double z = offset * scale;
        double yaw = Math.toRadians(this.rotationYaw);
        return new double[] { this.posX - Math.sin(yaw) * z, this.posY + height, this.posZ + Math.cos(yaw) * z };
    }

    /** Places the rider at its seat and turns its body with the camel. */
    private void placeRider(Entity rider, int index) {
        int count = this.worldObj.isRemote ? index > 0 ? 2 : 1 : passengerCount();
        double[] p = attachment(index, rider, count);
        double y = rider instanceof EntityPlayer ? p[1] - 0.6D + 0.5D + rider.getYOffset()
            : p[1] + EntityModBoat.ridingOffset(rider) + rider.yOffset;
        rider.setPosition(p[0], y, p[2]);
        if (rider instanceof EntityLivingBase) {
            ((EntityLivingBase) rider).renderYawOffset = this.renderYawOffset;
        }
    }

    @Override
    public void updateRiderPosition() {
        if (this.riddenByEntity != null) {
            placeRider(this.riddenByEntity, 0);
        }
    }

    @Override
    public double getMountedYOffset() {
        return getBodyAnchorAnimationYOffset(true, 0.0F, this.height, getAgeScale()) - 0.6D + 0.5D;
    }

    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    @Override
    public void placeSeat(EntityBoatSeat seat) {
        Entity rider = seat.riddenByEntity;
        double[] p = attachment(seat.index(), rider, 2);
        seat.setPosition(p[0], p[1], p[2]);
    }

    @Override
    public void placeSeatRider(EntityBoatSeat seat, Entity rider) {
        placeRider(rider, seat.index());
    }

    @Override
    public void adoptSeat(EntityBoatSeat seat) {
        if (!this.seats.contains(seat) && this.seats.size() < MAX_PASSENGERS - 1) {
            this.seats.add(seat);
        }
    }

    @Override
    public boolean hasSeat(EntityBoatSeat seat) {
        return this.seats.contains(seat);
    }

    @Override
    public double seatMountedYOffset(EntityBoatSeat seat) {
        return getMountedYOffset();
    }

    @Override
    public void dismount(Entity rider) {
        rider.mountEntity(null);
        if (rider instanceof EntityLivingBase && !(rider instanceof EntityPlayer)) {
            double[] at = dismountLocation((EntityLivingBase) rider);
            rider.setLocationAndAngles(at[0], at[1], at[2], rider.rotationYaw, rider.rotationPitch);
        }
    }

    /** Dismount spot: to its right, else its left, where the rider fits; else where it is. */
    public double[] dismountLocation(EntityLivingBase passenger) {
        for (float side : new float[] { 90.0F, -90.0F }) {
            double[] at = dismountLocationInDirection(escapeVector(passenger.width, this.rotationYaw + side), passenger);
            if (at != null) {
                return at;
            }
        }
        return new double[] { this.posX, this.boundingBox.minY, this.posZ };
    }

    /** Entity.getCollisionHorizontalEscapeVector: out of both boxes the way of the direction. */
    private double[] escapeVector(double collidingWidth, float directionDegrees) {
        double distance = (this.width + collidingWidth + 1.0E-5F) / 2.0D;
        float sin = -MathHelper.sin(directionDegrees * (float) (Math.PI / 180.0D));
        float cos = MathHelper.cos(directionDegrees * (float) (Math.PI / 180.0D));
        float scale = Math.max(Math.abs(sin), Math.abs(cos));
        return new double[] { sin * distance / scale, cos * distance / scale };
    }

    private double[] dismountLocationInDirection(double[] direction, EntityLivingBase passenger) {
        double targetX = this.posX + direction[0];
        double targetY = this.boundingBox.minY;
        double targetZ = this.posZ + direction[1];
        float[] heights = passenger instanceof EntityPlayer ? new float[] { 1.8F, 1.5F, 0.6F }
            : new float[] { passenger.height };
        int bx = MathHelper.floor_double(targetX);
        int bz = MathHelper.floor_double(targetZ);
        double dismountJumpLimit = this.boundingBox.maxY + 0.75D;
        for (float h : heights) {
            int by = MathHelper.floor_double(targetY);
            do {
                double floor = blockFloorHeight(bx, by, bz);
                if (by + floor > dismountJumpLimit) {
                    break;
                }
                if (!Double.isInfinite(floor) && floor < 1.0D) {
                    double w = passenger.width / 2.0D;
                    double y = by + floor;
                    AxisAlignedBB box = AxisAlignedBB
                        .getBoundingBox(targetX - w, y, targetZ - w, targetX + w, y + h, targetZ + w);
                    if (this.worldObj.func_147461_a(box)
                        .isEmpty() && !this.worldObj.isAnyLiquid(box)) {
                        return new double[] { targetX, y, targetZ };
                    }
                }
                by++;
            } while (by < dismountJumpLimit);
        }
        return null;
    }

    /** BlockGetter.getBlockFloorHeight: the top of the block's collision there, or of the one under less 1. */
    private double blockFloorHeight(int x, int y, int z) {
        double top = collisionTop(x, y, z);
        if (!Double.isNaN(top)) {
            return top - y;
        }
        double below = collisionTop(x, y - 1, z);
        return !Double.isNaN(below) && below - (y - 1) >= 1.0D ? below - (y - 1) - 1.0D : Double.NEGATIVE_INFINITY;
    }

    private double collisionTop(int x, int y, int z) {
        List<AxisAlignedBB> boxes = new ArrayList<>();
        this.worldObj.getBlock(x, y, z)
            .addCollisionBoxesToList(
                this.worldObj,
                x,
                y,
                z,
                AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1),
                boxes,
                null);
        double top = Double.NaN;
        for (AxisAlignedBB b : boxes) {
            if (Double.isNaN(top) || b.maxY > top) {
                top = b.maxY;
            }
        }
        return top;
    }

    /** The leash's end on it (getLeashOffset): its front's anchor less 0.2, 0.56 of its width ahead; {y, z}. */
    public double[] leashOffset(float partialTicks) {
        float scale = getAgeScale();
        return new double[] {
            getBodyAnchorAnimationYOffset(true, partialTicks, this.height, scale) - 0.2F * scale,
            this.width * 0.56F };
    }

    // ------------------------------------------------------------------ hurt and falling

    /** Not hurt by its own passengers (the one behind cannot hit it). */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (carries(source.getEntity())) {
            return false;
        }
        return super.attackEntityFrom(source, amount);
    }

    /** actuallyHurt: it stands up at once. */
    @Override
    protected void damageEntity(DamageSource source, float amount) {
        if (!isEntityInvulnerable()) {
            standUpInstantly();
        }
        super.damageEntity(source, amount);
    }

    /** Fall damage: safe to 6 blocks, half the rest, passed on to its riders. */
    @Override
    protected void fall(float distance) {
        distance = ForgeHooks.onLivingFall(this, distance);
        if (distance <= 0.0F) {
            return;
        }
        if (distance > 1.0F) {
            playSound(FutureOld.MOD_ID + ":" + (isChild() ? "entity.baby_horse.land" : "entity.horse.land"), 0.4F,
                1.0F);
        }
        int dmg = MathHelper.floor_double((distance + 1.0E-6D - 6.0D) * 0.5D);
        if (dmg <= 0) {
            return;
        }
        attackEntityFrom(DamageSource.fall, dmg);
        for (Entity rider : this.worldObj.isRemote ? Collections.<Entity>emptyList() : passengers()) {
            if (rider instanceof EntityLivingBase) {
                float riderFall = ForgeHooks.onLivingFall((EntityLivingBase) rider, distance);
                int riderDmg = MathHelper.floor_double(riderFall + 1.0E-6D - 3.0D);
                if (riderDmg > 0) {
                    rider.attackEntityFrom(DamageSource.fall, riderDmg);
                }
            }
        }
        Block block = this.worldObj.getBlock(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY - 0.2D - this.yOffset),
            MathHelper.floor_double(this.posZ));
        if (block.getMaterial() != Material.air) {
            Block.SoundType st = block.stepSound;
            playSound(st.getStepResourcePath(), st.getVolume() * 0.5F, st.getPitch() * 0.75F);
        }
    }

    // ------------------------------------------------------------------ interaction

    /** Shears take the saddle off; else mobInteract. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && stack.getItem() == Items.name_tag) {
            return false;
        }
        if (stack != null && stack.getItem() == Items.shears && passengerCount() == 0 && !player.isSneaking()
            && isSaddled()) {
            if (!this.worldObj.isRemote) {
                ItemStack saddle = getSaddle().copy();
                stack.damageItem(1, player);
                setSaddle(null);
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                entityDropItem(saddle, (float) getMountedYOffset());
                playSound(FutureOld.MOD_ID + ":item.saddle.unequip", 1.0F, 1.0F);
            }
            return true;
        }
        return mobInteract(player, stack);
    }

    /** Sneaking opens its screen; a saddle goes on; food feeds it; else ride it if there's room. */
    private boolean mobInteract(EntityPlayer player, ItemStack stack) {
        if (player.isSneaking() && !isChild()) {
            openCustomInventoryScreen(player);
            return true;
        }
        if (stack != null && stack.getItem() == Items.saddle && !isSaddled() && canUseSaddleSlot()) {
            if (!this.worldObj.isRemote) {
                ItemStack one = stack.copy();
                one.stackSize = 1;
                usePlayerItem(player, stack);
                setSaddle(one);
            }
            return true;
        }
        if (stack != null && isFood(stack)) {
            return fedFood(player, stack);
        }
        if (passengerCount() < MAX_PASSENGERS && !isChild()) {
            doPlayerRide(player);
            return true;
        }
        return false;
    }

    /** fedFood: what it ate is used up. */
    private boolean fedFood(EntityPlayer player, ItemStack stack) {
        boolean ateFood = handleEating(player, stack);
        if (ateFood) {
            usePlayerItem(player, stack);
        }
        return ateFood || this.worldObj.isRemote;
    }

    /** Eating: heals 2, breeds a grown one, grows a baby; true if any of these. */
    protected boolean handleEating(EntityPlayer player, ItemStack stack) {
        boolean couldHeal = getHealth() < getMaxHealth();
        if (couldHeal) {
            heal(2.0F);
        }
        boolean couldSetInLove = isTamed() && getGrowingAge() == 0 && canFallInLove();
        if (couldSetInLove) {
            func_146082_f(player);
        }
        boolean couldAgeUp = AgeLock.canAgeUp(this);
        if (couldAgeUp) {
            this.worldObj.spawnParticle(
                "happyVillager",
                this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                this.boundingBox.minY + this.rand.nextDouble() * this.height + 0.5D,
                this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                0.0D,
                0.0D,
                0.0D);
            if (!this.worldObj.isRemote) {
                ageUp(10);
            }
        }
        if (!couldHeal && !couldSetInLove && !couldAgeUp) {
            return false;
        }
        if (!this.worldObj.isRemote) {
            playSound(getEatingSound(), 1.0F, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 8, this);
        }
        return true;
    }

    /** doPlayerRide: not eating; the player takes its turn and gets on (ENTITY_MOUNT). */
    protected void doPlayerRide(EntityPlayer player) {
        this.eating = false;
        if (!this.worldObj.isRemote) {
            player.rotationYaw = this.rotationYaw;
            player.rotationPitch = this.rotationPitch;
            addPassenger(player);
            if (carries(player)) {
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
            }
        }
    }

    /** openCustomInventoryScreen: tamed, not ridden but by the player. */
    public void openCustomInventoryScreen(EntityPlayer player) {
        if (!this.worldObj.isRemote && (passengerCount() == 0 || carries(player)) && isTamed()) {
            player.openGui(FutureOld.instance, GUI, this.worldObj, getEntityId(), 0, 0);
        }
    }

    // ------------------------------------------------------------------ taming and breeding

    /** isTamed: a camel always is. */
    public boolean isTamed() {
        return true;
    }

    public int getTemper() {
        return this.temper;
    }

    @Override
    protected boolean canFallInLove() {
        return !isInLove();
    }

    /** canMate: another camel, both tamed grown ones at full health in love, neither riding nor ridden. */
    @Override
    public boolean canMateWith(EntityAnimal partner) {
        return partner != this && partner instanceof EntityCamel && canParent() && ((EntityCamel) partner).canParent();
    }

    protected boolean canParent() {
        return passengerCount() == 0 && this.ridingEntity == null
            && isTamed()
            && !isChild()
            && getHealth() >= getMaxHealth()
            && isInLove();
    }

    /** getBreedOffspring: a camel. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityCamel(this.worldObj);
    }

    /** AgeableMobGroupData(0.2) (AbstractHorse): after the first, a baby one time in 5. */
    protected static final class GroupData implements IEntityLivingData {

        int groupSize;
    }

    /** finalizeSpawn: standing as if long since; AgeableMob's babies. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        resetLastPoseChangeTickToFullStand(this.worldObj.getTotalWorldTime());
        if (!(groupData instanceof GroupData)) {
            groupData = new GroupData();
        }
        GroupData group = (GroupData) groupData;
        if (canBeABaby() && group.groupSize > 0 && this.rand.nextFloat() <= 0.2F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** AgeableMob.canBeABaby. */
    protected boolean canBeABaby() {
        return true;
    }

    /** checkCamelSpawnRules: on camels_spawnable_on (sand), bright enough (Animal.isBrightEnoughToSpawn: over 8). */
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

    /** AbstractHorse.getMaxSpawnClusterSize: 6. */
    @Override
    public int getMaxSpawnedInChunk() {
        return 6;
    }

    /** Mob.chargeSpeedModifier: 1 (its riders' spear charge). */
    public float chargeSpeedModifier() {
        return 1.0F;
    }

    // ------------------------------------------------------------------ sounds and drops

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.camel.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.camel.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.camel.death";
    }

    protected String getEatingSound() {
        return FutureOld.MOD_ID + ":entity.camel.eat";
    }

    protected String getDashingSound() {
        return FutureOld.MOD_ID + ":entity.camel.dash";
    }

    protected String getDashReadySound() {
        return FutureOld.MOD_ID + ":entity.camel.dash_ready";
    }

    protected String getStandUpSound() {
        return FutureOld.MOD_ID + ":entity.camel.stand";
    }

    protected String getSitDownSound() {
        return FutureOld.MOD_ID + ":entity.camel.sit";
    }

    protected String getSaddleSound() {
        return FutureOld.MOD_ID + ":entity.camel.saddle";
    }

    @Override
    protected void playEatingSound() {
        playSound(getEatingSound(), 1.0F, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
    }

    /** playStepSound: on camel_sand_step_sound_blocks its sand step, else its step. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        boolean sand = ModBlocks.isAnyBlock(data().sand_step, this.worldObj, x, y, z);
        playStep(sand);
    }

    protected void playStep(boolean sand) {
        playSound(FutureOld.MOD_ID + (sand ? ":entity.camel.step_sand" : ":entity.camel.step"), 1.0F, 1.0F);
    }

    /** AbstractHorse.getSoundVolume: 0.8. */
    @Override
    protected float getSoundVolume() {
        return 0.8F;
    }

    /** getAmbientSoundInterval: 400. */
    @Override
    public int getTalkInterval() {
        return 400;
    }

    /** The loot table: nothing. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {}

    /** Its saddle drops (guaranteed). */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        if (!this.worldObj.isRemote && getSaddle() != null) {
            entityDropItem(getSaddle().copy(), 0.0F);
            setSaddle(null);
        }
    }

    // ------------------------------------------------------------------ leash

    /** Past 6 blocks on a lead it stands up and stops eating; closer, walks to 2 from its holder. */
    @Override
    protected void updateLeashedState() {
        super.updateLeashedState();
        Entity holder = getLeashedToEntity();
        if (this.worldObj.isRemote || !getLeashed() || holder == null || holder.worldObj != this.worldObj) {
            return;
        }
        double distanceTo = getDistanceToEntity(holder);
        if (distanceTo > 6.0D - holder.width - this.width) {
            this.eating = false;
            if (isCamelSitting() && !isInPoseTransition() && canCamelChangePose()) {
                standUp();
            }
            return;
        }
        if (isPanicking()) {
            return;
        }
        Vec3 delta = Vec3.createVectorHelper(holder.posX - this.posX, holder.posY - this.posY, holder.posZ - this.posZ)
            .normalize();
        double scale = Math.max(distanceTo - 2.0D, 0.0D);
        this.ai.navigation.moveTo(
            this.posX + delta.xCoord * scale,
            this.posY + delta.yCoord * scale,
            this.posZ + delta.zCoord * scale,
            2.0D);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        // AbstractHorse
        tag.setBoolean("EatingHaystack", this.eating);
        tag.setBoolean("Bred", this.bred);
        tag.setInteger("Temper", this.temper);
        tag.setBoolean("Tame", this.tame);
        // Mob's equipment: "equipment" {saddle}
        NBTTagCompound equipment = new NBTTagCompound();
        if (getSaddle() != null) {
            equipment.setTag("saddle", getSaddle().writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("equipment", equipment);
        tag.setLong("LastPoseTick", lastPoseChangeTick());
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.eating = tag.getBoolean("EatingHaystack");
        this.bred = tag.getBoolean("Bred");
        this.temper = tag.getInteger("Temper");
        this.tame = !tag.hasKey("Tame") || tag.getBoolean("Tame");
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        setSaddle(equipment.hasKey("saddle") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("saddle")) : null);
        resetLastPoseChangeTick(tag.getLong("LastPoseTick"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ dispensers

    /** The dispenser's saddle: onto a grown camel before it without one; else what it did before. */
    public static void registerDispensing() {
        IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(Items.saddle);
        BlockDispenser.dispenseBehaviorRegistry.putObject(Items.saddle, new Dispense(old));
    }

    private static final class Dispense implements IBehaviorDispenseItem {

        private final IBehaviorDispenseItem fallback;

        Dispense(IBehaviorDispenseItem fallback) {
            this.fallback = fallback != null ? fallback : new BehaviorDefaultDispenseItem();
        }

        @Override
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
            for (Object o : source.getWorld()
                .getEntitiesWithinAABB(EntityCamel.class, box)) {
                EntityCamel camel = (EntityCamel) o;
                if (!camel.canUseSaddleSlot() || camel.isSaddled()) {
                    continue;
                }
                camel.setSaddle(stack.splitStack(1));
                camel.func_110163_bv();
                source.getWorld()
                    .playAuxSFX(1000, source.getXInt(), source.getYInt(), source.getZInt(), 0);
                source.getWorld()
                    .playAuxSFX(
                        2000,
                        source.getXInt(),
                        source.getYInt(),
                        source.getZInt(),
                        facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
                return stack;
            }
            return this.fallback.dispense(source, stack);
        }
    }
}
