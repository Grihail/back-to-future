package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.BodyRotationControl;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.PositionTracker;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.entity.ai.brain.WalkTarget;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/**
 * 26.3's Sniffer, run by its brain (SnifferAi): 1.9 by 1.75, eyes at 1.05 (a baby, the snifflet, half of it), health
 * 14, speed 0.1; a baby takes 48000 ticks to grow up (getBabyStartAge). It strolls, looks at players within 6, follows
 * one holding torchflower seeds (sniffer_food, 2.5 away as a baby, 3.5 grown) and is bred and grown with them; bred,
 * the pair lays a sniffer egg (block/BlockSnifferEgg) instead of a baby, with the plop sound. Now and then it scents
 * the air (40 to 80 ticks), or, grown, sniffs the ground (40 to 80 ticks, out of its 8 minute cooldown): done, it looks
 * 10 to 18 blocks away (five tries of LandRandomPos) for a block it can dig in (sniffer_diggable_block) it has not dug
 * in (the last 20, kept in its brain), reachable, and searches its way there (up to 30 s); there, if the block under
 * its head (2.25 ahead) is one, it digs (160 to 180 ticks: its particles from 1.7 s to 6 s, the seed dropped at its
 * head 6 s in, one of gameplay/sniffer_digging), the cooldown starts, it stands up (40 ticks), remembers the place and
 * is happy (40 to 100 ticks). Being tempted, panicking, in water or love, off the ground, riding or leashed stops it;
 * digging, it is 0.4 lower (eyes at 0.81). Hurt, it panics at twice its speed, forgetting where it went. It is leashed
 * by four ropes to a happy ghast (supportQuadLeash).
 * <p>
 * 1.7.10's ways: the state goes as a byte of the DataWatcher (its change starts the client's animations and resizes
 * it, as onSyncedDataUpdated); no world border; the digging sound's entity event 63 starts it on the client
 * (client/SnifferSound). Natural spawns: none in 26.3 either (its eggs come from warm ocean ruins' suspicious sand,
 * docs/reverworld-integration.md).
 */
public class EntitySniffer extends EntityModAnimal implements BrainMob {

    public static final int BABY_START_AGE = -48000;
    private static final float ADULT_WIDTH = 1.9F, ADULT_HEIGHT = 1.75F, ADULT_EYE_HEIGHT = 1.05F;
    /** DIGGING_DIMENSIONS: 0.4 lower, eyes at 0.81. */
    private static final float DIGGING_BB_HEIGHT_OFFSET = 0.4F, DIGGING_EYE_HEIGHT = 0.81F;
    private static final float BABY_SCALE = 0.5F;
    private static final long DIGGING_PARTICLES_DELAY_TICKS = 1700L;
    private static final long DIGGING_PARTICLES_DURATION_TICKS = 6000L;
    private static final int DIGGING_PARTICLES_AMOUNT = 30;
    private static final int DIGGING_DROP_SEED_OFFSET_TICKS = 120;
    /** The entity event that starts the digging sound (ClientPacketListener: SnifferSoundInstance). */
    public static final byte DIGGING_SOUND_EVENT = 63;
    private static final int EXPLORED_POSITIONS = 20;

    // SnifferAi
    private static final int MAX_LOOK_DISTANCE = 6;
    private static final int SNIFFING_COOLDOWN_TICKS = 9600;
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 1.0F;
    private static final float SPEED_MULTIPLIER_WHEN_PANICKING = 2.0F;
    private static final float SPEED_MULTIPLIER_WHEN_SNIFFING = 1.25F;
    private static final float SPEED_MULTIPLIER_WHEN_TEMPTED = 1.25F;

    /** Sniffer$State, its id the DataWatcher's byte. */
    private static final int DATA_STATE = 16;

    public enum State {
        IDLING,
        FEELING_HAPPY,
        SCENTING,
        SNIFFING,
        SEARCHING,
        DIGGING,
        RISING;

        /** BY_ID (OutOfBoundsStrategy.ZERO). */
        static State byId(int id) {
            State[] all = values();
            return id >= 0 && id < all.length ? all[id] : IDLING;
        }
    }

    private final Brain<EntitySniffer> brain;
    private final BodyRotationControl bodyControl;
    /** DATA_DROP_SEED_AT_TICK: the server's tick its seed drops at. */
    private int dropSeedAtTick;
    /** The client's last state: its change restarts the animations (onSyncedDataUpdated). */
    private State lastState = State.IDLING;
    public final AnimationState feelingHappyAnimationState = new AnimationState();
    public final AnimationState scentingAnimationState = new AnimationState();
    public final AnimationState sniffingAnimationState = new AnimationState();
    public final AnimationState diggingAnimationState = new AnimationState();
    public final AnimationState risingAnimationState = new AnimationState();

    public EntitySniffer(World world) {
        super(world);
        setSize(ADULT_WIDTH, ADULT_HEIGHT);
        // getBoundingBoxForCulling: its box grown 0.6, which 1.7.10 has not (client/RenderSniffer)
        this.ignoreFrustumCheck = world != null && world.isRemote;
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.navigation.setCanFloat(true);
        // Animal's
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.ai.setPathfindingMalus(PathType.POWDER_SNOW, -1.0F);
        // Sniffer's
        this.ai.setPathfindingMalus(PathType.WATER, -1.0F);
        this.ai.setPathfindingMalus(PathType.ON_TOP_OF_POWDER_SNOW, -1.0F);
        this.ai.setPathfindingMalus(PathType.DAMAGE_CAUTIOUS, -1.0F);
        this.bodyControl = new BodyRotationControl(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntitySniffer>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Players<>(),
                new Sensor.Tempting<>(EntitySniffer::isFood, 10.0D)));
        this.brain.registerMemories(
            Memory.SNIFFER_EXPLORED_POSITIONS,
            Memory.SNIFFER_SNIFFING_TARGET,
            Memory.SNIFFER_DIGGING,
            Memory.SNIFFER_HAPPY,
            Memory.SNIFF_COOLDOWN);
        addActivities();
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntitySniffer.class, "sniffer", 54, mod, 160, 3, true);
    }

    // ------------------------------------------------------------------ the sniffer's data (sniffers.json)

    public static final class Data {

        /** sniffer_food (items), sniffer_diggable_block, sniffer_egg_hatch_boost (blocks), gameplay/sniffer_digging. */
        public List<String> food = Collections.emptyList();
        public List<String> diggable = Collections.emptyList();
        public List<String> hatch_boost = Collections.emptyList();
        public List<String> digging = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntitySniffer.class.getResourceAsStream("/assets/futureold/sniffers.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("sniffers.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** sniffer_food: the torchflower seeds. */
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
        this.dataWatcher.addObject(DATA_STATE, (byte) State.IDLING.ordinal());
    }

    /** createAttributes: Animal's (follow range 16, tempt range 10), speed 0.1, health 14. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(14.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.1F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    /** getDefaultDimensions: digging 0.4 lower; a baby half (getAgeScale). */
    @Override
    public void setScaleForAge(boolean child) {
        float scale = child ? BABY_SCALE : 1.0F;
        float h = getState() == State.DIGGING ? ADULT_HEIGHT - DIGGING_BB_HEIGHT_OFFSET : ADULT_HEIGHT;
        EntityHoglin.resize(this, ADULT_WIDTH * scale, h * scale);
    }

    @Override
    public float getEyeHeight() {
        float scale = isChild() ? BABY_SCALE : 1.0F;
        return (getState() == State.DIGGING ? DIGGING_EYE_HEIGHT : ADULT_EYE_HEIGHT) * scale;
    }

    /** AgeableMob.setBaby(true): its getBabyStartAge. */
    public void setBaby() {
        setGrowingAge(BABY_START_AGE);
    }

    @Override
    public int getMaxHeadYRot() {
        return 50;
    }

    // ------------------------------------------------------------------ the state

    public State getState() {
        return State.byId(this.dataWatcher.getWatchableObjectByte(DATA_STATE));
    }

    private void setState(State state) {
        if (state != getState()) {
            this.dataWatcher.updateObject(DATA_STATE, (byte) state.ordinal());
            setScaleForAge(isChild());
        }
    }

    public boolean isSearching() {
        return getState() == State.SEARCHING;
    }

    public boolean isTempted() {
        return this.brain.hasMemoryValue(Memory.TEMPTING_PLAYER);
    }

    /** canSniff: not tempted, panicking, in water or love, on the ground, not riding nor leashed. */
    public boolean canSniff() {
        return !isTempted() && !isPanicking() && !isInWater() && !isInLove() && this.onGround
            && this.ridingEntity == null && !getLeashed();
    }

    /** canPlayDiggingSound: digging or searching. */
    public boolean canPlayDiggingSound() {
        return getState() == State.DIGGING || getState() == State.SEARCHING;
    }

    /** getHeadPosition: 2.25 ahead (getForward: of its own turn and pitch). */
    private double[] headPosition() {
        float pitch = this.rotationPitch * (float) (Math.PI / 180.0D);
        float yaw = this.rotationYaw * (float) (Math.PI / 180.0D);
        double fx = -MathHelper.sin(yaw) * MathHelper.cos(pitch);
        double fz = MathHelper.cos(yaw) * MathHelper.cos(pitch);
        return new double[] { this.posX + fx * 2.25D, this.posZ + fz * 2.25D };
    }

    /** getHeadBlock: the block of the head's place, 0.2 over its feet. */
    private int[] headBlock() {
        double[] h = headPosition();
        return new int[] { MathHelper.floor_double(h[0]), MathHelper.floor_double(this.boundingBox.minY + 0.2D),
            MathHelper.floor_double(h[1]) };
    }

    /** transitionTo: the state, with its sound (happy, sniffing, standing up; scenting higher for a baby). */
    public EntitySniffer transitionTo(State state) {
        switch (state) {
            case FEELING_HAPPY:
                playSound(sound("happy"), 1.0F, 1.0F);
                break;
            case SCENTING:
                playSound(sound("scenting"), 1.0F, isChild() ? 1.3F : 1.0F);
                break;
            case SNIFFING:
                playSound(sound("sniffing"), 1.0F, 1.0F);
                break;
            case DIGGING:
                // onDiggingStart: the seed's tick, the digging sound's event
                this.dropSeedAtTick = this.ticksExisted + DIGGING_DROP_SEED_OFFSET_TICKS;
                this.worldObj.setEntityState(this, DIGGING_SOUND_EVENT);
                break;
            case RISING:
                playSound(sound("digging_stop"), 1.0F, 1.0F);
                break;
            default:
                break;
        }
        setState(state);
        return this;
    }

    /** onDiggingComplete: done, the place it stands on is remembered. */
    EntitySniffer onDiggingComplete(boolean success) {
        if (success) {
            storeExploredPosition(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.boundingBox.minY - 1.0E-5D),
                MathHelper.floor_double(this.posZ));
        }
        return this;
    }

    /**
     * calculateDigPosition: of five random places on land 10, 12 ... 18 away (3 up and down), the first whose block
     * below it can dig in.
     */
    Optional<int[]> calculateDigPosition() {
        for (int idx = 0; idx < 5; idx++) {
            Vec3 v = RandomPos.landPos(this, 10 + 2 * idx, 3);
            if (v == null) {
                continue;
            }
            int[] p = { MathHelper.floor_double(v.xCoord), MathHelper.floor_double(v.yCoord) - 1,
                MathHelper.floor_double(v.zCoord) };
            if (canDig(p)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /** canDig: not panicking or tempted, grown, out of water, on the ground, not riding, its head over a dig. */
    boolean canDig() {
        if (isPanicking() || isTempted() || isChild() || isInWater() || !this.onGround || this.ridingEntity != null) {
            return false;
        }
        int[] head = headBlock();
        return canDig(new int[] { head[0], head[1] - 1, head[2] });
    }

    /** A block of sniffer_diggable_block it has not dug in, a path reaching it. */
    private boolean canDig(int[] p) {
        if (!ModBlocks.isAny(data().diggable, this.worldObj, p[0], p[1], p[2])) {
            return false;
        }
        int dim = this.worldObj.provider.dimensionId;
        for (int[] g : exploredPositions()) {
            if (g[0] == dim && g[1] == p[0] && g[2] == p[1] && g[3] == p[2]) {
                return false;
            }
        }
        Path path = this.ai.navigation.createPath(p[0], p[1], p[2], 1);
        return path != null && path.canReach();
    }

    /** dropSeed: at its tick, one of gameplay/sniffer_digging at the head's block (its corner), its sound. */
    private void dropSeed() {
        if (this.worldObj.isRemote || this.dropSeedAtTick != this.ticksExisted) {
            return;
        }
        int[] head = headBlock();
        List<String> loot = data().digging;
        if (!loot.isEmpty()) {
            ItemStack stack = Refs.stack(loot.get(this.rand.nextInt(loot.size())), 1);
            if (stack != null) {
                EntityItem item = new EntityItem(this.worldObj, head[0], head[1], head[2], stack);
                item.delayBeforeCanPickup = 10;
                this.worldObj.spawnEntityInWorld(item);
            }
        }
        playSound(sound("drop_seed"), 1.0F, 1.0F);
    }

    /**
     * emitDiggingParticles: from 1.7 s into the digging to 6, 30 pieces of the block under the head a tick (unless it
     * is unseen), with its hit sound each 10 ticks (the client's); a vibration each 10 ticks.
     */
    private void emitDiggingParticles() {
        int[] head = headBlock();
        if (this.worldObj.isRemote) {
            long t = this.diggingAnimationState.getTimeInMillis(this.ticksExisted);
            if (t > DIGGING_PARTICLES_DELAY_TICKS && t < DIGGING_PARTICLES_DURATION_TICKS) {
                Block below = this.worldObj.getBlock(head[0], head[1] - 1, head[2]);
                int meta = this.worldObj.getBlockMetadata(head[0], head[1] - 1, head[2]);
                if (below.getRenderType() != -1 && below.getMaterial() != net.minecraft.block.material.Material.air) {
                    for (int i = 0; i < DIGGING_PARTICLES_AMOUNT; i++) {
                        this.worldObj.spawnParticle(
                            "blockcrack_" + Block.getIdFromBlock(below) + "_" + meta,
                            head[0] + 0.5D,
                            head[1] + 0.5D - 0.65D,
                            head[2] + 0.5D,
                            0.0D,
                            0.0D,
                            0.0D);
                    }
                    if (this.ticksExisted % 10 == 0) {
                        this.worldObj.playSound(
                            this.posX,
                            this.posY,
                            this.posZ,
                            below.stepSound.getStepResourcePath(),
                            0.5F,
                            0.5F,
                            false);
                    }
                }
            }
        } else if (this.ticksExisted % 10 == 0) {
            Vibrations.emit(this.worldObj, head[0] + 0.5D, head[1] + 0.5D, head[2] + 0.5D, 4, this); // entity_action
        }
    }

    /** storeExploredPosition: first in the list, after the last 20. */
    private void storeExploredPosition(int x, int y, int z) {
        List<int[]> updated = new ArrayList<>();
        updated.add(new int[] { this.worldObj.provider.dimensionId, x, y, z });
        List<int[]> old = exploredPositions();
        updated.addAll(old.subList(0, Math.min(EXPLORED_POSITIONS, old.size())));
        this.brain.setMemory(Memory.SNIFFER_EXPLORED_POSITIONS, updated);
    }

    private List<int[]> exploredPositions() {
        return this.brain.getMemory(Memory.SNIFFER_EXPLORED_POSITIONS)
            .orElse(Collections.<int[]>emptyList());
    }

    // ------------------------------------------------------------------ the brain (SnifferAi)

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    /** resetSniffing: no digging or sniffing target, idling. */
    private static EntitySniffer resetSniffing(EntitySniffer body) {
        body.brain.eraseMemory(Memory.SNIFFER_DIGGING);
        body.brain.eraseMemory(Memory.SNIFFER_SNIFFING_TARGET);
        return body.transitionTo(State.IDLING);
    }

    /** SnifferAi.getActivities. */
    private void addActivities() {
        Brain<EntitySniffer> b = this.brain;
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntitySniffer>(0.8F),
            new Behaviors.AnimalPanic<EntitySniffer>(SPEED_MULTIPLIER_WHEN_PANICKING) {

                /** SnifferAi$1. */
                @Override
                protected void start(World level, EntitySniffer body, long timestamp) {
                    resetSniffing(body);
                    super.start(level, body, timestamp);
                }
            },
            new Behaviors.MoveToTargetSink<EntitySniffer>(500, 700),
            new Behaviors.CountDownCooldownTicks<EntitySniffer>(Memory.TEMPTATION_COOLDOWN_TICKS));
        b.addActivity(
            Activity.IDLE,
            Behaviors.mem(Memory.SNIFFER_DIGGING, Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            new Behaviors.AnimalMakeLove<EntitySniffer>(EntitySniffer.class) {

                /** SnifferAi$2. */
                @Override
                protected void start(World level, EntitySniffer body, long timestamp) {
                    resetSniffing(body);
                    super.start(level, body, timestamp);
                }
            },
            1,
            new Behaviors.FollowTemptation<EntitySniffer>(
                mob -> SPEED_MULTIPLIER_WHEN_TEMPTED,
                mob -> mob.isChild() ? 2.5D : 3.5D,
                false) {

                /** SnifferAi$3. */
                @Override
                protected void start(World level, EntitySniffer body, long timestamp) {
                    resetSniffing(body);
                    super.start(level, body, timestamp);
                }
            },
            2,
            new Behaviors.LookAtTargetSink<EntitySniffer>(45, 90),
            3,
            new FeelingHappy(40, 100),
            4,
            GateBehavior.<EntitySniffer>runOne(
                Collections.emptyMap(),
                Behaviors.<EntitySniffer>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3),
                2,
                new Scenting(40, 80),
                1,
                new Sniffing(40, 80),
                1,
                Behaviors.<EntitySniffer>setEntityLookTarget(Behaviors.PLAYER, MAX_LOOK_DISTANCE),
                1,
                Behaviors.<EntitySniffer>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
                1,
                new Behaviors.DoNothing<EntitySniffer>(5, 20),
                2));
        b.addActivity(
            Activity.SNIFF,
            Behaviors.mem(
                Memory.IS_PANICKING,
                Memory.Status.VALUE_ABSENT,
                Memory.SNIFFER_SNIFFING_TARGET,
                Memory.Status.VALUE_PRESENT,
                Memory.WALK_TARGET,
                Memory.Status.VALUE_PRESENT),
            Brain.none(),
            0,
            new Searching());
        b.addActivity(
            Activity.DIG,
            Behaviors.mem(
                Memory.IS_PANICKING,
                Memory.Status.VALUE_ABSENT,
                Memory.WALK_TARGET,
                Memory.Status.VALUE_ABSENT,
                Memory.SNIFFER_DIGGING,
                Memory.Status.VALUE_PRESENT),
            Brain.none(),
            0,
            new Digging(160, 180),
            0,
            new FinishedDigging(40));
    }

    /** SnifferAi$Digging: while it can dig and is not in love; done, the sniffing cooldown (8 minutes). */
    private static final class Digging extends Behavior<EntitySniffer> {

        Digging(int min, int max) {
            super(
                Behaviors.mem(
                    Memory.IS_PANICKING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_DIGGING,
                    Memory.Status.VALUE_PRESENT,
                    Memory.SNIFF_COOLDOWN,
                    Memory.Status.VALUE_ABSENT),
                min,
                max);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntitySniffer sniffer) {
            return sniffer.canSniff();
        }

        @Override
        protected boolean canStillUse(World level, EntitySniffer sniffer, long timestamp) {
            return sniffer.brain.hasMemoryValue(Memory.SNIFFER_DIGGING) && sniffer.canDig() && !sniffer.isInLove();
        }

        @Override
        protected void start(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.DIGGING);
        }

        @Override
        protected void stop(World level, EntitySniffer sniffer, long timestamp) {
            if (timedOut(timestamp)) {
                sniffer.brain.setMemoryWithExpiry(Memory.SNIFF_COOLDOWN, Boolean.TRUE, SNIFFING_COOLDOWN_TICKS);
            } else {
                resetSniffing(sniffer);
            }
        }
    }

    /** SnifferAi$FeelingHappy: happy while it remembers it is (40 to 100 ticks). */
    private static final class FeelingHappy extends Behavior<EntitySniffer> {

        FeelingHappy(int min, int max) {
            super(Behaviors.mem(Memory.SNIFFER_HAPPY, Memory.Status.VALUE_PRESENT), min, max);
        }

        @Override
        protected boolean canStillUse(World level, EntitySniffer sniffer, long timestamp) {
            return true;
        }

        @Override
        protected void start(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.FEELING_HAPPY);
        }

        @Override
        protected void stop(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.IDLING);
            sniffer.brain.eraseMemory(Memory.SNIFFER_HAPPY);
        }
    }

    /** SnifferAi$FinishedDigging: standing up (40 ticks); done, the place remembered and it happy. */
    private static final class FinishedDigging extends Behavior<EntitySniffer> {

        FinishedDigging(int duration) {
            super(
                Behaviors.mem(
                    Memory.IS_PANICKING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_DIGGING,
                    Memory.Status.VALUE_PRESENT,
                    Memory.SNIFF_COOLDOWN,
                    Memory.Status.VALUE_PRESENT),
                duration,
                duration);
        }

        @Override
        protected boolean canStillUse(World level, EntitySniffer sniffer, long timestamp) {
            return sniffer.brain.hasMemoryValue(Memory.SNIFFER_DIGGING);
        }

        @Override
        protected void start(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.RISING);
        }

        @Override
        protected void stop(World level, EntitySniffer sniffer, long timestamp) {
            boolean finished = timedOut(timestamp);
            sniffer.transitionTo(State.IDLING)
                .onDiggingComplete(finished);
            sniffer.brain.eraseMemory(Memory.SNIFFER_DIGGING);
            sniffer.brain.setMemory(Memory.SNIFFER_HAPPY, Boolean.TRUE);
        }
    }

    /** SnifferAi$Scenting: not tempted, digging, sniffing, happy or breeding (40 to 80 ticks). */
    private static final class Scenting extends Behavior<EntitySniffer> {

        Scenting(int min, int max) {
            super(
                Behaviors.mem(
                    Memory.IS_PANICKING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_DIGGING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_SNIFFING_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_HAPPY,
                    Memory.Status.VALUE_ABSENT,
                    Memory.BREED_TARGET,
                    Memory.Status.VALUE_ABSENT),
                min,
                max);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntitySniffer sniffer) {
            return !sniffer.isTempted();
        }

        @Override
        protected boolean canStillUse(World level, EntitySniffer sniffer, long timestamp) {
            return true;
        }

        @Override
        protected void start(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.SCENTING);
        }

        @Override
        protected void stop(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.IDLING);
        }
    }

    /**
     * SnifferAi$Searching: on its way to where it sniffed (up to 600 ticks), while it may sniff and walks there; done,
     * it digs if it can.
     */
    private static final class Searching extends Behavior<EntitySniffer> {

        Searching() {
            super(
                Behaviors.mem(
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_PRESENT,
                    Memory.IS_PANICKING,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_SNIFFING_TARGET,
                    Memory.Status.VALUE_PRESENT),
                600);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntitySniffer sniffer) {
            return sniffer.canSniff();
        }

        @Override
        protected boolean canStillUse(World level, EntitySniffer sniffer, long timestamp) {
            if (!sniffer.canSniff()) {
                sniffer.transitionTo(State.IDLING);
                return false;
            }
            Optional<int[]> walkTarget = sniffer.brain.getMemory(Memory.WALK_TARGET)
                .map(WalkTarget::getTarget)
                .map(PositionTracker::currentBlockPosition);
            Optional<int[]> sniffingTarget = sniffer.brain.getMemory(Memory.SNIFFER_SNIFFING_TARGET);
            return walkTarget.isPresent() && sniffingTarget.isPresent()
                && Arrays.equals(sniffingTarget.get(), walkTarget.get());
        }

        @Override
        protected void start(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.SEARCHING);
        }

        @Override
        protected void stop(World level, EntitySniffer sniffer, long timestamp) {
            if (sniffer.canDig() && sniffer.canSniff()) {
                sniffer.brain.setMemory(Memory.SNIFFER_DIGGING, Boolean.TRUE);
            }
            sniffer.brain.eraseMemory(Memory.WALK_TARGET);
            sniffer.brain.eraseMemory(Memory.SNIFFER_SNIFFING_TARGET);
        }
    }

    /**
     * SnifferAi$Sniffing: grown and able to sniff, with nowhere to go, out of the cooldown (40 to 80 ticks); done, it
     * walks to a place to dig, if it finds one.
     */
    private static final class Sniffing extends Behavior<EntitySniffer> {

        Sniffing(int min, int max) {
            super(
                Behaviors.mem(
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFFER_SNIFFING_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.SNIFF_COOLDOWN,
                    Memory.Status.VALUE_ABSENT),
                min,
                max);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntitySniffer body) {
            return !body.isChild() && body.canSniff();
        }

        @Override
        protected boolean canStillUse(World level, EntitySniffer body, long timestamp) {
            return body.canSniff();
        }

        @Override
        protected void start(World level, EntitySniffer sniffer, long timestamp) {
            sniffer.transitionTo(State.SNIFFING);
        }

        @Override
        protected void stop(World level, EntitySniffer sniffer, long timestamp) {
            boolean finished = timedOut(timestamp);
            sniffer.transitionTo(State.IDLING);
            if (finished) {
                sniffer.calculateDigPosition()
                    .ifPresent(p -> {
                        sniffer.brain.setMemory(Memory.SNIFFER_SNIFFING_TARGET, p);
                        sniffer.brain.setMemory(
                            Memory.WALK_TARGET,
                            new WalkTarget(
                                new PositionTracker.BlockPosTracker(p[0], p[1], p[2]),
                                SPEED_MULTIPLIER_WHEN_SNIFFING,
                                0));
                    });
            }
        }
    }

    /** customServerAiStep: the brain, then its activity (SnifferAi.updateActivity). */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.DIG, Activity.SNIFF, Activity.IDLE));
    }

    /** onPathfindingStart: water is no worse than land while it burns or is in water. */
    @Override
    public void onPathfindingStart() {
        if (isBurning() || isInWater()) {
            this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        }
    }

    @Override
    public void onPathfindingDone() {
        this.ai.setPathfindingMalus(PathType.WATER, -1.0F);
    }

    // ------------------------------------------------------------------ tick

    /**
     * tick: searching, the client's searching sound each second; digging, its particles and seed. The client's
     * animations by the state (onSyncedDataUpdated).
     */
    @Override
    public void onUpdate() {
        State state = getState();
        if (this.worldObj.isRemote && state != this.lastState) {
            this.lastState = state;
            resetAnimations();
            switch (state) {
                case FEELING_HAPPY:
                    this.feelingHappyAnimationState.startIfStopped(this.ticksExisted);
                    break;
                case SCENTING:
                    this.scentingAnimationState.startIfStopped(this.ticksExisted);
                    break;
                case SNIFFING:
                    this.sniffingAnimationState.startIfStopped(this.ticksExisted);
                    break;
                case DIGGING:
                    this.diggingAnimationState.startIfStopped(this.ticksExisted);
                    break;
                case RISING:
                    this.risingAnimationState.startIfStopped(this.ticksExisted);
                    break;
                default:
                    break;
            }
            setScaleForAge(isChild());
        }
        switch (state) {
            case SEARCHING:
                if (this.worldObj.isRemote && this.ticksExisted % 20 == 0) {
                    this.worldObj.playSound(this.posX, this.posY, this.posZ, sound("searching"), 1.0F, 1.0F, false);
                }
                break;
            case DIGGING:
                emitDiggingParticles();
                dropSeed();
                break;
            default:
                break;
        }
        super.onUpdate();
    }

    private void resetAnimations() {
        this.diggingAnimationState.stop();
        this.sniffingAnimationState.stop();
        this.risingAnimationState.stop();
        this.feelingHappyAnimationState.stop();
        this.scentingAnimationState.stop();
    }

    /** BodyRotationControl. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        this.bodyControl.clientTick();
        return walked;
    }

    /** handleEntityEvent 63: the digging sound (ClientPacketListener). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == DIGGING_SOUND_EVENT && this.worldObj.isRemote) {
            FutureOld.proxy.snifferDiggingSound(this);
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ moving

    /** jumpFromGround: moving yet near still, a push of 0.1 ahead. */
    @Override
    protected void jump() {
        super.jump();
        if (this.ai.moveControl.getSpeedModifier() > 0.0D
            && this.motionX * this.motionX + this.motionZ * this.motionZ < 0.01D) {
            moveFlying(0.0F, 1.0F, 0.1F);
        }
    }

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

    // ------------------------------------------------------------------ breeding and dying

    /** canMate: both idling, scenting or happy. */
    @Override
    public boolean canMateWith(EntityAnimal partner) {
        if (!(partner instanceof EntitySniffer)) {
            return false;
        }
        State mine = getState();
        State its = ((EntitySniffer) partner).getState();
        return mateable(mine) && mateable(its) && super.canMateWith(partner);
    }

    private static boolean mateable(State s) {
        return s == State.IDLING || s == State.SCENTING || s == State.FEELING_HAPPY;
    }

    /**
     * spawnChildFromBreeding: a sniffer egg laid at it (its pickup delay), the plop sound;
     * finalizeSpawnChildFromBreeding as a baby's (the ages, love and experience).
     */
    @Override
    public void spawnChildFromBreeding(EntityAnimal partner) {
        ItemStack egg = new ItemStack(ModBlocks.get("sniffer_egg"), 1, ModBlocks.metaOf("sniffer_egg"));
        EntityItem item = new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, egg);
        item.delayBeforeCanPickup = 10;
        setGrowingAge(6000);
        partner.setGrowingAge(6000);
        resetInLove();
        partner.resetInLove();
        this.worldObj.setEntityState(this, (byte) 18);
        if (this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobLoot")) {
            this.worldObj.spawnEntityInWorld(
                new net.minecraft.entity.item.EntityXPOrb(
                    this.worldObj,
                    this.posX,
                    this.posY,
                    this.posZ,
                    this.rand.nextInt(7) + 1));
        }
        playSound(
            FutureOld.MOD_ID + ":block.sniffer_egg.plop",
            1.0F,
            (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 0.5F);
        this.worldObj.spawnEntityInWorld(item);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntitySniffer(this.worldObj);
    }

    /** die: idling first. */
    @Override
    public void onDeath(DamageSource source) {
        if (!this.worldObj.isRemote) {
            transitionTo(State.IDLING);
        }
        super.onDeath(source);
    }

    @Override
    protected void playEatingSound() {
        if (!this.worldObj.isRemote) {
            playSound(sound("eat"), 1.0F, 0.8F + this.rand.nextFloat() * 0.4F);
        }
    }

    /** finalizeSpawn: AgeableMob's (after a group's first, one time in 20 a baby of its start age). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= 0.05F) {
            setBaby();
        }
        group.groupSize++;
        return groupData;
    }

    // ------------------------------------------------------------------ sounds

    static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.sniffer." + event;
    }

    /** getAmbientSound: none while digging or searching. */
    @Override
    protected String getLivingSound() {
        State s = getState();
        return s == State.DIGGING || s == State.SEARCHING ? null : sound("idle");
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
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
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
