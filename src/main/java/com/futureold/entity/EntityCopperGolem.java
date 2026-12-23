package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockCopperChest;
import com.futureold.block.BlockCopperGolemStatue;
import com.futureold.block.Copper;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.compat.BreakData;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.BodyRotationControl;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.entity.ai.brain.TransportItemsBetweenContainers;
import com.futureold.entity.ai.brain.TransportItemsBetweenContainers.ContainerInteractionState;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The copper golem: carries items from copper chests to chests, oxidizes, and turns into a statue. */
public class EntityCopperGolem extends EntityGolem implements AiMob, BrainMob, Preview {

    private static final long IGNORE_WEATHERING_TICK = -2L;
    private static final long UNSET_WEATHERING_TICK = -1L;
    private static final int WEATHERING_TICK_FROM = 504000;
    private static final int WEATHERING_TICK_TO = 552000;
    private static final int SPIN_ANIMATION_MIN_COOLDOWN = 200;
    private static final int SPIN_ANIMATION_MAX_COOLDOWN = 240;
    private static final float SPIN_SOUND_TIME_INTERVAL_OFFSET = 10.0F;
    private static final float TURN_TO_STATUE_CHANCE = 0.0058F;
    private static final int SPAWN_COOLDOWN_MIN = 60;
    private static final int SPAWN_COOLDOWN_MAX = 100;
    public static final float EYE_HEIGHT = 0.8125F;

    // CopperGolemAi
    private static final float SPEED_MULTIPLIER_WHEN_PANICKING = 1.5F;
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 1.0F;
    private static final int TRANSPORT_ITEM_HORIZONTAL_SEARCH_RADIUS = 32;
    private static final int TRANSPORT_ITEM_VERTICAL_SEARCH_RADIUS = 8;
    private static final int TICK_TO_START_ON_REACHED_INTERACTION = 1;
    private static final int TICK_TO_PLAY_ON_REACHED_SOUND = 9;

    private static final int DATA_WEATHER_STATE = 16;
    private static final int DATA_COPPER_GOLEM_STATE = 17;
    private static final int DATA_ANTENNA = 18;

    /** WeatheringCopper.WeatherState. */
    public enum Weather {
        UNAFFECTED("unaffected", ""),
        EXPOSED("exposed", "_exposed"),
        WEATHERED("weathered", "_weathered"),
        OXIDIZED("oxidized", "_oxidized");

        public final String serializedName;
        /** Its textures' suffix (CopperGolemOxidationLevels). */
        public final String suffix;

        Weather(String name, String suffix) {
            this.serializedName = name;
            this.suffix = suffix;
        }

        public Weather next() {
            return values()[Math.min(ordinal() + 1, values().length - 1)];
        }

        public Weather previous() {
            return values()[Math.max(ordinal() - 1, 0)];
        }

        static Weather byId(int id) {
            return id >= 0 && id < values().length ? values()[id] : UNAFFECTED;
        }

        static Weather byName(String name) {
            for (Weather w : values()) {
                if (w.serializedName.equals(name)) {
                    return w;
                }
            }
            return UNAFFECTED;
        }

        /** Its sound for this oxidation stage. */
        String sound(String event) {
            String kind = this == WEATHERED ? "copper_golem_weathered" : this == OXIDIZED ? "copper_golem_oxidized"
                : "copper_golem";
            return FutureOld.MOD_ID + ":entity." + kind + "." + event;
        }
    }

    /** CopperGolemState. */
    public enum State {
        IDLE,
        GETTING_ITEM,
        GETTING_NO_ITEM,
        DROPPING_ITEM,
        DROPPING_NO_ITEM;

        static State byId(int id) {
            return id >= 0 && id < values().length ? values()[id] : IDLE;
        }
    }

    /** The golems that have a chest open now (server), for the chests' recount of who has them open. */
    private static final Set<EntityCopperGolem> OPENERS = Collections.newSetFromMap(new WeakHashMap<>());

    private final MobAi ai;
    private final Brain<EntityCopperGolem> brain;
    private final BodyRotationControl bodyControl;
    private long nextWeatheringTick = UNSET_WEATHERING_TICK;
    private int idleAnimationStartTick = 0;
    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState interactionGetItemAnimationState = new AnimationState();
    public final AnimationState interactionGetNoItemAnimationState = new AnimationState();
    public final AnimationState interactionDropItemAnimationState = new AnimationState();
    public final AnimationState interactionDropNoItemAnimationState = new AnimationState();
    /** The chest it looks into and its place (openedChestPos), and the inventory it opened there. */
    private int[] openedChestPos;
    private IInventory openedContainer;
    private UUID lastLightningBoltUUID;

    public EntityCopperGolem(World world) {
        super(world);
        setSize(0.49F, 0.98F);
        this.stepHeight = 1.0F;
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        GroundPathNavigation navigation = new GroundPathNavigation(this.ai);
        this.ai.navigation = navigation;
        navigation.setRequiredPathLength(48.0F);
        navigation.setCanOpenDoors(true);
        func_110163_bv();
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.DAMAGING_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.bodyControl = new BodyRotationControl(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityCopperGolem>>asList(new Sensor.NearestLivingEntities<>(), new Sensor.HurtBy<>()));
        addActivities();
        this.brain.setMemory(
            Memory.TRANSPORT_ITEMS_COOLDOWN_TICKS,
            SPAWN_COOLDOWN_MIN + this.rand.nextInt(SPAWN_COOLDOWN_MAX - SPAWN_COOLDOWN_MIN));
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityCopperGolem.class, "copper_golem", 62, mod, 160, 3, true);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_WEATHER_STATE, (byte) Weather.UNAFFECTED.ordinal());
        this.dataWatcher.addObject(DATA_COPPER_GOLEM_STATE, (byte) State.IDLE.ordinal());
        this.dataWatcher.addObjectByDataType(DATA_ANTENNA, 5);
    }

    /** createAttributes: Mob's (follow range 16), speed 0.2, health 12 (step height 1: its field). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.2F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    @Override
    public float getEyeHeight() {
        return EYE_HEIGHT;
    }

    /** MobCategory.MISC: no category's limit counts it. */
    @Override
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        return false;
    }

    /** can_breathe_under_water. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    // ------------------------------------------------------------------ states

    public State getState() {
        return State.byId(this.dataWatcher.getWatchableObjectByte(DATA_COPPER_GOLEM_STATE));
    }

    public void setState(State state) {
        this.dataWatcher.updateObject(DATA_COPPER_GOLEM_STATE, (byte) state.ordinal());
    }

    public Weather getWeatherState() {
        return Weather.byId(this.dataWatcher.getWatchableObjectByte(DATA_WEATHER_STATE));
    }

    public void setWeatherState(Weather state) {
        this.dataWatcher.updateObject(DATA_WEATHER_STATE, (byte) state.ordinal());
    }

    /** What sits on its antenna (26.3's SADDLE slot): the poppy an iron golem gives. */
    public ItemStack getAntenna() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_ANTENNA);
    }

    public void setAntenna(ItemStack stack) {
        this.dataWatcher.updateObject(DATA_ANTENNA, stack == null ? null : stack.copy());
        this.dataWatcher.setObjectWatched(DATA_ANTENNA);
    }

    // ------------------------------------------------------------------ the chests it opens (ContainerUser)

    /** setOpenedChestPos with the container's startOpen. */
    public void openChest(IInventory container, int x, int y, int z) {
        clearOpenedChestPos();
        container.openInventory();
        this.openedContainer = container;
        this.openedChestPos = new int[] { x, y, z };
        OPENERS.add(this);
    }

    /** clearOpenedChestPos, the container's stopOpen with it (26.3's recount of openers closes it). */
    public void clearOpenedChestPos() {
        if (this.openedContainer != null) {
            this.openedContainer.closeInventory();
        }
        this.openedContainer = null;
        this.openedChestPos = null;
        OPENERS.remove(this);
    }

    /** hasContainerOpen: the chest at that place is the one it looks into, or that one's other half. */
    public boolean hasContainerOpen(World world, int x, int y, int z) {
        int[] p = this.openedChestPos;
        if (p == null || this.worldObj != world || this.isDead) {
            return false;
        }
        if (p[0] == x && p[1] == y && p[2] == z) {
            return true;
        }
        Block b = world.getBlock(p[0], p[1], p[2]);
        if (b == world.getBlock(x, y, z) && (b == net.minecraft.init.Blocks.chest
            || b == net.minecraft.init.Blocks.trapped_chest)) {
            return p[1] == y && com.futureold.block.Chests.isPartner(world, p[0], y, p[2], x, z);
        }
        return false;
    }

    /** How many golems have the chest at that place open (its tile's recount of openers). */
    public static int openersOf(World world, int x, int y, int z) {
        int n = 0;
        for (EntityCopperGolem g : OPENERS) {
            if (g.hasContainerOpen(world, x, y, z)) {
                n++;
            }
        }
        return n;
    }

    /** shouldQueueForTarget: a chest someone has open (players or golems). */
    private static boolean someoneHasOpen(TransportItemsBetweenContainers.TransportItemTarget target) {
        TileEntity te = target.blockEntity;
        if (te instanceof TileEntityChest) {
            return ((TileEntityChest) te).numPlayersUsing > 0;
        }
        return te instanceof BlockCopperChest.Tile && ((BlockCopperChest.Tile) te).viewers > 0;
    }

    @Override
    public void setDead() {
        super.setDead();
        if (!this.worldObj.isRemote) {
            clearOpenedChestPos();
        }
    }

    // ------------------------------------------------------------------ the brain (CopperGolemAi)

    /** onReachedTargetInteraction: at its first tick it opens the chest and shows the state, the sound at the 9th. */
    private static TransportItemsBetweenContainers.OnTargetReachedInteraction onReachedTargetInteraction(State state,
        String sound) {
        return (body, target, ticksSinceReachingTarget) -> {
            if (body instanceof EntityCopperGolem) {
                EntityCopperGolem golem = (EntityCopperGolem) body;
                if (ticksSinceReachingTarget == TICK_TO_START_ON_REACHED_INTERACTION) {
                    golem.openChest(target.container, target.x, target.y, target.z);
                    golem.setState(state);
                }
                if (ticksSinceReachingTarget == TICK_TO_PLAY_ON_REACHED_SOUND && sound != null) {
                    golem.playSound(FutureOld.MOD_ID + ":entity.copper_golem." + sound, 1.0F, 1.0F);
                }
                if (ticksSinceReachingTarget == TransportItemsBetweenContainers.TARGET_INTERACTION_TIME) {
                    golem.clearOpenedChestPos();
                }
            }
        };
    }

    private void addActivities() {
        Map<ContainerInteractionState, TransportItemsBetweenContainers.OnTargetReachedInteraction> interactions = new EnumMap<>(
            ContainerInteractionState.class);
        interactions.put(ContainerInteractionState.PICKUP_ITEM, onReachedTargetInteraction(State.GETTING_ITEM, "item_get"));
        interactions
            .put(ContainerInteractionState.PICKUP_NO_ITEM, onReachedTargetInteraction(State.GETTING_NO_ITEM, "item_no_get"));
        interactions.put(ContainerInteractionState.PLACE_ITEM, onReachedTargetInteraction(State.DROPPING_ITEM, "item_drop"));
        interactions.put(
            ContainerInteractionState.PLACE_NO_ITEM,
            onReachedTargetInteraction(State.DROPPING_NO_ITEM, "item_no_drop"));
        Brain<EntityCopperGolem> b = this.brain;
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.AnimalPanic<EntityCopperGolem>(SPEED_MULTIPLIER_WHEN_PANICKING),
            new Behaviors.LookAtTargetSink<EntityCopperGolem>(45, 90),
            new Behaviors.MoveToTargetSink<EntityCopperGolem>(),
            Behaviors.<EntityCopperGolem>interactWithDoor(),
            new Behaviors.CountDownCooldownTicks<EntityCopperGolem>(Memory.GAZE_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityCopperGolem>(Memory.TRANSPORT_ITEMS_COOLDOWN_TICKS));
        b.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            0,
            new TransportItemsBetweenContainers<EntityCopperGolem>(
                SPEED_MULTIPLIER_WHEN_IDLING,
                block -> block instanceof BlockCopperChest,
                TransportItemsBetweenContainers::isChestOrTrappedChest,
                TRANSPORT_ITEM_HORIZONTAL_SEARCH_RADIUS,
                TRANSPORT_ITEM_VERTICAL_SEARCH_RADIUS,
                interactions,
                body -> {
                    if (body instanceof EntityCopperGolem) {
                        ((EntityCopperGolem) body).clearOpenedChestPos();
                        ((EntityCopperGolem) body).setState(State.IDLE);
                    }
                },
                EntityCopperGolem::someoneHasOpen),
            1,
            Behaviors.<EntityCopperGolem>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 40, 80),
            2,
            GateBehavior.<EntityCopperGolem>runOne(
                Behaviors.mem(
                    Memory.WALK_TARGET,
                    Memory.Status.VALUE_ABSENT,
                    Memory.TRANSPORT_ITEMS_COOLDOWN_TICKS,
                    Memory.Status.VALUE_PRESENT),
                Behaviors.<EntityCopperGolem>stroll(SPEED_MULTIPLIER_WHEN_IDLING, 2, 2),
                1,
                new Behaviors.DoNothing<EntityCopperGolem>(30, 60),
                1));
    }

    /** customServerAiStep: the brain, then its activity (CopperGolemAi.updateActivity: idle). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            this.brain.setActiveActivityToFirstValid(Collections.singletonList(Activity.IDLE));
        });
        this.isJumping = this.ai.jumping;
    }

    /** The body turns by its BodyRotationControl. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        this.bodyControl.clientTick();
        return walked;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) {
            return;
        }
        if (this.worldObj.isRemote) {
            setupAnimationStates();
        } else {
            updateWeathering(this.worldObj.getTotalWorldTime());
        }
    }

    /** updateWeathering: by the world's time; an oxidized one may turn into a statue. */
    private void updateWeathering(long gameTime) {
        if (this.nextWeatheringTick == IGNORE_WEATHERING_TICK) {
            return;
        }
        if (this.nextWeatheringTick == UNSET_WEATHERING_TICK) {
            this.nextWeatheringTick = gameTime + weatheringDelay();
            return;
        }
        Weather weatherState = getWeatherState();
        boolean isFullyOxidized = weatherState == Weather.OXIDIZED;
        if (gameTime >= this.nextWeatheringTick && !isFullyOxidized) {
            Weather newState = weatherState.next();
            setWeatherState(newState);
            this.nextWeatheringTick = newState == Weather.OXIDIZED ? 0L : this.nextWeatheringTick + weatheringDelay();
        }
        if (isFullyOxidized && canTurnToStatue()) {
            turnToStatue();
        }
    }

    /** nextIntBetweenInclusive(504000, 552000). */
    private int weatheringDelay() {
        return WEATHERING_TICK_FROM + this.worldObj.rand.nextInt(WEATHERING_TICK_TO - WEATHERING_TICK_FROM + 1);
    }

    private boolean canTurnToStatue() {
        return this.worldObj.isAirBlock(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY),
            MathHelper.floor_double(this.posZ)) && this.worldObj.rand.nextFloat() <= TURN_TO_STATUE_CHANCE;
    }

    /** turnToStatue: the oxidized statue (unwaxed) of a random pose, facing its way (Direction.fromYRot). */
    private void turnToStatue() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        Block plain = ModBlocks.get("copper_golem_statue");
        int[] fam = plain == null ? null : Copper.of(plain, 0);
        if (fam == null) {
            return;
        }
        int facing = MathHelper.floor_double(this.rotationYaw / 90.0D + 0.5D) & 3;
        int pose = this.rand.nextInt(BlockCopperGolemStatue.POSES.length);
        this.worldObj.setBlock(x, y, z, Copper.block(fam[0], 3), facing | pose << 2, 3);
        TileEntity te = this.worldObj.getTileEntity(x, y, z);
        if (te instanceof BlockCopperGolemStatue.Tile) {
            ((BlockCopperGolemStatue.Tile) te).createStatue(this);
            dropPreservedEquipment();
            playSound(FutureOld.MOD_ID + ":entity.copper_golem_become_statue", 1.0F, 1.0F);
            setDead();
            if (getLeashed()) {
                clearLeashed(
                    true,
                    this.worldObj.getGameRules()
                        .getGameRuleBooleanValue("doEntityDrops"));
            }
        }
    }

    /** setupAnimationStates: its state's animation; idle, a head spin now and then (200 to 240 ticks), its sound. */
    private void setupAnimationStates() {
        switch (getState()) {
            case IDLE:
                this.interactionGetNoItemAnimationState.stop();
                this.interactionGetItemAnimationState.stop();
                this.interactionDropItemAnimationState.stop();
                this.interactionDropNoItemAnimationState.stop();
                if (this.idleAnimationStartTick == this.ticksExisted) {
                    this.idleAnimationState.start(this.ticksExisted);
                } else if (this.idleAnimationStartTick == 0) {
                    this.idleAnimationStartTick = this.ticksExisted + SPIN_ANIMATION_MIN_COOLDOWN
                        + this.rand.nextInt(SPIN_ANIMATION_MAX_COOLDOWN - SPIN_ANIMATION_MIN_COOLDOWN);
                }
                if (this.ticksExisted == this.idleAnimationStartTick + SPIN_SOUND_TIME_INTERVAL_OFFSET) {
                    playHeadSpinSound();
                    this.idleAnimationStartTick = 0;
                }
                break;
            case GETTING_ITEM:
                stopIdle();
                this.interactionGetNoItemAnimationState.stop();
                this.interactionDropItemAnimationState.stop();
                this.interactionDropNoItemAnimationState.stop();
                this.interactionGetItemAnimationState.startIfStopped(this.ticksExisted);
                break;
            case GETTING_NO_ITEM:
                stopIdle();
                this.interactionGetItemAnimationState.stop();
                this.interactionDropNoItemAnimationState.stop();
                this.interactionDropItemAnimationState.stop();
                this.interactionGetNoItemAnimationState.startIfStopped(this.ticksExisted);
                break;
            case DROPPING_ITEM:
                stopIdle();
                this.interactionGetItemAnimationState.stop();
                this.interactionGetNoItemAnimationState.stop();
                this.interactionDropNoItemAnimationState.stop();
                this.interactionDropItemAnimationState.startIfStopped(this.ticksExisted);
                break;
            case DROPPING_NO_ITEM:
                stopIdle();
                this.interactionGetItemAnimationState.stop();
                this.interactionGetNoItemAnimationState.stop();
                this.interactionDropItemAnimationState.stop();
                this.interactionDropNoItemAnimationState.startIfStopped(this.ticksExisted);
                break;
        }
    }

    /** Idle where it lives: the head spin every 220 ticks (the middle of its 200 to 240). */
    @Override
    public void previewAt(float ticks) {
        int t = (int) ticks;
        this.idleAnimationState.start(t - t % 220);
    }

    private void stopIdle() {
        this.idleAnimationState.stop();
        this.idleAnimationStartTick = 0;
    }

    /** playHeadSpinSound: on the client only (1.7.10 has no silent mobs). */
    private void playHeadSpinSound() {
        this.worldObj.playSound(this.posX, this.posY, this.posZ, getWeatherState().sound("spin"), 1.0F, 1.0F, false);
    }

    // ------------------------------------------------------------------ data (copper_golems.json)

    public static final class Data {

        /** copper (blocks), shearable_from_copper_golem (items): references. */
        public java.util.List<String> copper = Collections.emptyList();
        public java.util.List<String> shearable = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (java.io.InputStream in = EntityCopperGolem.class
                .getResourceAsStream("/assets/futureold/copper_golems.json")) {
                data = new com.google.gson.Gson()
                    .fromJson(new java.io.InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("copper_golems.json", e);
                data = new Data();
            }
        }
        return data;
    }

    // ------------------------------------------------------------------ built of a pumpkin on copper

    /** Where the copper block may be relative to the pumpkin, in pattern search order. */
    private static final int[][] COPPER_OFFSETS = { { 0, 0, 1 }, { 0, 0, -1 }, { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 },
        { 0, -1, 0 } };

    private static boolean isPumpkin(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b == net.minecraft.init.Blocks.pumpkin || b == net.minecraft.init.Blocks.lit_pumpkin;
    }

    /** The pumpkin and copper positions of a golem pattern, or null. */
    public static int[] findPattern(World world, int x, int y, int z) {
        for (int dz = 0; dz < 2; dz++) {
            for (int dy = 0; dy < 2; dy++) {
                for (int dx = 0; dx < 2; dx++) {
                    int px = x + dx, py = y + dy, pz = z + dz;
                    if (!isPumpkin(world, px, py, pz)) {
                        continue;
                    }
                    for (int[] o : COPPER_OFFSETS) {
                        int cx = px + o[0], cy = py + o[1], cz = pz + o[2];
                        if (ModBlocks.isAnyBlock(data().copper, world, cx, cy, cz)) {
                            return new int[] { px, py, pz, cx, cy, cz };
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Builds a copper golem from a pumpkin on copper, turning the copper into a copper chest. */
    public static boolean trySpawnFromPumpkin(World world, int x, int y, int z) {
        int[] m = findPattern(world, x, y, z);
        if (m == null) {
            return false;
        }
        Block pumpkin = world.getBlock(m[0], m[1], m[2]);
        int pumpkinMeta = world.getBlockMetadata(m[0], m[1], m[2]);
        Block copper = world.getBlock(m[3], m[4], m[5]);
        int copperMeta = world.getBlockMetadata(m[3], m[4], m[5]);
        int[] age = Copper.of(copper, copperMeta);
        int stage = age == null ? 0 : age[1] & 3;
        // clearPatternBlocks
        world.setBlock(m[0], m[1], m[2], net.minecraft.init.Blocks.air, 0, 2);
        world.playAuxSFX(2001, m[0], m[1], m[2], BreakData.of(pumpkin, pumpkinMeta));
        world.setBlock(m[3], m[4], m[5], net.minecraft.init.Blocks.air, 0, 2);
        world.playAuxSFX(2001, m[3], m[4], m[5], BreakData.of(copper, copperMeta));
        EntityCopperGolem golem = new EntityCopperGolem(world);
        golem.setLocationAndAngles(m[0] + 0.5D, m[1] + 0.05D, m[2] + 0.5D, 0.0F, 0.0F);
        world.spawnEntityInWorld(golem);
        com.futureold.advancement.Triggers.summoned(golem, 5.0);
        // updatePatternBlocks
        world.notifyBlockChange(m[0], m[1], m[2], net.minecraft.init.Blocks.air);
        world.notifyBlockChange(m[3], m[4], m[5], net.minecraft.init.Blocks.air);
        BlockCopperChest.placeFromCopperBlock(world, m[3], m[4], m[5], stage, pumpkinMeta & 3);
        golem.spawn(Weather.values()[stage]);
        return true;
    }

    // ------------------------------------------------------------------ spawning

    /** spawn: of the copper's age, its sound (a golem built of copper). */
    public void spawn(Weather weatherState) {
        setWeatherState(weatherState);
        playSpawnSound();
    }

    /** finalizeSpawn: its sound. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        playSpawnSound();
        return super.onSpawnWithEgg(data);
    }

    public void playSpawnSound() {
        playSound(FutureOld.MOD_ID + ":entity.copper_golem.spawn", 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ interaction

    /** Empty hand takes its item, shears take the poppy, honeycomb waxes, an axe scrapes. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack itemStack = player.getCurrentEquippedItem();
        if (itemStack == null) {
            ItemStack equippedItem = getHeldItem();
            if (equippedItem != null) {
                if (!this.worldObj.isRemote) {
                    Behaviors.throwItem(
                        this,
                        equippedItem,
                        Vec3.createVectorHelper(player.posX, player.boundingBox.minY, player.posZ));
                    setCurrentItemOrArmor(0, null);
                }
                return true;
            }
        }
        if (itemStack != null && itemStack.getItem() == Items.shears && readyForShearing()) {
            if (!this.worldObj.isRemote) {
                shear();
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player); // shear
                itemStack.damageItem(1, player);
                if (itemStack.stackSize <= 0) {
                    player.destroyCurrentEquippedItem();
                }
            }
            return true;
        }
        if (this.worldObj.isRemote) {
            return false;
        }
        if (itemStack != null && ModItems.is(itemStack, "honeycomb") && this.nextWeatheringTick != IGNORE_WEATHERING_TICK) {
            this.worldObj.playSoundEffect(
                MathHelper.floor_double(this.posX) + 0.5D,
                MathHelper.floor_double(this.posY) + 0.5D,
                MathHelper.floor_double(this.posZ) + 0.5D,
                FutureOld.MOD_ID + ":item.honeycomb.wax_on",
                1.0F,
                1.0F);
            this.worldObj.playAuxSFX(
                com.futureold.client.EffectParticles.WAX_ON,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ),
                0);
            this.nextWeatheringTick = IGNORE_WEATHERING_TICK;
            if (!player.capabilities.isCreativeMode) {
                itemStack.stackSize--;
                if (itemStack.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            return true;
        }
        if (itemStack != null && isAxe(itemStack)) {
            if (this.nextWeatheringTick == IGNORE_WEATHERING_TICK) {
                playSound(FutureOld.MOD_ID + ":item.axe.scrape", 1.0F, 1.0F);
                blockEvent(com.futureold.client.EffectParticles.WAX_OFF);
                this.nextWeatheringTick = UNSET_WEATHERING_TICK;
                damageAxe(itemStack, player);
                return true;
            }
            Weather weatherState = getWeatherState();
            if (weatherState != Weather.UNAFFECTED) {
                playSound(FutureOld.MOD_ID + ":item.axe.scrape", 1.0F, 1.0F);
                blockEvent(com.futureold.client.EffectParticles.SCRAPE);
                this.nextWeatheringTick = UNSET_WEATHERING_TICK;
                setWeatherState(weatherState.previous());
                damageAxe(itemStack, player);
                return true;
            }
        }
        return super.interact(player);
    }

    /** Level.levelEvent(this, type, blockPosition(), 0), seen by every client near. */
    private void blockEvent(int type) {
        this.worldObj.playAuxSFX(
            type,
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY),
            MathHelper.floor_double(this.posZ),
            0);
    }

    private static boolean isAxe(ItemStack held) {
        return held.getItem() instanceof ItemAxe || held.getItem()
            .getToolClasses(held)
            .contains("axe");
    }

    private static void damageAxe(ItemStack axe, EntityPlayer player) {
        axe.damageItem(1, player);
        if (axe.stackSize <= 0) {
            player.destroyCurrentEquippedItem();
        }
    }

    /** readyForShearing: something of shearable_from_copper_golem (the poppy) on its antenna. */
    public boolean readyForShearing() {
        ItemStack antenna = getAntenna();
        return antenna != null && com.futureold.content.Refs.matchesAny(data().shearable, antenna);
    }

    /** shear: its sound, the antenna's item dropped 1.5 up. */
    public void shear() {
        playSound(FutureOld.MOD_ID + ":entity.copper_golem.shear", 1.0F, 1.0F);
        ItemStack itemStack = getAntenna();
        setAntenna(null);
        if (itemStack != null) {
            entityDropItem(itemStack, 1.5F);
        }
    }

    /** OfferFlowerGoal.stop's gift: a poppy on the antenna, dropped for sure (MixinEntityAILookAtVillager). */
    public boolean acceptsGift() {
        return getAntenna() == null;
    }

    public void giveFlower() {
        setAntenna(new ItemStack(net.minecraft.init.Blocks.red_flower, 1, 0));
    }

    // ------------------------------------------------------------------ damage, lightning, death

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    /** actuallyHurt: idle again. */
    @Override
    protected void damageEntity(DamageSource source, float amount) {
        super.damageEntity(source, amount);
        if (!isEntityInvulnerable()) {
            setState(State.IDLE);
        }
    }

    /** thunderHit: once a bolt, a stage less (the wax keeps it). */
    @Override
    public void onStruckByLightning(EntityLightningBolt bolt) {
        super.onStruckByLightning(bolt);
        UUID id = bolt.getUniqueID();
        if (!id.equals(this.lastLightningBoltUUID)) {
            this.lastLightningBoltUUID = id;
            Weather weatherState = getWeatherState();
            if (weatherState != Weather.UNAFFECTED) {
                this.nextWeatheringTick = UNSET_WEATHERING_TICK;
                setWeatherState(weatherState.previous());
            }
        }
    }

    /** The loot table: 1 to 3 copper ingots, looting 0 to 1 more a level (rounded). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = 1 + this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        ItemStack ingot = ModItems.stack("copper_ingot", n);
        if (ingot != null) {
            entityDropItem(ingot, 0.0F);
        }
    }

    /** dropEquipment: what it holds (a sure drop), and dropPreservedEquipment: its poppy. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        ItemStack antenna = getAntenna();
        if (antenna != null) {
            setAntenna(null);
            entityDropItem(antenna, 0.0F);
        }
    }

    /** dropPreservedEquipment: what it is sure to drop (what it holds from a chest, its poppy). */
    private void dropPreservedEquipment() {
        ItemStack held = getHeldItem();
        if (held != null && this.equipmentDropChances[0] > 1.0F) {
            setCurrentItemOrArmor(0, null);
            entityDropItem(held, 0.0F);
        }
        ItemStack antenna = getAntenna();
        if (antenna != null) {
            setAntenna(null);
            entityDropItem(antenna, 0.0F);
        }
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return null;
    }

    @Override
    protected String getHurtSound() {
        return getWeatherState().sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return getWeatherState().sound("death");
    }

    /** playStepSound: its own step, at 1. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(getWeatherState().sound("step"), 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setLong("next_weather_age", this.nextWeatheringTick);
        tag.setString("weather_state", getWeatherState().serializedName);
        ItemStack antenna = getAntenna();
        if (antenna != null) {
            NBTTagCompound equipment = new NBTTagCompound();
            equipment.setTag("saddle", antenna.writeToNBT(new NBTTagCompound()));
            tag.setTag("equipment", equipment);
        }
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.nextWeatheringTick = tag.hasKey("next_weather_age") ? tag.getLong("next_weather_age")
            : UNSET_WEATHERING_TICK;
        setWeatherState(Weather.byName(tag.getString("weather_state")));
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        setAntenna(
            equipment.hasKey("saddle") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("saddle")) : null);
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
