package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.PathTypes;
import com.futureold.entity.ai.WalkNodeEvaluator;
import com.futureold.item.ItemWarpedFungusOnAStick;
import com.futureold.item.ModItems;
import com.google.gson.Gson;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Strider: walks on lava, gets cold off it, can be saddled and steered with a warped fungus on a stick. */
public class EntityStrider extends EntityModAnimal {

    private static final int DATA_BOOST_TIME = 16;
    private static final int DATA_SUFFOCATING = 17;
    private static final int DATA_SADDLE = 18;

    private static final UUID SUFFOCATING_MODIFIER_ID = UUID.fromString("9c8b7d64-3f0e-4c1a-8b2e-5a7f1d2c3e4b");
    /** SUFFOCATING_MODIFIER: -0.34 of the base (ADD_MULTIPLIED_BASE). */
    private static final AttributeModifier SUFFOCATING_MODIFIER = new AttributeModifier(
        SUFFOCATING_MODIFIER_ID,
        "suffocating",
        -0.34D,
        1).setSaved(false);
    private static final float SUFFOCATE_STEERING_MODIFIER = 0.35F;
    private static final float STEERING_MODIFIER = 0.55F;
    private static final float WIDTH = 0.9F;
    private static final float HEIGHT = 1.7F;
    private static final float BABY_WIDTH = 0.45F;
    private static final float BABY_HEIGHT = 0.85F;
    /** BABY_DIMENSIONS' passenger attachment. */
    private static final float BABY_PASSENGER = 0.65625F;

    private final Goals.Tempt temptGoal;
    private final Goals.Panic panicGoal;
    /** ItemBasedSteering (the server's; the time is DATA_BOOST_TIME). */
    private boolean boosting;
    private int boostTime;
    /** LivingEntity.noJumpDelay. */
    private int noJumpDelay;
    private float moveDist;
    private float nextStep = 1.0F;
    /** The jockey finalizeSpawn put on it, to get on once it is in the world. */
    private EntityLiving pendingJockey;

    public EntityStrider(World world) {
        super(world);
        setSize(WIDTH, HEIGHT);
        this.isImmuneToFire = true;
        this.stepHeight = 0.6F;
        this.preventEntitySpawning = true; // blocksBuilding
        this.ai.setPathfindingMalus(PathType.WATER, -1.0F);
        this.ai.setPathfindingMalus(PathType.LAVA, 0.0F);
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, 0.0F);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new StriderPathNavigation();
        // registerGoals
        this.panicGoal = new Goals.Panic(this.ai, 1.65D);
        this.temptGoal = new Goals.Tempt(this.ai, 1.4D, EntityStrider::isTemptItem, false);
        this.ai.goalSelector.addGoal(0, new FollowRiderTargetGoal());
        this.ai.goalSelector.addGoal(1, this.panicGoal);
        this.ai.goalSelector.addGoal(2, new Goals.Breed(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(3, this.temptGoal);
        this.ai.goalSelector.addGoal(4, new StriderGoToLavaGoal(1.0D));
        this.ai.goalSelector.addGoal(5, new Goals.FollowParent(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(7, new Goals.RandomStroll(this.ai, 1.0D, 60, true));
        this.ai.goalSelector.addGoal(8, new Goals.LookAtPlayer(this.ai, 8.0F));
        this.ai.goalSelector.addGoal(8, new Goals.RandomLookAround(this.ai));
        this.ai.goalSelector.addGoal(9, new Goals.LookAtPlayer(this.ai, EntityStrider.class, 8.0F, 0.02F));
    }

    public static void register(Object mod) {
        // clientTrackingRange 10
        EntityRegistry.registerModEntity(EntityStrider.class, "strider", 65, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_BOOST_TIME, 0);
        this.dataWatcher.addObject(DATA_SUFFOCATING, (byte) 0);
        this.dataWatcher.addObjectByDataType(DATA_SADDLE, 5);
    }

    /** createAttributes: Animal's (follow range 16), health 20 (LivingEntity's), speed 0.175. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.175D);
    }

    /** 0.9 by 1.7; a baby BABY_DIMENSIONS (0.45 by 0.85). */
    @Override
    public void setScaleForAge(boolean child) {
        float w = child ? BABY_WIDTH : WIDTH;
        float h = child ? BABY_HEIGHT : HEIGHT;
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

    /** The default 0.85 of its height; a baby's 0.4375. */
    @Override
    public float getEyeHeight() {
        return isChild() ? 0.4375F : this.height * 0.85F;
    }

    // ------------------------------------------------------------------ the strider's data

    public static final class Data {

        /** strider_food, strider_tempt_items (references). */
        public List<String> food = Collections.emptyList();
        public List<String> tempt = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityStrider.class.getResourceAsStream("/assets/futureold/striders.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("striders.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** isFood: strider_food. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    /** strider_tempt_items. */
    public static boolean isTemptItem(ItemStack stack) {
        return Refs.matchesAny(data().tempt, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    // ------------------------------------------------------------------ cold and saddle

    public boolean isSuffocating() {
        return this.dataWatcher.getWatchableObjectByte(DATA_SUFFOCATING) != 0;
    }

    /** setSuffocating: the flag, and the speed's modifier with it. */
    public void setSuffocating(boolean flag) {
        this.dataWatcher.updateObject(DATA_SUFFOCATING, (byte) (flag ? 1 : 0));
        IAttributeInstance attribute = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (flag) {
            if (attribute.getModifier(SUFFOCATING_MODIFIER_ID) == null) {
                attribute.applyModifier(SUFFOCATING_MODIFIER);
            }
        } else {
            attribute.removeModifier(SUFFOCATING_MODIFIER);
        }
    }

    public ItemStack getSaddle() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_SADDLE);
    }

    public boolean isSaddled() {
        return getSaddle() != null;
    }

    /** setItemSlot(SADDLE), with onEquipItem: its saddle sound (getEquipSound) and EQUIP (5) or UNEQUIP (4). */
    public void setSaddle(ItemStack stack) {
        ItemStack old = getSaddle();
        this.dataWatcher.updateObject(DATA_SADDLE, stack == null ? null : stack.copy());
        if (stack == null) {
            this.dataWatcher.setObjectWatched(DATA_SADDLE);
        }
        if (this.worldObj == null || this.worldObj.isRemote || this.ticksExisted == 0 || !this.addedToChunk
            || (old == null) == (stack == null)) {
            return;
        }
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, stack != null ? 5 : 4, this);
        if (stack != null) {
            playSound(sound("saddle"), 1.0F, 1.0F);
        }
    }

    /** canUseSlot(SADDLE): alive, grown. */
    public boolean canUseSaddleSlot() {
        return isEntityAlive() && !isChild();
    }

    // ------------------------------------------------------------------ lava

    /** canStandOnFluid: lava. */
    @Override
    public boolean standsOnLava() {
        return true;
    }

    /** How far over its feet the lava around it reaches, or 0. */
    public double lavaHeight() {
        AxisAlignedBB b = this.boundingBox;
        int x0 = MathHelper.floor_double(b.minX + 0.001D), x1 = MathHelper.ceiling_double_int(b.maxX - 0.001D);
        int y0 = MathHelper.floor_double(b.minY + 0.001D), y1 = MathHelper.ceiling_double_int(b.maxY - 0.001D);
        int z0 = MathHelper.floor_double(b.minZ + 0.001D), z1 = MathHelper.ceiling_double_int(b.maxZ - 0.001D);
        double height = 0.0D;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (!WalkNodeEvaluator.isLava(this.worldObj, x, y, z)) {
                        continue;
                    }
                    double top = y + lavaSurface(this.worldObj, x, y, z);
                    if (top >= b.minY + 0.001D) {
                        height = Math.max(top - (b.minY + 0.001D), height);
                    }
                }
            }
        }
        return height;
    }

    /** FluidState.getHeight of lava: full under more lava, else its level's (a source 8/9). */
    private static double lavaSurface(World world, int x, int y, int z) {
        if (WalkNodeEvaluator.isLava(world, x, y + 1, z)) {
            return 1.0D;
        }
        return 1.0D - BlockLiquid.getLiquidHeightPercent(world.getBlockMetadata(x, y, z));
    }

    /** isInLava: lava over its feet. */
    public boolean isInLava() {
        return this.ticksExisted > 0 && lavaHeight() > 0.0D;
    }

    /** Lets a strider stand on the top half of a still lava source. */
    public static void addCollision(World world, Entity entity, AxisAlignedBB box, List<AxisAlignedBB> list) {
        if (!(entity instanceof com.futureold.entity.ai.AiMob) || !((com.futureold.entity.ai.AiMob) entity).standsOnLava()) {
            return;
        }
        double feet = entity.boundingBox.minY;
        int x0 = MathHelper.floor_double(box.minX), x1 = MathHelper.floor_double(box.maxX + 1.0D);
        int y0 = MathHelper.floor_double(box.minY - 1.0D), y1 = MathHelper.floor_double(box.maxY + 1.0D);
        int z0 = MathHelper.floor_double(box.minZ), z1 = MathHelper.floor_double(box.maxZ + 1.0D);
        for (int x = x0; x < x1; x++) {
            for (int z = z0; z < z1; z++) {
                for (int y = y0; y < y1; y++) {
                    Block b = world.getBlock(x, y, z);
                    if (b.getMaterial() != Material.lava || !(b instanceof BlockLiquid)
                        || world.getBlockMetadata(x, y, z) != 0
                        || !(feet > y + 0.5D - 1.0E-5D)
                        || WalkNodeEvaluator.isLava(world, x, y + 1, z)) {
                        continue;
                    }
                    AxisAlignedBB shape = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.5D, z + 1);
                    if (shape.intersectsWith(box)) {
                        list.add(shape);
                    }
                }
            }
        }
    }

    /** getWalkTargetValue: lava 10; else nothing while in lava. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        if (WalkNodeEvaluator.isLava(this.worldObj, x, y, z)) {
            return 10.0F;
        }
        return isInLava() ? Float.NEGATIVE_INFINITY : 0.0F;
    }

    // ------------------------------------------------------------------ ticks

    /** Happy and retreat sounds, cold state, then the float. */
    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote) {
            if (this.pendingJockey != null) {
                EntityLiving jockey = this.pendingJockey;
                this.pendingJockey = null;
                jockey.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
                this.worldObj.spawnEntityInWorld(jockey);
                jockey.mountEntity(this);
            }
            if (this.temptGoal.isRunning() && this.rand.nextInt(140) == 0) {
                makeSound("happy");
            } else if (this.panicGoal.isRunning() && this.rand.nextInt(60) == 0) {
                makeSound("retreat");
            }
            int x = MathHelper.floor_double(this.posX);
            int z = MathHelper.floor_double(this.posZ);
            boolean inWarmBlocks = WalkNodeEvaluator.isLava(this.worldObj, x, MathHelper.floor_double(this.posY), z)
                || WalkNodeEvaluator.isLava(this.worldObj, x, MathHelper.floor_double(this.posY - 0.2D), z)
                || lavaHeight() > 0.0D;
            boolean onWarmStrider = this.ridingEntity instanceof EntityStrider
                && !((EntityStrider) this.ridingEntity).isSuffocating();
            setSuffocating(!inWarmBlocks && !onWarmStrider);
        }
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            floatStrider();
        }
    }

    /** Mob.makeSound: at its volume and voice pitch. */
    private void makeSound(String event) {
        playSound(sound(event), getSoundVolume(), getSoundPitch());
    }

    /** floatStrider: in lava, on its top it is on the ground, else half its motion and 0.05 up. */
    private void floatStrider() {
        if (!isInLava()) {
            return;
        }
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        if (this.boundingBox.minY > y + 0.5D - 1.0E-5D && !WalkNodeEvaluator.isLava(this.worldObj, x, y + 1, z)) {
            this.onGround = true;
        } else {
            this.motionX *= 0.5D;
            this.motionY = this.motionY * 0.5D + 0.05D;
            this.motionZ *= 0.5D;
        }
    }

    /** Hurt by water and rain, then the AI step and its jump. */
    @Override
    public void onLivingUpdate() {
        if (this.noJumpDelay > 0) {
            this.noJumpDelay--;
        }
        if (!this.worldObj.isRemote && isEntityAlive() && isInWaterOrRain()) {
            attackEntityFrom(DamageSource.drown, 1.0F);
        }
        super.onLivingUpdate();
    }

    @Override
    protected void updateAITasks() {
        super.updateAITasks();
        boolean jumping = this.isJumping;
        this.isJumping = false;
        if (!jumping) {
            this.noJumpDelay = 0;
            return;
        }
        boolean inLava = isInLava();
        double fluidHeight = inLava ? lavaHeight() : waterHeight();
        boolean inWaterAndHasFluidHeight = isInWater() && fluidHeight > 0.0D;
        double threshold = getEyeHeight() < 0.4F ? 0.0D : 0.4D;
        if (inWaterAndHasFluidHeight && (!this.onGround || fluidHeight > threshold)) {
            this.motionY += 0.04F;
        } else if (inLava && (!this.onGround || fluidHeight > threshold)) {
            this.motionY += 0.04F;
        } else if ((this.onGround || inWaterAndHasFluidHeight && fluidHeight <= threshold) && this.noJumpDelay == 0) {
            jump();
            this.noJumpDelay = 10;
        }
    }

    /** isInWaterOrRain: in water, or rain where it is or at its top. */
    private boolean isInWaterOrRain() {
        if (isInWater()) {
            return true;
        }
        int x = MathHelper.floor_double(this.posX);
        int z = MathHelper.floor_double(this.posZ);
        return this.worldObj.canLightningStrikeAt(x, MathHelper.floor_double(this.posY), z)
            || this.worldObj.canLightningStrikeAt(x, MathHelper.floor_double(this.boundingBox.maxY), z);
    }

    /** getFluidHeight(WATER), as lavaHeight's. */
    private double waterHeight() {
        AxisAlignedBB b = this.boundingBox;
        int x0 = MathHelper.floor_double(b.minX + 0.001D), x1 = MathHelper.ceiling_double_int(b.maxX - 0.001D);
        int y0 = MathHelper.floor_double(b.minY + 0.001D), y1 = MathHelper.ceiling_double_int(b.maxY - 0.001D);
        int z0 = MathHelper.floor_double(b.minZ + 0.001D), z1 = MathHelper.ceiling_double_int(b.maxZ - 0.001D);
        double height = 0.0D;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (this.worldObj.getBlock(x, y, z)
                        .getMaterial() != Material.water) {
                        continue;
                    }
                    double top = y + (this.worldObj.getBlock(x, y + 1, z)
                        .getMaterial() == Material.water ? 1.0D
                            : 1.0D - BlockLiquid.getLiquidHeightPercent(this.worldObj.getBlockMetadata(x, y, z)));
                    if (top >= b.minY + 0.001D) {
                        height = Math.max(top - (b.minY + 0.001D), height);
                    }
                }
            }
        }
        return height;
    }

    /** checkFallDamage: none in lava. */
    @Override
    protected void updateFallState(double distance, boolean onGround) {
        if (isInLava()) {
            this.fallDistance = 0.0F;
            return;
        }
        super.updateFallState(distance, onGround);
    }

    /** isOnFire: never drawn burning (fire immune). */
    @Override
    public boolean isBurning() {
        return false;
    }

    // ------------------------------------------------------------------ movement

    /** Moves on the server: steered by a player, on lava, or 1.7.10's way. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateLimbs();
            return;
        }
        EntityLivingBase controller = getControllingPassenger();
        boolean ridden = controller instanceof EntityPlayer && isEntityAlive();
        this.stepHeight = ridden ? 1.0F : 0.6F;
        if (ridden) {
            tickRidden((EntityPlayer) controller);
            float speed = getRiddenSpeed();
            setAIMoveSpeed(speed);
            this.jumpMovementFactor = speed * 0.1F;
            strafe = 0.0F;
            forward = 1.0F;
        } else {
            this.jumpMovementFactor = 0.02F;
        }
        double x0 = this.posX;
        double y0 = this.posY;
        double z0 = this.posZ;
        // not 26.3's: it moves only where its rider fits (its box up to the rider's top while it moves)
        double riderTop = riderTop();
        if (riderTop > this.height) {
            this.boundingBox.maxY = this.boundingBox.minY + riderTop;
        }
        try {
            if (WalkNodeEvaluator.isLava(
                this.worldObj,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ))) {
                travelInAir(strafe, forward);
            } else {
                super.moveEntityWithHeading(strafe, forward);
            }
        } finally {
            this.boundingBox.maxY = this.boundingBox.minY + this.height;
        }
        movementEmission(this.posX - x0, this.posY - y0, this.posZ - z0);
    }

    /** How far over its feet its rider's top is (updateRiderPosition's place), 0 without one. */
    private double riderTop() {
        Entity rider = this.riddenByEntity;
        if (rider == null) {
            return 0.0D;
        }
        double feet = rider instanceof EntityPlayer ? passengerY() - 0.6D
            : passengerY() + EntityModBoat.ridingOffset(rider);
        return feet + rider.height;
    }

    /** Ground and air movement with block friction and gravity. */
    private void travelInAir(float strafe, float forward) {
        float blockFriction = this.onGround ? this.worldObj.getBlock(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.boundingBox.minY - 0.5000001D),
            MathHelper.floor_double(this.posZ)).slipperiness : 1.0F;
        float friction = blockFriction * 0.91F;
        float speed = this.onGround ? getAIMoveSpeed() * (0.21600002F / (blockFriction * blockFriction * blockFriction))
            : this.jumpMovementFactor;
        moveFlying(strafe, forward, speed);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        this.motionY -= Levitation.gravity(this, 0.08D);
        this.motionX *= friction;
        this.motionY *= 0.98D;
        this.motionZ *= friction;
    }

    /** calculateEntityAnimation(false): stopped while riding (a baby on its parent). */
    private void updateLimbs() {
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float target = this.ridingEntity == null && isEntityAlive()
            ? Math.min(MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F, 1.0F)
            : 0.0F;
        if (this.ridingEntity != null) {
            this.limbSwingAmount = 0.0F;
            this.prevLimbSwingAmount = 0.0F;
            return;
        }
        this.limbSwingAmount += (target - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** tickRidden: turned to the rider's look (half its pitch), body and head too; the boost goes on. */
    private void tickRidden(EntityPlayer controller) {
        this.rotationYaw = controller.rotationYaw % 360.0F;
        this.rotationPitch = controller.rotationPitch * 0.5F % 360.0F;
        this.prevRotationYaw = this.renderYawOffset = this.rotationYawHead = this.rotationYaw;
        if (this.boosting && this.boostTime++ > boostTimeTotal()) {
            this.boosting = false;
            this.dataWatcher.updateObject(DATA_BOOST_TIME, 0);
        }
    }

    /** getRiddenSpeed: its speed times 0.55 (0.35 cold) and the boost's. */
    private float getRiddenSpeed() {
        return (float) (this.ai.movementSpeed()
            * (isSuffocating() ? SUFFOCATE_STEERING_MODIFIER : STEERING_MODIFIER)
            * boostFactor());
    }

    private int boostTimeTotal() {
        return this.dataWatcher.getWatchableObjectInt(DATA_BOOST_TIME);
    }

    /** ItemBasedSteering.boostFactor: up to 2.15 at the half of the boost. */
    private float boostFactor() {
        return this.boosting ? 1.0F + 1.15F * MathHelper.sin((float) this.boostTime / boostTimeTotal() * (float) Math.PI)
            : 1.0F;
    }

    /** boost (ItemSteerable): not while boosting; 140 to 700 ticks of it. */
    public boolean boost() {
        if (this.boosting) {
            return false;
        }
        this.boosting = true;
        this.boostTime = 0;
        this.dataWatcher.updateObject(DATA_BOOST_TIME, this.rand.nextInt(561) + 140);
        return true;
    }

    /** No 1.7.10 steps: their sounds are movementEmission's. */
    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    /** Step and swim sounds by distance walked. */
    private void movementEmission(double dx, double dy, double dz) {
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz) * 0.6F;
        this.moveDist += horizontal;
        this.distanceWalkedModified += horizontal;
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY - 0.2D - this.yOffset);
        int z = MathHelper.floor_double(this.posZ);
        if (this.moveDist > this.nextStep && this.worldObj.getBlock(x, y, z)
            .getMaterial() != Material.air) {
            if (this.onGround) {
                this.nextStep = this.moveDist + 0.6F;
                playSound(sound(isInLava() ? "step_lava" : "step"), 1.0F, 1.0F);
            } else if (isInWater()) {
                this.nextStep = this.moveDist + 0.6F;
                float volume = Math.min(
                    1.0F,
                    (float) Math.sqrt(
                        this.motionX * this.motionX * 0.2D + this.motionY * this.motionY
                            + this.motionZ * this.motionZ * 0.2D) * 0.35F);
                playSound(getSwimSound(), volume, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.4F);
            }
        }
    }

    // ------------------------------------------------------------------ passengers

    /** The player holding a warped fungus on a stick steers it, or a mob of the port. */
    @Override
    public EntityLivingBase getControllingPassenger() {
        Entity first = this.riddenByEntity;
        if (isSaddled() && first instanceof EntityPlayer && isHoldingStick((EntityPlayer) first)) {
            return (EntityPlayer) first;
        }
        if (first instanceof EntityLiving && first instanceof com.futureold.entity.ai.AiMob
            && !(first instanceof EntitySlime) && !(first instanceof EntitySulfurCube)) {
            return (EntityLiving) first;
        }
        return null;
    }

    @Override
    public boolean noController() {
        return !(getControllingPassenger() instanceof EntityLiving);
    }

    /** Player.isHolding(WARPED_FUNGUS_ON_A_STICK): in either hand. */
    private static boolean isHoldingStick(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (held != null && held.getItem() instanceof ItemWarpedFungusOnAStick) {
            return true;
        }
        ItemStack off = com.grihail.modernposes.api.ModernHands.getOffhand(player);
        return off != null && off.getItem() instanceof ItemWarpedFungusOnAStick;
    }

    /** canAddPassenger: none on it, its eyes not in lava. */
    public boolean canAddPassenger() {
        return this.riddenByEntity == null && !isInsideOfMaterial(Material.lava);
    }

    /** Rider height, bobbing with its walk on the client. */
    private double passengerY() {
        double y = isChild() ? BABY_PASSENGER : this.height;
        if (this.worldObj.isRemote) {
            float animSpeed = Math.min(0.25F, this.limbSwingAmount);
            float offset = 0.12F * MathHelper.cos(this.limbSwing * 1.5F) * 2.0F * animSpeed;
            y += offset * (isChild() ? 0.5F : 1.0F);
        }
        return y;
    }

    /** positionRider: a player's feet 0.6 under its place (its vehicle attachment), a mob's at its riding offset. */
    @Override
    public void updateRiderPosition() {
        Entity rider = this.riddenByEntity;
        if (rider == null) {
            return;
        }
        double base = this.posY - this.yOffset + passengerY();
        double y = rider instanceof EntityPlayer ? base - 0.6D + 0.5D + rider.getYOffset()
            : base + EntityModBoat.ridingOffset(rider) + rider.yOffset;
        rider.setPosition(this.posX, y, this.posZ);
    }

    @Override
    public double getMountedYOffset() {
        return passengerY() - 0.6D + 0.5D;
    }

    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    /** Where a rider gets off: beside it toward its look, not into lava, else on top. */
    public double[] dismountLocation(EntityLivingBase passenger) {
        float[] angles = { 0.0F, -22.5F, 22.5F, -45.0F, 45.0F };
        Set<List<Integer>> targets = new LinkedHashSet<>();
        double colliderTop = this.boundingBox.maxY;
        double colliderBottom = this.boundingBox.minY - 0.5D;
        for (float a : angles) {
            double[] d = escapeVector(passenger.width, passenger.rotationYaw + a);
            int bx = MathHelper.floor_double(this.posX + d[0]);
            int bz = MathHelper.floor_double(this.posZ + d[1]);
            int by = MathHelper.floor_double(colliderTop);
            for (double y = colliderTop; y > colliderBottom; y--) {
                List<Integer> p = new ArrayList<>(3);
                p.add(bx);
                p.add(by);
                p.add(bz);
                targets.add(p);
                by--;
            }
        }
        float[] heights = passenger instanceof EntityPlayer ? new float[] { 1.8F, 1.5F, 0.6F }
            : new float[] { passenger.height };
        for (List<Integer> p : targets) {
            int x = p.get(0), y = p.get(1), z = p.get(2);
            if (WalkNodeEvaluator.isLava(this.worldObj, x, y, z)) {
                continue;
            }
            double floor = blockFloorHeight(x, y, z);
            if (Double.isInfinite(floor) || floor >= 1.0D) {
                continue;
            }
            double lx = x + 0.5D, ly = y + floor, lz = z + 0.5D;
            double w = passenger.width / 2.0D;
            for (float h : heights) {
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(lx - w, ly, lz - w, lx + w, ly + h, lz + w);
                if (this.worldObj.func_147461_a(box)
                    .isEmpty()) {
                    return new double[] { lx, ly, lz };
                }
            }
        }
        return new double[] { this.posX, this.boundingBox.maxY, this.posZ };
    }

    /** Entity.getCollisionHorizontalEscapeVector: out of both boxes the way of the direction. */
    private double[] escapeVector(double collidingWidth, float directionDegrees) {
        double distance = (this.width + collidingWidth + 1.0E-5F) / 2.0D;
        float sin = -MathHelper.sin(directionDegrees * (float) (Math.PI / 180.0D));
        float cos = MathHelper.cos(directionDegrees * (float) (Math.PI / 180.0D));
        float scale = Math.max(Math.abs(sin), Math.abs(cos));
        return new double[] { sin * distance / scale, cos * distance / scale };
    }

    /** BlockGetter.getBlockFloorHeight: the top of the block's collision there, or of the one under less 1. */
    private double blockFloorHeight(int x, int y, int z) {
        double top = WalkNodeEvaluator.collisionTop(this.worldObj, x, y, z);
        if (!Double.isNaN(top)) {
            return top - y;
        }
        double below = WalkNodeEvaluator.collisionTop(this.worldObj, x, y - 1, z);
        return !Double.isNaN(below) && below - (y - 1) >= 1.0D ? below - (y - 1) - 1.0D : Double.NEGATIVE_INFINITY;
    }

    // ------------------------------------------------------------------ interaction

    /** Shears take the saddle; else the player gets on, feeds it or saddles it. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && stack.getItem() == Items.name_tag) {
            return false;
        }
        if (stack != null && stack.getItem() == Items.shears && this.riddenByEntity == null && !player.isSneaking()
            && isSaddled()) {
            if (!this.worldObj.isRemote) {
                ItemStack saddle = getSaddle().copy();
                stack.damageItem(1, player);
                setSaddle(null);
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                entityDropItem(saddle, this.height);
                playSound(FutureOld.MOD_ID + ":item.saddle.unequip", 1.0F, 1.0F);
            }
            return true;
        }
        boolean hasFood = stack != null && isFood(stack);
        if (!hasFood && isSaddled() && this.riddenByEntity == null && !player.isSneaking()) {
            if (!this.worldObj.isRemote && canAddPassenger()) {
                player.mountEntity(this);
            }
            return true;
        }
        boolean consumed = super.interact(player);
        if (!consumed) {
            if (stack != null && stack.getItem() == Items.saddle && !isSaddled() && canUseSaddleSlot()) {
                if (!this.worldObj.isRemote) {
                    ItemStack one = stack.copy();
                    one.stackSize = 1;
                    usePlayerItem(player, stack);
                    setSaddle(one);
                }
                return true;
            }
            return false;
        }
        if (hasFood && !this.worldObj.isRemote) {
            playSound(sound("eat"), 1.0F, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
        }
        return true;
    }

    /** getBreedOffspring: a strider. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityStrider(this.worldObj);
    }

    // ------------------------------------------------------------------ spawning

    /** Spawns a baby, a saddled strider ridden by a zombified piglin, or one carrying a baby strider. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        if (isChild()) {
            return super.onSpawnWithEgg(groupData);
        }
        if (this.rand.nextInt(30) == 0 && this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL) {
            EntityPigZombie jockey = new EntityPigZombie(this.worldObj);
            jockey.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
            jockey.onSpawnWithEgg(null);
            if (jockey.ridingEntity != null) {
                // 1.7.10's chicken jockey of a baby zombie (ZombieGroupData's canSpawnJockey is false)
                jockey.mountEntity(null);
            }
            jockey.setCurrentItemOrArmor(0, ModItems.stack("warped_fungus_on_a_stick", 1));
            jockey.func_110163_bv();
            this.pendingJockey = jockey;
            setSaddle(new ItemStack(Items.saddle));
        } else if (this.rand.nextInt(10) == 0) {
            EntityStrider jockey = new EntityStrider(this.worldObj);
            jockey.setGrowingAge(-24000);
            jockey.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
            jockey.onSpawnWithEgg(null);
            this.pendingJockey = jockey;
        }
        return super.onSpawnWithEgg(null);
    }

    /** Spawns over lava with air above and nothing in its place. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        do {
            y++;
        } while (WalkNodeEvaluator.isLava(this.worldObj, x, y, z));
        return this.worldObj.isAirBlock(x, y, z) && this.worldObj.checkNoEntityCollision(this.boundingBox);
    }

    // ------------------------------------------------------------------ sounds, drops, saving

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.strider." + event;
    }

    /** getAmbientSound: none while panicking or tempted. */
    @Override
    protected String getLivingSound() {
        return !this.panicGoal.isRunning() && !this.temptGoal.isRunning() ? sound("ambient") : null;
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    /** The loot table: 2 to 5 string, 0 to 1 more a level of looting (babies none: 1.7.10's). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int string = 2 + this.rand.nextInt(4) + Math.round(looting * this.rand.nextFloat());
        entityDropItem(new ItemStack(Items.string, string), 0.0F);
    }

    /** Its saddle drops (guaranteed). */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        if (!this.worldObj.isRemote && getSaddle() != null) {
            entityDropItem(getSaddle().copy(), 0.0F);
            setSaddle(null);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        // Mob's equipment: "equipment" {saddle}
        NBTTagCompound equipment = new NBTTagCompound();
        if (getSaddle() != null) {
            equipment.setTag("saddle", getSaddle().writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("equipment", equipment);
        // ItemBasedSteering.save: "item_based_steering"
        NBTTagCompound steering = new NBTTagCompound();
        steering.setBoolean("boosting", this.boosting);
        steering.setInteger("boost_time", this.boostTime);
        steering.setInteger("boost_time_total", boostTimeTotal());
        tag.setTag("item_based_steering", steering);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        setSaddle(equipment.hasKey("saddle") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("saddle")) : null);
        // ItemBasedSteering.load: no total unless boosting
        NBTTagCompound steering = tag.getCompoundTag("item_based_steering");
        this.boosting = steering.getBoolean("boosting");
        this.boostTime = steering.getInteger("boost_time");
        this.dataWatcher.updateObject(DATA_BOOST_TIME, this.boosting ? steering.getInteger("boost_time_total") : 0);
    }

    // ------------------------------------------------------------------ goals and navigation

    /** StriderPathNavigation: lava is a place to stand too. */
    private final class StriderPathNavigation extends GroundPathNavigation {

        StriderPathNavigation() {
            super(EntityStrider.this.ai);
        }

        @Override
        public boolean isStableDestination(int x, int y, int z) {
            return WalkNodeEvaluator.isLava(this.level, x, y, z) || super.isStableDestination(x, y, z);
        }
    }

    /** StriderGoToLavaGoal: out of lava, to lava within 8 (2 up and down) under air, the lava itself its target. */
    private final class StriderGoToLavaGoal extends Goals.MoveToBlock {

        StriderGoToLavaGoal(double speedModifier) {
            super(EntityStrider.this.ai, speedModifier, 8, 2);
        }

        @Override
        protected int[] getMoveToTarget() {
            return this.blockPos;
        }

        @Override
        public boolean canContinueToUse() {
            return !isInLava() && isValidTarget(this.mob.worldObj, this.blockPos[0], this.blockPos[1], this.blockPos[2]);
        }

        @Override
        public boolean canUse() {
            return !isInLava() && super.canUse();
        }

        @Override
        public boolean shouldRecalculatePath() {
            return this.tryTicks % 20 == 0;
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            return WalkNodeEvaluator.isLava(world, x, y, z) && PathTypes.pathfindableOnLand(world, x, y + 1, z);
        }
    }

    /** Walks toward what the zombified piglin riding it is angry at. */
    private final class FollowRiderTargetGoal extends Goal {

        private int ticksUntilNextPathRecalculation;

        FollowRiderTargetGoal() {
            setFlags(MOVE);
        }

        private Entity target() {
            Entity rider = EntityStrider.this.riddenByEntity;
            if (!(rider instanceof EntityCreature) || rider instanceof com.futureold.entity.ai.AiMob
                || rider instanceof EntityMagmaCube) {
                return null;
            }
            Entity t = ((EntityCreature) rider).getEntityToAttack();
            return t != null && t.isEntityAlive() ? t : null;
        }

        @Override
        public boolean canUse() {
            return target() != null;
        }

        @Override
        public void start() {
            this.ticksUntilNextPathRecalculation = 0;
        }

        @Override
        public void stop() {
            EntityStrider.this.ai.navigation.stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            Entity t = target();
            if (t == null) {
                return;
            }
            if (--this.ticksUntilNextPathRecalculation <= 0) {
                this.ticksUntilNextPathRecalculation = 4 + EntityStrider.this.rand.nextInt(7);
                EntityStrider.this.ai.navigation.moveTo(t, 1.0D);
            }
        }
    }

    // ------------------------------------------------------------------ dispensers

    /** The dispenser's saddle: onto a grown strider before it without one; else what it did before. */
    public static void registerDispensing() {
        IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(Items.saddle);
        BlockDispenser.dispenseBehaviorRegistry.putObject(Items.saddle, new Dispense(old));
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
                .getEntitiesWithinAABB(EntityStrider.class, box)) {
                EntityStrider strider = (EntityStrider) o;
                if (!strider.canUseSaddleSlot() || strider.isSaddled()) {
                    continue;
                }
                strider.setSaddle(stack.splitStack(1));
                strider.func_110163_bv();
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
}
