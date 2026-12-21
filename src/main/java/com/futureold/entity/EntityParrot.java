package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockPowderSnow;
import com.futureold.content.Refs;
import com.futureold.entity.ai.FlyingPathNavigation;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.google.gson.Gson;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Parrot: flies, imitates mobs, sits on its owner's shoulder, dances by jukeboxes; tamed with seeds. */
public class EntityParrot extends EntityModTamable {

    private static final int DATA_VARIANT_ID = 18;
    private static final int DATA_ON_GROUND = 19;
    private static final float EYE_HEIGHT = 0.54F;

    /** Parrot.Variant, by its id. */
    public enum Variant {

        RED_BLUE("red_blue"),
        BLUE("blue"),
        GREEN("green"),
        YELLOW_BLUE("yellow_blue"),
        GRAY("gray");

        public final String serializedName;

        Variant(String name) {
            this.serializedName = name;
        }

        /** ByIdMap.continuous with CLAMP. */
        public static Variant byId(int id) {
            Variant[] all = values();
            return all[Math.max(0, Math.min(id, all.length - 1))];
        }
    }

    /** MOB_SOUND_MAP: 26.3's id of a mob to the sound it is imitated by ("" the happy ghast's EMPTY). */
    private static final Map<String, String> MOB_SOUND_MAP = new HashMap<>();

    static {
        for (String id : new String[] { "blaze", "bogged", "breeze", "camel_husk", "creaking", "creeper", "drowned",
            "elder_guardian", "ender_dragon", "endermite", "evoker", "frostbite", "ghast", "guardian", "hoglin", "husk",
            "illusioner", "magma_cube", "parched", "phantom", "piglin", "piglin_brute", "pillager", "ravager", "shulker",
            "silverfish", "skeleton", "slime", "spider", "stray", "vex", "vindicator", "warden", "witch", "wither", "wither_skeleton",
            "zoglin", "zombie", "zombie_horse", "zombie_nautilus", "zombie_villager" }) {
            MOB_SOUND_MAP.put(id, FutureOld.MOD_ID + ":entity.parrot.imitate." + id);
        }
        MOB_SOUND_MAP.put("cave_spider", FutureOld.MOD_ID + ":entity.parrot.imitate.spider");
        MOB_SOUND_MAP.put("happy_ghast", "");
    }

    public float flap;
    public float flapSpeed;
    public float oFlapSpeed;
    public float oFlap;
    private float flapping = 1.0F;
    private float nextFlap = 1.0F;
    /** Entity.flyDist. */
    private float flyDist;
    private boolean partyParrot;
    private int[] jukebox;
    private int rideCooldownCounter;

    public EntityParrot(World world) {
        super(world);
        setSize(0.5F, 0.9F);
        // FLYING_SPEED 0.4 (here: 1.7.10 applies the attributes in the base constructor, before the mob's AI exists)
        this.ai.flyingSpeed = 0.4F;
        this.ai.moveControl = new MoveControl.Flying(this.ai, 10, false);
        this.ai.lookControl = new LookControl(this.ai);
        FlyingPathNavigation navigation = new FlyingPathNavigation(this.ai);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        this.ai.navigation = navigation;
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, -1.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.ai.setPathfindingMalus(PathType.COCOA, -1.0F);
        // registerGoals
        this.ai.goalSelector.addGoal(0, new TamablePanicGoal(1.25D));
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, new Goals.LookAtPlayer(this.ai, EntityPlayer.class, 8.0F, 0.02F));
        this.ai.goalSelector.addGoal(2, new Goals.SitWhenOrderedTo(this));
        this.ai.goalSelector.addGoal(2, new Goals.FollowOwner(this, 1.0D, 5.0F, 1.0F));
        this.ai.goalSelector.addGoal(2, new ParrotWanderGoal(1.0D));
        this.ai.goalSelector.addGoal(3, new LandOnOwnersShoulderGoal());
        this.ai.goalSelector.addGoal(3, new Goals.FollowMob(this.ai, 1.0D, 3.0F, 7.0F));
    }

    public static void register(Object mod) {
        // clientTrackingRange 8
        EntityRegistry.registerModEntity(EntityParrot.class, "parrot", 70, mod, 128, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_VARIANT_ID, 0);
        this.dataWatcher.addObject(DATA_ON_GROUND, (byte) 0);
    }

    /** createAttributes: Animal's, health 6, speed 0.2, attack damage 3 (the flying speed in the constructor). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(6.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.2F);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
    }

    @Override
    public float getEyeHeight() {
        return EYE_HEIGHT;
    }

    // ------------------------------------------------------------------ data

    public static final class Data {

        /** parrot_food, parrot_poisonous_food (references). */
        public List<String> food = Collections.emptyList();
        public List<String> poisonous_food = Collections.emptyList();
        /** parrots_spawnable_on; logs (what it perches on with leaves). */
        public List<String> spawnable_on = Collections.emptyList();
        /** Whether air is one of parrots_spawnable_on (no reference names it). */
        public boolean on_air;
        public List<String> logs = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityParrot.class.getResourceAsStream("/assets/futureold/parrots.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("parrots.json", e);
                data = new Data();
            }
        }
        return data;
    }

    public Variant getVariant() {
        return Variant.byId(this.dataWatcher.getWatchableObjectInt(DATA_VARIANT_ID));
    }

    private void setVariant(Variant variant) {
        this.dataWatcher.updateObject(DATA_VARIANT_ID, variant.ordinal());
    }

    /** isFlying: off the ground (the server's, as the client hears it). */
    public boolean isFlying() {
        return !clientOnGround();
    }

    private boolean clientOnGround() {
        return this.worldObj.isRemote ? this.dataWatcher.getWatchableObjectByte(DATA_ON_GROUND) != 0 : this.onGround;
    }

    // ------------------------------------------------------------------ spawning and breeding

    /** finalizeSpawn: a variant at random; AgeableMobGroupData(false): never a baby. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        setVariant(Variant.values()[this.rand.nextInt(Variant.values().length)]);
        return super.onSpawnWithEgg(groupData);
    }

    /** checkParrotSpawnRules: on parrots_spawnable_on (air too), bright enough (Animal's); 1.7.10's room to be. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        Block below = this.worldObj.getBlock(x, y - 1, z);
        int meta = this.worldObj.getBlockMetadata(x, y - 1, z);
        boolean onBlock = below == Blocks.air && data().on_air;
        for (String ref : data().spawnable_on) {
            if (Refs.matches(ref, below, meta)) {
                onBlock = true;
                break;
            }
        }
        return onBlock && this.worldObj.getFullBlockLightValue(x, y, z) > 8
            && this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    /** isFood: nothing (canMate false: it is never bred). */
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canMateWith(net.minecraft.entity.passive.EntityAnimal other) {
        return false;
    }

    /** getBreedOffspring: none (a spawn egg used on one makes nothing). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return null;
    }

    // ------------------------------------------------------------------ ticking

    /** ShoulderRidingEntity.tick: the time since it came into the world, for the shoulder. */
    @Override
    public void onUpdate() {
        this.rideCooldownCounter++;
        super.onUpdate();
    }

    /** canSitOnShoulder: 100 ticks after it came into the world. */
    boolean canSitOnShoulder() {
        return this.rideCooldownCounter > 100;
    }

    /** aiStep: the dance's jukebox still near and a jukebox, a mob imitated now and then; the flapping. */
    @Override
    public void onLivingUpdate() {
        if (this.jukebox == null
            || squareDistanceToCenter(this.jukebox) > 3.46D * 3.46D
            || this.worldObj.getBlock(this.jukebox[0], this.jukebox[1], this.jukebox[2]) != Blocks.jukebox) {
            this.partyParrot = false;
            this.jukebox = null;
        }
        if (!this.worldObj.isRemote && this.rand.nextInt(400) == 0) {
            imitateNearbyMobs(this.worldObj, this);
        }
        super.onLivingUpdate();
        calculateFlapping();
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DATA_ON_GROUND, (byte) (this.onGround ? 1 : 0));
        }
    }

    private double squareDistanceToCenter(int[] pos) {
        double dx = pos[0] + 0.5D - this.posX;
        double dy = pos[1] + 0.5D - this.boundingBox.minY;
        double dz = pos[2] + 0.5D - this.posZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** setRecordPlayingNearby (the client's, by the level's jukebox events). */
    public void setRecordPlayingNearby(int x, int y, int z, boolean isPlaying) {
        this.jukebox = new int[] { x, y, z };
        this.partyParrot = isPlaying;
    }

    public boolean isPartyParrot() {
        return this.partyParrot;
    }

    /** A jukebox started or stopped: the parrots within 3 dance or stop. */
    public static void recordPlayingNearby(World world, int x, int y, int z, boolean isPlaying) {
        for (Object o : world.getEntitiesWithinAABB(
            EntityParrot.class,
            AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1)
                .expand(3.0D, 3.0D, 3.0D))) {
            ((EntityParrot) o).setRecordPlayingNearby(x, y, z, isPlaying);
        }
    }

    /** calculateFlapping: the wings' beat; off the ground and falling, slowed to 0.6. */
    private void calculateFlapping() {
        boolean onGround = clientOnGround();
        this.oFlap = this.flap;
        this.oFlapSpeed = this.flapSpeed;
        this.flapSpeed = this.flapSpeed + (!onGround && this.ridingEntity == null ? 4 : -1) * 0.3F;
        this.flapSpeed = MathHelper.clamp_float(this.flapSpeed, 0.0F, 1.0F);
        if (!onGround && this.flapping < 1.0F) {
            this.flapping = 1.0F;
        }
        this.flapping *= 0.9F;
        if (!onGround && this.motionY < 0.0D) {
            this.motionY *= 0.6D;
        }
        this.flap = this.flap + this.flapping * 2.0F;
    }

    // ------------------------------------------------------------------ imitating

    /** Half the time imitates a nearby mob it knows; returns whether it did. */
    @SuppressWarnings("unchecked")
    public static boolean imitateNearbyMobs(World world, Entity entity) {
        Random random = world.rand;
        if (!entity.isEntityAlive() || random.nextInt(2) != 0) {
            return false;
        }
        List<EntityLiving> mobs = new ArrayList<>();
        for (EntityLiving mob : (List<EntityLiving>) world
            .getEntitiesWithinAABB(EntityLiving.class, entity.boundingBox.expand(20.0D, 20.0D, 20.0D))) {
            String id = EntityTags.typeId(mob);
            if (id != null && MOB_SOUND_MAP.containsKey(id)) {
                mobs.add(mob);
            }
        }
        if (mobs.isEmpty()) {
            return false;
        }
        EntityLiving mob = mobs.get(random.nextInt(mobs.size()));
        String sound = getImitatedSound(EntityTags.typeId(mob));
        if (!sound.isEmpty()) {
            world.playSoundEffect(entity.posX, entity.boundingBox.minY, entity.posZ, sound, 0.7F, getPitch(random));
        }
        return true;
    }

    /** getAmbient: but in peaceful, 1 in 1000 one of the kinds' it imitates at random; else its call. */
    public static String getAmbient(World world, Random random) {
        if (world.difficultySetting != EnumDifficulty.PEACEFUL && random.nextInt(1000) == 0) {
            List<String> keys = new ArrayList<>(MOB_SOUND_MAP.keySet());
            return getImitatedSound(keys.get(random.nextInt(keys.size())));
        }
        return FutureOld.MOD_ID + ":entity.parrot.ambient";
    }

    private static String getImitatedSound(String id) {
        String s = MOB_SOUND_MAP.get(id);
        return s == null ? FutureOld.MOD_ID + ":entity.parrot.ambient" : s;
    }

    public static float getPitch(Random random) {
        return (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F;
    }

    // ------------------------------------------------------------------ interaction

    /** Seeds tame it, its owner toggles sitting, a cookie kills it. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (!isTamed() && stack != null && Refs.matchesAny(data().food, stack)) {
            if (!this.worldObj.isRemote) {
                usePlayerItem(player, stack);
                playSound(
                    FutureOld.MOD_ID + ":entity.parrot.eat",
                    1.0F,
                    1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
                if (this.rand.nextInt(10) == 0) {
                    tame(player);
                    this.worldObj.setEntityState(this, (byte) 7);
                } else {
                    this.worldObj.setEntityState(this, (byte) 6);
                }
            }
            return true;
        }
        if (stack == null || !Refs.matchesAny(data().poisonous_food, stack)) {
            if (!isFlying() && isTamed() && isOwnedBy(player)) {
                if (!this.worldObj.isRemote) {
                    setOrderedToSit(!isOrderedToSit());
                }
                return true;
            }
            return super.interact(player);
        }
        if (!this.worldObj.isRemote) {
            usePlayerItem(player, stack);
            addPotionEffect(new PotionEffect(Potion.poison.id, 900));
            if (player.capabilities.isCreativeMode || !isEntityInvulnerable()) {
                attackEntityFrom(DamageSource.causePlayerDamage(player), Float.MAX_VALUE);
            }
        }
        return true;
    }

    /** hurtServer: not invulnerable to it, it stops sitting. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable()) {
            return false;
        }
        if (!this.worldObj.isRemote) {
            setOrderedToSit(false);
        }
        return super.attackEntityFrom(source, amount);
    }

    /** doPush: it pushes others but not players. */
    @Override
    protected void collideWithEntity(Entity entity) {
        if (!(entity instanceof EntityPlayer)) {
            super.collideWithEntity(entity);
        }
    }

    @Override
    protected boolean canFlyToOwner() {
        return true;
    }

    // ------------------------------------------------------------------ the shoulder

    /** ShoulderRidingEntity.setEntityOnShoulder: saved (with its id) into the player, gone from the world. */
    boolean setEntityOnShoulder(EntityPlayerMP player) {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        tag.setString("id", EntityList.getEntityString(this));
        if (ShoulderParrots.setEntityOnShoulder(player, tag)) {
            setDead();
            return true;
        }
        return false;
    }

    /** Lands on its owner's shoulder when touching them. */
    private final class LandOnOwnersShoulderGoal extends Goal {

        private boolean isSittingOnShoulder;

        @Override
        public boolean canUse() {
            if (!(getOwner() instanceof EntityPlayerMP)) {
                return false;
            }
            EntityPlayerMP owner = (EntityPlayerMP) getOwner();
            boolean ownerThatCanBeSatOn = !owner.capabilities.isFlying && !owner.isInWater()
                && !BlockPowderSnow.wasIn(owner);
            return !isOrderedToSit() && ownerThatCanBeSatOn && canSitOnShoulder();
        }

        @Override
        public boolean isInterruptable() {
            return !this.isSittingOnShoulder;
        }

        @Override
        public void start() {
            this.isSittingOnShoulder = false;
        }

        @Override
        public void tick() {
            if (!this.isSittingOnShoulder && !isInSittingPose() && !getLeashed()
                && getOwner() instanceof EntityPlayerMP
                && EntityParrot.this.boundingBox.intersectsWith(getOwner().boundingBox)) {
                this.isSittingOnShoulder = setEntityOnShoulder((EntityPlayerMP) getOwner());
            }
        }
    }

    /** Wander: to land from water, else to leaves or logs nearby, else fly about. */
    private final class ParrotWanderGoal extends Goals.WaterAvoidingRandomFlying {

        ParrotWanderGoal(double speedModifier) {
            super(EntityParrot.this.ai, speedModifier);
        }

        @Override
        protected Vec3 getPosition() {
            Vec3 pos = null;
            if (isInWater()) {
                pos = RandomPos.landPos(EntityParrot.this, 15, 15);
            }
            if (EntityParrot.this.rand.nextFloat() >= this.probability) {
                pos = getTreePos();
            }
            return pos == null ? super.getPosition() : pos;
        }

        /** getTreePos: BlockPos.betweenClosed's order (x fastest, then y, then z). */
        private Vec3 getTreePos() {
            int mx = MathHelper.floor_double(EntityParrot.this.posX);
            int my = MathHelper.floor_double(EntityParrot.this.posY);
            int mz = MathHelper.floor_double(EntityParrot.this.posZ);
            World world = EntityParrot.this.worldObj;
            for (int z = MathHelper.floor_double(EntityParrot.this.posZ - 3.0D); z
                <= MathHelper.floor_double(EntityParrot.this.posZ + 3.0D); z++) {
                for (int y = MathHelper.floor_double(EntityParrot.this.posY - 6.0D); y
                    <= MathHelper.floor_double(EntityParrot.this.posY + 6.0D); y++) {
                    for (int x = MathHelper.floor_double(EntityParrot.this.posX - 3.0D); x
                        <= MathHelper.floor_double(EntityParrot.this.posX + 3.0D); x++) {
                        if (x == mx && y == my && z == mz) {
                            continue;
                        }
                        Block below = world.getBlock(x, y - 1, z);
                        boolean canSitOn = below.isLeaves(world, x, y - 1, z)
                            || isLog(below, world.getBlockMetadata(x, y - 1, z));
                        if (canSitOn && world.isAirBlock(x, y, z) && world.isAirBlock(x, y + 1, z)) {
                            return Vec3.createVectorHelper(x + 0.5D, y, z + 0.5D);
                        }
                    }
                }
            }
            return null;
        }
    }

    private static boolean isLog(Block block, int meta) {
        for (String ref : data().logs) {
            if (Refs.matches(ref, block, meta)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ movement

    /** Server-side movement: swims in water, flies in air with gravity unless the move control flies it. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        double x0 = this.posX;
        double y0 = this.posY;
        double z0 = this.posZ;
        if (this.worldObj.isRemote) {
            updateLimbs(x0 - this.prevPosX, y0 - this.prevPosY, z0 - this.prevPosZ);
            return;
        }
        if (handleLavaMovement()) {
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
        if (isInWater()) {
            travelInWater(strafe, forward);
        } else {
            travelInAir(strafe, forward);
        }
        movementEmission(this.posX - x0, this.posY - y0, this.posZ - z0);
    }

    private void travelInAir(float strafe, float forward) {
        float blockFriction = this.onGround ? this.worldObj.getBlock(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.boundingBox.minY - 0.5000001D),
            MathHelper.floor_double(this.posZ)).slipperiness : 1.0F;
        float speed;
        if (this.onGround) {
            speed = blockFriction > 0.6F ? getAIMoveSpeed() * (0.21600002F / (blockFriction * blockFriction * blockFriction))
                : getAIMoveSpeed();
        } else {
            speed = 0.02F;
        }
        moveRelative(speed, strafe, this.ai.yya, forward);
        if (isOnLadder()) {
            // handleOnClimbable
            this.motionX = MathHelper.clamp_double(this.motionX, -0.15D, 0.15D);
            this.motionZ = MathHelper.clamp_double(this.motionZ, -0.15D, 0.15D);
            this.fallDistance = 0.0F;
            if (this.motionY < -0.15D) {
                this.motionY = -0.15D;
            }
        }
        moveEntity(this.motionX, this.motionY, this.motionZ);
        if ((this.isCollidedHorizontally || this.isJumping) && isOnLadder()) {
            this.motionY = 0.2D;
        }
        this.motionY -= Levitation.gravity(this, this.ai.noGravity ? 0.0D : 0.08D);
        float friction = blockFriction * 0.91F;
        this.motionX *= friction;
        this.motionY *= 0.91F;
        this.motionZ *= friction;
    }

    private void travelInWater(float strafe, float forward) {
        double oldY = this.posY;
        boolean isFalling = this.motionY <= 0.0D;
        moveRelative(0.02F, strafe, this.ai.yya, forward);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        if (this.isCollidedHorizontally && isOnLadder()) {
            this.motionY = 0.2D;
        }
        this.motionX *= 0.8F;
        this.motionY *= 0.8F;
        this.motionZ *= 0.8F;
        // getFluidFallingAdjustedMovement (gravity 0.08, none while the move control flies it)
        if (!this.ai.noGravity) {
            double baseGravity = 0.08D;
            this.motionY = isFalling && Math.abs(this.motionY - 0.005D) >= 0.003D
                && Math.abs(this.motionY - baseGravity / 16.0D) < 0.003D ? -0.003D : this.motionY - baseGravity / 16.0D;
        }
        if (this.isCollidedHorizontally
            && isOffsetPositionInLiquid(this.motionX, this.motionY + 0.6D - this.posY + oldY, this.motionZ)) {
            this.motionY = 0.3D;
        }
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

    /** Plays the wing flap sound while moving over air. */
    private void movementEmission(double dx, double dy, double dz) {
        if (this.ridingEntity != null) {
            return;
        }
        this.flyDist += (float) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.6D);
        Block on = this.worldObj.getBlock(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.boundingBox.minY - 0.2D),
            MathHelper.floor_double(this.posZ));
        if (on.isAir(
            this.worldObj,
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.boundingBox.minY - 0.2D),
            MathHelper.floor_double(this.posZ)) && this.flyDist > this.nextFlap) {
            playSound(FutureOld.MOD_ID + ":entity.parrot.fly", 0.15F, 1.0F);
            this.nextFlap = this.flyDist + this.flapSpeed / 2.0F;
        }
    }

    /** calculateEntityAnimation(true): stopped while riding. */
    private void updateLimbs(double dx, double dy, double dz) {
        this.prevLimbSwingAmount = this.limbSwingAmount;
        if (this.ridingEntity != null || !isEntityAlive()) {
            this.limbSwingAmount = 0.0F;
            this.prevLimbSwingAmount = 0.0F;
            return;
        }
        float target = Math.min(MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz) * 4.0F, 1.0F);
        this.limbSwingAmount += (target - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** checkFallDamage: none. */
    @Override
    protected void updateFallState(double dy, boolean onGround) {}

    @Override
    protected void fall(float distance) {}

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return getAmbient(this.worldObj, this.worldObj.rand);
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.parrot.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.parrot.death";
    }

    /** getVoicePitch: its own pitch (the same for young and old). */
    @Override
    protected float getSoundPitch() {
        return getPitch(this.rand);
    }

    /** playStepSound: its step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(FutureOld.MOD_ID + ":entity.parrot.step", 0.15F, 1.0F);
    }

    // ------------------------------------------------------------------ drops

    /** loot_table/entities/parrot: 1 or 2 feathers, plus 0 to Looting. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = 1 + this.rand.nextInt(2) + Math.round(looting * this.rand.nextFloat());
        entityDropItem(new ItemStack(Items.feather, n), 0.0F);
    }

    @Override
    protected void dropRareDrop(int superRare) {}

    @Override
    protected Item getDropItem() {
        return null;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Variant", getVariant().ordinal());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setVariant(Variant.byId(tag.getInteger("Variant")));
    }
}
