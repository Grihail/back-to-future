package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.ai.AmphibiousNodeEvaluator;
import com.futureold.entity.ai.AmphibiousPathNavigation;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.Node;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.WalkNodeEvaluator;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.entity.ai.brain.WalkTarget;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** Frog run by its brain: long jumps, croaks, eats small slimes and magma cubes, lays frogspawn. */
public class EntityFrog extends EntityModAnimal implements BrainMob, Behaviors.LongJumper, FallDamage {

    public static final String[] VARIANTS = { "temperate", "warm", "cold" };
    public static final int TEMPERATE = 0;
    public static final int WARM = 1;
    public static final int COLD = 2;

    /** Pose: standing, croaking, using its tongue, long jumping. */
    public static final int STANDING = 0;
    public static final int CROAKING = 1;
    public static final int USING_TONGUE = 2;
    public static final int LONG_JUMPING = 3;

    private static final int DATA_VARIANT_ID = 16;
    private static final int DATA_POSE = 17;
    private static final int FROG_FALL_DAMAGE_REDUCTION = 5;
    /** FrogAi: TIME_BETWEEN_LONG_JUMPS (100 to 140), MAX_LONG_JUMP_HEIGHT, _WIDTH, MAX_JUMP_VELOCITY_MULTIPLIER. */
    private static final int MIN_TIME_BETWEEN_LONG_JUMPS = 100;
    private static final int MAX_TIME_BETWEEN_LONG_JUMPS = 140;
    /** AgeableMobGroupData's chance of a baby after a group's first (a baby only by its age: a frog can't be one). */
    private static final float BABY_SPAWN_CHANCE = 0.05F;

    public final AnimationState jumpAnimationState = new AnimationState();
    public final AnimationState croakAnimationState = new AnimationState();
    public final AnimationState tongueAnimationState = new AnimationState();
    public final AnimationState swimIdleAnimationState = new AnimationState();
    private final Brain<EntityFrog> brain;
    private Entity tongueTarget;
    private boolean discardFriction;
    private int lastPose = STANDING;

    public EntityFrog(World world) {
        super(world);
        setSize(0.5F, 0.5F);
        // Attributes.STEP_HEIGHT 1.0
        this.stepHeight = 1.0F;
        this.ai.lookControl = new FrogLookControl();
        this.ai.moveControl = new MoveControl.SmoothSwimming(this.ai, 85, 10, 0.02F, 0.1F, true);
        this.ai.navigation = new FrogPathNavigation();
        this.ai.setPathfindingMalus(PathType.WATER, 4.0F);
        this.ai.setPathfindingMalus(PathType.TRAPDOOR, -1.0F);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityFrog>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.FrogAttackables<>(EntityFrog::canEat),
                new Sensor.Tempting<>(EntityFrog::isFood, 10.0D),
                new Sensor.IsInWater<>()));
        addActivities();
    }

    /** Registers the frog. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityFrog.class, "frog", 8, mod, 160, 3, true);
    }

    private static boolean vanilla(BiomeGenBase biome) {
        return biome != null && biome.getClass()
            .getName()
            .startsWith("net.minecraft.");
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_VARIANT_ID, TEMPERATE);
        this.dataWatcher.addObject(DATA_POSE, (byte) STANDING);
    }

    /** createAttributes: Animal's (follow range 16, tempt range 10), speed 1, health 10, attack damage 10. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(1.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(10.0D);
    }

    /** EntityTypes: 0.5 by 0.5, its eyes at 0.85 of it. */
    @Override
    public float getEyeHeight() {
        return 0.425F;
    }

    /** canBeABaby: false (the age is kept, as 26.3's, but never makes it one). */
    @Override
    public boolean isChild() {
        return false;
    }

    @Override
    public void setScaleForAge(boolean child) {}

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    @Override
    public int getMaxHeadYRot() {
        return 5;
    }

    @Override
    public int getHeadRotSpeed() {
        return 35;
    }

    // ------------------------------------------------------------------ the frog's data

    public static final class Data {

        /** frog_food (items: slime balls), frogs_spawnable_on, frog_prefer_jump_to (references). */
        public List<String> food = Collections.emptyList();
        public List<String> spawnable_on = Collections.emptyList();
        public List<String> prefer_jump_to = Collections.emptyList();
        /** The froglight a magma cube eaten by a frog of each variant drops (references, in VARIANTS' order). */
        public List<String> froglights = Collections.emptyList();
        /** The slime ball (a reference). */
        public String slime_ball;
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityFrog.class.getResourceAsStream("/assets/futureold/frogs.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("frogs.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** frog_food: slime balls. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    /** canEat: of frog_food (slimes, magma cubes), of size 1. */
    public static boolean canEat(EntityLivingBase entity) {
        return entity instanceof EntitySlime && ((EntitySlime) entity).getSlimeSize() == 1;
    }

    private static boolean preferJumpTo(World world, int x, int y, int z) {
        return ModBlocks.isAnyBlock(data().prefer_jump_to, world, x, y, z);
    }

    // ------------------------------------------------------------------ the brain (FrogAi)

    /** FrogAi.getActivities. */
    private void addActivities() {
        Brain<EntityFrog> b = this.brain;
        Map<Memory<?>, Memory.Status> noWalkTarget = Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT);
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.AnimalPanic<EntityFrog>(2.0F),
            new Behaviors.LookAtTargetSink<EntityFrog>(45, 90),
            new Behaviors.MoveToTargetSink<EntityFrog>(),
            new Behaviors.CountDownCooldownTicks<EntityFrog>(Memory.TEMPTATION_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityFrog>(Memory.LONG_JUMP_COOLDOWN_TICKS));
        b.addActivity(
            Activity.IDLE,
            Behaviors.mem(
                Memory.LONG_JUMP_MID_JUMP,
                Memory.Status.VALUE_ABSENT,
                Memory.IS_IN_WATER,
                Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            Behaviors.<EntityFrog>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            0,
            new Behaviors.AnimalMakeLove<EntityFrog>(EntityFrog.class),
            1,
            new Behaviors.FollowTemptation<EntityFrog>(1.25F),
            2,
            startAttacking(),
            3,
            Behaviors.<EntityFrog>tryFindLand(6, 1.0F),
            4,
            GateBehavior.<EntityFrog>runOne(
                noWalkTarget,
                Behaviors.<EntityFrog>stroll(1.0F, true),
                1,
                Behaviors.<EntityFrog>setWalkTargetFromLookTarget(1.0F, 3),
                1,
                new Croak(),
                3,
                OneShot.<EntityFrog>triggerIf(f -> f.onGround),
                2));
        b.addActivity(
            Activity.SWIM,
            Behaviors.mem(
                Memory.LONG_JUMP_MID_JUMP,
                Memory.Status.VALUE_ABSENT,
                Memory.IS_IN_WATER,
                Memory.Status.VALUE_PRESENT),
            Brain.none(),
            0,
            Behaviors.<EntityFrog>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            1,
            new Behaviors.FollowTemptation<EntityFrog>(1.25F),
            2,
            startAttacking(),
            3,
            Behaviors.<EntityFrog>tryFindLand(8, 1.5F),
            5,
            new GateBehavior<EntityFrog>(
                noWalkTarget,
                Collections.emptySet(),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.TRY_ALL,
                Behaviors.<EntityFrog>swim(0.75F),
                1,
                Behaviors.<EntityFrog>stroll(1.0F, true),
                1,
                Behaviors.<EntityFrog>setWalkTargetFromLookTarget(1.0F, 3),
                1,
                OneShot.<EntityFrog>triggerIf(EntityFrog::isInWater),
                5));
        b.addActivity(
            Activity.LAY_SPAWN,
            Behaviors.mem(
                Memory.LONG_JUMP_MID_JUMP,
                Memory.Status.VALUE_ABSENT,
                Memory.IS_PREGNANT,
                Memory.Status.VALUE_PRESENT),
            Brain.none(),
            0,
            Behaviors.<EntityFrog>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            1,
            startAttacking(),
            2,
            Behaviors.<EntityFrog>tryFindLandNearWater(8, 1.0F),
            3,
            Behaviors.<EntityFrog>tryLaySpawnOnWaterNearLand(
                ModBlocks.get("frogspawn"),
                FutureOld.MOD_ID + ":entity.frog.lay_spawn"),
            4,
            GateBehavior.<EntityFrog>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityFrog>stroll(1.0F, true),
                2,
                Behaviors.<EntityFrog>setWalkTargetFromLookTarget(1.0F, 3),
                1,
                new Croak(),
                2,
                OneShot.<EntityFrog>triggerIf(f -> f.onGround),
                1));
        b.addActivity(
            Activity.TONGUE,
            0,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ATTACK_TARGET),
            Behaviors.<EntityFrog>stopAttackingIfTargetInvalid(),
            new ShootTongue());
        b.addActivity(
            Activity.LONG_JUMP,
            Behaviors.mem(
                Memory.TEMPTING_PLAYER,
                Memory.Status.VALUE_ABSENT,
                Memory.BREED_TARGET,
                Memory.Status.VALUE_ABSENT,
                Memory.LONG_JUMP_COOLDOWN_TICKS,
                Memory.Status.VALUE_ABSENT,
                Memory.IS_IN_WATER,
                Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            new Behaviors.LongJumpMidJump<EntityFrog>(
                MIN_TIME_BETWEEN_LONG_JUMPS,
                MAX_TIME_BETWEEN_LONG_JUMPS,
                FutureOld.MOD_ID + ":entity.frog.step"),
            1,
            new Behaviors.LongJumpToPreferredBlock<EntityFrog>(
                MIN_TIME_BETWEEN_LONG_JUMPS,
                MAX_TIME_BETWEEN_LONG_JUMPS,
                2,
                4,
                3.5714288F,
                FutureOld.MOD_ID + ":entity.frog.long_jump",
                pos -> preferJumpTo(this.worldObj, pos[0], pos[1], pos[2]),
                0.5F,
                EntityFrog::isAcceptableLandingSpot));
    }

    /** StartAttacking of the nearest one it may attack (its sensor's), unless it breeds. */
    private static OneShot<EntityFrog> startAttacking() {
        return Behaviors.startAttacking(
            body -> !Behaviors.isBreeding(body),
            body -> body.brain.getMemory(Memory.NEAREST_ATTACKABLE));
    }

    /** FrogAi.initMemories: a wait before its first long jump. */
    private void initMemories() {
        this.brain.setMemory(
            Memory.LONG_JUMP_COOLDOWN_TICKS,
            Behaviors.sample(this.rand, MIN_TIME_BETWEEN_LONG_JUMPS, MAX_TIME_BETWEEN_LONG_JUMPS));
    }

    /** Whether a long jump may land here: no fluid around, preferring lily pads and dripleaves. */
    private static boolean isAcceptableLandingSpot(EntityFrog body, int[] p) {
        World level = body.worldObj;
        if (hasFluid(level, p[0], p[1], p[2]) || hasFluid(level, p[0], p[1] - 1, p[2])
            || hasFluid(level, p[0], p[1] + 1, p[2])) {
            return false;
        }
        if (preferJumpTo(level, p[0], p[1], p[2]) || preferJumpTo(level, p[0], p[1] - 1, p[2])) {
            return true;
        }
        PathType pathType = WalkNodeEvaluator.getPathTypeStatic(level, p[0], p[1], p[2]);
        PathType pathTypeBelow = WalkNodeEvaluator.getPathTypeStatic(level, p[0], p[1] - 1, p[2]);
        if (pathType != PathType.TRAPDOOR
            && (!level.isAirBlock(p[0], p[1], p[2]) || pathTypeBelow != PathType.TRAPDOOR)) {
            return Behaviors.LongJumpToPreferredBlock.defaultAcceptableLandingSpot(body, p);
        }
        return true;
    }

    private static boolean hasFluid(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial()
            .isLiquid() || com.futureold.entity.ai.RandomPos.isWater(world, x, y, z);
    }

    /** customServerAiStep: the brain, then the activity (FrogAi.updateActivity). */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(
            Arrays.asList(Activity.TONGUE, Activity.LAY_SPAWN, Activity.LONG_JUMP, Activity.SWIM, Activity.IDLE));
    }

    @Override
    public EntityLivingBase getAttackTarget() {
        // getTarget: the brain's
        return this.brain == null ? null
            : this.brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    // ------------------------------------------------------------------ pose and animations

    public int getPose() {
        return this.dataWatcher.getWatchableObjectByte(DATA_POSE);
    }

    public void setPose(int pose) {
        this.dataWatcher.updateObject(DATA_POSE, (byte) pose);
    }

    @Override
    public void setDiscardFriction(boolean discardFriction) {
        this.discardFriction = discardFriction;
    }

    @Override
    public void setLongJumping(boolean longJumping) {
        setPose(longJumping ? LONG_JUMPING : STANDING);
    }

    @Override
    public float getJumpBoostPower() {
        return isPotionActive(Potion.jump) ? 0.1F * (getActivePotionEffect(Potion.jump).getAmplifier() + 1.0F) : 0.0F;
    }

    /** tick: the client's idle swim; onSyncedDataUpdated of its pose: the jump, croak and tongue. */
    @Override
    public void onUpdate() {
        if (this.worldObj.isRemote) {
            this.swimIdleAnimationState
                .animateWhen(isInWater() && !(this.limbSwingAmount > 1.0E-5F), this.ticksExisted);
            int pose = getPose();
            if (pose != this.lastPose) {
                this.lastPose = pose;
                if (pose == LONG_JUMPING) {
                    this.jumpAnimationState.start(this.ticksExisted);
                } else {
                    this.jumpAnimationState.stop();
                }
                if (pose == CROAKING) {
                    this.croakAnimationState.start(this.ticksExisted);
                } else {
                    this.croakAnimationState.stop();
                }
                if (pose == USING_TONGUE) {
                    this.tongueAnimationState.start(this.ticksExisted);
                } else {
                    this.tongueAnimationState.stop();
                }
            }
        }
        super.onUpdate();
    }

    // ------------------------------------------------------------------ the tongue's target

    public void eraseTongueTarget() {
        this.tongueTarget = null;
    }

    /** getTongueTarget: none once it is gone from the world. */
    public Entity getTongueTarget() {
        return this.tongueTarget != null && !this.tongueTarget.isDead ? this.tongueTarget : null;
    }

    public void setTongueTarget(Entity target) {
        this.tongueTarget = target;
    }

    // ------------------------------------------------------------------ moving

    /** Moves in water, lava or air; only the server moves it. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        float up = this.ai.yya;
        if (this.worldObj.isRemote) {
            // the client's frog is only lerped to the server's positions
        } else if (isInWater()) {
            moveRelative(getAIMoveSpeed(), strafe, up, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
        } else if (handleLavaMovement()) {
            double oldY = this.posY;
            moveRelative(0.02F, strafe, up, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.5D;
            this.motionY *= 0.5D;
            this.motionZ *= 0.5D;
            this.motionY -= 0.08D / 4.0D;
            if (this.isCollidedHorizontally
                && isOffsetPositionInLiquid(this.motionX, this.motionY + 0.6F - this.posY + oldY, this.motionZ)) {
                this.motionY = 0.3F;
            }
        } else {
            float blockFriction = 1.0F;
            if (this.onGround) {
                Block below = this.worldObj.getBlock(
                    MathHelper.floor_double(this.posX),
                    MathHelper.floor_double(this.boundingBox.minY - 0.5000001D),
                    MathHelper.floor_double(this.posZ));
                blockFriction = below.slipperiness;
            }
            float speed;
            if (this.onGround) {
                speed = blockFriction > 0.6F
                    ? getAIMoveSpeed() * (0.21600002F / (blockFriction * blockFriction * blockFriction))
                    : getAIMoveSpeed();
            } else {
                speed = 0.02F;
            }
            moveRelative(speed, strafe, up, forward);
            if (isOnLadder()) {
                this.motionX = MathHelper.clamp_double(this.motionX, -0.15F, 0.15F);
                this.motionZ = MathHelper.clamp_double(this.motionZ, -0.15F, 0.15F);
                this.fallDistance = 0.0F;
                if (this.motionY < -0.15D) {
                    this.motionY = -0.15D;
                }
            }
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if ((this.isCollidedHorizontally || this.isJumping) && isOnLadder()) {
                this.motionY = 0.2D;
            }
            double movementY = this.motionY - Levitation.gravity(this, 0.08D);
            if (this.discardFriction) {
                this.motionY = movementY;
            } else {
                float friction = blockFriction * 0.91F;
                this.motionX *= friction;
                this.motionY = movementY * 0.98F;
                this.motionZ *= friction;
            }
        }
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float distance = MathHelper.sqrt_double(dx * dx + dz * dz);
        float targetSpeed = this.jumpAnimationState.isStarted() ? 0.0F : Math.min(distance * 25.0F, 1.0F);
        this.limbSwingAmount += (targetSpeed - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** Entity.moveRelative: the input (length 1 at most), times the speed, turned by its yaw, added to its motion. */
    private void moveRelative(float speed, double x, double y, double z) {
        double length = x * x + y * y + z * z;
        if (length < 1.0E-7D) {
            return;
        }
        if (length > 1.0D) {
            double l = Math.sqrt(length);
            x /= l;
            y /= l;
            z /= l;
        }
        x *= speed;
        y *= speed;
        z *= speed;
        float sin = MathHelper.sin(this.rotationYaw * (float) (Math.PI / 180.0D));
        float cos = MathHelper.cos(this.rotationYaw * (float) (Math.PI / 180.0D));
        this.motionX += x * cos - z * sin;
        this.motionY += y;
        this.motionZ += z * cos + x * sin;
    }

    /** Water check using 26.3's touch test, since the frog is too short for 1.7.10's. */
    @Override
    public boolean handleWaterMovement() {
        if (!Goals.touchesWater(this)) {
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
            float y = MathHelper.floor_double(this.boundingBox.minY) + 1.0F;
            for (int i = 0; i < 1.0F + this.width * 20.0F; i++) {
                float dx = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                float dz = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                this.worldObj.spawnParticle(
                    "bubble",
                    this.posX + dx,
                    y,
                    this.posZ + dz,
                    this.motionX,
                    this.motionY - this.rand.nextFloat() * 0.2F,
                    this.motionZ);
            }
            for (int i = 0; i < 1.0F + this.width * 20.0F; i++) {
                float dx = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                float dz = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                this.worldObj.spawnParticle(
                    "splash",
                    this.posX + dx,
                    y,
                    this.posZ + dz,
                    this.motionX,
                    this.motionY,
                    this.motionZ);
            }
        }
        this.fallDistance = 0.0F;
        this.inWater = true;
        extinguish();
        return true;
    }

    /** isPushedByFluid: false. */
    @Override
    public boolean isPushedByWater() {
        return false;
    }

    /** can_breathe_under_water. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /** calculateFallDamage: 5 less. */
    @Override
    protected void fall(float distance) {
        super.fall(distance - FROG_FALL_DAMAGE_REDUCTION);
    }

    @Override
    public int fallDamageReduction() {
        return FROG_FALL_DAMAGE_REDUCTION;
    }

    // ------------------------------------------------------------------ variants and spawning

    public int getVariant() {
        int id = this.dataWatcher.getWatchableObjectInt(DATA_VARIANT_ID);
        return id >= 0 && id < VARIANTS.length ? id : TEMPERATE;
    }

    public void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_VARIANT_ID, variant);
    }

    /** The frog_variant spawn conditions: spawns_warm/cold_variant_frogs (TemperatureVariants). */
    private int variantHere() {
        return TemperatureVariants.at(this, "spawns_warm_variant_frogs", "spawns_cold_variant_frogs");
    }

    /** AgeableMobGroupData: how many of the group spawned. */
    private static final class GroupData implements IEntityLivingData {

        int groupSize;
    }

    /** Sets the biome variant and the first long jump delay on spawn. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        setVariant(variantHere());
        initMemories();
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof GroupData)) {
            groupData = new GroupData();
        }
        GroupData group = (GroupData) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= BABY_SPAWN_CHANCE) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** checkFrogSpawnRules: on frogs_spawnable_on (grass, mud, mangrove roots), bright enough (more than 8). */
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

    /** getBreedOffspring: a frog, its first long jump's wait (of the default variant). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityFrog frog = new EntityFrog(this.worldObj);
        frog.initMemories();
        return frog;
    }

    /** Breeding gives no child: the frog becomes pregnant and lays frogspawn. */
    @Override
    public void spawnChildFromBreeding(EntityAnimal partner) {
        setGrowingAge(6000);
        partner.setGrowingAge(6000);
        resetInLove();
        partner.resetInLove();
        this.worldObj.setEntityState(this, (byte) 18);
        if (this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobLoot")) {
            this.worldObj.spawnEntityInWorld(
                new EntityXPOrb(this.worldObj, this.posX, this.posY, this.posZ, this.rand.nextInt(7) + 1));
        }
        this.brain.setMemory(Memory.IS_PREGNANT, Boolean.TRUE);
        com.futureold.advancement.Triggers.bred(this, partner, null);
    }

    // ------------------------------------------------------------------ sounds, fighting

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.frog.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.frog.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.frog.death";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(FutureOld.MOD_ID + ":entity.frog.step", 0.15F, 1.0F);
    }

    @Override
    protected void playEatingSound() {
        this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":entity.frog.eat", 2.0F, 1.0F);
    }

    @Override
    public boolean attackEntityAsMob(Entity target) {
        return this.ai.doHurtTarget(target);
    }

    /** Its loot table has nothing. */
    @Override
    protected void dropFewItems(boolean killedByPlayer, int looting) {}

    /** Drops when a frog eats a slime or magma cube: a slime ball or a froglight of its variant. */
    public static final class Food {

        @SubscribeEvent
        public void onDrops(LivingDropsEvent event) {
            if (!(event.entityLiving instanceof EntitySlime) || !(event.source.getEntity() instanceof EntityFrog)) {
                return;
            }
            EntitySlime slime = (EntitySlime) event.entityLiving;
            EntityFrog frog = (EntityFrog) event.source.getEntity();
            event.drops.clear();
            String ref = slime instanceof EntityMagmaCube ? data().froglights.get(frog.getVariant())
                : slime.getSlimeSize() == 1 ? data().slime_ball : null;
            ItemStack stack = ref == null ? null : Refs.stack(ref, 1);
            if (stack != null) {
                EntityItem item = new EntityItem(slime.worldObj, slime.posX, slime.posY, slime.posZ, stack);
                item.delayBeforeCanPickup = 10;
                event.drops.add(item);
            }
        }
    }

    // ------------------------------------------------------------------ saving

    /** AgeableMob saves no age of a mob that can't be a baby; the brain's memories. */
    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.removeTag("Age");
        tag.removeTag("ForcedAge");
        tag.setString("variant", "minecraft:" + VARIANTS[getVariant()]);
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        String v = tag.getString("variant");
        int i = Arrays.asList(VARIANTS)
            .indexOf(v.startsWith("minecraft:") ? v.substring("minecraft:".length()) : v);
        if (i >= 0) {
            setVariant(i);
        }
        this.brain.load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ controls, navigation, behaviors

    /** FrogLookControl: its pitch goes back to level each tick unless its tongue has a target. */
    private final class FrogLookControl extends LookControl {

        FrogLookControl() {
            super(EntityFrog.this.ai);
        }

        @Override
        protected boolean resetXRotOnTick() {
            return getTongueTarget() == null;
        }
    }

    /** FrogPathNavigation: amphibious, no corner cut by the water's edge, with FrogNodeEvaluator (shallow water). */
    private final class FrogPathNavigation extends AmphibiousPathNavigation {

        FrogPathNavigation() {
            super(EntityFrog.this.ai, new FrogNodeEvaluator());
        }

        @Override
        public boolean canCutCorner(PathType type) {
            return type != PathType.WATER_BORDER && super.canCutCorner(type);
        }
    }

    /** FrogNodeEvaluator: from its own cell in water; over what it likes to jump to, open. */
    private static final class FrogNodeEvaluator extends AmphibiousNodeEvaluator {

        FrogNodeEvaluator() {
            super(true);
        }

        @Override
        public Node getStart() {
            if (!this.mob.isInWater()) {
                return super.getStart();
            }
            return getStartNode(
                MathHelper.floor_double(this.mob.boundingBox.minX),
                MathHelper.floor_double(this.mob.boundingBox.minY),
                MathHelper.floor_double(this.mob.boundingBox.minZ));
        }

        @Override
        public PathType getPathType(World world, int x, int y, int z) {
            return preferJumpTo(world, x, y - 1, z) ? PathType.OPEN : super.getPathType(world, x, y, z);
        }
    }

    /** Croak: standing out of liquids, it croaks for 60 ticks (100 at most). */
    private static final class Croak extends Behavior<EntityFrog> {

        private static final int CROAK_TICKS = 60;
        private int croakCounter;

        Croak() {
            super(Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT), 100);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityFrog body) {
            return body.getPose() == STANDING;
        }

        @Override
        protected boolean canStillUse(World level, EntityFrog body, long timestamp) {
            return this.croakCounter < CROAK_TICKS;
        }

        @Override
        protected void start(World level, EntityFrog body, long timestamp) {
            if (!body.isInWater() && !body.handleLavaMovement()) {
                body.setPose(CROAKING);
                this.croakCounter = 0;
            }
        }

        @Override
        protected void stop(World level, EntityFrog body, long timestamp) {
            body.setPose(STANDING);
        }

        @Override
        protected void tick(World level, EntityFrog body, long timestamp) {
            this.croakCounter++;
        }
    }

    /** Goes to its target, shoots its tongue, pulls it in and eats it. */
    private static final class ShootTongue extends Behavior<EntityFrog> {

        private static final float EATING_DISTANCE = 1.75F;
        private static final float EATING_MOVEMENT_FACTOR = 0.75F;
        private static final int MAX_UNREACHABLE_TONGUE_TARGETS_IN_MEMORY = 5;

        private enum State {
            MOVE_TO_TARGET,
            CATCH_ANIMATION,
            EAT_ANIMATION,
            DONE
        }

        private int eatAnimationTimer;
        private int calculatePathCounter;
        private State state = State.DONE;

        ShootTongue() {
            super(
                Behaviors.mem(
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.LOOK_TARGET,
                    Memory.Status.REGISTERED,
                    Memory.ATTACK_TARGET,
                    Memory.Status.VALUE_PRESENT,
                    Memory.IS_PANICKING,
                    Memory.Status.VALUE_ABSENT),
                100);
        }

        private static Vec3 position(Entity e) {
            return Vec3.createVectorHelper(e.posX, e.boundingBox.minY, e.posZ);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityFrog body) {
            EntityLivingBase target = body.brain.getMemory(Memory.ATTACK_TARGET)
                .get();
            boolean canPathfindToTarget = canPathfindToTarget(body, target);
            if (!canPathfindToTarget) {
                body.brain.eraseMemory(Memory.ATTACK_TARGET);
                addUnreachableTargetToMemory(body, target);
            }
            return canPathfindToTarget && body.getPose() != CROAKING && canEat(target);
        }

        @Override
        protected boolean canStillUse(World level, EntityFrog body, long timestamp) {
            return body.brain.hasMemoryValue(Memory.ATTACK_TARGET) && this.state != State.DONE
                && !body.brain.hasMemoryValue(Memory.IS_PANICKING);
        }

        @Override
        protected void start(World level, EntityFrog body, long timestamp) {
            EntityLivingBase target = body.brain.getMemory(Memory.ATTACK_TARGET)
                .get();
            Behaviors.lookAtEntity(body, target);
            body.setTongueTarget(target);
            body.brain.setMemory(Memory.WALK_TARGET, new WalkTarget(position(target), 2.0F, 0));
            this.calculatePathCounter = 10;
            this.state = State.MOVE_TO_TARGET;
        }

        @Override
        protected void stop(World level, EntityFrog body, long timestamp) {
            body.brain.eraseMemory(Memory.ATTACK_TARGET);
            body.eraseTongueTarget();
            body.setPose(STANDING);
        }

        private void eatEntity(World level, EntityFrog body) {
            level.playSoundAtEntity(body, FutureOld.MOD_ID + ":entity.frog.eat", 2.0F, 1.0F);
            Entity target = body.getTongueTarget();
            if (target != null && target.isEntityAlive()) {
                body.ai.doHurtTarget(target);
                if (!target.isEntityAlive()) {
                    target.setDead();
                }
            }
        }

        @Override
        protected void tick(World level, EntityFrog body, long timestamp) {
            EntityLivingBase target = body.brain.getMemory(Memory.ATTACK_TARGET)
                .get();
            body.setTongueTarget(target);
            switch (this.state) {
                case MOVE_TO_TARGET:
                    if (target.getDistanceToEntity(body) < EATING_DISTANCE) {
                        level.playSoundAtEntity(body, FutureOld.MOD_ID + ":entity.frog.tongue", 2.0F, 1.0F);
                        body.setPose(USING_TONGUE);
                        double dx = body.posX - target.posX;
                        double dy = body.boundingBox.minY - target.boundingBox.minY;
                        double dz = body.posZ - target.posZ;
                        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        double scale = len < 1.0E-4D ? 0.0D : EATING_MOVEMENT_FACTOR / len;
                        target.motionX = dx * scale;
                        target.motionY = dy * scale;
                        target.motionZ = dz * scale;
                        target.velocityChanged = true;
                        this.eatAnimationTimer = 0;
                        this.state = State.CATCH_ANIMATION;
                    } else if (this.calculatePathCounter <= 0) {
                        body.brain.setMemory(Memory.WALK_TARGET, new WalkTarget(position(target), 2.0F, 0));
                        this.calculatePathCounter = 10;
                    } else {
                        this.calculatePathCounter--;
                    }
                    break;
                case CATCH_ANIMATION:
                    if (this.eatAnimationTimer++ >= 6) {
                        this.state = State.EAT_ANIMATION;
                        eatEntity(level, body);
                    }
                    break;
                case EAT_ANIMATION:
                    if (this.eatAnimationTimer >= 10) {
                        this.state = State.DONE;
                    } else {
                        this.eatAnimationTimer++;
                    }
                    break;
                default:
                    break;
            }
        }

        private boolean canPathfindToTarget(EntityFrog body, EntityLivingBase target) {
            Path path = body.ai.navigation.createPath(target, 0);
            return path != null && path.getDistToTarget() < EATING_DISTANCE;
        }

        private void addUnreachableTargetToMemory(EntityFrog body, EntityLivingBase entity) {
            List<UUID> unreachableTargets = new ArrayList<>(
                body.brain.getMemory(Memory.UNREACHABLE_TONGUE_TARGETS)
                    .orElse(Collections.emptyList()));
            boolean add = !unreachableTargets.contains(entity.getUniqueID());
            if (unreachableTargets.size() == MAX_UNREACHABLE_TONGUE_TARGETS_IN_MEMORY && add) {
                unreachableTargets.remove(0);
            }
            if (add) {
                unreachableTargets.add(entity.getUniqueID());
            }
            body.brain.setMemoryWithExpiry(Memory.UNREACHABLE_TONGUE_TARGETS, unreachableTargets, 100L);
        }
    }
}
