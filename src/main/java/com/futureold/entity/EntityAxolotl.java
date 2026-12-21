package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.ai.AmphibiousPathNavigation;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ModItems;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Axolotl: brain-driven, hunts in water, plays dead, dries out on land; spawns only in lush caves. */
public class EntityAxolotl extends EntityModAnimal implements BrainMob, BucketMob, Behaviors.MeleeMob {

    /** Axolotl.Variant: LUCY, WILD, GOLD, CYAN (common), BLUE (rare). */
    public static final String[] VARIANTS = { "lucy", "wild", "gold", "cyan", "blue" };
    public static final int BLUE = 4;
    public static final int TOTAL_PLAYDEAD_TIME = 200;
    public static final double PLAYER_REGEN_DETECTION_RANGE = 20.0D;
    public static final int RARE_VARIANT_CHANCE = 1200;
    private static final int AXOLOTL_TOTAL_AIR_SUPPLY = 6000;
    private static final int REHYDRATE_AIR_SUPPLY = 1800;
    private static final int REGEN_BUFF_MAX_DURATION = 2400;
    private static final int REGEN_BUFF_BASE_DURATION = 100;
    /** AxolotlAi: the hunting cooldown after a fight. */
    private static final long HUNTING_COOLDOWN = 2400L;

    private static final int DATA_VARIANT = 16;
    private static final int DATA_PLAYING_DEAD = 17;
    private static final int FROM_BUCKET = 18;

    public final BinaryAnimator playingDeadAnimator = new BinaryAnimator(10, true);
    public final BinaryAnimator inWaterAnimator = new BinaryAnimator(10, true);
    public final BinaryAnimator onGroundAnimator = new BinaryAnimator(10, true);
    public final BinaryAnimator movingAnimator = new BinaryAnimator(10, true);
    public final AnimationState swimAnimationState = new AnimationState();
    public final AnimationState walkAnimationState = new AnimationState();
    public final AnimationState walkUnderWaterAnimationState = new AnimationState();
    public final AnimationState idleUnderWaterAnimationState = new AnimationState();
    public final AnimationState idleUnderWaterOnGroundAnimationState = new AnimationState();
    public final AnimationState idleOnGroundAnimationState = new AnimationState();
    public final AnimationState playDeadAnimationState = new AnimationState();
    private final List<AnimationState> allAnimations = Arrays.asList(
        this.swimAnimationState,
        this.walkAnimationState,
        this.walkUnderWaterAnimationState,
        this.idleUnderWaterAnimationState,
        this.idleUnderWaterOnGroundAnimationState,
        this.idleOnGroundAnimationState,
        this.playDeadAnimationState);

    private final Brain<EntityAxolotl> brain;

    public EntityAxolotl(World world) {
        super(world);
        // EntityTypes: 0.75 by 0.42 (a baby half of it: 0.375 by 0.21)
        setSize(0.75F, 0.42F);
        // Attributes.STEP_HEIGHT 1.0
        this.stepHeight = 1.0F;
        setAir(AXOLOTL_TOTAL_AIR_SUPPLY);
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        this.ai.moveControl = new AxolotlMoveControl();
        this.ai.lookControl = new AxolotlLookControl();
        this.ai.navigation = new AmphibiousPathNavigation(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityAxolotl>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Adult<>(),
                new Sensor.HurtBy<>(),
                new Sensor.AxolotlAttackables<>(
                    e -> EntityTags.is(e, "axolotl_always_hostiles"),
                    e -> EntityTags.is(e, "axolotl_hunt_targets")),
                new Sensor.Tempting<>(EntityAxolotl::isFood, 10.0D)));
        addActivities();
    }

    /** Registers the axolotl. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityAxolotl.class, "axolotl", 38, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_VARIANT, 0);
        this.dataWatcher.addObject(DATA_PLAYING_DEAD, (byte) 0);
        this.dataWatcher.addObject(FROM_BUCKET, (byte) 0);
    }

    /** createAttributes: Animal's (follow range 16, tempt range 10), health 14, speed 1, attack damage 2. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(14.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(1.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
    }

    /** EntityTypes: eyes at 0.2751; BABY_DIMENSIONS: at 0.09375. */
    @Override
    public float getEyeHeight() {
        return isChild() ? 0.09375F : 0.2751F;
    }

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    @Override
    public int getMaxHeadXRot() {
        return 1;
    }

    @Override
    public int getMaxHeadYRot() {
        return 1;
    }

    // ------------------------------------------------------------------ data

    public static final class Data {

        /** axolotl_food (references: the bucket of tropical fish), axolotls_spawnable_on (clay). */
        public List<String> food = Collections.emptyList();
        public List<String> spawnable_on = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityAxolotl.class.getResourceAsStream("/assets/futureold/axolotls.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("axolotls.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** isFood: axolotl_food. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    // ------------------------------------------------------------------ the brain (AxolotlAi)

    private static float getSpeedModifierChasing(EntityAxolotl mob) {
        return mob.isInWater() ? 0.6F : 0.15F;
    }

    private static float getSpeedModifierFollowingAdult(EntityAxolotl mob) {
        return mob.isInWater() ? 0.6F : 0.15F;
    }

    private static float getSpeedModifier(EntityAxolotl mob) {
        return mob.isInWater() ? 0.5F : 0.15F;
    }

    /** AxolotlAi.getActivities: core, idle, fight, play dead. */
    private void addActivities() {
        Brain<EntityAxolotl> b = this.brain;
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.LookAtTargetSink<EntityAxolotl>(45, 90),
            new Behaviors.MoveToTargetSink<EntityAxolotl>(),
            Behaviors.<EntityAxolotl>validatePlayDead(),
            new Behaviors.CountDownCooldownTicks<EntityAxolotl>(Memory.TEMPTATION_COOLDOWN_TICKS));
        b.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            0,
            Behaviors.<EntityAxolotl>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            1,
            new Behaviors.AnimalMakeLove<EntityAxolotl>(EntityAxolotl.class, 0.2F, 2),
            2,
            GateBehavior.<EntityAxolotl>runOne(
                Collections.emptyMap(),
                new Behaviors.FollowTemptation<EntityAxolotl>(mob -> getSpeedModifier((EntityAxolotl) mob)),
                1,
                Behaviors.<EntityAxolotl>babyFollowAdult(
                    5,
                    16,
                    EntityAxolotl::getSpeedModifierFollowingAdult,
                    Memory.NEAREST_VISIBLE_ADULT,
                    false),
                1),
            3,
            Behaviors.<EntityAxolotl>startAttacking(
                body -> true,
                body -> Behaviors.isBreeding(body) ? Optional.<EntityLivingBase>empty()
                    : body.brain.getMemory(Memory.NEAREST_ATTACKABLE)),
            3,
            Behaviors.<EntityAxolotl>tryFindLiquid(6, 0.15F),
            4,
            new GateBehavior<EntityAxolotl>(
                Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT),
                Collections.emptySet(),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.TRY_ALL,
                Behaviors.<EntityAxolotl>swim(0.5F),
                2,
                Behaviors.<EntityAxolotl>stroll(0.15F, false),
                2,
                Behaviors.<EntityAxolotl>setWalkTargetFromLookTarget(
                    EntityAxolotl::canSetWalkTargetFromLookTarget,
                    EntityAxolotl::getSpeedModifier,
                    3),
                3,
                OneShot.<EntityAxolotl>triggerIf(EntityAxolotl::isInWater),
                5,
                OneShot.<EntityAxolotl>triggerIf(e -> e.onGround),
                5));
        b.addActivity(
            Activity.FIGHT,
            0,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ATTACK_TARGET),
            Behaviors.<EntityAxolotl>stopAttackingIfTargetInvalid(EntityAxolotl::onStopAttacking),
            Behaviors.<EntityAxolotl>setWalkTargetFromAttackTargetIfTargetOutOfReach(
                EntityAxolotl::getSpeedModifierChasing),
            Behaviors.<EntityAxolotl>meleeAttack(20),
            Behaviors.<EntityAxolotl>eraseMemoryIf(Behaviors::isBreeding, Memory.ATTACK_TARGET));
        b.addActivity(
            Activity.PLAY_DEAD,
            Behaviors.mem(Memory.PLAY_DEAD_TICKS, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.PLAY_DEAD_TICKS),
            0,
            new PlayDead(),
            1,
            Behaviors.<EntityAxolotl>eraseMemoryIf(Behaviors::isBreeding, Memory.PLAY_DEAD_TICKS));
    }

    /** canSetWalkTargetFromLookTarget: what it looks at is in water as much as it is. */
    private static boolean canSetWalkTargetFromLookTarget(EntityAxolotl body) {
        return body.brain.getMemory(Memory.LOOK_TARGET)
            .map(t -> {
                int[] p = t.currentBlockPosition();
                return RandomPos.isWater(body.worldObj, p[0], p[1], p[2]) == body.isInWater();
            })
            .orElse(false);
    }

    /** Picks the activity: play dead, fight or idle; a finished fight starts the hunting cooldown. */
    private void updateActivity() {
        Activity oldActivity = this.brain.getActiveNonCoreActivity()
            .orElse(null);
        if (oldActivity != Activity.PLAY_DEAD) {
            this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.PLAY_DEAD, Activity.FIGHT, Activity.IDLE));
            if (oldActivity == Activity.FIGHT && this.brain.getActiveNonCoreActivity()
                .orElse(null) != Activity.FIGHT) {
                this.brain.setMemoryWithExpiry(Memory.HAS_HUNTING_COOLDOWN, Boolean.TRUE, HUNTING_COOLDOWN);
            }
        }
    }

    /** customServerAiStep: the brain, the activity, then whether it plays dead (synced). */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        updateActivity();
        Optional<Integer> playDeadTicks = this.brain.getMemory(Memory.PLAY_DEAD_TICKS);
        setPlayingDead(playDeadTicks.isPresent() && playDeadTicks.get() > 0);
    }

    @Override
    public EntityLivingBase getAttackTarget() {
        // getTarget: the brain's
        return this.brain == null ? null
            : this.brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    /** When its target was killed by a player, gives that player regeneration and removes mining fatigue. */
    private static void onStopAttacking(EntityAxolotl body, EntityLivingBase target) {
        if (target.getHealth() > 0.0F) {
            return;
        }
        net.minecraft.entity.Entity killer;
        if (target instanceof com.futureold.entity.ai.AiMob) {
            DamageSource source = ((com.futureold.entity.ai.AiMob) target).ai()
                .getLastDamageSource();
            killer = source == null ? null : source.getEntity();
        } else {
            killer = target.getAITarget();
        }
        if (killer instanceof EntityPlayer
            && body.worldObj.getEntitiesWithinAABB(
                EntityPlayer.class,
                body.boundingBox.expand(
                    PLAYER_REGEN_DETECTION_RANGE,
                    PLAYER_REGEN_DETECTION_RANGE,
                    PLAYER_REGEN_DETECTION_RANGE))
                .contains(killer)) {
            body.applySupportingEffects((EntityPlayer) killer);
        }
    }

    /** applySupportingEffects: 5 s more regeneration I (2 min at most), mining fatigue gone. */
    public void applySupportingEffects(EntityPlayer player) {
        PotionEffect regenEffect = player.getActivePotionEffect(Potion.regeneration);
        // endsWithin(2399)
        if (regenEffect == null || regenEffect.getDuration() <= REGEN_BUFF_MAX_DURATION - 1) {
            int previousDuration = regenEffect != null ? regenEffect.getDuration() : 0;
            int regenDuration = Math.min(REGEN_BUFF_MAX_DURATION, REGEN_BUFF_BASE_DURATION + previousDuration);
            // addEffect(effect, this): effects_changed with the axolotl as source
            com.futureold.advancement.AdvancementEvents.effectSource = this;
            try {
                player.addPotionEffect(new PotionEffect(Potion.regeneration.id, regenDuration, 0));
            } finally {
                com.futureold.advancement.AdvancementEvents.effectSource = null;
            }
        }
        player.removePotionEffect(Potion.digSlowdown.id);
    }

    @Override
    public boolean attackEntityAsMob(net.minecraft.entity.Entity target) {
        return doHurtTarget(target);
    }

    /** Mob.doHurtTarget, with playAttackSound when it hurts. */
    @Override
    public boolean doHurtTarget(net.minecraft.entity.Entity target) {
        boolean hurt = this.ai.doHurtTarget(target);
        if (hurt) {
            playSound(FutureOld.MOD_ID + ":entity.axolotl.attack", 1.0F, 1.0F);
        }
        return hurt;
    }

    /** Sometimes plays dead for 10 s when hurt in water. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote) {
            float currentHealth = getHealth();
            if (this.rand.nextInt(3) == 0
                && (this.rand.nextInt(3) < amount || currentHealth / getMaxHealth() < 0.5F)
                && amount < currentHealth
                && isInWater()
                && (source.getEntity() != null || source.getSourceOfDamage() != null)
                && !isPlayingDead()) {
                this.brain.setMemory(Memory.PLAY_DEAD_TICKS, TOTAL_PLAYDEAD_TIME);
            }
        }
        return super.attackEntityFrom(source, amount);
    }

    // ------------------------------------------------------------------ playing dead, air, animations

    public boolean isPlayingDead() {
        return this.dataWatcher.getWatchableObjectByte(DATA_PLAYING_DEAD) != 0;
    }

    public void setPlayingDead(boolean playingDead) {
        this.dataWatcher.updateObject(DATA_PLAYING_DEAD, (byte) (playingDead ? 1 : 0));
    }

    /** Server: air drains out of water and hurts when dry; client: animations. */
    @Override
    public void onEntityUpdate() {
        int airSupply = getAir();
        super.onEntityUpdate();
        if (!this.worldObj.isRemote) {
            if (isEntityAlive() && !isWet()) {
                setAir(airSupply - 1);
                if (getAir() <= -20) {
                    setAir(0);
                    attackEntityFrom(EntityNautilus.DRY_OUT, 2.0F);
                }
            } else {
                setAir(AXOLOTL_TOTAL_AIR_SUPPLY);
            }
        } else if (isChild()) {
            tickBabyAnimations();
        } else {
            tickAdultAnimations();
        }
    }

    /** rehydrate: 1800 ticks of air more (6000 at most). */
    public void rehydrate() {
        setAir(Math.min(getAir() + REHYDRATE_AIR_SUPPLY, AXOLOTL_TOTAL_AIR_SUPPLY));
    }

    private boolean isMoving() {
        // walkAnimation.isMoving() || getXRot() != xRotO || getYRot() != yRotO
        return this.limbSwingAmount > 1.0E-5F || this.rotationPitch != this.prevRotationPitch
            || this.rotationYaw != this.prevRotationYaw;
    }

    private void tickBabyAnimations() {
        boolean isInWater = isInWater();
        boolean isMoving = isMoving();
        this.movingAnimator.tick(isMoving);
        if (isPlayingDead()) {
            soloAnimation(this.playDeadAnimationState);
        } else if (isMoving) {
            if (isInWater && !this.onGround) {
                soloAnimation(this.swimAnimationState);
            } else if (!isInWater && this.onGround) {
                soloAnimation(this.walkAnimationState);
            } else {
                soloAnimation(this.walkUnderWaterAnimationState);
            }
        } else if (isInWater && !this.onGround) {
            soloAnimation(this.idleUnderWaterAnimationState);
        } else if (isInWater && this.onGround) {
            soloAnimation(this.idleUnderWaterOnGroundAnimationState);
        } else {
            soloAnimation(this.idleOnGroundAnimationState);
        }
    }

    private void soloAnimation(AnimationState toStart) {
        for (AnimationState animation : this.allAnimations) {
            if (animation == toStart) {
                animation.startIfStopped(this.ticksExisted);
            } else {
                animation.stop();
            }
        }
    }

    /** tickAdultAnimations: playing dead, in water, on the ground or in the air, and moving, eased over 10 ticks. */
    private void tickAdultAnimations() {
        boolean playingDead = isPlayingDead();
        boolean inWater = !playingDead && isInWater();
        boolean onGround = !playingDead && !inWater && this.onGround;
        this.playingDeadAnimator.tick(playingDead);
        this.inWaterAnimator.tick(inWater);
        this.onGroundAnimator.tick(onGround);
        this.movingAnimator.tick(isMoving());
    }

    // ------------------------------------------------------------------ moving

    /** Swims in water, walks on land; only the server moves it. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        float up = this.ai.yya;
        if (this.worldObj.isRemote) {
            // the client's axolotl is only lerped to the server's positions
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
            float friction = blockFriction * 0.91F;
            this.motionX *= friction;
            this.motionY = movementY * 0.98F;
            this.motionZ *= friction;
        }
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float distance = MathHelper.sqrt_double(dx * dx + dz * dz);
        this.limbSwingAmount += (Math.min(distance * 4.0F, 1.0F) - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** Entity.moveRelative. */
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

    /** Uses 26.3's "touching water" check instead of 1.7.10's deeper one. */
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

    /** getWalkTargetValue: 0 everywhere. */
    @Override
    public float getBlockPathWeight(int x, int y, int z) {
        return 0.0F;
    }

    // ------------------------------------------------------------------ variants, spawning, breeding

    public int getVariant() {
        int id = this.dataWatcher.getWatchableObjectInt(DATA_VARIANT);
        // ByIdMap.continuous, OutOfBoundsStrategy.ZERO
        return id >= 0 && id < VARIANTS.length ? id : 0;
    }

    public void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_VARIANT, variant);
    }

    /** Variant.getCommonSpawnVariant: one of lucy, wild, gold and cyan. */
    private static int commonSpawnVariant(java.util.Random random) {
        return random.nextInt(BLUE);
    }

    /** AxolotlGroupData: the group's two variants; how many of it spawned (AgeableMobGroupData). */
    private static final class GroupData implements IEntityLivingData {

        final int[] types;
        int groupSize;

        GroupData(int... types) {
            this.types = types;
        }
    }

    /** Picks a group variant on spawn; the third and later in a group are babies. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        boolean isBaby = false;
        if (groupData instanceof GroupData) {
            if (((GroupData) groupData).groupSize >= 2) {
                isBaby = true;
            }
        } else {
            groupData = new GroupData(commonSpawnVariant(this.rand), commonSpawnVariant(this.rand));
        }
        GroupData group = (GroupData) groupData;
        setVariant(group.types[this.rand.nextInt(group.types.length)]);
        if (isBaby) {
            setGrowingAge(-24000);
        }
        // AgeableMob.finalizeSpawn: counts the group (its baby chance AgeableMobGroupData(false) has none)
        super.onSpawnWithEgg(null);
        group.groupSize++;
        return groupData;
    }

    /** MobBucketItem spawns it with EntitySpawnReason.BUCKET: finalizeSpawn then does nothing (lucy, unless kept). */
    @Override
    public boolean finalizeFromBucket() {
        return false;
    }

    /** Spawns in water over the right block with nothing in the way. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        return ModBlocks.isAnyBlock(data().spawnable_on, this.worldObj, x, y - 1, z)
            && RandomPos.isWater(this.worldObj, x, y, z)
            && !this.worldObj.getBlock(x, y + 1, z)
                .isNormalCube()
            && this.worldObj.checkNoEntityCollision(this.boundingBox);
    }

    /** Its own spawn category (axolotls), which 1.7.10 has not: counted in none. */
    @Override
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        return false;
    }

    /** Baby takes a parent's variant, 1 in 1200 is blue. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityAxolotl baby = new EntityAxolotl(this.worldObj);
        int variant;
        if (this.rand.nextInt(RARE_VARIANT_CHANCE) == 0) {
            variant = BLUE;
        } else {
            variant = this.rand.nextBoolean() || !(partner instanceof EntityAxolotl) ? getVariant()
                : ((EntityAxolotl) partner).getVariant();
        }
        baby.setVariant(variant);
        baby.func_110163_bv();
        return baby;
    }

    /** usePlayerItem: a bucket of tropical fish leaves a water bucket. */
    @Override
    protected void useFood(EntityPlayer player, ItemStack held) {
        if (!ModItems.is(held, "tropical_fish_bucket")) {
            super.useFood(player, held);
            return;
        }
        // ItemUtils.createFilledResult
        ItemStack water = new ItemStack(Items.water_bucket);
        if (player.capabilities.isCreativeMode) {
            if (!player.inventory.hasItemStack(water)) {
                player.inventory.addItemStackToInventory(water);
            }
        } else if (--held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, water);
        } else if (!player.inventory.addItemStackToInventory(water)) {
            player.dropPlayerItemWithRandomChoice(water, false);
        }
    }

    /** mobInteract: a water bucket takes it up, else Animal's. */
    @Override
    public boolean interact(EntityPlayer player) {
        if (BucketMob.pickUp(
            this,
            player,
            ModItems.stack("axolotl_bucket", 1),
            FutureOld.MOD_ID + ":item.bucket.fill_axolotl")) {
            return true;
        }
        return super.interact(player);
    }

    // ------------------------------------------------------------------ the bucket

    public boolean fromBucket() {
        return this.dataWatcher.getWatchableObjectByte(FROM_BUCKET) != 0;
    }

    @Override
    public void setFromBucket(boolean fromBucket) {
        this.dataWatcher.updateObject(FROM_BUCKET, (byte) (fromBucket ? 1 : 0));
    }

    /** saveToBucketTag: Bucketable's, its variant (26.3's component), age, age lock and hunting cooldown left. */
    @Override
    public void saveToBucketTag(ItemStack bucket) {
        NBTTagCompound tag = BucketMob.saveDefault(this, bucket);
        tag.setInteger("Variant", getVariant());
        tag.setInteger("Age", getGrowingAge());
        tag.setBoolean("AgeLocked", AgeLock.isLocked(this));
        if (this.brain.hasMemoryValue(Memory.HAS_HUNTING_COOLDOWN)) {
            tag.setLong("HuntingCooldown", this.brain.getTimeUntilExpiry(Memory.HAS_HUNTING_COOLDOWN));
        }
    }

    @Override
    public void loadFromBucketTag(NBTTagCompound tag) {
        BucketMob.loadDefault(this, tag);
        if (tag.hasKey("Variant")) {
            setVariant(tag.getInteger("Variant"));
        }
        setGrowingAge(tag.getInteger("Age"));
        ((AgeLock.Lockable) this).futureold$setAgeLocked(tag.getBoolean("AgeLocked"));
        if (tag.hasKey("HuntingCooldown")) {
            this.brain.setMemoryWithExpiry(Memory.HAS_HUNTING_COOLDOWN, Boolean.TRUE, tag.getLong("HuntingCooldown"));
        } else {
            this.brain.eraseMemory(Memory.HAS_HUNTING_COOLDOWN);
        }
    }

    /** requiresCustomPersistence and removeWhenFarAway: from a bucket or named, it stays. */
    @Override
    protected boolean canDespawn() {
        return !fromBucket() && !hasCustomNameTag();
    }

    // ------------------------------------------------------------------ sounds

    /** playAmbientSound: none while it plays dead. */
    @Override
    public void playLivingSound() {
        if (!isPlayingDead()) {
            super.playLivingSound();
        }
    }

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + (isInWater() ? ":entity.axolotl.idle_water" : ":entity.axolotl.idle_air");
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.axolotl.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.axolotl.death";
    }

    @Override
    protected String getSplashSound() {
        return FutureOld.MOD_ID + ":entity.axolotl.splash";
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity.axolotl.swim";
    }

    /** Its loot table has nothing (Animal's experience: 1 to 3). */
    @Override
    protected void dropFewItems(boolean killedByPlayer, int looting) {}

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Variant", getVariant());
        tag.setBoolean("FromBucket", fromBucket());
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setVariant(tag.getInteger("Variant"));
        setFromBucket(tag.getBoolean("FromBucket"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ controls and behaviors

    /** AxolotlMoveControl: SmoothSwimmingMoveControl (85, 10, 0.1, 0.5, no gravity), still while it plays dead. */
    private final class AxolotlMoveControl extends MoveControl.SmoothSwimming {

        AxolotlMoveControl() {
            super(EntityAxolotl.this.ai, 85, 10, 0.1F, 0.5F, false);
        }

        @Override
        public void tick() {
            if (!isPlayingDead()) {
                super.tick();
            }
        }
    }

    /** AxolotlLookControl: SmoothSwimmingLookControl (20), still while it plays dead. */
    private final class AxolotlLookControl extends LookControl.SmoothSwimming {

        AxolotlLookControl() {
            super(EntityAxolotl.this.ai, 20);
        }

        @Override
        public void tick() {
            if (!isPlayingDead()) {
                super.tick();
            }
        }
    }

    /** Play dead for up to 10 s in water, with regeneration. */
    private static final class PlayDead extends Behavior<EntityAxolotl> {

        PlayDead() {
            super(
                Behaviors.mem(
                    Memory.PLAY_DEAD_TICKS,
                    Memory.Status.VALUE_PRESENT,
                    Memory.HURT_BY_ENTITY,
                    Memory.Status.VALUE_PRESENT),
                TOTAL_PLAYDEAD_TIME);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityAxolotl body) {
            return body.isInWater();
        }

        @Override
        protected boolean canStillUse(World level, EntityAxolotl body, long timestamp) {
            return body.isInWater() && body.brain.hasMemoryValue(Memory.PLAY_DEAD_TICKS);
        }

        @Override
        protected void start(World level, EntityAxolotl body, long timestamp) {
            body.brain.eraseMemory(Memory.WALK_TARGET);
            body.brain.eraseMemory(Memory.LOOK_TARGET);
            body.addPotionEffect(new PotionEffect(Potion.regeneration.id, TOTAL_PLAYDEAD_TIME, 0));
        }
    }
}
