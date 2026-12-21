package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.BlockEvent;

import com.futureold.FutureOld;
import com.futureold.block.BlockCampfire;
import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.NearestVisibleLivingEntities;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ItemCrossbow;
import com.futureold.item.SoulSpeed;
import com.google.gson.Gson;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Piglin and piglin brute brain: admiring gold, bartering, hunting hoglins and fighting. */
public final class PiglinAi {

    private static final int ANGER_DURATION = 600;
    private static final int ADMIRE_DURATION = 119;
    private static final int MAX_DISTANCE_TO_WALK_TO_ITEM = 9;
    private static final int MAX_TIME_TO_WALK_TO_ITEM = 200;
    private static final int HOW_LONG_TIME_TO_DISABLE_ADMIRE_WALKING_IF_CANT_REACH_ITEM = 200;
    private static final int CELEBRATION_TIME = 300;
    private static final int BABY_FLEE_DURATION_AFTER_GETTING_HIT = 100;
    private static final int HIT_BY_PLAYER_MEMORY_TIMEOUT = 400;
    private static final int MAX_WALK_DISTANCE_TO_START_RIDING = 8;
    private static final int MELEE_ATTACK_COOLDOWN = 20;
    private static final int EAT_COOLDOWN = 200;
    private static final int DESIRED_DISTANCE_FROM_ENTITY_WHEN_AVOIDING = 12;
    private static final int MAX_LOOK_DIST = 8;
    private static final int MAX_LOOK_DIST_FOR_PLAYER_HOLDING_LOVED_ITEM = 14;
    private static final int INTERACTION_RANGE = 8;
    private static final int MIN_DESIRED_DIST_FROM_TARGET_WHEN_HOLDING_CROSSBOW = 5;
    private static final float SPEED_WHEN_STRAFING_BACK_FROM_TARGET = 0.75F;
    private static final int DESIRED_DISTANCE_FROM_ZOMBIFIED = 6;
    private static final float PROBABILITY_OF_CELEBRATION_DANCE = 0.1F;
    private static final float SPEED_MULTIPLIER_WHEN_MOUNTING = 0.8F;
    private static final float SPEED_MULTIPLIER_WHEN_DANCING = 0.6F;
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 0.6F;
    static final int REPELLENT_DETECTION_RANGE_HORIZONTAL = 8;
    static final int REPELLENT_DETECTION_RANGE_VERTICAL = 4;
    private static final int PLAYER_ANGER_RANGE = 16;

    private PiglinAi() {}

    // ------------------------------------------------------------------ data (piglins.json)

    public static final class Data {

        /** piglin_loved, piglin_food, piglin_repellents (items), ignored_by_piglin_babies, piglin_safe_armor. */
        public List<String> loved = Collections.emptyList();
        public List<String> food = Collections.emptyList();
        public List<String> repellent_items = Collections.emptyList();
        public List<String> ignored_by_babies = Collections.emptyList();
        public List<String> safe_armor = Collections.emptyList();
        /** piglin_repellents (blocks), the soul campfire (only lit), guarded_by_piglins. */
        public List<String> repellent_blocks = Collections.emptyList();
        public String soul_campfire;
        public List<String> guarded = Collections.emptyList();
        /** gameplay/piglin_bartering: its entries. */
        public List<Barter> bartering = Collections.emptyList();
    }

    /** A bartering entry: its weight, item, count and function (soul_speed: enchanted at random). */
    public static final class Barter {

        public int weight;
        public String item;
        public int min = 1;
        public int max = 1;
        public String function;
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = PiglinAi.class.getResourceAsStream("/assets/futureold/piglins.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("piglins.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** A tag's items (any damage of a damageable one: tools and armor are worn). */
    static boolean matches(List<String> refs, ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (Refs.matchesAny(refs, stack)) {
            return true;
        }
        if (stack.isItemStackDamageable()) {
            for (String ref : refs) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null && s.getItem() == stack.getItem()) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean isLovedItem(ItemStack stack) {
        return matches(data().loved, stack);
    }

    static boolean isFood(ItemStack stack) {
        return matches(data().food, stack);
    }

    /** BARTERING_ITEM: the gold ingot. */
    static boolean isBarterCurrency(ItemStack stack) {
        return stack != null && stack.getItem() == Items.gold_ingot;
    }

    // ------------------------------------------------------------------ the piglin's activities

    /** PiglinAi.getActivities. */
    static void addActivities(Brain<EntityPiglin> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.LookAtTargetSink<EntityPiglin>(45, 90),
            new Behaviors.MoveToTargetSink<EntityPiglin>(),
            Behaviors.<EntityPiglin>interactWithDoor(),
            Behaviors.<EntityPiglin, EntityLivingBase>copyMemoryWithExpiry(
                EntityPiglin::isBaby,
                Memory.NEAREST_VISIBLE_NEMESIS,
                Memory.AVOID_TARGET,
                100,
                140),
            Behaviors.<EntityPiglin, EntityLivingBase>copyMemoryWithExpiry(
                PiglinAi::isNearZombified,
                Memory.NEAREST_VISIBLE_ZOMBIFIED,
                Memory.AVOID_TARGET,
                100,
                140),
            stopHoldingItemIfNoLongerAdmiring(),
            startAdmiringItemIfSeen(ADMIRE_DURATION),
            Behaviors.<EntityPiglin>startCelebratingIfTargetDead(CELEBRATION_TIME, PiglinAi::wantsToDance),
            Behaviors.<EntityPiglin>stopBeingAngryIfTargetDead());
        brain.addActivity(
            Activity.IDLE,
            10,
            Collections.emptyMap(),
            Brain.none(),
            Behaviors.<EntityPiglin>setEntityLookTarget(
                PiglinAi::isPlayerHoldingLovedItem,
                MAX_LOOK_DIST_FOR_PLAYER_HOLDING_LOVED_ITEM),
            Behaviors.<EntityPiglin>startAttacking(EntityPiglin::isAdult, PiglinAi::findNearestValidAttackTarget),
            OneShot.<EntityPiglin>triggerIf(EntityPiglin::canHunt, startHuntingHoglin()),
            avoidRepellent(),
            babySometimesRideBabyHoglin(),
            createIdleLookBehaviors(),
            createIdleMovementBehaviors(),
            Behaviors.<EntityPiglin>setLookAndInteract(Behaviors.PLAYER, 4));
        brain.addActivity(
            Activity.FIGHT,
            10,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ATTACK_TARGET),
            Behaviors.<EntityPiglin>stopAttackingIfTargetInvalid(
                (b, t) -> com.futureold.entity.ai.Goals.canAttack(t),
                (b, t) -> !isNearestValidAttackTarget(b, t),
                (b, t) -> {},
                true),
            OneShot.<EntityPiglin>triggerIf(
                EntityPiglin::isHoldingCrossbow,
                Behaviors.<EntityPiglin>backUpIfTooClose(
                    MIN_DESIRED_DIST_FROM_TARGET_WHEN_HOLDING_CROSSBOW,
                    SPEED_WHEN_STRAFING_BACK_FROM_TARGET)),
            Behaviors.<EntityPiglin>setWalkTargetFromAttackTargetIfTargetOutOfReach(1.0F),
            new Behaviors.SpearApproach<EntityPiglin>(1.0D, 10.0F),
            new Behaviors.SpearAttack<EntityPiglin>(1.0D, 1.0D, 2.0F),
            new Behaviors.SpearRetreat<EntityPiglin>(1.0D),
            Behaviors.<EntityPiglin>meleeAttack(MELEE_ATTACK_COOLDOWN),
            new Behaviors.CrossbowAttack<EntityPiglin>(),
            rememberIfHoglinWasKilled(),
            Behaviors.<EntityPiglin>eraseMemoryIf(PiglinAi::isNearZombified, Memory.ATTACK_TARGET));
        brain.addActivity(
            Activity.CELEBRATE,
            10,
            Behaviors.mem(Memory.CELEBRATE_LOCATION, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.CELEBRATE_LOCATION),
            avoidRepellent(),
            Behaviors.<EntityPiglin>setEntityLookTarget(
                PiglinAi::isPlayerHoldingLovedItem,
                MAX_LOOK_DIST_FOR_PLAYER_HOLDING_LOVED_ITEM),
            Behaviors.<EntityPiglin>startAttacking(EntityPiglin::isAdult, PiglinAi::findNearestValidAttackTarget),
            OneShot.<EntityPiglin>triggerIf(
                p -> !p.isDancing(),
                Behaviors.<EntityPiglin>goToTargetLocation(Memory.CELEBRATE_LOCATION, 2, 1.0F)),
            OneShot.<EntityPiglin>triggerIf(
                EntityPiglin::isDancing,
                Behaviors.<EntityPiglin>goToTargetLocation(Memory.CELEBRATE_LOCATION, 4, SPEED_MULTIPLIER_WHEN_DANCING)),
            GateBehavior.<EntityPiglin>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityPiglin>setEntityLookTarget(e -> e instanceof EntityPiglin, MAX_LOOK_DIST),
                1,
                Behaviors.<EntityPiglin>stroll(SPEED_MULTIPLIER_WHEN_IDLING, 2, 1),
                1,
                new Behaviors.DoNothing<EntityPiglin>(10, 20),
                1));
        brain.addActivity(
            Activity.ADMIRE_ITEM,
            10,
            Behaviors.mem(Memory.ADMIRING_ITEM, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ADMIRING_ITEM),
            Behaviors.<EntityPiglin>goToWantedItem(
                PiglinAi::isNotHoldingLovedItemInOffHand,
                1.0F,
                true,
                MAX_DISTANCE_TO_WALK_TO_ITEM),
            stopAdmiringIfItemTooFarAway(MAX_DISTANCE_TO_WALK_TO_ITEM),
            stopAdmiringIfTiredOfTryingToReachItem(
                MAX_TIME_TO_WALK_TO_ITEM,
                HOW_LONG_TIME_TO_DISABLE_ADMIRE_WALKING_IF_CANT_REACH_ITEM));
        brain.addActivity(
            Activity.AVOID,
            10,
            Behaviors.mem(Memory.AVOID_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.AVOID_TARGET),
            Behaviors.<EntityPiglin, EntityLivingBase>setWalkTargetAwayFromEntity(
                Memory.AVOID_TARGET,
                1.0F,
                DESIRED_DISTANCE_FROM_ENTITY_WHEN_AVOIDING,
                true),
            createIdleLookBehaviors(),
            createIdleMovementBehaviors(),
            Behaviors.<EntityPiglin>eraseMemoryIf(PiglinAi::wantsToStopFleeing, Memory.AVOID_TARGET));
        brain.addActivity(
            Activity.RIDE,
            10,
            Behaviors.mem(Memory.RIDE_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.RIDE_TARGET),
            Behaviors.<EntityPiglin>mount(SPEED_MULTIPLIER_WHEN_MOUNTING),
            Behaviors.<EntityPiglin>setEntityLookTarget(PiglinAi::isPlayerHoldingLovedItem, MAX_LOOK_DIST),
            OneShot.<EntityPiglin>sequence(
                OneShot.<EntityPiglin>triggerIf(p -> p.ridingEntity != null),
                Behaviors.<EntityPiglin>triggerOneShuffled(
                    Behaviors.<EntityPiglin>setEntityLookTarget(Behaviors.PLAYER, MAX_LOOK_DIST),
                    1,
                    Behaviors.<EntityPiglin>setEntityLookTarget(e -> e instanceof EntityPiglin, MAX_LOOK_DIST),
                    1,
                    Behaviors.<EntityPiglin>setEntityLookTarget(e -> true, MAX_LOOK_DIST),
                    1,
                    OneShot.<EntityPiglin>triggerIf(e -> true),
                    1)),
            Behaviors.<EntityPiglin>dismountOrSkipMounting(MAX_WALK_DISTANCE_TO_START_RIDING, PiglinAi::wantsToStopRiding));
    }

    /** createIdleLookBehaviors: at a player, a piglin or anything within 8, or 30 to 60 ticks of nothing. */
    private static GateBehavior<EntityPiglin> createIdleLookBehaviors() {
        return GateBehavior.<EntityPiglin>runOne(
            Collections.emptyMap(),
            Behaviors.<EntityPiglin>setEntityLookTarget(Behaviors.PLAYER, MAX_LOOK_DIST),
            1,
            Behaviors.<EntityPiglin>setEntityLookTarget(e -> e instanceof EntityPiglin, MAX_LOOK_DIST),
            1,
            Behaviors.<EntityPiglin>setEntityLookTarget(e -> true, MAX_LOOK_DIST),
            1,
            new Behaviors.DoNothing<EntityPiglin>(30, 60),
            1);
    }

    /** Idle movement: stroll, walk to a piglin, to what it looks at, or wait. */
    private static GateBehavior<EntityPiglin> createIdleMovementBehaviors() {
        return GateBehavior.<EntityPiglin>runOne(
            Collections.emptyMap(),
            Behaviors.<EntityPiglin>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
            2,
            Behaviors.<EntityPiglin>interactWith(
                e -> e instanceof EntityPiglin,
                INTERACTION_RANGE,
                SPEED_MULTIPLIER_WHEN_IDLING,
                2),
            2,
            OneShot.<EntityPiglin>triggerIf(
                PiglinAi::doesntSeeAnyPlayerHoldingLovedItem,
                Behaviors.<EntityPiglin>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3)),
            2,
            new Behaviors.DoNothing<EntityPiglin>(30, 60),
            1);
    }

    /** avoidRepellent: away from the nearest repellent, within 8. */
    private static OneShot<EntityPiglin> avoidRepellent() {
        return Behaviors.<EntityPiglin>setWalkTargetAwayFromPos(Memory.NEAREST_REPELLENT, 1.0F, 8, false);
    }

    /** babySometimesRideBabyHoglin: a baby, every 10 to 40 s, rides the baby hoglin it sees for 10 to 30 s. */
    private static OneShot<EntityPiglin> babySometimesRideBabyHoglin() {
        int[] ticksUntilNextStart = { 0 };
        return Behaviors.<EntityPiglin, Entity>copyMemoryWithExpiry(e -> {
            if (!e.isBaby()) {
                return false;
            }
            // Ticker.tickDownAndCheck: true at 0, then the next interval (10 to 40 s) sampled
            if (ticksUntilNextStart[0] <= 0) {
                ticksUntilNextStart[0] = Behaviors.sample(e.getRNG(), 200, 800);
                return true;
            }
            ticksUntilNextStart[0]--;
            return false;
        }, Memory.NEAREST_VISIBLE_BABY_HOGLIN, Memory.RIDE_TARGET, 200, 600);
    }

    // ------------------------------------------------------------------ its own behaviors

    /** StopHoldingItemIfNoLongerAdmiring: not admiring, it stops holding the off hand's item (not a shield). */
    private static OneShot<EntityPiglin> stopHoldingItemIfNoLongerAdmiring() {
        return OneShot.create(
            Behaviors.mem(Memory.ADMIRING_ITEM, Memory.Status.VALUE_ABSENT),
            (OneShot.Trigger<EntityPiglin>) (level, body, timestamp) -> {
                ItemStack off = body.getOffhand();
                if (off != null && !(off.getItem() instanceof com.futureold.item.ItemShield)) {
                    stopHoldingOffHandItem(body, true);
                    return true;
                }
                return false;
            });
    }

    /** StartAdmiringItemIfSeen: a loved item it sees (admiring neither disabled nor its walk) is admired a while. */
    private static OneShot<EntityPiglin> startAdmiringItemIfSeen(int admireDuration) {
        return OneShot.create(
            Behaviors.mem(
                Memory.NEAREST_VISIBLE_WANTED_ITEM,
                Memory.Status.VALUE_PRESENT,
                Memory.ADMIRING_ITEM,
                Memory.Status.VALUE_ABSENT,
                Memory.ADMIRING_DISABLED,
                Memory.Status.VALUE_ABSENT,
                Memory.DISABLE_WALK_TO_ADMIRE_ITEM,
                Memory.Status.VALUE_ABSENT),
            (OneShot.Trigger<EntityPiglin>) (level, body, timestamp) -> {
                EntityItem item = Brain.of(body)
                    .getMemory(Memory.NEAREST_VISIBLE_WANTED_ITEM)
                    .get();
                if (!isLovedItem(item.getEntityItem())) {
                    return false;
                }
                Brain.of(body)
                    .setMemoryWithExpiry(Memory.ADMIRING_ITEM, Boolean.TRUE, admireDuration);
                return true;
            });
    }

    /** Starts a hoglin hunt with nearby piglins. */
    private static OneShot<EntityPiglin> startHuntingHoglin() {
        return OneShot.create(
            Behaviors.mem(
                Memory.NEAREST_VISIBLE_HUNTABLE_HOGLIN,
                Memory.Status.VALUE_PRESENT,
                Memory.ANGRY_AT,
                Memory.Status.VALUE_ABSENT,
                Memory.HUNTED_RECENTLY,
                Memory.Status.VALUE_ABSENT,
                Memory.NEAREST_VISIBLE_ADULT_PIGLINS,
                Memory.Status.REGISTERED),
            (OneShot.Trigger<EntityPiglin>) (level, body, timestamp) -> {
                Brain<?> brain = Brain.of(body);
                Optional<List<EntityLivingBase>> nearest = brain.getMemory(Memory.NEAREST_VISIBLE_ADULT_PIGLINS);
                if (body.isBaby() || nearest.isPresent() && nearest.get()
                    .stream()
                    .anyMatch(p -> Brain.of((EntityModPiglin) p)
                        .hasMemoryValue(Memory.HUNTED_RECENTLY))) {
                    return false;
                }
                EntityLivingBase target = brain.getMemory(Memory.NEAREST_VISIBLE_HUNTABLE_HOGLIN)
                    .get();
                setAngerTarget(body, target);
                dontKillAnyMoreHoglinsForAWhile(body);
                broadcastAngerTarget(body, target);
                nearest.ifPresent(l -> l.forEach(p -> dontKillAnyMoreHoglinsForAWhile((EntityModPiglin) p)));
                return true;
            });
    }

    /** RememberIfHoglinWasKilled: its target a dead hoglin, it hunted lately (30 to 120 s). */
    private static OneShot<EntityPiglin> rememberIfHoglinWasKilled() {
        return OneShot.create(
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT, Memory.HUNTED_RECENTLY, Memory.Status.REGISTERED),
            (OneShot.Trigger<EntityPiglin>) (level, body, timestamp) -> {
                EntityLivingBase target = Brain.of(body)
                    .getMemory(Memory.ATTACK_TARGET)
                    .get();
                if (target instanceof EntityHoglin && Behaviors.isDeadOrDying(target)) {
                    Brain.of(body)
                        .setMemoryWithExpiry(Memory.HUNTED_RECENTLY, Boolean.TRUE, timeBetweenHunts(body.getRNG()));
                }
                return true;
            });
    }

    /** StopAdmiringIfItemTooFarAway: an empty off hand and no wanted item within the distance end the admiring. */
    private static OneShot<EntityPiglin> stopAdmiringIfItemTooFarAway(int maxDistanceToItem) {
        return OneShot.create(
            Behaviors.mem(
                Memory.ADMIRING_ITEM,
                Memory.Status.VALUE_PRESENT,
                Memory.NEAREST_VISIBLE_WANTED_ITEM,
                Memory.Status.REGISTERED),
            (OneShot.Trigger<EntityPiglin>) (level, body, timestamp) -> {
                if (body.getOffhand() != null) {
                    return false;
                }
                Optional<EntityItem> item = Brain.of(body)
                    .getMemory(Memory.NEAREST_VISIBLE_WANTED_ITEM);
                if (item.isPresent() && Behaviors.closerThan(item.get(), body, maxDistanceToItem)) {
                    return false;
                }
                Brain.of(body)
                    .eraseMemory(Memory.ADMIRING_ITEM);
                return true;
            });
    }

    /** Stops admiring an item it cannot reach in time. */
    private static OneShot<EntityPiglin> stopAdmiringIfTiredOfTryingToReachItem(int maxTimeToReachItem,
        int disableTime) {
        return OneShot.create(
            Behaviors.mem(
                Memory.ADMIRING_ITEM,
                Memory.Status.VALUE_PRESENT,
                Memory.NEAREST_VISIBLE_WANTED_ITEM,
                Memory.Status.VALUE_PRESENT,
                Memory.TIME_TRYING_TO_REACH_ADMIRE_ITEM,
                Memory.Status.REGISTERED,
                Memory.DISABLE_WALK_TO_ADMIRE_ITEM,
                Memory.Status.REGISTERED),
            (OneShot.Trigger<EntityPiglin>) (level, body, timestamp) -> {
                if (body.getOffhand() != null) {
                    return false;
                }
                Brain<?> brain = Brain.of(body);
                Optional<Integer> time = brain.getMemory(Memory.TIME_TRYING_TO_REACH_ADMIRE_ITEM);
                if (!time.isPresent()) {
                    brain.setMemory(Memory.TIME_TRYING_TO_REACH_ADMIRE_ITEM, 0);
                } else if (time.get() > maxTimeToReachItem) {
                    brain.eraseMemory(Memory.ADMIRING_ITEM);
                    brain.eraseMemory(Memory.TIME_TRYING_TO_REACH_ADMIRE_ITEM);
                    brain.setMemoryWithExpiry(Memory.DISABLE_WALK_TO_ADMIRE_ITEM, Boolean.TRUE, disableTime);
                } else {
                    brain.setMemory(Memory.TIME_TRYING_TO_REACH_ADMIRE_ITEM, time.get() + 1);
                }
                return true;
            });
    }

    // ------------------------------------------------------------------ updates

    /** TIME_BETWEEN_HUNTS: 30 to 120 s. */
    static int timeBetweenHunts(Random random) {
        return Behaviors.sample(random, 600, 2400);
    }

    /** initMemories: a first hunt only after 30 to 120 s. */
    static void initMemories(EntityPiglin body) {
        body.piglinBrain()
            .setMemoryWithExpiry(Memory.HUNTED_RECENTLY, Boolean.TRUE, timeBetweenHunts(body.getRNG()));
    }

    /** Switches the piglin's activity and plays its sound on change. */
    static void updateActivity(EntityPiglin body) {
        Brain<EntityPiglin> brain = body.piglinBrain();
        Activity oldActivity = brain.getActiveNonCoreActivity()
            .orElse(null);
        brain.setActiveActivityToFirstValid(
            Arrays.asList(Activity.ADMIRE_ITEM, Activity.FIGHT, Activity.AVOID, Activity.CELEBRATE, Activity.RIDE,
                Activity.IDLE));
        Activity newActivity = brain.getActiveNonCoreActivity()
            .orElse(null);
        if (oldActivity != newActivity) {
            body.makeSound(getSoundForCurrentActivity(body));
        }
        body.setAggressive(brain.hasMemoryValue(Memory.ATTACK_TARGET));
        if (!brain.hasMemoryValue(Memory.RIDE_TARGET) && isBabyRidingBaby(body)) {
            body.mountEntity(null);
        }
        if (!brain.hasMemoryValue(Memory.CELEBRATE_LOCATION)) {
            brain.eraseMemory(Memory.DANCING);
        }
        body.setDancing(brain.hasMemoryValue(Memory.DANCING));
    }

    private static boolean isBabyRidingBaby(EntityPiglin body) {
        if (!body.isBaby()) {
            return false;
        }
        Entity vehicle = body.ridingEntity;
        return vehicle instanceof EntityPiglin && ((EntityPiglin) vehicle).isBaby()
            || vehicle instanceof EntityHoglin && ((EntityHoglin) vehicle).isChild();
    }

    // ------------------------------------------------------------------ items

    /** Picks up an item: admires loved items, eats food, equips or stores the rest. */
    static void pickUpItem(EntityPiglin body, EntityItem itemEntity) {
        stopWalking(body);
        ItemStack taken;
        ItemStack source = itemEntity.getEntityItem();
        if (source.getItem() == Items.gold_nugget) {
            body.onItemPickup(itemEntity, source.stackSize);
            taken = source.copy();
            itemEntity.setDead();
        } else {
            body.onItemPickup(itemEntity, 1);
            taken = source.splitStack(1);
            if (source.stackSize <= 0) {
                itemEntity.setDead();
            } else {
                itemEntity.setEntityItemStack(source);
            }
        }
        if (isLovedItem(taken)) {
            body.piglinBrain()
                .eraseMemory(Memory.TIME_TRYING_TO_REACH_ADMIRE_ITEM);
            holdInOffhand(body, taken);
            admireGoldItem(body);
        } else if (isFood(taken) && !hasEatenRecently(body)) {
            eat(body);
        } else {
            boolean equipped = Monsters.equipItemIfPossible(body, body, taken) != null;
            if (!equipped) {
                putInInventory(body, taken);
            }
        }
    }

    private static void holdInOffhand(EntityPiglin body, ItemStack stack) {
        if (body.getOffhand() != null) {
            body.entityDropItem(body.getOffhand(), 0.0F);
        }
        body.holdInOffHand(stack);
    }

    /** Ends admiring: an adult barters or keeps the item, a baby holds it. */
    static void stopHoldingOffHandItem(EntityPiglin body, boolean barteringEnabled) {
        ItemStack stack = body.getOffhand();
        body.setOffhand(null);
        if (stack == null) {
            return;
        }
        if (body.isAdult()) {
            boolean currency = isBarterCurrency(stack);
            if (barteringEnabled && currency) {
                throwItems(body, getBarterResponseItems(body));
            } else if (!currency) {
                boolean equipped = Monsters.equipItemIfPossible(body, body, stack) != null;
                if (!equipped) {
                    putInInventory(body, stack);
                }
            }
        } else {
            boolean equipped = Monsters.equipItemIfPossible(body, body, stack) != null;
            if (!equipped) {
                ItemStack main = body.getHeldItem();
                if (isLovedItem(main)) {
                    putInInventory(body, main);
                } else {
                    throwItems(body, Collections.singletonList(main));
                }
                body.holdInMainHand(stack);
            }
        }
    }

    /** cancelAdmiring: what it admires drops. */
    static void cancelAdmiring(EntityPiglin body) {
        if (isAdmiringItem(body) && body.getOffhand() != null) {
            body.entityDropItem(body.getOffhand(), 0.0F);
            body.setOffhand(null);
        }
    }

    private static void putInInventory(EntityPiglin body, ItemStack stack) {
        ItemStack left = body.addToInventory(stack);
        throwItemsTowardRandomPos(body, Collections.singletonList(left));
    }

    private static void throwItems(EntityPiglin body, List<ItemStack> stacks) {
        Optional<EntityPlayer> player = body.piglinBrain()
            .getMemory(Memory.NEAREST_VISIBLE_PLAYER);
        if (player.isPresent()) {
            throwItemsTowardPos(body, stacks, Vec3.createVectorHelper(player.get().posX, player.get().boundingBox.minY, player.get().posZ));
        } else {
            throwItemsTowardRandomPos(body, stacks);
        }
    }

    private static void throwItemsTowardRandomPos(EntityPiglin body, List<ItemStack> stacks) {
        Vec3 target = RandomPos.landPos((AiMob) body, 4, 2);
        throwItemsTowardPos(
            body,
            stacks,
            target == null ? Vec3.createVectorHelper(body.posX, body.boundingBox.minY, body.posZ) : target);
    }

    /** throwItemsTowardPos: its off hand swung, each thrown a block over the place. */
    private static void throwItemsTowardPos(EntityPiglin body, List<ItemStack> stacks, Vec3 targetPos) {
        boolean any = false;
        for (ItemStack s : stacks) {
            any |= s != null && s.stackSize > 0;
        }
        if (!any) {
            return;
        }
        body.swingOffhand();
        for (ItemStack s : stacks) {
            Behaviors.throwItem(body, s, targetPos.addVector(0.0D, 1.0D, 0.0D));
        }
    }

    /** gameplay/piglin_bartering: one roll of its weighted entries, with their counts and functions. */
    public static List<ItemStack> getBarterResponseItems(EntityLivingBase body) {
        List<Barter> entries = data().bartering;
        int total = 0;
        for (Barter b : entries) {
            if (Refs.stack(b.item, 1) != null) {
                total += b.weight;
            }
        }
        List<ItemStack> out = new ArrayList<>();
        if (total <= 0) {
            return out;
        }
        Random r = body.getRNG();
        int pick = r.nextInt(total);
        for (Barter b : entries) {
            ItemStack s = Refs.stack(b.item, 1);
            if (s == null) {
                continue;
            }
            pick -= b.weight;
            if (pick < 0) {
                s.stackSize = b.min + (b.max > b.min ? r.nextInt(b.max - b.min + 1) : 0);
                if ("soul_speed".equals(b.function)) {
                    s = enchantSoulSpeed(s, r);
                }
                out.add(s);
                break;
            }
        }
        return out;
    }

    /** EnchantRandomlyFunction of soul_speed: a level of 1 to 3 (a book becomes an enchanted book). */
    private static ItemStack enchantSoulSpeed(ItemStack s, Random r) {
        if (SoulSpeed.SOUL_SPEED == null) {
            return s;
        }
        int level = 1 + r.nextInt(SoulSpeed.SOUL_SPEED.getMaxLevel());
        if (s.getItem() == Items.book) {
            ItemStack book = new ItemStack(Items.enchanted_book);
            Items.enchanted_book.addEnchantment(book, new EnchantmentData(SoulSpeed.SOUL_SPEED, level));
            return book;
        }
        s.addEnchantment(SoulSpeed.SOUL_SPEED, level);
        return s;
    }

    /** wantsToDance: one time in 10 (by the game time) after killing a hoglin. */
    private static boolean wantsToDance(EntityPiglin body, EntityLivingBase killedTarget) {
        return killedTarget instanceof EntityHoglin
            && new Random(body.worldObj.getTotalWorldTime()).nextFloat() < PROBABILITY_OF_CELEBRATION_DANCE;
    }

    /** True if the piglin wants to pick up this item. */
    static boolean wantsToPickup(EntityPiglin body, ItemStack stack) {
        if (body.isBaby() && matches(data().ignored_by_babies, stack)) {
            return false;
        }
        if (matches(data().repellent_items, stack)) {
            return false;
        }
        if (isAdmiringDisabled(body) && body.piglinBrain()
            .hasMemoryValue(Memory.ATTACK_TARGET)) {
            return false;
        }
        if (isBarterCurrency(stack)) {
            return isNotHoldingLovedItemInOffHand(body);
        }
        boolean hasSpace = body.canAddToInventory(stack);
        if (stack.getItem() == Items.gold_nugget) {
            return hasSpace;
        }
        if (isFood(stack)) {
            return !hasEatenRecently(body) && hasSpace;
        }
        return !isLovedItem(stack) ? body.canReplaceCurrentItem(stack)
            : isNotHoldingLovedItemInOffHand(body) && hasSpace;
    }

    /** mobInteract: an adult admiring nothing (not disabled) takes a gold ingot from a player's hand. */
    static boolean mobInteract(EntityPiglin body, EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (!canAdmire(body, held)) {
            return false;
        }
        ItemStack taken = held.splitStack(1);
        if (player.capabilities.isCreativeMode) {
            held.stackSize++;
        } else if (held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
        holdInOffhand(body, taken);
        admireGoldItem(body);
        stopWalking(body);
        return true;
    }

    static boolean canAdmire(EntityPiglin body, ItemStack held) {
        return !isAdmiringDisabled(body) && !isAdmiringItem(body) && body.isAdult() && isBarterCurrency(held);
    }

    // ------------------------------------------------------------------ hurt and anger

    /** Reacts to being hurt: drops what it held, flees, retreats or fights back. */
    static void wasHurtBy(EntityPiglin body, EntityLivingBase attacker) {
        if (attacker instanceof EntityPiglin) {
            return;
        }
        if (body.getOffhand() != null) {
            stopHoldingOffHandItem(body, false);
        }
        Brain<EntityPiglin> brain = body.piglinBrain();
        brain.eraseMemory(Memory.CELEBRATE_LOCATION);
        brain.eraseMemory(Memory.DANCING);
        brain.eraseMemory(Memory.ADMIRING_ITEM);
        if (attacker instanceof EntityPlayer) {
            brain.setMemoryWithExpiry(Memory.ADMIRING_DISABLED, Boolean.TRUE, HIT_BY_PLAYER_MEMORY_TIMEOUT);
        }
        Optional<EntityLivingBase> avoid = brain.getMemory(Memory.AVOID_TARGET);
        if (avoid.isPresent() && avoid.get()
            .getClass() != attacker.getClass()) {
            brain.eraseMemory(Memory.AVOID_TARGET);
        }
        if (body.isBaby()) {
            brain.setMemoryWithExpiry(Memory.AVOID_TARGET, attacker, BABY_FLEE_DURATION_AFTER_GETTING_HIT);
            if (Sensor.isEntityAttackableIgnoringLineOfSight(body, attacker)) {
                broadcastAngerTarget(body, attacker);
            }
        } else if (attacker instanceof EntityHoglin && hoglinsOutnumberPiglins(body)) {
            setAvoidTargetAndDontHuntForAWhile(body, attacker);
            broadcastRetreat(body, attacker);
        } else {
            maybeRetaliate(body, attacker);
        }
    }

    /** Gets angry at the attacker together with nearby piglins. */
    static void maybeRetaliate(EntityModPiglin body, EntityLivingBase attacker) {
        if (Brain.of(body)
            .isActive(Activity.AVOID)) {
            return;
        }
        if (!Sensor.isEntityAttackableIgnoringLineOfSight(body, attacker)) {
            return;
        }
        if (Behaviors.isOtherTargetMuchFurtherAwayThanCurrentAttackTarget(body, attacker, 4.0D)) {
            return;
        }
        if (attacker instanceof EntityPlayer && Behaviors.universalAnger(body.worldObj)) {
            setAngerTargetToNearestTargetablePlayerIfFound(body, attacker);
            broadcastUniversalAnger(body);
        } else {
            setAngerTarget(body, attacker);
            broadcastAngerTarget(body, attacker);
        }
    }

    /** broadcastAngerTarget: the adults about get angry at it if nearer than their own (hoglins only by hunters). */
    static void broadcastAngerTarget(EntityModPiglin body, EntityLivingBase target) {
        for (EntityModPiglin piglin : getAdultPiglins(body)) {
            if (target instanceof EntityHoglin && (!piglin.canHunt() || !((EntityHoglin) target).canBeHunted())) {
                continue;
            }
            setAngerTargetIfCloserThanCurrent(piglin, target);
        }
    }

    private static void broadcastUniversalAnger(EntityModPiglin body) {
        for (EntityModPiglin piglin : getAdultPiglins(body)) {
            getNearestVisibleTargetablePlayer(piglin).ifPresent(p -> setAngerTarget(piglin, p));
        }
    }

    /** Gets angry at a target for 600 ticks. */
    static void setAngerTarget(EntityModPiglin body, EntityLivingBase target) {
        if (!Sensor.isEntityAttackableIgnoringLineOfSight(body, target)) {
            return;
        }
        Brain<?> brain = Brain.of(body);
        brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
        brain.setMemoryWithExpiry(Memory.ANGRY_AT, target.getUniqueID(), ANGER_DURATION);
        if (target instanceof EntityHoglin && body.canHunt()) {
            dontKillAnyMoreHoglinsForAWhile(body);
        }
        if (target instanceof EntityPlayer && Behaviors.universalAnger(body.worldObj)) {
            brain.setMemoryWithExpiry(Memory.UNIVERSAL_ANGER, Boolean.TRUE, ANGER_DURATION);
        }
    }

    private static void setAngerTargetToNearestTargetablePlayerIfFound(EntityModPiglin body,
        EntityLivingBase targetIfNoPlayerFound) {
        Optional<EntityPlayer> nearest = getNearestVisibleTargetablePlayer(body);
        setAngerTarget(body, nearest.isPresent() ? nearest.get() : targetIfNoPlayerFound);
    }

    private static void setAngerTargetIfCloserThanCurrent(EntityModPiglin body, EntityLivingBase newTarget) {
        Optional<EntityLivingBase> current = Behaviors.livingFromUuidMemory(body, Memory.ANGRY_AT);
        EntityLivingBase nearest = Behaviors.getNearestTarget(body, current, newTarget);
        if (!current.isPresent() || current.get() != nearest) {
            setAngerTarget(body, nearest);
        }
    }

    private static Optional<EntityPlayer> getNearestVisibleTargetablePlayer(EntityModPiglin body) {
        return Brain.of(body)
            .getMemory(Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
    }

    /** angerNearbyPiglins: the idle piglins within 16 of the player (those that see it, if asked) get angry at it. */
    public static void angerNearbyPiglins(EntityPlayer player, boolean onlyIfTheySeeThePlayer) {
        World level = player.worldObj;
        if (level.isRemote) {
            return;
        }
        @SuppressWarnings("unchecked")
        List<EntityPiglin> nearby = level
            .getEntitiesWithinAABB(EntityPiglin.class, player.boundingBox.expand(PLAYER_ANGER_RANGE, PLAYER_ANGER_RANGE, PLAYER_ANGER_RANGE));
        for (EntityPiglin piglin : nearby) {
            if (!isIdle(piglin) || onlyIfTheySeeThePlayer && !Behaviors.canSee(piglin, player)) {
                continue;
            }
            if (Behaviors.universalAnger(level)) {
                setAngerTargetToNearestTargetablePlayerIfFound(piglin, player);
            } else {
                setAngerTarget(piglin, player);
            }
        }
    }

    // ------------------------------------------------------------------ targets

    private static boolean isNearestValidAttackTarget(EntityPiglin body, EntityLivingBase target) {
        Optional<EntityLivingBase> nearest = findNearestValidAttackTarget(body);
        return nearest.isPresent() && nearest.get() == target;
    }

    /** Picks the nearest valid attack target. */
    static Optional<EntityLivingBase> findNearestValidAttackTarget(EntityPiglin body) {
        Brain<EntityPiglin> brain = body.piglinBrain();
        if (isNearZombified(body)) {
            return Optional.empty();
        }
        Optional<EntityLivingBase> angryAt = Behaviors.livingFromUuidMemory(body, Memory.ANGRY_AT);
        if (angryAt.isPresent() && Sensor.isEntityAttackableIgnoringLineOfSight(body, angryAt.get())) {
            return angryAt;
        }
        if (brain.hasMemoryValue(Memory.UNIVERSAL_ANGER)) {
            Optional<EntityPlayer> player = brain.getMemory(Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
            if (player.isPresent()) {
                return Optional.of(player.get());
            }
        }
        Optional<EntityLivingBase> nemesis = brain.getMemory(Memory.NEAREST_VISIBLE_NEMESIS);
        if (nemesis.isPresent()) {
            return nemesis;
        }
        Optional<EntityPlayer> notGold = brain.getMemory(Memory.NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD);
        return notGold.isPresent() && Sensor.isEntityAttackable(body, notGold.get()) ? Optional.of(notGold.get())
            : Optional.empty();
    }

    /** PiglinBruteAi.findNearestValidAttackTarget: the one it is angry at, the nearest player it may attack, its nemesis. */
    static Optional<EntityLivingBase> findNearestValidBruteAttackTarget(EntityPiglinBrute body) {
        Optional<EntityLivingBase> angryAt = Behaviors.livingFromUuidMemory(body, Memory.ANGRY_AT);
        if (angryAt.isPresent() && Sensor.isEntityAttackableIgnoringLineOfSight(body, angryAt.get())) {
            return angryAt;
        }
        Optional<EntityPlayer> player = body.piglinBrain()
            .getMemory(Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
        return player.isPresent() ? Optional.of(player.get())
            : body.piglinBrain()
                .getMemory(Memory.NEAREST_VISIBLE_NEMESIS);
    }

    static boolean isNearZombified(EntityPiglin body) {
        Optional<EntityLivingBase> zombified = body.piglinBrain()
            .getMemory(Memory.NEAREST_VISIBLE_ZOMBIFIED);
        return zombified.isPresent() && Behaviors.closerThan(body, zombified.get(), DESIRED_DISTANCE_FROM_ZOMBIFIED);
    }

    /** isZombified: a zombified piglin (1.7.10's zombie pigman) or a zoglin. */
    public static boolean isZombified(Entity e) {
        return e instanceof EntityPigZombie || e instanceof EntityZoglin;
    }

    /** isWearingSafeArmor: any armor piece of piglin_safe_armor (golden). */
    public static boolean isWearingSafeArmor(EntityLivingBase e) {
        for (int slot = 1; slot <= 4; slot++) {
            if (matches(data().safe_armor, e.getEquipmentInSlot(slot))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPlayerHoldingLovedItem(EntityLivingBase e) {
        if (!(e instanceof EntityPlayer)) {
            return false;
        }
        EntityPlayer p = (EntityPlayer) e;
        ItemStack off = com.grihail.modernposes.api.ModernHands.offhandEnabled()
            ? com.grihail.modernposes.api.ModernHands.getOffhand(p)
            : null;
        return isLovedItem(p.getHeldItem()) || isLovedItem(off);
    }

    // ------------------------------------------------------------------ fleeing and riding

    private static boolean wantsToStopRiding(EntityPiglin body, Entity ridden) {
        if (!(ridden instanceof net.minecraft.entity.EntityLiving)) {
            return false;
        }
        net.minecraft.entity.EntityLiving mob = (net.minecraft.entity.EntityLiving) ridden;
        return !mob.isChild() || !mob.isEntityAlive()
            || wasHurtRecently(body)
            || wasHurtRecently(mob)
            || mob instanceof EntityPiglin && mob.ridingEntity == null;
    }

    private static boolean wasHurtRecently(EntityLivingBase e) {
        return e instanceof com.futureold.entity.ai.brain.BrainMob
            && Brain.of((net.minecraft.entity.EntityCreature) e)
                .hasMemoryValue(Memory.HURT_BY);
    }

    private static boolean wantsToStopFleeing(EntityPiglin body) {
        Brain<EntityPiglin> brain = body.piglinBrain();
        if (!brain.hasMemoryValue(Memory.AVOID_TARGET)) {
            return true;
        }
        EntityLivingBase avoided = brain.getMemory(Memory.AVOID_TARGET)
            .get();
        if (avoided instanceof EntityHoglin) {
            return !hoglinsOutnumberPiglins(body);
        }
        return isZombified(avoided) && !brain.isMemoryValue(Memory.NEAREST_VISIBLE_ZOMBIFIED, avoided);
    }

    private static boolean hoglinsOutnumberPiglins(EntityPiglin body) {
        int piglinCount = body.piglinBrain()
            .getMemory(Memory.VISIBLE_ADULT_PIGLIN_COUNT)
            .orElse(0) + 1;
        int hoglinCount = body.piglinBrain()
            .getMemory(Memory.VISIBLE_ADULT_HOGLIN_COUNT)
            .orElse(0);
        return hoglinCount > piglinCount;
    }

    private static void broadcastRetreat(EntityPiglin body, EntityLivingBase target) {
        for (EntityLivingBase p : body.piglinBrain()
            .getMemory(Memory.NEAREST_VISIBLE_ADULT_PIGLINS)
            .orElse(Collections.<EntityLivingBase>emptyList())) {
            if (p instanceof EntityPiglin) {
                retreatFromNearestTarget((EntityPiglin) p, target);
            }
        }
    }

    private static void retreatFromNearestTarget(EntityPiglin body, EntityLivingBase newAvoidTarget) {
        Brain<EntityPiglin> brain = body.piglinBrain();
        EntityLivingBase nearest = newAvoidTarget;
        nearest = Behaviors.getNearestTarget(body, brain.getMemory(Memory.AVOID_TARGET), nearest);
        nearest = Behaviors.getNearestTarget(body, brain.getMemory(Memory.ATTACK_TARGET), nearest);
        setAvoidTargetAndDontHuntForAWhile(body, nearest);
    }

    /** setAvoidTargetAndDontHuntForAWhile: no anger, target nor walk; avoiding it 5 to 20 s; no hunting a while. */
    private static void setAvoidTargetAndDontHuntForAWhile(EntityPiglin body, EntityLivingBase target) {
        Brain<EntityPiglin> brain = body.piglinBrain();
        brain.eraseMemory(Memory.ANGRY_AT);
        brain.eraseMemory(Memory.ATTACK_TARGET);
        brain.eraseMemory(Memory.WALK_TARGET);
        brain.setMemoryWithExpiry(Memory.AVOID_TARGET, target, Behaviors.sample(body.getRNG(), 100, 400));
        dontKillAnyMoreHoglinsForAWhile(body);
    }

    static void dontKillAnyMoreHoglinsForAWhile(EntityModPiglin body) {
        Brain.of(body)
            .setMemoryWithExpiry(Memory.HUNTED_RECENTLY, Boolean.TRUE, timeBetweenHunts(body.getRNG()));
    }

    // ------------------------------------------------------------------ small tests

    private static void eat(EntityPiglin body) {
        body.piglinBrain()
            .setMemoryWithExpiry(Memory.ATE_RECENTLY, Boolean.TRUE, EAT_COOLDOWN);
    }

    private static boolean hasEatenRecently(EntityPiglin body) {
        return body.piglinBrain()
            .hasMemoryValue(Memory.ATE_RECENTLY);
    }

    static boolean isIdle(EntityModPiglin body) {
        return Brain.of(body)
            .isActive(Activity.IDLE);
    }

    private static void admireGoldItem(EntityPiglin body) {
        body.piglinBrain()
            .setMemoryWithExpiry(Memory.ADMIRING_ITEM, Boolean.TRUE, ADMIRE_DURATION);
    }

    static boolean isAdmiringItem(EntityPiglin body) {
        return body.piglinBrain()
            .hasMemoryValue(Memory.ADMIRING_ITEM);
    }

    private static boolean isAdmiringDisabled(EntityPiglin body) {
        return body.piglinBrain()
            .hasMemoryValue(Memory.ADMIRING_DISABLED);
    }

    private static boolean isNearRepellent(EntityPiglin body) {
        return body.piglinBrain()
            .hasMemoryValue(Memory.NEAREST_REPELLENT);
    }

    private static boolean seesPlayerHoldingLovedItem(EntityPiglin body) {
        return body.piglinBrain()
            .hasMemoryValue(Memory.NEAREST_PLAYER_HOLDING_WANTED_ITEM);
    }

    private static boolean doesntSeeAnyPlayerHoldingLovedItem(EntityPiglin body) {
        return !seesPlayerHoldingLovedItem(body);
    }

    static boolean isNotHoldingLovedItemInOffHand(EntityPiglin body) {
        return body.getOffhand() == null || !isLovedItem(body.getOffhand());
    }

    private static void stopWalking(EntityPiglin body) {
        body.piglinBrain()
            .eraseMemory(Memory.WALK_TARGET);
        body.ai()
            .navigation
            .stop();
    }

    /** The adult piglins about (NEARBY_ADULT_PIGLINS). */
    private static List<EntityModPiglin> getAdultPiglins(EntityModPiglin body) {
        List<EntityModPiglin> out = new ArrayList<>();
        for (EntityLivingBase e : Brain.of(body)
            .getMemory(Memory.NEARBY_ADULT_PIGLINS)
            .orElse(Collections.<EntityLivingBase>emptyList())) {
            out.add((EntityModPiglin) e);
        }
        return out;
    }

    /** findNearbyAdultPiglins: the adult piglins among the living about. */
    static List<EntityLivingBase> findNearbyAdultPiglins(Brain<?> brain) {
        List<EntityLivingBase> out = new ArrayList<>();
        for (EntityLivingBase e : brain.getMemory(Memory.NEAREST_LIVING_ENTITIES)
            .orElse(Collections.<EntityLivingBase>emptyList())) {
            if (e instanceof EntityModPiglin && ((EntityModPiglin) e).isAdult()) {
                out.add(e);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ sounds

    /** getSoundForCurrentActivity: of its activity (none without one). */
    static String getSoundForCurrentActivity(EntityPiglin body) {
        Optional<Activity> activity = body.piglinBrain()
            .getActiveNonCoreActivity();
        return activity.isPresent() ? getSoundForActivity(body, activity.get()) : null;
    }

    private static String getSoundForActivity(EntityPiglin body, Activity activity) {
        if (activity == Activity.FIGHT) {
            return EntityPiglin.sound("angry");
        } else if (body.isConverting()) {
            return EntityPiglin.sound("retreat");
        } else if (activity == Activity.AVOID && isNearAvoidTarget(body)) {
            return EntityPiglin.sound("retreat");
        } else if (activity == Activity.ADMIRE_ITEM) {
            return EntityPiglin.sound("admiring_item");
        } else if (activity == Activity.CELEBRATE) {
            return EntityPiglin.sound("celebrate");
        } else if (seesPlayerHoldingLovedItem(body)) {
            return EntityPiglin.sound("jealous");
        }
        return isNearRepellent(body) ? EntityPiglin.sound("retreat") : EntityPiglin.sound("ambient");
    }

    private static boolean isNearAvoidTarget(EntityPiglin body) {
        Optional<EntityLivingBase> avoid = body.piglinBrain()
            .getMemory(Memory.AVOID_TARGET);
        return avoid.isPresent() && Behaviors.closerThan(avoid.get(), body, 12.0D);
    }

    // ------------------------------------------------------------------ the brute's activities

    /** PiglinBruteAi.getActivities. */
    static void addBruteActivities(Brain<EntityPiglinBrute> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.LookAtTargetSink<EntityPiglinBrute>(45, 90),
            new Behaviors.MoveToTargetSink<EntityPiglinBrute>(),
            Behaviors.<EntityPiglinBrute>interactWithDoor(),
            Behaviors.<EntityPiglinBrute>stopBeingAngryIfTargetDead());
        brain.addActivity(
            Activity.IDLE,
            10,
            Collections.emptyMap(),
            Brain.none(),
            Behaviors.<EntityPiglinBrute>startAttacking(b -> true, PiglinAi::findNearestValidBruteAttackTarget),
            GateBehavior.<EntityPiglinBrute>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityPiglinBrute>setEntityLookTarget(Behaviors.PLAYER, MAX_LOOK_DIST),
                1,
                Behaviors.<EntityPiglinBrute>setEntityLookTarget(e -> e instanceof EntityPiglin, MAX_LOOK_DIST),
                1,
                Behaviors.<EntityPiglinBrute>setEntityLookTarget(e -> e instanceof EntityPiglinBrute, MAX_LOOK_DIST),
                1,
                Behaviors.<EntityPiglinBrute>setEntityLookTarget(e -> true, MAX_LOOK_DIST),
                1,
                new Behaviors.DoNothing<EntityPiglinBrute>(30, 60),
                1),
            GateBehavior.<EntityPiglinBrute>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityPiglinBrute>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
                2,
                Behaviors.<EntityPiglinBrute>interactWith(
                    e -> e instanceof EntityPiglin,
                    INTERACTION_RANGE,
                    SPEED_MULTIPLIER_WHEN_IDLING,
                    2),
                2,
                Behaviors.<EntityPiglinBrute>interactWith(
                    e -> e instanceof EntityPiglinBrute,
                    INTERACTION_RANGE,
                    SPEED_MULTIPLIER_WHEN_IDLING,
                    2),
                2,
                Behaviors.<EntityPiglinBrute>strollToPoi(Memory.HOME, SPEED_MULTIPLIER_WHEN_IDLING, 2, 100),
                2,
                Behaviors.<EntityPiglinBrute>strollAroundPoi(Memory.HOME, SPEED_MULTIPLIER_WHEN_IDLING, 5),
                2,
                new Behaviors.DoNothing<EntityPiglinBrute>(30, 60),
                1),
            Behaviors.<EntityPiglinBrute>setLookAndInteract(Behaviors.PLAYER, 4));
        brain.addActivity(
            Activity.FIGHT,
            10,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Collections.<Memory<?>>singleton(Memory.ATTACK_TARGET),
            Behaviors.<EntityPiglinBrute>stopAttackingIfTargetInvalid(
                (b, t) -> com.futureold.entity.ai.Goals.canAttack(t),
                (b, t) -> {
                    Optional<EntityLivingBase> n = findNearestValidBruteAttackTarget(b);
                    return !(n.isPresent() && n.get() == t);
                },
                (b, t) -> {},
                true),
            Behaviors.<EntityPiglinBrute>setWalkTargetFromAttackTargetIfTargetOutOfReach(1.0F),
            Behaviors.<EntityPiglinBrute>meleeAttack(MELEE_ATTACK_COOLDOWN));
    }

    /** PiglinBruteAi.initMemories: home where it spawned. */
    static void initBruteMemories(EntityPiglinBrute body) {
        body.piglinBrain()
            .setMemory(
                Memory.HOME,
                new int[] { body.worldObj.provider.dimensionId, MathHelper.floor_double(body.posX),
                    MathHelper.floor_double(body.posY), MathHelper.floor_double(body.posZ) });
    }

    /** PiglinBruteAi.updateActivity: fight or idle (its angry sound on fighting), aggressive with a target. */
    static void updateBruteActivity(EntityPiglinBrute body) {
        Brain<EntityPiglinBrute> brain = body.piglinBrain();
        Activity oldActivity = brain.getActiveNonCoreActivity()
            .orElse(null);
        brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.IDLE));
        Activity newActivity = brain.getActiveNonCoreActivity()
            .orElse(null);
        if (oldActivity != newActivity) {
            playBruteActivitySound(body);
        }
        body.setAggressive(brain.hasMemoryValue(Memory.ATTACK_TARGET));
    }

    /** maybePlayActivitySound: 0.0125 a tick. */
    static void maybePlayBruteActivitySound(EntityPiglinBrute body) {
        if (body.worldObj.rand.nextFloat() < 0.0125F) {
            playBruteActivitySound(body);
        }
    }

    private static void playBruteActivitySound(EntityPiglinBrute body) {
        if (body.piglinBrain()
            .isActive(Activity.FIGHT)) {
            body.makeSound(EntityPiglinBrute.sound("angry"));
        }
    }

    // ------------------------------------------------------------------ sensors

    /** findNearestRepellent: the nearest repellent within 8 across and 4 up and down (a soul campfire only lit). */
    private static int[] findNearestRepellent(World level, Entity body) {
        int bx = MathHelper.floor_double(body.posX);
        int by = MathHelper.floor_double(body.posY);
        int bz = MathHelper.floor_double(body.posZ);
        Data d = data();
        for (int[] o : ManhattanBox.offsets(
            REPELLENT_DETECTION_RANGE_HORIZONTAL,
            REPELLENT_DETECTION_RANGE_VERTICAL,
            REPELLENT_DETECTION_RANGE_HORIZONTAL)) {
            int x = bx + o[0], y = by + o[1], z = bz + o[2];
            if (level.isAirBlock(x, y, z) || !ModBlocks.isAnyBlock(d.repellent_blocks, level, x, y, z)) {
                continue;
            }
            if (d.soul_campfire != null && ModBlocks.isAnyBlock(Collections.singletonList(d.soul_campfire), level, x, y, z)
                && !BlockCampfire.isLit(level, x, y, z)) {
                continue;
            }
            return new int[] { x, y, z };
        }
        return null;
    }

    /** A nemesis of the piglins: a wither skeleton (1.7.10's skeleton of type 1) or the wither. */
    static boolean isNemesis(EntityLivingBase e) {
        return e instanceof EntitySkeleton && ((EntitySkeleton) e).getSkeletonType() == 1 || e instanceof EntityWither;
    }

    /** Piglin sensor: repellents, hoglins, piglins, players and nemesis nearby. */
    public static final class SpecificSensor extends Sensor<EntityPiglin> {

        @Override
        public Set<Memory<?>> requires() {
            return new HashSet<>(
                Arrays.<Memory<?>>asList(
                    Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                    Memory.NEAREST_LIVING_ENTITIES,
                    Memory.NEAREST_VISIBLE_NEMESIS,
                    Memory.NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD,
                    Memory.NEAREST_PLAYER_HOLDING_WANTED_ITEM,
                    Memory.NEAREST_VISIBLE_HUNTABLE_HOGLIN,
                    Memory.NEAREST_VISIBLE_BABY_HOGLIN,
                    Memory.NEAREST_VISIBLE_ADULT_PIGLINS,
                    Memory.NEARBY_ADULT_PIGLINS,
                    Memory.VISIBLE_ADULT_PIGLIN_COUNT,
                    Memory.VISIBLE_ADULT_HOGLIN_COUNT,
                    Memory.NEAREST_REPELLENT,
                    Memory.NEAREST_VISIBLE_ZOMBIFIED));
        }

        @Override
        protected void doTick(World level, EntityPiglin body) {
            Brain<?> brain = Brain.of(body);
            brain.setMemory(Memory.NEAREST_REPELLENT, Optional.ofNullable(findNearestRepellent(level, body)));
            EntityLivingBase nemesis = null;
            EntityLivingBase huntableHoglin = null;
            EntityLivingBase babyHoglin = null;
            EntityLivingBase zombified = null;
            EntityPlayer playerNotWearingGold = null;
            EntityPlayer playerHoldingWantedItem = null;
            int visibleAdultHoglinCount = 0;
            List<EntityLivingBase> visibleAdultPiglins = new ArrayList<>();
            NearestVisibleLivingEntities visible = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                .orElse(null);
            if (visible != null) {
                for (EntityLivingBase entity : visible.findAll(e -> true)) {
                    if (entity instanceof EntityHoglin) {
                        EntityHoglin hoglin = (EntityHoglin) entity;
                        if (hoglin.isChild() && babyHoglin == null) {
                            babyHoglin = hoglin;
                        } else if (hoglin.isAdult()) {
                            visibleAdultHoglinCount++;
                            if (huntableHoglin == null && hoglin.canBeHunted()) {
                                huntableHoglin = hoglin;
                            }
                        }
                    } else if (entity instanceof EntityPiglinBrute) {
                        visibleAdultPiglins.add(entity);
                    } else if (entity instanceof EntityPiglin) {
                        EntityPiglin piglin = (EntityPiglin) entity;
                        if (piglin.isAdult()) {
                            visibleAdultPiglins.add(piglin);
                        }
                    } else if (entity instanceof EntityPlayer) {
                        EntityPlayer player = (EntityPlayer) entity;
                        if (playerNotWearingGold == null && !isWearingSafeArmor(player)
                            && com.futureold.entity.ai.Goals.canAttack(player)) {
                            playerNotWearingGold = player;
                        }
                        if (playerHoldingWantedItem == null && isPlayerHoldingLovedItem(player)) {
                            playerHoldingWantedItem = player;
                        }
                    } else if (nemesis == null && isNemesis(entity)) {
                        nemesis = entity;
                    } else if (zombified == null && isZombified(entity)) {
                        zombified = entity;
                    }
                }
            }
            brain.setMemory(Memory.NEAREST_VISIBLE_NEMESIS, Optional.ofNullable(nemesis));
            brain.setMemory(Memory.NEAREST_VISIBLE_HUNTABLE_HOGLIN, Optional.ofNullable(huntableHoglin));
            brain.setMemory(Memory.NEAREST_VISIBLE_BABY_HOGLIN, Optional.ofNullable(babyHoglin));
            brain.setMemory(Memory.NEAREST_VISIBLE_ZOMBIFIED, Optional.ofNullable(zombified));
            brain.setMemory(Memory.NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD, Optional.ofNullable(playerNotWearingGold));
            brain.setMemory(Memory.NEAREST_PLAYER_HOLDING_WANTED_ITEM, Optional.ofNullable(playerHoldingWantedItem));
            brain.setMemory(Memory.NEARBY_ADULT_PIGLINS, findNearbyAdultPiglins(brain));
            brain.setMemory(Memory.NEAREST_VISIBLE_ADULT_PIGLINS, visibleAdultPiglins);
            brain.setMemory(Memory.VISIBLE_ADULT_PIGLIN_COUNT, visibleAdultPiglins.size());
            brain.setMemory(Memory.VISIBLE_ADULT_HOGLIN_COUNT, visibleAdultHoglinCount);
        }
    }

    /** PiglinBruteSpecificSensor: the nearest nemesis it sees, the adult piglins about. */
    public static final class BruteSpecificSensor extends Sensor<EntityPiglinBrute> {

        @Override
        public Set<Memory<?>> requires() {
            return new HashSet<>(
                Arrays.<Memory<?>>asList(
                    Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
                    Memory.NEAREST_VISIBLE_NEMESIS,
                    Memory.NEARBY_ADULT_PIGLINS));
        }

        @Override
        protected void doTick(World level, EntityPiglinBrute body) {
            Brain<?> brain = Brain.of(body);
            Optional<NearestVisibleLivingEntities> visible = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES);
            brain.setMemory(
                Memory.NEAREST_VISIBLE_NEMESIS,
                visible.isPresent() ? visible.get()
                    .findClosest(PiglinAi::isNemesis) : Optional.<EntityLivingBase>empty());
            brain.setMemory(Memory.NEARBY_ADULT_PIGLINS, findNearbyAdultPiglins(brain));
        }
    }

    // ------------------------------------------------------------------ events

    /** Breaking guarded blocks angers piglins; wither skeletons attack piglins. */
    public static final class Events {

        @SubscribeEvent
        public void onBreak(BlockEvent.BreakEvent event) {
            if (event.getPlayer() != null && !event.world.isRemote
                && ModBlocks.isAnyBlock(data().guarded, event.world, event.x, event.y, event.z)) {
                angerNearbyPiglins(event.getPlayer(), false);
            }
        }

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (event.world.isRemote || !(event.entity instanceof EntitySkeleton)) {
                return;
            }
            EntitySkeleton skeleton = (EntitySkeleton) event.entity;
            skeleton.targetTasks.addTask(
                3,
                new EntityAINearestAttackableTarget(
                    skeleton,
                    EntityModPiglin.class,
                    0,
                    true,
                    false,
                    e -> skeleton.getSkeletonType() == 1));
        }
    }
}
