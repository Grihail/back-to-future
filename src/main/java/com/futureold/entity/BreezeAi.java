package com.futureold.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.PathTypes;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.entity.ai.brain.WalkTarget;
import com.futureold.item.ItemWindCharge;

/** Breeze AI: activities, sensors and behaviors for shooting, long jumps and sliding. */
public final class BreezeAi {

    public static final float SPEED_MULTIPLIER_WHEN_SLIDING = 0.6F;
    public static final float JUMP_CIRCLE_INNER_RADIUS = 4.0F;
    public static final float JUMP_CIRCLE_MIDDLE_RADIUS = 8.0F;
    public static final float JUMP_CIRCLE_OUTER_RADIUS = 24.0F;
    private static final int TICKS_TO_REMEMBER_SEEN_TARGET = 100;
    /** BreezeUtil.MAX_LINE_OF_SIGHT_TEST_RANGE. */
    private static final double MAX_LINE_OF_SIGHT_TEST_RANGE = 50.0D;

    private BreezeAi() {}

    /** getActivities. */
    static void addActivities(EntityBreeze breeze, Brain<EntityBreeze> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Swim(0.8F),
            new Behaviors.LookAtTargetSink<EntityBreeze>(45, 90));
        brain.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            0,
            // StartAttacking: one the breeze may attack (Breeze.canAttack: players and iron golems)
            Behaviors.<EntityBreeze>startAttacking(
                b -> true,
                b -> b.getBrain()
                    .getMemory(Memory.NEAREST_ATTACKABLE)
                    .filter(b::canAttack)),
            1,
            Behaviors.<EntityBreeze>startAttacking(
                b -> true,
                b -> b.getHurtBy()
                    .filter(b::canAttack)),
            2,
            new SlideToTargetSink(20, 40),
            3,
            GateBehavior.<EntityBreeze>runOne(
                Collections.emptyMap(),
                new Behaviors.DoNothing<EntityBreeze>(20, 100),
                1,
                Behaviors.<EntityBreeze>stroll(SPEED_MULTIPLIER_WHEN_SLIDING, true),
                2));
        BiPredicate<World, EntityLivingBase> attackable = wasEntityAttackableLastNTicks(
            breeze,
            TICKS_TO_REMEMBER_SEEN_TARGET);
        brain.addActivity(
            Activity.FIGHT,
            Behaviors.mem(
                Memory.ATTACK_TARGET,
                Memory.Status.VALUE_PRESENT,
                Memory.WALK_TARGET,
                Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            Behaviors.<EntityBreeze>stopAttackingIfTargetInvalid(
                (b, target) -> b.canAttack(target),
                (b, target) -> !attackable.test(b.worldObj, target),
                (b, target) -> {},
                true),
            1,
            new Shoot(),
            2,
            new LongJump(),
            3,
            new ShootWhenStuck(),
            4,
            new Slide());
    }

    /** updateActivity: fight, else idle. */
    static void updateActivity(Brain<EntityBreeze> brain) {
        brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.IDLE));
    }

    // ------------------------------------------------------------------ targeting

    /** Whether the breeze may attack the target within 16 and sees it. */
    static boolean isEntityAttackable(EntityBreeze body, EntityLivingBase target) {
        boolean current = body.getBrain()
            .isMemoryValue(Memory.ATTACK_TARGET, target);
        return body.canAttack(target) && Goals.test(body.ai(), target, true, 16.0D, true, !current, null);
    }

    /** Sensor.wasEntityAttackableLastNTicks (rememberPositives): attackable now, or within the last n checks. */
    private static BiPredicate<World, EntityLivingBase> wasEntityAttackableLastNTicks(EntityBreeze body, int ticks) {
        int[] positivesLeft = { 0 };
        return (level, target) -> {
            if (isEntityAttackable(body, target)) {
                positivesLeft[0] = ticks;
                return true;
            }
            return --positivesLeft[0] >= 0;
        };
    }

    /** Sensor for nearby living entities and the nearest the breeze may attack. */
    static final class AttackEntitySensor extends Sensor.NearestLivingEntities<EntityBreeze> {

        @Override
        public Set<Memory<?>> requires() {
            Set<Memory<?>> s = new HashSet<>(super.requires());
            s.add(Memory.NEAREST_ATTACKABLE);
            return s;
        }

        @Override
        protected void doTick(World level, EntityBreeze breeze) {
            super.doTick(level, breeze);
            Brain<EntityBreeze> brain = breeze.getBrain();
            List<EntityLivingBase> living = brain.getMemory(Memory.NEAREST_LIVING_ENTITIES)
                .orElse(Collections.<EntityLivingBase>emptyList());
            for (EntityLivingBase e : living) {
                if (e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isCreativeMode) {
                    continue;
                }
                if (isEntityAttackable(breeze, e)) {
                    brain.setMemory(Memory.NEAREST_ATTACKABLE, e);
                    return;
                }
            }
            brain.eraseMemory(Memory.NEAREST_ATTACKABLE);
        }
    }

    // ------------------------------------------------------------------ BreezeUtil

    /** BreezeUtil.randomPointBehindTarget: 4 to 8 behind where the enemy's head looks, spread 45 degrees. */
    static Vec3 randomPointBehindTarget(EntityLivingBase enemy, java.util.Random random) {
        float viewAngle = enemy.rotationYawHead + 180.0F + (float) random.nextGaussian() * 90.0F / 2.0F;
        float r = 4.0F + random.nextFloat() * (8.0F - 4.0F);
        // Vec3.directionFromRotation(0, viewAngle)
        float rad = viewAngle * (float) (Math.PI / 180.0D);
        double dx = -MathHelper.sin(rad) * r;
        double dz = MathHelper.cos(rad) * r;
        return Vec3.createVectorHelper(enemy.posX + dx, enemy.posY, enemy.posZ + dz);
    }

    /** BreezeUtil.hasLineOfSight: within 50 (or the follow range), no block's collision box between its feet and it. */
    static boolean hasLineOfSight(EntityBreeze breeze, Vec3 target) {
        double dx = target.xCoord - breeze.posX, dy = target.yCoord - breeze.posY, dz = target.zCoord - breeze.posZ;
        double range = Math.max(MAX_LINE_OF_SIGHT_TEST_RANGE, breeze.ai().followRange());
        if (Math.sqrt(dx * dx + dy * dy + dz * dz) > range) {
            return false;
        }
        return breeze.worldObj.func_147447_a(
            Vec3.createVectorHelper(breeze.posX, breeze.posY, breeze.posZ),
            Vec3.createVectorHelper(target.xCoord, target.yCoord, target.zCoord),
            false,
            true,
            false) == null;
    }

    private static Vec3 atCenterOf(int[] p) {
        return Vec3.createVectorHelper(p[0] + 0.5D, p[1] + 0.5D, p[2] + 0.5D);
    }

    // ------------------------------------------------------------------ the behaviors

    /** Swim(0.8): it jumps by the chance in water deeper than its eyes (getFluidJumpThreshold) or in lava. */
    private static final class Swim extends Behaviors.Swim<EntityBreeze> {

        Swim(float chance) {
            super(chance);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityBreeze body) {
            return Goals.waterHeight(body) > body.getEyeHeight() || body.handleLavaMovement();
        }
    }

    /** BreezeAi.SlideToTargetSink: MoveToTargetSink, sliding (its sound) on the way; a fighting one shoots after. */
    private static final class SlideToTargetSink extends Behaviors.MoveToTargetSink<EntityBreeze> {

        SlideToTargetSink(int minTimeout, int maxTimeout) {
            super(minTimeout, maxTimeout);
        }

        @Override
        protected void start(World level, EntityBreeze body, long timestamp) {
            super.start(level, body, timestamp);
            body.playSound(EntityBreeze.sound("slide"), 1.0F, 1.0F);
            body.setPose(EntityBreeze.SLIDING);
        }

        @Override
        protected void stop(World level, EntityBreeze body, long timestamp) {
            super.stop(level, body, timestamp);
            body.setPose(EntityBreeze.STANDING);
            if (body.getBrain()
                .hasMemoryValue(Memory.ATTACK_TARGET)) {
                body.getBrain()
                    .setMemoryWithExpiry(Memory.BREEZE_SHOOT, Boolean.TRUE, 60L);
            }
        }
    }

    /** Inhales, shoots a wind charge at a target within 16, then waits before the next. */
    private static final class Shoot extends Behavior<EntityBreeze> {

        private static final int SHOOT_INITIAL_DELAY_TICKS = 15;
        private static final int SHOOT_RECOVER_DELAY_TICKS = 4;
        private static final int SHOOT_COOLDOWN_TICKS = 10;

        Shoot() {
            super(
                Behaviors.mem(
                    Memory.ATTACK_TARGET,
                    Memory.Status.VALUE_PRESENT,
                    Memory.BREEZE_SHOOT_COOLDOWN,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_SHOOT_CHARGING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_SHOOT_RECOVERING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_SHOOT,
                    Memory.Status.VALUE_PRESENT,
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_JUMP_TARGET,
                    Memory.Status.VALUE_ABSENT),
                SHOOT_INITIAL_DELAY_TICKS + 1 + SHOOT_RECOVER_DELAY_TICKS);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityBreeze breeze) {
            if (breeze.getPose() != EntityBreeze.STANDING) {
                return false;
            }
            Optional<EntityLivingBase> target = breeze.getBrain()
                .getMemory(Memory.ATTACK_TARGET);
            if (!target.isPresent()) {
                return false;
            }
            boolean withinRange = breeze.getDistanceSq(target.get().posX, target.get().posY, target.get().posZ)
                < 256.0D;
            if (!withinRange) {
                breeze.getBrain()
                    .eraseMemory(Memory.BREEZE_SHOOT);
            }
            return withinRange;
        }

        @Override
        protected boolean canStillUse(World level, EntityBreeze body, long timestamp) {
            return body.getBrain()
                .hasMemoryValue(Memory.ATTACK_TARGET)
                && body.getBrain()
                    .hasMemoryValue(Memory.BREEZE_SHOOT);
        }

        @Override
        protected void start(World level, EntityBreeze breeze, long timestamp) {
            if (breeze.getBrain()
                .hasMemoryValue(Memory.ATTACK_TARGET)) {
                breeze.setPose(EntityBreeze.SHOOTING);
            }
            breeze.getBrain()
                .setMemoryWithExpiry(Memory.BREEZE_SHOOT_CHARGING, Boolean.TRUE, SHOOT_INITIAL_DELAY_TICKS);
            breeze.playSound(EntityBreeze.sound("inhale"), 1.0F, 1.0F);
        }

        @Override
        protected void stop(World level, EntityBreeze breeze, long timestamp) {
            if (breeze.getPose() == EntityBreeze.SHOOTING) {
                breeze.setPose(EntityBreeze.STANDING);
            }
            breeze.getBrain()
                .setMemoryWithExpiry(Memory.BREEZE_SHOOT_COOLDOWN, Boolean.TRUE, SHOOT_COOLDOWN_TICKS);
            breeze.getBrain()
                .eraseMemory(Memory.BREEZE_SHOOT);
        }

        @Override
        protected void tick(World level, EntityBreeze breeze, long timestamp) {
            Brain<EntityBreeze> brain = breeze.getBrain();
            EntityLivingBase target = brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
            if (target == null) {
                return;
            }
            breeze.lookAt(target.posX, target.posY, target.posZ);
            if (!brain.getMemory(Memory.BREEZE_SHOOT_CHARGING)
                .isPresent()
                && !brain.getMemory(Memory.BREEZE_SHOOT_RECOVERING)
                    .isPresent()) {
                brain.setMemoryWithExpiry(Memory.BREEZE_SHOOT_RECOVERING, Boolean.TRUE, SHOOT_RECOVER_DELAY_TICKS);
                double xd = target.posX - breeze.posX;
                // getY(0.8 riding, else 0.3): of its height from its feet
                double yd = target.boundingBox.minY + target.height * (target.ridingEntity != null ? 0.8D : 0.3D)
                    - breeze.getFiringYPosition();
                double zd = target.posZ - breeze.posZ;
                EntityBreezeWindCharge charge = new EntityBreezeWindCharge(breeze);
                ItemWindCharge.shoot(
                    charge,
                    xd,
                    yd,
                    zd,
                    0.7F,
                    5 - level.difficultySetting.getDifficultyId() * 4);
                level.spawnEntityInWorld(charge);
                breeze.playSound(EntityBreeze.sound("shoot"), 1.5F, 1.0F);
            }
        }
    }

    /** Inhales, then jumps without friction to a surface 4 to 8 behind the target. */
    private static final class LongJump extends Behavior<EntityBreeze> {

        private static final int REQUIRED_AIR_BLOCKS_ABOVE = 4;
        private static final int JUMP_COOLDOWN_TICKS = 10;
        private static final int JUMP_COOLDOWN_WHEN_HURT_TICKS = 2;
        private static final int INHALING_DURATION_TICKS = 10;
        private static final float MAX_JUMP_VELOCITY_MULTIPLIER = 0.058333334F;
        private static final int[] ALLOWED_ANGLES = { 40, 55, 60, 75, 80 };

        LongJump() {
            super(
                Behaviors.mem(
                    Memory.ATTACK_TARGET,
                    Memory.Status.VALUE_PRESENT,
                    Memory.BREEZE_JUMP_COOLDOWN,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_JUMP_INHALING,
                    Memory.Status.REGISTERED,
                    Memory.BREEZE_JUMP_TARGET,
                    Memory.Status.REGISTERED,
                    Memory.BREEZE_SHOOT,
                    Memory.Status.VALUE_ABSENT,
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_LEAVING_WATER,
                    Memory.Status.REGISTERED),
                200);
        }

        private static boolean canRun(World level, EntityBreeze breeze) {
            if (!breeze.isOnGround() && !breeze.isInWater()) {
                return false;
            }
            if (Goals.waterHeight(breeze) > breeze.getEyeHeight() || breeze.handleLavaMovement()) {
                return false;
            }
            Brain<EntityBreeze> brain = breeze.getBrain();
            if (brain.checkMemory(Memory.BREEZE_JUMP_TARGET, Memory.Status.VALUE_PRESENT)) {
                return true;
            }
            EntityLivingBase attackTarget = brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
            if (attackTarget == null) {
                return false;
            }
            double followRange = breeze.ai()
                .followRange();
            if (attackTarget.getDistanceSqToEntity(breeze) >= followRange * followRange) {
                brain.eraseMemory(Memory.ATTACK_TARGET);
                return false;
            }
            if (attackTarget.getDistanceToEntity(breeze) - 4.0F <= 0.0F) {
                return false;
            }
            if (!canJumpFromCurrentPosition(level, breeze)) {
                return false;
            }
            int[] targetPos = snapToSurface(breeze, randomPointBehindTarget(attackTarget, breeze.getRNG()));
            if (targetPos == null) {
                return false;
            }
            // EntityType.isBlockDangerous: fire, lava, magma, a lit campfire and what hurts (unless fire-proof)
            if (isBlockDangerous(level, breeze, targetPos[0], targetPos[1] - 1, targetPos[2])) {
                return false;
            }
            if (!hasLineOfSight(breeze, atCenterOf(targetPos))
                && !hasLineOfSight(breeze, atCenterOf(new int[] { targetPos[0], targetPos[1] + 4, targetPos[2] }))) {
                return false;
            }
            brain.setMemory(Memory.BREEZE_JUMP_TARGET, targetPos);
            return true;
        }

        /** Whether the block is dangerous to stand on (burning, wither rose, berry bush, cactus, powder snow). */
        private static boolean isBlockDangerous(World level, EntityBreeze breeze, int x, int y, int z) {
            net.minecraft.block.Block b = level.getBlock(x, y, z);
            String id = ModBlocks.idAt(level, x, y, z);
            if (!breeze.isImmuneToFire() && PathTypes.isBurning(level, x, y, z, b, id)) {
                return true;
            }
            return b == net.minecraft.init.Blocks.cactus || "wither_rose".equals(id)
                || "sweet_berry_bush".equals(id)
                || "powder_snow".equals(id);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityBreeze breeze) {
            return canRun(level, breeze);
        }

        @Override
        protected boolean canStillUse(World level, EntityBreeze breeze, long timestamp) {
            return breeze.getPose() != EntityBreeze.STANDING && !breeze.getBrain()
                .hasMemoryValue(Memory.BREEZE_JUMP_COOLDOWN);
        }

        @Override
        protected void start(World level, EntityBreeze breeze, long timestamp) {
            Brain<EntityBreeze> brain = breeze.getBrain();
            if (brain.checkMemory(Memory.BREEZE_JUMP_INHALING, Memory.Status.VALUE_ABSENT)) {
                brain.setMemoryWithExpiry(Memory.BREEZE_JUMP_INHALING, Boolean.TRUE, INHALING_DURATION_TICKS);
            }
            breeze.setPose(EntityBreeze.INHALING);
            level.playSoundAtEntity(breeze, EntityBreeze.sound("charge"), 1.0F, 1.0F);
            brain.getMemory(Memory.BREEZE_JUMP_TARGET)
                .ifPresent(p -> breeze.lookAt(p[0] + 0.5D, p[1] + 0.5D, p[2] + 0.5D));
        }

        @Override
        protected void tick(World level, EntityBreeze breeze, long timestamp) {
            Brain<EntityBreeze> brain = breeze.getBrain();
            boolean inWater = breeze.isInWater();
            if (!inWater && brain.checkMemory(Memory.BREEZE_LEAVING_WATER, Memory.Status.VALUE_PRESENT)) {
                brain.eraseMemory(Memory.BREEZE_LEAVING_WATER);
            }
            if (isFinishedInhaling(breeze)) {
                Vec3 velocity = brain.getMemory(Memory.BREEZE_JUMP_TARGET)
                    .map(p -> calculateOptimalJumpVector(breeze, Vec3.createVectorHelper(p[0] + 0.5D, p[1], p[2] + 0.5D)))
                    .orElse(null);
                if (velocity == null) {
                    breeze.setPose(EntityBreeze.STANDING);
                    return;
                }
                if (inWater) {
                    brain.setMemory(Memory.BREEZE_LEAVING_WATER, Boolean.TRUE);
                }
                breeze.playSound(EntityBreeze.sound("jump"), 1.0F, 1.0F);
                breeze.setPose(EntityBreeze.LONG_JUMPING);
                breeze.rotationYaw = breeze.renderYawOffset;
                breeze.setDiscardFriction(true);
                breeze.motionX = velocity.xCoord;
                breeze.motionY = velocity.yCoord;
                breeze.motionZ = velocity.zCoord;
                breeze.velocityChanged = true;
            } else if (isFinishedJumping(breeze)) {
                breeze.playSound(EntityBreeze.sound("land"), 1.0F, 1.0F);
                breeze.setPose(EntityBreeze.STANDING);
                breeze.setDiscardFriction(false);
                boolean wasHurt = brain.hasMemoryValue(Memory.HURT_BY);
                brain.setMemoryWithExpiry(
                    Memory.BREEZE_JUMP_COOLDOWN,
                    Boolean.TRUE,
                    wasHurt ? JUMP_COOLDOWN_WHEN_HURT_TICKS : JUMP_COOLDOWN_TICKS);
                brain.setMemoryWithExpiry(Memory.BREEZE_SHOOT, Boolean.TRUE, 100L);
            }
        }

        @Override
        protected void stop(World level, EntityBreeze breeze, long timestamp) {
            if (breeze.getPose() == EntityBreeze.LONG_JUMPING || breeze.getPose() == EntityBreeze.INHALING) {
                breeze.setPose(EntityBreeze.STANDING);
            }
            Brain<EntityBreeze> brain = breeze.getBrain();
            brain.eraseMemory(Memory.BREEZE_JUMP_TARGET);
            brain.eraseMemory(Memory.BREEZE_JUMP_INHALING);
            brain.eraseMemory(Memory.BREEZE_LEAVING_WATER);
        }

        private static boolean isFinishedInhaling(EntityBreeze breeze) {
            return !breeze.getBrain()
                .hasMemoryValue(Memory.BREEZE_JUMP_INHALING) && breeze.getPose() == EntityBreeze.INHALING;
        }

        private static boolean isFinishedJumping(EntityBreeze breeze) {
            boolean isJumping = breeze.getPose() == EntityBreeze.LONG_JUMPING;
            boolean landedOnGround = breeze.onGround;
            boolean landedInWater = breeze.isInWater() && breeze.getBrain()
                .checkMemory(Memory.BREEZE_LEAVING_WATER, Memory.Status.VALUE_ABSENT);
            return isJumping && (landedOnGround || landedInWater);
        }

        /** The block over the first surface within 10 below the point, else above it; null if neither. */
        private static int[] snapToSurface(EntityBreeze entity, Vec3 target) {
            MovingObjectPosition below = entity.worldObj.func_147447_a(
                Vec3.createVectorHelper(target.xCoord, target.yCoord, target.zCoord),
                Vec3.createVectorHelper(target.xCoord, target.yCoord - 10.0D, target.zCoord),
                false,
                true,
                false);
            if (below != null && below.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                return containingAbove(below.hitVec);
            }
            MovingObjectPosition above = entity.worldObj.func_147447_a(
                Vec3.createVectorHelper(target.xCoord, target.yCoord, target.zCoord),
                Vec3.createVectorHelper(target.xCoord, target.yCoord + 10.0D, target.zCoord),
                false,
                true,
                false);
            return above != null && above.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                ? containingAbove(above.hitVec)
                : null;
        }

        /** BlockPos.containing(location).above(). */
        private static int[] containingAbove(Vec3 v) {
            return new int[] { MathHelper.floor_double(v.xCoord), MathHelper.floor_double(v.yCoord) + 1,
                MathHelper.floor_double(v.zCoord) };
        }

        /** canJumpFromCurrentPosition: not on honey; air or water in the 4 blocks over it. */
        private static boolean canJumpFromCurrentPosition(World level, EntityBreeze breeze) {
            int x = MathHelper.floor_double(breeze.posX);
            int y = MathHelper.floor_double(breeze.posY);
            int z = MathHelper.floor_double(breeze.posZ);
            if ("honey_block".equals(ModBlocks.idAt(level, x, y, z))) {
                return false;
            }
            for (int i = 1; i <= REQUIRED_AIR_BLOCKS_ABOVE; i++) {
                if (!level.isAirBlock(x, y + i, z) && !RandomPos.isWater(level, x, y + i, z)) {
                    return false;
                }
            }
            return true;
        }

        /** calculateOptimalJumpVector: the first angle (shuffled) that gets there; jump boost adds along its rise. */
        private static Vec3 calculateOptimalJumpVector(EntityBreeze body, Vec3 targetPos) {
            List<Integer> angles = new ArrayList<>();
            for (int a : ALLOWED_ANGLES) {
                angles.add(a);
            }
            Collections.shuffle(angles, body.getRNG());
            for (int angle : angles) {
                float maxJumpVelocity = MAX_JUMP_VELOCITY_MULTIPLIER * (float) body.ai()
                    .followRange();
                Vec3 v = Behaviors.jumpVectorForAngle(body, targetPos, maxJumpVelocity, angle, false);
                if (v != null) {
                    PotionEffect jump = body.getActivePotionEffect(Potion.jump);
                    if (jump != null) {
                        double l = v.lengthVector();
                        double boost = l < 1.0E-4D ? 0.0D : v.yCoord / l * 0.1F * (jump.getAmplifier() + 1);
                        return Vec3.createVectorHelper(v.xCoord, v.yCoord + boost, v.zCoord);
                    }
                    return v;
                }
            }
            return null;
        }
    }

    /** ShootWhenStuck: riding, in water or levitating, it means to shoot (60 ticks); done at once. */
    private static final class ShootWhenStuck extends Behavior<EntityBreeze> {

        ShootWhenStuck() {
            super(
                Behaviors.mem(
                    Memory.ATTACK_TARGET,
                    Memory.Status.VALUE_PRESENT,
                    Memory.BREEZE_JUMP_INHALING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_JUMP_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_SHOOT,
                    Memory.Status.VALUE_ABSENT));
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityBreeze breeze) {
            return breeze.ridingEntity != null || breeze.isInWater() || Levitation.of(breeze) != null;
        }

        @Override
        protected boolean canStillUse(World level, EntityBreeze body, long timestamp) {
            return false;
        }

        @Override
        protected void start(World level, EntityBreeze breeze, long timestamp) {
            breeze.getBrain()
                .setMemoryWithExpiry(Memory.BREEZE_SHOOT, Boolean.TRUE, 60L);
        }
    }

    /** Slides away from a close target, or to 4 to 8 behind it. */
    private static final class Slide extends Behavior<EntityBreeze> {

        Slide() {
            super(
                Behaviors.mem(
                    Memory.ATTACK_TARGET,
                    Memory.Status.VALUE_PRESENT,
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_JUMP_COOLDOWN,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREEZE_SHOOT,
                    Memory.Status.VALUE_ABSENT));
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityBreeze breeze) {
            return breeze.isOnGround() && !breeze.isInWater() && breeze.getPose() == EntityBreeze.STANDING;
        }

        @Override
        protected void start(World level, EntityBreeze breeze, long timestamp) {
            EntityLivingBase enemy = breeze.getBrain()
                .getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
            if (enemy == null) {
                return;
            }
            Vec3 position = null;
            if (breeze.withinInnerCircleRange(enemy.posX, enemy.posY, enemy.posZ)) {
                Vec3 away = RandomPos.defaultPosAway(breeze, 5, 5, enemy.posX, enemy.posZ);
                if (away != null && hasLineOfSight(breeze, away)
                    && enemy.getDistanceSq(away.xCoord, away.yCoord, away.zCoord)
                        > enemy.getDistanceSq(breeze.posX, breeze.posY, breeze.posZ)) {
                    position = away;
                }
            }
            if (position == null) {
                position = breeze.getRNG()
                    .nextBoolean() ? randomPointBehindTarget(enemy, breeze.getRNG())
                        : randomPointInMiddleCircle(breeze, enemy);
            }
            breeze.getBrain()
                .setMemory(Memory.WALK_TARGET, new WalkTarget(position, SPEED_MULTIPLIER_WHEN_SLIDING, 1));
        }

        /** randomPointInMiddleCircle: toward the enemy, to between 4 and 8 short of it. */
        private static Vec3 randomPointInMiddleCircle(EntityBreeze breeze, EntityLivingBase enemy) {
            double dx = enemy.posX - breeze.posX, dy = enemy.posY - breeze.posY, dz = enemy.posZ - breeze.posZ;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double t = breeze.getRNG()
                .nextDouble();
            double distance = length - (8.0D + t * (4.0D - 8.0D));
            double s = length < 1.0E-4D ? 0.0D : distance / length;
            return Vec3.createVectorHelper(breeze.posX + dx * s, breeze.posY + dy * s, breeze.posZ + dz * s);
        }
    }

    static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.breeze." + event;
    }

    /** The entities a breeze takes its hurt-by from (BreezeAi's HURT_BY start): living ones. */
    static Optional<EntityLivingBase> livingOf(Entity e) {
        return e instanceof EntityLivingBase ? Optional.of((EntityLivingBase) e) : Optional.empty();
    }
}
