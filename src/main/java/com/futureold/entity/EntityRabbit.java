package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCarrot;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAITargetNonTamed;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.futureold.FutureOld;
import com.futureold.block.BlockSticky;
import com.futureold.block.Vibrations;
import com.futureold.compat.BreakData;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.JumpControl;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.Path;
import com.futureold.item.ModItems;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** Rabbit: hops toward its goal, coat by biome, raids carrots; the Killer Bunny is type 99. */
public class EntityRabbit extends EntityModAnimal {

    public static final String[] VARIANTS = { "brown", "white", "black", "white_splotched", "gold", "salt" };
    public static final int BROWN = 0;
    public static final int WHITE = 1;
    public static final int BLACK = 2;
    public static final int WHITE_SPLOTCHED = 3;
    public static final int GOLD = 4;
    public static final int SALT = 5;
    public static final int EVIL = 99;

    public static final double STROLL_SPEED_MOD = 0.6D;
    public static final double BREED_SPEED_MOD = 0.8D;
    public static final double FOLLOW_SPEED_MOD = 1.0D;
    public static final double FLEE_SPEED_MOD = 2.2D;
    public static final double ATTACK_SPEED_MOD = 1.4D;
    private static final int DATA_TYPE_ID = 16;
    private static final UUID EVIL_ATTACK_POWER_MODIFIER = UUID.fromString("b6ed3a4e-27a1-4a0e-8f7e-0c7f3a9b5a63");
    private static final int EVIL_ARMOR_VALUE = 8;
    /** RabbitGroupData's AgeableMobGroupData(1.0): every rabbit of a group after the first is a baby. */
    private static final float BABY_SPAWN_CHANCE = 1.0F;

    public final AnimationState hopAnimationState = new AnimationState();
    public final AnimationState idleHeadTiltAnimationState = new AnimationState();
    private int idleAnimationTimeout = this.rand.nextInt(40) + 180;
    private int jumpTicks;
    private int jumpDuration;
    private boolean wasOnGround;
    private int jumpDelayTicks;
    int moreCarrotTicks;
    private final RabbitJumpControl jumpControl;
    private final RabbitMoveControl moveControl;

    public EntityRabbit(World world) {
        super(world);
        setSize(0.49F, 0.6F);
        this.stepHeight = 0.6F;
        this.jumpControl = new RabbitJumpControl();
        this.moveControl = new RabbitMoveControl();
        this.ai.jumpControl = this.jumpControl;
        this.ai.moveControl = this.moveControl;
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        setSpeedModifier(0.0D);
        // registerGoals
        this.ai.goalSelector.addGoal(1, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, new Goals.ClimbOnTopOfPowderSnow(this.ai));
        this.ai.goalSelector.addGoal(1, new RabbitPanicGoal(FLEE_SPEED_MOD));
        this.ai.goalSelector.addGoal(2, new Goals.Breed(this.ai, BREED_SPEED_MOD));
        this.ai.goalSelector.addGoal(3, new Goals.Tempt(this.ai, FOLLOW_SPEED_MOD, EntityRabbit::isFood, false));
        this.ai.goalSelector.addGoal(4, new RabbitAvoidEntityGoal(EntityPlayer.class, 8.0F));
        this.ai.goalSelector.addGoal(4, new RabbitAvoidEntityGoal(EntityWolf.class, 10.0F));
        this.ai.goalSelector.addGoal(4, new RabbitAvoidEntityGoal(EntityMob.class, 4.0F));
        this.ai.goalSelector.addGoal(5, new RaidGardenGoal());
        this.ai.goalSelector.addGoal(6, new Goals.WaterAvoidingRandomStroll(this.ai, STROLL_SPEED_MOD, 0.001F));
        this.ai.goalSelector.addGoal(11, new Goals.LookAtPlayer(this.ai, 10.0F));
    }

    /** Registers the rabbit. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityRabbit.class, "rabbit", 7, mod, 128, 3, true);
    }

    /** Lets untamed wolves hunt rabbits and foxes as they do sheep. */
    public static final class WolfPrey {

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (!event.world.isRemote && event.entity instanceof EntityWolf) {
                EntityWolf wolf = (EntityWolf) event.entity;
                wolf.targetTasks.addTask(4, new EntityAITargetNonTamed(wolf, EntityRabbit.class, 200, false));
                wolf.targetTasks.addTask(4, new EntityAITargetNonTamed(wolf, EntityFox.class, 200, false));
            }
        }
    }

    private static boolean vanilla(BiomeGenBase biome) {
        return biome != null && biome.getClass()
            .getName()
            .startsWith("net.minecraft.");
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_TYPE_ID, BROWN);
    }

    /** createAttributes: Animal's (follow range 16), health 3, speed 0.3, attack damage 3. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(3.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3F);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
    }

    /** 26.3's dimensions: 0.49 by 0.6, a baby 0.24 by 0.4 (not half). */
    @Override
    public void setScaleForAge(boolean child) {
        float w = child ? 0.24F : 0.49F;
        float h = child ? 0.4F : 0.6F;
        if (w != this.width || h != this.height) {
            float old = this.width;
            this.width = w;
            this.height = h;
            this.boundingBox.maxX = this.boundingBox.minX + w;
            this.boundingBox.maxZ = this.boundingBox.minZ + w;
            this.boundingBox.maxY = this.boundingBox.minY + h;
            // Entity.setSize (its firstUpdate, private, is the ticks not yet counted)
            if (w > old && this.ticksExisted > 0 && !this.worldObj.isRemote) {
                moveEntity(old - w, 0.0D, old - w);
            }
        }
    }

    @Override
    public float getEyeHeight() {
        return isChild() ? 0.39F : 0.59F;
    }

    // ------------------------------------------------------------------ the rabbit's data

    public static final class Data {

        /** rabbit_food, rabbits_spawnable_on, supports_crops (references). */
        public List<String> food = Collections.emptyList();
        public List<String> spawnable_on = Collections.emptyList();
        public List<String> supports_crops = Collections.emptyList();
        /** 1.7.10's biome id -> [weight, min, max] of its rabbits; the biomes of white and of gold rabbits. */
        public List<Integer> white = Collections.emptyList();
        public List<Integer> gold = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityRabbit.class.getResourceAsStream("/assets/futureold/rabbits.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("rabbits.json", e);
                data = new Data();
            }
        }
        return data;
    }

    private static boolean matchesBlock(List<String> refs, Block b, int meta) {
        for (String ref : refs) {
            if (Refs.matches(ref, b, meta)) {
                return true;
            }
        }
        return false;
    }

    /** rabbit_food: carrots, golden carrots, dandelions. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    // ------------------------------------------------------------------ hops

    /** getJumpPower: 0.3, 0.2 when it strolls, 0.5 to go up (its path's next point, or a wall). */
    protected float getJumpPower() {
        float baseJumpPower = 0.3F;
        if (this.moveControl.getSpeedModifier() <= 0.6D) {
            baseJumpPower = 0.2F;
        }
        Path path = this.ai.navigation.getPath();
        if (path != null && !path.isDone()) {
            Vec3 currentPos = path.getNextEntityPos(this);
            if (currentPos.yCoord > this.posY + 0.5D) {
                baseJumpPower = 0.5F;
            }
        }
        if (this.isCollidedHorizontally || this.ai.jumping && this.moveControl.getWantedY() > this.posY + 0.5D) {
            baseJumpPower = 0.5F;
        }
        // jump power times the block's jump factor, plus jump boost
        return baseJumpPower * BlockSticky.factor(this, true) + jumpBoostPower();
    }

    private float jumpBoostPower() {
        return isPotionActive(Potion.jump) ? 0.1F * (getActivePotionEffect(Potion.jump).getAmplifier() + 1.0F) : 0.0F;
    }

    /** Jumps by its jump power, with a forward push while moving, and tells clients to play the hop. */
    @Override
    protected void jump() {
        float jumpPower = getJumpPower();
        if (!(jumpPower <= 1.0E-5F)) {
            this.motionY = Math.max(jumpPower, this.motionY);
            if (isSprinting()) {
                float angle = this.rotationYaw * (float) (Math.PI / 180.0D);
                this.motionX -= MathHelper.sin(angle) * 0.2D;
                this.motionZ += MathHelper.cos(angle) * 0.2D;
            }
            this.isAirBorne = true;
        }
        double speedModifier = this.moveControl.getSpeedModifier();
        if (speedModifier > 0.0D) {
            double current = this.motionX * this.motionX + this.motionZ * this.motionZ;
            if (current < 0.01D) {
                moveRelative(0.1F, 0.0D, isChild() ? 0.5D : 1.5D, 1.0D);
            }
        }
        if (!this.worldObj.isRemote) {
            this.worldObj.setEntityState(this, (byte) 1);
        }
    }

    /** Entity.moveRelative: the input (length 1 at most), times the speed, turned by its yaw, added to its motion. */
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

    public float getJumpCompletion(float a) {
        return this.jumpDuration == 0 ? 0.0F : (this.jumpTicks + a) / this.jumpDuration;
    }

    /** setSpeedModifier: the navigation's speed, and the move control's toward where it was going. */
    public void setSpeedModifier(double speed) {
        this.ai.navigation.setSpeedModifier(speed);
        this.moveControl.setWantedPosition(
            this.moveControl.getWantedX(),
            this.moveControl.getWantedY(),
            this.moveControl.getWantedZ(),
            speed);
    }

    /** setJumping: 26.3's jumping (1.7.10's isJumping), with the hop's sound when it starts. */
    @Override
    public void setJumping(boolean jump) {
        this.ai.jumping = jump;
        this.isJumping = jump;
        if (jump) {
            playSound(
                FutureOld.MOD_ID + ":entity.rabbit.jump",
                getSoundVolume(),
                ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F) * 0.8F);
        }
    }

    public void startJumping() {
        setJumping(true);
        this.jumpDuration = 15;
        this.jumpTicks = 0;
    }

    @Override
    protected void customServerAiStep() {
        if (this.jumpDelayTicks > 0) {
            this.jumpDelayTicks--;
        }
        if (this.moreCarrotTicks > 0) {
            this.moreCarrotTicks = this.moreCarrotTicks - this.rand.nextInt(3);
            if (this.moreCarrotTicks < 0) {
                this.moreCarrotTicks = 0;
            }
        }
        if (this.onGround) {
            if (!this.wasOnGround) {
                setJumping(false);
                checkLandingDelay();
            }
            if (getVariant() == EVIL && this.jumpDelayTicks == 0) {
                EntityLivingBase target = this.ai.getTarget();
                if (target != null && getDistanceSqToEntity(target) < 16.0D) {
                    facePoint(target.posX, target.posZ);
                    this.moveControl
                        .setWantedPosition(target.posX, target.posY, target.posZ, this.moveControl.getSpeedModifier());
                    startJumping();
                    this.wasOnGround = true;
                }
            }
            if (!this.jumpControl.wantJump()) {
                if (this.moveControl.hasWanted() && this.jumpDelayTicks == 0) {
                    Path path = this.ai.navigation.getPath();
                    double px = this.moveControl.getWantedX();
                    double pz = this.moveControl.getWantedZ();
                    if (path != null && !path.isDone()) {
                        Vec3 pos = path.getNextEntityPos(this);
                        px = pos.xCoord;
                        pz = pos.zCoord;
                    }
                    facePoint(px, pz);
                    startJumping();
                }
            } else if (!this.jumpControl.canJump()) {
                this.jumpControl.setCanJump(true);
            }
        }
        this.wasOnGround = this.onGround;
    }

    private void facePoint(double faceX, double faceZ) {
        this.rotationYaw = (float) (Math.atan2(faceZ - this.posZ, faceX - this.posX) * 180.0F / (float) Math.PI)
            - 90.0F;
    }

    private void checkLandingDelay() {
        this.jumpDelayTicks = this.moveControl.getSpeedModifier() < FLEE_SPEED_MOD ? 10 : 3;
        this.jumpControl.setCanJump(false);
    }

    /** aiStep: the hop's ticks run out (both sides). */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (this.jumpTicks != this.jumpDuration) {
            this.jumpTicks++;
        } else if (this.jumpDuration != 0) {
            this.jumpTicks = 0;
            this.jumpDuration = 0;
            setJumping(false);
        }
    }

    /** baseTick: the client's animations. */
    @Override
    public void onEntityUpdate() {
        super.onEntityUpdate();
        if (this.worldObj.isRemote) {
            setupAnimationStates();
        }
    }

    private void setupAnimationStates() {
        if (shouldPlayIdleAnimation()) {
            this.idleAnimationTimeout = this.rand.nextInt(40) + 180;
            this.idleHeadTiltAnimationState.start(this.ticksExisted);
        } else if (this.jumpTicks > 0) {
            this.hopAnimationState.startIfStopped(this.ticksExisted);
            this.idleHeadTiltAnimationState.stop();
        } else {
            this.idleAnimationTimeout--;
            this.hopAnimationState.stop();
        }
    }

    private boolean shouldPlayIdleAnimation() {
        return this.idleAnimationTimeout <= 0 && !(getLeashed() && getLeashedToEntity() != null);
    }

    /** setLeashData: a leash stops the head's tilt. */
    @Override
    public void setLeashedToEntity(Entity holder, boolean sendPacket) {
        super.setLeashedToEntity(holder, sendPacket);
        this.idleHeadTiltAnimationState.stop();
    }

    @Override
    public void clearLeashed(boolean sendPacket, boolean dropLead) {
        super.clearLeashed(sendPacket, dropLead);
        this.idleHeadTiltAnimationState.stop();
    }

    /** Event 1: the hop (its sprint particles, its ticks). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 1) {
            spawnSprintParticle();
            this.jumpDuration = 15;
            this.jumpTicks = 0;
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** Entity.spawnSprintParticle: the block under it, at its feet (kept over that block), thrown back and up. */
    private void spawnSprintParticle() {
        int bx = MathHelper.floor_double(this.posX);
        int by = MathHelper.floor_double(this.boundingBox.minY - 0.2D);
        int bz = MathHelper.floor_double(this.posZ);
        Block block = this.worldObj.getBlock(bx, by, bz);
        if (block.getMaterial() == Material.air || block.getRenderType() == -1) {
            return;
        }
        double x = this.posX + (this.rand.nextDouble() - 0.5D) * this.width;
        double z = this.posZ + (this.rand.nextDouble() - 0.5D) * this.width;
        if (MathHelper.floor_double(this.posX) != bx) {
            x = MathHelper.clamp_double(x, bx, bx + 1.0D);
        }
        if (MathHelper.floor_double(this.posZ) != bz) {
            z = MathHelper.clamp_double(z, bz, bz + 1.0D);
        }
        this.worldObj.spawnParticle(
            "blockcrack_" + Block.getIdFromBlock(block) + "_" + this.worldObj.getBlockMetadata(bx, by, bz),
            x,
            this.boundingBox.minY + 0.1D,
            z,
            this.motionX * -4.0D,
            1.5D,
            this.motionZ * -4.0D);
    }

    // ------------------------------------------------------------------ the coat

    public int getVariant() {
        int id = this.dataWatcher.getWatchableObjectInt(DATA_TYPE_ID);
        return id == EVIL || id >= 0 && id < VARIANTS.length ? id : BROWN;
    }

    /** setVariant: the evil one gets armor, 5 more damage, its attack and targets (players, wolves). */
    public void setVariant(int variant) {
        IAttributeInstance attack = getEntityAttribute(SharedMonsterAttributes.attackDamage);
        AttributeModifier evil = attack.getModifier(EVIL_ATTACK_POWER_MODIFIER);
        if (evil != null) {
            attack.removeModifier(evil);
        }
        if (variant == EVIL) {
            this.ai.goalSelector.addGoal(4, new Goals.MeleeAttack(this.ai, ATTACK_SPEED_MOD, true));
            this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai).setAlertOthers());
            this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
            this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityWolf.class, true));
            attack.applyModifier(new AttributeModifier(EVIL_ATTACK_POWER_MODIFIER, "evil", 5.0D, 0).setSaved(false));
        }
        this.dataWatcher.updateObject(DATA_TYPE_ID, variant);
    }

    /** The Killer Bunny's armor (an attribute in 26.3, of 8). */
    @Override
    public int getTotalArmorValue() {
        return super.getTotalArmorValue() + (getVariant() == EVIL ? EVIL_ARMOR_VALUE : 0);
    }

    /** The name it was given (none for the Killer Bunny's own). */
    public String getGivenName() {
        return this.dataWatcher.getWatchableObjectString(10);
    }

    /** Toast's coat: named Toast. */
    public boolean isToast() {
        return "Toast".equals(EnumChatFormatting.getTextWithoutFormattingCodes(getGivenName()));
    }

    @Override
    public String getCustomNameTag() {
        String name = getGivenName();
        return name.isEmpty() && getVariant() == EVIL
            ? StatCollector.translateToLocal("entity." + FutureOld.MOD_ID + ".killer_bunny.name")
            : name;
    }

    @Override
    public boolean hasCustomNameTag() {
        return !getCustomNameTag().isEmpty();
    }

    /** getRandomRabbitVariant: white (8 in 10) or white splotched in snow, gold in the desert, else brown or salt. */
    private static int getRandomRabbitVariant(World world, int x, int z) {
        BiomeGenBase biome = com.futureold.worldgen.platform.Biomes3D.column(world, x, z);
        int randomVal = world.rand.nextInt(100);
        if (spawnsWhite(biome)) {
            return randomVal < 80 ? WHITE : WHITE_SPLOTCHED;
        } else if (spawnsGold(biome)) {
            return GOLD;
        }
        return randomVal < 50 ? BROWN : randomVal < 90 ? SALT : BLACK;
    }

    /** spawns_white_rabbits: of vanilla's biomes by id, of other mods' the snowy ones. */
    private static boolean spawnsWhite(BiomeGenBase biome) {
        if (vanilla(biome)) {
            return data().white.contains(biome.biomeID);
        }
        return biome != null && BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SNOWY);
    }

    /** spawns_gold_rabbits: of vanilla's biomes by id, of other mods' the hot, dry and sandy ones (deserts). */
    private static boolean spawnsGold(BiomeGenBase biome) {
        if (vanilla(biome)) {
            return data().gold.contains(biome.biomeID);
        }
        return biome != null && BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.HOT)
            && BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.DRY)
            && BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SANDY)
            && !BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.MESA);
    }

    /** RabbitGroupData: the group's coat, and AgeableMobGroupData's babies (all but the first). */
    private static final class GroupData implements IEntityLivingData {

        final int variant;
        int groupSize;

        GroupData(int variant) {
            this.variant = variant;
        }
    }

    /** finalizeSpawn: the group's coat (its biome's for the first); all of a group but the first are babies. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        int variant = getRandomRabbitVariant(
            this.worldObj,
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posZ));
        if (groupData instanceof GroupData) {
            variant = ((GroupData) groupData).variant;
        } else {
            groupData = new GroupData(variant);
        }
        setVariant(variant);
        GroupData group = (GroupData) groupData;
        if (group.groupSize > 0 && this.worldObj.rand.nextFloat() <= BABY_SPAWN_CHANCE) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** checkRabbitSpawnRules: on rabbits_spawnable_on (grass, snow, sand), bright enough (more than 8). */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        Block below = this.worldObj.getBlock(x, y - 1, z);
        return matchesBlock(data().spawnable_on, below, this.worldObj.getBlockMetadata(x, y - 1, z))
            && this.worldObj.getFullBlockLightValue(x, y, z) > 8
            && this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    /** getBreedOffspring: either parent's coat, one time in 20 its biome's. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityRabbit offspring = new EntityRabbit(this.worldObj);
        int variant = getRandomRabbitVariant(
            this.worldObj,
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posZ));
        if (this.rand.nextInt(20) != 0) {
            if (partner instanceof EntityRabbit && this.rand.nextBoolean()) {
                variant = ((EntityRabbit) partner).getVariant();
            } else {
                variant = getVariant();
            }
        }
        offspring.setVariant(variant);
        return offspring;
    }

    // ------------------------------------------------------------------ fighting, sounds, drops

    /** Mob.doHurtTarget, with the evil one's attack sound. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        boolean hurt = this.ai.doHurtTarget(target);
        if (hurt && getVariant() == EVIL) {
            playSound(
                FutureOld.MOD_ID + ":entity.rabbit.attack",
                1.0F,
                (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
        }
        return hurt;
    }

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.rabbit.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.rabbit.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.rabbit.death";
    }

    /** No steps' sound (26.3's Rabbit plays none: it hops). */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    /** Drops hide, rabbit (cooked when burning) and sometimes a rabbit's foot. */
    @Override
    protected void dropFewItems(boolean killedByPlayer, int looting) {
        int hides = this.rand.nextInt(2) + Math.round(looting * this.rand.nextFloat());
        if (hides > 0) {
            entityDropItem(ModItems.stack("rabbit_hide", hides), 0.0F);
        }
        int meat = 1 + Math.round(looting * this.rand.nextFloat());
        entityDropItem(ModItems.stack(isBurning() ? "cooked_rabbit" : "rabbit", meat), 0.0F);
        float chance = looting > 0 ? 0.13F + 0.03F * (looting - 1) : 0.1F;
        if (killedByPlayer && this.rand.nextFloat() < chance) {
            entityDropItem(ModItems.stack("rabbit_foot", 1), 0.0F);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("CustomName", getGivenName());
        tag.setInteger("RabbitType", getVariant());
        tag.setInteger("MoreCarrotTicks", this.moreCarrotTicks);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setVariant(tag.hasKey("RabbitType") ? tag.getInteger("RabbitType") : BROWN);
        this.moreCarrotTicks = tag.getInteger("MoreCarrotTicks");
    }

    // ------------------------------------------------------------------ controls and goals

    /** RabbitJumpControl: a jump asked for starts a hop; whether it may jump is the AI step's. */
    private final class RabbitJumpControl extends JumpControl {

        private boolean canJump;

        RabbitJumpControl() {
            super(EntityRabbit.this.ai);
        }

        boolean wantJump() {
            return this.jump;
        }

        boolean canJump() {
            return this.canJump;
        }

        void setCanJump(boolean canJump) {
            this.canJump = canJump;
        }

        @Override
        public void tick() {
            if (this.jump) {
                startJumping();
                this.jump = false;
            }
        }
    }

    /** RabbitMoveControl: still on the ground unless hopping, else at the speed of its last hop; 1.5 in water. */
    private final class RabbitMoveControl extends MoveControl {

        private double nextJumpSpeed;

        RabbitMoveControl() {
            super(EntityRabbit.this.ai);
        }

        @Override
        public void tick() {
            if (this.mob.onGround && !EntityRabbit.this.ai.jumping && !EntityRabbit.this.jumpControl.wantJump()) {
                setSpeedModifier(0.0D);
            } else if (hasWanted() || this.operation == Operation.JUMPING) {
                setSpeedModifier(this.nextJumpSpeed);
            }
            super.tick();
        }

        @Override
        public void setWantedPosition(double x, double y, double z, double speedModifier) {
            if (this.mob.isInWater()) {
                speedModifier = 1.5D;
            }
            super.setWantedPosition(x, y, z, speedModifier);
            if (speedModifier > 0.0D) {
                this.nextJumpSpeed = speedModifier;
            }
        }
    }

    /** RabbitPanicGoal: running, its hops at the panic's speed. */
    private final class RabbitPanicGoal extends Goals.Panic {

        RabbitPanicGoal(double speedModifier) {
            super(EntityRabbit.this.ai, speedModifier);
        }

        @Override
        public void tick() {
            super.tick();
            setSpeedModifier(this.speedModifier);
        }
    }

    /** RabbitAvoidEntityGoal: not the evil one; at 2.2 walking and running. */
    private final class RabbitAvoidEntityGoal extends Goals.AvoidEntity {

        RabbitAvoidEntityGoal(Class<? extends EntityLivingBase> avoidClass, float maxDist) {
            super(EntityRabbit.this.ai, avoidClass, maxDist, FLEE_SPEED_MOD, FLEE_SPEED_MOD);
        }

        @Override
        public boolean canUse() {
            return getVariant() != EVIL && super.canUse();
        }
    }

    /** Goes to grown carrots within 16 and eats them a stage at a time. */
    private final class RaidGardenGoal extends Goals.MoveToBlock {

        private boolean wantsToRaid;
        private boolean canRaid;

        RaidGardenGoal() {
            super(EntityRabbit.this.ai, 0.7F, 16);
        }

        @Override
        public boolean canUse() {
            if (this.nextStartTick <= 0) {
                if (!EntityRabbit.this.worldObj.getGameRules()
                    .getGameRuleBooleanValue("mobGriefing")) {
                    return false;
                }
                this.canRaid = false;
                this.wantsToRaid = EntityRabbit.this.moreCarrotTicks <= 0;
            }
            return super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return this.canRaid && super.canContinueToUse();
        }

        @Override
        public void tick() {
            super.tick();
            EntityRabbit.this.ai.lookControl.setLookAt(
                this.blockPos[0] + 0.5D,
                this.blockPos[1] + 1,
                this.blockPos[2] + 0.5D,
                10.0F,
                getMaxHeadXRot());
            if (isReachedTarget()) {
                World world = EntityRabbit.this.worldObj;
                int x = this.blockPos[0];
                int y = this.blockPos[1] + 1;
                int z = this.blockPos[2];
                Block block = world.getBlock(x, y, z);
                if (this.canRaid && block instanceof BlockCarrot) {
                    int carrotAge = world.getBlockMetadata(x, y, z);
                    if (carrotAge == 0) {
                        // 26.3 sets air, then destroys what is no longer there: no drop
                        world.setBlock(x, y, z, Blocks.air, 0, 2);
                    } else {
                        world.setBlockMetadataWithNotify(x, y, z, carrotAge - 1, 2);
                        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, EntityRabbit.this);
                        world.playAuxSFX(2001, x, y, z, BreakData.of(block, carrotAge));
                    }
                    EntityRabbit.this.moreCarrotTicks = 40;
                }
                this.canRaid = false;
                this.nextStartTick = 10;
            }
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            Block b = world.getBlock(x, y, z);
            if (matchesBlock(data().supports_crops, b, world.getBlockMetadata(x, y, z)) && this.wantsToRaid
                && !this.canRaid) {
                Block above = world.getBlock(x, y + 1, z);
                if (above instanceof BlockCarrot && world.getBlockMetadata(x, y + 1, z) >= 7) {
                    this.canRaid = true;
                    return true;
                }
            }
            return false;
        }
    }
}
