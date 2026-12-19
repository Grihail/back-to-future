package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ItemGoatHorn;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/**
 * 26.3's Goat, run by its brain (GoatAi): 0.9 by 1.3 (a baby 0.45 by 0.65, eyes at 0.59375; 0.7 of either mid long
 * jump), health 10, speed 0.2, a ram of 2 (a baby's 1). It strolls, follows a player with wheat (goat_food) and is
 * bred and grown with it, a baby follows an adult 5 to 16 away; hurt, it panics. Every 30 to 60 s it long jumps (up and
 * down 5, sideways 5) to a place it can't walk to; every 30 s to 5 min (a screaming goat's 5 to 15 s) it picks the
 * nearest one it sees that it may ram (anyone but a goat, an armor stand only with mobGriefing), walks to a place 4 to
 * 7 off in a line with it, lowers its head for a second and runs at it at three times its speed: what it hits is hurt
 * (angering no one) and thrown 2.5 (a baby 1) times its run's power; missing, a block that snaps horns ahead
 * (snaps_goat_horn: stone, natural logs, packed ice, iron, coal, copper, emerald ore) breaks off one of an adult's
 * horns, which drops as a goat horn ({@link ItemGoatHorn}: one of four instruments by its UUID, a screaming goat's
 * other four). A bucket milks an adult. Falls hurt it 10 less; it walks around powder snow. 2% are screaming goats
 * (sounds of their own; a baby is one if the parent it takes after is, else 2%), and 10% of adults spawn with one horn.
 * <p>
 * 1.7.10's ways: no world border to keep the ram within; the ram is 1.7.10's mob damage with the anger put back
 * ({@link NoAnger}); the sensor of items (NEAREST_ITEMS) is left out, as a goat never wants one (Mob.wantsToPickUp), so it
 * never sets anything; the eating sound plays twice as in 26.3 (Animal.mobInteract's and Goat.mobInteract's). Natural
 * spawns are not made.
 */
public class EntityGoat extends EntityModAnimal
    implements BrainMob, Behaviors.LongJumper, Behaviors.Rammer, FallDamage {

    private static final float ADULT_WIDTH = 0.9F, ADULT_HEIGHT = 1.3F;
    private static final float BABY_WIDTH = 0.45F, BABY_HEIGHT = 0.65F, BABY_EYE_HEIGHT = 0.59375F;
    public static final float LONG_JUMPING_DIMENSION_SCALE_FACTOR = 0.7F;
    private static final int ADULT_ATTACK_DAMAGE = 2;
    private static final int BABY_ATTACK_DAMAGE = 1;
    public static final int GOAT_FALL_DAMAGE_REDUCTION = 10;
    public static final double GOAT_SCREAMING_CHANCE = 0.02D;
    public static final double UNIHORN_CHANCE = 0.1F;
    private static final float MAX_RAMMING_X_HEAD_ROT = 30.0F, BABY_MAX_RAMMING_X_HEAD_ROT = 52.5F;
    /** AgeableMobGroupData(true)'s chance of a baby after a group's first. */
    private static final float GROUP_BABY_SPAWN_CHANCE = 0.05F;

    // GoatAi
    private static final int RAM_PREPARE_TIME = 20;
    private static final int RAM_MAX_DISTANCE = 7;
    private static final int RAM_MIN_DISTANCE = 4;
    private static final int[] TIME_BETWEEN_LONG_JUMPS = { 600, 1200 };
    private static final int MAX_LONG_JUMP_HEIGHT = 5;
    private static final int MAX_LONG_JUMP_WIDTH = 5;
    private static final float MAX_JUMP_VELOCITY_MULTIPLIER = 3.5714288F;
    private static final int[] TIME_BETWEEN_RAMS = { 600, 6000 };
    private static final int[] TIME_BETWEEN_RAMS_SCREAMER = { 100, 300 };
    private static final float SPEED_MULTIPLIER_WHEN_RAMMING = 3.0F;
    private static final float ADULT_RAM_KNOCKBACK_FORCE = 2.5F;
    private static final float BABY_RAM_KNOCKBACK_FORCE = 1.0F;

    private static final int DATA_IS_SCREAMING_GOAT = 16;
    private static final int DATA_HAS_LEFT_HORN = 17;
    private static final int DATA_HAS_RIGHT_HORN = 18;
    /** Pose.LONG_JUMPING (1), else standing (0). */
    private static final int DATA_LONG_JUMPING = 19;

    private final Brain<EntityGoat> brain;
    private boolean discardFriction;
    private boolean isLoweringHead;
    private int lowerHeadTick;

    public EntityGoat(World world) {
        super(world);
        setSize(ADULT_WIDTH, ADULT_HEIGHT);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.navigation.setCanFloat(true);
        // Animal's
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.ai.setPathfindingMalus(PathType.POWDER_SNOW, -1.0F);
        this.ai.setPathfindingMalus(PathType.ON_TOP_OF_POWDER_SNOW, -1.0F);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityGoat>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Players<>(),
                new Sensor.Adult<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(EntityGoat::isFood, 10.0D)));
        addActivities();
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityGoat.class, "goat", 52, mod, 160, 3, true);
    }

    // ------------------------------------------------------------------ the goat's data

    public static final class Data {

        /** goat_food (items), goats_spawnable_on and snaps_goat_horn (blocks): references. */
        public List<String> food = Collections.emptyList();
        public List<String> spawnable_on = Collections.emptyList();
        public List<String> snaps_horn = Collections.emptyList();
        /** The goat horn's instruments by their item damage (the goat_horns tag's order), and the tags'. */
        public List<ItemGoatHorn.Instrument> instruments = Collections.emptyList();
        public List<Integer> regular_horns = Collections.emptyList();
        public List<Integer> screaming_horns = Collections.emptyList();
    }

    private static Data data;
    /** snaps_goat_horn by block: its references (the variants of a block of the mod). */
    private static Map<Block, List<String>> snapsHorn;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityGoat.class.getResourceAsStream("/assets/futureold/goats.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("goats.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** goat_food: wheat. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    /** snaps_goat_horn, its blocks found once. */
    @Override
    public boolean snapsHorn(World world, int x, int y, int z) {
        if (snapsHorn == null) {
            Map<Block, List<String>> m = new HashMap<>();
            for (String ref : data().snaps_horn) {
                Block b = Refs.block(ref);
                if (b != null) {
                    m.computeIfAbsent(b, k -> new java.util.ArrayList<>())
                        .add(ref);
                }
            }
            snapsHorn = m;
        }
        List<String> refs = snapsHorn.get(world.getBlock(x, y, z));
        return refs != null && ModBlocks.isAnyBlock(refs, world, x, y, z);
    }

    // ------------------------------------------------------------------ attributes, size, age

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_IS_SCREAMING_GOAT, (byte) 0);
        this.dataWatcher.addObject(DATA_HAS_LEFT_HORN, (byte) 1);
        this.dataWatcher.addObject(DATA_HAS_RIGHT_HORN, (byte) 1);
        this.dataWatcher.addObject(DATA_LONG_JUMPING, (byte) 0);
    }

    /** createAttributes: Animal's (follow range 16, tempt range 10), health 10, speed 0.2, attack damage 2. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.2F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(ADULT_ATTACK_DAMAGE);
    }

    /** ageBoundaryReached: a baby rams for 1, an adult for 2. */
    private void ageBoundaryReached() {
        getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .setBaseValue(isChild() ? BABY_ATTACK_DAMAGE : ADULT_ATTACK_DAMAGE);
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

    /** getDefaultDimensions: BABY_DIMENSIONS (not half of it), 0.7 of either while long jumping. */
    @Override
    public void setScaleForAge(boolean child) {
        float scale = isLongJumping() ? LONG_JUMPING_DIMENSION_SCALE_FACTOR : 1.0F;
        EntityHoglin.resize(
            this,
            (child ? BABY_WIDTH : ADULT_WIDTH) * scale,
            (child ? BABY_HEIGHT : ADULT_HEIGHT) * scale);
    }

    /** Eyes at 0.85 of its height (a baby's at 0.59375), 0.7 of it while long jumping. */
    @Override
    public float getEyeHeight() {
        float eyes = isChild() ? BABY_EYE_HEIGHT : ADULT_HEIGHT * 0.85F;
        return isLongJumping() ? eyes * LONG_JUMPING_DIMENSION_SCALE_FACTOR : eyes;
    }

    /** passengerAttachments: 1.1125 up (a baby's BABY_DIMENSIONS': 0.53125). */
    @Override
    public double getMountedYOffset() {
        return isChild() ? 0.53125D : 1.1125D;
    }

    // ------------------------------------------------------------------ the brain (GoatAi)

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    /** RAM_TARGET_CONDITIONS' selector: not a goat; an armor stand only with mobGriefing. */
    private static Predicate<EntityLivingBase> ramTargetSelector() {
        return target -> !(target instanceof EntityGoat) && (target.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing") || !(target instanceof EntityArmorStand));
    }

    /** GoatAi.getActivities. */
    private void addActivities() {
        Brain<EntityGoat> b = this.brain;
        Predicate<EntityLivingBase> ramTargeting = ramTargetSelector();
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityGoat>(0.8F),
            new Behaviors.AnimalPanic<EntityGoat>(2.0F),
            new Behaviors.LookAtTargetSink<EntityGoat>(45, 90),
            new Behaviors.MoveToTargetSink<EntityGoat>(),
            new Behaviors.CountDownCooldownTicks<EntityGoat>(Memory.TEMPTATION_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityGoat>(Memory.LONG_JUMP_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityGoat>(Memory.RAM_COOLDOWN_TICKS));
        b.addActivity(
            Activity.IDLE,
            Behaviors.mem(
                Memory.RAM_COOLDOWN_TICKS,
                Memory.Status.VALUE_PRESENT,
                Memory.LONG_JUMP_COOLDOWN_TICKS,
                Memory.Status.VALUE_PRESENT),
            Brain.none(),
            0,
            Behaviors.<EntityGoat>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            0,
            new Behaviors.AnimalMakeLove<EntityGoat>(EntityGoat.class),
            1,
            new Behaviors.FollowTemptation<EntityGoat>(1.25F),
            2,
            Behaviors.<EntityGoat>babyFollowAdult(5, 16, 1.25F),
            3,
            GateBehavior.<EntityGoat>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityGoat>stroll(1.0F, true),
                2,
                Behaviors.<EntityGoat>setWalkTargetFromLookTarget(1.0F, 3),
                2,
                new Behaviors.DoNothing<EntityGoat>(30, 60),
                1));
        b.addActivity(
            Activity.LONG_JUMP,
            Behaviors.mem(
                Memory.TEMPTING_PLAYER,
                Memory.Status.VALUE_ABSENT,
                Memory.BREED_TARGET,
                Memory.Status.VALUE_ABSENT,
                Memory.WALK_TARGET,
                Memory.Status.VALUE_ABSENT,
                Memory.LONG_JUMP_COOLDOWN_TICKS,
                Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            new Behaviors.LongJumpMidJump<EntityGoat>(
                TIME_BETWEEN_LONG_JUMPS[0],
                TIME_BETWEEN_LONG_JUMPS[1],
                sound("step")),
            1,
            new Behaviors.LongJumpToPreferredBlock<EntityGoat>(
                TIME_BETWEEN_LONG_JUMPS[0],
                TIME_BETWEEN_LONG_JUMPS[1],
                MAX_LONG_JUMP_HEIGHT,
                MAX_LONG_JUMP_WIDTH,
                MAX_JUMP_VELOCITY_MULTIPLIER,
                goat -> goat.goatSound("long_jump")));
        b.addActivity(
            Activity.RAM,
            Behaviors.mem(
                Memory.TEMPTING_PLAYER,
                Memory.Status.VALUE_ABSENT,
                Memory.BREED_TARGET,
                Memory.Status.VALUE_ABSENT,
                Memory.RAM_COOLDOWN_TICKS,
                Memory.Status.VALUE_ABSENT),
            Brain.none(),
            0,
            new Behaviors.RamTarget<EntityGoat>(
                goat -> goat.isScreamingGoat() ? TIME_BETWEEN_RAMS_SCREAMER : TIME_BETWEEN_RAMS,
                ramTargeting,
                SPEED_MULTIPLIER_WHEN_RAMMING,
                goat -> goat.isChild() ? BABY_RAM_KNOCKBACK_FORCE : ADULT_RAM_KNOCKBACK_FORCE,
                goat -> goat.goatSound("ram_impact"),
                goat -> sound("horn_break")),
            1,
            new Behaviors.PrepareRamNearestTarget<EntityGoat>(
                goat -> goat.isScreamingGoat() ? TIME_BETWEEN_RAMS_SCREAMER[0] : TIME_BETWEEN_RAMS[0],
                RAM_MIN_DISTANCE,
                RAM_MAX_DISTANCE,
                1.25F,
                ramTargeting,
                RAM_PREPARE_TIME,
                goat -> goat.goatSound("prepare_ram")));
    }

    /** GoatAi.initMemories: waits before its first long jump (30 to 60 s) and ram (30 s to 5 min). */
    private void initMemories() {
        this.brain.setMemory(
            Memory.LONG_JUMP_COOLDOWN_TICKS,
            Behaviors.sample(this.worldObj.rand, TIME_BETWEEN_LONG_JUMPS[0], TIME_BETWEEN_LONG_JUMPS[1]));
        this.brain.setMemory(
            Memory.RAM_COOLDOWN_TICKS,
            Behaviors.sample(this.worldObj.rand, TIME_BETWEEN_RAMS[0], TIME_BETWEEN_RAMS[1]));
    }

    /** customServerAiStep: the brain, then the activity (GoatAi.updateActivity). */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.RAM, Activity.LONG_JUMP, Activity.IDLE));
    }

    @Override
    public int getMaxHeadYRot() {
        return 15;
    }

    /** setYHeadRot: kept within 15 degrees of its body. */
    @Override
    public void setRotationYawHead(float yaw) {
        int max = getMaxHeadYRot();
        float deltaFromBody = MathHelper.wrapAngleTo180_float(yaw - this.renderYawOffset);
        // EntityLivingBase.setRotationYawHead is client-only: its body
        this.rotationYawHead = this.renderYawOffset + MathHelper.clamp_float(deltaFromBody, -max, max);
    }

    // ------------------------------------------------------------------ long jumps and the ram's head

    public boolean isLongJumping() {
        return this.dataWatcher.getWatchableObjectByte(DATA_LONG_JUMPING) != 0;
    }

    @Override
    public void setDiscardFriction(boolean discardFriction) {
        this.discardFriction = discardFriction;
    }

    /** setPose(LONG_JUMPING or STANDING): its size with it. */
    @Override
    public void setLongJumping(boolean longJumping) {
        this.dataWatcher.updateObject(DATA_LONG_JUMPING, (byte) (longJumping ? 1 : 0));
        setScaleForAge(isChild());
    }

    @Override
    public float longJumpScale() {
        return LONG_JUMPING_DIMENSION_SCALE_FACTOR;
    }

    @Override
    public float getJumpBoostPower() {
        return isPotionActive(Potion.jump) ? 0.1F * (getActivePotionEffect(Potion.jump).getAmplifier() + 1.0F) : 0.0F;
    }

    /** handleEntityEvent: 58 lowers its head to ram, 59 raises it. */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 58) {
            this.isLoweringHead = true;
        } else if (id == 59) {
            this.isLoweringHead = false;
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** aiStep: the head goes down a twentieth a tick, up twice as fast. */
    @Override
    public void onLivingUpdate() {
        if (this.isLoweringHead) {
            this.lowerHeadTick++;
        } else {
            this.lowerHeadTick -= 2;
        }
        this.lowerHeadTick = MathHelper.clamp_int(this.lowerHeadTick, 0, 20);
        super.onLivingUpdate();
    }

    /** getRammingXHeadRot: how far its head is down, in radians (an adult's 30 degrees at most, a baby's 52.5). */
    public float getRammingXHeadRot() {
        float maxRammingXHeadRot = isChild() ? BABY_MAX_RAMMING_X_HEAD_ROT : MAX_RAMMING_X_HEAD_ROT;
        return this.lowerHeadTick / 20.0F * maxRammingXHeadRot * (float) (Math.PI / 180.0D);
    }

    // ------------------------------------------------------------------ horns

    public boolean hasLeftHorn() {
        return this.dataWatcher.getWatchableObjectByte(DATA_HAS_LEFT_HORN) != 0;
    }

    public boolean hasRightHorn() {
        return this.dataWatcher.getWatchableObjectByte(DATA_HAS_RIGHT_HORN) != 0;
    }

    private void setHorn(int data, boolean has) {
        this.dataWatcher.updateObject(data, (byte) (has ? 1 : 0));
    }

    /**
     * createHorn: a goat horn of one of its tag's instruments (a screaming goat's own), picked by a random of its
     * UUID's hash (RandomSource.createThreadLocalInstance is java.util.Random's), so both its horns are the same.
     */
    public ItemStack createHorn() {
        Random random = new Random(getUniqueID().hashCode());
        List<Integer> horns = isScreamingGoat() ? data().screaming_horns : data().regular_horns;
        return ItemGoatHorn.create(horns.isEmpty() ? 0 : horns.get(random.nextInt(horns.size())));
    }

    /** dropHorn: an adult with a horn loses one (either, if both) as an item flung up from its feet. */
    @Override
    public boolean dropHorn() {
        if (isChild()) {
            return false;
        }
        boolean hasLeft = hasLeftHorn();
        boolean hasRight = hasRightHorn();
        if (!hasLeft && !hasRight) {
            return false;
        }
        int hornToDrop;
        if (!hasLeft) {
            hornToDrop = DATA_HAS_RIGHT_HORN;
        } else if (!hasRight) {
            hornToDrop = DATA_HAS_LEFT_HORN;
        } else {
            hornToDrop = this.rand.nextBoolean() ? DATA_HAS_LEFT_HORN : DATA_HAS_RIGHT_HORN;
        }
        setHorn(hornToDrop, false);
        ItemStack item = createHorn();
        if (item == null) {
            return true;
        }
        // Mth.randomBetween
        double deltaX = -0.2F + this.rand.nextFloat() * 0.4F;
        double deltaY = 0.3F + this.rand.nextFloat() * 0.4F;
        double deltaZ = -0.2F + this.rand.nextFloat() * 0.4F;
        EntityItem itemEntity = new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, item);
        itemEntity.motionX = deltaX;
        itemEntity.motionY = deltaY;
        itemEntity.motionZ = deltaZ;
        this.worldObj.spawnEntityInWorld(itemEntity);
        return true;
    }

    public boolean isScreamingGoat() {
        return this.dataWatcher.getWatchableObjectByte(DATA_IS_SCREAMING_GOAT) != 0;
    }

    public void setScreamingGoat(boolean screaming) {
        this.dataWatcher.updateObject(DATA_IS_SCREAMING_GOAT, (byte) (screaming ? 1 : 0));
    }

    // ------------------------------------------------------------------ interaction and breeding

    /**
     * mobInteract: a bucket milks an adult (its milking sound, the milk bucket given); then Animal's, food eaten
     * playing its sound once more.
     */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (held != null && held.getItem() == Items.bucket && !isChild()) {
            String milking = goatSound("milk");
            if (this.worldObj.isRemote) {
                player.playSound(milking, 1.0F, 1.0F);
            } else {
                this.worldObj.playSoundToNearExcept(player, milking, 1.0F, 1.0F);
            }
            ItemStack milk = new ItemStack(Items.milk_bucket);
            // ItemUtils.createFilledResult
            if (player.capabilities.isCreativeMode) {
                if (!player.inventory.hasItemStack(milk)) {
                    player.inventory.addItemStackToInventory(milk);
                }
            } else if (--held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, milk);
            } else if (!player.inventory.addItemStackToInventory(milk)) {
                player.dropPlayerItemWithRandomChoice(milk, false);
            }
            return true;
        }
        boolean food = held != null && isFood(held);
        boolean took = super.interact(player);
        if (took && food) {
            playEatingSound();
        }
        return took;
    }

    /** playEatingSound: its eat sound at 0.8 to 1.2 (the server's; 26.3's client plays none to the others). */
    @Override
    protected void playEatingSound() {
        if (!this.worldObj.isRemote) {
            this.worldObj.playSoundAtEntity(this, goatSound("eat"), 1.0F, 0.8F + this.rand.nextFloat() * 0.4F);
        }
    }

    /** getBreedOffspring: a baby goat, screaming if the parent it takes after is (else 2%). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityGoat newGoat = new EntityGoat(this.worldObj);
        newGoat.initMemories();
        EntityAgeable selectedParent = this.worldObj.rand.nextBoolean() ? this : partner;
        boolean babyIsScreaming = selectedParent instanceof EntityGoat
            && ((EntityGoat) selectedParent).isScreamingGoat()
            || this.worldObj.rand.nextDouble() < GOAT_SCREAMING_CHANCE;
        newGoat.setScreamingGoat(babyIsScreaming);
        return newGoat;
    }

    // ------------------------------------------------------------------ spawning

    /**
     * finalizeSpawn: its first waits, 2% screaming, its damage by its age, 10% of adults lose a horn; then AgeableMob's
     * (after a group's first, one time in 20 a baby).
     */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        Random random = this.worldObj.rand;
        initMemories();
        setScreamingGoat(random.nextDouble() < GOAT_SCREAMING_CHANCE);
        ageBoundaryReached();
        if (!isChild() && random.nextFloat() < UNIHORN_CHANCE) {
            setHorn(random.nextBoolean() ? DATA_HAS_LEFT_HORN : DATA_HAS_RIGHT_HORN, false);
        }
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= GROUP_BABY_SPAWN_CHANCE) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /**
     * checkGoatSpawnRules (on goats_spawnable_on, its light over 8), with Mob's: nothing in its place, not in a
     * liquid.
     */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        return ModBlocks.isAnyBlock(data().spawnable_on, this.worldObj, x, y - 1, z)
            && this.worldObj.getFullBlockLightValue(x, y, z) > 8
            && this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    // ------------------------------------------------------------------ moving and falling

    /**
     * travel: only the server moves it (the client follows its positions); in the air mid long jump without friction
     * (travelInAir's discarded friction), else 1.7.10's; then updateWalkAnimation.
     */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateWalkAnimation();
            return;
        }
        if (!this.discardFriction || isInWater() || handleLavaMovement()) {
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
        // getFrictionInfluencedSpeed: on the ground by the block's friction, else the flying speed
        float speed = 0.02F;
        if (this.onGround) {
            float friction = this.worldObj.getBlock(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.boundingBox.minY - 0.5000001D),
                MathHelper.floor_double(this.posZ)).slipperiness;
            speed = getAIMoveSpeed() * (0.21600002F / (friction * friction * friction));
        }
        moveFlying(strafe, forward, speed);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        // shouldDiscardFriction: gravity only, the motion kept
        this.motionY -= Levitation.gravity(this, 0.08D);
        updateWalkAnimation();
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

    /** calculateFallDamage: 10 less. */
    @Override
    protected void fall(float distance) {
        super.fall(distance - GOAT_FALL_DAMAGE_REDUCTION);
    }

    @Override
    public int fallDamageReduction() {
        return GOAT_FALL_DAMAGE_REDUCTION;
    }

    // ------------------------------------------------------------------ sounds

    static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.goat." + event;
    }

    /** A screaming goat's own sound of the event, else a goat's. */
    String goatSound(String event) {
        return isScreamingGoat() ? FutureOld.MOD_ID + ":entity.goat.screaming." + event : sound(event);
    }

    @Override
    protected String getLivingSound() {
        return goatSound("ambient");
    }

    @Override
    protected String getHurtSound() {
        return goatSound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return goatSound("death");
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
        tag.setBoolean("IsScreamingGoat", isScreamingGoat());
        tag.setBoolean("HasLeftHorn", hasLeftHorn());
        tag.setBoolean("HasRightHorn", hasRightHorn());
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setScreamingGoat(tag.getBoolean("IsScreamingGoat"));
        setHorn(DATA_HAS_LEFT_HORN, !tag.hasKey("HasLeftHorn") || tag.getBoolean("HasLeftHorn"));
        setHorn(DATA_HAS_RIGHT_HORN, !tag.hasKey("HasRightHorn") || tag.getBoolean("HasRightHorn"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
