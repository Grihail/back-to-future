package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.stats.StatList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.futureold.FutureOld;
import com.futureold.block.BlockPowderSnow;
import com.futureold.block.BlockSweetBerryBush;
import com.futureold.block.CaveBlocks;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.compat.BreakData;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MonsterGoals;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.item.ModItems;
import com.google.gson.Gson;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Fox: hunts small animals, sleeps by day, carries items in its mouth, trusts its breeders. */
public class EntityFox extends EntityModAnimal implements FallDamage {

    public static final String[] VARIANTS = { "red", "snow" };
    public static final int RED = 0;
    public static final int SNOW = 1;

    private static final int DATA_TYPE_ID = 16;
    private static final int DATA_FLAGS_ID = 17;
    private static final int FLAG_SITTING = 1;
    public static final int FLAG_CROUCHING = 4;
    public static final int FLAG_INTERESTED = 8;
    public static final int FLAG_POUNCING = 16;
    private static final int FLAG_SLEEPING = 32;
    private static final int FLAG_FACEPLANTED = 64;
    private static final int FLAG_DEFENDING = 128;
    private static final float WIDTH = 0.6F;
    private static final float HEIGHT = 0.7F;
    private static final float BABY_SCALE = 0.6F;
    private static final int MIN_TICKS_BEFORE_EAT = 600;
    private static final float MAX_CROUCH_AMOUNT = 5.0F;
    /** SAFE_FALL_DISTANCE 5 against 3. */
    private static final int FALL_DAMAGE_REDUCTION = 2;

    /** ALLOWED_ITEMS: no pickup delay, alive. */
    private static final Predicate<EntityItem> ALLOWED_ITEMS = e -> e.delayBeforeCanPickup <= 0 && e.isEntityAlive();
    /** STALKABLE_PREY: chickens and rabbits. */
    private static final Predicate<Entity> STALKABLE_PREY = e -> e instanceof EntityChicken || e instanceof EntityRabbit;

    private Goal landTargetGoal;
    private Goal turtleEggTargetGoal;
    private Goal fishTargetGoal;
    private boolean targetGoalsSet;
    private float interestedAngle;
    private float interestedAngleO;
    private float crouchAmount;
    private float crouchAmountO;
    private int ticksSinceEaten;
    private EntityReference trusted0;
    private EntityReference trusted1;

    public EntityFox(World world) {
        super(world);
        setSize(WIDTH, HEIGHT);
        this.ai.lookControl = new FoxLookControl();
        this.ai.moveControl = new FoxMoveControl();
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.setPathfindingMalus(PathType.DAMAGING_IN_NEIGHBOR, 0.0F);
        this.ai.setPathfindingMalus(PathType.DAMAGING, 0.0F);
        setCanPickUpLoot(true);
        this.ai.navigation.setRequiredPathLength(32.0F);
        registerGoals();
    }

    public static void register(Object mod) {
        // clientTrackingRange 8
        EntityRegistry.registerModEntity(EntityFox.class, "fox", 68, mod, 128, 3, true);
    }

    private void registerGoals() {
        this.landTargetGoal = new Goals.NearestAttackableTarget(
            this.ai,
            EntityAnimal.class,
            10,
            false,
            e -> e instanceof EntityChicken || e instanceof EntityRabbit);
        this.turtleEggTargetGoal = new Goals.NearestAttackableTarget(
            this.ai,
            EntityTurtle.class,
            10,
            false,
            EntityTurtle.BABY_ON_LAND);
        this.fishTargetGoal = new Goals.NearestAttackableTarget(
            this.ai,
            EntityModFish.class,
            20,
            false,
            e -> e instanceof EntityModSchoolingFish);
        this.ai.goalSelector.addGoal(0, new FoxFloatGoal());
        this.ai.goalSelector.addGoal(0, new Goals.ClimbOnTopOfPowderSnow(this.ai));
        this.ai.goalSelector.addGoal(1, new FaceplantGoal());
        this.ai.goalSelector.addGoal(2, new FoxPanicGoal(2.2D));
        this.ai.goalSelector.addGoal(3, new FoxBreedGoal(1.0D));
        this.ai.goalSelector.addGoal(
            4,
            new Goals.AvoidEntity(
                this.ai,
                EntityPlayer.class,
                16.0F,
                1.6D,
                1.4D,
                e -> !e.isSneaking() && !((EntityPlayer) e).capabilities.isCreativeMode
                    && !trusts(e)
                    && !isDefending()));
        this.ai.goalSelector.addGoal(
            4,
            new Goals.AvoidEntity(
                this.ai,
                EntityWolf.class,
                8.0F,
                1.6D,
                1.4D,
                e -> !((EntityWolf) e).isTamed() && !isDefending()));
        this.ai.goalSelector.addGoal(
            4,
            new Goals.AvoidEntity(this.ai, EntityPolarBear.class, 8.0F, 1.6D, 1.4D, e -> !isDefending()));
        this.ai.goalSelector.addGoal(5, new StalkPreyGoal());
        this.ai.goalSelector.addGoal(6, new FoxPounceGoal());
        this.ai.goalSelector.addGoal(6, new SeekShelterGoal(1.25D));
        this.ai.goalSelector.addGoal(7, new FoxMeleeAttackGoal(1.2F, true));
        this.ai.goalSelector.addGoal(7, new SleepGoal());
        this.ai.goalSelector.addGoal(8, new FoxFollowParentGoal(1.25D));
        this.ai.goalSelector.addGoal(9, new FoxStrollThroughVillageGoal(200));
        this.ai.goalSelector.addGoal(10, new FoxEatBerriesGoal(1.2F, 12, 1));
        this.ai.goalSelector.addGoal(10, new Goals.LeapAtTarget(this.ai, 0.4F));
        this.ai.goalSelector.addGoal(11, new Goals.WaterAvoidingRandomStroll(this.ai, 1.0D, 0.001F));
        this.ai.goalSelector.addGoal(11, new FoxSearchForItemsGoal());
        this.ai.goalSelector.addGoal(12, new FoxLookAtPlayerGoal(24.0F));
        this.ai.goalSelector.addGoal(13, new PerchAndSearchGoal());
        this.ai.targetSelector.addGoal(
            3,
            new DefendTrustedTargetGoal(e -> trustedTargetSelector(e) && !trusts(e)));
    }

    /** TRUSTED_TARGET_SELECTOR: what has hurt something lately. */
    private static boolean trustedTargetSelector(EntityLivingBase e) {
        return e.getLastAttacker() != null && e.getLastAttackerTime() < e.ticksExisted + 600;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_TYPE_ID, RED);
        this.dataWatcher.addObject(DATA_FLAGS_ID, (byte) 0);
    }

    /** createAttributes: Animal's, speed 0.3, health 10, attack damage 2, follow range 32 (safe fall 5: fall). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3F);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(32.0D);
    }

    /** 0.6 by 0.7; a baby BABY_DIMENSIONS (0.6 of that: 0.36 by 0.42). */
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

    /** eyeHeight 0.4; a baby's 0.34375. */
    @Override
    public float getEyeHeight() {
        return isChild() ? 0.34375F : 0.4F;
    }

    /** Animal.getWalkTargetValue: grass is worth 10, else the light less a half. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return this.worldObj.getBlock(x, y - 1, z) == Blocks.grass ? 10.0F
            : this.worldObj.getLightBrightness(x, y, z) - 0.5F;
    }

    /** SAFE_FALL_DISTANCE 5: a fall hurts 2 less than 1.7.10's (from 3). */
    @Override
    protected void fall(float distance) {
        super.fall(distance - FALL_DAMAGE_REDUCTION);
    }

    @Override
    public int fallDamageReduction() {
        return FALL_DAMAGE_REDUCTION;
    }

    /** In water by 26.3's test too, which also sees water too shallow for a baby. */
    @Override
    public boolean handleWaterMovement() {
        if (super.handleWaterMovement()) {
            return true;
        }
        if (!Goals.touchesWater(this)) {
            return false;
        }
        this.fallDistance = 0.0F;
        this.inWater = true;
        extinguish();
        return true;
    }

    // ------------------------------------------------------------------ the fox's data

    public static final class Data {

        /** fox_food, foxes_spawnable_on (references); 1.7.10's vanilla biomes of spawns_snow_foxes. */
        public List<String> food = Collections.emptyList();
        public List<String> spawnable_on = Collections.emptyList();
        public List<Integer> snow = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityFox.class.getResourceAsStream("/assets/futureold/foxes.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("foxes.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** fox_food: sweet berries, glow berries. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    @Override
    protected void playEatingSound() {
        playSound(FutureOld.MOD_ID + ":entity.fox.eat", 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ the AI step

    /** Eats held food after 30 s, stops crouching without a target, doesn't move while asleep. */
    @Override
    public void onLivingUpdate() {
        if (!this.worldObj.isRemote && isEntityAlive()) {
            this.ticksSinceEaten++;
            ItemStack itemInMouth = getHeldItem();
            if (canEat(itemInMouth)) {
                if (this.ticksSinceEaten > MIN_TICKS_BEFORE_EAT) {
                    setCurrentItemOrArmor(0, MobFood.eat(this, itemInMouth));
                    this.ticksSinceEaten = 0;
                } else if (this.ticksSinceEaten > 560 && this.rand.nextFloat() < 0.1F) {
                    playEatingSound();
                    this.worldObj.setEntityState(this, (byte) 45);
                }
            }
            EntityLivingBase target = this.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                setIsCrouching(false);
                setIsInterested(false);
            }
        }
        if (isSleeping() || getHealth() <= 0.0F) {
            this.ai.jumping = false;
            this.isJumping = false;
            this.moveStrafing = 0.0F;
            this.moveForward = 0.0F;
        }
        boolean canPickUp = canPickUpLoot();
        setCanPickUpLoot(false);
        super.onLivingUpdate();
        setCanPickUpLoot(canPickUp);
        Monsters.pickUpLoot(this, this.picker);
        if (!this.worldObj.isRemote && isDefending() && this.rand.nextFloat() < 0.05F) {
            playSound(FutureOld.MOD_ID + ":entity.fox.aggro", 1.0F, 1.0F);
        }
    }

    private boolean canEat(ItemStack itemInMouth) {
        return MobFood.isFood(itemInMouth) && this.ai.getTarget() == null && this.onGround && !isSleeping();
    }

    /** tick: woken by water, a target or thunder; not sitting in water or asleep; dust face down; its head and crouch. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            boolean inWater = isInWater();
            if (inWater || this.ai.getTarget() != null || this.worldObj.isThundering()) {
                wakeUp();
            }
            if (inWater || isSleeping()) {
                setSitting(false);
            }
            if (isFaceplanted() && this.rand.nextFloat() < 0.2F) {
                int x = MathHelper.floor_double(this.posX);
                int y = MathHelper.floor_double(this.posY);
                int z = MathHelper.floor_double(this.posZ);
                Block block = this.worldObj.getBlock(x, y, z);
                this.worldObj.playAuxSFX(
                    2001,
                    x,
                    y,
                    z,
                    BreakData.of(block, this.worldObj.getBlockMetadata(x, y, z)));
            }
        }
        this.interestedAngleO = this.interestedAngle;
        if (isInterested()) {
            this.interestedAngle = this.interestedAngle + (1.0F - this.interestedAngle) * 0.4F;
        } else {
            this.interestedAngle = this.interestedAngle + (0.0F - this.interestedAngle) * 0.4F;
        }
        this.crouchAmountO = this.crouchAmount;
        if (isCrouching()) {
            this.crouchAmount += 0.2F;
            if (this.crouchAmount > MAX_CROUCH_AMOUNT) {
                this.crouchAmount = MAX_CROUCH_AMOUNT;
            }
        } else {
            this.crouchAmount = 0.0F;
        }
    }

    /** handleEntityEvent 45: crumbs of what it eats, before its mouth. */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id != 45) {
            super.handleHealthUpdate(id);
            return;
        }
        ItemStack mouthItem = getHeldItem();
        if (mouthItem == null) {
            return;
        }
        Vec3 look = lookAngle();
        String particle = "iconcrack_" + Item.getIdFromItem(mouthItem.getItem()) + "_" + mouthItem.getItemDamage();
        for (int i = 0; i < 8; i++) {
            Vec3 direction = Vec3.createVectorHelper(
                (this.rand.nextFloat() - 0.5D) * 0.1D,
                this.rand.nextFloat() * 0.1D + 0.1D,
                0.0D);
            direction.rotateAroundX(-this.rotationPitch * (float) (Math.PI / 180.0D));
            direction.rotateAroundY(-this.rotationYaw * (float) (Math.PI / 180.0D));
            this.worldObj.spawnParticle(
                particle,
                this.posX + look.xCoord / 2.0D,
                this.posY,
                this.posZ + look.zCoord / 2.0D,
                direction.xCoord,
                direction.yCoord + 0.05D,
                direction.zCoord);
        }
    }

    /** Entity.getLookAngle: the view of its pitch and body yaw. */
    private Vec3 lookAngle() {
        float xRot = this.rotationPitch * (float) (Math.PI / 180.0D);
        float yRot = -this.rotationYaw * (float) (Math.PI / 180.0D);
        float yCos = MathHelper.cos(yRot);
        float ySin = MathHelper.sin(yRot);
        float xCos = MathHelper.cos(xRot);
        float xSin = MathHelper.sin(xRot);
        return Vec3.createVectorHelper(ySin * xCos, -xSin, yCos * xCos);
    }

    // ------------------------------------------------------------------ spawning and variants

    /** One in 5 spawns with an item in its mouth. */
    private void populateDefaultEquipmentSlots() {
        if (this.rand.nextFloat() < 0.2F) {
            float odds = this.rand.nextFloat();
            ItemStack heldInMouth;
            if (odds < 0.05F) {
                heldInMouth = new ItemStack(Items.emerald);
            } else if (odds < 0.2F) {
                heldInMouth = new ItemStack(Items.egg);
            } else if (odds < 0.4F) {
                heldInMouth = this.rand.nextBoolean() ? ModItems.stack("rabbit_foot", 1)
                    : ModItems.stack("rabbit_hide", 1);
            } else if (odds < 0.6F) {
                heldInMouth = new ItemStack(Items.wheat);
            } else if (odds < 0.8F) {
                heldInMouth = new ItemStack(Items.leather);
            } else {
                heldInMouth = new ItemStack(Items.feather);
            }
            setCurrentItemOrArmor(0, heldInMouth);
        }
    }

    /** FoxGroupData: the group's variant (AgeableMobGroupData without babies of its own; its size counted). */
    private static final class FoxGroupData implements IEntityLivingData {

        final int variant;
        int groupSize;

        FoxGroupData(int variant) {
            this.variant = variant;
        }
    }

    /** Sets the variant by biome or group, makes later group members babies, picks a held item. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        int variant = variantOf(
            com.futureold.worldgen.platform.Biomes3D.point(this.worldObj, MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY), MathHelper.floor_double(this.posZ)));
        boolean isBaby = false;
        if (groupData instanceof FoxGroupData) {
            FoxGroupData foxGroupData = (FoxGroupData) groupData;
            variant = foxGroupData.variant;
            if (foxGroupData.groupSize >= 2) {
                isBaby = true;
            }
        } else {
            groupData = new FoxGroupData(variant);
        }
        setVariant(variant);
        if (isBaby) {
            setGrowingAge(-24000);
        }
        if (!this.worldObj.isRemote) {
            setTargetGoals();
        }
        populateDefaultEquipmentSlots();
        super.onSpawnWithEgg(null);
        ((FoxGroupData) groupData).groupSize++;
        return groupData;
    }

    /** Fox.Variant.byBiome: snow in spawns_snow_foxes (vanilla's by id; other mods' snowy biomes), else red. */
    private static int variantOf(BiomeGenBase biome) {
        if (biome == null) {
            return RED;
        }
        if (TemperatureVariants.vanilla(biome)) {
            return data().snow.contains(biome.biomeID) ? SNOW : RED;
        }
        return BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SNOWY) ? SNOW : RED;
    }

    /** setTargetGoals: a red fox hunts on land first, a snow fox fish (once). */
    private void setTargetGoals() {
        if (this.targetGoalsSet) {
            return;
        }
        this.targetGoalsSet = true;
        if (getVariant() == RED) {
            this.ai.targetSelector.addGoal(4, this.landTargetGoal);
            this.ai.targetSelector.addGoal(4, this.turtleEggTargetGoal);
            this.ai.targetSelector.addGoal(6, this.fishTargetGoal);
        } else {
            this.ai.targetSelector.addGoal(4, this.fishTargetGoal);
            this.ai.targetSelector.addGoal(6, this.landTargetGoal);
            this.ai.targetSelector.addGoal(6, this.turtleEggTargetGoal);
        }
    }

    /** checkFoxSpawnRules: on foxes_spawnable_on, bright enough (more than 8); 1.7.10's room to stand. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        Block below = this.worldObj.getBlock(x, y - 1, z);
        int meta = this.worldObj.getBlockMetadata(x, y - 1, z);
        boolean on = false;
        for (String ref : data().spawnable_on) {
            if (Refs.matches(ref, below, meta)) {
                on = true;
                break;
            }
        }
        return on && this.worldObj.getFullBlockLightValue(x, y, z) > 8
            && this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    /** getBreedOffspring: either parent's variant. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityFox baby = new EntityFox(this.worldObj);
        baby.setVariant(
            this.rand.nextBoolean() || !(partner instanceof EntityFox) ? getVariant()
                : ((EntityFox) partner).getVariant());
        return baby;
    }

    public int getVariant() {
        int id = this.dataWatcher.getWatchableObjectInt(DATA_TYPE_ID);
        // ByIdMap.continuous, OutOfBoundsStrategy.ZERO
        return id >= 0 && id < VARIANTS.length ? id : RED;
    }

    private void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_TYPE_ID, variant);
    }

    // ------------------------------------------------------------------ trust

    /** addTrustedEntity: the first place, or the second once the first is taken. */
    public void addTrustedEntity(EntityLivingBase entity) {
        addTrustedEntity(EntityReference.of(entity));
    }

    private void addTrustedEntity(EntityReference reference) {
        if (this.trusted0 != null) {
            this.trusted1 = reference;
        } else {
            this.trusted0 = reference;
        }
    }

    private boolean trusts(EntityLivingBase entity) {
        return this.trusted0 != null && this.trusted0.id()
            .equals(entity.getUniqueID())
            || this.trusted1 != null && this.trusted1.id()
                .equals(entity.getUniqueID());
    }

    // ------------------------------------------------------------------ flags

    public boolean isSitting() {
        return getFoxFlag(FLAG_SITTING);
    }

    public void setSitting(boolean value) {
        setFoxFlag(FLAG_SITTING, value);
    }

    public boolean isFaceplanted() {
        return getFoxFlag(FLAG_FACEPLANTED);
    }

    private void setFaceplanted(boolean faceplanted) {
        setFoxFlag(FLAG_FACEPLANTED, faceplanted);
    }

    private boolean isDefending() {
        return getFoxFlag(FLAG_DEFENDING);
    }

    private void setDefending(boolean defending) {
        setFoxFlag(FLAG_DEFENDING, defending);
    }

    public boolean isSleeping() {
        return getFoxFlag(FLAG_SLEEPING);
    }

    private void setSleeping(boolean sleeping) {
        setFoxFlag(FLAG_SLEEPING, sleeping);
    }

    public boolean isPouncing() {
        return getFoxFlag(FLAG_POUNCING);
    }

    public void setIsPouncing(boolean pouncing) {
        setFoxFlag(FLAG_POUNCING, pouncing);
    }

    public boolean isFullyCrouched() {
        return this.crouchAmount == MAX_CROUCH_AMOUNT;
    }

    public void setIsCrouching(boolean isCrouching) {
        setFoxFlag(FLAG_CROUCHING, isCrouching);
    }

    public boolean isCrouching() {
        return getFoxFlag(FLAG_CROUCHING);
    }

    public void setIsInterested(boolean value) {
        setFoxFlag(FLAG_INTERESTED, value);
    }

    public boolean isInterested() {
        return getFoxFlag(FLAG_INTERESTED);
    }

    private void setFoxFlag(int flag, boolean value) {
        byte flags = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS_ID);
        this.dataWatcher.updateObject(DATA_FLAGS_ID, (byte) (value ? flags | flag : flags & ~flag));
    }

    private boolean getFoxFlag(int flag) {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS_ID) & flag) != 0;
    }

    public float getHeadRollAngle(float a) {
        return (this.interestedAngleO + (this.interestedAngle - this.interestedAngleO) * a) * 0.11F * (float) Math.PI;
    }

    public float getCrouchAmount(float a) {
        return this.crouchAmountO + (this.crouchAmount - this.crouchAmountO) * a;
    }

    /** setTarget: a target gone ends the defending. */
    @Override
    public void setAttackTarget(EntityLivingBase target) {
        if (isDefending() && target == null) {
            setDefending(false);
        }
        super.setAttackTarget(target);
    }

    private void wakeUp() {
        setSleeping(false);
    }

    private void clearStates() {
        setIsInterested(false);
        setIsCrouching(false);
        setSitting(false);
        setSleeping(false);
        setDefending(false);
        setFaceplanted(false);
    }

    /** canMove: not asleep, sitting or face down. */
    public boolean canMove() {
        return !isSleeping() && !isSitting() && !isFaceplanted();
    }

    /** isPathClear: no block that cannot be replaced 1 to 3 over the six steps on the way to the target. */
    static boolean isPathClear(EntityFox fox, EntityLivingBase target) {
        double zdiff = target.posZ - fox.posZ;
        double xdiff = target.posX - fox.posX;
        double slope = zdiff / xdiff;
        for (int i = 0; i < 6; i++) {
            double z = slope == 0.0D ? 0.0D : zdiff * (i / 6.0F);
            double x = slope == 0.0D ? xdiff * (i / 6.0F) : z / slope;
            for (int j = 1; j < 4; j++) {
                int bx = MathHelper.floor_double(fox.posX + x);
                int by = MathHelper.floor_double(fox.posY + j);
                int bz = MathHelper.floor_double(fox.posZ + z);
                if (!fox.worldObj.getBlock(bx, by, bz)
                    .isReplaceable(fox.worldObj, bx, by, bz)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ items

    /** Can hold an item if its mouth is empty or the item is food and it isn't. */
    public boolean canHoldItem(ItemStack itemStack) {
        ItemStack held = getHeldItem();
        return held == null
            || this.ticksSinceEaten > 0 && MobFood.isFood(itemStack) && !MobFood.isFood(held);
    }

    /** spitOutItem: thrown out before it, a block up (40 ticks before it is picked up again), with its sound. */
    private void spitOutItem(ItemStack itemStack) {
        if (itemStack != null && !this.worldObj.isRemote) {
            Vec3 look = lookAngle();
            EntityItem thrownItem = new EntityItem(
                this.worldObj,
                this.posX + look.xCoord,
                this.posY + 1.0D,
                this.posZ + look.zCoord,
                itemStack);
            thrownItem.delayBeforeCanPickup = 40;
            thrownItem.func_145799_b(getCommandSenderName());
            playSound(FutureOld.MOD_ID + ":entity.fox.spit", 1.0F, 1.0F);
            this.worldObj.spawnEntityInWorld(thrownItem);
        }
    }

    private void dropItemStack(ItemStack itemStack) {
        this.worldObj.spawnEntityInWorld(new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, itemStack));
    }

    /** Takes one item into its mouth and spits out what it held. */
    private void pickUpItem(EntityItem entity) {
        ItemStack itemStack = entity.getEntityItem();
        if (canHoldItem(itemStack)) {
            int count = itemStack.stackSize;
            if (count > 1) {
                dropItemStack(itemStack.splitStack(count - 1));
            }
            spitOutItem(getHeldItem());
            onItemPickup(entity, 1);
            setCurrentItemOrArmor(0, itemStack.splitStack(1));
            setEquipmentDropChance(0, 2.0F);
            entity.setDead();
            this.ticksSinceEaten = 0;
        }
    }

    /** Mob.wantsToPickUp (canHoldItem) and the fox's pickUpItem, for Monsters.pickUpLoot. */
    private final Monsters.Picker picker = new Monsters.Picker() {

        @Override
        public boolean wantsToPickUp(ItemStack stack) {
            return canHoldItem(stack);
        }

        @Override
        public boolean isPreferredWeapon(ItemStack stack) {
            return false;
        }

        @Override
        public boolean hasPreferredWeapon() {
            return false;
        }

        @Override
        public boolean pickUpItem(EntityItem item) {
            EntityFox.this.pickUpItem(item);
            return true;
        }
    };

    /** dropAllDeathLoot: what it holds always drops (then 1.7.10's equipment by its chances). */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        ItemStack itemStack = getHeldItem();
        if (itemStack != null) {
            entityDropItem(itemStack, 0.0F);
            setCurrentItemOrArmor(0, null);
        }
        super.dropEquipment(recentlyHit, looting);
    }

    // ------------------------------------------------------------------ fighting and sounds

    /** Mob.doHurtTarget: with what it holds. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        return this.ai.doHurtTargetWithWeapon(target);
    }

    /** playAmbientSound: the screech at 2. */
    @Override
    public void playLivingSound() {
        String ambient = getLivingSound();
        if (ambient == null) {
            return;
        }
        if (ambient.endsWith(".screech")) {
            playSound(ambient, 2.0F, getSoundPitch());
        } else {
            playSound(ambient, getSoundVolume(), getSoundPitch());
        }
    }

    /** getAmbientSound: snoring asleep; at night a screech one time in 10 with no player within 16; else its squeak. */
    @Override
    protected String getLivingSound() {
        if (isSleeping()) {
            return FutureOld.MOD_ID + ":entity.fox.sleep";
        }
        if (!MonsterGoals.isBrightOutside(this.worldObj) && this.rand.nextFloat() < 0.1F) {
            AxisAlignedBB box = this.boundingBox.expand(16.0D, 16.0D, 16.0D);
            if (this.worldObj.getEntitiesWithinAABB(EntityPlayer.class, box)
                .isEmpty()) {
                return FutureOld.MOD_ID + ":entity.fox.screech";
            }
        }
        return FutureOld.MOD_ID + ":entity.fox.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.fox.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.fox.death";
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        NBTTagList trusted = new NBTTagList();
        for (EntityReference ref : new EntityReference[] { this.trusted0, this.trusted1 }) {
            if (ref != null) {
                trusted.appendTag(new NBTTagIntArray(EntityLlama.uuidToInts(ref.id())));
            }
        }
        tag.setTag("Trusted", trusted);
        tag.setBoolean("Sleeping", isSleeping());
        tag.setString("Type", VARIANTS[getVariant()]);
        tag.setBoolean("Sitting", isSitting());
        tag.setBoolean("Crouching", isCrouching());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.trusted0 = null;
        this.trusted1 = null;
        NBTTagList trusted = tag.getTagList("Trusted", 11);
        for (int i = 0; i < trusted.tagCount(); i++) {
            int[] a = trusted.func_150306_c(i);
            if (a.length == 4) {
                addTrustedEntity(EntityReference.of(EntityLlama.uuidFromInts(a)));
            }
        }
        setSleeping(tag.getBoolean("Sleeping"));
        int variant = RED;
        for (int i = 0; i < VARIANTS.length; i++) {
            if (VARIANTS[i].equals(tag.getString("Type"))) {
                variant = i;
            }
        }
        setVariant(variant);
        setSitting(tag.getBoolean("Sitting"));
        setIsCrouching(tag.getBoolean("Crouching"));
        if (!this.worldObj.isRemote) {
            setTargetGoals();
        }
    }

    // ------------------------------------------------------------------ controls

    /** FoxLookControl: still asleep; the pitch kept while pouncing, crouching, interested or face down. */
    private final class FoxLookControl extends LookControl {

        FoxLookControl() {
            super(EntityFox.this.ai);
        }

        @Override
        public void tick() {
            if (!isSleeping()) {
                super.tick();
            }
        }

        @Override
        protected boolean resetXRotOnTick() {
            return !isPouncing() && !isCrouching() && !isInterested() && !isFaceplanted();
        }
    }

    /** FoxMoveControl: only while it can move. */
    private final class FoxMoveControl extends MoveControl {

        FoxMoveControl() {
            super(EntityFox.this.ai);
        }

        @Override
        public void tick() {
            if (canMove()) {
                super.tick();
            }
        }
    }

    // ------------------------------------------------------------------ goals

    /** FoxFloatGoal: in water deeper than 0.25 or in lava; its states cleared. */
    private final class FoxFloatGoal extends Goals.Float {

        FoxFloatGoal() {
            super(EntityFox.this.ai);
        }

        @Override
        public void start() {
            super.start();
            clearStates();
        }

        @Override
        public boolean canUse() {
            return Goals.waterHeight(EntityFox.this) > 0.25D || handleLavaMovement();
        }
    }

    /** FaceplantGoal: face down 40 ticks, still. */
    private final class FaceplantGoal extends Goal {

        private int countdown;

        FaceplantGoal() {
            setFlags(LOOK | JUMP | MOVE);
        }

        @Override
        public boolean canUse() {
            return isFaceplanted();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && this.countdown > 0;
        }

        @Override
        public void start() {
            this.countdown = adjustedTickDelay(40);
        }

        @Override
        public void stop() {
            setFaceplanted(false);
        }

        @Override
        public void tick() {
            this.countdown--;
        }
    }

    /** FoxPanicGoal: not while defending. */
    private final class FoxPanicGoal extends Goals.Panic {

        FoxPanicGoal(double speedModifier) {
            super(EntityFox.this.ai, speedModifier);
        }

        @Override
        protected boolean shouldPanic() {
            return !isDefending() && super.shouldPanic();
        }
    }

    /** Breeding: the baby trusts the players who bred its parents. */
    private final class FoxBreedGoal extends Goals.Breed {

        FoxBreedGoal(double speedModifier) {
            super(EntityFox.this.ai, speedModifier);
        }

        @Override
        public void start() {
            ((EntityFox) this.animal).clearStates();
            ((EntityFox) this.partner).clearStates();
            super.start();
        }

        @Override
        protected void breed() {
            World level = this.animal.worldObj;
            EntityFox offspring = (EntityFox) this.animal.createChild(this.partner);
            if (offspring == null) {
                return;
            }
            EntityPlayer animalLoveCause = this.animal.func_146083_cb();
            EntityPlayer partnerLoveCause = this.partner.func_146083_cb();
            EntityPlayer loveCause = animalLoveCause;
            if (animalLoveCause != null) {
                offspring.addTrustedEntity(animalLoveCause);
            } else {
                loveCause = partnerLoveCause;
            }
            if (partnerLoveCause != null && animalLoveCause != partnerLoveCause) {
                offspring.addTrustedEntity(partnerLoveCause);
            }
            if (loveCause != null) {
                loveCause.triggerAchievement(StatList.field_151186_x);
            }
            this.animal.setGrowingAge(6000);
            this.partner.setGrowingAge(6000);
            this.animal.resetInLove();
            this.partner.resetInLove();
            offspring.setGrowingAge(-24000);
            offspring.setLocationAndAngles(this.animal.posX, this.animal.posY, this.animal.posZ, 0.0F, 0.0F);
            level.spawnEntityInWorld(offspring);
            com.futureold.advancement.Triggers.bred(this.animal, this.partner, offspring);
            level.setEntityState(this.animal, (byte) 18);
            if (level.getGameRules()
                .getGameRuleBooleanValue("doMobLoot")) {
                level.spawnEntityInWorld(
                    new EntityXPOrb(
                        level,
                        this.animal.posX,
                        this.animal.posY,
                        this.animal.posZ,
                        this.animal.getRNG()
                            .nextInt(7) + 1));
            }
        }
    }

    /** StalkPreyGoal: toward a chicken or rabbit farther than 6 at 1.5; within 6 (or its path clear) it crouches. */
    private final class StalkPreyGoal extends Goal {

        StalkPreyGoal() {
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            if (isSleeping()) {
                return false;
            }
            EntityLivingBase target = EntityFox.this.ai.getTarget();
            return target != null && target.isEntityAlive()
                && STALKABLE_PREY.test(target)
                && getDistanceSqToEntity(target) > 36.0D
                && !isCrouching()
                && !isInterested()
                && !EntityFox.this.ai.jumping;
        }

        @Override
        public void start() {
            setSitting(false);
            setFaceplanted(false);
        }

        @Override
        public void stop() {
            EntityLivingBase target = EntityFox.this.ai.getTarget();
            if (target != null && isPathClear(EntityFox.this, target)) {
                setIsInterested(true);
                setIsCrouching(true);
                EntityFox.this.ai.navigation.stop();
                EntityFox.this.ai.lookControl.setLookAt(target, getMaxHeadYRot(), getMaxHeadXRot());
            } else {
                setIsInterested(false);
                setIsCrouching(false);
            }
        }

        @Override
        public void tick() {
            EntityLivingBase target = EntityFox.this.ai.getTarget();
            if (target != null) {
                EntityFox.this.ai.lookControl.setLookAt(target, getMaxHeadYRot(), getMaxHeadXRot());
                if (getDistanceSqToEntity(target) <= 36.0D) {
                    setIsInterested(true);
                    setIsCrouching(true);
                    EntityFox.this.ai.navigation.stop();
                } else {
                    EntityFox.this.ai.navigation.moveTo(target, 1.5D);
                }
            }
        }
    }

    /** Pounce: leaps at the target when crouched with a clear path, then bites or lands in snow. */
    private final class FoxPounceGoal extends Goal {

        FoxPounceGoal() {
            setFlags(MOVE | JUMP);
        }

        @Override
        public boolean canUse() {
            if (!isFullyCrouched()) {
                return false;
            }
            EntityLivingBase target = EntityFox.this.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                return false;
            }
            boolean hasClearPath = isPathClear(EntityFox.this, target);
            if (!hasClearPath) {
                EntityFox.this.ai.navigation.createPath(target, 0);
                setIsCrouching(false);
                setIsInterested(false);
            }
            return hasClearPath;
        }

        @Override
        public boolean canContinueToUse() {
            EntityLivingBase target = EntityFox.this.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                return false;
            }
            double yd = EntityFox.this.motionY;
            return (!(yd * yd < 0.05F) || !(Math.abs(EntityFox.this.rotationPitch) < 15.0F)
                || !EntityFox.this.onGround) && !isFaceplanted();
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void start() {
            EntityFox.this.ai.jumping = true;
            setIsPouncing(true);
            setIsInterested(false);
            EntityLivingBase target = EntityFox.this.ai.getTarget();
            if (target != null) {
                EntityFox.this.ai.lookControl.setLookAt(target, 60.0F, 30.0F);
                Vec3 uv = Vec3.createVectorHelper(
                    target.posX - EntityFox.this.posX,
                    target.posY - EntityFox.this.posY,
                    target.posZ - EntityFox.this.posZ)
                    .normalize();
                EntityFox.this.motionX += uv.xCoord * 0.8D;
                EntityFox.this.motionY += 0.9D;
                EntityFox.this.motionZ += uv.zCoord * 0.8D;
            }
            EntityFox.this.ai.navigation.stop();
        }

        @Override
        public void stop() {
            setIsCrouching(false);
            EntityFox.this.crouchAmount = 0.0F;
            EntityFox.this.crouchAmountO = 0.0F;
            setIsInterested(false);
            setIsPouncing(false);
        }

        @Override
        public void tick() {
            EntityFox fox = EntityFox.this;
            EntityLivingBase target = fox.ai.getTarget();
            if (target != null) {
                fox.ai.lookControl.setLookAt(target, 60.0F, 30.0F);
            }
            if (!isFaceplanted()) {
                double my = fox.motionY;
                if (my * my < 0.03F && fox.rotationPitch != 0.0F) {
                    fox.ai.setXRot(rotLerp(0.2F, fox.rotationPitch, 0.0F));
                } else {
                    double direction = Math.sqrt(fox.motionX * fox.motionX + fox.motionZ * fox.motionZ);
                    float upwardsBias = fox.ai.jumping && my > 0.0D ? 6.5F : 1.0F;
                    double biasedY = my * upwardsBias;
                    double len = Math.sqrt(direction * direction + biasedY * biasedY);
                    if (len > 1.0E-5F) {
                        double rotation = Math.signum(-biasedY) * Math.acos(direction / len) * 180.0F / (float) Math.PI;
                        fox.ai.setXRot((float) rotation);
                    }
                }
            }
            if (target != null && fox.getDistanceToEntity(target) <= 2.0F) {
                fox.attackEntityAsMob(target);
            } else if (fox.rotationPitch > 0.0F && fox.onGround
                && (float) fox.motionY != 0.0F
                && fox.worldObj.getBlock(
                    MathHelper.floor_double(fox.posX),
                    MathHelper.floor_double(fox.posY),
                    MathHelper.floor_double(fox.posZ)) == Blocks.snow_layer) {
                        fox.ai.setXRot(60.0F);
                        fox.ai.setTarget(null);
                        setFaceplanted(true);
                    }
        }
    }

    /** Mth.rotLerp. */
    private static float rotLerp(float a, float from, float to) {
        return from + a * MathHelper.wrapAngleTo180_float(to - from);
    }

    /** Whether it is under cover. */
    private boolean hasShelter() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.maxY);
        int z = MathHelper.floor_double(this.posZ);
        return !this.worldObj.canBlockSeeTheSky(x, y, z) && getWalkTargetValue(x, y, z) >= 0.0F;
    }

    private boolean alertable() {
        for (Object o : this.worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(12.0D, 6.0D, 12.0D))) {
            EntityLivingBase e = (EntityLivingBase) o;
            if (Goals.test(this.ai, e, true, 12.0D, false, true, this::isAlertable)) {
                return true;
            }
        }
        return false;
    }

    /** Things that keep a fox alert: prey, monsters, untamed animals, players not sneaking or trusted. */
    private boolean isAlertable(EntityLivingBase target) {
        if (target instanceof EntityFox) {
            return false;
        }
        if (target instanceof EntityChicken || target instanceof EntityRabbit
            || target instanceof EntityMob
            || target instanceof EntityWarden) {
            return true;
        }
        if (target instanceof EntityTameable) {
            return !((EntityTameable) target).isTamed();
        }
        if (target instanceof EntityPlayer && ((EntityPlayer) target).capabilities.isCreativeMode) {
            return false;
        }
        if (trusts(target)) {
            return false;
        }
        // LivingEntity.isSleeping: a player in bed, a villager asleep (its data is a villager's only); none else sleeps
        boolean sleeping = target instanceof EntityPlayer ? ((EntityPlayer) target).isPlayerSleeping()
            : target instanceof net.minecraft.entity.passive.EntityVillager && Villagers.isSleeping(target);
        return !sleeping && !target.isSneaking();
    }

    /** Seek shelter from the sun by day or at once in a thunderstorm. */
    private final class SeekShelterGoal extends MonsterGoals.FleeSun {

        private int interval = reducedTickDelay(100);

        SeekShelterGoal(double speedModifier) {
            super(EntityFox.this.ai, speedModifier);
        }

        @Override
        public boolean canUse() {
            if (isSleeping() || EntityFox.this.ai.getTarget() != null) {
                return false;
            }
            World level = EntityFox.this.worldObj;
            int x = MathHelper.floor_double(EntityFox.this.posX);
            int y = MathHelper.floor_double(EntityFox.this.posY);
            int z = MathHelper.floor_double(EntityFox.this.posZ);
            if (level.isThundering() && level.canBlockSeeTheSky(x, y, z)) {
                return setWantedPos();
            }
            if (this.interval > 0) {
                this.interval--;
                return false;
            }
            this.interval = 100;
            return MonsterGoals.isBrightOutside(level) && level.canBlockSeeTheSky(x, y, z)
                && !Pois.isVillage(level, x, y, z)
                && setWantedPos();
        }

        @Override
        public void start() {
            clearStates();
            super.start();
        }
    }

    /** FoxMeleeAttackGoal: not sitting, asleep, crouching or face down; a bite without a swing, with its sound. */
    private final class FoxMeleeAttackGoal extends Goals.MeleeAttack {

        FoxMeleeAttackGoal(double speedModifier, boolean trackTarget) {
            super(EntityFox.this.ai, speedModifier, trackTarget);
        }

        @Override
        protected void checkAndPerformAttack(EntityLivingBase target) {
            if (canPerformAttack(target)) {
                resetAttackCooldown();
                attackEntityAsMob(target);
                playSound(FutureOld.MOD_ID + ":entity.fox.bite", 1.0F, 1.0F);
            }
        }

        @Override
        public void start() {
            setIsInterested(false);
            super.start();
        }

        @Override
        public boolean canUse() {
            return !isSitting() && !isSleeping() && !isCrouching() && !isFaceplanted() && super.canUse();
        }
    }

    /** Sleeps by day under cover when nothing alertable is around. */
    private final class SleepGoal extends Goal {

        private final int waitTimeBeforeSleep = reducedTickDelay(140);
        private int countdown;

        SleepGoal() {
            this.countdown = EntityFox.this.rand.nextInt(this.waitTimeBeforeSleep);
            setFlags(MOVE | LOOK | JUMP);
        }

        @Override
        public boolean canUse() {
            return EntityFox.this.moveStrafing == 0.0F && EntityFox.this.ai.yya == 0.0F
                && EntityFox.this.moveForward == 0.0F ? canSleep() || isSleeping() : false;
        }

        @Override
        public boolean canContinueToUse() {
            return canSleep();
        }

        private boolean canSleep() {
            if (this.countdown > 0) {
                this.countdown--;
                return false;
            }
            return MonsterGoals.isBrightOutside(EntityFox.this.worldObj) && hasShelter()
                && !alertable()
                && !BlockPowderSnow.wasIn(EntityFox.this);
        }

        @Override
        public void stop() {
            this.countdown = EntityFox.this.rand.nextInt(this.waitTimeBeforeSleep);
            clearStates();
        }

        @Override
        public void start() {
            setSitting(false);
            setIsCrouching(false);
            setIsInterested(false);
            EntityFox.this.ai.jumping = false;
            setSleeping(true);
            EntityFox.this.ai.navigation.stop();
            EntityFox.this.ai.moveControl
                .setWantedPosition(EntityFox.this.posX, EntityFox.this.posY, EntityFox.this.posZ, 0.0D);
        }
    }

    /** FoxFollowParentGoal: not while defending; its states cleared. */
    private final class FoxFollowParentGoal extends Goals.FollowParent {

        FoxFollowParentGoal(double speedModifier) {
            super(EntityFox.this.ai, speedModifier);
        }

        @Override
        public boolean canUse() {
            return !isDefending() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !isDefending() && super.canContinueToUse();
        }

        @Override
        public void start() {
            clearStates();
            super.start();
        }
    }

    /** FoxStrollThroughVillageGoal: free to move (awake, not sitting nor defending, no target); its states cleared. */
    private final class FoxStrollThroughVillageGoal extends Goals.StrollThroughVillage {

        FoxStrollThroughVillageGoal(int interval) {
            super(EntityFox.this.ai, interval);
        }

        @Override
        public void start() {
            clearStates();
            super.start();
        }

        @Override
        public boolean canUse() {
            return super.canUse() && canFoxMove();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && canFoxMove();
        }

        private boolean canFoxMove() {
            return !isSleeping() && !isSitting() && !isDefending() && EntityFox.this.ai.getTarget() == null;
        }
    }

    /** Goes to ripe berry bushes or glow berry vines and picks the berries. */
    private final class FoxEatBerriesGoal extends Goals.MoveToBlock {

        private static final int WAIT_TICKS = 40;
        private int ticksWaited;

        FoxEatBerriesGoal(double speedModifier, int searchRange, int verticalSearchRange) {
            super(EntityFox.this.ai, speedModifier, searchRange, verticalSearchRange);
        }

        @Override
        public double acceptedDistance() {
            return 2.0D;
        }

        @Override
        public boolean shouldRecalculatePath() {
            return this.tryTicks % 100 == 0;
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            Block block = world.getBlock(x, y, z);
            return block == ModBlocks.get("sweet_berry_bush")
                && BlockSweetBerryBush.age(world.getBlockMetadata(x, y, z)) >= 2
                || CaveBlocks.hasGlowBerries(world, x, y, z);
        }

        @Override
        public void tick() {
            if (isReachedTarget()) {
                if (this.ticksWaited >= WAIT_TICKS) {
                    onReachedTarget();
                } else {
                    this.ticksWaited++;
                }
            } else if (!isReachedTarget() && EntityFox.this.rand.nextFloat() < 0.05F) {
                playSound(FutureOld.MOD_ID + ":entity.fox.sniff", 1.0F, 1.0F);
            }
            super.tick();
        }

        private void onReachedTarget() {
            World level = EntityFox.this.worldObj;
            if (level.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
                int x = this.blockPos[0];
                int y = this.blockPos[1];
                int z = this.blockPos[2];
                Block block = level.getBlock(x, y, z);
                if (block == ModBlocks.get("sweet_berry_bush")) {
                    pickSweetBerries((BlockSweetBerryBush) block, x, y, z);
                } else if (CaveBlocks.hasGlowBerries(level, x, y, z)) {
                    CaveBlocks.use(EntityFox.this, level, x, y, z);
                }
            }
        }

        private void pickSweetBerries(BlockSweetBerryBush bush, int x, int y, int z) {
            World level = EntityFox.this.worldObj;
            int age = BlockSweetBerryBush.age(level.getBlockMetadata(x, y, z));
            int count = 1 + level.rand.nextInt(2) + (age == 3 ? 1 : 0);
            if (getHeldItem() == null) {
                setCurrentItemOrArmor(0, ModItems.stack("sweet_berries", 1));
                count--;
            }
            if (count > 0) {
                bush.popResource(level, x, y, z, ModItems.stack("sweet_berries", count));
            }
            playSound(FutureOld.MOD_ID + ":block.sweet_berry_bush.pick_berries", 1.0F, 1.0F);
            level.setBlockMetadataWithNotify(x, y, z, 1, 2);
            Vibrations.emit(level, x + 0.5D, y + 0.5D, z + 0.5D, 11, EntityFox.this);
        }

        @Override
        public boolean canUse() {
            return !isSleeping() && super.canUse();
        }

        @Override
        public void start() {
            this.ticksWaited = 0;
            setSitting(false);
            super.start();
        }
    }

    /** Goes to an item within 8 when its mouth is empty. */
    private final class FoxSearchForItemsGoal extends Goal {

        FoxSearchForItemsGoal() {
            setFlags(MOVE);
        }

        @SuppressWarnings("unchecked")
        private List<EntityItem> items() {
            List<EntityItem> items = EntityFox.this.worldObj
                .getEntitiesWithinAABB(EntityItem.class, EntityFox.this.boundingBox.expand(8.0D, 8.0D, 8.0D));
            items.removeIf(ALLOWED_ITEMS.negate());
            return items;
        }

        @Override
        public boolean canUse() {
            if (getHeldItem() != null) {
                return false;
            }
            if (EntityFox.this.ai.getTarget() != null || getAITarget() != null) {
                return false;
            }
            if (!canMove()) {
                return false;
            }
            if (EntityFox.this.rand.nextInt(reducedTickDelay(10)) != 0) {
                return false;
            }
            return !items().isEmpty() && getHeldItem() == null;
        }

        @Override
        public void tick() {
            List<EntityItem> items = items();
            if (getHeldItem() == null && !items.isEmpty()) {
                EntityFox.this.ai.navigation.moveTo(items.get(0), 1.2F);
            }
        }

        @Override
        public void start() {
            List<EntityItem> items = items();
            if (!items.isEmpty()) {
                EntityFox.this.ai.navigation.moveTo(items.get(0), 1.2F);
            }
        }
    }

    /** FoxLookAtPlayerGoal: not face down nor interested. */
    private final class FoxLookAtPlayerGoal extends Goals.LookAtPlayer {

        FoxLookAtPlayerGoal(float lookDistance) {
            super(EntityFox.this.ai, lookDistance);
        }

        @Override
        public boolean canUse() {
            return super.canUse() && !isFaceplanted() && !isInterested();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && !isFaceplanted() && !isInterested();
        }
    }

    /** Sometimes sits and looks around. */
    private final class PerchAndSearchGoal extends Goal {

        private double relX;
        private double relZ;
        private int lookTime;
        private int looksRemaining;

        PerchAndSearchGoal() {
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            return getAITarget() == null && EntityFox.this.rand.nextFloat() < 0.02F
                && !isSleeping()
                && EntityFox.this.ai.getTarget() == null
                && EntityFox.this.ai.navigation.isDone()
                && !alertable()
                && !isPouncing()
                && !isCrouching();
        }

        @Override
        public boolean canContinueToUse() {
            return this.looksRemaining > 0;
        }

        @Override
        public void start() {
            resetLook();
            this.looksRemaining = 2 + EntityFox.this.rand.nextInt(3);
            setSitting(true);
            EntityFox.this.ai.navigation.stop();
        }

        @Override
        public void stop() {
            setSitting(false);
        }

        @Override
        public void tick() {
            this.lookTime--;
            if (this.lookTime <= 0) {
                this.looksRemaining--;
                resetLook();
            }
            EntityFox.this.ai.lookControl.setLookAt(
                EntityFox.this.posX + this.relX,
                LookControl.eyeY(EntityFox.this),
                EntityFox.this.posZ + this.relZ,
                getMaxHeadYRot(),
                getMaxHeadXRot());
        }

        private void resetLook() {
            double rnd = (Math.PI * 2) * EntityFox.this.rand.nextDouble();
            this.relX = Math.cos(rnd);
            this.relZ = Math.sin(rnd);
            this.lookTime = adjustedTickDelay(80 + EntityFox.this.rand.nextInt(20));
        }
    }

    /** Attacks what last hurt a trusted player. */
    private final class DefendTrustedTargetGoal extends Goals.NearestAttackableTarget {

        private final Predicate<EntityLivingBase> subselector;
        private EntityLivingBase trustedLastHurtBy;
        private EntityLivingBase trustedLastHurt;
        private int timestamp;

        DefendTrustedTargetGoal(Predicate<EntityLivingBase> subselector) {
            super(EntityFox.this.ai, EntityLivingBase.class, 10, false, subselector);
            this.subselector = subselector;
        }

        @Override
        public boolean canUse() {
            if (this.randomInterval > 0 && EntityFox.this.rand.nextInt(this.randomInterval) != 0) {
                return false;
            }
            for (EntityReference trustedReference : new EntityReference[] { EntityFox.this.trusted0,
                EntityFox.this.trusted1 }) {
                EntityLivingBase trustedEntity = EntityReference.get(trustedReference, EntityFox.this.worldObj);
                if (trustedEntity != null) {
                    this.trustedLastHurt = trustedEntity;
                    this.trustedLastHurtBy = trustedEntity.getAITarget();
                    int ts = trustedEntity.func_142015_aE();
                    return ts != this.timestamp && canAttack(this.trustedLastHurtBy);
                }
            }
            return false;
        }

        /** TargetGoal.canAttack with the goal's conditions (combat, follow range, in sight), within its home. */
        private boolean canAttack(EntityLivingBase target) {
            return target != null
                && Goals.test(EntityFox.this.ai, target, true, getFollowDistance(), true, true, this.subselector)
                && isWithinHomeDistance(
                    MathHelper.floor_double(target.posX),
                    MathHelper.floor_double(target.posY),
                    MathHelper.floor_double(target.posZ));
        }

        @Override
        public void start() {
            EntityFox.this.ai.setTarget(this.trustedLastHurtBy);
            this.target = this.trustedLastHurtBy;
            if (this.trustedLastHurt != null) {
                this.timestamp = this.trustedLastHurt.func_142015_aE();
            }
            playSound(FutureOld.MOD_ID + ":entity.fox.aggro", 1.0F, 1.0F);
            setDefending(true);
            wakeUp();
            super.start();
        }
    }
}
