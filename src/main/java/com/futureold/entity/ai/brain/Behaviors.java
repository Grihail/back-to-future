package com.futureold.entity.ai.brain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.block.ModBlocks;
import com.futureold.entity.Armor;
import com.futureold.entity.ManhattanBox;
import com.futureold.entity.Monsters;
import com.futureold.entity.NoAnger;
import com.futureold.entity.Shields;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.PathNavigation;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.WalkNodeEvaluator;

/** Brain behaviors from 26.3 used by the mod's mobs. */
public final class Behaviors {

    private Behaviors() {}

    /** Plane.HORIZONTAL: north, east, south, west. */
    static final int[][] HORIZONTAL = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };

    static MobAi ai(EntityCreature body) {
        return ((AiMob) body).ai();
    }

    /** Memories and their statuses in turn (ImmutableMap.of). */
    public static Map<Memory<?>, Memory.Status> mem(Object... memoriesAndStatuses) {
        Map<Memory<?>, Memory.Status> m = new LinkedHashMap<>();
        for (int i = 0; i < memoriesAndStatuses.length; i += 2) {
            m.put((Memory<?>) memoriesAndStatuses[i], (Memory.Status) memoriesAndStatuses[i + 1]);
        }
        return m;
    }

    static final Memory.Status PRESENT = Memory.Status.VALUE_PRESENT;
    static final Memory.Status ABSENT = Memory.Status.VALUE_ABSENT;
    static final Memory.Status REGISTERED = Memory.Status.REGISTERED;

    /** Entity.blockPosition. */
    static int[] blockPos(EntityCreature e) {
        return new int[] { MathHelper.floor_double(e.posX), MathHelper.floor_double(e.posY),
            MathHelper.floor_double(e.posZ) };
    }

    /** UniformInt.sample: between both, inclusive. */
    public static int sample(Random random, int minInclusive, int maxInclusive) {
        return random.nextInt(maxInclusive - minInclusive + 1) + minInclusive;
    }

    /** No collision at a place (BlockState.getCollisionShape().isEmpty()). */
    static boolean noCollision(World world, int x, int y, int z) {
        return Double.isNaN(WalkNodeEvaluator.collisionTop(world, x, y, z));
    }

    /** A fluid there (FluidState.isEmpty() not): water (waterlogged too) or lava. */
    static boolean hasFluid(World world, int x, int y, int z) {
        return RandomPos.isWater(world, x, y, z) || world.getBlock(x, y, z)
            .getMaterial() == net.minecraft.block.material.Material.lava;
    }

    // ------------------------------------------------------------------ BehaviorUtils

    public static void lookAtEntity(EntityCreature looker, EntityLivingBase target) {
        Brain.of(looker)
            .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
    }

    public static void setWalkAndLookTargetMemories(EntityCreature walker, PositionTracker target, float speedModifier,
        int closeEnoughDistance) {
        Brain<?> brain = Brain.of(walker);
        brain.setMemory(Memory.LOOK_TARGET, target);
        brain.setMemory(Memory.WALK_TARGET, new WalkTarget(target, speedModifier, closeEnoughDistance));
    }

    public static void lockGazeAndWalkToEachOther(EntityCreature a, EntityCreature b, float speedModifier,
        int closeEnoughDistance) {
        lookAtEntity(a, b);
        lookAtEntity(b, a);
        setWalkAndLookTargetMemories(a, new PositionTracker.EntityTracker(b, true), speedModifier, closeEnoughDistance);
        setWalkAndLookTargetMemories(b, new PositionTracker.EntityTracker(a, true), speedModifier, closeEnoughDistance);
    }

    public static boolean entityIsVisible(Brain<?> brain, EntityLivingBase target) {
        Optional<NearestVisibleLivingEntities> visible = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES);
        return visible.isPresent() && visible.get()
            .contains(target);
    }

    public static boolean isBreeding(EntityCreature body) {
        return Brain.of(body)
            .hasMemoryValue(Memory.BREED_TARGET);
    }

    // ------------------------------------------------------------------ core

    /** Runs to random spots when hurt, or to water if burning. */
    public static class AnimalPanic<E extends EntityCreature> extends Behavior<E> {

        private final float speedModifier;
        /** AnimalPanic(speed, flyHeight): a flyer's place, in the air or water by its look; else on land. */
        private final Integer flyHeight;
        /** panicCausingDamageTypes: panic_causes by default. */
        private final Predicate<DamageSource> panicCauses;

        public AnimalPanic(float speedModifier) {
            this(speedModifier, null, Goals::isPanicCause);
        }

        public AnimalPanic(float speedModifier, int flyHeight) {
            this(speedModifier, Integer.valueOf(flyHeight), Goals::isPanicCause);
        }

        /** AnimalPanic(speed, panicCausingDamageTypes): on land, panicked by what the test takes. */
        public AnimalPanic(float speedModifier, Predicate<DamageSource> panicCauses) {
            this(speedModifier, null, panicCauses);
        }

        private AnimalPanic(float speedModifier, Integer flyHeight, Predicate<DamageSource> panicCauses) {
            super(mem(Memory.IS_PANICKING, REGISTERED, Memory.HURT_BY, REGISTERED), 100, 120);
            this.speedModifier = speedModifier;
            this.flyHeight = flyHeight;
            this.panicCauses = panicCauses;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            Brain<?> brain = Brain.of(body);
            Optional<DamageSource> hurtBy = brain.getMemory(Memory.HURT_BY);
            return hurtBy.isPresent() && this.panicCauses.test(hurtBy.get())
                || brain.hasMemoryValue(Memory.IS_PANICKING);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return true;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            brain.setMemory(Memory.IS_PANICKING, Boolean.TRUE);
            brain.eraseMemory(Memory.WALK_TARGET);
            ai(body).navigation.stop();
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.IS_PANICKING);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            if (ai(body).navigation.isDone()) {
                Vec3 panicToPos = getPanicPos(body, level);
                if (panicToPos != null) {
                    Brain.of(body)
                        .setMemory(Memory.WALK_TARGET, new WalkTarget(panicToPos, this.speedModifier, 0));
                }
            }
        }

        private Vec3 getPanicPos(E body, World level) {
            if (body.isBurning()) {
                int[] water = lookForWater(level, body);
                if (water != null) {
                    return Vec3.createVectorHelper(water[0] + 0.5D, water[1], water[2] + 0.5D);
                }
            }
            if (this.flyHeight != null) {
                double[] view = viewVector(body);
                return RandomPos.airAndWater((AiMob) body, 5, 4, this.flyHeight, view[0], view[2], Math.PI / 2.0D);
            }
            return RandomPos.landPos((AiMob) body, 5, 4);
        }

        /** Nearest water within 5 blocks, if the mob's own spot has no collision. */
        private static int[] lookForWater(World level, EntityCreature mob) {
            int[] p = blockPos(mob);
            if (!noCollision(level, p[0], p[1], p[2])) {
                return null;
            }
            for (int[] d : ManhattanBox.offsets(5, 1, 5)) {
                if (RandomPos.isWater(level, p[0] + d[0], p[1] + d[1], p[2] + d[2])) {
                    return new int[] { p[0] + d[0], p[1] + d[1], p[2] + d[2] };
                }
            }
            return null;
        }
    }

    /** LookAtTargetSink: it looks at what it remembers to look at while it sees that (min to max ticks). */
    public static class LookAtTargetSink<E extends EntityCreature> extends Behavior<E> {

        public LookAtTargetSink(int minDuration, int maxDuration) {
            super(mem(Memory.LOOK_TARGET, PRESENT), minDuration, maxDuration);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            Optional<PositionTracker> t = Brain.of(body)
                .getMemory(Memory.LOOK_TARGET);
            return t.isPresent() && t.get()
                .isVisibleBy(body);
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.LOOK_TARGET);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            Optional<PositionTracker> t = Brain.of(body)
                .getMemory(Memory.LOOK_TARGET);
            if (t.isPresent()) {
                Vec3 pos = t.get()
                    .currentPosition();
                ai(body).lookControl.setLookAt(pos.xCoord, pos.yCoord, pos.zCoord);
            }
        }
    }

    /** Walks a path to the walk target, repathing when it moves and giving up when unreachable. */
    public static class MoveToTargetSink<E extends EntityCreature> extends Behavior<E> {

        private int remainingCooldown;
        private Path path;
        private int[] lastTargetPos;
        private float speedModifier;

        public MoveToTargetSink() {
            this(150, 250);
        }

        public MoveToTargetSink(int minTimeout, int maxTimeout) {
            super(
                mem(Memory.CANT_REACH_WALK_TARGET_SINCE, REGISTERED, Memory.PATH, ABSENT, Memory.WALK_TARGET, PRESENT),
                minTimeout,
                maxTimeout);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            if (this.remainingCooldown > 0) {
                this.remainingCooldown--;
                return false;
            }
            Brain<?> brain = Brain.of(body);
            WalkTarget walkTarget = brain.getMemory(Memory.WALK_TARGET)
                .get();
            boolean reachedTarget = reachedTarget(body, walkTarget);
            if (!reachedTarget && tryComputePath(body, walkTarget, level.getTotalWorldTime())) {
                this.lastTargetPos = walkTarget.getTarget()
                    .currentBlockPosition();
                return true;
            }
            brain.eraseMemory(Memory.WALK_TARGET);
            if (reachedTarget) {
                brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
            }
            return false;
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            if (this.path == null || this.lastTargetPos == null) {
                return false;
            }
            Optional<WalkTarget> walkTarget = Brain.of(body)
                .getMemory(Memory.WALK_TARGET);
            return !ai(body).navigation.isDone() && walkTarget.isPresent() && !reachedTarget(body, walkTarget.get());
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            Optional<WalkTarget> walkTarget = brain.getMemory(Memory.WALK_TARGET);
            if (walkTarget.isPresent() && !reachedTarget(body, walkTarget.get()) && ai(body).navigation.isStuck()) {
                this.remainingCooldown = level.rand.nextInt(40);
            }
            ai(body).navigation.stop();
            brain.eraseMemory(Memory.WALK_TARGET);
            brain.eraseMemory(Memory.PATH);
            this.path = null;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            Brain.of(body)
                .setMemory(Memory.PATH, this.path);
            ai(body).navigation.moveTo(this.path, this.speedModifier);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            Path newPath = ai(body).navigation.getPath();
            Brain<?> brain = Brain.of(body);
            if (this.path != newPath) {
                this.path = newPath;
                brain.setMemory(Memory.PATH, newPath);
            }
            if (newPath != null && this.lastTargetPos != null) {
                WalkTarget walkTarget = brain.getMemory(Memory.WALK_TARGET)
                    .get();
                int[] t = walkTarget.getTarget()
                    .currentBlockPosition();
                if (distSqr(t, this.lastTargetPos) > 4.0D
                    && tryComputePath(body, walkTarget, level.getTotalWorldTime())) {
                    this.lastTargetPos = t;
                    start(level, body, timestamp);
                }
            }
        }

        private static double distSqr(int[] a, int[] b) {
            double dx = a[0] - b[0];
            double dy = a[1] - b[1];
            double dz = a[2] - b[2];
            return dx * dx + dy * dy + dz * dz;
        }

        private boolean tryComputePath(E body, WalkTarget walkTarget, long timestamp) {
            int[] targetPos = walkTarget.getTarget()
                .currentBlockPosition();
            PathNavigation nav = ai(body).navigation;
            this.path = nav.createPath(targetPos[0], targetPos[1], targetPos[2], 0);
            this.speedModifier = walkTarget.getSpeedModifier();
            Brain<?> brain = Brain.of(body);
            if (reachedTarget(body, walkTarget)) {
                brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
            } else {
                boolean canReach = this.path != null && this.path.canReach();
                if (canReach) {
                    brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                } else if (!brain.hasMemoryValue(Memory.CANT_REACH_WALK_TARGET_SINCE)) {
                    brain.setMemory(Memory.CANT_REACH_WALK_TARGET_SINCE, timestamp);
                }
                if (this.path != null) {
                    return true;
                }
                Vec3 partialStep = RandomPos.defaultPosTowards(
                    (AiMob) body,
                    10,
                    7,
                    Vec3.createVectorHelper(targetPos[0] + 0.5D, targetPos[1], targetPos[2] + 0.5D),
                    (float) (Math.PI / 2));
                if (partialStep != null) {
                    this.path = nav.createPath(partialStep.xCoord, partialStep.yCoord, partialStep.zCoord, 0);
                    return this.path != null;
                }
            }
            return false;
        }

        private boolean reachedTarget(E body, WalkTarget walkTarget) {
            int[] t = walkTarget.getTarget()
                .currentBlockPosition();
            int[] p = blockPos(body);
            return Math.abs(t[0] - p[0]) + Math.abs(t[1] - p[1]) + Math.abs(t[2] - p[2])
                <= walkTarget.getCloseEnoughDist();
        }
    }

    /** CountDownCooldownTicks: the memory counts down by a tick each tick, and goes at 0. */
    public static class CountDownCooldownTicks<E extends EntityCreature> extends Behavior<E> {

        private final Memory<Integer> cooldownTicks;

        public CountDownCooldownTicks(Memory<Integer> cooldownTicks) {
            super(mem(cooldownTicks, PRESENT));
            this.cooldownTicks = cooldownTicks;
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            Optional<Integer> ticks = Brain.of(body)
                .getMemory(this.cooldownTicks);
            return ticks.isPresent() && ticks.get() > 0;
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            brain.setMemory(
                this.cooldownTicks,
                brain.getMemory(this.cooldownTicks)
                    .get() - 1);
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain.of(body)
                .eraseMemory(this.cooldownTicks);
        }
    }

    // ------------------------------------------------------------------ idle

    /** Every so often looks at the nearest visible matching entity. */
    public static <E extends EntityCreature> OneShot<E> setEntityLookTargetSometimes(Predicate<EntityLivingBase> kind,
        float maxDist, int minInterval, int maxInterval) {
        float maxDistSqr = maxDist * maxDist;
        int[] ticksUntilNextStart = { 0 };
        return OneShot.create(
            mem(Memory.LOOK_TARGET, ABSENT, Memory.NEAREST_VISIBLE_LIVING_ENTITIES, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                Optional<EntityLivingBase> target = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get()
                    .findClosest(kind.and(mob -> mob.getDistanceSqToEntity(body) <= maxDistSqr));
                if (!target.isPresent()) {
                    return false;
                }
                // SetEntityLookTargetSometimes.Ticker
                if (ticksUntilNextStart[0] == 0) {
                    ticksUntilNextStart[0] = sample(level.rand, minInterval, maxInterval) - 1;
                    return false;
                }
                if (--ticksUntilNextStart[0] != 0) {
                    return false;
                }
                brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target.get(), true));
                return true;
            });
    }

    /** Looks in a random direction when there's nothing else to look at. */
    public static class RandomLookAround<E extends EntityCreature> extends Behavior<E> {

        private final int minInterval;
        private final int maxInterval;
        private final float maxYaw;
        private final float minPitch;
        private final float pitchRange;

        public RandomLookAround(int minInterval, int maxInterval, float maxYaw, float minPitch, float maxPitch) {
            super(mem(Memory.LOOK_TARGET, ABSENT, Memory.GAZE_COOLDOWN_TICKS, ABSENT));
            if (minPitch > maxPitch) {
                throw new IllegalArgumentException(
                    "Minimum pitch is larger than maximum pitch! " + minPitch + " > " + maxPitch);
            }
            this.minInterval = minInterval;
            this.maxInterval = maxInterval;
            this.maxYaw = maxYaw;
            this.minPitch = minPitch;
            this.pitchRange = maxPitch - minPitch;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            Random random = body.getRNG();
            float pitch = MathHelper.clamp_float(random.nextFloat() * this.pitchRange + this.minPitch, -90.0F, 90.0F);
            float rotation = MathHelper
                .wrapAngleTo180_float(body.rotationYaw + 2.0F * random.nextFloat() * this.maxYaw - this.maxYaw);
            // Vec3.directionFromRotation
            float x = pitch * (float) (Math.PI / 180.0D);
            float y = -rotation * (float) (Math.PI / 180.0D);
            float yc = MathHelper.cos(y);
            float ys = MathHelper.sin(y);
            float xc = MathHelper.cos(x);
            float xs = MathHelper.sin(x);
            Brain<?> brain = Brain.of(body);
            brain.setMemory(
                Memory.LOOK_TARGET,
                new PositionTracker.BlockPosTracker(
                    Vec3.createVectorHelper(
                        body.posX + ys * xc,
                        body.posY + body.getEyeHeight() - xs,
                        body.posZ + yc * xc)));
            brain.setMemory(Memory.GAZE_COOLDOWN_TICKS, sample(random, this.minInterval, this.maxInterval));
        }
    }

    /** Players (EntityTypes.PLAYER). */
    public static final Predicate<EntityLivingBase> PLAYER = e -> e instanceof EntityPlayer;

    /** Two animals in love walk to each other and breed. */
    public static class AnimalMakeLove<E extends EntityCreature> extends Behavior<E> {

        private static final int BREED_RANGE = 3;
        private final Class<? extends EntityAnimal> partnerType;
        private final float speedModifier;
        private final int closeEnoughDistance;
        private long spawnChildAtTime;

        public AnimalMakeLove(Class<? extends EntityAnimal> partnerType) {
            this(partnerType, 1.0F, 2);
        }

        public AnimalMakeLove(Class<? extends EntityAnimal> partnerType, float speedModifier, int closeEnoughDistance) {
            super(
                mem(
                    Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                    PRESENT,
                    Memory.BREED_TARGET,
                    ABSENT,
                    Memory.WALK_TARGET,
                    REGISTERED,
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.IS_PANICKING,
                    ABSENT),
                110);
            this.partnerType = partnerType;
            this.speedModifier = speedModifier;
            this.closeEnoughDistance = closeEnoughDistance;
        }

        private static boolean panicking(EntityLivingBase e) {
            return e instanceof BrainMob && ((BrainMob) e).isPanicking();
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            return ((EntityAnimal) body).isInLove() && findValidBreedPartner(body) != null;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            EntityAnimal partner = findValidBreedPartner(body);
            Brain.of(body)
                .setMemory(Memory.BREED_TARGET, partner);
            Brain.of(partner)
                .setMemory(Memory.BREED_TARGET, (EntityAnimal) body);
            lockGazeAndWalkToEachOther(body, partner, this.speedModifier, this.closeEnoughDistance);
            int duration = 60 + body.getRNG()
                .nextInt(50);
            this.spawnChildAtTime = timestamp + duration;
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            if (!hasBreedTargetOfRightType(body)) {
                return false;
            }
            EntityAnimal partner = getBreedTarget(body);
            return partner.isEntityAlive() && ((EntityAnimal) body).canMateWith(partner)
                && entityIsVisible(Brain.of(body), partner)
                && timestamp <= this.spawnChildAtTime
                && !panicking(body)
                && !panicking(partner);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            EntityAnimal partner = getBreedTarget(body);
            lockGazeAndWalkToEachOther(body, partner, this.speedModifier, this.closeEnoughDistance);
            if (body.getDistanceSqToEntity(partner) < BREED_RANGE * BREED_RANGE && timestamp >= this.spawnChildAtTime) {
                ((BrainMob) body).spawnChildFromBreeding(partner);
                Brain.of(body)
                    .eraseMemory(Memory.BREED_TARGET);
                Brain.of(partner)
                    .eraseMemory(Memory.BREED_TARGET);
            }
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            brain.eraseMemory(Memory.BREED_TARGET);
            brain.eraseMemory(Memory.WALK_TARGET);
            brain.eraseMemory(Memory.LOOK_TARGET);
            this.spawnChildAtTime = 0L;
        }

        private EntityAnimal getBreedTarget(E body) {
            return (EntityAnimal) Brain.of(body)
                .getMemory(Memory.BREED_TARGET)
                .get();
        }

        private boolean hasBreedTargetOfRightType(E body) {
            Optional<net.minecraft.entity.EntityAgeable> t = Brain.of(body)
                .getMemory(Memory.BREED_TARGET);
            return t.isPresent() && this.partnerType.isInstance(t.get()) && t.get() instanceof BrainMob;
        }

        private EntityAnimal findValidBreedPartner(E body) {
            Optional<EntityLivingBase> p = Brain.of(body)
                .getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                .get()
                .findClosest(
                    e -> this.partnerType.isInstance(e) && e instanceof BrainMob
                        && ((EntityAnimal) body).canMateWith((EntityAnimal) e)
                        && !panicking(e));
            return (EntityAnimal) p.orElse(null);
        }
    }

    /** Follows a tempting player, then waits 100 ticks before it can be tempted again. */
    public static class FollowTemptation<E extends EntityCreature> extends Behavior<E> {

        public static final int TEMPTATION_COOLDOWN = 100;
        private final Function<EntityCreature, Float> speedModifier;
        private final Function<EntityCreature, Double> closeEnough;
        /** It walks to the player's eyes (the ghastling's), not its feet. */
        private final boolean lookInTheEyes;

        public FollowTemptation(float speedModifier) {
            this(speedModifier, 2.5D);
        }

        public FollowTemptation(float speedModifier, double closeEnough) {
            this(speedModifier, mob -> closeEnough);
        }

        /** closeEnoughDistance by the mob (a baby nautilus 2.5, a grown one 3.5). */
        public FollowTemptation(float speedModifier, Function<EntityCreature, Double> closeEnough) {
            this(speedModifier, closeEnough, false);
        }

        public FollowTemptation(float speedModifier, Function<EntityCreature, Double> closeEnough,
            boolean lookInTheEyes) {
            this(mob -> speedModifier, closeEnough, lookInTheEyes);
        }

        /** FollowTemptation(speedModifier): the speed by the mob (the axolotl's: in water or not). */
        public FollowTemptation(Function<EntityCreature, Float> speedModifier) {
            this(speedModifier, mob -> 2.5D, false);
        }

        public FollowTemptation(Function<EntityCreature, Float> speedModifier,
            Function<EntityCreature, Double> closeEnough, boolean lookInTheEyes) {
            super(
                mem(
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.WALK_TARGET,
                    REGISTERED,
                    Memory.TEMPTATION_COOLDOWN_TICKS,
                    ABSENT,
                    Memory.TEMPTING_PLAYER,
                    PRESENT,
                    Memory.BREED_TARGET,
                    ABSENT,
                    Memory.IS_PANICKING,
                    ABSENT));
            this.speedModifier = speedModifier;
            this.closeEnough = closeEnough;
            this.lookInTheEyes = lookInTheEyes;
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            return brain.hasMemoryValue(Memory.TEMPTING_PLAYER) && !brain.hasMemoryValue(Memory.BREED_TARGET)
                && !brain.hasMemoryValue(Memory.IS_PANICKING);
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            brain.setMemory(Memory.TEMPTATION_COOLDOWN_TICKS, TEMPTATION_COOLDOWN);
            brain.eraseMemory(Memory.WALK_TARGET);
            brain.eraseMemory(Memory.LOOK_TARGET);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            EntityPlayer player = brain.getMemory(Memory.TEMPTING_PLAYER)
                .get();
            brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(player, true));
            double close = this.closeEnough.apply(body);
            if (body.getDistanceSqToEntity(player) < close * close) {
                brain.eraseMemory(Memory.WALK_TARGET);
            } else {
                brain.setMemory(
                    Memory.WALK_TARGET,
                    new WalkTarget(
                        new PositionTracker.EntityTracker(player, this.lookInTheEyes, this.lookInTheEyes),
                        this.speedModifier.apply(body),
                        2));
            }
        }
    }

    /** Starts attacking the target found, if it can. */
    public static <E extends EntityCreature> OneShot<E> startAttacking(Predicate<E> canAttack,
        Function<E, Optional<EntityLivingBase>> targetFinder) {
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, ABSENT, Memory.CANT_REACH_WALK_TARGET_SINCE, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                if (!canAttack.test(body)) {
                    return false;
                }
                Optional<EntityLivingBase> target = targetFinder.apply(body);
                if (!target.isPresent() || !Goals.canAttack(target.get())) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                brain.setMemory(Memory.ATTACK_TARGET, target.get());
                brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                return true;
            });
    }

    /** Forgets the attack target when it's dead, gone, invalid or unreached for 200 ticks. */
    public static <E extends EntityCreature> OneShot<E> stopAttackingIfTargetInvalid() {
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, PRESENT, Memory.CANT_REACH_WALK_TARGET_SINCE, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                    .get();
                Optional<Long> cantReachSince = brain.getMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                boolean tired = cantReachSince.isPresent()
                    && body.worldObj.getTotalWorldTime() - cantReachSince.get() > 200L;
                if (!(Goals.canAttack(target) && !tired
                    && target.isEntityAlive()
                    && target.worldObj == body.worldObj)) {
                    brain.eraseMemory(Memory.ATTACK_TARGET);
                }
                return true;
            });
    }

    /** In water without a target, heads to the nearest dry spot with solid ground. */
    public static <E extends EntityCreature> OneShot<E> tryFindLand(int range, float speedModifier) {
        long[] nextOkStartTime = { 0L };
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, ABSENT, Memory.WALK_TARGET, ABSENT, Memory.LOOK_TARGET, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                int[] p = blockPos(body);
                if (!RandomPos.isWater(level, p[0], p[1], p[2])) {
                    return false;
                }
                if (timestamp < nextOkStartTime[0]) {
                    nextOkStartTime[0] = timestamp + 60L;
                    return true;
                }
                for (int[] d : ManhattanBox.offsets(range)) {
                    int x = p[0] + d[0];
                    int y = p[1] + d[1];
                    int z = p[2] + d[2];
                    if ((d[0] != 0 || d[2] != 0) && !hasFluid(level, x, y, z)
                        && noCollision(level, x, y, z)
                        && level.isSideSolid(x, y - 1, z, ForgeDirection.UP)) {
                        PositionTracker.BlockPosTracker t = new PositionTracker.BlockPosTracker(x, y, z);
                        Brain<?> brain = Brain.of(body);
                        brain.setMemory(Memory.LOOK_TARGET, t);
                        brain.setMemory(Memory.WALK_TARGET, new WalkTarget(t, speedModifier, 1));
                        break;
                    }
                }
                nextOkStartTime[0] = timestamp + 60L;
                return true;
            });
    }

    /** On land without a target, heads to a spot next to water. */
    public static <E extends EntityCreature> OneShot<E> tryFindLandNearWater(int range, float speedModifier) {
        long[] nextOkStartTime = { 0L };
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, ABSENT, Memory.WALK_TARGET, ABSENT, Memory.LOOK_TARGET, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                int[] p = blockPos(body);
                if (RandomPos.isWater(level, p[0], p[1], p[2])) {
                    return false;
                }
                if (timestamp < nextOkStartTime[0]) {
                    nextOkStartTime[0] = timestamp + 40L;
                    return true;
                }
                search: for (int[] d : ManhattanBox.offsets(range)) {
                    int x = p[0] + d[0];
                    int y = p[1] + d[1];
                    int z = p[2] + d[2];
                    if (d[0] == 0 && d[2] == 0 || !noCollision(level, x, y, z) || noCollision(level, x, y - 1, z)) {
                        continue;
                    }
                    for (int[] dir : HORIZONTAL) {
                        if (level.isAirBlock(x + dir[0], y, z + dir[1])
                            && RandomPos.isWater(level, x + dir[0], y - 1, z + dir[1])) {
                            PositionTracker.BlockPosTracker t = new PositionTracker.BlockPosTracker(x, y, z);
                            Brain<?> brain = Brain.of(body);
                            brain.setMemory(Memory.LOOK_TARGET, t);
                            brain.setMemory(Memory.WALK_TARGET, new WalkTarget(t, speedModifier, 0));
                            break search;
                        }
                    }
                }
                nextOkStartTime[0] = timestamp + 40L;
                return true;
            });
    }

    /** Lays its spawn block on water next to the land it stands on. */
    public static <E extends EntityCreature> OneShot<E> tryLaySpawnOnWaterNearLand(Block spawnBlock, String sound) {
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, ABSENT, Memory.WALK_TARGET, PRESENT, Memory.IS_PREGNANT, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                if (body.isInWater() || !body.onGround) {
                    return false;
                }
                int[] p = blockPos(body);
                int by = p[1] - 1;
                for (int[] dir : HORIZONTAL) {
                    int x = p[0] + dir[0];
                    int z = p[2] + dir[1];
                    double top = WalkNodeEvaluator.collisionTop(level, x, by, z);
                    boolean openTop = Double.isNaN(top) || top < by + 1;
                    if (openTop && RandomPos.isWater(level, x, by, z) && level.isAirBlock(x, by + 1, z)) {
                        level.setBlock(x, by + 1, z, spawnBlock, 0, 3);
                        com.futureold.block.Vibrations.emit(level, x + 0.5D, by + 1.5D, z + 0.5D, 13, body);
                        level.playSoundAtEntity(body, sound, 1.0F, 1.0F);
                        Brain.of(body)
                            .eraseMemory(Memory.IS_PREGNANT);
                        return true;
                    }
                }
                return true;
            });
    }

    // ------------------------------------------------------------------ strolling

    /** RandomStroll.stroll: to a random place on land within 10 (7 up and down); from water too if it may. */
    public static <E extends EntityCreature> OneShot<E> stroll(float speedModifier, boolean mayStrollFromWater) {
        return strollOrSwim(
            speedModifier,
            body -> RandomPos.landPos((AiMob) body, 10, 7),
            mayStrollFromWater ? b -> true : b -> !b.isInWater());
    }

    /** Strolls to a random spot in the air or water ahead of it. */
    public static <E extends EntityCreature> OneShot<E> strollFly(float speedModifier) {
        return strollOrSwim(speedModifier, body -> {
            double[] view = viewVector(body);
            return RandomPos.airAndWater((AiMob) body, 10, 7, -2, view[0], view[2], Math.PI / 2.0D);
        }, b -> true);
    }

    /** LivingEntity.getViewVector(0): by its last tick's head turn and pitch. */
    static double[] viewVector(EntityCreature body) {
        float x = body.prevRotationPitch * (float) (Math.PI / 180.0D);
        float y = -body.prevRotationYawHead * (float) (Math.PI / 180.0D);
        float yc = MathHelper.cos(y);
        float ys = MathHelper.sin(y);
        float xc = MathHelper.cos(x);
        float xs = MathHelper.sin(x);
        return new double[] { ys * xc, -xs, yc * xc };
    }

    /** RandomStroll.swim: in water, to a random place in water, as far as it finds (SWIM_XY_DISTANCE_TIERS). */
    public static <E extends EntityCreature> OneShot<E> swim(float speedModifier) {
        return strollOrSwim(speedModifier, Behaviors::getTargetSwimPos, EntityCreature::isInWater);
    }

    private static <E extends EntityCreature> OneShot<E> strollOrSwim(float speedModifier,
        Function<EntityCreature, Vec3> fetchTargetPos, Predicate<EntityCreature> canRun) {
        return OneShot.create(mem(Memory.WALK_TARGET, ABSENT), (OneShot.Trigger<E>) (level, body, timestamp) -> {
            if (!canRun.test(body)) {
                return false;
            }
            Vec3 pos = fetchTargetPos.apply(body);
            Brain.of(body)
                .setMemory(
                    Memory.WALK_TARGET,
                    Optional.ofNullable(pos == null ? null : new WalkTarget(pos, speedModifier, 0)));
            return true;
        });
    }

    private static final int[][] SWIM_XY_DISTANCE_TIERS = { { 1, 1 }, { 3, 3 }, { 5, 5 }, { 6, 5 }, { 7, 7 },
        { 10, 7 } };

    private static Vec3 getTargetSwimPos(EntityCreature body) {
        Vec3 fallback = null;
        Vec3 targetPos = null;
        for (int[] distance : SWIM_XY_DISTANCE_TIERS) {
            if (fallback == null) {
                targetPos = RandomPos.swimmablePos((AiMob) body, distance[0], distance[1]);
            } else {
                // position + (fallback - position).normalize() * (d0, d1, d0)
                double dx = fallback.xCoord - body.posX;
                double dy = fallback.yCoord - body.posY;
                double dz = fallback.zCoord - body.posZ;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 1.0E-4D) {
                    dx = dy = dz = 0.0D;
                } else {
                    dx /= len;
                    dy /= len;
                    dz /= len;
                }
                targetPos = Vec3.createVectorHelper(
                    body.posX + dx * distance[0],
                    body.posY + dy * distance[1],
                    body.posZ + dz * distance[0]);
            }
            boolean restrict = RandomPos.mobRestricted(body, distance[0]);
            if (targetPos == null) {
                return fallback;
            }
            int[] t = { MathHelper.floor_double(targetPos.xCoord), MathHelper.floor_double(targetPos.yCoord),
                MathHelper.floor_double(targetPos.zCoord) };
            if (!hasFluid(body.worldObj, t[0], t[1], t[2]) || RandomPos.isRestricted(restrict, body, t)) {
                return fallback;
            }
            fallback = targetPos;
        }
        return targetPos;
    }

    /** SetWalkTargetFromLookTarget: it walks to what it looks at. */
    public static <E extends EntityCreature> OneShot<E> setWalkTargetFromLookTarget(float speedModifier,
        int closeEnoughDistance) {
        return setWalkTargetFromLookTarget(mob -> true, mob -> speedModifier, closeEnoughDistance);
    }

    /** SetWalkTargetFromLookTarget.create(canSetWalkTargetPredicate, speedModifier, closeEnoughDistance). */
    public static <E extends EntityCreature> OneShot<E> setWalkTargetFromLookTarget(Predicate<E> canSetWalkTarget,
        Function<E, Float> speedModifier, int closeEnoughDistance) {
        return OneShot.create(
            mem(Memory.WALK_TARGET, ABSENT, Memory.LOOK_TARGET, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                if (!canSetWalkTarget.test(body)) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                brain.setMemory(
                    Memory.WALK_TARGET,
                    new WalkTarget(
                        brain.getMemory(Memory.LOOK_TARGET)
                            .get(),
                        speedModifier.apply(body),
                        closeEnoughDistance));
                return true;
            });
    }

    // ------------------------------------------------------------------ long jumps

    /** What a long jumper does that its behaviors set (Mob.setDiscardFriction, its pose, its jump boost). */
    public interface LongJumper {

        void setDiscardFriction(boolean discardFriction);

        /** Pose.LONG_JUMPING, or back to standing. */
        void setLongJumping(boolean longJumping);

        /** LivingEntity.getJumpBoostPower. */
        float getJumpBoostPower();

        /** getDimensions(Pose.LONG_JUMPING) of its standing ones (a goat's: 0.7 of them; the frog's the same). */
        default float longJumpScale() {
            return 1.0F;
        }
    }

    /** Keeps speed mid long jump; slows and waits after landing. */
    public static class LongJumpMidJump<E extends EntityCreature> extends Behavior<E> {

        private final int minCooldown;
        private final int maxCooldown;
        private final String landingSound;

        public LongJumpMidJump(int minCooldown, int maxCooldown, String landingSound) {
            super(mem(Memory.LOOK_TARGET, REGISTERED, Memory.LONG_JUMP_MID_JUMP, PRESENT), 100);
            this.minCooldown = minCooldown;
            this.maxCooldown = maxCooldown;
            this.landingSound = landingSound;
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return !body.onGround;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            ((LongJumper) body).setDiscardFriction(true);
            ((LongJumper) body).setLongJumping(true);
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            if (body.onGround) {
                body.motionX *= 0.1F;
                body.motionZ *= 0.1F;
                level.playSoundAtEntity(body, this.landingSound, 2.0F, 1.0F);
            }
            ((LongJumper) body).setDiscardFriction(false);
            ((LongJumper) body).setLongJumping(false);
            Brain<?> brain = Brain.of(body);
            brain.eraseMemory(Memory.LONG_JUMP_MID_JUMP);
            brain.setMemory(Memory.LONG_JUMP_COOLDOWN_TICKS, sample(level.rand, this.minCooldown, this.maxCooldown));
        }
    }

    /** Picks a reachable landing spot it can't walk to, aims, and long-jumps there. */
    public static class LongJumpToPreferredBlock<E extends EntityCreature> extends Behavior<E> {

        private static final int FIND_JUMP_TRIES = 20;
        private static final int PREPARE_JUMP_DURATION = 40;
        private static final int MIN_PATHFIND_DISTANCE_TO_VALID_JUMP = 8;
        private static final int[] ALLOWED_ANGLES = { 65, 70, 75, 80 };

        private final int minCooldown;
        private final int maxCooldown;
        private final int maxLongJumpHeight;
        private final int maxLongJumpWidth;
        private final float maxJumpVelocityMultiplier;
        private final Function<E, String> jumpSound;
        private final Predicate<int[]> preferredBlock;
        private final float preferredBlocksChance;
        private final BiPredicate<E, int[]> acceptableLandingSpot;
        /** (x, y, z, weight) of each place. */
        private List<int[]> jumpCandidates = new ArrayList<>();
        private final List<int[]> notPreferredJumpCandidates = new ArrayList<>();
        private boolean currentlyWantingPreferredOnes;
        private Vec3 initialPosition;
        private Vec3 chosenJump;
        private int findJumpTries;
        private long prepareJumpStart;

        public LongJumpToPreferredBlock(int minCooldown, int maxCooldown, int maxLongJumpHeight, int maxLongJumpWidth,
            float maxJumpVelocityMultiplier, String jumpSound, Predicate<int[]> preferredBlock,
            float preferredBlocksChance, BiPredicate<E, int[]> acceptableLandingSpot) {
            this(
                minCooldown,
                maxCooldown,
                maxLongJumpHeight,
                maxLongJumpWidth,
                maxJumpVelocityMultiplier,
                body -> jumpSound,
                preferredBlock,
                preferredBlocksChance,
                acceptableLandingSpot);
        }

        /** LongJumpToRandomPos (defaultAcceptableLandingSpot): no preferred blocks, the jump's sound by the mob. */
        public LongJumpToPreferredBlock(int minCooldown, int maxCooldown, int maxLongJumpHeight, int maxLongJumpWidth,
            float maxJumpVelocityMultiplier, Function<E, String> jumpSound) {
            this(
                minCooldown,
                maxCooldown,
                maxLongJumpHeight,
                maxLongJumpWidth,
                maxJumpVelocityMultiplier,
                jumpSound,
                null,
                0.0F,
                LongJumpToPreferredBlock::defaultAcceptableLandingSpot);
        }

        private LongJumpToPreferredBlock(int minCooldown, int maxCooldown, int maxLongJumpHeight,
            int maxLongJumpWidth, float maxJumpVelocityMultiplier, Function<E, String> jumpSound,
            Predicate<int[]> preferredBlock, float preferredBlocksChance, BiPredicate<E, int[]> acceptableLandingSpot) {
            super(
                mem(
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.LONG_JUMP_COOLDOWN_TICKS,
                    ABSENT,
                    Memory.LONG_JUMP_MID_JUMP,
                    ABSENT),
                200);
            this.minCooldown = minCooldown;
            this.maxCooldown = maxCooldown;
            this.maxLongJumpHeight = maxLongJumpHeight;
            this.maxLongJumpWidth = maxLongJumpWidth;
            this.maxJumpVelocityMultiplier = maxJumpVelocityMultiplier;
            this.jumpSound = jumpSound;
            this.preferredBlock = preferredBlock;
            this.preferredBlocksChance = preferredBlocksChance;
            this.acceptableLandingSpot = acceptableLandingSpot;
        }

        /** LongJumpToRandomPos.defaultAcceptableLandingSpot: a full opaque block under it, and no malus there. */
        public static boolean defaultAcceptableLandingSpot(EntityCreature body, int[] targetPos) {
            World level = body.worldObj;
            Block below = level.getBlock(targetPos[0], targetPos[1] - 1, targetPos[2]);
            return below.isOpaqueCube() && below.renderAsNormalBlock()
                && ai(body).getPathfindingMalus(
                    WalkNodeEvaluator.getPathTypeStatic(level, targetPos[0], targetPos[1], targetPos[2])) == 0.0F;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            int[] p = blockPos(body);
            boolean canStart = body.onGround && !body.isInWater()
                && !body.handleLavaMovement()
                && ModBlocks.get("honey_block") != level.getBlock(p[0], p[1], p[2]);
            if (!canStart) {
                Brain.of(body)
                    .setMemory(
                        Memory.LONG_JUMP_COOLDOWN_TICKS,
                        sample(level.rand, this.minCooldown, this.maxCooldown) / 2);
            }
            return canStart;
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            boolean isValid = this.initialPosition != null && this.initialPosition.xCoord == body.posX
                && this.initialPosition.yCoord == body.posY
                && this.initialPosition.zCoord == body.posZ
                && this.findJumpTries > 0
                && !body.isInWater()
                && (this.chosenJump != null || !this.jumpCandidates.isEmpty());
            Brain<?> brain = Brain.of(body);
            if (!isValid && !brain.hasMemoryValue(Memory.LONG_JUMP_MID_JUMP)) {
                brain.setMemory(
                    Memory.LONG_JUMP_COOLDOWN_TICKS,
                    sample(level.rand, this.minCooldown, this.maxCooldown) / 2);
                brain.eraseMemory(Memory.LOOK_TARGET);
            }
            return isValid;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            this.chosenJump = null;
            this.findJumpTries = FIND_JUMP_TRIES;
            this.initialPosition = Vec3.createVectorHelper(body.posX, body.posY, body.posZ);
            int[] p = blockPos(body);
            List<int[]> candidates = new ArrayList<>();
            // BlockPos.betweenClosed: x first, then y, then z
            for (int z = p[2] - this.maxLongJumpWidth; z <= p[2] + this.maxLongJumpWidth; z++) {
                for (int y = p[1] - this.maxLongJumpHeight; y <= p[1] + this.maxLongJumpHeight; y++) {
                    for (int x = p[0] - this.maxLongJumpWidth; x <= p[0] + this.maxLongJumpWidth; x++) {
                        if (x != p[0] || y != p[1] || z != p[2]) {
                            double dx = x - p[0];
                            double dy = y - p[1];
                            double dz = z - p[2];
                            candidates
                                .add(new int[] { x, y, z, MathHelper.ceiling_double_int(dx * dx + dy * dy + dz * dz) });
                        }
                    }
                }
            }
            this.jumpCandidates = candidates;
            if (this.preferredBlock == null) {
                return;
            }
            // LongJumpToPreferredBlock.start
            this.notPreferredJumpCandidates.clear();
            this.currentlyWantingPreferredOnes = body.getRNG()
                .nextFloat() < this.preferredBlocksChance;
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            if (this.chosenJump != null) {
                if (timestamp - this.prepareJumpStart >= PREPARE_JUMP_DURATION) {
                    body.rotationYaw = body.renderYawOffset;
                    ((LongJumper) body).setDiscardFriction(true);
                    double orgLength = this.chosenJump.lengthVector();
                    double lengthWithJumpBoost = orgLength + ((LongJumper) body).getJumpBoostPower();
                    double scale = lengthWithJumpBoost / orgLength;
                    body.motionX = this.chosenJump.xCoord * scale;
                    body.motionY = this.chosenJump.yCoord * scale;
                    body.motionZ = this.chosenJump.zCoord * scale;
                    body.isAirBorne = true;
                    Brain.of(body)
                        .setMemory(Memory.LONG_JUMP_MID_JUMP, Boolean.TRUE);
                    level.playSoundAtEntity(body, this.jumpSound.apply(body), 1.0F, 1.0F);
                }
            } else {
                this.findJumpTries--;
                pickCandidate(level, body, timestamp);
            }
        }

        private void pickCandidate(World level, E body, long timestamp) {
            while (!this.jumpCandidates.isEmpty()) {
                int[] position = getJumpCandidate(level);
                if (position != null && isAcceptableLandingPosition(body, position)) {
                    Vec3 targetPosition = Vec3
                        .createVectorHelper(position[0] + 0.5D, position[1] + 0.5D, position[2] + 0.5D);
                    Vec3 jumpVector = calculateOptimalJumpVector(body, targetPosition);
                    if (jumpVector != null) {
                        Brain.of(body)
                            .setMemory(
                                Memory.LOOK_TARGET,
                                new PositionTracker.BlockPosTracker(position[0], position[1], position[2]));
                        Path path = ai(body).navigation
                            .createPath(position[0], position[1], position[2], 0, MIN_PATHFIND_DISTANCE_TO_VALID_JUMP);
                        if (path == null || !path.canReach()) {
                            this.chosenJump = jumpVector;
                            this.prepareJumpStart = timestamp;
                            return;
                        }
                    }
                }
            }
        }

        /** LongJumpToRandomPos.getJumpCandidate: one taken by weight. */
        private int[] randomCandidate(World level) {
            int total = 0;
            for (int[] c : this.jumpCandidates) {
                total += c[3];
            }
            if (total <= 0) {
                return null;
            }
            int selection = level.rand.nextInt(total);
            for (int i = 0; i < this.jumpCandidates.size(); i++) {
                int[] c = this.jumpCandidates.get(i);
                selection -= c[3];
                if (selection < 0) {
                    this.jumpCandidates.remove(i);
                    return c;
                }
            }
            return null;
        }

        /** LongJumpToPreferredBlock.getJumpCandidate: one on a preferred block if it wants them, else the rest. */
        private int[] getJumpCandidate(World level) {
            if (!this.currentlyWantingPreferredOnes) {
                return randomCandidate(level);
            }
            while (!this.jumpCandidates.isEmpty()) {
                int[] c = randomCandidate(level);
                if (c != null) {
                    if (this.preferredBlock.test(new int[] { c[0], c[1] - 1, c[2] })) {
                        return c;
                    }
                    this.notPreferredJumpCandidates.add(c);
                }
            }
            return !this.notPreferredJumpCandidates.isEmpty() ? this.notPreferredJumpCandidates.remove(0) : null;
        }

        private boolean isAcceptableLandingPosition(E body, int[] targetPos) {
            int[] p = blockPos(body);
            return !(p[0] == targetPos[0] && p[2] == targetPos[2]) && this.acceptableLandingSpot.test(body, targetPos);
        }

        private Vec3 calculateOptimalJumpVector(E body, Vec3 targetPos) {
            List<Integer> allowedAngles = new ArrayList<>();
            for (int a : ALLOWED_ANGLES) {
                allowedAngles.add(a);
            }
            Collections.shuffle(allowedAngles);
            // Attributes.JUMP_STRENGTH: 0.42 (1.7.10 has no such attribute)
            float maxJumpVelocity = (float) (0.42D * this.maxJumpVelocityMultiplier);
            for (int angle : allowedAngles) {
                Vec3 v = jumpVectorForAngle(body, targetPos, maxJumpVelocity, angle, true);
                if (v != null) {
                    return v;
                }
            }
            return null;
        }
    }

    /** Launch velocity to land on the target at this angle, or null if too fast or blocked. */
    public static Vec3 jumpVectorForAngle(EntityCreature body, Vec3 targetPos, float maxJumpVelocity, int angle,
        boolean checkCollision) {
        double mx = body.posX;
        double my = body.boundingBox.minY;
        double mz = body.posZ;
        double px = targetPos.xCoord - mx;
        double pz = targetPos.zCoord - mz;
        double pl = Math.sqrt(px * px + pz * pz);
        if (pl < 1.0E-4D) {
            px = pz = 0.0D;
        } else {
            px = px / pl * 0.5D;
            pz = pz / pl * 0.5D;
        }
        double dx = targetPos.xCoord - px - mx;
        double dy = targetPos.yCoord - my;
        double dz = targetPos.zCoord - pz - mz;
        float angrad = angle * (float) Math.PI / 180.0F;
        double xzAng = Math.atan2(dz, dx);
        double r2 = dx * dx + dz * dz;
        double r = Math.sqrt(r2);
        double g = 0.08D;
        double sin2ang = Math.sin(2.0F * angrad);
        double cosangsqr = Math.pow(Math.cos(angrad), 2.0D);
        double sinangrad = Math.sin(angrad);
        double cosangrad = Math.cos(angrad);
        double sinxzAng = Math.sin(xzAng);
        double cosxzAng = Math.cos(xzAng);
        double v0sqr = r2 * g / (r * sin2ang - 2.0D * dy * cosangsqr);
        if (v0sqr < 0.0D) {
            return null;
        }
        double v0 = Math.sqrt(v0sqr);
        if (v0 > maxJumpVelocity) {
            return null;
        }
        double v0r = v0 * cosangrad;
        double v0y = v0 * sinangrad;
        if (checkCollision) {
            int samples = MathHelper.ceiling_double_int(r / v0r) * 2;
            double ri = 0.0D;
            double[] previous = null;
            for (int i = 0; i < samples - 1; i++) {
                ri += r / samples;
                double yi = sinangrad / cosangrad * ri
                    - Math.pow(ri, 2.0D) * g / (2.0D * v0sqr * Math.pow(cosangrad, 2.0D));
                double[] sample = { mx + ri * cosxzAng, my + yi, mz + ri * sinxzAng };
                if (previous != null && !isClearTransition(body, previous, sample)) {
                    return null;
                }
                previous = sample;
            }
        }
        return Vec3.createVectorHelper(v0r * cosxzAng * 0.95F, v0y * 0.95F, v0r * sinxzAng * 0.95F);
    }

    /** LongJumpUtil.isClearTransition: the mob's box fits all along between the points. */
    private static boolean isClearTransition(EntityCreature body, double[] p1, double[] p2) {
        double ddx = p2[0] - p1[0];
        double ddy = p2[1] - p1[1];
        double ddz = p2[2] - p1[2];
        double length = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
        float scale = body instanceof LongJumper ? ((LongJumper) body).longJumpScale() : 1.0F;
        double width = body.width * scale;
        double height = body.height * scale;
        double minDimension = Math.min(width, height);
        int checks = MathHelper.ceiling_double_int(length / minDimension);
        double nx = length < 1.0E-4D ? 0.0D : ddx / length;
        double ny = length < 1.0E-4D ? 0.0D : ddy / length;
        double nz = length < 1.0E-4D ? 0.0D : ddz / length;
        double[] next = p1.clone();
        for (int i = 0; i < checks; i++) {
            if (i == checks - 1) {
                next = p2;
            } else {
                double step = minDimension * 0.9F;
                next = new double[] { next[0] + nx * step, next[1] + ny * step, next[2] + nz * step };
            }
            double hw = width / 2.0D;
            AxisAlignedBB box = AxisAlignedBB
                .getBoundingBox(next[0] - hw, next[1], next[2] - hw, next[0] + hw, next[1] + height, next[2] + hw);
            if (!body.worldObj.getCollidingBoundingBoxes(body, box)
                .isEmpty()) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the goat's ram

    /** What a rammer does that RamTarget asks of it (26.3's Goat). */
    public interface Rammer {

        /** Goat.dropHorn: an adult with a horn loses one (as an item); whether it did. */
        boolean dropHorn();

        /** BlockTags.SNAPS_GOAT_HORN: a block there it breaks its horns on. */
        boolean snapsHorn(World world, int x, int y, int z);
    }

    /** Charges at the ram target; hits and knocks back what it meets, or snaps a horn on a hard block. */
    public static class RamTarget<E extends EntityCreature> extends Behavior<E> {

        private static final float RAM_SPEED_FORCE_FACTOR = 1.65F;

        private final Function<E, int[]> getTimeBetweenRams;
        private final Predicate<EntityLivingBase> ramTargeting;
        private final float speed;
        private final java.util.function.ToDoubleFunction<E> getKnockbackForce;
        private final Function<E, String> getImpactSound;
        private final Function<E, String> getHornBreakSound;
        private double ramDirectionX;
        private double ramDirectionZ;

        public RamTarget(Function<E, int[]> getTimeBetweenRams, Predicate<EntityLivingBase> ramTargeting, float speed,
            java.util.function.ToDoubleFunction<E> getKnockbackForce, Function<E, String> getImpactSound,
            Function<E, String> getHornBreakSound) {
            super(mem(Memory.RAM_COOLDOWN_TICKS, ABSENT, Memory.RAM_TARGET, PRESENT), 200);
            this.getTimeBetweenRams = getTimeBetweenRams;
            this.ramTargeting = ramTargeting;
            this.speed = speed;
            this.getKnockbackForce = getKnockbackForce;
            this.getImpactSound = getImpactSound;
            this.getHornBreakSound = getHornBreakSound;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            return Brain.of(body)
                .hasMemoryValue(Memory.RAM_TARGET);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return Brain.of(body)
                .hasMemoryValue(Memory.RAM_TARGET);
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            int[] curPos = blockPos(body);
            Brain<?> brain = Brain.of(body);
            Vec3 ramTargetPos = brain.getMemory(Memory.RAM_TARGET)
                .get();
            double dx = curPos[0] - ramTargetPos.xCoord;
            double dz = curPos[2] - ramTargetPos.zCoord;
            double length = Math.sqrt(dx * dx + dz * dz);
            // Vec3.normalize: none below 1.0E-5
            this.ramDirectionX = length < 1.0E-5D ? 0.0D : dx / length;
            this.ramDirectionZ = length < 1.0E-5D ? 0.0D : dz / length;
            brain.setMemory(Memory.WALK_TARGET, new WalkTarget(ramTargetPos, this.speed, 0));
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            List<EntityLivingBase> nearbyEntities = nearbyEntities(level, body);
            Brain<?> brain = Brain.of(body);
            if (!nearbyEntities.isEmpty()) {
                EntityLivingBase ramTarget = nearbyEntities.get(0);
                // damageSources().noAggroMobAttack(body) and mobAttack(body): 1.7.10's mob damage, the anger undone
                DamageSource damageSource = DamageSource.causeMobDamage(body);
                float damage = (float) body.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                    .getAttributeValue();
                if (NoAnger.hurt(ramTarget, damageSource, damage)) {
                    // EnchantmentHelper.doPostAttackEffects
                    EnchantmentHelper.func_151384_a(ramTarget, body);
                    EnchantmentHelper.func_151385_b(body, ramTarget);
                }
                int movementSpeedLevel = body.isPotionActive(Potion.moveSpeed)
                    ? body.getActivePotionEffect(Potion.moveSpeed)
                        .getAmplifier() + 1
                    : 0;
                int movementSlowdownLevel = body.isPotionActive(Potion.moveSlowdown)
                    ? body.getActivePotionEffect(Potion.moveSlowdown)
                        .getAmplifier() + 1
                    : 0;
                float speedBoostPower = 0.25F * (movementSpeedLevel - movementSlowdownLevel);
                float speedFactor = MathHelper
                    .clamp_float(ai(body).getSpeed() * RAM_SPEED_FORCE_FACTOR, 0.2F, 3.0F) + speedBoostPower;
                float blockedDamage = Shields.applyItemBlocking(ramTarget, damageSource, damage);
                float blockingFactor = blockedDamage > 0.0F ? 0.5F : 1.0F;
                Armor.knockback(
                    ramTarget,
                    blockingFactor * speedFactor * this.getKnockbackForce.applyAsDouble(body),
                    this.ramDirectionX,
                    this.ramDirectionZ);
                // LivingEntity.knockback's needsSync: a player's own client moves it
                ramTarget.velocityChanged = true;
                finishRam(level, body);
                level.playSoundAtEntity(body, this.getImpactSound.apply(body), 1.0F, 1.0F);
            } else if (hasRammedHornBreakingBlock(level, body)) {
                level.playSoundAtEntity(body, this.getImpactSound.apply(body), 1.0F, 1.0F);
                boolean dropped = ((Rammer) body).dropHorn();
                if (dropped) {
                    level.playSoundAtEntity(body, this.getHornBreakSound.apply(body), 1.0F, 1.0F);
                }
                finishRam(level, body);
            } else {
                Optional<WalkTarget> walkTarget = brain.getMemory(Memory.WALK_TARGET);
                Optional<Vec3> ramTarget = brain.getMemory(Memory.RAM_TARGET);
                boolean lostOrReachedTarget = !walkTarget.isPresent() || !ramTarget.isPresent()
                    || walkTarget.get()
                        .getTarget()
                        .currentPosition()
                        .squareDistanceTo(ramTarget.get()) < 0.25D * 0.25D;
                if (lostOrReachedTarget) {
                    finishRam(level, body);
                }
            }
        }

        /** level.getNearbyEntities(LivingEntity.class, ramTargeting, body, its box): those it touches it may ram. */
        @SuppressWarnings("unchecked")
        private List<EntityLivingBase> nearbyEntities(World level, E body) {
            List<EntityLivingBase> out = new ArrayList<>();
            for (EntityLivingBase e : (List<EntityLivingBase>) level
                .getEntitiesWithinAABB(EntityLivingBase.class, body.boundingBox)) {
                if (Goals.test(ai(body), e, true, 0.0D, true, true, this.ramTargeting)) {
                    out.add(e);
                }
            }
            return out;
        }

        /** The block a block ahead along its motion (sideways), or the one over it, snaps horns. */
        private boolean hasRammedHornBreakingBlock(World level, E body) {
            double mx = body.motionX;
            double mz = body.motionZ;
            double length = Math.sqrt(mx * mx + mz * mz);
            double nx = length < 1.0E-5D ? 0.0D : mx / length;
            double nz = length < 1.0E-5D ? 0.0D : mz / length;
            int x = MathHelper.floor_double(body.posX + nx);
            int y = MathHelper.floor_double(body.posY);
            int z = MathHelper.floor_double(body.posZ + nz);
            Rammer rammer = (Rammer) body;
            return rammer.snapsHorn(level, x, y, z) || rammer.snapsHorn(level, x, y + 1, z);
        }

        protected void finishRam(World level, E body) {
            level.setEntityState(body, (byte) 59);
            int[] time = this.getTimeBetweenRams.apply(body);
            Brain<?> brain = Brain.of(body);
            brain.setMemory(Memory.RAM_COOLDOWN_TICKS, sample(level.rand, time[0], time[1]));
            brain.eraseMemory(Memory.RAM_TARGET);
        }
    }

    /** Picks the nearest target and a spot in line with it, lowers its head, then sets the ram target. */
    public static class PrepareRamNearestTarget<E extends EntityCreature> extends Behavior<E> {

        private final java.util.function.ToIntFunction<E> getCooldownOnFail;
        private final int minRamDistance;
        private final int maxRamDistance;
        private final float walkSpeed;
        private final Predicate<EntityLivingBase> ramTargeting;
        private final int ramPrepareTime;
        private final Function<E, String> getPrepareRamSound;
        private long reachedRamPositionTimestamp = -1L;
        /** RamCandidate: where to ram from, where the target was and the target. */
        private int[] startPosition;
        private int[] targetPosition;
        private EntityLivingBase target;

        public PrepareRamNearestTarget(java.util.function.ToIntFunction<E> getCooldownOnFail, int minRamDistance,
            int maxRamDistance, float walkSpeed, Predicate<EntityLivingBase> ramTargeting, int ramPrepareTime,
            Function<E, String> getPrepareRamSound) {
            super(
                mem(
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.RAM_COOLDOWN_TICKS,
                    ABSENT,
                    Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                    PRESENT,
                    Memory.RAM_TARGET,
                    ABSENT),
                160);
            this.getCooldownOnFail = getCooldownOnFail;
            this.minRamDistance = minRamDistance;
            this.maxRamDistance = maxRamDistance;
            this.walkSpeed = walkSpeed;
            this.ramTargeting = ramTargeting;
            this.ramPrepareTime = ramPrepareTime;
            this.getPrepareRamSound = getPrepareRamSound;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            Brain.of(body)
                .getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                .flatMap(
                    livingEntities -> livingEntities
                        .findClosest(entity -> Goals.test(ai(body), entity, true, 0.0D, true, true, this.ramTargeting)))
                .ifPresent(livingEntity -> chooseRamPosition(body, livingEntity));
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            if (!brain.hasMemoryValue(Memory.RAM_TARGET)) {
                level.setEntityState(body, (byte) 59);
                brain.setMemory(Memory.RAM_COOLDOWN_TICKS, this.getCooldownOnFail.applyAsInt(body));
            }
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return this.target != null && this.target.isEntityAlive();
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            if (this.target == null) {
                return;
            }
            Brain<?> brain = Brain.of(body);
            brain.setMemory(
                Memory.WALK_TARGET,
                new WalkTarget(
                    new PositionTracker.BlockPosTracker(
                        this.startPosition[0],
                        this.startPosition[1],
                        this.startPosition[2]),
                    this.walkSpeed,
                    0));
            brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(this.target, true));
            int[] now = livingBlockPos(this.target);
            boolean didTargetMove = !java.util.Arrays.equals(now, this.targetPosition);
            if (didTargetMove) {
                level.setEntityState(body, (byte) 59);
                ai(body).navigation.stop();
                chooseRamPosition(body, this.target);
            } else {
                int[] startRamPos = blockPos(body);
                if (java.util.Arrays.equals(startRamPos, this.startPosition)) {
                    level.setEntityState(body, (byte) 58);
                    if (this.reachedRamPositionTimestamp < 0L) {
                        this.reachedRamPositionTimestamp = timestamp;
                    }
                    if (timestamp - this.reachedRamPositionTimestamp >= this.ramPrepareTime) {
                        brain.setMemory(Memory.RAM_TARGET, getEdgeOfBlock(startRamPos, this.targetPosition));
                        // getVoicePitch: (r - r) * 0.2 + 1, a baby's 1.5
                        float pitch = (body.getRNG()
                            .nextFloat()
                            - body.getRNG()
                                .nextFloat())
                            * 0.2F + (body.isChild() ? 1.5F : 1.0F);
                        level.playSoundAtEntity(body, this.getPrepareRamSound.apply(body), 1.0F, pitch);
                        this.target = null;
                    }
                }
            }
        }

        /** Vec3.atBottomCenterOf the target's block, half a block on towards it from the start each way. */
        private static Vec3 getEdgeOfBlock(int[] startRamPos, int[] targetPos) {
            double xOffset = 0.5D * Math.signum(targetPos[0] - startRamPos[0]);
            double zOffset = 0.5D * Math.signum(targetPos[2] - startRamPos[2]);
            return Vec3.createVectorHelper(targetPos[0] + 0.5D + xOffset, targetPos[1], targetPos[2] + 0.5D + zOffset);
        }

        private int[] calculateRammingStartPosition(E body, EntityLivingBase ramableTarget) {
            int[] targetPos = livingBlockPos(ramableTarget);
            if (!isWalkableBlock(body, targetPos[0], targetPos[1], targetPos[2])) {
                return null;
            }
            List<int[]> possibleRamPositions = new ArrayList<>();
            for (int[] direction : HORIZONTAL) {
                int x = targetPos[0];
                int z = targetPos[2];
                for (int distance = 0; distance < this.maxRamDistance; distance++) {
                    x += direction[0];
                    z += direction[1];
                    if (!isWalkableBlock(body, x, targetPos[1], z)) {
                        x -= direction[0];
                        z -= direction[1];
                        break;
                    }
                }
                if (Math.abs(x - targetPos[0]) + Math.abs(z - targetPos[2]) >= this.minRamDistance) {
                    possibleRamPositions.add(new int[] { x, targetPos[1], z });
                }
            }
            int[] own = blockPos(body);
            possibleRamPositions.sort(
                java.util.Comparator.comparingDouble(
                    p -> (double) (p[0] - own[0]) * (p[0] - own[0]) + (double) (p[1] - own[1]) * (p[1] - own[1])
                        + (double) (p[2] - own[2]) * (p[2] - own[2])));
            PathNavigation navigation = ai(body).navigation;
            for (int[] pos : possibleRamPositions) {
                Path path = navigation.createPath(pos[0], pos[1], pos[2], 0);
                if (path != null && path.canReach()) {
                    return pos;
                }
            }
            return null;
        }

        /** A place to stand without a malus there. */
        private static boolean isWalkableBlock(EntityCreature body, int x, int y, int z) {
            return ai(body).navigation.isStableDestination(x, y, z) && ai(body)
                .getPathfindingMalus(WalkNodeEvaluator.getPathTypeStatic(body.worldObj, x, y, z)) == 0.0F;
        }

        private void chooseRamPosition(E body, EntityLivingBase ramableTarget) {
            this.reachedRamPositionTimestamp = -1L;
            int[] start = calculateRammingStartPosition(body, ramableTarget);
            if (start != null) {
                this.startPosition = start;
                this.targetPosition = livingBlockPos(ramableTarget);
                this.target = ramableTarget;
            } else {
                this.target = null;
            }
        }

        /** Entity.blockPosition of any living one (a player's posY is its eyes' on the client only). */
        private static int[] livingBlockPos(EntityLivingBase e) {
            return new int[] { MathHelper.floor_double(e.posX), MathHelper.floor_double(e.boundingBox.minY),
                MathHelper.floor_double(e.posZ) };
        }
    }

    /** A block is one of these (references of the mod's data). */
    public static Predicate<int[]> blockIn(World world, List<String> refs) {
        return pos -> ModBlocks.isAnyBlock(refs, world, pos[0], pos[1], pos[2]);
    }

    // ------------------------------------------------------------------ fighting (the warden's)

    /** Hits a visible target within melee reach, then waits the cooldown. */
    public static <E extends EntityCreature> OneShot<E> meleeAttack(int cooldownBetweenAttacks) {
        return OneShot.create(
            mem(
                Memory.LOOK_TARGET,
                REGISTERED,
                Memory.ATTACK_TARGET,
                PRESENT,
                Memory.ATTACK_COOLING_DOWN,
                ABSENT,
                Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                    .get();
                if (body instanceof NonMeleeWeaponUser && ((NonMeleeWeaponUser) body).isHoldingUsableNonMeleeWeapon()) {
                    return false;
                }
                if (!Goals.isWithinMeleeAttackRange(body, target) || !brain.getMemory(
                    Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get()
                    .contains(target)) {
                    return false;
                }
                brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
                body.swingItem();
                ((MeleeMob) body).doHurtTarget(target);
                brain.setMemoryWithExpiry(Memory.ATTACK_COOLING_DOWN, Boolean.TRUE, cooldownBetweenAttacks);
                return true;
            });
    }

    /** A mob of its own Mob.doHurtTarget (MeleeAttack's hit). */
    public interface MeleeMob {

        boolean doHurtTarget(net.minecraft.entity.Entity target);
    }

    /** Walks toward the attack target unless it's already visible and in reach. */
    public static <E extends EntityCreature> OneShot<E> setWalkTargetFromAttackTargetIfTargetOutOfReach(
        float speedModifier) {
        return setWalkTargetFromAttackTargetIfTargetOutOfReach(mob -> speedModifier);
    }

    /** SetWalkTargetFromAttackTargetIfTargetOutOfReach.create(speedModifier): the speed by the mob. */
    public static <E extends EntityCreature> OneShot<E> setWalkTargetFromAttackTargetIfTargetOutOfReach(
        Function<E, Float> speedModifier) {
        return OneShot.create(
            mem(
                Memory.WALK_TARGET,
                REGISTERED,
                Memory.LOOK_TARGET,
                REGISTERED,
                Memory.ATTACK_TARGET,
                PRESENT,
                Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                    .get();
                if (entityIsVisible(brain, target) && isWithinAttackRange(body, target, 1)) {
                    brain.eraseMemory(Memory.WALK_TARGET);
                } else {
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
                    brain.setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(new PositionTracker.EntityTracker(target, false), speedModifier.apply(body), 0));
                }
                return true;
            });
    }

    /** StopAttackingIfTargetInvalid.create(stopAttackingWhen, onTargetErased, canGrowTiredOfTryingToReachTarget). */
    public static <E extends EntityCreature> OneShot<E> stopAttackingIfTargetInvalid(
        java.util.function.BiPredicate<E, EntityLivingBase> canAttack,
        java.util.function.BiPredicate<E, EntityLivingBase> stopAttackingWhen,
        java.util.function.BiConsumer<E, EntityLivingBase> onTargetErased, boolean canGrowTired) {
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, PRESENT, Memory.CANT_REACH_WALK_TARGET_SINCE, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                    .get();
                Optional<Long> cantReachSince = brain.getMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                boolean tired = canGrowTired && cantReachSince.isPresent()
                    && body.worldObj.getTotalWorldTime() - cantReachSince.get() > 200L;
                if (canAttack.test(body, target) && !tired
                    && target.isEntityAlive()
                    && target.worldObj == body.worldObj
                    && !stopAttackingWhen.test(body, target)) {
                    return true;
                }
                onTargetErased.accept(body, target);
                brain.eraseMemory(Memory.ATTACK_TARGET);
                return true;
            });
    }

    /** SetEntityLookTarget.create(predicate, maxDist): the nearest seen one within the distance, looked at. */
    public static <E extends EntityCreature> OneShot<E> setEntityLookTarget(Predicate<EntityLivingBase> predicate,
        float maxDist) {
        float maxDistSqr = maxDist * maxDist;
        return OneShot.create(
            mem(Memory.LOOK_TARGET, ABSENT, Memory.NEAREST_VISIBLE_LIVING_ENTITIES, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                Optional<EntityLivingBase> target = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get()
                    .findClosest(
                        predicate.and(
                            mob -> mob.getDistanceSqToEntity(body) <= maxDistSqr && body.riddenByEntity != mob));
                if (!target.isPresent()) {
                    return false;
                }
                brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target.get(), true));
                return true;
            });
    }

    /** GoToTargetLocation: not yet within the distance of the place, it walks to one of the 9 around it. */
    public static <E extends EntityCreature> OneShot<E> goToTargetLocation(Memory<int[]> location, int closeEnoughDist,
        float speedModifier) {
        return OneShot.create(
            mem(
                location,
                PRESENT,
                Memory.ATTACK_TARGET,
                ABSENT,
                Memory.WALK_TARGET,
                ABSENT,
                Memory.LOOK_TARGET,
                REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                int[] p = Brain.of(body)
                    .getMemory(location)
                    .get();
                int[] here = blockPos(body);
                double dx = p[0] - here[0];
                double dy = p[1] - here[1];
                double dz = p[2] - here[2];
                if (dx * dx + dy * dy + dz * dz >= closeEnoughDist * closeEnoughDist) {
                    Random random = level.rand;
                    setWalkAndLookTargetMemories(
                        body,
                        new PositionTracker.BlockPosTracker(
                            p[0] + random.nextInt(3) - 1,
                            p[1],
                            p[2] + random.nextInt(3) - 1),
                        speedModifier,
                        closeEnoughDist);
                }
                return true;
            });
    }

    /** DoNothing: runs a random time between both, doing nothing. */
    public static final class DoNothing<E extends EntityCreature> implements BehaviorControl<E> {

        private final int minDuration;
        private final int maxDuration;
        private Status status = Status.STOPPED;
        private long endTimestamp;

        public DoNothing(int minDuration, int maxDuration) {
            this.minDuration = minDuration;
            this.maxDuration = maxDuration;
        }

        @Override
        public Status getStatus() {
            return this.status;
        }

        @Override
        public java.util.Set<Memory<?>> getRequiredMemories() {
            return java.util.Collections.emptySet();
        }

        @Override
        public boolean tryStart(World level, E body, long timestamp) {
            this.status = Status.RUNNING;
            this.endTimestamp = timestamp + this.minDuration
                + level.rand.nextInt(this.maxDuration + 1 - this.minDuration);
            return true;
        }

        @Override
        public void tickOrStop(World level, E body, long timestamp) {
            if (timestamp > this.endTimestamp) {
                doStop(level, body, timestamp);
            }
        }

        @Override
        public void doStop(World level, E body, long timestamp) {
            this.status = Status.STOPPED;
        }
    }

    /** Swim: in water (or lava) it jumps by the chance a tick. */
    public static class Swim<E extends EntityCreature> extends Behavior<E> {

        private final float chance;

        public Swim(float chance) {
            super(java.util.Collections.<Memory<?>, Memory.Status>emptyMap());
            this.chance = chance;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            return body.isInWater() || body.handleLavaMovement();
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return checkExtraStartConditions(level, body);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            if (body.getRNG()
                .nextFloat() < this.chance) {
                ai(body).jump();
            }
        }
    }

    // ------------------------------------------------------------------ the hoglin's

    /** Stays passive for a while when the memory is present and forgets its attack target. */
    public static <E extends EntityCreature> OneShot<E> becomePassiveIfMemoryPresent(Memory<?> pacifyingMemory,
        int pacifyDuration) {
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, REGISTERED, Memory.PACIFIED, ABSENT, pacifyingMemory, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                brain.setMemoryWithExpiry(Memory.PACIFIED, Boolean.TRUE, pacifyDuration);
                brain.eraseMemory(Memory.ATTACK_TARGET);
                return true;
            });
    }

    /** SetWalkTargetAwayFrom.pos: away from a block (the bottom middle of it). */
    public static <E extends EntityCreature> OneShot<E> setWalkTargetAwayFromPos(Memory<int[]> memory,
        float speedModifier, int desiredDistance, boolean interruptCurrentWalk) {
        return setWalkTargetAwayFrom(
            memory,
            speedModifier,
            desiredDistance,
            interruptCurrentWalk,
            p -> Vec3.createVectorHelper(p[0] + 0.5D, p[1], p[2] + 0.5D));
    }

    /** SetWalkTargetAwayFrom.entity: away from an entity (its feet). */
    public static <E extends EntityCreature, T extends net.minecraft.entity.Entity> OneShot<E> setWalkTargetAwayFromEntity(
        Memory<T> memory, float speedModifier, int desiredDistance, boolean interruptCurrentWalk) {
        return setWalkTargetAwayFrom(
            memory,
            speedModifier,
            desiredDistance,
            interruptCurrentWalk,
            e -> Vec3.createVectorHelper(e.posX, e.boundingBox.minY, e.posZ));
    }

    /** Walks away from something that is too close. */
    private static <E extends EntityCreature, T> OneShot<E> setWalkTargetAwayFrom(Memory<T> walkAwayFromMemory,
        float speedModifier, int desiredDistance, boolean interruptCurrentWalk, Function<T, Vec3> toPosition) {
        return OneShot.create(
            mem(Memory.WALK_TARGET, REGISTERED, walkAwayFromMemory, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                Optional<WalkTarget> target = brain.getMemory(Memory.WALK_TARGET);
                if (target.isPresent() && !interruptCurrentWalk) {
                    return false;
                }
                double bx = body.posX, by = body.boundingBox.minY, bz = body.posZ;
                Vec3 avoidPosition = toPosition.apply(
                    brain.getMemory(walkAwayFromMemory)
                        .get());
                double ax = avoidPosition.xCoord - bx, ay = avoidPosition.yCoord - by, az = avoidPosition.zCoord - bz;
                if (!(ax * ax + ay * ay + az * az < (double) desiredDistance * desiredDistance)) {
                    return false;
                }
                if (target.isPresent() && target.get()
                    .getSpeedModifier() == speedModifier) {
                    Vec3 current = target.get()
                        .getTarget()
                        .currentPosition();
                    double cx = current.xCoord - bx, cy = current.yCoord - by, cz = current.zCoord - bz;
                    if (cx * ax + cy * ay + cz * az < 0.0D) {
                        return false;
                    }
                }
                for (int j = 0; j < 10; j++) {
                    Vec3 fleeToPos = RandomPos.landPosAway((AiMob) body, 16, 7, avoidPosition);
                    if (fleeToPos != null) {
                        brain.setMemory(Memory.WALK_TARGET, new WalkTarget(fleeToPos, speedModifier, 0));
                        break;
                    }
                }
                return true;
            });
    }

    /** A baby follows the nearest adult when it's too far. */
    public static <E extends EntityCreature> OneShot<E> babyFollowAdult(int minRange, int maxRange,
        float speedModifier) {
        return OneShot.create(
            mem(Memory.NEAREST_VISIBLE_ADULT, PRESENT, Memory.LOOK_TARGET, REGISTERED, Memory.WALK_TARGET, ABSENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                if (!body.isChild()) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                EntityLivingBase adult = brain.getMemory(Memory.NEAREST_VISIBLE_ADULT)
                    .get();
                double d = body.getDistanceSqToEntity(adult);
                if (d < (maxRange + 1.0D) * (maxRange + 1.0D) && !(d < (double) minRange * minRange)) {
                    brain.setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(
                            new PositionTracker.EntityTracker(adult, false, false),
                            speedModifier,
                            minRange - 1));
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(adult, true, false));
                    return true;
                }
                return false;
            });
    }

    /** Same as above, following an entity from its own memory. */
    public static <E extends EntityCreature> OneShot<E> babyFollowAdult(int minRange, int maxRange,
        Function<E, Float> speedModifier, Memory<? extends EntityLivingBase> nearestVisibleType, boolean targetEye) {
        return OneShot.create(
            mem(nearestVisibleType, PRESENT, Memory.LOOK_TARGET, REGISTERED, Memory.WALK_TARGET, ABSENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                if (!body.isChild()) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                EntityLivingBase adult = brain.getMemory(nearestVisibleType)
                    .get();
                double d = body.getDistanceSqToEntity(adult);
                if (d < (maxRange + 1.0D) * (maxRange + 1.0D) && !(d < (double) minRange * minRange)) {
                    brain.setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(
                            new PositionTracker.EntityTracker(adult, targetEye, targetEye),
                            speedModifier.apply(body),
                            minRange - 1));
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(adult, true, targetEye));
                    return true;
                }
                return false;
            });
    }

    /** EraseMemoryIf: the memory is forgotten when the test holds. */
    public static <E extends EntityCreature> OneShot<E> eraseMemoryIf(Predicate<E> predicate, Memory<?> memoryType) {
        return OneShot.create(mem(memoryType, PRESENT), (OneShot.Trigger<E>) (level, body, timestamp) -> {
            if (predicate.test(body)) {
                Brain.of(body)
                    .eraseMemory(memoryType);
                return true;
            }
            return false;
        });
    }

    /** BehaviorUtils.isOtherTargetMuchFurtherAwayThanCurrentAttackTarget. */
    public static boolean isOtherTargetMuchFurtherAwayThanCurrentAttackTarget(EntityCreature body,
        EntityLivingBase otherTarget, double howMuchFurtherAway) {
        Optional<EntityLivingBase> current = Brain.of(body)
            .getMemory(Memory.ATTACK_TARGET);
        if (!current.isPresent()) {
            return false;
        }
        double toCurrent = distSqrFeet(body, current.get());
        double toOther = distSqrFeet(body, otherTarget);
        return toOther > toCurrent + howMuchFurtherAway * howMuchFurtherAway;
    }

    /** BehaviorUtils.getNearestTarget: the nearer of the remembered one (if any) and the other. */
    public static EntityLivingBase getNearestTarget(EntityCreature body, Optional<EntityLivingBase> target1,
        EntityLivingBase target2) {
        if (!target1.isPresent()) {
            return target2;
        }
        return distSqrFeet(body, target1.get()) < distSqrFeet(body, target2) ? target1.get() : target2;
    }

    /** distanceToSqr of the other's position (its feet). */
    private static double distSqrFeet(EntityCreature body, EntityLivingBase other) {
        double dx = other.posX - body.posX;
        double dy = other.boundingBox.minY - body.boundingBox.minY;
        double dz = other.posZ - body.posZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** StopAttackingIfTargetInvalid.create(onTargetErased): the mob's canAttack, never stopped otherwise, tiring. */
    public static <E extends EntityCreature> OneShot<E> stopAttackingIfTargetInvalid(
        java.util.function.BiConsumer<E, EntityLivingBase> onTargetErased) {
        return stopAttackingIfTargetInvalid((b, t) -> Goals.canAttack(t), (b, t) -> false, onTargetErased, true);
    }

    /** Counts down play dead; at 0 returns to the default activity. */
    public static <E extends EntityCreature> OneShot<E> validatePlayDead() {
        return OneShot.create(
            mem(Memory.PLAY_DEAD_TICKS, PRESENT, Memory.HURT_BY_ENTITY, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                int ticks = brain.getMemory(Memory.PLAY_DEAD_TICKS)
                    .get();
                if (ticks <= 0) {
                    brain.eraseMemory(Memory.PLAY_DEAD_TICKS);
                    brain.eraseMemory(Memory.HURT_BY_ENTITY);
                    brain.useDefaultActivity();
                } else {
                    brain.setMemory(Memory.PLAY_DEAD_TICKS, ticks - 1);
                }
                return true;
            });
    }

    /** Out of water without a target, heads to nearby water. */
    public static <E extends EntityCreature> OneShot<E> tryFindLiquid(int range, float speedModifier) {
        long[] nextOkStartTime = { 0L };
        return OneShot.create(
            mem(Memory.ATTACK_TARGET, ABSENT, Memory.WALK_TARGET, ABSENT, Memory.LOOK_TARGET, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                int[] p = blockPos(body);
                if (RandomPos.isWater(level, p[0], p[1], p[2])) {
                    return false;
                }
                if (timestamp < nextOkStartTime[0]) {
                    nextOkStartTime[0] = timestamp + 20L + 2L;
                    return true;
                }
                int[] found = null;
                for (int[] d : ManhattanBox.offsets(range)) {
                    if (d[0] == 0 && d[2] == 0) {
                        continue;
                    }
                    int x = p[0] + d[0];
                    int y = p[1] + d[1];
                    int z = p[2] + d[2];
                    // a LiquidBlock of water (not a waterlogged block)
                    if (level.getBlock(x, y, z)
                        .getMaterial() != net.minecraft.block.material.Material.water) {
                        continue;
                    }
                    if (level.isAirBlock(x, y + 1, z)) {
                        found = new int[] { x, y, z };
                        break;
                    }
                    double cx = x + 0.5D - body.posX;
                    double cy = y + 0.5D - body.posY;
                    double cz = z + 0.5D - body.posZ;
                    if (found == null && !(cx * cx + cy * cy + cz * cz < 1.5D * 1.5D)) {
                        found = new int[] { x, y, z };
                    }
                }
                if (found != null) {
                    PositionTracker.BlockPosTracker t = new PositionTracker.BlockPosTracker(found[0], found[1], found[2]);
                    Brain<?> brain = Brain.of(body);
                    brain.setMemory(Memory.LOOK_TARGET, t);
                    brain.setMemory(Memory.WALK_TARGET, new WalkTarget(t, speedModifier, 0));
                }
                nextOkStartTime[0] = timestamp + 40L;
                return true;
            });
    }

    // ------------------------------------------------------------------ the piglins' (PiglinAi, PiglinBruteAi)

    /** A mob of its own Mob.canUseNonMeleeWeapon: whether it holds one in either hand (MeleeAttack skips it then). */
    public interface NonMeleeWeaponUser {

        boolean isHoldingUsableNonMeleeWeapon();

        /** The main hand's weapon is a crossbow it may use (BehaviorUtils.isWithinAttackRange's ProjectileWeaponItem). */
        boolean usesProjectileWeaponInMainHand();
    }

    /** In attack range: crossbow range if it has one, otherwise melee reach. */
    public static boolean isWithinAttackRange(EntityCreature body, EntityLivingBase target, int margin) {
        if (body instanceof NonMeleeWeaponUser && ((NonMeleeWeaponUser) body).usesProjectileWeaponInMainHand()) {
            double max = com.futureold.item.Crossbows.DEFAULT_RANGE - margin;
            return distSqrFeet(body, target) < max * max;
        }
        return Goals.isWithinMeleeAttackRange(body, target);
    }

    /** BehaviorUtils.canSee: among the living it sees. */
    public static boolean canSee(EntityCreature body, EntityLivingBase target) {
        return entityIsVisible(Brain.of(body), target);
    }

    /** Entity.closerThan: its feet nearer to the other's than the distance. */
    public static boolean closerThan(net.minecraft.entity.Entity a, net.minecraft.entity.Entity b, double distance) {
        double dx = a.posX - b.posX;
        double dy = a.boundingBox.minY - b.boundingBox.minY;
        double dz = a.posZ - b.posZ;
        return dx * dx + dy * dy + dz * dz < distance * distance;
    }

    /** LivingEntity.isDeadOrDying. */
    public static boolean isDeadOrDying(EntityLivingBase e) {
        return e.getHealth() <= 0.0F;
    }

    /** GameRules.FORGIVE_DEAD_PLAYERS (26.3's default on; 1.7.10 has no such rule unless one sets it). */
    public static boolean forgiveDeadPlayers(World level) {
        net.minecraft.world.GameRules rules = level.getGameRules();
        return !rules.hasRule("forgiveDeadPlayers") || rules.getGameRuleBooleanValue("forgiveDeadPlayers");
    }

    /** GameRules.UNIVERSAL_ANGER (26.3's default off). */
    public static boolean universalAnger(World level) {
        return level.getGameRules()
            .getGameRuleBooleanValue("universalAnger");
    }

    /** The living ones each brain's ANGRY_AT named last, and when a name was not found (searched again 20 ticks on). */
    private static final Map<EntityCreature, EntityLivingBase> UUID_CACHE = new java.util.WeakHashMap<>();
    private static final Map<EntityCreature, long[]> UUID_MISS = new java.util.WeakHashMap<>();

    /** Living entity named by the UUID memory; a miss is retried only every 20 ticks. */
    public static Optional<EntityLivingBase> livingFromUuidMemory(EntityCreature body, Memory<java.util.UUID> memory) {
        Optional<java.util.UUID> id = Brain.of(body)
            .getMemory(memory);
        if (!id.isPresent()) {
            UUID_CACHE.remove(body);
            return Optional.empty();
        }
        EntityLivingBase cached = UUID_CACHE.get(body);
        if (cached != null && !cached.isDead && cached.worldObj == body.worldObj && cached.getUniqueID()
            .equals(id.get())) {
            return Optional.of(cached);
        }
        UUID_CACHE.remove(body);
        long now = body.worldObj.getTotalWorldTime();
        long[] miss = UUID_MISS.get(body);
        int hash = id.get()
            .hashCode();
        if (miss != null && miss[0] == hash && now - miss[1] < 20L) {
            return Optional.empty();
        }
        for (Object o : body.worldObj.loadedEntityList) {
            if (o instanceof EntityLivingBase && !((EntityLivingBase) o).isDead && id.get()
                .equals(((EntityLivingBase) o).getUniqueID())) {
                UUID_CACHE.put(body, (EntityLivingBase) o);
                UUID_MISS.remove(body);
                return Optional.of((EntityLivingBase) o);
            }
        }
        UUID_MISS.put(body, new long[] { hash, now });
        return Optional.empty();
    }

    /** Throws an item from below the eyes toward a position. */
    public static void throwItem(EntityLivingBase thrower, net.minecraft.item.ItemStack item, Vec3 targetPos) {
        throwItem(thrower, item, targetPos, 0.3F, 0.3F, 0.3F, 0.3F);
    }

    /** Throws an item with a custom velocity and hand height. */
    public static void throwItem(EntityLivingBase thrower, net.minecraft.item.ItemStack item, Vec3 targetPos,
        float velocityX, float velocityY, float velocityZ, float handYDistanceFromEye) {
        if (item == null || item.stackSize <= 0) {
            return;
        }
        double yHandPos = thrower.boundingBox.minY + thrower.getEyeHeight() - handYDistanceFromEye;
        net.minecraft.entity.item.EntityItem itemEntity = new net.minecraft.entity.item.EntityItem(
            thrower.worldObj,
            thrower.posX,
            yHandPos,
            thrower.posZ,
            item);
        itemEntity.func_145799_b(thrower.getCommandSenderName());
        com.futureold.advancement.AdvancementEvents.setThrower(itemEntity, thrower);
        double dx = targetPos.xCoord - thrower.posX;
        double dy = targetPos.yCoord - thrower.boundingBox.minY;
        double dz = targetPos.zCoord - thrower.posZ;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-5D) {
            dx = dy = dz = 0.0D;
        } else {
            dx /= len;
            dy /= len;
            dz /= len;
        }
        itemEntity.motionX = dx * velocityX;
        itemEntity.motionY = dy * velocityY;
        itemEntity.motionZ = dz * velocityZ;
        itemEntity.delayBeforeCanPickup = 10;
        thrower.worldObj.spawnEntityInWorld(itemEntity);
    }

    /** Opens mob doors along its path and closes them behind it. */
    public static <E extends EntityCreature> OneShot<E> interactWithDoor() {
        Object[] lastCheckedNode = { null };
        int[] remainingCooldown = { 0 };
        return OneShot.create(
            mem(Memory.PATH, PRESENT, Memory.DOORS_TO_CLOSE, REGISTERED, Memory.NEAREST_LIVING_ENTITIES, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                com.futureold.entity.ai.Path path = brain.getMemory(Memory.PATH)
                    .get();
                if (path.notStarted() || path.isDone()) {
                    return false;
                }
                if (java.util.Objects.equals(lastCheckedNode[0], path.getNextNode())) {
                    remainingCooldown[0] = 20;
                } else if (--remainingCooldown[0] > 0) {
                    return false;
                }
                lastCheckedNode[0] = path.getNextNode();
                com.futureold.entity.ai.Node fromNode = path.getPreviousNode();
                com.futureold.entity.ai.Node toNode = path.getNextNode();
                Optional<java.util.Set<List<Integer>>> doors = brain.getMemory(Memory.DOORS_TO_CLOSE);
                if (Monsters.isMobDoor(level, fromNode.x, fromNode.y, fromNode.z)) {
                    if (!Monsters.isDoorOpen(level, fromNode.x, fromNode.y, fromNode.z)) {
                        Monsters.setDoorOpen(body, level, fromNode.x, fromNode.y, fromNode.z, true);
                    }
                    doors = rememberDoorToClose(brain, doors, level, fromNode.x, fromNode.y, fromNode.z);
                }
                if (Monsters.isMobDoor(level, toNode.x, toNode.y, toNode.z)
                    && !Monsters.isDoorOpen(level, toNode.x, toNode.y, toNode.z)) {
                    Monsters.setDoorOpen(body, level, toNode.x, toNode.y, toNode.z, true);
                    doors = rememberDoorToClose(brain, doors, level, toNode.x, toNode.y, toNode.z);
                }
                if (doors.isPresent()) {
                    closeDoorsThatIHaveOpenedOrPassedThrough(
                        level,
                        body,
                        fromNode,
                        toNode,
                        doors.get(),
                        brain.getMemory(Memory.NEAREST_LIVING_ENTITIES));
                }
                return true;
            });
    }

    private static Optional<java.util.Set<List<Integer>>> rememberDoorToClose(Brain<?> brain,
        Optional<java.util.Set<List<Integer>>> doors, World level, int x, int y, int z) {
        List<Integer> door = java.util.Arrays.asList(level.provider.dimensionId, x, y, z);
        if (doors.isPresent()) {
            doors.get()
                .add(door);
            return doors;
        }
        java.util.Set<List<Integer>> set = new java.util.HashSet<>();
        set.add(door);
        brain.setMemory(Memory.DOORS_TO_CLOSE, set);
        return Optional.of(set);
    }

    private static void closeDoorsThatIHaveOpenedOrPassedThrough(World level, EntityCreature body,
        com.futureold.entity.ai.Node movingFromNode, com.futureold.entity.ai.Node movingToNode,
        java.util.Set<List<Integer>> doors, Optional<List<EntityLivingBase>> nearestEntities) {
        java.util.Iterator<List<Integer>> it = doors.iterator();
        while (it.hasNext()) {
            List<Integer> d = it.next();
            int x = d.get(1), y = d.get(2), z = d.get(3);
            if (isNode(movingFromNode, x, y, z) || isNode(movingToNode, x, y, z)) {
                continue;
            }
            double cx = x + 0.5D - body.posX, cy = y + 0.5D - body.boundingBox.minY, cz = z + 0.5D - body.posZ;
            if (d.get(0) != level.provider.dimensionId || !(cx * cx + cy * cy + cz * cz < 9.0D)) {
                it.remove();
            } else if (!Monsters.isMobDoor(level, x, y, z) || !Monsters.isDoorOpen(level, x, y, z)) {
                it.remove();
            } else if (areOtherMobsComingThroughDoor(body, x, y, z, nearestEntities)) {
                it.remove();
            } else {
                Monsters.setDoorOpen(body, level, x, y, z, false);
                it.remove();
            }
        }
    }

    /** SleepInBed's InteractWithDoor.closeDoorsThatIHaveOpenedOrPassedThrough: the doors it opened, closed. */
    public static void closeDoorsOf(World level, EntityCreature body) {
        Brain<?> brain = Brain.of(body);
        Optional<java.util.Set<List<Integer>>> doors = brain.getMemory(Memory.DOORS_TO_CLOSE);
        if (doors.isPresent()) {
            closeDoorsThatIHaveOpenedOrPassedThrough(
                level,
                body,
                null,
                null,
                doors.get(),
                brain.hasMemoryValue(Memory.NEAREST_LIVING_ENTITIES) ? brain.getMemory(Memory.NEAREST_LIVING_ENTITIES)
                    : Optional.<List<EntityLivingBase>>empty());
        }
    }

    private static boolean isNode(com.futureold.entity.ai.Node n, int x, int y, int z) {
        return n != null && n.x == x && n.y == y && n.z == z;
    }

    private static boolean areOtherMobsComingThroughDoor(EntityCreature body, int x, int y, int z,
        Optional<List<EntityLivingBase>> nearestEntities) {
        if (!nearestEntities.isPresent()) {
            return false;
        }
        for (EntityLivingBase other : nearestEntities.get()) {
            if (other.getClass() != body.getClass() || !(other instanceof BrainMob)) {
                continue;
            }
            double cx = x + 0.5D - other.posX, cy = y + 0.5D - other.boundingBox.minY, cz = z + 0.5D - other.posZ;
            if (!(cx * cx + cy * cy + cz * cz < 4.0D)) {
                continue;
            }
            Optional<com.futureold.entity.ai.Path> path = Brain.of((EntityCreature) other)
                .getMemory(Memory.PATH);
            if (!path.isPresent() || path.get()
                .isDone()) {
                continue;
            }
            com.futureold.entity.ai.Node from = path.get()
                .getPreviousNode();
            if (from == null) {
                continue;
            }
            if (isNode(from, x, y, z) || isNode(
                path.get()
                    .getNextNode(),
                x,
                y,
                z)) {
                return true;
            }
        }
        return false;
    }

    /** CopyMemoryWithExpiry: when the test holds, the one memory copied into the other (absent) for a while. */
    public static <E extends EntityCreature, T> OneShot<E> copyMemoryWithExpiry(Predicate<E> copyIfTrue,
        Memory<? extends T> sourceMemory, Memory<T> targetMemory, int minDuration, int maxDuration) {
        return OneShot.create(mem(sourceMemory, PRESENT, targetMemory, ABSENT), (OneShot.Trigger<E>) (level, body, t) -> {
            if (!copyIfTrue.test(body)) {
                return false;
            }
            Brain<?> brain = Brain.of(body);
            T value = brain.getMemory(sourceMemory)
                .get();
            brain.setMemoryWithExpiry(targetMemory, value, sample(level.rand, minDuration, maxDuration));
            return true;
        });
    }

    /** Celebrates where its target died and forgets the target. */
    public static <E extends EntityCreature> OneShot<E> startCelebratingIfTargetDead(int celebrateDuration,
        java.util.function.BiPredicate<E, EntityLivingBase> dancePredicate) {
        return OneShot.create(
            mem(
                Memory.ATTACK_TARGET,
                PRESENT,
                Memory.ANGRY_AT,
                REGISTERED,
                Memory.CELEBRATE_LOCATION,
                ABSENT,
                Memory.DANCING,
                REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                    .get();
                if (!isDeadOrDying(target)) {
                    return false;
                }
                if (dancePredicate.test(body, target)) {
                    brain.setMemoryWithExpiry(Memory.DANCING, Boolean.TRUE, celebrateDuration);
                }
                brain.setMemoryWithExpiry(
                    Memory.CELEBRATE_LOCATION,
                    new int[] { MathHelper.floor_double(target.posX), MathHelper.floor_double(target.boundingBox.minY),
                        MathHelper.floor_double(target.posZ) },
                    celebrateDuration);
                if (!(target instanceof net.minecraft.entity.player.EntityPlayer) || forgiveDeadPlayers(level)) {
                    brain.eraseMemory(Memory.ATTACK_TARGET);
                    brain.eraseMemory(Memory.ANGRY_AT);
                }
                return true;
            });
    }

    /** StopBeingAngryIfTargetDead: the one it is angry at dead (a player only if forgiven), the anger is forgotten. */
    public static <E extends EntityCreature> OneShot<E> stopBeingAngryIfTargetDead() {
        return OneShot.create(mem(Memory.ANGRY_AT, PRESENT), (OneShot.Trigger<E>) (level, body, timestamp) -> {
            Optional<EntityLivingBase> angerTarget = livingFromUuidMemory(body, Memory.ANGRY_AT);
            if (angerTarget.isPresent() && isDeadOrDying(angerTarget.get())
                && (!(angerTarget.get() instanceof net.minecraft.entity.player.EntityPlayer)
                    || forgiveDeadPlayers(level))) {
                Brain.of(body)
                    .eraseMemory(Memory.ANGRY_AT);
            }
            return true;
        });
    }

    /** Walks to a wanted item it can see. */
    public static <E extends EntityCreature> OneShot<E> goToWantedItem(Predicate<E> predicate, float speedModifier,
        boolean interruptOngoingWalk, int maxDistToWalk) {
        return OneShot.create(
            mem(
                Memory.LOOK_TARGET,
                REGISTERED,
                Memory.WALK_TARGET,
                interruptOngoingWalk ? REGISTERED : ABSENT,
                Memory.NEAREST_VISIBLE_WANTED_ITEM,
                PRESENT,
                Memory.ITEM_PICKUP_COOLDOWN_TICKS,
                REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                net.minecraft.entity.item.EntityItem item = brain.getMemory(Memory.NEAREST_VISIBLE_WANTED_ITEM)
                    .get();
                if (!brain.hasMemoryValue(Memory.ITEM_PICKUP_COOLDOWN_TICKS) && predicate.test(body)
                    && closerThan(item, body, maxDistToWalk)
                    && (body instanceof Sensor.ItemWanter ? ((Sensor.ItemWanter) body).picksUpLoot()
                        : body.canPickUpLoot())) {
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(item, true));
                    brain.setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(new PositionTracker.EntityTracker(item, false), speedModifier, 0));
                    return true;
                }
                return false;
            });
    }

    /** Entity.getEyePosition: its feet and eye height. */
    static Vec3 eyePosition(EntityLivingBase e) {
        return Vec3.createVectorHelper(e.posX, e.boundingBox.minY + e.getEyeHeight(), e.posZ);
    }

    /** GoAndGiveItemsToTarget.ItemThrower. */
    public interface ItemThrower<E extends EntityCreature> {

        void throwItem(World level, E thrower, Vec3 targetPos);
    }

    /** Walks to the give target and throws items to it, then starts the cooldown. */
    public static class GoAndGiveItemsToTarget<E extends EntityCreature> extends Behavior<E> {

        private static final int CLOSE_ENOUGH_DISTANCE_TO_TARGET = 3;
        private final Function<EntityCreature, Optional<PositionTracker>> targetPositionGetter;
        private final float speedModifier;
        private final ItemThrower<E> itemThrower;
        private final Memory<Integer> cooldownMemory;
        private final int cooldownDuration;
        private final Predicate<E> hasItemPredicate;

        public GoAndGiveItemsToTarget(Function<EntityCreature, Optional<PositionTracker>> targetPositionGetter,
            float speedModifier, int timeoutDuration, ItemThrower<E> itemThrower, Memory<Integer> cooldownMemory,
            int cooldownDuration, Predicate<E> hasItemPredicate) {
            super(
                mem(
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.WALK_TARGET,
                    REGISTERED,
                    cooldownMemory,
                    REGISTERED),
                timeoutDuration);
            this.targetPositionGetter = targetPositionGetter;
            this.speedModifier = speedModifier;
            this.itemThrower = itemThrower;
            this.cooldownMemory = cooldownMemory;
            this.cooldownDuration = cooldownDuration;
            this.hasItemPredicate = hasItemPredicate;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            return canThrowItemToTarget(body);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return canThrowItemToTarget(body);
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            this.targetPositionGetter.apply(body)
                .ifPresent(
                    positionTracker -> setWalkAndLookTargetMemories(
                        body,
                        positionTracker,
                        this.speedModifier,
                        CLOSE_ENOUGH_DISTANCE_TO_TARGET));
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            Optional<PositionTracker> targetPosition = this.targetPositionGetter.apply(body);
            if (targetPosition.isPresent()) {
                PositionTracker depositTarget = targetPosition.get();
                Vec3 depositPosition = depositTarget.currentPosition();
                double distanceToTarget = depositPosition.distanceTo(eyePosition(body));
                if (distanceToTarget < CLOSE_ENOUGH_DISTANCE_TO_TARGET) {
                    this.itemThrower.throwItem(level, body, depositTarget.currentPosition());
                    Brain.of(body)
                        .setMemory(this.cooldownMemory, this.cooldownDuration);
                }
            }
        }

        private boolean canThrowItemToTarget(E body) {
            return this.hasItemPredicate.test(body) && this.targetPositionGetter.apply(body)
                .isPresent();
        }
    }

    /** Walks closer to its target when it's too far. */
    public static <E extends EntityCreature> OneShot<E> stayCloseToTarget(
        Function<EntityCreature, Optional<PositionTracker>> targetPositionGetter, Predicate<EntityCreature> shouldRun,
        int closeEnough, int tooFar, float speedModifier) {
        return OneShot.create(
            mem(Memory.LOOK_TARGET, REGISTERED, Memory.WALK_TARGET, REGISTERED),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Optional<PositionTracker> targetPosition = targetPositionGetter.apply(body);
                if (!targetPosition.isPresent() || !shouldRun.test(body)) {
                    return false;
                }
                PositionTracker target = targetPosition.get();
                Vec3 p = target.currentPosition();
                double dx = body.posX - p.xCoord;
                double dy = body.boundingBox.minY - p.yCoord;
                double dz = body.posZ - p.zCoord;
                if (dx * dx + dy * dy + dz * dz < (double) tooFar * tooFar) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                brain.setMemory(Memory.LOOK_TARGET, target);
                brain.setMemory(Memory.WALK_TARGET, new WalkTarget(target, speedModifier, closeEnough));
                return true;
            });
    }

    /** SetLookAndInteract: the nearest seen one of the kind within the range is its interaction target, looked at. */
    public static <E extends EntityCreature> OneShot<E> setLookAndInteract(Predicate<EntityLivingBase> type,
        int interactionRange) {
        int rangeSqr = interactionRange * interactionRange;
        return OneShot.create(
            mem(Memory.LOOK_TARGET, REGISTERED, Memory.INTERACTION_TARGET, ABSENT, Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                Optional<EntityLivingBase> closest = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get()
                    .findClosest(e -> e.getDistanceSqToEntity(body) <= rangeSqr && type.test(e));
                if (!closest.isPresent()) {
                    return false;
                }
                brain.setMemory(Memory.INTERACTION_TARGET, closest.get());
                brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(closest.get(), true));
                return true;
            });
    }

    /** Walks to the nearest matching visible entity and looks at it. */
    public static <E extends EntityCreature> OneShot<E> interactWith(Predicate<EntityLivingBase> type,
        int interactionRange, float speedModifier, int stopDistance) {
        int rangeSqr = interactionRange * interactionRange;
        return OneShot.create(
            mem(
                Memory.INTERACTION_TARGET,
                REGISTERED,
                Memory.LOOK_TARGET,
                REGISTERED,
                Memory.WALK_TARGET,
                ABSENT,
                Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                NearestVisibleLivingEntities entities = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get();
                if (!entities.findClosest(type)
                    .isPresent()) {
                    return false;
                }
                Optional<EntityLivingBase> closest = entities
                    .findClosest(mob -> mob.getDistanceSqToEntity(body) <= rangeSqr && type.test(mob));
                if (closest.isPresent()) {
                    EntityLivingBase mob = closest.get();
                    brain.setMemory(Memory.INTERACTION_TARGET, mob);
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(mob, true));
                    brain.setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(new PositionTracker.EntityTracker(mob, false), speedModifier, stopDistance));
                }
                return true;
            });
    }

    /** Backs away from a target that's too close. */
    public static <E extends EntityCreature> OneShot<E> backUpIfTooClose(int tooCloseDistance, float strafeSpeed) {
        return OneShot.create(
            mem(
                Memory.WALK_TARGET,
                ABSENT,
                Memory.LOOK_TARGET,
                REGISTERED,
                Memory.ATTACK_TARGET,
                PRESENT,
                Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                    .get();
                if (closerThan(target, body, tooCloseDistance) && brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get()
                    .contains(target)) {
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
                    ai(body).moveControl.strafe(-strafeSpeed, 0.0F);
                    body.rotationYaw = body.rotationYawHead;
                    return true;
                }
                return false;
            });
    }

    /** Mount: not riding, it walks to its ride target (to within 1), and within 1 of it gets on. */
    public static <E extends EntityCreature> OneShot<E> mount(float speedModifier) {
        return OneShot.create(
            mem(Memory.LOOK_TARGET, REGISTERED, Memory.WALK_TARGET, ABSENT, Memory.RIDE_TARGET, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                if (body.ridingEntity != null) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                net.minecraft.entity.Entity ridable = brain.getMemory(Memory.RIDE_TARGET)
                    .get();
                if (closerThan(ridable, body, 1.0D)) {
                    if (body instanceof Rider) {
                        ((Rider) body).startRiding(ridable);
                    } else {
                        body.mountEntity(ridable);
                    }
                } else {
                    brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(ridable, true));
                    brain.setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(new PositionTracker.EntityTracker(ridable, false), speedModifier, 1));
                }
                return true;
            });
    }

    /** A mob of its own Entity.startRiding (the piglin's goes up a stack of riders). */
    public interface Rider {

        void startRiding(net.minecraft.entity.Entity vehicle);
    }

    /** Dismounts or gives up mounting when the ride is gone, too far or unwanted. */
    public static <E extends EntityCreature> OneShot<E> dismountOrSkipMounting(int maxWalkDistToRideTarget,
        java.util.function.BiPredicate<E, net.minecraft.entity.Entity> dontRideIf) {
        return OneShot.create(mem(Memory.RIDE_TARGET, REGISTERED), (OneShot.Trigger<E>) (level, body, timestamp) -> {
            Brain<?> brain = Brain.of(body);
            net.minecraft.entity.Entity currentVehicle = body.ridingEntity;
            net.minecraft.entity.Entity targetVehicle = brain.getMemory(Memory.RIDE_TARGET)
                .orElse(null);
            if (currentVehicle == null && targetVehicle == null) {
                return false;
            }
            net.minecraft.entity.Entity vehicle = currentVehicle == null ? targetVehicle : currentVehicle;
            boolean valid = vehicle.isEntityAlive() && closerThan(vehicle, body, maxWalkDistToRideTarget)
                && vehicle.worldObj == body.worldObj;
            if (valid && !dontRideIf.test(body, vehicle)) {
                return false;
            }
            if (body.ridingEntity != null) {
                body.mountEntity(null);
            }
            brain.eraseMemory(Memory.RIDE_TARGET);
            return true;
        });
    }

    /** Runs the first behavior that fires, shuffled by weight. */
    @SafeVarargs
    public static <E extends EntityCreature> OneShot<E> triggerOneShuffled(Object... triggersAndWeights) {
        Random random = new Random();
        @SuppressWarnings("unchecked")
        OneShot<? super E>[] triggers = new OneShot[triggersAndWeights.length / 2];
        int[] weights = new int[triggers.length];
        for (int i = 0; i < triggers.length; i++) {
            @SuppressWarnings("unchecked")
            OneShot<? super E> t = (OneShot<? super E>) triggersAndWeights[i * 2];
            triggers[i] = t;
            weights[i] = (Integer) triggersAndWeights[i * 2 + 1];
        }
        return OneShot.create(Collections.emptyMap(), (OneShot.Trigger<E>) (level, body, timestamp) -> {
            double[] keys = new double[triggers.length];
            Integer[] order = new Integer[triggers.length];
            for (int i = 0; i < triggers.length; i++) {
                keys[i] = -Math.pow(random.nextFloat(), 1.0F / weights[i]);
                order[i] = i;
            }
            java.util.Arrays.sort(order, (a, b) -> Double.compare(keys[a], keys[b]));
            for (int i : order) {
                @SuppressWarnings("unchecked")
                OneShot<E> t = (OneShot<E>) triggers[i];
                if (t.checkAndTrigger(level, body, timestamp)) {
                    break;
                }
            }
            return true;
        });
    }

    /** Every 80 ticks walks back toward its remembered place when it's too far. */
    public static <E extends EntityCreature> OneShot<E> strollToPoi(Memory<int[]> memoryType, float speedModifier,
        int closeEnoughDist, int maxDistanceFromPoi) {
        long[] nextOkStartTime = { 0L };
        return OneShot.create(
            mem(Memory.WALK_TARGET, REGISTERED, memoryType, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                int[] pos = brain.getMemory(memoryType)
                    .get();
                if (level.provider.dimensionId != pos[0] || !closerToCenter(pos, body, maxDistanceFromPoi)) {
                    return false;
                }
                if (timestamp <= nextOkStartTime[0]) {
                    return true;
                }
                brain.setMemory(
                    Memory.WALK_TARGET,
                    new WalkTarget(new PositionTracker.BlockPosTracker(pos[1], pos[2], pos[3]), speedModifier,
                        closeEnoughDist));
                nextOkStartTime[0] = timestamp + 80L;
                return true;
            });
    }

    /** Every 180 ticks strolls to a random spot near its remembered place. */
    public static <E extends EntityCreature> OneShot<E> strollAroundPoi(Memory<int[]> memoryType, float speedModifier,
        int maxDistanceFromPoi) {
        long[] nextOkStartTime = { 0L };
        return OneShot.create(
            mem(Memory.WALK_TARGET, REGISTERED, memoryType, PRESENT),
            (OneShot.Trigger<E>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                int[] pos = brain.getMemory(memoryType)
                    .get();
                if (level.provider.dimensionId != pos[0] || !closerToCenter(pos, body, maxDistanceFromPoi)) {
                    return false;
                }
                if (timestamp <= nextOkStartTime[0]) {
                    return true;
                }
                Vec3 landPos = RandomPos.landPos((AiMob) body, 8, 6);
                brain.setMemory(
                    Memory.WALK_TARGET,
                    Optional.ofNullable(landPos == null ? null : new WalkTarget(landPos, speedModifier, 1)));
                nextOkStartTime[0] = timestamp + 180L;
                return true;
            });
    }

    /** BlockPos.closerToCenterThan of a {dimension, x, y, z} place: its middle nearer to the feet than the distance. */
    private static boolean closerToCenter(int[] pos, EntityCreature body, double distance) {
        double dx = pos[1] + 0.5D - body.posX, dy = pos[2] + 0.5D - body.boundingBox.minY, dz = pos[3] + 0.5D - body.posZ;
        return dx * dx + dy * dy + dz * dz < distance * distance;
    }

    /** RandomStroll.stroll(speedModifier, maxHorizontalDistance, maxVerticalDistance): to a random place on land. */
    public static <E extends EntityCreature> OneShot<E> stroll(float speedModifier, int maxHorizontalDistance,
        int maxVerticalDistance) {
        return strollOrSwim(
            speedModifier,
            body -> RandomPos.landPos((AiMob) body, maxHorizontalDistance, maxVerticalDistance),
            b -> true);
    }

    // ------------------------------------------------------------------ the crossbow (CrossbowAttack)

    /** CrossbowAttackMob: its charging flag, ranged attack and how sure its aim is. */
    public interface CrossbowMob {

        void setChargingCrossbow(boolean charging);

        /** RangedAttackMob.performRangedAttack. */
        void performRangedAttack(EntityLivingBase target, float power);

        boolean isHoldingCrossbow();

        /** LivingEntity's item use (startUsingItem/releaseUsingItem/stopUsingItem/getTicksUsingItem/getUseItem). */
        void startUsingCrossbow();

        boolean isUsingItem();

        int getTicksUsingItem();

        net.minecraft.item.ItemStack getUseItem();

        void releaseUsingItem();

        void stopUsingItem();
    }

    /** Charges a crossbow, waits, then shoots at a visible target in range. */
    public static class CrossbowAttack<E extends EntityCreature> extends Behavior<E> {

        private static final int UNCHARGED = 0, CHARGING = 1, CHARGED = 2, READY_TO_ATTACK = 3;
        private int attackDelay;
        private int crossbowState = UNCHARGED;

        public CrossbowAttack() {
            super(mem(Memory.LOOK_TARGET, REGISTERED, Memory.ATTACK_TARGET, PRESENT), 1200);
        }

        private static EntityLivingBase target(EntityCreature body) {
            return Brain.of(body)
                .getMemory(Memory.ATTACK_TARGET)
                .get();
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            EntityLivingBase attackTarget = target(body);
            return ((CrossbowMob) body).isHoldingCrossbow() && canSee(body, attackTarget)
                && isWithinAttackRange(body, attackTarget, 0);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return Brain.of(body)
                .hasMemoryValue(Memory.ATTACK_TARGET) && checkExtraStartConditions(level, body);
        }

        @Override
        protected void tick(World level, E body, long timestamp) {
            EntityLivingBase target = target(body);
            Brain.of(body)
                .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
            crossbowAttack(body, target);
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            CrossbowMob mob = (CrossbowMob) body;
            if (mob.isUsingItem()) {
                mob.stopUsingItem();
            }
            if (mob.isHoldingCrossbow()) {
                mob.setChargingCrossbow(false);
                net.minecraft.item.ItemStack use = mob.getUseItem();
                if (use != null) {
                    com.futureold.item.Crossbows.setCharged(use, new java.util.ArrayList<>());
                }
            }
        }

        private void crossbowAttack(E body, EntityLivingBase target) {
            CrossbowMob mob = (CrossbowMob) body;
            if (this.crossbowState == UNCHARGED) {
                mob.startUsingCrossbow();
                this.crossbowState = CHARGING;
                mob.setChargingCrossbow(true);
            } else if (this.crossbowState == CHARGING) {
                if (!mob.isUsingItem()) {
                    this.crossbowState = UNCHARGED;
                }
                int pullTime = mob.getTicksUsingItem();
                net.minecraft.item.ItemStack useItem = mob.getUseItem();
                if (useItem != null && pullTime >= com.futureold.item.Crossbows.chargeDuration(useItem)) {
                    mob.releaseUsingItem();
                    this.crossbowState = CHARGED;
                    this.attackDelay = 20 + body.getRNG()
                        .nextInt(20);
                    mob.setChargingCrossbow(false);
                }
            } else if (this.crossbowState == CHARGED) {
                this.attackDelay--;
                if (this.attackDelay == 0) {
                    this.crossbowState = READY_TO_ATTACK;
                }
            } else if (this.crossbowState == READY_TO_ATTACK) {
                mob.performRangedAttack(target, 1.0F);
                this.crossbowState = UNCHARGED;
            }
        }
    }

    // ------------------------------------------------------------------ the spear (SpearApproach, SpearAttack, SpearRetreat)

    private static final int SPEAR_APPROACH = 0, SPEAR_CHARGING = 1, SPEAR_RETREAT = 2;

    /** The spear in its main hand (DataComponents.KINETIC_WEAPON), or null. */
    private static net.minecraft.item.ItemStack spear(EntityCreature mob) {
        net.minecraft.item.ItemStack held = mob.getHeldItem();
        return held != null && held.getItem() instanceof com.futureold.item.ItemSpear ? held : null;
    }

    private static boolean spearAbleToAttack(EntityCreature mob) {
        return Brain.of(mob)
            .getMemory(Memory.ATTACK_TARGET)
            .isPresent() && spear(mob) != null;
    }

    /** Mob.chargeSpeedModifier of its root vehicle (a camel husk's 4, else 1). */
    private static float chargeSpeedModifier(EntityCreature mob) {
        net.minecraft.entity.Entity mount = mob;
        while (mount.ridingEntity != null) {
            mount = mount.ridingEntity;
        }
        return mount instanceof com.futureold.entity.EntityCamel
            ? ((com.futureold.entity.EntityCamel) mount).chargeSpeedModifier()
            : 1.0F;
    }

    private static boolean usingItem(EntityCreature mob) {
        return mob instanceof com.futureold.entity.ai.MonsterGoals.Monster
            && ((com.futureold.entity.ai.MonsterGoals.Monster) mob).isUsingItem();
    }

    /** SpearApproach: with a target and a spear, not using it, it walks up to the target until within the distance. */
    public static class SpearApproach<E extends EntityCreature> extends Behavior<E> {

        private final double speedModifierWhenRepositioning;
        private final float approachDistanceSq;

        public SpearApproach(double speedModifierWhenRepositioning, float approachDistance) {
            super(mem(Memory.SPEAR_STATUS, ABSENT));
            this.speedModifierWhenRepositioning = speedModifierWhenRepositioning;
            this.approachDistanceSq = approachDistance * approachDistance;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            return spearAbleToAttack(body) && !usingItem(body);
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).setAggressive(true);
            Brain.of(body)
                .setMemory(Memory.SPEAR_STATUS, SPEAR_APPROACH);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            if (!spearAbleToAttack(body)) {
                return false;
            }
            EntityLivingBase target = Brain.of(body)
                .getMemory(Memory.ATTACK_TARGET)
                .get();
            return body.getDistanceSq(target.posX, target.boundingBox.minY, target.posZ) > this.approachDistanceSq;
        }

        @Override
        protected void tick(World level, E mob, long timestamp) {
            EntityLivingBase target = Brain.of(mob)
                .getMemory(Memory.ATTACK_TARGET)
                .get();
            Brain.of(mob)
                .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
            ai(mob).navigation.moveTo(target, chargeSpeedModifier(mob) * this.speedModifierWhenRepositioning);
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            ai(body).navigation.stop();
            Brain.of(body)
                .setMemory(Memory.SPEAR_STATUS, SPEAR_CHARGING);
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }
    }

    /** Charges at the target with a raised spear, then runs off and back. */
    public static class SpearAttack<E extends EntityCreature> extends Behavior<E> {

        private final double speedModifierWhenCharging;
        private final double speedModifierWhenRepositioning;
        private final float targetInRangeRadiusSq;

        public SpearAttack(double speedModifierWhenCharging, double speedModifierWhenRepositioning,
            float targetInRangeRadius) {
            super(mem(Memory.SPEAR_STATUS, PRESENT));
            this.speedModifierWhenCharging = speedModifierWhenCharging;
            this.speedModifierWhenRepositioning = speedModifierWhenRepositioning;
            this.targetInRangeRadiusSq = targetInRangeRadius * targetInRangeRadius;
        }

        /** KineticWeapon.computeDamageUseDuration: its delay and damage time. */
        private static int useDuration(EntityCreature mob) {
            net.minecraft.item.ItemStack s = spear(mob);
            if (s == null) {
                return 0;
            }
            com.futureold.item.ItemSpear spear = (com.futureold.item.ItemSpear) s.getItem();
            return spear.delayTicks(s) + spear.damageTicks(s);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            return Brain.of(body)
                .getMemory(Memory.SPEAR_STATUS)
                .orElse(SPEAR_APPROACH) == SPEAR_CHARGING && spearAbleToAttack(body) && !usingItem(body);
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).setAggressive(true);
            Brain<?> brain = Brain.of(body);
            brain.setMemory(Memory.SPEAR_ENGAGE_TIME, useDuration(body));
            brain.eraseMemory(Memory.SPEAR_CHARGE_POSITION);
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).startUsingItem();
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            return Brain.of(body)
                .getMemory(Memory.SPEAR_ENGAGE_TIME)
                .orElse(0) > 0 && spearAbleToAttack(body);
        }

        @Override
        protected void tick(World level, E mob, long timestamp) {
            Brain<?> brain = Brain.of(mob);
            EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                .get();
            double targetDistSqr = mob.getDistanceSq(target.posX, target.boundingBox.minY, target.posZ);
            float speedModifier = chargeSpeedModifier(mob);
            int mountDistance = mob.ridingEntity != null ? 2 : 0;
            brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
            brain.setMemory(
                Memory.SPEAR_ENGAGE_TIME,
                brain.getMemory(Memory.SPEAR_ENGAGE_TIME)
                    .orElse(0) - 1);
            Vec3 awayPos = brain.getMemory(Memory.SPEAR_CHARGE_POSITION)
                .orElse(null);
            if (awayPos != null) {
                ai(mob).navigation.moveTo(
                    awayPos.xCoord,
                    awayPos.yCoord,
                    awayPos.zCoord,
                    speedModifier * this.speedModifierWhenRepositioning);
                if (ai(mob).navigation.isDone()) {
                    brain.eraseMemory(Memory.SPEAR_CHARGE_POSITION);
                }
            } else {
                ai(mob).navigation.moveTo(target, speedModifier * this.speedModifierWhenCharging);
                if (targetDistSqr < this.targetInRangeRadiusSq || ai(mob).navigation.isDone()) {
                    double distance = Math.sqrt(targetDistSqr);
                    Vec3 newAwayPos = RandomPos.landPosAway(
                        (AiMob) mob,
                        6 + mountDistance - distance,
                        7 + mountDistance - distance,
                        7,
                        Vec3.createVectorHelper(target.posX, target.boundingBox.minY, target.posZ));
                    brain.setMemory(Memory.SPEAR_CHARGE_POSITION, Optional.ofNullable(newAwayPos));
                }
            }
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            ai(body).navigation.stop();
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).stopUsingItem();
            Brain<?> brain = Brain.of(body);
            brain.eraseMemory(Memory.SPEAR_CHARGE_POSITION);
            brain.eraseMemory(Memory.SPEAR_ENGAGE_TIME);
            brain.setMemory(Memory.SPEAR_STATUS, SPEAR_RETREAT);
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }
    }

    /** Retreats 9-11 blocks from the target for up to 100 ticks, then the spear attack starts over. */
    public static class SpearRetreat<E extends EntityCreature> extends Behavior<E> {

        private final double speedModifierWhenRepositioning;

        public SpearRetreat(double speedModifierWhenRepositioning) {
            super(mem(Memory.SPEAR_STATUS, PRESENT), 100);
            this.speedModifierWhenRepositioning = speedModifierWhenRepositioning;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, E body) {
            if (!spearAbleToAttack(body) || usingItem(body)) {
                return false;
            }
            Brain<?> brain = Brain.of(body);
            if (brain.getMemory(Memory.SPEAR_STATUS)
                .orElse(SPEAR_APPROACH) != SPEAR_RETREAT) {
                return false;
            }
            EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                .get();
            double distance = Math.sqrt(body.getDistanceSq(target.posX, target.boundingBox.minY, target.posZ));
            int mountDistance = body.ridingEntity != null ? 2 : 0;
            Vec3 awayPos = RandomPos.landPosAway(
                (AiMob) body,
                Math.max(0.0D, 9 + mountDistance - distance),
                Math.max(1.0D, 11 + mountDistance - distance),
                7,
                Vec3.createVectorHelper(target.posX, target.boundingBox.minY, target.posZ));
            if (awayPos == null) {
                return false;
            }
            brain.setMemory(Memory.SPEAR_FLEEING_POSITION, awayPos);
            return true;
        }

        @Override
        protected void start(World level, E body, long timestamp) {
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).setAggressive(true);
            Brain.of(body)
                .setMemory(Memory.SPEAR_FLEEING_TIME, 0);
        }

        @Override
        protected boolean canStillUse(World level, E body, long timestamp) {
            Brain<?> brain = Brain.of(body);
            return brain.getMemory(Memory.SPEAR_FLEEING_TIME)
                .orElse(100) < 100
                && brain.getMemory(Memory.SPEAR_FLEEING_POSITION)
                    .isPresent()
                && !ai(body).navigation.isDone()
                && spearAbleToAttack(body);
        }

        @Override
        protected void tick(World level, E mob, long timestamp) {
            Brain<?> brain = Brain.of(mob);
            EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                .get();
            float speedModifier = chargeSpeedModifier(mob);
            brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
            brain.setMemory(
                Memory.SPEAR_FLEEING_TIME,
                brain.getMemory(Memory.SPEAR_FLEEING_TIME)
                    .orElse(0) + 1);
            Optional<Vec3> flee = brain.getMemory(Memory.SPEAR_FLEEING_POSITION);
            if (flee.isPresent()) {
                ai(mob).navigation.moveTo(
                    flee.get().xCoord,
                    flee.get().yCoord,
                    flee.get().zCoord,
                    speedModifier * this.speedModifierWhenRepositioning);
            }
        }

        @Override
        protected void stop(World level, E body, long timestamp) {
            ai(body).navigation.stop();
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).setAggressive(false);
            ((com.futureold.entity.ai.MonsterGoals.Monster) body).stopUsingItem();
            Brain<?> brain = Brain.of(body);
            brain.eraseMemory(Memory.SPEAR_FLEEING_TIME);
            brain.eraseMemory(Memory.SPEAR_FLEEING_POSITION);
            brain.eraseMemory(Memory.SPEAR_STATUS);
        }
    }
}
