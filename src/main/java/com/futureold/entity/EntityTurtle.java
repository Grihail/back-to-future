package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockTurtleEgg;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.AmphibiousPathNavigation;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.futureold.mixins.early.AccessorEntityAnimal;
import com.google.gson.Gson;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Turtle: walks slowly, swims, returns home to lay eggs on sand; babies drop a scute when grown. */
public class EntityTurtle extends EntityModAnimal {

    private static final int DATA_HAS_EGG = 16;
    private static final int DATA_LAYING_EGG = 17;
    /** !isInWater() && onGround(): the client's model (TurtleRenderState.isOnLand); 1.7.10 does not send onGround. */
    private static final int DATA_ON_LAND = 18;
    public static final float BABY_SCALE = 0.3F;
    private static final float WIDTH = 1.2F;
    private static final float HEIGHT = 0.4F;
    /** DamageTypes.LIGHTNING_BOLT (thunderHit). */
    public static final DamageSource LIGHTNING = new DamageSource("lightningBolt");

    /** BABY_ON_LAND_SELECTOR: a baby out of water. */
    public static final Predicate<EntityLivingBase> BABY_ON_LAND = e -> e.isChild() && !e.isInWater();

    private int layEggCounter;
    private int homeX;
    private int homeY;
    private int homeZ;
    private int[] travelPos;
    private boolean goingHome;
    private float moveDist;
    private float nextStep = 1.0F;
    private boolean killedByLightning;

    public EntityTurtle(World world) {
        super(world);
        setSize(WIDTH, HEIGHT);
        this.stepHeight = 1.0F;
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        this.ai.setPathfindingMalus(PathType.DOOR_IRON_CLOSED, -1.0F);
        this.ai.setPathfindingMalus(PathType.DOOR_WOOD_CLOSED, -1.0F);
        this.ai.setPathfindingMalus(PathType.DOOR_OPEN, -1.0F);
        this.ai.moveControl = new TurtleMoveControl();
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new TurtlePathNavigation();
        // registerGoals
        this.ai.goalSelector.addGoal(0, new TurtlePanicGoal(1.2D));
        this.ai.goalSelector.addGoal(1, new TurtleBreedGoal(1.0D));
        this.ai.goalSelector.addGoal(1, new TurtleLayEggGoal(1.0D));
        this.ai.goalSelector.addGoal(2, new Goals.Tempt(this.ai, 1.1D, EntityTurtle::isFood, false));
        this.ai.goalSelector.addGoal(3, new TurtleGoToWaterGoal(1.0D));
        this.ai.goalSelector.addGoal(4, new TurtleGoHomeGoal(1.0D));
        this.ai.goalSelector.addGoal(7, new TurtleTravelGoal(1.0D));
        this.ai.goalSelector.addGoal(8, new Goals.LookAtPlayer(this.ai, 8.0F));
        this.ai.goalSelector.addGoal(9, new TurtleRandomStrollGoal(1.0D, 100));
    }

    public static void register(Object mod) {
        // clientTrackingRange 10
        EntityRegistry.registerModEntity(EntityTurtle.class, "turtle", 64, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_HAS_EGG, (byte) 0);
        this.dataWatcher.addObject(DATA_LAYING_EGG, (byte) 0);
        this.dataWatcher.addObject(DATA_ON_LAND, (byte) 0);
    }

    /** createAttributes: Animal's (follow range 16), health 30, speed 0.25 (step height 1: the constructor's). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    /** 1.2 by 0.4; a baby BABY_DIMENSIONS (0.3 of that: 0.36 by 0.12). */
    @Override
    public void setScaleForAge(boolean child) {
        float w = child ? WIDTH * BABY_SCALE : WIDTH;
        float h = child ? HEIGHT * BABY_SCALE : HEIGHT;
        if (w != this.width || h != this.height) {
            float old = this.width;
            this.width = w;
            this.height = h;
            this.boundingBox.maxX = this.boundingBox.minX + w;
            this.boundingBox.maxZ = this.boundingBox.minZ + w;
            this.boundingBox.maxY = this.boundingBox.minY + h;
            if (w > old && this.ticksExisted > 0 && !this.worldObj.isRemote) {
                moveEntity(old - w, 0.0D, old - w);
            }
        }
    }

    /** EntityDimensions' default eye height: 0.85 of its height. */
    @Override
    public float getEyeHeight() {
        return this.height * 0.85F;
    }

    // ------------------------------------------------------------------ the turtle's data

    public static final class Data {

        /** turtle_food (seagrass), the sand tag (where eggs hatch), what it drops (seagrass) and drops grown up. */
        public List<String> food = Collections.emptyList();
        public List<String> sand = Collections.emptyList();
        public String seagrass;
        public List<String> grow = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityTurtle.class.getResourceAsStream("/assets/futureold/turtles.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("turtles.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** turtle_food. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    // ------------------------------------------------------------------ home and egg

    public void setHomePos(int x, int y, int z) {
        this.homeX = x;
        this.homeY = y;
        this.homeZ = z;
    }

    /** BlockPos.closerToCenterThan(position, dist) of its home. */
    boolean homeCloserThan(double dist) {
        double dx = this.homeX + 0.5D - this.posX;
        double dy = this.homeY + 0.5D - this.posY;
        double dz = this.homeZ + 0.5D - this.posZ;
        return dx * dx + dy * dy + dz * dz < dist * dist;
    }

    public boolean hasEgg() {
        return this.dataWatcher.getWatchableObjectByte(DATA_HAS_EGG) != 0;
    }

    private void setHasEgg(boolean onOff) {
        this.dataWatcher.updateObject(DATA_HAS_EGG, (byte) (onOff ? 1 : 0));
    }

    public boolean isLayingEgg() {
        return this.dataWatcher.getWatchableObjectByte(DATA_LAYING_EGG) != 0;
    }

    private void setLayingEgg(boolean on) {
        this.layEggCounter = on ? 1 : 0;
        this.dataWatcher.updateObject(DATA_LAYING_EGG, (byte) (on ? 1 : 0));
    }

    /** TurtleRenderState.isOnLand: out of water on the ground (the server's, sent). */
    public boolean isOnLand() {
        return this.worldObj.isRemote ? this.dataWatcher.getWatchableObjectByte(DATA_ON_LAND) != 0
            : !isInWater() && this.onGround;
    }

    /** canFallInLove: not with an egg. */
    @Override
    protected boolean canFallInLove() {
        return super.canFallInLove() && !hasEgg();
    }

    /** finalizeSpawn: its home is where it is; then AgeableMob's (after a group's first, one time in 20 a baby). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        setHomePos(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY),
            MathHelper.floor_double(this.posZ));
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= 0.05F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** checkTurtleSpawnRules: under the sea's level + 4, on sand, bright enough (more than 8). */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        return y < EntityDrowned.seaLevel(this.worldObj) + 4 && BlockTurtleEgg.onSand(this.worldObj, x, y, z)
            && this.worldObj.getFullBlockLightValue(x, y, z) > 8
            && this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    /** getBreedOffspring: a turtle (bred turtles lay eggs instead; a spawn egg on one makes a baby). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityTurtle(this.worldObj);
    }

    /** getWalkTargetValue: water 10 (not going home), sand under it 10, else the light less a half. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        if (!this.goingHome && RandomPos.isWater(this.worldObj, x, y, z)) {
            return 10.0F;
        }
        return BlockTurtleEgg.onSand(this.worldObj, x, y, z) ? 10.0F : this.worldObj.getLightBrightness(x, y, z) - 0.5F;
    }

    /** Blocks.WATER there (source or flowing; not a waterlogged block). */
    private static boolean isWaterBlock(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b == Blocks.water || b == Blocks.flowing_water;
    }

    // ------------------------------------------------------------------ ticks

    /** aiStep: while laying, the sand's break particles every 5 ticks (and a vibration). */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DATA_ON_LAND, (byte) (!isInWater() && this.onGround ? 1 : 0));
        }
        if (isEntityAlive() && isLayingEgg() && this.layEggCounter >= 1 && this.layEggCounter % 5 == 0) {
            int x = MathHelper.floor_double(this.posX);
            int y = MathHelper.floor_double(this.posY);
            int z = MathHelper.floor_double(this.posZ);
            if (BlockTurtleEgg.onSand(this.worldObj, x, y, z)) {
                this.worldObj.playAuxSFX(
                    2001,
                    x,
                    y,
                    z,
                    Block.getIdFromBlock(this.worldObj.getBlock(x, y - 1, z))
                        + (this.worldObj.getBlockMetadata(x, y - 1, z) << 12));
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this); // entity_action
            }
        }
    }

    /** AgeableMob.setAge: crossing 0 is ageBoundaryReached. */
    @Override
    public void setGrowingAge(int age) {
        int old = getGrowingAge();
        super.setGrowingAge(age);
        if (old < 0 && age >= 0 || old >= 0 && age < 0) {
            ageBoundaryReached();
        }
    }

    /** ageBoundaryReached: grown up, its gameplay/turtle_grow gift (a scute), with mob drops. */
    private void ageBoundaryReached() {
        if (!isChild() && this.worldObj != null
            && !this.worldObj.isRemote
            && this.worldObj.getGameRules()
                .getGameRuleBooleanValue("doMobLoot")) {
            for (String ref : data().grow) {
                ItemStack s = Refs.stack(ref, 1);
                if (s != null) {
                    entityDropItem(s, 0.0F);
                }
            }
        }
    }

    // ------------------------------------------------------------------ movement

    /** Only the server moves it; slow swimming in water, then movement sounds. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateLimbs();
            return;
        }
        double x0 = this.posX;
        double y0 = this.posY;
        double z0 = this.posZ;
        if (isInWater()) {
            moveRelative(0.1F, strafe, this.ai.yya, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            if (this.ai.getTarget() == null && (!this.goingHome || !homeCloserThan(20.0D))) {
                this.motionY -= 0.005D;
            }
            updateLimbs();
        } else {
            super.moveEntityWithHeading(strafe, forward);
        }
        movementEmission(this.posX - x0, this.posY - y0, this.posZ - z0);
    }

    /** calculateEntityAnimation(false). */
    private void updateLimbs() {
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
        this.limbSwingAmount += (Math.min(f, 1.0F) - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** Entity.moveRelative: the input (at most 1 long) times the speed, turned by its yaw. */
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

    /** No 1.7.10 steps: their sounds and swim are movementEmission's. */
    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    /** Plays step or swim sounds every 0.15 blocks walked. */
    private void movementEmission(double dx, double dy, double dz) {
        float moved = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.6F;
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz) * 0.6F;
        boolean climbing = isOnLadder();
        this.moveDist += climbing ? moved : horizontal;
        this.distanceWalkedModified += horizontal;
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY - 0.2D - this.yOffset);
        int z = MathHelper.floor_double(this.posZ);
        if (this.moveDist > this.nextStep && this.worldObj.getBlock(x, y, z)
            .getMaterial() != Material.air) {
            if (this.onGround || climbing) {
                this.nextStep = this.moveDist + 0.15F;
                playSound(sound(isChild() ? "shamble_baby" : "shamble"), 0.15F, 1.0F);
            } else if (isInWater()) {
                this.nextStep = this.moveDist + 0.15F;
                float volume = Math.min(
                    1.0F,
                    (float) Math.sqrt(
                        this.motionX * this.motionX * 0.2D + this.motionY * this.motionY
                            + this.motionZ * this.motionZ * 0.2D) * 0.35F);
                playSound(
                    sound("swim"),
                    volume * 1.5F,
                    1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.4F);
            }
        }
    }

    /** Water check using 26.3's touch test; the turtle is not pushed by currents. */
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

    /** canBeLeashed: false. */
    @Override
    public boolean allowLeashing() {
        return false;
    }

    // ------------------------------------------------------------------ lightning, sounds, drops

    /** thunderHit: hurt by lightning without limit (and not set on fire as 1.7.10's). */
    @Override
    public void onStruckByLightning(EntityLightningBolt lightning) {
        attackEntityFrom(LIGHTNING, Float.MAX_VALUE);
    }

    @Override
    public void onDeath(DamageSource source) {
        this.killedByLightning = source == LIGHTNING || "lightningBolt".equals(source.getDamageType());
        super.onDeath(source);
    }

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.turtle." + event;
    }

    /** getAmbientSoundInterval: 200. */
    @Override
    public int getTalkInterval() {
        return 200;
    }

    /** getAmbientSound: breathing, an adult out of water on the ground; else none (Mob's). */
    @Override
    protected String getLivingSound() {
        return !isInWater() && this.onGround && !isChild() ? sound("ambient_land") : null;
    }

    @Override
    protected String getHurtSound() {
        return sound(isChild() ? "hurt_baby" : "hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound(isChild() ? "death_baby" : "death");
    }

    @Override
    protected String getSwimSound() {
        return sound("swim");
    }

    /** Drops 0-2 seagrass, a bowl if killed by lightning; babies drop nothing. */
    @Override
    protected void dropFewItems(boolean killedByPlayer, int looting) {
        int count = this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        ItemStack seagrass = data().seagrass == null ? null : Refs.stack(data().seagrass, count);
        if (count > 0 && seagrass != null) {
            entityDropItem(seagrass, 0.0F);
        }
        if (this.killedByLightning) {
            entityDropItem(new ItemStack(Items.bowl), 0.0F);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setIntArray("home_pos", new int[] { this.homeX, this.homeY, this.homeZ });
        tag.setBoolean("has_egg", hasEgg());
    }

    /** readAdditionalSaveData: no home saved, where it is. */
    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        int[] home = tag.getIntArray("home_pos");
        if (home.length == 3) {
            setHomePos(home[0], home[1], home[2]);
        } else {
            setHomePos(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ));
        }
        super.readEntityFromNBT(tag);
        setHasEgg(tag.getBoolean("has_egg"));
    }

    // ------------------------------------------------------------------ controls and goals

    /** Turtle movement: slower on land and far from home, rising a little in water. */
    private final class TurtleMoveControl extends MoveControl {

        TurtleMoveControl() {
            super(EntityTurtle.this.ai);
        }

        private void updateSpeed() {
            EntityTurtle t = EntityTurtle.this;
            if (t.isInWater()) {
                t.motionY += 0.005D;
                if (!t.homeCloserThan(16.0D)) {
                    this.ai.setSpeed(Math.max(this.ai.getSpeed() / 2.0F, 0.08F));
                }
                if (t.isChild()) {
                    this.ai.setSpeed(Math.max(this.ai.getSpeed() / 3.0F, 0.06F));
                }
            } else if (t.onGround) {
                this.ai.setSpeed(Math.max(this.ai.getSpeed() / 2.0F, 0.06F));
            }
        }

        @Override
        public void tick() {
            updateSpeed();
            if (this.operation == Operation.MOVE_TO && !this.ai.navigation.isDone()) {
                double xd = this.wantedX - this.mob.posX;
                double yd = this.wantedY - this.mob.posY;
                double zd = this.wantedZ - this.mob.posZ;
                double dd = Math.sqrt(xd * xd + yd * yd + zd * zd);
                if (dd < 1.0E-5F) {
                    this.ai.setSpeed(0.0F);
                } else {
                    yd /= dd;
                    float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
                    this.mob.rotationYaw = rotlerp(this.mob.rotationYaw, yRotD, 90.0F);
                    this.mob.renderYawOffset = this.mob.rotationYaw;
                    float targetSpeed = (float) (this.speedModifier * this.ai.movementSpeed());
                    float speed = this.ai.getSpeed();
                    this.ai.setSpeed(speed + 0.125F * (targetSpeed - speed));
                    this.mob.motionY += this.ai.getSpeed() * yd * 0.1D;
                }
            } else {
                this.ai.setSpeed(0.0F);
            }
        }
    }

    /** TurtlePathNavigation: amphibious; travelling it stops only in water, else anywhere over something. */
    private final class TurtlePathNavigation extends AmphibiousPathNavigation {

        TurtlePathNavigation() {
            super(EntityTurtle.this.ai);
        }

        @Override
        public boolean isStableDestination(int x, int y, int z) {
            return EntityTurtle.this.travelPos != null ? isWaterBlock(this.level, x, y, z)
                : !this.level.isAirBlock(x, y - 1, z);
        }
    }

    /** TurtlePanicGoal: to water within 7 if there is any, else a random place. */
    private final class TurtlePanicGoal extends Goals.Panic {

        TurtlePanicGoal(double speedModifier) {
            super(EntityTurtle.this.ai, speedModifier);
        }

        @Override
        public boolean canUse() {
            if (!shouldPanic()) {
                return false;
            }
            int[] water = lookForWater(7);
            if (water != null) {
                this.posX = water[0];
                this.posY = water[1];
                this.posZ = water[2];
                return true;
            }
            return findRandomPosition();
        }
    }

    /** TurtleBreedGoal: not with an egg; bred, it carries one (no baby, no hearts), with the wait and experience. */
    private final class TurtleBreedGoal extends Goals.Breed {

        TurtleBreedGoal(double speedModifier) {
            super(EntityTurtle.this.ai, speedModifier);
        }

        @Override
        public boolean canUse() {
            return super.canUse() && !hasEgg();
        }

        @Override
        protected void breed() {
            setHasEgg(true);
            com.futureold.advancement.Triggers.bred(this.animal, this.partner, null);
            this.animal.setGrowingAge(6000);
            this.partner.setGrowingAge(6000);
            this.animal.resetInLove();
            this.partner.resetInLove();
            if (this.animal.worldObj.getGameRules()
                .getGameRuleBooleanValue("doMobLoot")) {
                this.animal.worldObj.spawnEntityInWorld(
                    new EntityXPOrb(
                        this.animal.worldObj,
                        this.animal.posX,
                        this.animal.posY,
                        this.animal.posZ,
                        this.animal.getRNG()
                            .nextInt(7) + 1));
            }
        }
    }

    /** With an egg near home, digs into sand for 200 ticks and lays 1 to 4 eggs. */
    private final class TurtleLayEggGoal extends Goals.MoveToBlock {

        TurtleLayEggGoal(double speedModifier) {
            super(EntityTurtle.this.ai, speedModifier, 16);
        }

        @Override
        public boolean canUse() {
            return hasEgg() && homeCloserThan(9.0D) && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && hasEgg() && homeCloserThan(9.0D);
        }

        @Override
        public void tick() {
            super.tick();
            EntityTurtle t = EntityTurtle.this;
            if (!t.isInWater() && isReachedTarget()) {
                if (t.layEggCounter < 1) {
                    t.setLayingEgg(true);
                } else if (t.layEggCounter > adjustedTickDelay(200)) {
                    World world = t.worldObj;
                    world.playSoundEffect(
                        MathHelper.floor_double(t.posX) + 0.5D,
                        MathHelper.floor_double(t.posY) + 0.5D,
                        MathHelper.floor_double(t.posZ) + 0.5D,
                        sound("lay_egg"),
                        0.3F,
                        0.9F + world.rand.nextFloat() * 0.2F);
                    int ex = this.blockPos[0];
                    int ey = this.blockPos[1] + 1;
                    int ez = this.blockPos[2];
                    Block egg = ModBlocks.get("turtle_egg");
                    if (egg != null) {
                        world.setBlock(ex, ey, ez, egg, BlockTurtleEgg.metaOf(t.rand.nextInt(4) + 1), 3);
                        Vibrations.emit(world, ex + 0.5D, ey + 0.5D, ez + 0.5D, 13, t); // block_place
                    }
                    t.setHasEgg(false);
                    t.setLayingEgg(false);
                    ((AccessorEntityAnimal) t).futureold$setInLove(600);
                }
                if (t.isLayingEgg()) {
                    t.layEggCounter++;
                }
            }
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            return world.isAirBlock(x, y + 1, z) && BlockTurtleEgg.isSand(world, x, y, z);
        }
    }

    /** Heads for water within 24 blocks. */
    private final class TurtleGoToWaterGoal extends Goals.MoveToBlock {

        TurtleGoToWaterGoal(double speedModifier) {
            // 26.3's isBaby() ? 2.0 : speedModifier, read in the constructor: never a baby then
            super(EntityTurtle.this.ai, speedModifier, 24);
            this.verticalSearchStart = -1;
        }

        @Override
        public boolean canContinueToUse() {
            return !isInWater() && this.tryTicks <= 1200
                && isValidTarget(this.mob.worldObj, this.blockPos[0], this.blockPos[1], this.blockPos[2]);
        }

        @Override
        public boolean canUse() {
            if (isChild() && !isInWater()) {
                return super.canUse();
            }
            return !EntityTurtle.this.goingHome && !isInWater() && !hasEgg() && super.canUse();
        }

        @Override
        public boolean shouldRecalculatePath() {
            return this.tryTicks % 160 == 0;
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            return isWaterBlock(world, x, y, z);
        }
    }

    /** Heads home when carrying an egg, or now and then when far away. */
    private final class TurtleGoHomeGoal extends Goal {

        private final double speedModifier;
        private boolean stuck;
        private int closeToHomeTryTicks;

        TurtleGoHomeGoal(double speedModifier) {
            this.speedModifier = speedModifier;
        }

        @Override
        public boolean canUse() {
            if (isChild()) {
                return false;
            }
            if (hasEgg()) {
                return true;
            }
            return EntityTurtle.this.rand.nextInt(reducedTickDelay(700)) == 0 && !homeCloserThan(64.0D);
        }

        @Override
        public void start() {
            EntityTurtle.this.goingHome = true;
            this.stuck = false;
            this.closeToHomeTryTicks = 0;
        }

        @Override
        public void stop() {
            EntityTurtle.this.goingHome = false;
        }

        @Override
        public boolean canContinueToUse() {
            return !homeCloserThan(7.0D) && !this.stuck && this.closeToHomeTryTicks <= adjustedTickDelay(600);
        }

        @Override
        public void tick() {
            EntityTurtle t = EntityTurtle.this;
            boolean closeToHome = homeCloserThan(16.0D);
            if (closeToHome) {
                this.closeToHomeTryTicks++;
            }
            if (t.ai.navigation.isDone()) {
                Vec3 homePosVec = Vec3.createVectorHelper(t.homeX + 0.5D, t.homeY, t.homeZ + 0.5D);
                Vec3 nextPos = RandomPos.defaultPosTowards(t, 16, 3, homePosVec, Math.PI / 10.0D);
                if (nextPos == null) {
                    nextPos = RandomPos.defaultPosTowards(t, 8, 7, homePosVec, Math.PI / 2.0D);
                }
                if (nextPos != null && !closeToHome
                    && !isWaterBlock(
                        t.worldObj,
                        MathHelper.floor_double(nextPos.xCoord),
                        MathHelper.floor_double(nextPos.yCoord),
                        MathHelper.floor_double(nextPos.zCoord))) {
                    nextPos = RandomPos.defaultPosTowards(t, 16, 5, homePosVec, Math.PI / 2.0D);
                }
                if (nextPos == null) {
                    this.stuck = true;
                    return;
                }
                t.ai.navigation.moveTo(nextPos.xCoord, nextPos.yCoord, nextPos.zCoord, this.speedModifier);
            }
        }
    }

    /** Travels far through water when not heading home. */
    private final class TurtleTravelGoal extends Goal {

        private final double speedModifier;
        private boolean stuck;

        TurtleTravelGoal(double speedModifier) {
            this.speedModifier = speedModifier;
        }

        @Override
        public boolean canUse() {
            return !EntityTurtle.this.goingHome && !hasEgg() && isInWater();
        }

        @Override
        public void start() {
            EntityTurtle t = EntityTurtle.this;
            int xt = t.rand.nextInt(1025) - 512;
            int yt = t.rand.nextInt(9) - 4;
            int zt = t.rand.nextInt(1025) - 512;
            if (yt + t.posY > EntityDrowned.seaLevel(t.worldObj) - 1) {
                yt = 0;
            }
            t.travelPos = new int[] { MathHelper.floor_double(xt + t.posX), MathHelper.floor_double(yt + t.posY),
                MathHelper.floor_double(zt + t.posZ) };
            this.stuck = false;
        }

        @Override
        public void tick() {
            EntityTurtle t = EntityTurtle.this;
            if (t.travelPos == null) {
                this.stuck = true;
                return;
            }
            if (t.ai.navigation.isDone()) {
                Vec3 targetPos = Vec3.createVectorHelper(t.travelPos[0] + 0.5D, t.travelPos[1], t.travelPos[2] + 0.5D);
                Vec3 nextPos = RandomPos.defaultPosTowards(t, 16, 3, targetPos, Math.PI / 10.0D);
                if (nextPos == null) {
                    nextPos = RandomPos.defaultPosTowards(t, 8, 7, targetPos, Math.PI / 2.0D);
                }
                if (nextPos != null) {
                    int xc = MathHelper.floor_double(nextPos.xCoord);
                    int zc = MathHelper.floor_double(nextPos.zCoord);
                    // hasChunksAt: the chunks only (the y is no bound; in a cubic world the cubes at its y)
                    int yc = MathHelper.floor_double(nextPos.yCoord);
                    if (!t.worldObj.checkChunksExist(xc - 34, yc, zc - 34, xc + 34, yc, zc + 34)) {
                        nextPos = null;
                    }
                }
                if (nextPos == null) {
                    this.stuck = true;
                    return;
                }
                t.ai.navigation.moveTo(nextPos.xCoord, nextPos.yCoord, nextPos.zCoord, this.speedModifier);
            }
        }

        @Override
        public boolean canContinueToUse() {
            EntityTurtle t = EntityTurtle.this;
            return !t.ai.navigation.isDone() && !this.stuck && !t.goingHome && !t.isInLove() && !t.hasEgg();
        }

        @Override
        public void stop() {
            EntityTurtle.this.travelPos = null;
            super.stop();
        }
    }

    /** TurtleRandomStrollGoal: on land only, not going home and without an egg. */
    private final class TurtleRandomStrollGoal extends Goals.RandomStroll {

        TurtleRandomStrollGoal(double speedModifier, int interval) {
            super(EntityTurtle.this.ai, speedModifier, interval, true);
        }

        @Override
        public boolean canUse() {
            return !this.ai.mob.isInWater() && !EntityTurtle.this.goingHome && !hasEgg() && super.canUse();
        }
    }
}
