package com.futureold.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFlowerPot;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.NearestVisibleLivingEntities;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;

/** Hoglin AI: activities, shared anger, retreat from outnumbering piglins, and activity sounds. */
public final class HoglinAi {

    public static final int REPELLENT_DETECTION_RANGE_HORIZONTAL = 8;
    public static final int REPELLENT_DETECTION_RANGE_VERTICAL = 4;
    private static final int ATTACK_DURATION = 200;
    private static final int DESIRED_DISTANCE_FROM_PIGLIN_WHEN_IDLING = 8;
    private static final int DESIRED_DISTANCE_FROM_PIGLIN_WHEN_RETREATING = 15;
    private static final int ATTACK_INTERVAL = 40;
    private static final int BABY_ATTACK_INTERVAL = 15;
    private static final int REPELLENT_PACIFY_TIME = 200;
    private static final float SPEED_MULTIPLIER_WHEN_AVOIDING_REPELLENT = 1.0F;
    private static final float SPEED_MULTIPLIER_WHEN_RETREATING = 1.3F;
    private static final float SPEED_MULTIPLIER_WHEN_MAKING_LOVE = 0.6F;
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 0.4F;
    private static final float SPEED_MULTIPLIER_WHEN_FOLLOWING_ADULT = 0.6F;

    private HoglinAi() {}

    /** 26.3's Piglin (EntityTypes.PIGLIN: not the brute). */
    static boolean isPiglin(EntityLivingBase e) {
        return e instanceof EntityPiglin;
    }

    /** HoglinAi.getActivities. */
    static void addActivities(Brain<EntityHoglin> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.LookAtTargetSink<EntityHoglin>(45, 90),
            new Behaviors.MoveToTargetSink<EntityHoglin>());
        brain.addActivity(
            Activity.IDLE,
            10,
            Collections.emptyMap(),
            Brain.none(),
            Behaviors.<EntityHoglin>becomePassiveIfMemoryPresent(Memory.NEAREST_REPELLENT, REPELLENT_PACIFY_TIME),
            new Behaviors.AnimalMakeLove<EntityHoglin>(EntityHoglin.class, SPEED_MULTIPLIER_WHEN_MAKING_LOVE, 2),
            Behaviors.<EntityHoglin>setWalkTargetAwayFromPos(
                Memory.NEAREST_REPELLENT,
                SPEED_MULTIPLIER_WHEN_AVOIDING_REPELLENT,
                8,
                true),
            Behaviors.<EntityHoglin>startAttacking(body -> true, HoglinAi::findNearestValidAttackTarget),
            OneShot.<EntityHoglin>triggerIf(
                EntityHoglin::isAdult,
                Behaviors.<EntityHoglin, EntityLivingBase>setWalkTargetAwayFromEntity(
                    Memory.NEAREST_VISIBLE_ADULT_PIGLIN,
                    SPEED_MULTIPLIER_WHEN_IDLING,
                    DESIRED_DISTANCE_FROM_PIGLIN_WHEN_IDLING,
                    false)),
            Behaviors.<EntityHoglin>setEntityLookTargetSometimes(e -> true, 8.0F, 30, 60),
            Behaviors.<EntityHoglin>babyFollowAdult(5, 16, SPEED_MULTIPLIER_WHEN_FOLLOWING_ADULT),
            createIdleMovementBehaviors());
        brain.addActivity(
            Activity.FIGHT,
            10,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ATTACK_TARGET),
            Behaviors.<EntityHoglin>becomePassiveIfMemoryPresent(Memory.NEAREST_REPELLENT, REPELLENT_PACIFY_TIME),
            new Behaviors.AnimalMakeLove<EntityHoglin>(EntityHoglin.class, SPEED_MULTIPLIER_WHEN_MAKING_LOVE, 2),
            Behaviors.<EntityHoglin>setWalkTargetFromAttackTargetIfTargetOutOfReach(1.0F),
            OneShot.<EntityHoglin>triggerIf(EntityHoglin::isAdult, Behaviors.<EntityHoglin>meleeAttack(ATTACK_INTERVAL)),
            OneShot.<EntityHoglin>triggerIf(EntityHoglin::isChild, Behaviors.<EntityHoglin>meleeAttack(BABY_ATTACK_INTERVAL)),
            Behaviors.<EntityHoglin>stopAttackingIfTargetInvalid(),
            Behaviors.<EntityHoglin>eraseMemoryIf(HoglinAi::isBreeding, Memory.ATTACK_TARGET));
        brain.addActivity(
            Activity.AVOID,
            10,
            Behaviors.mem(Memory.AVOID_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.AVOID_TARGET),
            Behaviors.<EntityHoglin, EntityLivingBase>setWalkTargetAwayFromEntity(
                Memory.AVOID_TARGET,
                SPEED_MULTIPLIER_WHEN_RETREATING,
                DESIRED_DISTANCE_FROM_PIGLIN_WHEN_RETREATING,
                false),
            createIdleMovementBehaviors(),
            Behaviors.<EntityHoglin>setEntityLookTargetSometimes(e -> true, 8.0F, 30, 60),
            Behaviors.<EntityHoglin>eraseMemoryIf(HoglinAi::wantsToStopFleeing, Memory.AVOID_TARGET));
    }

    /** The idle walk: a stroll (2), to what it looks at (2) or a rest of 1.5 to 3 s (1). */
    private static GateBehavior<EntityHoglin> createIdleMovementBehaviors() {
        return GateBehavior.<EntityHoglin>runOne(
            Collections.emptyMap(),
            Behaviors.<EntityHoglin>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
            2,
            Behaviors.<EntityHoglin>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3),
            2,
            new Behaviors.DoNothing<EntityHoglin>(30, 60),
            1);
    }

    /** updateActivity: fight, avoid or idle; a change of activity makes its sound; aggressive with a target. */
    static void updateActivity(EntityHoglin body) {
        Brain<EntityHoglin> brain = body.hoglinBrain();
        Activity oldActivity = brain.getActiveNonCoreActivity()
            .orElse(null);
        brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.AVOID, Activity.IDLE));
        Activity newActivity = brain.getActiveNonCoreActivity()
            .orElse(null);
        if (oldActivity != newActivity) {
            String sound = getSoundForCurrentActivity(body);
            if (sound != null) {
                body.makeSound(sound);
            }
        }
    }

    /** An adult that hits a piglin retreats if piglins outnumber them, else the hoglins it sees join in. */
    static void onHitTarget(EntityHoglin attackerBody, EntityLivingBase target) {
        if (!attackerBody.isChild()) {
            if (isPiglin(target) && piglinsOutnumberHoglins(attackerBody)) {
                setAvoidTarget(attackerBody, target);
                broadcastRetreat(attackerBody, target);
            } else {
                broadcastAttackTarget(attackerBody, target);
            }
        }
    }

    private static void broadcastRetreat(EntityHoglin body, EntityLivingBase target) {
        for (EntityHoglin hoglin : getVisibleAdultHoglins(body)) {
            retreatFromNearestTarget(hoglin, target);
        }
    }

    private static void retreatFromNearestTarget(EntityHoglin body, EntityLivingBase newAvoidTarget) {
        Brain<EntityHoglin> brain = body.hoglinBrain();
        EntityLivingBase nearest = newAvoidTarget;
        nearest = Behaviors.getNearestTarget(body, brain.getMemory(Memory.AVOID_TARGET), nearest);
        nearest = Behaviors.getNearestTarget(body, brain.getMemory(Memory.ATTACK_TARGET), nearest);
        setAvoidTarget(body, nearest);
    }

    /** setAvoidTarget: no attack target nor walk, the one it avoids for 5 to 20 s (RETREAT_DURATION). */
    private static void setAvoidTarget(EntityHoglin body, EntityLivingBase avoidTarget) {
        Brain<EntityHoglin> brain = body.hoglinBrain();
        brain.eraseMemory(Memory.ATTACK_TARGET);
        brain.eraseMemory(Memory.WALK_TARGET);
        brain.setMemoryWithExpiry(Memory.AVOID_TARGET, avoidTarget, Behaviors.sample(body.worldObj.rand, 100, 400));
    }

    /** The nearest player it may attack, unless pacified or breeding. */
    private static Optional<EntityLivingBase> findNearestValidAttackTarget(EntityHoglin body) {
        return !isPacified(body) && !isBreeding(body) ? body.hoglinBrain()
            .getMemory(Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYER)
            .map(p -> (EntityLivingBase) p) : Optional.<EntityLivingBase>empty();
    }

    /** isPosNearNearestRepellent: within 8 of the nearest repellent. */
    static boolean isPosNearNearestRepellent(EntityHoglin body, int x, int y, int z) {
        Optional<int[]> repellentPos = body.hoglinBrain()
            .getMemory(Memory.NEAREST_REPELLENT);
        if (!repellentPos.isPresent()) {
            return false;
        }
        int[] r = repellentPos.get();
        double dx = r[0] - x, dy = r[1] - y, dz = r[2] - z;
        return dx * dx + dy * dy + dz * dz < 64.0D;
    }

    private static boolean wantsToStopFleeing(EntityHoglin body) {
        return body.isAdult() && !piglinsOutnumberHoglins(body);
    }

    private static boolean piglinsOutnumberHoglins(EntityHoglin body) {
        if (body.isChild()) {
            return false;
        }
        Brain<EntityHoglin> brain = body.hoglinBrain();
        int piglinCount = brain.getMemory(Memory.VISIBLE_ADULT_PIGLIN_COUNT)
            .orElse(0);
        int hoglinCount = brain.getMemory(Memory.VISIBLE_ADULT_HOGLIN_COUNT)
            .orElse(0) + 1;
        return piglinCount > hoglinCount;
    }

    /** Hurt, a baby retreats and an adult fights back with the hoglins it sees. */
    static void wasHurtBy(EntityHoglin body, EntityLivingBase attacker) {
        Brain<EntityHoglin> brain = body.hoglinBrain();
        brain.eraseMemory(Memory.PACIFIED);
        brain.eraseMemory(Memory.BREED_TARGET);
        if (body.isChild()) {
            retreatFromNearestTarget(body, attacker);
        } else {
            maybeRetaliate(body, attacker);
        }
    }

    private static void maybeRetaliate(EntityHoglin body, EntityLivingBase attacker) {
        if (body.hoglinBrain()
            .isActive(Activity.AVOID) && isPiglin(attacker)) {
            return;
        }
        if (attacker instanceof EntityHoglin) {
            return;
        }
        if (Behaviors.isOtherTargetMuchFurtherAwayThanCurrentAttackTarget(body, attacker, 4.0D)) {
            return;
        }
        if (Sensor.isEntityAttackable(body, attacker)) {
            setAttackTarget(body, attacker);
            broadcastAttackTarget(body, attacker);
        }
    }

    private static void setAttackTarget(EntityHoglin body, EntityLivingBase target) {
        Brain<EntityHoglin> brain = body.hoglinBrain();
        brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
        brain.eraseMemory(Memory.BREED_TARGET);
        brain.setMemoryWithExpiry(Memory.ATTACK_TARGET, target, ATTACK_DURATION);
    }

    private static void broadcastAttackTarget(EntityHoglin body, EntityLivingBase target) {
        for (EntityHoglin hoglin : getVisibleAdultHoglins(body)) {
            setAttackTargetIfCloserThanCurrent(hoglin, target);
        }
    }

    private static void setAttackTargetIfCloserThanCurrent(EntityHoglin body, EntityLivingBase newTarget) {
        if (!isPacified(body)) {
            Optional<EntityLivingBase> currentTarget = body.hoglinBrain()
                .getMemory(Memory.ATTACK_TARGET);
            setAttackTarget(body, Behaviors.getNearestTarget(body, currentTarget, newTarget));
        }
    }

    /** getSoundForCurrentActivity: of its activity (none without one). */
    static String getSoundForCurrentActivity(EntityHoglin body) {
        Optional<Activity> activity = body.hoglinBrain()
            .getActiveNonCoreActivity();
        return activity.isPresent() ? getSoundForActivity(body, activity.get()) : null;
    }

    /** Retreat when avoiding or turning, angry when fighting, else retreat near a repellent or ambient. */
    private static String getSoundForActivity(EntityHoglin body, Activity activity) {
        if (activity == Activity.AVOID || body.isConverting()) {
            return EntityHoglin.sound("retreat");
        } else if (activity == Activity.FIGHT) {
            return EntityHoglin.sound("angry");
        } else {
            return isNearRepellent(body) ? EntityHoglin.sound("retreat") : EntityHoglin.sound("ambient");
        }
    }

    @SuppressWarnings("unchecked")
    private static List<EntityHoglin> getVisibleAdultHoglins(EntityHoglin body) {
        return (List<EntityHoglin>) (List<?>) body.hoglinBrain()
            .getMemory(Memory.NEAREST_VISIBLE_ADULT_HOGLINS)
            .orElse(Collections.<EntityLivingBase>emptyList());
    }

    private static boolean isNearRepellent(EntityHoglin body) {
        return body.hoglinBrain()
            .hasMemoryValue(Memory.NEAREST_REPELLENT);
    }

    static boolean isBreeding(EntityHoglin body) {
        return body.hoglinBrain()
            .hasMemoryValue(Memory.BREED_TARGET);
    }

    static boolean isPacified(EntityHoglin body) {
        return body.hoglinBrain()
            .hasMemoryValue(Memory.PACIFIED);
    }

    // ------------------------------------------------------------------ HoglinSpecificSensor

    /** Senses the nearest repellent and the adult piglins and hoglins it sees. */
    public static final class SpecificSensor extends Sensor<EntityHoglin> {

        @Override
        public Set<Memory<?>> requires() {
            return new HashSet<>(
                Arrays.<Memory<?>>asList(
                    Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                    Memory.NEAREST_REPELLENT,
                    Memory.NEAREST_VISIBLE_ADULT_PIGLIN,
                    Memory.NEAREST_VISIBLE_ADULT_HOGLINS,
                    Memory.VISIBLE_ADULT_PIGLIN_COUNT,
                    Memory.VISIBLE_ADULT_HOGLIN_COUNT));
        }

        @Override
        protected void doTick(World level, EntityHoglin body) {
            Brain<EntityHoglin> brain = body.hoglinBrain();
            brain.setMemory(Memory.NEAREST_REPELLENT, Optional.ofNullable(findNearestRepellent(level, body)));
            EntityLivingBase adultPiglin = null;
            int adultPiglinCount = 0;
            List<EntityLivingBase> adultHoglins = new ArrayList<>();
            NearestVisibleLivingEntities visible = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                .orElse(null);
            if (visible != null) {
                for (EntityLivingBase entity : visible
                    .findAll(e -> !e.isChild() && (isPiglin(e) || e instanceof EntityHoglin))) {
                    if (isPiglin(entity)) {
                        adultPiglinCount++;
                        if (adultPiglin == null) {
                            adultPiglin = entity;
                        }
                    }
                    if (entity instanceof EntityHoglin) {
                        adultHoglins.add(entity);
                    }
                }
            }
            brain.setMemory(Memory.NEAREST_VISIBLE_ADULT_PIGLIN, Optional.ofNullable(adultPiglin));
            brain.setMemory(Memory.NEAREST_VISIBLE_ADULT_HOGLINS, adultHoglins);
            brain.setMemory(Memory.VISIBLE_ADULT_PIGLIN_COUNT, adultPiglinCount);
            brain.setMemory(Memory.VISIBLE_ADULT_HOGLIN_COUNT, adultHoglins.size());
        }

        private static int[] findNearestRepellent(World level, EntityHoglin body) {
            int bx = MathHelper.floor_double(body.posX);
            int by = MathHelper.floor_double(body.posY);
            int bz = MathHelper.floor_double(body.posZ);
            for (int[] o : com.futureold.entity.ManhattanBox.offsets(
                REPELLENT_DETECTION_RANGE_HORIZONTAL,
                REPELLENT_DETECTION_RANGE_VERTICAL,
                REPELLENT_DETECTION_RANGE_HORIZONTAL)) {
                int x = bx + o[0], y = by + o[1], z = bz + o[2];
                if (isRepellent(level, x, y, z)) {
                    return new int[] { x, y, z };
                }
            }
            return null;
        }
    }

    /** hoglin_repellents: its blocks, and a flower pot holding one of its potted plants. */
    static boolean isRepellent(World world, int x, int y, int z) {
        EntityHoglin.Data data = EntityHoglin.data();
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.air) {
            return false;
        }
        if (b == Blocks.flower_pot) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityFlowerPot) {
                TileEntityFlowerPot pot = (TileEntityFlowerPot) te;
                Item plant = pot.getFlowerPotItem();
                if (plant != null) {
                    for (String ref : data.potted_repellents) {
                        net.minecraft.item.ItemStack s = Refs.stack(ref, 1);
                        if (s != null && s.getItem() == plant && s.getItemDamage() == pot.getFlowerPotData()) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
        return ModBlocks.isAnyBlock(data.repellents, world, x, y, z);
    }
}
