package com.futureold.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockCrops;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemDye;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;

import com.futureold.content.Refs;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.BehaviorControl;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.NearestVisibleLivingEntities;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.PositionTracker;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.entity.ai.brain.WalkTarget;
import com.futureold.trade.MerchantOffer;
import com.futureold.trade.Trades;

/** Villager brain: schedule, job site, bed, bell, work, breeding, gossip and raid behavior. */
public final class VillagerAi {

    static final float SPEED = 0.5F;
    private static final Memory.Status PRESENT = Memory.Status.VALUE_PRESENT;
    private static final Memory.Status ABSENT = Memory.Status.VALUE_ABSENT;
    private static final Memory.Status REGISTERED = Memory.Status.REGISTERED;

    private VillagerAi() {}

    private static Brain<EntityVillager> brain(EntityVillager v) {
        return Brain.of(v);
    }

    private static MobAi ai(EntityCreature v) {
        return ((AiMob) v).ai();
    }

    // ------------------------------------------------------------------ places

    /** GlobalPos.of(level.dimension(), pos). */
    static int[] global(World world, int x, int y, int z) {
        return new int[] { world.provider.dimensionId, x, y, z };
    }

    static boolean sameDimension(World world, int[] g) {
        return g[0] == world.provider.dimensionId;
    }

    /** BlockPos.closerToCenterThan(body.position(), d) of a global place. */
    static boolean closerToCenterThan(int[] g, EntityLivingBase body, double d) {
        double dx = g[1] + 0.5D - body.posX;
        double dy = g[2] + 0.5D - body.posY;
        double dz = g[3] + 0.5D - body.posZ;
        return dx * dx + dy * dy + dz * dz < d * d;
    }

    static int bx(EntityLivingBase e) {
        return MathHelper.floor_double(e.posX);
    }

    static int by(EntityLivingBase e) {
        return MathHelper.floor_double(e.posY);
    }

    static int bz(EntityLivingBase e) {
        return MathHelper.floor_double(e.posZ);
    }

    /** heldJobSite of its profession. */
    static IntPredicate heldJobSite(EntityVillager v) {
        int p = Villagers.profession(v);
        return t -> Pois.isJobSite(t) && t == p && !Trades.profession(p).job_sites.isEmpty();
    }

    /** acquirableJobSite: the unemployed's any job site, a nitwit's none, others' their own. */
    static IntPredicate acquirableJobSite(EntityVillager v) {
        String id = Villagers.professionId(v);
        if ("none".equals(id)) {
            return t -> Pois.isJobSite(t) && !Trades.profession(t).job_sites.isEmpty();
        }
        return heldJobSite(v);
    }

    /** releasePoi of a memory: its ticket back (if the place there is of the memory's kind). */
    static void releasePoi(EntityVillager v, Memory<int[]> memory) {
        Optional<int[]> g = brain(v).getMemory(memory);
        if (!g.isPresent() || !sameDimension(v.worldObj, g.get())) {
            return;
        }
        int[] p = g.get();
        Pois.Poi poi = Pois.get(v.worldObj, p[1], p[2], p[3]);
        if (poi == null) {
            return;
        }
        boolean matches;
        if (memory == Memory.HOME) {
            matches = poi.type == Pois.HOME;
        } else if (memory == Memory.MEETING_POINT) {
            matches = poi.type == Pois.MEETING;
        } else if (memory == Memory.JOB_SITE) {
            matches = heldJobSite(v).test(poi.type);
        } else {
            matches = Pois.isJobSite(poi.type) && !Trades.profession(poi.type).job_sites.isEmpty();
        }
        if (matches) {
            Pois.release(v.worldObj, p[1], p[2], p[3]);
        }
    }

    /** releaseAllPois. */
    static void releaseAllPois(EntityVillager v) {
        releasePoi(v, Memory.HOME);
        releasePoi(v, Memory.JOB_SITE);
        releasePoi(v, Memory.POTENTIAL_JOB_SITE);
        releasePoi(v, Memory.MEETING_POINT);
    }

    /** AcquirePoi.findPathToPois: a path to the nearest it reaches, within the farthest valid range. */
    static Path findPathToPois(EntityVillager body, List<Pois.Poi> pois) {
        if (pois.isEmpty()) {
            return null;
        }
        Set<ChunkCoordinates> targets = new HashSet<>();
        int maxRange = 1;
        for (Pois.Poi p : pois) {
            maxRange = Math.max(maxRange, Pois.validRange(p.type));
            targets.add(new ChunkCoordinates(p.x, p.y, p.z));
        }
        return ai(body).navigation.createPathToAny(targets, maxRange);
    }

    // ------------------------------------------------------------------ the brain

    /** Villager.BRAIN_PROVIDER: its sensors, memories and activities (a baby plays where an adult works). */
    static Brain<EntityVillager> makeBrain(EntityVillager v) {
        List<Sensor<? super EntityVillager>> sensors = new ArrayList<>();
        sensors.add(new Sensor.NearestLivingEntities<>());
        sensors.add(new Sensor.Players<>());
        sensors.add(new Sensor.NearestItems<>());
        sensors.add(new NearestBed());
        sensors.add(new Sensor.HurtBy<>());
        sensors.add(new Hostiles());
        sensors.add(new Babies());
        sensors.add(new SecondaryPois());
        sensors.add(new Golems());
        Brain<EntityVillager> brain = new Brain<>(v.worldObj, sensors);
        brain.registerMemories(
            Memory.HOME,
            Memory.JOB_SITE,
            Memory.POTENTIAL_JOB_SITE,
            Memory.MEETING_POINT,
            Memory.NEAREST_LIVING_ENTITIES,
            Memory.NEAREST_VISIBLE_LIVING_ENTITIES,
            Memory.VISIBLE_VILLAGER_BABIES,
            Memory.NEAREST_PLAYERS,
            Memory.NEAREST_VISIBLE_PLAYER,
            Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYER,
            Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYERS,
            Memory.NEAREST_VISIBLE_WANTED_ITEM,
            Memory.ITEM_PICKUP_COOLDOWN_TICKS,
            Memory.WALK_TARGET,
            Memory.LOOK_TARGET,
            Memory.INTERACTION_TARGET,
            Memory.BREED_TARGET,
            Memory.PATH,
            Memory.DOORS_TO_CLOSE,
            Memory.NEAREST_BED,
            Memory.HURT_BY,
            Memory.HURT_BY_ENTITY,
            Memory.NEAREST_HOSTILE,
            Memory.SECONDARY_JOB_SITE,
            Memory.HIDING_PLACE,
            Memory.HEARD_BELL_TIME,
            Memory.CANT_REACH_WALK_TARGET_SINCE,
            Memory.LAST_SLEPT,
            Memory.LAST_WOKEN,
            Memory.LAST_WORKED_AT_POI,
            Memory.GOLEM_DETECTED_RECENTLY);
        int profession = Villagers.profession(v);
        if (v.isChild()) {
            brain.addActivity(Activity.PLAY, Collections.emptyMap(), Brain.none(), playPackage());
        } else {
            brain.addActivity(
                Activity.WORK,
                Behaviors.mem(Memory.JOB_SITE, PRESENT),
                Brain.none(),
                workPackage(v, profession));
        }
        brain.addActivity(Activity.CORE, Collections.emptyMap(), Brain.none(), corePackage(v));
        brain.addActivity(Activity.MEET, Behaviors.mem(Memory.MEETING_POINT, PRESENT), Brain.none(), meetPackage());
        brain.addActivity(Activity.REST, Collections.emptyMap(), Brain.none(), restPackage());
        brain.addActivity(Activity.IDLE, Collections.emptyMap(), Brain.none(), idlePackage());
        brain.addActivity(Activity.PANIC, Collections.emptyMap(), Brain.none(), panicPackage());
        brain.addActivity(Activity.HIDE, Collections.emptyMap(), Brain.none(), hidePackage());
        brain.addActivity(Activity.PRE_RAID, Collections.emptyMap(), Brain.none(), preRaidPackage());
        brain.addActivity(Activity.RAID, Collections.emptyMap(), Brain.none(), raidPackage());
        brain.setCoreActivities(Collections.singleton(Activity.CORE));
        brain.setDefaultActivity(Activity.IDLE);
        brain.useDefaultActivity();
        return brain;
    }

    /** registerBrainGoals: the schedule's activity now. */
    static void startSchedule(EntityVillager v) {
        Villagers.state(v).lastScheduleUpdate = Long.MIN_VALUE / 2;
        updateActivityFromSchedule(v);
    }

    /** VILLAGER_ACTIVITY and BABY_VILLAGER_ACTIVITY (timeline villager_schedule) at the day's time. */
    static Activity scheduled(EntityVillager v) {
        long t = v.worldObj.getWorldTime() % 24000L;
        if (v.isChild()) {
            if (t < 10L) {
                return Activity.REST;
            }
            return t < 3000L ? Activity.IDLE
                : t < 6000L ? Activity.PLAY : t < 10000L ? Activity.IDLE : t < 12000L ? Activity.PLAY : Activity.REST;
        }
        if (t < 10L) {
            return Activity.REST;
        }
        return t < 2000L ? Activity.IDLE
            : t < 9000L ? Activity.WORK : t < 11000L ? Activity.MEET : t < 12000L ? Activity.IDLE : Activity.REST;
    }

    /** Brain.updateActivityFromSchedule: at most once a second, the scheduled activity if its memories allow. */
    static void updateActivityFromSchedule(EntityVillager v) {
        Villagers.State s = Villagers.state(v);
        long time = v.worldObj.getTotalWorldTime();
        if (time - s.lastScheduleUpdate > 20L) {
            s.lastScheduleUpdate = time;
            Activity a = scheduled(v);
            if (!brain(v).isActive(a)) {
                brain(v).setActiveActivityIfPossible(a);
            }
        }
    }

    /** UpdateActivityFromSchedule. */
    private static OneShot<EntityVillager> updateActivityFromSchedule() {
        return OneShot.create(Collections.emptyMap(), (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
            updateActivityFromSchedule(body);
            return true;
        });
    }

    // ------------------------------------------------------------------ packages

    private static Object[] corePackage(EntityVillager v) {
        return new Object[] { 0, new Behaviors.Swim<EntityVillager>(0.8F), 0, Behaviors.<EntityVillager>interactWithDoor(),
            0, new Behaviors.LookAtTargetSink<EntityVillager>(45, 90), 0, new PanicTrigger(), 0, wakeUp(), 0,
            reactToBell(), 0, setRaidStatus(), 0, validateNearbyPoi(VillagerAi::heldJobSite, Memory.JOB_SITE), 0,
            validateNearbyPoi(VillagerAi::acquirableJobSite, Memory.POTENTIAL_JOB_SITE), 1,
            new Behaviors.MoveToTargetSink<EntityVillager>(), 2, poiCompetitorScan(), 3,
            new LookAndFollowTradingPlayerSink(SPEED), 5,
            Behaviors.<EntityVillager>goToWantedItem(b -> true, SPEED, false, 4), 6,
            acquirePoi(VillagerAi::acquirableJobSite, Memory.JOB_SITE, Memory.POTENTIAL_JOB_SITE, true, null, null), 7,
            new GoToPotentialJobSite(SPEED), 8, yieldJobSite(SPEED), 10,
            acquirePoi(b -> t -> t == Pois.HOME, Memory.HOME, Memory.HOME, false, (byte) 14, VillagerAi::validateBedPoi),
            10, acquirePoi(b -> t -> t == Pois.MEETING, Memory.MEETING_POINT, Memory.MEETING_POINT, true, (byte) 14, null),
            10, assignProfessionFromJobSite(), 10, resetProfession() };
    }

    /** validateBedPoi: a bed villagers sleep on, not occupied. */
    private static boolean validateBedPoi(World world, Pois.Poi p) {
        return world.getBlock(p.x, p.y, p.z) instanceof BlockBed && !bedOccupied(world, p.x, p.y, p.z);
    }

    /** Whether a bed is occupied; a bed occupied by no one sleeping is freed first. */
    @SuppressWarnings("unchecked")
    static boolean bedOccupied(World level, int x, int y, int z) {
        if (!(level.getBlock(x, y, z) instanceof BlockBed) || !BlockBed.func_149976_c(level.getBlockMetadata(x, y, z))) {
            return false;
        }
        for (EntityVillager v : (List<EntityVillager>) level.getEntitiesWithinAABB(
            EntityVillager.class,
            net.minecraft.util.AxisAlignedBB.getBoundingBox(x - 2, y - 2, z - 2, x + 3, y + 3, z + 3))) {
            int[] p = Villagers.sleepingPos(v);
            if (p != null && p[0] == x && p[1] == y && p[2] == z) {
                return true;
            }
        }
        for (EntityPlayer p : (List<EntityPlayer>) level.playerEntities) {
            ChunkCoordinates c = p.playerLocation;
            if (p.isPlayerSleeping() && c != null && c.posX == x && c.posY == y && c.posZ == z) {
                return true;
            }
        }
        BlockBed.func_149979_a(level, x, y, z, false);
        return false;
    }

    private static Object[] workPackage(EntityVillager v, int profession) {
        boolean farmer = "farmer".equals(Trades.profession(profession).id);
        return new Object[] { 5, minimalLook(), 5,
            GateBehavior.<EntityVillager>runOne(
                Collections.emptyMap(),
                new WorkAtPoi(farmer),
                7,
                Behaviors.<EntityVillager>strollAroundPoi(Memory.JOB_SITE, 0.4F, 4),
                2,
                Behaviors.<EntityVillager>strollToPoi(Memory.JOB_SITE, 0.4F, 1, 10),
                5,
                strollToPoiList(Memory.SECONDARY_JOB_SITE, SPEED, 1, 6, Memory.JOB_SITE),
                5,
                new HarvestFarmland(),
                farmer ? 2 : 5,
                new UseBonemeal(),
                farmer ? 4 : 7),
            10, new ShowTradesToPlayer(400, 1600), 10, Behaviors.<EntityVillager>setLookAndInteract(Behaviors.PLAYER, 4), 2,
            setWalkTargetFromBlockMemory(Memory.JOB_SITE, SPEED, 9, 100, 1200), 3, new GiveGiftToHero(100), 99,
            updateActivityFromSchedule() };
    }

    private static Object[] playPackage() {
        return new Object[] { 0, new Behaviors.MoveToTargetSink<EntityVillager>(80, 120), 5, fullLook(), 5,
            playTagWithOtherKids(), 5,
            GateBehavior.<EntityVillager>runOne(
                Behaviors.mem(Memory.VISIBLE_VILLAGER_BABIES, ABSENT),
                interactWith(VillagerAi::isVillager, 8, b -> true, t -> true, Memory.INTERACTION_TARGET, SPEED, 2),
                2,
                interactWith(VillagerAi::isCat, 8, b -> true, t -> true, Memory.INTERACTION_TARGET, SPEED, 2),
                1,
                villageBoundRandomStroll(SPEED, 10, 7),
                1,
                Behaviors.<EntityVillager>setWalkTargetFromLookTarget(SPEED, 2),
                1,
                new JumpOnBed(SPEED),
                2,
                new Behaviors.DoNothing<EntityVillager>(20, 40),
                2),
            99, updateActivityFromSchedule() };
    }

    private static Object[] restPackage() {
        return new Object[] { 2, setWalkTargetFromBlockMemory(Memory.HOME, SPEED, 1, 150, 1200), 3,
            validateNearbyPoi(b -> t -> t == Pois.HOME, Memory.HOME), 3, new SleepInBed(), 5,
            GateBehavior.<EntityVillager>runOne(
                Behaviors.mem(Memory.HOME, ABSENT),
                setClosestHomeAsWalkTarget(SPEED),
                1,
                insideBrownianWalk(SPEED),
                4,
                goToClosestVillage(SPEED, 4),
                2,
                new Behaviors.DoNothing<EntityVillager>(20, 40),
                2),
            5, minimalLook(), 99, updateActivityFromSchedule() };
    }

    private static Object[] meetPackage() {
        return new Object[] { 2,
            Behaviors.<EntityVillager>triggerOneShuffled(
                Behaviors.<EntityVillager>strollAroundPoi(Memory.MEETING_POINT, 0.4F, 40),
                2,
                socializeAtBell(),
                2),
            10, new ShowTradesToPlayer(400, 1600), 10, Behaviors.<EntityVillager>setLookAndInteract(Behaviors.PLAYER, 4), 2,
            setWalkTargetFromBlockMemory(Memory.MEETING_POINT, SPEED, 6, 100, 200), 3, new GiveGiftToHero(100), 3,
            validateNearbyPoi(b -> t -> t == Pois.MEETING, Memory.MEETING_POINT), 3,
            new GateBehavior<EntityVillager>(
                Collections.emptyMap(),
                Collections.<Memory<?>>singleton(Memory.INTERACTION_TARGET),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.RUN_ONE,
                new TradeWithVillager(),
                1),
            5, fullLook(), 99, updateActivityFromSchedule() };
    }

    private static Object[] idlePackage() {
        return new Object[] { 2,
            GateBehavior.<EntityVillager>runOne(
                Collections.emptyMap(),
                interactWith(VillagerAi::isVillager, 8, b -> true, t -> true, Memory.INTERACTION_TARGET, SPEED, 2),
                2,
                interactWith(
                    VillagerAi::isVillager,
                    8,
                    b -> Villagers.canBreed((EntityVillager) b),
                    t -> Villagers.canBreed((EntityVillager) t),
                    Memory.BREED_TARGET,
                    SPEED,
                    2),
                1,
                interactWith(VillagerAi::isCat, 8, b -> true, t -> true, Memory.INTERACTION_TARGET, SPEED, 2),
                1,
                villageBoundRandomStroll(SPEED, 10, 7),
                1,
                Behaviors.<EntityVillager>setWalkTargetFromLookTarget(SPEED, 2),
                1,
                new JumpOnBed(SPEED),
                1,
                new Behaviors.DoNothing<EntityVillager>(30, 60),
                1),
            3, new GiveGiftToHero(100), 3, Behaviors.<EntityVillager>setLookAndInteract(Behaviors.PLAYER, 4), 3,
            new ShowTradesToPlayer(400, 1600), 3,
            new GateBehavior<EntityVillager>(
                Collections.emptyMap(),
                Collections.<Memory<?>>singleton(Memory.INTERACTION_TARGET),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.RUN_ONE,
                new TradeWithVillager(),
                1),
            3,
            new GateBehavior<EntityVillager>(
                Collections.emptyMap(),
                Collections.<Memory<?>>singleton(Memory.BREED_TARGET),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.RUN_ONE,
                new VillagerMakeLove(),
                1),
            5, fullLook(), 99, updateActivityFromSchedule() };
    }

    private static Object[] panicPackage() {
        float runaway = SPEED * 1.5F;
        return new Object[] { 0, calmDown(), 1,
            Behaviors.<EntityVillager, EntityLivingBase>setWalkTargetAwayFromEntity(Memory.NEAREST_HOSTILE, runaway, 6, false), 1,
            Behaviors.<EntityVillager, EntityLivingBase>setWalkTargetAwayFromEntity(Memory.HURT_BY_ENTITY, runaway, 6, false), 3,
            villageBoundRandomStroll(runaway, 2, 2), 5, minimalLook() };
    }

    private static Object[] hidePackage() {
        return new Object[] { 0, setHiddenState(15, 3), 1, locateHidingPlace(32, SPEED * 1.25F, 2), 5,
            minimalLook() };
    }

    private static boolean isVillager(EntityLivingBase e) {
        return e instanceof EntityVillager;
    }

    private static boolean isCat(EntityLivingBase e) {
        return e instanceof EntityCat;
    }

    /** getFullLookBehavior: cats 8, villagers 2, players 2, creatures, water creatures, axolotls, the dark's and fish 1. */
    private static BehaviorControl<EntityVillager> fullLook() {
        return GateBehavior.<EntityVillager>runOne(
            Collections.emptyMap(),
            Behaviors.<EntityVillager>setEntityLookTarget(VillagerAi::isCat, 8.0F),
            8,
            Behaviors.<EntityVillager>setEntityLookTarget(VillagerAi::isVillager, 8.0F),
            2,
            Behaviors.<EntityVillager>setEntityLookTarget(Behaviors.PLAYER, 8.0F),
            2,
            Behaviors.<EntityVillager>setEntityLookTarget(
                e -> e.isCreatureType(EnumCreatureType.creature, false) && !(e instanceof EntityAxolotl),
                8.0F),
            1,
            Behaviors.<EntityVillager>setEntityLookTarget(
                e -> e.isCreatureType(EnumCreatureType.waterCreature, false) && !(e instanceof EntityModFish)
                    && !(e instanceof EntityGlowSquid),
                8.0F),
            1,
            Behaviors.<EntityVillager>setEntityLookTarget(e -> e instanceof EntityAxolotl, 8.0F),
            1,
            Behaviors.<EntityVillager>setEntityLookTarget(e -> e instanceof EntityGlowSquid, 8.0F),
            1,
            Behaviors.<EntityVillager>setEntityLookTarget(e -> e instanceof EntityModFish, 8.0F),
            1,
            Behaviors.<EntityVillager>setEntityLookTarget(e -> e.isCreatureType(EnumCreatureType.monster, false), 8.0F),
            1,
            new Behaviors.DoNothing<EntityVillager>(30, 60),
            2);
    }

    private static BehaviorControl<EntityVillager> minimalLook() {
        return GateBehavior.<EntityVillager>runOne(
            Collections.emptyMap(),
            Behaviors.<EntityVillager>setEntityLookTarget(VillagerAi::isVillager, 8.0F),
            2,
            Behaviors.<EntityVillager>setEntityLookTarget(Behaviors.PLAYER, 8.0F),
            2,
            new Behaviors.DoNothing<EntityVillager>(30, 60),
            8);
    }

    // ------------------------------------------------------------------ sensors

    /** NearestBedSensor: a baby's nearest bed it reaches (5 tried at a time, each again after 40 ticks). */
    static final class NearestBed extends Sensor<EntityVillager> {

        private final Map<Long, Long> batchCache = new HashMap<>();
        private int triedCount;
        private long lastUpdate;

        NearestBed() {
            super(20);
        }

        @Override
        public Set<Memory<?>> requires() {
            return Collections.<Memory<?>>singleton(Memory.NEAREST_BED);
        }

        @Override
        protected void doTick(World level, EntityVillager body) {
            if (!body.isChild()) {
                return;
            }
            this.triedCount = 0;
            this.lastUpdate = level.getTotalWorldTime() + level.rand.nextInt(20);
            List<Pois.Poi> pois = new ArrayList<>();
            for (Pois.Poi p : Pois.inRange(level, bx(body), by(body), bz(body), 48, t -> t == Pois.HOME, Pois.Occupancy.ANY)) {
                long key = posKey(p.x, p.y, p.z);
                if (this.batchCache.containsKey(key)) {
                    continue;
                }
                if (++this.triedCount >= 5) {
                    break;
                }
                this.batchCache.put(key, this.lastUpdate + 40L);
                pois.add(p);
            }
            Path path = findPathToPois(body, pois);
            if (path != null && path.canReach()) {
                ChunkCoordinates t = path.getTarget();
                if (Pois.get(level, t.posX, t.posY, t.posZ) != null) {
                    Brain.of(body)
                        .setMemory(Memory.NEAREST_BED, new int[] { t.posX, t.posY, t.posZ });
                }
            } else if (this.triedCount < 5) {
                this.batchCache.entrySet()
                    .removeIf(e -> e.getValue() < this.lastUpdate);
            }
        }
    }

    static long posKey(int x, int y, int z) {
        return (long) x << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }

    /** Finds the nearest visible hostile within its scare distance. */
    static final class Hostiles extends Sensor.NearestVisibleLivingEntity<EntityVillager> {

        static float distance(EntityLivingBase e) {
            if (e instanceof EntityPillager) {
                return 15.0F;
            }
            if (e instanceof EntityEvoker || e instanceof EntityRavager) {
                return 12.0F;
            }
            if (e instanceof EntityZoglin || e instanceof EntityVindicator) {
                return 10.0F;
            }
            if (e instanceof EntityVex || e instanceof EntityDrowned || e instanceof EntityHusk || e instanceof EntityFrostbite
                || e instanceof EntityZombieVillager || e instanceof EntityZombie && !(e instanceof EntityPigZombie)) {
                return 8.0F;
            }
            return 0.0F;
        }

        @Override
        protected boolean isMatchingEntity(EntityVillager body, EntityLivingBase mob) {
            float d = distance(mob);
            return d > 0.0F && mob.getDistanceSqToEntity(body) <= d * d;
        }

        @Override
        protected Memory<EntityLivingBase> getMemoryToSet() {
            return Memory.NEAREST_HOSTILE;
        }
    }

    /** VillagerBabiesSensor: the visible baby villagers. */
    static final class Babies extends Sensor<EntityVillager> {

        @Override
        public Set<Memory<?>> requires() {
            return Collections.<Memory<?>>singleton(Memory.VISIBLE_VILLAGER_BABIES);
        }

        @Override
        protected void doTick(World level, EntityVillager body) {
            Optional<NearestVisibleLivingEntities> visible = Brain.of(body)
                .getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES);
            List<EntityLivingBase> babies = visible.isPresent()
                ? visible.get()
                    .findAll(e -> e instanceof EntityVillager && e.isChild())
                : Collections.<EntityLivingBase>emptyList();
            Brain.of(body)
                .setMemory(Memory.VISIBLE_VILLAGER_BABIES, babies);
        }
    }

    /** SecondaryPoiSensor: every 40 ticks the profession's secondary places within 4 (2 up and down): farmland. */
    static final class SecondaryPois extends Sensor<EntityVillager> {

        SecondaryPois() {
            super(40);
        }

        @Override
        public Set<Memory<?>> requires() {
            return Collections.<Memory<?>>singleton(Memory.SECONDARY_JOB_SITE);
        }

        @Override
        protected void doTick(World level, EntityVillager body) {
            List<int[]> sites = new ArrayList<>();
            String farmland = Villagers.data().farmland;
            if ("farmer".equals(Villagers.professionId(body)) && farmland != null) {
                Block f = Refs.block(farmland);
                int cx = bx(body), cy = by(body), cz = bz(body);
                for (int x = -4; x <= 4; x++) {
                    for (int y = -2; y <= 2; y++) {
                        for (int z = -4; z <= 4; z++) {
                            if (level.getBlock(cx + x, cy + y, cz + z) == f) {
                                sites.add(global(level, cx + x, cy + y, cz + z));
                            }
                        }
                    }
                }
            }
            if (!sites.isEmpty()) {
                Brain.of(body)
                    .setMemory(Memory.SECONDARY_JOB_SITE, sites);
            } else {
                Brain.of(body)
                    .eraseMemory(Memory.SECONDARY_JOB_SITE);
            }
        }
    }

    /** GolemSensor: every 200 ticks an iron golem among the living near sets GOLEM_DETECTED_RECENTLY for 599. */
    static final class Golems extends Sensor<EntityVillager> {

        Golems() {
            super(200);
        }

        @Override
        public Set<Memory<?>> requires() {
            return new HashSet<>(Arrays.<Memory<?>>asList(Memory.NEAREST_LIVING_ENTITIES, Memory.GOLEM_DETECTED_RECENTLY));
        }

        @Override
        protected void doTick(World level, EntityVillager body) {
            Optional<List<EntityLivingBase>> living = Brain.of(body)
                .getMemory(Memory.NEAREST_LIVING_ENTITIES);
            if (living.isPresent()) {
                for (EntityLivingBase e : living.get()) {
                    if (e instanceof EntityIronGolem) {
                        golemDetected(body);
                        return;
                    }
                }
            }
        }
    }

    static void golemDetected(EntityVillager body) {
        Brain.of(body)
            .setMemoryWithExpiry(Memory.GOLEM_DETECTED_RECENTLY, true, 599L);
    }

    // ------------------------------------------------------------------ core behaviors

    /** VillagerPanicTrigger: hurt or a hostile near: panic; every 100 ticks of it, three agreeing call a golem. */
    static final class PanicTrigger extends Behavior<EntityVillager> {

        PanicTrigger() {
            super(Collections.<Memory<?>, Memory.Status>emptyMap());
        }

        private static boolean scared(EntityVillager body) {
            Brain<?> b = Brain.of(body);
            return b.hasMemoryValue(Memory.HURT_BY) || b.hasMemoryValue(Memory.NEAREST_HOSTILE);
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return scared(body);
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            if (scared(body)) {
                Brain<?> brain = Brain.of(body);
                if (!brain.isActive(Activity.PANIC)) {
                    brain.eraseMemory(Memory.PATH);
                    brain.eraseMemory(Memory.WALK_TARGET);
                    brain.eraseMemory(Memory.LOOK_TARGET);
                    brain.eraseMemory(Memory.BREED_TARGET);
                    brain.eraseMemory(Memory.INTERACTION_TARGET);
                }
                brain.setActiveActivityIfPossible(Activity.PANIC);
            }
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            if (timestamp % 100L == 0L) {
                Villagers.spawnGolemIfNeeded(body, timestamp, 3);
            }
        }
    }

    /** WakeUp: asleep but not at rest, it wakes. */
    private static OneShot<EntityVillager> wakeUp() {
        return OneShot.create(Collections.emptyMap(), (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
            if (!Brain.of(body)
                .isActive(Activity.REST) && Villagers.isSleeping(body)) {
                Villagers.stopSleeping(body);
                return true;
            }
            return false;
        });
    }

    /** ReactToBell: a bell heard and no raid near: hide. */
    private static OneShot<EntityVillager> reactToBell() {
        return OneShot.create(
            Behaviors.mem(Memory.HEARD_BELL_TIME, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                if (raidAt(body) == null) {
                    Brain.of(body)
                        .setActiveActivityIfPossible(Activity.HIDE);
                }
                return true;
            });
    }

    // ------------------------------------------------------------------ raids

    private static Raid raidAt(EntityLivingBase body) {
        return Raids.getRaidAt(body.worldObj, bx(body), by(body), bz(body));
    }

    /** Now and then switches to raid or pre-raid activity when a raid is near. */
    private static OneShot<EntityVillager> setRaidStatus() {
        return OneShot.create(Collections.emptyMap(), (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
            if (level.rand.nextInt(20) != 0) {
                return false;
            }
            Brain<EntityVillager> brain = Brain.of(body);
            Raid raid = raidAt(body);
            if (raid != null) {
                Activity a = raid.hasFirstWaveSpawned() && !raid.isBetweenWaves() ? Activity.RAID : Activity.PRE_RAID;
                brain.setDefaultActivity(a);
                brain.setActiveActivityIfPossible(a);
            }
            return true;
        });
    }

    /** ResetRaidStatus: one time in 20, with no raid near (or a stopped or lost one), back to idle and its day. */
    private static OneShot<EntityVillager> resetRaidStatus() {
        return OneShot.create(Collections.emptyMap(), (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
            if (level.rand.nextInt(20) != 0) {
                return false;
            }
            Raid raid = raidAt(body);
            if (raid == null || raid.isStopped() || raid.isLoss()) {
                Brain.of(body)
                    .setDefaultActivity(Activity.IDLE);
                updateActivityFromSchedule(body);
            }
            return true;
        });
    }

    /** RingBell: one time in 20, within 3 of its meeting point, it rings the bell there. */
    private static OneShot<EntityVillager> ringBell() {
        return OneShot.create(
            Behaviors.mem(Memory.MEETING_POINT, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                if (level.rand.nextFloat() <= 0.95F) {
                    return false;
                }
                int[] g = Brain.of(body)
                    .getMemory(Memory.MEETING_POINT)
                    .get();
                double dx = g[1] - bx(body), dy = g[2] - by(body), dz = g[3] - bz(body);
                if (sameDimension(level, g) && dx * dx + dy * dy + dz * dz < 9.0D
                    && level.getBlock(g[1], g[2], g[3]) instanceof com.futureold.block.BlockBell) {
                    com.futureold.block.BlockBell.attemptToRing(level, g[1], g[2], g[3], -1, body);
                }
                return true;
            });
    }

    /** Whether the place sees the sky with nothing blocking above. */
    static boolean hasNoBlocksAbove(World level, EntityLivingBase body, int x, int y, int z) {
        return level.canBlockSeeTheSky(x, y, z)
            && com.futureold.entity.ai.Goals.RandomFloatAround.motionBlockingHeight(level, x, z) <= body.posY;
    }

    /** MoveToSkySeeingSpot: under a roof, it walks to a place within 10 (3 up and down) that sees the sky. */
    private static OneShot<EntityVillager> moveToSkySeeingSpot(float speedModifier) {
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                if (level.canBlockSeeTheSky(bx(body), by(body), bz(body))) {
                    return false;
                }
                Random random = body.getRNG();
                for (int i = 0; i < 10; i++) {
                    int x = bx(body) + random.nextInt(20) - 10;
                    int y = by(body) + random.nextInt(6) - 3;
                    int z = bz(body) + random.nextInt(20) - 10;
                    if (hasNoBlocksAbove(level, body, x, y, z)) {
                        Brain.of(body)
                            .setMemory(
                                Memory.WALK_TARGET,
                                new WalkTarget(
                                    new PositionTracker.BlockPosTracker(x, y, z),
                                    speedModifier,
                                    0));
                        break;
                    }
                }
                return true;
            });
    }

    private static Object[] preRaidPackage() {
        return new Object[] { 0, ringBell(), 0,
            Behaviors.<EntityVillager>triggerOneShuffled(
                setWalkTargetFromBlockMemory(Memory.MEETING_POINT, SPEED * 1.5F, 2, 150, 200),
                6,
                villageBoundRandomStroll(SPEED * 1.5F, 10, 7),
                2),
            5, minimalLook(), 99, resetRaidStatus() };
    }

    private static Object[] raidPackage() {
        return new Object[] { 0,
            OneShot.<EntityVillager>sequence(
                OneShot.<EntityVillager>triggerIf(b -> {
                    Raid r = raidAt(b);
                    return r != null && r.isVictory();
                }),
                Behaviors.<EntityVillager>triggerOneShuffled(
                    moveToSkySeeingSpot(SPEED),
                    5,
                    villageBoundRandomStroll(SPEED * 1.1F, 10, 7),
                    2)),
            0, new CelebrateVillagersSurvivedRaid(600, 600), 2,
            OneShot.<EntityVillager>sequence(
                OneShot.<EntityVillager>triggerIf(b -> {
                    Raid r = raidAt(b);
                    return r != null && r.isActive() && !r.isVictory() && !r.isLoss();
                }),
                locateHidingPlace(24, SPEED * 1.4F, 1)),
            5, minimalLook(), 99, resetRaidStatus() };
    }

    /** Celebrates a won raid under the open sky with sounds and fireworks. */
    static final class CelebrateVillagersSurvivedRaid extends Behavior<EntityVillager> {

        private Raid currentRaid;

        CelebrateVillagersSurvivedRaid(int minDuration, int maxDuration) {
            super(Collections.emptyMap(), minDuration, maxDuration);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            this.currentRaid = raidAt(body);
            return this.currentRaid != null && this.currentRaid.isVictory()
                && hasNoBlocksAbove(level, body, bx(body), by(body), bz(body));
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return this.currentRaid != null && !this.currentRaid.isStopped();
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            this.currentRaid = null;
            updateActivityFromSchedule(body);
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            Random random = body.getRNG();
            if (random.nextInt(100) == 0) {
                Villagers.makeSound(body, "entity.villager.celebrate");
            }
            if (random.nextInt(200) == 0 && hasNoBlocksAbove(level, body, bx(body), by(body), bz(body))) {
                int color = net.minecraft.item.ItemDye.field_150922_c[random.nextInt(16)];
                int flightDuration = random.nextInt(3);
                net.minecraft.item.ItemStack rocket = new net.minecraft.item.ItemStack(net.minecraft.init.Items.fireworks);
                net.minecraft.nbt.NBTTagCompound fireworks = new net.minecraft.nbt.NBTTagCompound();
                fireworks.setByte("Flight", (byte) flightDuration);
                net.minecraft.nbt.NBTTagList explosions = new net.minecraft.nbt.NBTTagList();
                net.minecraft.nbt.NBTTagCompound burst = new net.minecraft.nbt.NBTTagCompound();
                burst.setByte("Type", (byte) 4);
                burst.setIntArray("Colors", new int[] { color });
                explosions.appendTag(burst);
                fireworks.setTag("Explosions", explosions);
                net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                tag.setTag("Fireworks", fireworks);
                rocket.setTagCompound(tag);
                level.spawnEntityInWorld(
                    new EntityModFirework(level, body.posX, body.posY + body.getEyeHeight(), body.posZ, rocket, body));
            }
        }
    }

    interface PoiTest {

        IntPredicate of(EntityVillager body);
    }

    /** Forgets a nearby place that is gone, and frees a bed someone else took. */
    private static OneShot<EntityVillager> validateNearbyPoi(PoiTest type, Memory<int[]> memory) {
        return OneShot.create(
            Behaviors.mem(memory, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                int[] g = Brain.of(body)
                    .getMemory(memory)
                    .get();
                if (!sameDimension(level, g) || !closerToCenterThan(g, body, 16.0D)) {
                    return false;
                }
                if (!Pois.exists(level, g[1], g[2], g[3], type.of(body))) {
                    Brain.of(body)
                        .eraseMemory(memory);
                } else if (bedIsOccupied(level, g, body)) {
                    Brain.of(body)
                        .eraseMemory(memory);
                    if (!bedIsOccupiedByVillager(level, g)) {
                        Pois.release(level, g[1], g[2], g[3]);
                    }
                }
                return true;
            });
    }

    private static boolean bedIsOccupied(World level, int[] g, EntityVillager body) {
        return bedOccupied(level, g[1], g[2], g[3]) && !Villagers.isSleeping(body);
    }

    @SuppressWarnings("unchecked")
    private static boolean bedIsOccupiedByVillager(World level, int[] g) {
        for (EntityVillager v : (List<EntityVillager>) level.getEntitiesWithinAABB(
            EntityVillager.class,
            net.minecraft.util.AxisAlignedBB.getBoundingBox(g[1], g[2], g[3], g[1] + 1, g[2] + 1, g[3] + 1))) {
            if (Villagers.isSleeping(v)) {
                return true;
            }
        }
        return false;
    }

    /** PoiCompetitorScan: of two villagers of one job site, the one of less experience (on a tie, itself) lets it go. */
    private static OneShot<EntityVillager> poiCompetitorScan() {
        return OneShot.create(
            Behaviors.mem(Memory.JOB_SITE, PRESENT, Memory.NEAREST_LIVING_ENTITIES, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                int[] g = Brain.of(body)
                    .getMemory(Memory.JOB_SITE)
                    .get();
                Pois.Poi poi = Pois.get(level, g[1], g[2], g[3]);
                if (poi != null) {
                    EntityVillager winner = body;
                    for (EntityLivingBase e : Brain.of(body)
                        .getMemory(Memory.NEAREST_LIVING_ENTITIES)
                        .get()) {
                        if (!(e instanceof EntityVillager) || e == body || !e.isEntityAlive() || Villagers.foreign(e)) {
                            continue;
                        }
                        EntityVillager other = (EntityVillager) e;
                        Optional<int[]> js = Brain.of(other)
                            .getMemory(Memory.JOB_SITE);
                        if (js.isPresent() && Arrays.equals(js.get(), g) && heldJobSite(other).test(poi.type)) {
                            EntityVillager loser;
                            if (Villagers.getVillagerXp(winner) > Villagers.getVillagerXp(other)) {
                                loser = other;
                            } else {
                                loser = winner;
                                winner = other;
                            }
                            Brain.of(loser)
                                .eraseMemory(Memory.JOB_SITE);
                        }
                    }
                }
                return true;
            });
    }

    interface PoiValidator {

        boolean test(World world, Pois.Poi p);
    }

    /** Looks for the nearest free place of its kind that a path reaches and takes it. */
    private static OneShot<EntityVillager> acquirePoi(PoiTest type, Memory<int[]> toValidate, Memory<int[]> toAcquire,
        boolean onlyIfAdult, Byte event, PoiValidator valid) {
        long[] nextScheduledStart = { 0L };
        Map<Long, long[]> batchCache = new HashMap<>();
        Map<Memory<?>, Memory.Status> mem = toValidate == toAcquire ? Behaviors.mem(toAcquire, ABSENT)
            : Behaviors.mem(toAcquire, ABSENT, toValidate, ABSENT);
        return OneShot.create(mem, (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
            if (onlyIfAdult && body.isChild()) {
                return false;
            }
            Random random = level.rand;
            if (nextScheduledStart[0] == 0L) {
                nextScheduledStart[0] = level.getTotalWorldTime() + random.nextInt(20);
                return false;
            }
            if (level.getTotalWorldTime() < nextScheduledStart[0]) {
                return false;
            }
            nextScheduledStart[0] = timestamp + 20L + random.nextInt(20);
            batchCache.entrySet()
                .removeIf(e -> timestamp - e.getValue()[0] >= 400L);
            IntPredicate t = type.of(body);
            List<Pois.Poi> found = new ArrayList<>();
            for (Pois.Poi p : Pois
                .findAllClosestFirst(level, bx(body), by(body), bz(body), 48, t, x -> true, Pois.Occupancy.HAS_SPACE)) {
                long[] marker = batchCache.get(posKey(p.x, p.y, p.z));
                if (marker != null) {
                    if (timestamp < marker[1]) {
                        continue;
                    }
                    markAttempt(marker, random, timestamp);
                }
                found.add(p);
                if (found.size() == 5) {
                    break;
                }
            }
            if (valid != null) {
                found.removeIf(p -> !valid.test(level, p));
            }
            Path path = findPathToPois(body, found);
            if (path != null && path.canReach()) {
                ChunkCoordinates target = path.getTarget();
                Pois.Poi p = Pois.get(level, target.posX, target.posY, target.posZ);
                if (p != null && t.test(p.type) && Pois.take(p)) {
                    Brain.of(body)
                        .setMemory(toAcquire, global(level, p.x, p.y, p.z));
                    if (event != null) {
                        level.setEntityState(body, event);
                    }
                    batchCache.clear();
                }
            } else {
                for (Pois.Poi p : found) {
                    batchCache.computeIfAbsent(posKey(p.x, p.y, p.z), k -> {
                        long[] m = new long[3];
                        markAttempt(m, random, timestamp);
                        return m;
                    });
                }
            }
            return true;
        });
    }

    /** JitteredLinearRetry.markAttempt: {previous attempt, next, delay}. */
    private static void markAttempt(long[] marker, Random random, long time) {
        marker[0] = time;
        marker[2] = Math.min(marker[2] + random.nextInt(40) + 40, 400);
        marker[1] = time + marker[2];
    }

    /** GoToPotentialJobSite: 1200 ticks to get there when idle, working or playing; then its ticket goes back. */
    static final class GoToPotentialJobSite extends Behavior<EntityVillager> {

        private final float speedModifier;

        GoToPotentialJobSite(float speedModifier) {
            super(Behaviors.mem(Memory.POTENTIAL_JOB_SITE, PRESENT), 1200);
            this.speedModifier = speedModifier;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            Optional<Activity> a = Brain.of(body)
                .getActiveNonCoreActivity();
            return !a.isPresent() || a.get() == Activity.IDLE || a.get() == Activity.WORK || a.get() == Activity.PLAY;
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return Brain.of(body)
                .hasMemoryValue(Memory.POTENTIAL_JOB_SITE);
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            int[] g = Brain.of(body)
                .getMemory(Memory.POTENTIAL_JOB_SITE)
                .get();
            Behaviors.setWalkAndLookTargetMemories(
                body,
                new PositionTracker.BlockPosTracker(g[1], g[2], g[3]),
                this.speedModifier,
                1);
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            Optional<int[]> g = Brain.of(body)
                .getMemory(Memory.POTENTIAL_JOB_SITE);
            if (g.isPresent() && sameDimension(level, g.get())
                && Pois.exists(level, g.get()[1], g.get()[2], g.get()[3], t -> true)) {
                Pois.release(level, g.get()[1], g.get()[2], g.get()[3]);
            }
            Brain.of(body)
                .eraseMemory(Memory.POTENTIAL_JOB_SITE);
        }
    }

    /** YieldJobSite: an unemployed adult gives its potential job site to a villager near that wants it. */
    private static OneShot<EntityVillager> yieldJobSite(float speedModifier) {
        return OneShot.create(
            Behaviors.mem(
                Memory.POTENTIAL_JOB_SITE,
                PRESENT,
                Memory.JOB_SITE,
                ABSENT,
                Memory.NEAREST_LIVING_ENTITIES,
                PRESENT,
                Memory.WALK_TARGET,
                REGISTERED,
                Memory.LOOK_TARGET,
                REGISTERED),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                if (body.isChild() || Villagers.profession(body) != Villagers.NONE) {
                    return false;
                }
                Brain<EntityVillager> brain = Brain.of(body);
                int[] g = brain.getMemory(Memory.POTENTIAL_JOB_SITE)
                    .get();
                Pois.Poi poi = Pois.get(level, g[1], g[2], g[3]);
                if (poi == null) {
                    return true;
                }
                for (EntityLivingBase e : brain.getMemory(Memory.NEAREST_LIVING_ENTITIES)
                    .get()) {
                    if (!(e instanceof EntityVillager) || e == body || !e.isEntityAlive() || Villagers.foreign(e)) {
                        continue;
                    }
                    EntityVillager other = (EntityVillager) e;
                    if (!nearbyWantsJobsite(poi, other, g)) {
                        continue;
                    }
                    brain.eraseMemory(Memory.WALK_TARGET);
                    brain.eraseMemory(Memory.LOOK_TARGET);
                    brain.eraseMemory(Memory.POTENTIAL_JOB_SITE);
                    if (!Brain.of(other)
                        .hasMemoryValue(Memory.JOB_SITE)) {
                        Behaviors.setWalkAndLookTargetMemories(
                            other,
                            new PositionTracker.BlockPosTracker(g[1], g[2], g[3]),
                            speedModifier,
                            1);
                        Brain.of(other)
                            .setMemory(Memory.POTENTIAL_JOB_SITE, g.clone());
                    }
                    break;
                }
                return true;
            });
    }

    private static boolean nearbyWantsJobsite(Pois.Poi poi, EntityVillager other, int[] g) {
        Brain<EntityVillager> b = Brain.of(other);
        if (b.hasMemoryValue(Memory.POTENTIAL_JOB_SITE) || !heldJobSite(other).test(poi.type)) {
            return false;
        }
        Optional<int[]> js = b.getMemory(Memory.JOB_SITE);
        if (!js.isPresent()) {
            Path path = ai(other).navigation.createPath(poi.x, poi.y, poi.z, Pois.validRange(poi.type));
            return path != null && path.canReach();
        }
        return js.get()[1] == g[1] && js.get()[2] == g[2] && js.get()[3] == g[3];
    }

    /** AssignProfessionFromJobSite: within 2 of its potential site, its job site; the site's profession if none. */
    private static OneShot<EntityVillager> assignProfessionFromJobSite() {
        return OneShot.create(
            Behaviors.mem(Memory.POTENTIAL_JOB_SITE, PRESENT, Memory.JOB_SITE, REGISTERED),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                Brain<EntityVillager> brain = Brain.of(body);
                int[] g = brain.getMemory(Memory.POTENTIAL_JOB_SITE)
                    .get();
                if (!closerToCenterThan(g, body, 2.0D)) {
                    return false;
                }
                brain.eraseMemory(Memory.POTENTIAL_JOB_SITE);
                brain.setMemory(Memory.JOB_SITE, g);
                level.setEntityState(body, (byte) 14);
                if (Villagers.profession(body) != Villagers.NONE) {
                    return true;
                }
                Pois.Poi poi = Pois.get(level, g[1], g[2], g[3]);
                if (poi != null && Pois.isJobSite(poi.type)) {
                    Villagers.setData(body, Villagers.type(body), poi.type, Villagers.level(body));
                    Villagers.refreshBrain(body);
                }
                return true;
            });
    }

    /** ResetProfession: no job site, never traded, a novice: unemployed. */
    private static OneShot<EntityVillager> resetProfession() {
        return OneShot.create(
            Behaviors.mem(Memory.JOB_SITE, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                String id = Villagers.professionId(body);
                if (!"none".equals(id) && !"nitwit".equals(id) && Villagers.getVillagerXp(body) == 0
                    && Villagers.level(body) <= 1) {
                    Villagers.setData(body, Villagers.type(body), Villagers.NONE, Villagers.level(body));
                    Villagers.refreshBrain(body);
                    return true;
                }
                return false;
            });
    }

    /** LookAndFollowTradingPlayerSink: while trading (on land, not lately hurt, within 4) it follows its player. */
    static final class LookAndFollowTradingPlayerSink extends Behavior<EntityVillager> {

        private final float speedModifier;

        LookAndFollowTradingPlayerSink(float speedModifier) {
            super(Behaviors.mem(Memory.WALK_TARGET, REGISTERED, Memory.LOOK_TARGET, REGISTERED), Integer.MAX_VALUE);
            this.speedModifier = speedModifier;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            EntityPlayer p = body.getCustomer();
            return body.isEntityAlive() && p != null && !body.isInWater() && body.hurtTime <= 0
                && body.getDistanceSqToEntity(p) <= 16.0D;
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return checkExtraStartConditions(level, body);
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            follow(body);
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.WALK_TARGET);
            Brain.of(body)
                .eraseMemory(Memory.LOOK_TARGET);
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            follow(body);
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }

        private void follow(EntityVillager body) {
            EntityPlayer p = body.getCustomer();
            Brain.of(body)
                .setMemory(
                    Memory.WALK_TARGET,
                    new WalkTarget(new PositionTracker.EntityTracker(p, false), this.speedModifier, 2));
            Brain.of(body)
                .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(p, true));
        }
    }

    // ------------------------------------------------------------------ work

    /** Works at its job site now and then: sound, workstation use, restocking. */
    static final class WorkAtPoi extends Behavior<EntityVillager> {

        private final boolean composter;
        private long lastCheck;

        WorkAtPoi(boolean composter) {
            super(Behaviors.mem(Memory.JOB_SITE, PRESENT, Memory.LOOK_TARGET, REGISTERED));
            this.composter = composter;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            if (level.getTotalWorldTime() - this.lastCheck < 300L) {
                return false;
            }
            if (level.rand.nextInt(2) != 0) {
                return false;
            }
            this.lastCheck = level.getTotalWorldTime();
            int[] g = Brain.of(body)
                .getMemory(Memory.JOB_SITE)
                .get();
            return sameDimension(level, g) && closerToCenterThan(g, body, 1.73D);
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            Brain<EntityVillager> brain = Brain.of(body);
            brain.setMemory(Memory.LAST_WORKED_AT_POI, timestamp);
            int[] g = brain.getMemory(Memory.JOB_SITE)
                .get();
            brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.BlockPosTracker(g[1], g[2], g[3]));
            Villagers.playWorkSound(body);
            if (this.composter) {
                useComposter(level, body, g);
            }
            if (Villagers.shouldRestock(body)) {
                Villagers.restock(body);
            }
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            Optional<int[]> g = Brain.of(body)
                .getMemory(Memory.JOB_SITE);
            return g.isPresent() && sameDimension(level, g.get()) && closerToCenterThan(g.get(), body, 1.73D);
        }
    }

    /** WorkAtComposter.useWorkstation: at its composter, bread of its wheat, then seeds composted. */
    private static void useComposter(World level, EntityVillager body, int[] g) {
        if (!(level.getBlock(g[1], g[2], g[3]) instanceof com.futureold.block.BlockComposter)) {
            return;
        }
        Villagers.makeBread(body);
        int x = g[1], y = g[2], z = g[3];
        int before = level.getBlockMetadata(x, y, z);
        if (before == 8) {
            // extractProduce: its bone meal dropped above, the composter emptied
            net.minecraft.entity.item.EntityItem item = new net.minecraft.entity.item.EntityItem(
                level,
                x + 0.5D + (level.rand.nextFloat() - 0.5D) * 0.7D,
                y + 1.01D,
                z + 0.5D + (level.rand.nextFloat() - 0.5D) * 0.7D,
                new ItemStack(Items.dye, 1, 15));
            item.delayBeforeCanPickup = 10;
            level.spawnEntityInWorld(item);
            com.futureold.block.BlockComposter.empty(level, x, y, z);
        }
        int totalItemsToUse = 20;
        int[] seen = new int[2];
        ItemStack[] inv = Villagers.state(body).inventory;
        boolean changed = false;
        outer: for (int i = inv.length - 1; i >= 0 && totalItemsToUse > 0; i--) {
            ItemStack s = inv[i];
            int index = s == null ? -1
                : s.getItem() == Items.wheat_seeds ? 0 : Refs.matchesAny(Villagers.beetrootSeeds(), s) ? 1 : -1;
            if (index == -1) {
                continue;
            }
            int total = seen[index] + s.stackSize;
            seen[index] = total;
            int use = Math.min(Math.min(total - 10, totalItemsToUse), s.stackSize);
            if (use > 0) {
                totalItemsToUse -= use;
                for (int j = 0; j < use; j++) {
                    int level0 = level.getBlockMetadata(x, y, z);
                    if (level0 < 7 && com.futureold.block.BlockComposter.addQuietly(level, x, y, z, s)) {
                        changed = true;
                    }
                    s.stackSize--;
                    if (s.stackSize <= 0) {
                        inv[i] = null;
                    }
                    if (level.getBlockMetadata(x, y, z) == 7) {
                        break outer;
                    }
                }
            }
        }
        // spawnComposterFillEffects: level event 1500
        com.futureold.block.BlockComposter.fillEffects(level, x, y, z, changed);
    }

    /** StrollToPoiList: near its job site (6), every 100 ticks to one of its secondary places. */
    private static OneShot<EntityVillager> strollToPoiList(Memory<List<int[]>> strollTo, float speedModifier,
        int closeEnoughDist, int maxDistanceFromPoi, Memory<int[]> mustBeCloseTo) {
        long[] nextOkStartTime = { 0L };
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, REGISTERED, strollTo, PRESENT, mustBeCloseTo, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                List<int[]> list = Brain.of(body)
                    .getMemory(strollTo)
                    .get();
                int[] stay = Brain.of(body)
                    .getMemory(mustBeCloseTo)
                    .get();
                if (list.isEmpty()) {
                    return false;
                }
                int[] target = list.get(level.rand.nextInt(list.size()));
                if (target != null && sameDimension(level, target)
                    && closerToCenterThan(stay, body, maxDistanceFromPoi)) {
                    if (timestamp > nextOkStartTime[0]) {
                        Brain.of(body)
                            .setMemory(
                                Memory.WALK_TARGET,
                                new WalkTarget(
                                    new PositionTracker.BlockPosTracker(target[1], target[2], target[3]),
                                    speedModifier,
                                    closeEnoughDist));
                        nextOkStartTime[0] = timestamp + 100L;
                    }
                    return true;
                }
                return false;
            });
    }

    static boolean isCrop(Block b) {
        return b instanceof BlockCrops;
    }

    static boolean isMaxAge(World w, int x, int y, int z) {
        return !((BlockCrops) w.getBlock(x, y, z)).func_149851_a(w, x, y, z, false);
    }

    /** A farmer harvests ripe crops and plants seeds on nearby farmland. */
    static final class HarvestFarmland extends Behavior<EntityVillager> {

        private long nextOkStartTime;
        private int timeWorkedSoFar;
        private final List<int[]> valid = new ArrayList<>();
        private int[] aboveFarmlandPos;

        HarvestFarmland() {
            super(
                Behaviors.mem(Memory.LOOK_TARGET, ABSENT, Memory.WALK_TARGET, ABSENT, Memory.SECONDARY_JOB_SITE, PRESENT));
        }

        private static boolean validPos(World level, int x, int y, int z) {
            Block b = level.getBlock(x, y, z);
            Block below = level.getBlock(x, y - 1, z);
            return isCrop(b) && isMaxAge(level, x, y, z)
                || b.isAir(level, x, y, z) && below instanceof net.minecraft.block.BlockFarmland;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            if (!level.getGameRules()
                .getGameRuleBooleanValue("mobGriefing") || !"farmer".equals(Villagers.professionId(body))) {
                return false;
            }
            this.valid.clear();
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        int px = MathHelper.floor_double(body.posX + x);
                        int py = MathHelper.floor_double(body.posY + y);
                        int pz = MathHelper.floor_double(body.posZ + z);
                        if (validPos(level, px, py, pz)) {
                            this.valid.add(new int[] { px, py, pz });
                        }
                    }
                }
            }
            this.aboveFarmlandPos = pick(level);
            return this.aboveFarmlandPos != null;
        }

        private int[] pick(World level) {
            return this.valid.isEmpty() ? null : this.valid.get(level.rand.nextInt(this.valid.size()));
        }

        private void target(EntityVillager body) {
            int[] p = this.aboveFarmlandPos;
            Brain.of(body)
                .setMemory(Memory.LOOK_TARGET, new PositionTracker.BlockPosTracker(p[0], p[1], p[2]));
            Brain.of(body)
                .setMemory(
                    Memory.WALK_TARGET,
                    new WalkTarget(new PositionTracker.BlockPosTracker(p[0], p[1], p[2]), 0.5F, 1));
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            if (timestamp > this.nextOkStartTime && this.aboveFarmlandPos != null) {
                target(body);
            }
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.LOOK_TARGET);
            Brain.of(body)
                .eraseMemory(Memory.WALK_TARGET);
            this.timeWorkedSoFar = 0;
            this.nextOkStartTime = timestamp + 40L;
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            int[] p = this.aboveFarmlandPos;
            if (p == null || closerToCenterThan(new int[] { 0, p[0], p[1], p[2] }, body, 1.0D)) {
                if (p != null && timestamp > this.nextOkStartTime) {
                    // The block as it was before this tick's work, so a harvested crop is replanted next tick
                    Block b = level.getBlock(p[0], p[1], p[2]);
                    Block below = level.getBlock(p[0], p[1] - 1, p[2]);
                    boolean crop = isCrop(b);
                    boolean ripe = crop && isMaxAge(level, p[0], p[1], p[2]);
                    boolean air = b.isAir(level, p[0], p[1], p[2]);
                    if (ripe) {
                        level.func_147480_a(p[0], p[1], p[2], true);
                    }
                    if (air && below instanceof net.minecraft.block.BlockFarmland && Villagers.hasFarmSeeds(body)) {
                        Villagers.plantSeed(body, p[0], p[1], p[2]);
                    }
                    if (crop && !ripe) {
                        this.valid.removeIf(v -> v[0] == p[0] && v[1] == p[1] && v[2] == p[2]);
                        this.aboveFarmlandPos = pick(level);
                        if (this.aboveFarmlandPos != null) {
                            this.nextOkStartTime = timestamp + 20L;
                            target(body);
                        }
                    }
                }
                this.timeWorkedSoFar++;
            }
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return this.timeWorkedSoFar < 200;
        }
    }

    /** UseBonemeal: with bone meal, a growing crop about it (1 each way) fed, 80 ticks, held while it works. */
    static final class UseBonemeal extends Behavior<EntityVillager> {

        private long nextWorkCycleTime;
        private long lastBonemealingSession;
        private int timeWorkedSoFar;
        private int[] cropPos;

        UseBonemeal() {
            super(Behaviors.mem(Memory.LOOK_TARGET, ABSENT, Memory.WALK_TARGET, ABSENT));
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            if (body.ticksExisted % 10 == 0
                && (this.lastBonemealingSession == 0L || this.lastBonemealingSession + 160L <= body.ticksExisted)) {
                if (Villagers.countItem(body, Items.dye, 15) <= 0) {
                    return false;
                }
                this.cropPos = pickNextTarget(level, body);
                return this.cropPos != null;
            }
            return false;
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return this.timeWorkedSoFar < 80 && this.cropPos != null;
        }

        private int[] pickNextTarget(World level, EntityVillager body) {
            int[] result = null;
            int count = 0;
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        int px = bx(body) + x, py = by(body) + y, pz = bz(body) + z;
                        if (isCrop(level.getBlock(px, py, pz)) && !isMaxAge(level, px, py, pz)
                            && level.rand.nextInt(++count) == 0) {
                            result = new int[] { px, py, pz };
                        }
                    }
                }
            }
            return result;
        }

        private void setCurrentCropAsTarget(EntityVillager body) {
            if (this.cropPos != null) {
                PositionTracker t = new PositionTracker.BlockPosTracker(this.cropPos[0], this.cropPos[1], this.cropPos[2]);
                Brain.of(body)
                    .setMemory(Memory.LOOK_TARGET, t);
                Brain.of(body)
                    .setMemory(Memory.WALK_TARGET, new WalkTarget(t, 0.5F, 1));
            }
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            setCurrentCropAsTarget(body);
            body.setCurrentItemOrArmor(0, new ItemStack(Items.dye, 1, 15));
            this.nextWorkCycleTime = timestamp;
            this.timeWorkedSoFar = 0;
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            body.setCurrentItemOrArmor(0, null);
            this.lastBonemealingSession = body.ticksExisted;
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            int[] p = this.cropPos;
            if (timestamp >= this.nextWorkCycleTime && closerToCenterThan(new int[] { 0, p[0], p[1], p[2] }, body, 1.0D)) {
                ItemStack meal = Villagers.findItem(body, Items.dye, 15);
                if (meal != null && ItemDye.func_150919_a(meal, level, p[0], p[1], p[2])) {
                    Villagers.cleanInventory(body);
                    // level event 1505: bone meal's particles and sound
                    com.futureold.item.BoneMealSounds.grown(level, 2005, p[0], p[1], p[2], 0);
                    this.cropPos = pickNextTarget(level, body);
                    setCurrentCropAsTarget(body);
                    this.nextWorkCycleTime = timestamp + 40L;
                }
                this.timeWorkedSoFar++;
            }
        }
    }

    /** Walks back toward a remembered place, or gives it up if unreachable for too long. */
    private static OneShot<EntityVillager> setWalkTargetFromBlockMemory(Memory<int[]> memory, float speedModifier,
        int closeEnoughDist, int tooFarDistance, int tooLongUnreachableDuration) {
        return OneShot.create(
            Behaviors.mem(Memory.CANT_REACH_WALK_TARGET_SINCE, REGISTERED, Memory.WALK_TARGET, ABSENT, memory, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                Brain<EntityVillager> brain = Brain.of(body);
                int[] g = brain.getMemory(memory)
                    .get();
                Optional<Long> cantReach = brain.getMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                if (sameDimension(level, g) && (!cantReach.isPresent()
                    || level.getTotalWorldTime() - cantReach.get() <= tooLongUnreachableDuration)) {
                    int dist = Math.abs(g[1] - bx(body)) + Math.abs(g[2] - by(body)) + Math.abs(g[3] - bz(body));
                    if (dist > tooFarDistance) {
                        Vec3 toward = null;
                        int tries = 0;
                        while (toward == null || Math.abs(MathHelper.floor_double(toward.xCoord) - bx(body))
                            + Math.abs(MathHelper.floor_double(toward.yCoord) - by(body))
                            + Math.abs(MathHelper.floor_double(toward.zCoord) - bz(body)) > tooFarDistance) {
                            toward = RandomPos.defaultPosTowards(
                                (AiMob) body,
                                15,
                                7,
                                Vec3.createVectorHelper(g[1] + 0.5D, g[2], g[3] + 0.5D),
                                Math.PI / 2.0D);
                            if (++tries == 1000) {
                                releasePoi(body, memory);
                                brain.eraseMemory(memory);
                                brain.setMemory(Memory.CANT_REACH_WALK_TARGET_SINCE, timestamp);
                                return true;
                            }
                        }
                        brain.setMemory(Memory.WALK_TARGET, new WalkTarget(toward, speedModifier, closeEnoughDist));
                    } else if (dist > closeEnoughDist) {
                        brain.setMemory(
                            Memory.WALK_TARGET,
                            new WalkTarget(new PositionTracker.BlockPosTracker(g[1], g[2], g[3]), speedModifier,
                                closeEnoughDist));
                    }
                } else {
                    releasePoi(body, memory);
                    brain.eraseMemory(memory);
                    brain.setMemory(Memory.CANT_REACH_WALK_TARGET_SINCE, timestamp);
                }
                return true;
            });
    }

    /** Shows a player the trades whose costs they hold. */
    static final class ShowTradesToPlayer extends Behavior<EntityVillager> {

        private final List<ItemStack> displayItems = new ArrayList<>();
        private int cycleCounter;
        private int displayIndex;
        private int lookTime;
        private ItemStack playerItemStack;

        ShowTradesToPlayer(int minDuration, int maxDuration) {
            super(Behaviors.mem(Memory.INTERACTION_TARGET, PRESENT), minDuration, maxDuration);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            Optional<EntityLivingBase> t = Brain.of(body)
                .getMemory(Memory.INTERACTION_TARGET);
            return t.isPresent() && t.get() instanceof EntityPlayer && body.isEntityAlive() && t.get()
                .isEntityAlive() && !body.isChild() && body.getDistanceSqToEntity(t.get()) <= 17.0D;
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return checkExtraStartConditions(level, body) && this.lookTime > 0;
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            lookAtTarget(body);
            this.cycleCounter = 0;
            this.displayIndex = 0;
            this.lookTime = 40;
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            EntityLivingBase target = lookAtTarget(body);
            findItemsToDisplay(target, body);
            if (!this.displayItems.isEmpty()) {
                if (this.displayItems.size() >= 2 && ++this.cycleCounter >= 40) {
                    this.displayIndex++;
                    this.cycleCounter = 0;
                    if (this.displayIndex > this.displayItems.size() - 1) {
                        this.displayIndex = 0;
                    }
                    displayAsHeldItem(body, this.displayItems.get(this.displayIndex));
                }
            } else {
                clearHeldItem(body);
                this.lookTime = Math.min(this.lookTime, 40);
            }
            this.lookTime--;
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.INTERACTION_TARGET);
            clearHeldItem(body);
            this.playerItemStack = null;
        }

        private void findItemsToDisplay(EntityLivingBase player, EntityVillager villager) {
            ItemStack current = player.getHeldItem();
            boolean changed = false;
            if (this.playerItemStack == null || !sameItem(this.playerItemStack, current)) {
                this.playerItemStack = current == null ? new ItemStack(Items.apple, 0) : current;
                changed = true;
                this.displayItems.clear();
            }
            if (changed && current != null) {
                for (MerchantOffer offer : Villagers.getOffers(villager)) {
                    if (!offer.isOutOfStock()
                        && (sameItem(current, offer.getCostA()) || sameItem(current, offer.getCostB()))) {
                        this.displayItems.add(offer.assemble());
                    }
                }
                if (!this.displayItems.isEmpty()) {
                    this.lookTime = 900;
                    displayAsHeldItem(villager, this.displayItems.get(0));
                }
            }
        }

        /** ItemStack.isSameItem (an empty one's is none's). */
        private static boolean sameItem(ItemStack a, ItemStack b) {
            if (a == null || a.stackSize == 0) {
                return b == null;
            }
            return b != null && a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage();
        }

        private static void clearHeldItem(EntityVillager body) {
            body.setCurrentItemOrArmor(0, null);
            body.setEquipmentDropChance(0, 0.085F);
        }

        private static void displayAsHeldItem(EntityVillager body, ItemStack stack) {
            body.setCurrentItemOrArmor(0, stack);
            body.setEquipmentDropChance(0, 0.0F);
        }

        private static EntityLivingBase lookAtTarget(EntityVillager body) {
            EntityLivingBase t = Brain.of(body)
                .getMemory(Memory.INTERACTION_TARGET)
                .get();
            Brain.of(body)
                .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(t, true));
            return t;
        }
    }

    /** Walks to a village hero and throws them a gift. */
    static final class GiveGiftToHero extends Behavior<EntityVillager> {

        private int timeUntilNextGift = 600;
        private boolean giftGivenDuringThisRun;
        private long timeSinceStart;

        GiveGiftToHero(int timeout) {
            super(
                Behaviors.mem(
                    Memory.WALK_TARGET,
                    REGISTERED,
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.INTERACTION_TARGET,
                    REGISTERED,
                    Memory.NEAREST_VISIBLE_PLAYER,
                    PRESENT),
                timeout);
        }

        private static EntityPlayer hero(EntityVillager body) {
            Optional<EntityPlayer> p = Brain.of(body)
                .getMemory(Memory.NEAREST_VISIBLE_PLAYER);
            return p.isPresent() && HeroOfTheVillage.isHero(p.get()) ? p.get() : null;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            if (hero(body) == null) {
                return false;
            }
            if (this.timeUntilNextGift > 0) {
                this.timeUntilNextGift--;
                return false;
            }
            return true;
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            this.giftGivenDuringThisRun = false;
            this.timeSinceStart = timestamp;
            EntityPlayer p = hero(body);
            Brain.of(body)
                .setMemory(Memory.INTERACTION_TARGET, p);
            Behaviors.lookAtEntity(body, p);
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return hero(body) != null && !this.giftGivenDuringThisRun;
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            EntityPlayer p = hero(body);
            Behaviors.lookAtEntity(body, p);
            int dx = bx(p) - bx(body), dy = by(p) - by(body), dz = bz(p) - bz(body);
            if (dx * dx + dy * dy + dz * dz < 25) {
                if (timestamp - this.timeSinceStart > 20L) {
                    ItemStack gift = Villagers.giftFor(body);
                    if (gift != null) {
                        Behaviors.throwItem(body, gift, Vec3.createVectorHelper(p.posX, p.posY, p.posZ));
                    }
                    this.giftGivenDuringThisRun = true;
                }
            } else {
                Behaviors.setWalkAndLookTargetMemories(body, new PositionTracker.EntityTracker(p, false), 0.5F, 5);
            }
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            this.timeUntilNextGift = 600 + level.rand.nextInt(6001);
            Brain.of(body)
                .eraseMemory(Memory.INTERACTION_TARGET);
            Brain.of(body)
                .eraseMemory(Memory.WALK_TARGET);
            Brain.of(body)
                .eraseMemory(Memory.LOOK_TARGET);
        }
    }

    // ------------------------------------------------------------------ play, idle, meet

    /** Targets a visible mob of the kind within range, looks at it and walks to it. */
    private static OneShot<EntityVillager> interactWith(Predicate<EntityLivingBase> type, int range,
        Predicate<EntityLivingBase> selfFilter, Predicate<EntityLivingBase> targetFilter,
        Memory<? super EntityVillager> memory, float speedModifier, int stopDistance) {
        int rangeSqr = range * range;
        Predicate<EntityLivingBase> valid = mob -> type.test(mob) && targetFilter.test(mob);
        return OneShot.create(
            Behaviors.mem(memory, REGISTERED, Memory.LOOK_TARGET, REGISTERED, Memory.WALK_TARGET, ABSENT,
                Memory.NEAREST_VISIBLE_LIVING_ENTITIES, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                NearestVisibleLivingEntities entities = Brain.of(body)
                    .getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get();
                if (!selfFilter.test(body) || !entities.findClosest(valid)
                    .isPresent()) {
                    return false;
                }
                Optional<EntityLivingBase> closest = entities
                    .findClosest(mob -> mob.getDistanceSqToEntity(body) <= rangeSqr && valid.test(mob));
                if (closest.isPresent()) {
                    EntityLivingBase mob = closest.get();
                    setUnchecked(Brain.of(body), memory, mob);
                    Brain.of(body)
                        .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(mob, true));
                    Brain.of(body)
                        .setMemory(
                            Memory.WALK_TARGET,
                            new WalkTarget(new PositionTracker.EntityTracker(mob, false), speedModifier, stopDistance));
                }
                return true;
            });
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void setUnchecked(Brain<?> brain, Memory memory, Object value) {
        brain.setMemory(memory, value);
    }

    /** VillageBoundRandomStroll: in the village anywhere on land; out of it toward the nearest section of it. */
    private static OneShot<EntityVillager> villageBoundRandomStroll(float speedModifier, int maxXz, int maxY) {
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                Vec3 land;
                if (Pois.isVillage(level, bx(body), by(body), bz(body))) {
                    land = RandomPos.landPos((AiMob) body, maxXz, maxY);
                } else {
                    int sx = bx(body) >> 4, sy = by(body) >> 4, sz = bz(body) >> 4;
                    int[] best = findSectionClosestToVillage(level, sx, sy, sz, 2);
                    if (best[0] != sx || best[1] != sy || best[2] != sz) {
                        land = RandomPos.defaultPosTowards(
                            (AiMob) body,
                            maxXz,
                            maxY,
                            Vec3.createVectorHelper(best[0] * 16 + 8.5D, best[1] * 16 + 8, best[2] * 16 + 8.5D),
                            Math.PI / 2.0D);
                    } else {
                        land = RandomPos.landPos((AiMob) body, maxXz, maxY);
                    }
                }
                if (land != null) {
                    Brain.of(body)
                        .setMemory(Memory.WALK_TARGET, new WalkTarget(land, speedModifier, 0));
                } else {
                    Brain.of(body)
                        .eraseMemory(Memory.WALK_TARGET);
                }
                return true;
            });
    }

    /** BehaviorUtils.findSectionClosestToVillage: of the sections within the radius, the nearest to the village. */
    static int[] findSectionClosestToVillage(World level, int sx, int sy, int sz, int radius) {
        int dist = Pois.sectionsToVillage(level, sx, sy, sz);
        int[] best = { sx, sy, sz };
        int bestDist = Integer.MAX_VALUE;
        for (int x = sx - radius; x <= sx + radius; x++) {
            for (int y = sy - radius; y <= sy + radius; y++) {
                for (int z = sz - radius; z <= sz + radius; z++) {
                    int d = Pois.sectionsToVillage(level, x, y, z);
                    if (d < dist && d < bestDist) {
                        bestDist = d;
                        best = new int[] { x, y, z };
                    }
                }
            }
        }
        return best;
    }

    /** Babies play tag: run off when chased, or chase another. */
    private static OneShot<EntityVillager> playTagWithOtherKids() {
        return OneShot.create(
            Behaviors.mem(Memory.VISIBLE_VILLAGER_BABIES, PRESENT, Memory.WALK_TARGET, ABSENT, Memory.LOOK_TARGET,
                REGISTERED, Memory.INTERACTION_TARGET, REGISTERED),
            (OneShot.Trigger<EntityVillager>) (level, me, timestamp) -> {
                if (level.rand.nextInt(10) != 0) {
                    return false;
                }
                List<EntityLivingBase> friends = Brain.of(me)
                    .getMemory(Memory.VISIBLE_VILLAGER_BABIES)
                    .get();
                boolean chased = false;
                for (EntityLivingBase f : friends) {
                    if (interactionTarget(f) == me) {
                        chased = true;
                        break;
                    }
                }
                if (!chased) {
                    Map<EntityLivingBase, Integer> chasers = new HashMap<>();
                    for (EntityLivingBase f : friends) {
                        EntityLivingBase t = interactionTarget(f);
                        if (t != null) {
                            chasers.merge(t, 1, Integer::sum);
                        }
                    }
                    EntityLivingBase target = null;
                    int least = Integer.MAX_VALUE;
                    for (Map.Entry<EntityLivingBase, Integer> e : chasers.entrySet()) {
                        if (e.getValue() > 0 && e.getValue() <= 5 && e.getValue() < least) {
                            least = e.getValue();
                            target = e.getKey();
                        }
                    }
                    if (target == null && !friends.isEmpty()) {
                        target = friends.get(0);
                    }
                    if (target != null) {
                        Brain.of(me)
                            .setMemory(Memory.INTERACTION_TARGET, target);
                        Brain.of(me)
                            .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(target, true));
                        Brain.of(me)
                            .setMemory(
                                Memory.WALK_TARGET,
                                new WalkTarget(new PositionTracker.EntityTracker(target, false), 0.6F, 1));
                    }
                    return true;
                }
                for (int j = 0; j < 10; j++) {
                    Vec3 pos = RandomPos.landPos((AiMob) me, 20, 8);
                    if (pos != null && Pois.isVillage(
                        level,
                        MathHelper.floor_double(pos.xCoord),
                        MathHelper.floor_double(pos.yCoord),
                        MathHelper.floor_double(pos.zCoord))) {
                        Brain.of(me)
                            .setMemory(Memory.WALK_TARGET, new WalkTarget(pos, 0.6F, 0));
                        break;
                    }
                }
                return true;
            });
    }

    private static EntityLivingBase interactionTarget(EntityLivingBase e) {
        if (!(e instanceof EntityVillager) || Villagers.foreign(e)) {
            return null;
        }
        return Brain.of((EntityVillager) e)
            .getMemory(Memory.INTERACTION_TARGET)
            .orElse(null);
    }

    /** JumpOnBed: a baby near a bed walks onto it (100 ticks to get there) and jumps 3 to 6 times, 5 ticks apart. */
    static final class JumpOnBed extends Behavior<EntityVillager> {

        private final float speedModifier;
        private int[] targetBed;
        private int remainingTimeToReachBed;
        private int remainingJumps;
        private int remainingCooldownUntilNextJump;

        JumpOnBed(float speedModifier) {
            super(Behaviors.mem(Memory.NEAREST_BED, PRESENT, Memory.WALK_TARGET, ABSENT));
            this.speedModifier = speedModifier;
        }

        private static boolean jumpable(World level, int x, int y, int z) {
            return level.getBlock(x, y, z) instanceof BlockBed;
        }

        private static boolean onOrOverBed(World level, EntityVillager body) {
            return jumpable(level, bx(body), by(body), bz(body)) || jumpable(level, bx(body), by(body) - 1, bz(body));
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            return body.isChild() && (onOrOverBed(level, body) || Brain.of(body)
                .hasMemoryValue(Memory.NEAREST_BED));
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            Optional<int[]> bed = Brain.of(body)
                .getMemory(Memory.NEAREST_BED);
            if (bed.isPresent()) {
                this.targetBed = bed.get();
                this.remainingTimeToReachBed = 100;
                this.remainingJumps = 3 + level.rand.nextInt(4);
                this.remainingCooldownUntilNextJump = 0;
                Brain.of(body)
                    .setMemory(
                        Memory.WALK_TARGET,
                        new WalkTarget(
                            new PositionTracker.BlockPosTracker(this.targetBed[0], this.targetBed[1], this.targetBed[2]),
                            this.speedModifier,
                            0));
            }
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            this.targetBed = null;
            this.remainingTimeToReachBed = 0;
            this.remainingJumps = 0;
            this.remainingCooldownUntilNextJump = 0;
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            boolean over = onOrOverBed(level, body);
            return body.isChild() && this.targetBed != null
                && jumpable(level, this.targetBed[0], this.targetBed[1], this.targetBed[2])
                && !(!over && this.remainingTimeToReachBed <= 0)
                && !(over && this.remainingJumps <= 0);
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            if (!onOrOverBed(level, body)) {
                this.remainingTimeToReachBed--;
            } else if (this.remainingCooldownUntilNextJump > 0) {
                this.remainingCooldownUntilNextJump--;
            } else if (jumpable(level, bx(body), by(body), bz(body))) {
                ai(body).jump();
                this.remainingJumps--;
                this.remainingCooldownUntilNextJump = 5;
            }
        }
    }

    /** Sleeps in its bed when resting nearby. */
    static final class SleepInBed extends Behavior<EntityVillager> {

        private long nextOkStartTime;

        SleepInBed() {
            super(
                Behaviors.mem(
                    Memory.HOME,
                    PRESENT,
                    Memory.LAST_WOKEN,
                    REGISTERED,
                    Memory.LAST_SLEPT,
                    REGISTERED,
                    Memory.WALK_TARGET,
                    REGISTERED,
                    Memory.CANT_REACH_WALK_TARGET_SINCE,
                    REGISTERED));
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            if (body.ridingEntity != null) {
                return false;
            }
            Brain<EntityVillager> brain = Brain.of(body);
            int[] g = brain.getMemory(Memory.HOME)
                .get();
            if (!sameDimension(level, g)) {
                return false;
            }
            Optional<Long> woken = brain.getMemory(Memory.LAST_WOKEN);
            if (woken.isPresent()) {
                long since = level.getTotalWorldTime() - woken.get();
                if (since > 0L && since < 100L) {
                    return false;
                }
            }
            return closerToCenterThan(g, body, 2.0D) && level.getBlock(g[1], g[2], g[3]) instanceof BlockBed
                && !bedOccupied(level, g[1], g[2], g[3]);
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            Optional<int[]> g = Brain.of(body)
                .getMemory(Memory.HOME);
            if (!g.isPresent()) {
                return false;
            }
            return Brain.of(body)
                .isActive(Activity.REST) && body.posY > g.get()[2] + 0.4D && closerToCenterThan(g.get(), body, 1.14D);
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            if (timestamp > this.nextOkStartTime) {
                Brain<EntityVillager> brain = Brain.of(body);
                Behaviors.closeDoorsOf(level, body);
                int[] g = brain.getMemory(Memory.HOME)
                    .get();
                if (Villagers.startSleeping(body, g[1], g[2], g[3])) {
                    brain.setMemory(Memory.LAST_SLEPT, timestamp);
                }
                brain.eraseMemory(Memory.WALK_TARGET);
                brain.eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
            }
        }

        @Override
        protected boolean timedOut(long timestamp) {
            return false;
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            if (Villagers.isSleeping(body)) {
                Villagers.stopSleeping(body);
                this.nextOkStartTime = timestamp + 40L;
            }
        }
    }

    /** With no home, walks toward the nearest reachable bed. */
    private static OneShot<EntityVillager> setClosestHomeAsWalkTarget(float speedModifier) {
        Map<Long, Long> batchCache = new HashMap<>();
        long[] lastUpdate = { 0L };
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, ABSENT, Memory.HOME, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                if (level.getTotalWorldTime() - lastUpdate[0] < 20L) {
                    return false;
                }
                Pois.Poi closest = Pois
                    .findClosest(level, bx(body), by(body), bz(body), 48, t -> t == Pois.HOME, Pois.Occupancy.ANY);
                if (closest == null || closest.distSqr(bx(body), by(body), bz(body)) <= 4.0D) {
                    return false;
                }
                int[] tried = { 0 };
                lastUpdate[0] = level.getTotalWorldTime() + level.rand.nextInt(20);
                List<Pois.Poi> pois = new ArrayList<>();
                for (Pois.Poi p : Pois.inRange(level, bx(body), by(body), bz(body), 48, t -> t == Pois.HOME,
                    Pois.Occupancy.ANY)) {
                    long key = posKey(p.x, p.y, p.z);
                    if (batchCache.containsKey(key)) {
                        continue;
                    }
                    if (++tried[0] >= 5) {
                        break;
                    }
                    batchCache.put(key, lastUpdate[0] + 40L);
                    pois.add(p);
                }
                Path path = findPathToPois(body, pois);
                if (path != null && path.canReach()) {
                    ChunkCoordinates t = path.getTarget();
                    if (Pois.get(level, t.posX, t.posY, t.posZ) != null) {
                        Brain.of(body)
                            .setMemory(
                                Memory.WALK_TARGET,
                                new WalkTarget(new PositionTracker.BlockPosTracker(t.posX, t.posY, t.posZ),
                                    speedModifier, 1));
                    }
                } else if (tried[0] < 5) {
                    batchCache.entrySet()
                        .removeIf(e -> e.getValue() < lastUpdate[0]);
                }
                return true;
            });
    }

    /** InsideBrownianWalk: under a roof, a step to a place about it (1 each way) under a roof it may stand on. */
    private static OneShot<EntityVillager> insideBrownianWalk(float speedModifier) {
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                int x0 = bx(body), y0 = by(body), z0 = bz(body);
                if (level.canBlockSeeTheSky(x0, y0, z0)) {
                    return false;
                }
                List<int[]> poses = new ArrayList<>();
                for (int x = -1; x <= 1; x++) {
                    for (int y = -1; y <= 1; y++) {
                        for (int z = -1; z <= 1; z++) {
                            poses.add(new int[] { x0 + x, y0 + y, z0 + z });
                        }
                    }
                }
                Collections.shuffle(poses, level.rand);
                for (int[] p : poses) {
                    if (!level.canBlockSeeTheSky(p[0], p[1], p[2])
                        && World.doesBlockHaveSolidTopSurface(level, p[0], p[1], p[2])
                        && level.getCollidingBoundingBoxes(body, body.boundingBox)
                            .isEmpty()) {
                        Brain.of(body)
                            .setMemory(
                                Memory.WALK_TARGET,
                                new WalkTarget(new PositionTracker.BlockPosTracker(p[0], p[1], p[2]), speedModifier, 0));
                        break;
                    }
                }
                return true;
            });
    }

    /** GoToClosestVillage: out of the village, toward its nearer sections (the best of 5 land places, 15 by 7). */
    private static OneShot<EntityVillager> goToClosestVillage(float speedModifier, int closeEnoughDistance) {
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                if (Pois.isVillage(level, bx(body), by(body), bz(body))) {
                    return false;
                }
                int toVillage = Pois.sectionsToVillage(level, bx(body) >> 4, by(body) >> 4, bz(body) >> 4);
                Vec3 target = null;
                for (int j = 0; j < 5; j++) {
                    Vec3 land = RandomPos.landPos(
                        (AiMob) body,
                        15,
                        7,
                        p -> -Pois.sectionsToVillage(level, p[0] >> 4, p[1] >> 4, p[2] >> 4));
                    if (land != null) {
                        int d = Pois.sectionsToVillage(
                            level,
                            MathHelper.floor_double(land.xCoord) >> 4,
                            MathHelper.floor_double(land.yCoord) >> 4,
                            MathHelper.floor_double(land.zCoord) >> 4);
                        if (d < toVillage) {
                            target = land;
                            break;
                        }
                        if (d == toVillage) {
                            target = land;
                        }
                    }
                }
                if (target != null) {
                    Brain.of(body)
                        .setMemory(Memory.WALK_TARGET, new WalkTarget(target, speedModifier, closeEnoughDistance));
                }
                return true;
            });
    }

    /** SocializeAtBell: near its bell (4), one time in 100, a villager it sees within 32 is gone to. */
    private static OneShot<EntityVillager> socializeAtBell() {
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, REGISTERED, Memory.LOOK_TARGET, REGISTERED, Memory.MEETING_POINT, PRESENT,
                Memory.NEAREST_VISIBLE_LIVING_ENTITIES, PRESENT, Memory.INTERACTION_TARGET, ABSENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                int[] g = Brain.of(body)
                    .getMemory(Memory.MEETING_POINT)
                    .get();
                NearestVisibleLivingEntities visible = Brain.of(body)
                    .getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES)
                    .get();
                if (level.rand.nextInt(100) == 0 && sameDimension(level, g) && closerToCenterThan(g, body, 4.0D)
                    && visible.findClosest(VillagerAi::isVillager)
                        .isPresent()) {
                    Optional<EntityLivingBase> mob = visible
                        .findClosest(m -> isVillager(m) && m.getDistanceSqToEntity(body) <= 32.0D);
                    if (mob.isPresent()) {
                        Brain.of(body)
                            .setMemory(Memory.INTERACTION_TARGET, mob.get());
                        Brain.of(body)
                            .setMemory(Memory.LOOK_TARGET, new PositionTracker.EntityTracker(mob.get(), true));
                        Brain.of(body)
                            .setMemory(
                                Memory.WALK_TARGET,
                                new WalkTarget(new PositionTracker.EntityTracker(mob.get(), false), 0.3F, 1));
                    }
                    return true;
                }
                return false;
            });
    }

    /** Villagers trading gossip and spare food and items. */
    static final class TradeWithVillager extends Behavior<EntityVillager> {

        private Set<String> trades = Collections.emptySet();

        TradeWithVillager() {
            super(Behaviors.mem(Memory.INTERACTION_TARGET, PRESENT, Memory.NEAREST_VISIBLE_LIVING_ENTITIES, PRESENT));
        }

        private static EntityVillager target(EntityVillager body) {
            Optional<EntityLivingBase> t = Brain.of(body)
                .getMemory(Memory.INTERACTION_TARGET);
            return t.isPresent() && t.get() instanceof EntityVillager && !Villagers.foreign(t.get())
                && Behaviors.entityIsVisible(Brain.of(body), t.get()) ? (EntityVillager) t.get() : null;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            return target(body) != null;
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return target(body) != null;
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            EntityVillager t = target(body);
            Behaviors.lockGazeAndWalkToEachOther(body, t, 0.5F, 2);
            this.trades = new HashSet<>(Villagers.requestedItems(t));
            this.trades.removeAll(Villagers.requestedItems(body));
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            EntityVillager t = target(body);
            if (t == null || body.getDistanceSqToEntity(t) > 5.0D) {
                return;
            }
            Behaviors.lockGazeAndWalkToEachOther(body, t, 0.5F, 2);
            Villagers.gossip(body, t, timestamp);
            boolean farmer = "farmer".equals(Villagers.professionId(body));
            if (Villagers.hasExcessFood(body) && (farmer || Villagers.wantsMoreFood(t))) {
                throwHalfStack(body, Villagers::isFood, t);
            }
            if (farmer && Villagers.countItem(body, Items.wheat, -1) > Items.wheat.getItemStackLimit() / 2) {
                throwHalfStack(body, s -> s.getItem() == Items.wheat, t);
            }
            if (!this.trades.isEmpty()) {
                List<String> refs = new ArrayList<>(this.trades);
                throwHalfStack(body, s -> Refs.matchesAny(refs, s), t);
            }
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.INTERACTION_TARGET);
        }

        private static void throwHalfStack(EntityVillager v, Predicate<ItemStack> test, EntityLivingBase target) {
            ItemStack[] inv = Villagers.state(v).inventory;
            ItemStack toThrow = null;
            for (int i = 0; i < inv.length; i++) {
                ItemStack s = inv[i];
                if (s == null || !test.test(s)) {
                    continue;
                }
                int count;
                if (s.stackSize > s.getMaxStackSize() / 2) {
                    count = s.stackSize / 2;
                } else if (s.stackSize > 24) {
                    count = s.stackSize - 24;
                } else {
                    continue;
                }
                toThrow = s.splitStack(count);
                if (s.stackSize <= 0) {
                    inv[i] = null;
                }
                break;
            }
            if (toThrow != null) {
                Behaviors.throwItem(v, toThrow, Vec3.createVectorHelper(target.posX, target.posY, target.posZ));
            }
        }
    }

    /** Breeds with another villager when a free bed is available for the baby. */
    static final class VillagerMakeLove extends Behavior<EntityVillager> {

        private long birthTimestamp;

        VillagerMakeLove() {
            super(Behaviors.mem(Memory.BREED_TARGET, PRESENT, Memory.NEAREST_VISIBLE_LIVING_ENTITIES, PRESENT), 350, 350);
        }

        private static EntityVillager target(EntityVillager body) {
            Optional<net.minecraft.entity.EntityAgeable> t = Brain.of(body)
                .getMemory(Memory.BREED_TARGET);
            return t.isPresent() && t.get() instanceof EntityVillager && !Villagers.foreign(t.get())
                ? (EntityVillager) t.get()
                : null;
        }

        private static boolean possible(EntityVillager body) {
            EntityVillager t = target(body);
            return t != null && Behaviors.entityIsVisible(Brain.of(body), t) && Villagers.canBreed(body)
                && Villagers.canBreed(t);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityVillager body) {
            return possible(body);
        }

        @Override
        protected boolean canStillUse(World level, EntityVillager body, long timestamp) {
            return timestamp <= this.birthTimestamp && possible(body);
        }

        @Override
        protected void start(World level, EntityVillager body, long timestamp) {
            EntityVillager t = target(body);
            Behaviors.lockGazeAndWalkToEachOther(body, t, 0.5F, 2);
            level.setEntityState(t, (byte) 18);
            level.setEntityState(body, (byte) 18);
            this.birthTimestamp = timestamp + 275 + body.getRNG()
                .nextInt(50);
        }

        @Override
        protected void tick(World level, EntityVillager body, long timestamp) {
            EntityVillager t = target(body);
            if (t == null || body.getDistanceSqToEntity(t) > 5.0D) {
                return;
            }
            Behaviors.lockGazeAndWalkToEachOther(body, t, 0.5F, 2);
            if (timestamp >= this.birthTimestamp) {
                Villagers.eatAndDigestFood(body);
                Villagers.eatAndDigestFood(t);
                tryToGiveBirth(level, body, t);
            } else if (body.getRNG()
                .nextInt(35) == 0) {
                level.setEntityState(t, (byte) 12);
                level.setEntityState(body, (byte) 12);
            }
        }

        private static void tryToGiveBirth(World level, EntityVillager body, EntityVillager target) {
            Pois.Poi bed = Pois.take(level, bx(body), by(body), bz(body), 48, t -> t == Pois.HOME, p -> {
                Path path = ai(body).navigation.createPath(p.x, p.y, p.z, Pois.validRange(p.type));
                return path != null && path.canReach();
            });
            if (bed == null) {
                level.setEntityState(target, (byte) 13);
                level.setEntityState(body, (byte) 13);
                return;
            }
            EntityVillager child = (EntityVillager) body.createChild(target);
            if (child == null) {
                Pois.release(level, bed.x, bed.y, bed.z);
                return;
            }
            body.setGrowingAge(6000);
            target.setGrowingAge(6000);
            child.setGrowingAge(-24000);
            child.setLocationAndAngles(body.posX, body.posY, body.posZ, 0.0F, 0.0F);
            level.spawnEntityInWorld(child);
            level.setEntityState(child, (byte) 12);
            Brain.of(child)
                .setMemory(Memory.HOME, global(level, bed.x, bed.y, bed.z));
        }

        @Override
        protected void stop(World level, EntityVillager body, long timestamp) {
            Brain.of(body)
                .eraseMemory(Memory.BREED_TARGET);
        }
    }

    // ------------------------------------------------------------------ panic and hiding

    /** VillagerCalmDown: not hurt lately, no hostile, who hurt it farther than 6: back to its day. */
    private static OneShot<EntityVillager> calmDown() {
        return OneShot.create(
            Behaviors.mem(Memory.HURT_BY, REGISTERED, Memory.HURT_BY_ENTITY, REGISTERED, Memory.NEAREST_HOSTILE,
                REGISTERED),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                Brain<EntityVillager> brain = Brain.of(body);
                Optional<EntityLivingBase> by = brain.getMemory(Memory.HURT_BY_ENTITY);
                boolean scared = brain.hasMemoryValue(Memory.HURT_BY) || brain.hasMemoryValue(Memory.NEAREST_HOSTILE)
                    || by.isPresent() && by.get()
                        .getDistanceSqToEntity(body) <= 36.0D;
                if (!scared) {
                    brain.eraseMemory(Memory.HURT_BY);
                    brain.eraseMemory(Memory.HURT_BY_ENTITY);
                    updateActivityFromSchedule(body);
                }
                return true;
            });
    }

    /** Picks a nearby bed, a random one or its home as a hiding place and walks there. */
    private static OneShot<EntityVillager> locateHidingPlace(int radius, float speedModifier, int closeEnoughDist) {
        return OneShot.create(
            Behaviors.mem(Memory.WALK_TARGET, ABSENT, Memory.HOME, REGISTERED, Memory.HIDING_PLACE, REGISTERED,
                Memory.PATH, REGISTERED, Memory.LOOK_TARGET, REGISTERED, Memory.BREED_TARGET, REGISTERED,
                Memory.INTERACTION_TARGET, REGISTERED),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                Brain<EntityVillager> brain = Brain.of(body);
                int[] pos = null;
                Pois.Poi near = Pois.find(level, bx(body), by(body), bz(body), closeEnoughDist + 1, t -> t == Pois.HOME,
                    p -> true, Pois.Occupancy.ANY);
                if (near != null && closerToCenterThan(new int[] { 0, near.x, near.y, near.z }, body, closeEnoughDist)) {
                    pos = near.pos();
                }
                if (pos == null) {
                    Pois.Poi r = Pois.getRandom(level, bx(body), by(body), bz(body), radius, t -> t == Pois.HOME,
                        Pois.Occupancy.ANY, body.getRNG());
                    if (r != null) {
                        pos = r.pos();
                    }
                }
                if (pos == null) {
                    Optional<int[]> home = brain.getMemory(Memory.HOME);
                    if (home.isPresent()) {
                        pos = new int[] { home.get()[1], home.get()[2], home.get()[3] };
                    }
                }
                if (pos != null) {
                    brain.eraseMemory(Memory.PATH);
                    brain.eraseMemory(Memory.LOOK_TARGET);
                    brain.eraseMemory(Memory.BREED_TARGET);
                    brain.eraseMemory(Memory.INTERACTION_TARGET);
                    brain.setMemory(Memory.HIDING_PLACE, global(level, pos[0], pos[1], pos[2]));
                    if (!closerToCenterThan(new int[] { 0, pos[0], pos[1], pos[2] }, body, closeEnoughDist)) {
                        brain.setMemory(
                            Memory.WALK_TARGET,
                            new WalkTarget(new PositionTracker.BlockPosTracker(pos[0], pos[1], pos[2]), speedModifier,
                                closeEnoughDist));
                    }
                }
                return true;
            });
    }

    /** Ends hiding after a while near the hiding place, or after 300 ticks without one. */
    private static OneShot<EntityVillager> setHiddenState(int seconds, int closeEnoughDist) {
        int stayHiddenTicks = seconds * 20;
        int[] ticksHidden = { 0 };
        return OneShot.create(
            Behaviors.mem(Memory.HIDING_PLACE, REGISTERED, Memory.HEARD_BELL_TIME, PRESENT),
            (OneShot.Trigger<EntityVillager>) (level, body, timestamp) -> {
                Brain<EntityVillager> brain = Brain.of(body);
                long triggered = brain.getMemory(Memory.HEARD_BELL_TIME)
                    .get();
                boolean timedOut = triggered + 300L <= timestamp;
                if (ticksHidden[0] <= stayHiddenTicks && !timedOut) {
                    Optional<int[]> place = brain.getMemory(Memory.HIDING_PLACE);
                    if (!place.isPresent()) {
                        return false;
                    }
                    int[] g = place.get();
                    double dx = g[1] - bx(body), dy = g[2] - by(body), dz = g[3] - bz(body);
                    if (dx * dx + dy * dy + dz * dz < closeEnoughDist * closeEnoughDist) {
                        ticksHidden[0]++;
                    }
                    return true;
                }
                brain.eraseMemory(Memory.HEARD_BELL_TIME);
                brain.eraseMemory(Memory.HIDING_PLACE);
                updateActivityFromSchedule(body);
                ticksHidden[0] = 0;
                return true;
            });
    }
}
