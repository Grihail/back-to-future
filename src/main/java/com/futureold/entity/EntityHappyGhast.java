package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.BodyRotationControl;
import com.futureold.entity.ai.FlyingPathNavigation;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ItemHarness;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/**
 * 26.3's happy ghast (HappyGhast, HappyGhastAi): 4 by 4 (a ghastling 0.2375 of it, eyes at 2.6 and 0.46875), health 20,
 * flying speed 0.05, follow range 16, tempt range 16, quiet to falls; it does not breed (canFallInLove) and grows up
 * fed snowballs. A grown one floats about (GhastMoveControl, careful: not into blocks, water, lava or what it avoids;
 * RandomFloatAroundGoal near blocks within 16), follows a player with a snowball, or a harness if it wears none, to 7
 * away, and keeps a home where it is (64 about, 32 harnessed or as a ghastling). A ghastling's brain: panic, follow
 * the snowball, the nearest player and the adults it may follow (followable_friendly_mobs) 3 to 16 away, fly about; it
 * breathes under water. It heals 1 a minute and a half, 1 a second in the clouds or the rain.
 * <p>
 * A harness (item/ItemHarness) on a grown one lets up to four players ride it: the first (in front, over its face)
 * steers it to where they look (back at half), up with the jump key, 3.9 times its flying speed; the others sit
 * on its other sides (unseen seats, {@link EntityBoatSeat}), and when the first gets off the next comes forward
 * (26.3's passenger list). Its goggles come down when the first gets on, up when the last gets off; getting off puts
 * one on top. A player standing on it (or one on top of it just now: still_timeout, 10 ticks) stops it, squared to a
 * side: then it is solid to stand on for all ({@link #addCollision}), and so it is to the client's own player above it
 * and, ridden, to other happy ghasts. Shears take its leads off (entity/Leashes), else its harness.
 * <p>
 * Its lead: 26.3's elastic one (pulled back past 10 less both widths, broken past 16), which it holds as well (quad
 * leads to horses: four ropes, the ropes on its harness while it holds one).
 * <p>
 * Not 26.3's: the server moves it under its rider by their keys and look (26.3's client does: 1.7.10 has no packet
 * for a mob's own move), so it answers a tick late.
 */
public class EntityHappyGhast extends EntityModAnimal implements BrainMob, SeatVehicle, Leashes.Elastic {

    public static final float BABY_SCALE = 0.2375F;
    public static final int MAX_PASSANGERS = 4;
    private static final int MAX_STILL_TIMEOUT = 10;
    private static final int STILL_TIMEOUT_ON_LOAD_GRACE_PERIOD = 60;
    private static final float WIDTH = 4.0F;
    private static final double FLYING_SPEED = 0.05D;
    /** EntityTypes' passenger attachments: in front, then the right, the back and the left (turned with it). */
    private static final double[][] PASSENGER_ATTACHMENTS = { { 0.0D, 4.0D, 1.7D }, { -1.7D, 4.0D, 0.0D },
        { 0.0D, 4.0D, -1.7D }, { 1.7D, 4.0D, 0.0D } };

    private static final int DATA_LEASH_HOLDER = 16;
    private static final int DATA_STAYS_STILL = 17;
    private static final int DATA_BODY = 18;

    private final Brain<EntityHappyGhast> brain;
    private BodyRotationControl bodyControl;
    private int leashHolderTime;
    private int serverStillTimeout;
    /** The further places' seats, in their passengers' order (server). */
    private final List<EntityBoatSeat> seats = new ArrayList<>();
    private int lastPassengers;
    /** Leashable.LeashData.angularMomentum. */
    private double angularMomentum;
    /** The world time of its last tick, and whether it is in the collision list (addCollision). */
    private long lastTick = Long.MIN_VALUE;
    private boolean listed;

    public EntityHappyGhast(World world) {
        super(world);
        setSize(WIDTH, WIDTH);
        this.ai.flyingSpeed = FLYING_SPEED;
        this.ai.moveControl = adultMoveControl();
        this.ai.lookControl = new HappyGhastLookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.bodyControl = new HappyGhastBodyRotationControl(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityHappyGhast>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(EntityHappyGhast::isFoodItem, 16.0D),
                new Sensor.AdultAnyType<>(EntityHappyGhast::isFollowable),
                new Sensor.Players<>()));
        addActivities(this.brain);
        registerGoals();
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityHappyGhast.class, "happy_ghast", 37, mod, 160, 3, true);
    }

    // ------------------------------------------------------------------ the happy ghast's data

    public static final class Data {

        /** happy_ghast_food and happy_ghast_tempt_items (references). */
        public List<String> food = Collections.emptyList();
        public List<String> tempt = Collections.emptyList();
        /** happy_ghast_avoids (references to blocks). */
        public List<String> avoids = Collections.emptyList();
        /** followable_friendly_mobs (26.3's ids). */
        public List<String> followable = Collections.emptyList();
        /** triggers_ambient_dried_ghast_block_sounds (references to blocks). */
        public List<String> dried_ghast_ambient_on = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityHappyGhast.class.getResourceAsStream("/assets/futureold/happy_ghasts.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("happy_ghasts.json", e);
                data = new Data();
            }
        }
        return data;
    }

    static boolean isFoodItem(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    /** followable_friendly_mobs. */
    static boolean isFollowable(EntityLivingBase e) {
        String id = EntityTags.typeId(e);
        return id != null && data().followable.contains(id);
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_LEASH_HOLDER, (byte) 0);
        this.dataWatcher.addObject(DATA_STAYS_STILL, (byte) 0);
        this.dataWatcher.addObjectByDataType(DATA_BODY, 5);
    }

    /** createAttributes: Animal's, health 20, speed 0.05, follow range 16 (flying speed 0.05, tempt range 16). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.05D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    private MoveControl adultMoveControl() {
        return new MoveControl.Ghast(
            this.ai,
            true,
            this::isOnStillTimeout,
            this::stopInPlace,
            (w, x, y, z) -> ModBlocks.isAnyBlock(data().avoids, w, x, y, z));
    }

    /** registerGoals. */
    private void registerGoals() {
        this.ai.goalSelector.addGoal(3, new HappyGhastFloatGoal(this.ai));
        this.ai.goalSelector.addGoal(
            4,
            new Goals.TemptForNonPathfinders(
                this.ai,
                1.0D,
                stack -> getBodyItem() == null && !isChild() ? Refs.matchesAny(data().tempt, stack)
                    : isFoodItem(stack),
                false,
                7.0D,
                16.0D));
        this.ai.goalSelector.addGoal(5, new Goals.RandomFloatAround(this.ai, 16));
    }

    /** HappyGhastAi.getActivities: core, idle, panic. */
    private static void addActivities(Brain<EntityHappyGhast> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityHappyGhast>(0.8F),
            new Behaviors.AnimalPanic<EntityHappyGhast>(2.0F, 0),
            new Behaviors.LookAtTargetSink<EntityHappyGhast>(45, 90),
            new Behaviors.MoveToTargetSink<EntityHappyGhast>(),
            new Behaviors.CountDownCooldownTicks<EntityHappyGhast>(Memory.TEMPTATION_COOLDOWN_TICKS));
        brain.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            1,
            new Behaviors.FollowTemptation<EntityHappyGhast>(1.25F, mob -> 3.0D, true),
            2,
            Behaviors.<EntityHappyGhast>babyFollowAdult(3, 16, mob -> 1.1F, Memory.NEAREST_VISIBLE_PLAYER, true),
            3,
            Behaviors.<EntityHappyGhast>babyFollowAdult(3, 16, mob -> 1.1F, Memory.NEAREST_VISIBLE_ADULT, true),
            4,
            GateBehavior.<EntityHappyGhast>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityHappyGhast>strollFly(1.0F),
                1,
                Behaviors.<EntityHappyGhast>setWalkTargetFromLookTarget(1.0F, 3),
                1));
        brain.addActivity(
            Activity.PANIC,
            Behaviors.mem(Memory.IS_PANICKING, Memory.Status.VALUE_PRESENT),
            Brain.none());
    }

    /** adultGhastSetup: its ghast controls and goals again, the brain stopped and emptied. */
    private void adultGhastSetup() {
        this.ai.moveControl = adultMoveControl();
        this.ai.lookControl = new HappyGhastLookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        if (!this.worldObj.isRemote) {
            this.ai.goalSelector.removeAllGoals(goal -> true);
            registerGoals();
            this.brain.stopAll(this.worldObj, this);
            this.brain.clearMemories();
        }
    }

    /** babyGhastSetup: a flyer's controls and BabyFlyingPathNavigation, no goals, not still. */
    private void babyGhastSetup() {
        this.ai.moveControl = new MoveControl.Flying(this.ai, 180, true);
        this.ai.lookControl = new LookControl(this.ai);
        FlyingPathNavigation nav = new BabyFlyingPathNavigation(this.ai);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setRequiredPathLength(48.0F);
        this.ai.navigation = nav;
        setServerStillTimeout(0);
        this.ai.goalSelector.removeAllGoals(goal -> true);
    }

    /** AgeableMob.setAge: crossing 0 is ageBoundaryReached. */
    @Override
    public void setGrowingAge(int age) {
        int old = getGrowingAge();
        super.setGrowingAge(age);
        if (old < 0 && age >= 0 || old >= 0 && age < 0) {
            if (isChild()) {
                babyGhastSetup();
            } else {
                adultGhastSetup();
            }
        }
    }

    /** BABY_DIMENSIONS: 0.2375 of 4 (sanitizeScale: no more than 1). */
    @Override
    public void setScaleForAge(boolean child) {
        float s = child ? BABY_SCALE * WIDTH : WIDTH;
        EntityHoglin.resize(this, s, s);
    }

    @Override
    public float getEyeHeight() {
        return isChild() ? 0.46875F : 2.6F;
    }

    public float scale() {
        return isChild() ? BABY_SCALE : 1.0F;
    }

    // ------------------------------------------------------------------ brain

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    /** PathfinderMob.isPanicking: the brain remembers it panics. */
    public boolean isPanicking() {
        return this.brain.hasMemoryValue(Memory.IS_PANICKING);
    }

    /** Not hurt by its own passengers (one on a seat looks down at it). */
    @Override
    public boolean attackEntityFrom(net.minecraft.util.DamageSource source, float amount) {
        Entity by = source.getEntity();
        if (by != null && carries(by)) {
            return false;
        }
        return super.attackEntityFrom(source, amount);
    }

    /** customServerAiStep: a ghastling's brain and activity (panic, idle), then checkRestriction. */
    @Override
    protected void customServerAiStep() {
        if (isChild()) {
            this.brain.tick(this.worldObj, this);
            this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.PANIC, Activity.IDLE));
        }
        checkRestriction();
        // Its rider steers it: the server moves it by their keys (26.3's client does), the move control waits
        if (getControllingPassenger() != null) {
            this.ai.moveControl.setWait();
        }
    }

    /** Mob.stopInPlace: no path, no input, no speed, no motion (and no leash turn). */
    private void stopInPlace() {
        this.ai.navigation.stop();
        this.moveStrafing = 0.0F;
        this.ai.yya = 0.0F;
        this.ai.setSpeed(0.0F);
        this.motionX = 0.0D;
        this.motionY = 0.0D;
        this.motionZ = 0.0D;
        this.angularMomentum = 0.0D;
    }

    private int getHappyGhastRestrictionRadius() {
        return !isChild() && getBodyItem() == null ? 64 : 32;
    }

    /** checkRestriction: neither leashed nor ridden, its home where it is, set again 16 beyond it. */
    private void checkRestriction() {
        if (!getLeashed() && passengerCount() == 0) {
            int radius = getHappyGhastRestrictionRadius();
            int x = MathHelper.floor_double(this.posX);
            int y = MathHelper.floor_double(this.posY);
            int z = MathHelper.floor_double(this.posZ);
            boolean near = hasHome()
                && getHomePosition().getDistanceSquared(x, y, z) < (radius + 16) * (radius + 16);
            if (!hasHome() || !near || radius != (int) func_110174_bM()) {
                setHomeArea(x, y, z, radius);
            }
        }
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onUpdate() {
        this.lastTick = this.worldObj.getTotalWorldTime();
        if (!this.listed) {
            this.listed = true;
            (this.worldObj.isRemote ? CLIENT : SERVER).add(this);
        }
        super.onUpdate();
        liftStanders();
        if (!this.worldObj.isRemote) {
            if (this.leashHolderTime > 0) {
                this.leashHolderTime--;
            }
            setLeashHolder(this.leashHolderTime > 0);
            if (this.serverStillTimeout > 0) {
                if (this.ticksExisted > STILL_TIMEOUT_ON_LOAD_GRACE_PERIOD) {
                    this.serverStillTimeout--;
                }
                setServerStillTimeout(this.serverStillTimeout);
            }
            if (scanPlayerAboveGhast()) {
                setServerStillTimeout(MAX_STILL_TIMEOUT);
            }
            tickPassengers();
        }
    }

    /** aiStep, then continuousHeal. */
    @Override
    public void onLivingUpdate() {
        if (this.worldObj.isRemote && staysStill() && this.newPosRotationIncrements > 1) {
            // ClientboundEntityPositionSyncPacket puts it in place at once: 1.7.10's teleport is eased over 3 ticks,
            // its box moving under what stands on it
            this.newPosRotationIncrements = 1;
        }
        super.onLivingUpdate();
        continuousHeal();
    }

    /** continuousHeal: 1 a second in the clouds or where it rains or snows on it, else 1 each 600 ticks. */
    private void continuousHeal() {
        if (!this.worldObj.isRemote && isEntityAlive() && this.deathTime == 0 && getMaxHealth() != getHealth()) {
            boolean fast = isInClouds() || precipitationHere();
            if (this.ticksExisted % (fast ? 20 : 600) == 0) {
                heal(1.0F);
            }
        }
    }

    /**
     * Entity.isInClouds: in a world with clouds, its box reaching the clouds' 4 from their bottom (26.3's cloud
     * height; 1.7.10's clouds are drawn 0.33 over the world type's cloud height).
     */
    private boolean isInClouds() {
        if (!this.worldObj.provider.isSurfaceWorld()) {
            return false;
        }
        float cloudBottom = this.worldObj.getWorldInfo()
            .getTerrainType()
            .getCloudHeight() + 0.33F + com.futureold.compat.Height.shift(this.worldObj);
        if (this.posY + this.height < cloudBottom) {
            return false;
        }
        return this.posY <= cloudBottom + 4.0F;
    }

    /** Level.precipitationAt: raining, the sky over it, and rain or snow in its biome. */
    private boolean precipitationHere() {
        if (!this.worldObj.isRaining()) {
            return false;
        }
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        if (!this.worldObj.canBlockSeeTheSky(x, y, z) || this.worldObj.getPrecipitationHeight(x, z) > y) {
            return false;
        }
        BiomeGenBase biome = com.futureold.worldgen.platform.Biomes3D.point(this.worldObj, x, y, z);
        return biome.getEnableSnow() || biome.canSpawnLightningBolt();
    }

    // ------------------------------------------------------------------ the still timeout

    /** setServerStillTimeout: once it starts, its exact place goes to the players seeing it. */
    private void setServerStillTimeout(int timeout) {
        if (this.serverStillTimeout <= 0 && timeout > 0 && this.worldObj instanceof WorldServer
            && this.addedToChunk) {
            // syncPacketPositionCodec: its place put on the packet's 1/32 grid first, so that the clients' box is the
            // server's to the last bit (what stands on it stands on the same top on both sides)
            setPosition(
                MathHelper.floor_double(this.posX * 32.0D) / 32.0D,
                MathHelper.floor_double(this.posY * 32.0D) / 32.0D,
                MathHelper.floor_double(this.posZ * 32.0D) / 32.0D);
            ((WorldServer) this.worldObj).getEntityTracker()
                .func_151247_a(this, new S18PacketEntityTeleport(this));
        }
        this.serverStillTimeout = timeout;
        this.dataWatcher.updateObject(DATA_STAYS_STILL, (byte) (timeout > 0 ? 1 : 0));
    }

    public boolean staysStill() {
        return this.dataWatcher.getWatchableObjectByte(DATA_STAYS_STILL) != 0;
    }

    public boolean isOnStillTimeout() {
        return staysStill() || this.serverStillTimeout > 0;
    }

    /**
     * scanPlayerAboveGhast: a player whose root vehicle (not a happy ghast) stands within a block about its top, up
     * to half its height above.
     */
    private boolean scanPlayerAboveGhast() {
        AxisAlignedBB b = this.boundingBox;
        double minY = b.maxY - 1.0E-5F;
        double maxY = b.maxY + (b.maxY - b.minY) / 2.0D;
        for (Object o : this.worldObj.playerEntities) {
            Entity root = rootVehicle((EntityPlayer) o);
            if (root instanceof EntityHappyGhast || com.futureold.spectator.Spectators.is((EntityPlayer) o)) {
                continue;
            }
            double y = root.boundingBox.minY;
            if (root.posX >= b.minX - 1.0D && root.posX < b.maxX + 1.0D && y >= minY && y < maxY
                && root.posZ >= b.minZ - 1.0D && root.posZ < b.maxZ + 1.0D) {
                return true;
            }
        }
        return false;
    }

    /** Entity.getRootVehicle, a seat standing for its vehicle. */
    private static Entity rootVehicle(Entity e) {
        Entity v = e;
        while (true) {
            if (v instanceof EntityBoatSeat && ((EntityBoatSeat) v).vehicle() != null) {
                v = ((EntityBoatSeat) v).vehicle();
            } else if (v.ridingEntity != null) {
                v = v.ridingEntity;
            } else {
                return v;
            }
        }
    }

    // ------------------------------------------------------------------ leads

    private void setLeashHolder(boolean holder) {
        this.dataWatcher.updateObject(DATA_LEASH_HOLDER, (byte) (holder ? 1 : 0));
    }

    /** It holds a quad lead now (its ropes show on its harness). */
    public boolean isLeashHolder() {
        return this.dataWatcher.getWatchableObjectByte(DATA_LEASH_HOLDER) != 0;
    }

    /** notifyLeashHolder: one tied to it by four ropes (supportQuadLeash) keeps its ropes shown 5 ticks. */
    public void notifyLeashHolder(Entity leashed) {
        if (Leashes.supportQuadLeash(leashed)) {
            this.leashHolderTime = 5;
        }
    }

    @Override
    public double leashElasticDistance() {
        return 10.0D;
    }

    @Override
    public double leashSnapDistance() {
        return 16.0D;
    }

    /** onElasticLeashPull: its move control waits. */
    @Override
    public void onElasticLeashPull() {
        this.fallDistance = 0.0F;
        this.ai.moveControl.setWait();
    }

    /** PathfinderMob.whenLeashedTo: its home at the holder, 9 about (the elastic distance less 1). */
    @Override
    public void whenLeashedTo(Entity holder) {
        setHomeArea(
            MathHelper.floor_double(holder.posX),
            MathHelper.floor_double(holder.boundingBox.minY),
            MathHelper.floor_double(holder.posZ),
            (int) leashElasticDistance() - 1);
    }

    @Override
    public double angularMomentum() {
        return this.angularMomentum;
    }

    @Override
    public void setAngularMomentum(double m) {
        this.angularMomentum = m;
    }

    // ------------------------------------------------------------------ movement

    /** The player that steers it: the first passenger, while it wears a harness and is not still. */
    public EntityPlayer getControllingPassenger() {
        return getBodyItem() != null && !isOnStillTimeout() && this.riddenByEntity instanceof EntityPlayer
            ? (EntityPlayer) this.riddenByEntity
            : null;
    }

    /**
     * travel: travelFlying at its flying speed times 5/3 (in water and lava too: 0.8 and 0.5 slowed, the air 0.91),
     * only on the server. Ridden by its controller (travelRidden): tickRidden, then getRiddenInput.
     */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            return;
        }
        float up = this.ai.yya;
        EntityPlayer controller = getControllingPassenger();
        if (controller != null) {
            // getRiddenInput: forward and up by their look (back at half), the jump key up; 3.9 times the speed
            strafe = controller.moveStrafing;
            forward = 0.0F;
            up = 0.0F;
            if (controller.moveForward != 0.0F) {
                float forwardLook = MathHelper.cos(controller.rotationPitch * (float) (Math.PI / 180.0D));
                float upLook = -MathHelper.sin(controller.rotationPitch * (float) (Math.PI / 180.0D));
                if (controller.moveForward < 0.0F) {
                    forwardLook *= -0.5F;
                    upLook *= -0.5F;
                }
                up = upLook;
                forward = forwardLook;
            }
            if (com.futureold.block.BlockPowderSnow.jumping(controller)) {
                up += 0.5F;
            }
            float k = (float) (3.9D * this.ai.flyingSpeed);
            strafe *= k;
            up *= k;
            forward *= k;
            tickRidden(controller);
        }
        float speed = (float) (this.ai.flyingSpeed * 5.0D / 3.0D);
        moveRelative(speed, strafe, up, forward);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        double drag = isInWater() ? 0.8F : handleLavaMovement() ? 0.5D : 0.91F;
        this.motionX *= drag;
        this.motionY *= drag;
        this.motionZ *= drag;
    }

    /** tickRidden: 0.08 of the way each tick to its rider's turn, half their pitch, its body and head with it. */
    private void tickRidden(EntityPlayer controller) {
        float yRot = this.rotationYaw;
        float diff = MathHelper.wrapAngleTo180_float(controller.rotationYaw - yRot);
        yRot += diff * 0.08F;
        this.rotationYaw = yRot;
        this.rotationPitch = controller.rotationPitch * 0.5F;
        this.prevRotationYaw = this.renderYawOffset = this.rotationYawHead = yRot;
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

    /** The body turn (BodyRotationControl, HappyGhastBodyRotationControl), not 1.7.10's. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        this.bodyControl.clientTick();
        return walked;
    }

    /** checkFallDamage: none. */
    @Override
    protected void fall(float distance) {}

    @Override
    protected void updateFallState(double dy, boolean onGround) {}

    /** onClimbable: never. */
    @Override
    public boolean isOnLadder() {
        return false;
    }

    /** canBreatheUnderwater: a ghastling. */
    @Override
    public boolean canBreatheUnderwater() {
        return isChild();
    }

    @Override
    public boolean canBePushed() {
        return !isOnStillTimeout() && super.canBePushed();
    }

    /** getWalkTargetValue: empty cells, best over an empty one over a full one. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        if (!this.worldObj.isAirBlock(x, y, z)) {
            return 0.0F;
        }
        return this.worldObj.isAirBlock(x, y - 1, z) && !this.worldObj.isAirBlock(x, y - 2, z) ? 10.0F : 5.0F;
    }

    // ------------------------------------------------------------------ collision

    /** The happy ghasts of each side, for addCollision (each side's own thread). */
    private static final List<EntityHappyGhast> CLIENT = new ArrayList<>();
    private static final List<EntityHappyGhast> SERVER = new ArrayList<>();

    /**
     * canBeCollidedWith(other): a grown one is solid to the client's own player above its top, to other happy
     * ghasts while ridden, and to all while still.
     */
    private boolean collidesWith(Entity other) {
        if (isChild() || !isEntityAlive()) {
            return false;
        }
        // (a little into its top too: the client's box may have risen into one standing on it)
        if (this.worldObj.isRemote && other instanceof EntityPlayer && standsOn(other)) {
            return true;
        }
        return passengerCount() > 0 && other instanceof EntityHappyGhast || isOnStillTimeout();
    }

    /**
     * How far into its top what stands on it may be and still stand on it: 1.7.10 lets a box already in another fall
     * through it, and its box can rise into a stander (the client's by its eased moves, the server's a tick before it
     * knows one stands on it). As EntityModBoat's.
     */
    private static final double SINK = 0.5D;

    /** Whether the entity's feet are on its top or a little into it. */
    private boolean standsOn(Entity e) {
        return e.boundingBox.minY >= this.boundingBox.maxY - SINK;
    }

    /**
     * What stands a little into its top is put on it (the client's own player there, on the server mobs and items),
     * as its box rose into them: their moves come by their place, through what they stand on.
     */
    private void liftStanders() {
        if (isChild() || !isEntityAlive()) {
            return;
        }
        AxisAlignedBB b = this.boundingBox;
        AxisAlignedBB above = AxisAlignedBB.getBoundingBox(b.minX, b.maxY - SINK, b.minZ, b.maxX, b.maxY + 0.01D,
            b.maxZ);
        for (Object o : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, above)) {
            Entity e = (Entity) o;
            if (e instanceof EntityBoatSeat || e.ridingEntity != null || e.noClip || carries(e)
                || e.boundingBox.minY >= b.maxY || !standsOn(e) || !collidesWith(e)) {
                continue;
            }
            boolean ours = this.worldObj.isRemote ? FutureOld.proxy.isOwnPlayer(e) : !(e instanceof EntityPlayer);
            if (ours) {
                e.moveEntity(0.0D, b.maxY - e.boundingBox.minY, 0.0D);
                if (e.motionY < 0.0D) {
                    e.motionY = 0.0D;
                }
                e.onGround = true;
            }
        }
    }

    /**
     * No pushing with what stands on it, or what it is solid to (1.7.10 pushes boxes that meet apart: one a little
     * into its top pushed it from under their feet, and was pushed off).
     */
    @Override
    public void applyEntityCollision(Entity other) {
        if (standsOn(other) || collidesWith(other)) {
            return;
        }
        super.applyEntityCollision(other);
    }

    @Override
    protected void collideWithEntity(Entity other) {
        if (standsOn(other) || collidesWith(other)) {
            return;
        }
        super.collideWithEntity(other);
    }

    /** Whether the entity rides it (in front or on a seat of its). */
    private boolean carries(Entity e) {
        return e.ridingEntity == this
            || e.ridingEntity instanceof EntityBoatSeat && ((EntityBoatSeat) e.ridingEntity).vehicle() == this;
    }

    /**
     * The happy ghasts' boxes that meet a box, for what moves (MixinWorld.getCollidingBoundingBoxes): not its own, not
     * one it rides, those it may collide with (canCollideWith). The ghasts are kept in a list of each side (one that
     * has not ticked for a second, or is gone, leaves it), not looked for among the entities.
     */
    public static void addCollision(World world, Entity mover, AxisAlignedBB box, List<AxisAlignedBB> list) {
        if (mover == null || mover instanceof EntityBoatSeat) {
            return;
        }
        List<EntityHappyGhast> ghasts = world.isRemote ? CLIENT : SERVER;
        if (ghasts.isEmpty()) {
            return;
        }
        for (Iterator<EntityHappyGhast> it = ghasts.iterator(); it.hasNext();) {
            EntityHappyGhast g = it.next();
            if (g.isDead || g.worldObj.getTotalWorldTime() - g.lastTick > 20L
                || world.isRemote && g.worldObj != world) {
                it.remove();
                g.listed = false;
                continue;
            }
            if (g == mover || g.worldObj != world || !g.boundingBox.intersectsWith(box) || g.carries(mover)
                || mover instanceof EntityHappyGhast && ((EntityHappyGhast) mover).carries(g)) {
                continue;
            }
            if (!g.collidesWith(mover)) {
                continue;
            }
            AxisAlignedBB s = g.boundingBox;
            AxisAlignedBB m = mover.boundingBox;
            if (m.maxX > s.minX && m.minX < s.maxX && m.maxZ > s.minZ && m.minZ < s.maxZ && m.minY < s.maxY
                && g.standsOn(mover)) {
                // one a little into its top rests where it is (EntityModBoat's: a box already in another falls
                // through it in 1.7.10)
                AxisAlignedBB rest = AxisAlignedBB.getBoundingBox(s.minX, s.minY, s.minZ, s.maxX, m.minY, s.maxZ);
                if (rest.intersectsWith(box) || box.minY < rest.maxY) {
                    list.add(rest);
                }
            } else {
                list.add(s.copy());
            }
        }
    }

    // ------------------------------------------------------------------ passengers

    /** The passengers in 26.3's order: the first, then those on its seats. */
    @Override
    public List<Entity> passengers() {
        List<Entity> out = new ArrayList<>(MAX_PASSANGERS);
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

    public int passengerCount() {
        if (this.worldObj.isRemote) {
            // isVehicle on the client: the first sits in front while there is anyone
            return this.riddenByEntity != null ? 1 : 0;
        }
        return passengers().size();
    }

    /** doPlayerRide (startRiding): in front if free, else on a new seat, up to four. */
    @Override
    public void addPassenger(Entity player) {
        if (player.ridingEntity != null || passengerCount() >= MAX_PASSANGERS) {
            return;
        }
        if (this.riddenByEntity == null) {
            player.mountEntity(this);
        } else {
            EntityBoatSeat s = new EntityBoatSeat(this, passengerCount());
            placeSeat(s);
            this.worldObj.spawnEntityInWorld(s);
            this.seats.add(s);
            player.mountEntity(s);
        }
    }

    /**
     * The passengers' changes: one more (addPassenger: the goggles down for the first, still only with a player on
     * top), one less (removePassenger: still for 10 ticks, the goggles up and no home once none is left); the next
     * comes forward when the first got off, and each seat knows its place.
     */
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
        int now = passengerCount();
        if (now > this.lastPassengers) {
            if (this.lastPassengers == 0) {
                playSound(FutureOld.MOD_ID + ":entity.happy_ghast.harness_goggles_down", 1.0F, 1.0F);
            }
            if (!scanPlayerAboveGhast()) {
                setServerStillTimeout(0);
            } else if (this.serverStillTimeout > MAX_STILL_TIMEOUT) {
                setServerStillTimeout(MAX_STILL_TIMEOUT);
            }
        } else if (now < this.lastPassengers) {
            setServerStillTimeout(MAX_STILL_TIMEOUT);
            if (now == 0) {
                detachHome();
                playSound(FutureOld.MOD_ID + ":entity.happy_ghast.harness_goggles_up", 1.0F, 1.0F);
            }
        }
        this.lastPassengers = now;
    }

    /** getPassengerAttachmentPoint of a place, turned with it, in the world. */
    private double[] attachment(int index) {
        double[] a = PASSENGER_ATTACHMENTS[Math.min(Math.max(index, 0), PASSENGER_ATTACHMENTS.length - 1)];
        double s = scale();
        double yaw = Math.toRadians(this.rotationYaw);
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double x = a[0] * s;
        double z = a[2] * s;
        return new double[] { this.posX + x * cos - z * sin, this.posY + a[1] * s, this.posZ + z * cos + x * sin };
    }

    /**
     * positionRider: the passenger on its place; a player's feet 0.6 under it (its vehicle attachment), a mob's at
     * it and its riding offset.
     */
    private void placeRider(Entity rider, int index) {
        double[] p = attachment(index);
        double y = rider instanceof EntityPlayer ? p[1] - 0.6D + 0.5D + rider.getYOffset()
            : p[1] + EntityModBoat.ridingOffset(rider) + rider.yOffset;
        rider.setPosition(p[0], y, p[2]);
    }

    @Override
    public void updateRiderPosition() {
        if (this.riddenByEntity != null) {
            placeRider(this.riddenByEntity, 0);
        }
    }

    @Override
    public double getMountedYOffset() {
        return PASSENGER_ATTACHMENTS[0][1] * scale() - 0.6D + 0.5D;
    }

    @Override
    public void placeSeat(EntityBoatSeat seat) {
        double[] p = attachment(seat.index());
        seat.setPosition(p[0], p[1], p[2]);
    }

    @Override
    public void placeSeatRider(EntityBoatSeat seat, Entity rider) {
        placeRider(rider, seat.index());
    }

    @Override
    public void adoptSeat(EntityBoatSeat seat) {
        if (!this.seats.contains(seat) && this.seats.size() < MAX_PASSANGERS - 1) {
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

    /** getDismountLocationForPassenger: on its top, in its middle. */
    @Override
    public void dismount(Entity rider) {
        rider.mountEntity(null);
        if (!(rider instanceof EntityPlayer)) {
            rider.setLocationAndAngles(this.posX, this.boundingBox.maxY, this.posZ, rider.rotationYaw,
                rider.rotationPitch);
        }
    }

    /**
     * Camera.setup's distance behind a player (MixinEntityRenderer.orientCamera): the more of its own (4) and its
     * mount's CAMERA_DISTANCE times its scale (a happy ghast's 8).
     */
    public static float cameraDistance(Entity viewer) {
        float d = 4.0F;
        Entity v = viewer == null ? null : viewer.ridingEntity;
        if (v instanceof EntityBoatSeat) {
            v = ((EntityBoatSeat) v).vehicle();
        }
        if (v instanceof EntityHappyGhast) {
            d = Math.max(d, 8.0F * ((EntityHappyGhast) v).scale());
        }
        return d;
    }

    /** Where a player getting off stands (MixinEntityLivingBase.dismountEntity). */
    public double[] dismountLocation() {
        return new double[] { this.posX, this.boundingBox.maxY, this.posZ };
    }

    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    // ------------------------------------------------------------------ the harness

    public ItemStack getBodyItem() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_BODY);
    }

    /** setItemSlot(BODY), with onEquipItem: the harness's equip sound (one already in the world), EQUIP/UNEQUIP. */
    public void setBodyItem(ItemStack stack) {
        ItemStack old = getBodyItem();
        this.dataWatcher.updateObject(DATA_BODY, stack == null ? null : stack.copy());
        if (stack == null) {
            this.dataWatcher.setObjectWatched(DATA_BODY);
        }
        if (this.worldObj == null || this.worldObj.isRemote || this.ticksExisted == 0 || !this.addedToChunk
            || (old == null) == (stack == null) && (old == null || ItemStack.areItemStacksEqual(old, stack))) {
            return;
        }
        if (ItemHarness.is(stack)) {
            playSound(FutureOld.MOD_ID + ":entity.happy_ghast.equip", 1.0F, 1.0F);
        }
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, stack != null ? 5 : 4, this);
    }

    /** canUseSlot(BODY) and can_equip_harness: alive and grown. */
    public boolean canWearHarness() {
        return isEntityAlive() && !isChild();
    }

    // ------------------------------------------------------------------ interaction

    /**
     * Mob.interact: shears (not ridden, not sneaking) take its harness off; a ghastling takes food; a grown one is
     * given a harness, and with one is ridden (not sneaking). 1.7.10's name tag and lead are their own (false here).
     */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && stack.getItem() == Items.name_tag) {
            return false;
        }
        if (stack != null && stack.getItem() == Items.shears && this.riddenByEntity == null && !player.isSneaking()) {
            ItemStack body = getBodyItem();
            if (ItemHarness.is(body)) {
                if (!this.worldObj.isRemote) {
                    stack.damageItem(1, player);
                    setBodyItem(null);
                    Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                    entityDropItem(body.copy(), (float) (PASSENGER_ATTACHMENTS[0][1] * scale()));
                    playSound(FutureOld.MOD_ID + ":entity.happy_ghast.unequip", 1.0F, 1.0F);
                }
                return true;
            }
        }
        if (isChild()) {
            return super.interact(player);
        }
        if (ItemHarness.is(stack) && getBodyItem() == null && canWearHarness()) {
            // Equippable.equipOnTarget: one of the stack (a creative player's too), a guaranteed drop
            if (!this.worldObj.isRemote) {
                setBodyItem(stack.splitStack(1));
                if (stack.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            return true;
        }
        if (getBodyItem() != null && !player.isSneaking()) {
            if (!this.worldObj.isRemote) {
                addPassenger(player);
            }
            return true;
        }
        return super.interact(player);
    }

    /** isFood: happy_ghast_food (a ghastling grows by it). */
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return stack != null && isFoodItem(stack);
    }

    /** canFallInLove: never. */
    @Override
    protected boolean canFallInLove() {
        return false;
    }

    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityHappyGhast(this.worldObj);
    }

    // ------------------------------------------------------------------ sounds

    private String sound(String event) {
        return FutureOld.MOD_ID + ":entity." + (isChild() ? "ghastling." : "happy_ghast.") + event;
    }

    @Override
    protected String getLivingSound() {
        return sound("ambient");
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    /** getSoundVolume: 4 grown (heard 64 away), 1 a ghastling. */
    @Override
    protected float getSoundVolume() {
        return isChild() ? 1.0F : 4.0F;
    }

    /** getVoicePitch: 1. */
    @Override
    protected float getSoundPitch() {
        return 1.0F;
    }

    /** getAmbientSoundInterval: 80, six times that ridden. */
    @Override
    public int getTalkInterval() {
        return passengerCount() > 0 ? 80 * 6 : 80;
    }

    /** playStepSound: none. */
    @Override
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {}

    // ------------------------------------------------------------------ drops and saving

    /** Its harness drops (a guaranteed drop). */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        if (getBodyItem() != null) {
            entityDropItem(getBodyItem().copy(), 0.0F);
            setBodyItem(null);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("still_timeout", this.serverStillTimeout);
        NBTTagCompound equipment = new NBTTagCompound();
        if (getBodyItem() != null) {
            equipment.setTag("body", getBodyItem().writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("equipment", equipment);
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        setBodyItem(equipment.hasKey("body") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("body")) : null);
        setServerStillTimeout(tag.getInteger("still_timeout"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ dispensers

    /** EquipmentDispenseItemBehavior: a harness onto a grown happy ghast before the dispenser without one. */
    public static void registerDispensing() {
        for (Object o : Item.itemRegistry) {
            if (o instanceof ItemHarness) {
                IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
                    .getObject(o);
                BlockDispenser.dispenseBehaviorRegistry.putObject(o, new Dispense(old));
            }
        }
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
                .getEntitiesWithinAABB(EntityHappyGhast.class, box)) {
                EntityHappyGhast g = (EntityHappyGhast) o;
                if (!g.canWearHarness() || g.getBodyItem() != null) {
                    continue;
                }
                g.setBodyItem(stack.splitStack(1));
                g.func_110163_bv();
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

    // ------------------------------------------------------------------ its controls

    /** HappyGhast.HappyGhastFloatGoal: not while still. */
    private final class HappyGhastFloatGoal extends Goals.Float {

        HappyGhastFloatGoal(MobAi ai) {
            super(ai);
        }

        @Override
        public boolean canUse() {
            return !isOnStillTimeout() && super.canUse();
        }
    }

    /**
     * HappyGhast.HappyGhastLookControl: still, squared to the nearest side; asked to look, turned there whole; else
     * facing its way (Ghast.faceMovementDirection).
     */
    private final class HappyGhastLookControl extends LookControl {

        HappyGhastLookControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            EntityHappyGhast g = EntityHappyGhast.this;
            if (isOnStillTimeout()) {
                float closeAngle = wrapDegrees90(g.rotationYaw);
                g.rotationYaw -= closeAngle;
                g.rotationYawHead = g.rotationYaw;
            } else if (this.lookAtCooldown > 0) {
                this.lookAtCooldown--;
                double xdd = this.wantedX - g.posX;
                double zdd = this.wantedZ - g.posZ;
                g.rotationYaw = -((float) Math.atan2(xdd, zdd)) * (180.0F / (float) Math.PI);
                g.renderYawOffset = g.rotationYaw;
                g.rotationYawHead = g.renderYawOffset;
            } else {
                g.rotationYaw = -((float) Math.atan2(g.motionX, g.motionZ)) * (180.0F / (float) Math.PI);
                g.renderYawOffset = g.rotationYaw;
            }
        }

        /** Mth.wrapDegrees90. */
        private float wrapDegrees90(float angle) {
            float a = angle % 90.0F;
            if (a >= 45.0F) {
                a -= 90.0F;
            }
            if (a < -45.0F) {
                a += 90.0F;
            }
            return a;
        }
    }

    /** HappyGhast.HappyGhastBodyRotationControl: ridden, its head and body take its turn. */
    private final class HappyGhastBodyRotationControl extends BodyRotationControl {

        HappyGhastBodyRotationControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void clientTick() {
            if (EntityHappyGhast.this.riddenByEntity != null) {
                this.mob.rotationYawHead = this.mob.rotationYaw;
                this.mob.renderYawOffset = this.mob.rotationYawHead;
            }
            super.clientTick();
        }
    }

    /** HappyGhast.BabyFlyingPathNavigation: going straight where nothing solid is between (fluids do not stop it). */
    private static final class BabyFlyingPathNavigation extends FlyingPathNavigation {

        BabyFlyingPathNavigation(MobAi ai) {
            super(ai);
        }

        @Override
        protected boolean canMoveDirectly(net.minecraft.util.Vec3 start, net.minecraft.util.Vec3 stop) {
            return isClearForMovementBetween(start, stop, false);
        }
    }
}
