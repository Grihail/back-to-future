package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockStem;
import net.minecraft.block.IGrowable;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.futureold.FutureOld;
import com.futureold.block.BlockBeehive;
import com.futureold.block.ModBlocks;
import com.futureold.compat.Waterlog;
import com.futureold.content.Refs;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.FlyingPathNavigation;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

/**
 * The bee, as 26.3's Bee: it flies (gravity off once it moved), looks for flowers (bee_attractive) within 5,
 * pollinates one for 20 s and takes the nectar home to its hive or nest within 48 (found within 20), where it stays
 * 2 min (30 s without nectar), at night and in the rain; with nectar it grows the crops it flies over. Hurt, it and
 * the bees about grow angry at whoever did it for 20 to 39 s and sting (poison in normal and hard); a bee that stung
 * dies within a minute. Flowers (bee_food) tempt and breed it.
 */
public class EntityBee extends EntityAnimal implements AiMob {

    private static final int FLAG_ROLL = 2;
    private static final int FLAG_HAS_STUNG = 4;
    private static final int FLAG_HAS_NECTAR = 8;
    /** The client's isAngry (26.3 sends the anger's end time; 1.7.10's watcher has no long). */
    private static final int FLAG_ANGRY = 16;
    /** The client's noGravity, for its own steps between the server's. */
    private static final int FLAG_NO_GRAVITY = 32;
    private static final int DATA_FLAGS = 16;
    public static final int TICKS_PER_FLAP = MathHelper.ceiling_float_int(1.4959966F);
    private static final int TOO_FAR_DISTANCE = 48;

    private final MobAi ai;
    private long angerEndTime = -1L;
    private UUID persistentAngerTarget;
    private float rollAmount;
    private float rollAmountO;
    private int timeSinceSting;
    private int ticksWithoutNectarSinceExitingHive;
    private int stayOutOfHiveCountdown;
    private int numCropsGrownSincePollination;
    private int remainingCooldownBeforeLocatingNewHive;
    private int remainingCooldownBeforeLocatingNewFlower;
    private ChunkCoordinates savedFlowerPos;
    private ChunkCoordinates hivePos;
    private final PollinateGoal beePollinateGoal;
    private final GoToHiveGoal goToHiveGoal;
    private final GoToKnownFlowerGoal goToKnownFlowerGoal;
    private int underWaterTicks;
    private int forcedAge;
    private int forcedAgeTimer;

    public EntityBee(World world) {
        super(world);
        setSize(0.55F, 0.5F);
        this.remainingCooldownBeforeLocatingNewFlower = 20 + this.rand.nextInt(41);
        this.ai = new MobAi(this);
        this.ai.flyingSpeed = 0.6F;
        this.ai.moveControl = new MoveControl.Flying(this.ai, 20, true);
        this.ai.lookControl = new BeeLookControl();
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.ai.setPathfindingMalus(PathType.WATER, -1.0F);
        this.ai.setPathfindingMalus(PathType.WATER_BORDER, 16.0F);
        this.ai.setPathfindingMalus(PathType.COCOA, -1.0F);
        this.ai.setPathfindingMalus(PathType.FENCE, -1.0F);
        // createNavigation: no doors, not floating, paths of 48
        this.ai.navigation = new BeeNavigation();
        this.ai.navigation.setCanOpenDoors(false);
        this.ai.navigation.setCanFloat(false);
        this.ai.navigation.setRequiredPathLength(48.0F);
        // registerGoals
        this.beePollinateGoal = new PollinateGoal();
        this.goToHiveGoal = new GoToHiveGoal();
        this.goToKnownFlowerGoal = new GoToKnownFlowerGoal();
        this.ai.goalSelector.addGoal(0, new AttackGoal());
        this.ai.goalSelector.addGoal(1, new EnterHiveGoal());
        this.ai.goalSelector.addGoal(2, new Goals.Breed(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(3, new Goals.Tempt(this.ai, 1.25D, EntityBee::isFood));
        this.ai.goalSelector.addGoal(3, new ValidateHiveGoal());
        this.ai.goalSelector.addGoal(3, new ValidateFlowerGoal());
        this.ai.goalSelector.addGoal(4, this.beePollinateGoal);
        this.ai.goalSelector.addGoal(5, new Goals.FollowParent(this.ai, 1.25D));
        this.ai.goalSelector.addGoal(5, new LocateHiveGoal());
        this.ai.goalSelector.addGoal(5, this.goToHiveGoal);
        this.ai.goalSelector.addGoal(6, this.goToKnownFlowerGoal);
        this.ai.goalSelector.addGoal(7, new GrowCropGoal());
        this.ai.goalSelector.addGoal(8, new WanderGoal());
        this.ai.goalSelector.addGoal(9, new Goals.Float(this.ai));
        this.ai.targetSelector.addGoal(1, new HurtByOtherGoal().setAlertOthers());
        this.ai.targetSelector.addGoal(2, new BecomeAngryTargetGoal());
        // 3: ResetUniversalAngerTargetGoal, which only runs with universal anger (off in 26.3, absent in 1.7.10)
    }

    public static void register(Object mod) {
        cpw.mods.fml.common.registry.EntityRegistry.registerModEntity(EntityBee.class, "bee", 5, mod, 128, 3, true);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_FLAGS, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3F);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** Air is worth 10 to a random position, anything else 0. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return this.worldObj.isAirBlock(x, y, z) ? 10.0F : 0.0F;
    }

    @Override
    public float getEyeHeight() {
        return 0.3F * (isChild() ? 0.5F : 1.0F);
    }

    // ------------------------------------------------------------------ the bee's data

    public static final class Data {

        /** Blocks that draw bees (bee_attractive), food items (bee_food), crops they grow (bee_growables). */
        public List<String> attractive = Collections.emptyList();
        public List<String> food = Collections.emptyList();
        public List<String> growables = Collections.emptyList();
        /** The flowers tag, which makes trees grow with bees. */
        public List<String> flowers = Collections.emptyList();
        /** References to the honeycomb and the honey bottle (the hive's harvest). */
        public String honeycomb;
        public String honey_bottle;
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityBee.class.getResourceAsStream("/assets/futureold/bees.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("bees.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** bee_food: flowers. */
    public static boolean isFood(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        for (String ref : data().food) {
            ItemStack s = Refs.stack(ref, 1);
            if (s != null && s.getItem() == stack.getItem()
                && (s.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE
                    || s.getItemDamage() == stack.getItemDamage())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    /** Bee.attractsBees: a block of bee_attractive, not waterlogged; of a sunflower only the upper half. */
    public static boolean attractsBees(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockDoublePlant) {
            int meta = world.getBlockMetadata(x, y, z);
            boolean upper = (meta & 8) != 0;
            int type = ((BlockDoublePlant) b).func_149885_e(world, x, y, z);
            for (String ref : data().attractive) {
                if (Refs.matches(ref, b, type)) {
                    return type != 0 || upper;
                }
            }
            return false;
        }
        if (!ModBlocks.isAnyBlock(data().attractive, world, x, y, z)) {
            return false;
        }
        return !(Waterlog.LOADED && Waterlog.isWaterlogged(world, x, y, z));
    }

    // ------------------------------------------------------------------ flags

    private boolean getBeeFlag(int flag) {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & flag) != 0;
    }

    private void setBeeFlag(int flag, boolean value) {
        byte b = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        this.dataWatcher.updateObject(DATA_FLAGS, (byte) (value ? b | flag : b & ~flag));
    }

    public boolean hasNectar() {
        return getBeeFlag(FLAG_HAS_NECTAR);
    }

    private void setHasNectar(boolean hasNectar) {
        if (hasNectar) {
            this.ticksWithoutNectarSinceExitingHive = 0;
        }
        setBeeFlag(FLAG_HAS_NECTAR, hasNectar);
    }

    public boolean hasStung() {
        return getBeeFlag(FLAG_HAS_STUNG);
    }

    private void setHasStung(boolean hasStung) {
        setBeeFlag(FLAG_HAS_STUNG, hasStung);
    }

    private boolean isRolling() {
        return getBeeFlag(FLAG_ROLL);
    }

    // ------------------------------------------------------------------ anger (NeutralMob)

    public boolean isAngry() {
        if (this.worldObj.isRemote) {
            return getBeeFlag(FLAG_ANGRY);
        }
        return this.angerEndTime > 0L && this.angerEndTime - this.worldObj.getTotalWorldTime() > 0L;
    }

    private void startPersistentAngerTimer() {
        // TimeUtil.rangeOfSeconds(20, 39)
        this.angerEndTime = this.worldObj.getTotalWorldTime() + 400 + this.rand.nextInt(381);
    }

    /** The entity the anger's UUID names, found once (EntityReference keeps it the same way). */
    private EntityLivingBase angerTargetEntity;

    private EntityLivingBase angerTarget() {
        if (this.persistentAngerTarget == null) {
            return null;
        }
        EntityLivingBase e = this.angerTargetEntity;
        if (e != null && !e.isDead
            && e.worldObj == this.worldObj
            && this.persistentAngerTarget.equals(e.getUniqueID())) {
            return e;
        }
        this.angerTargetEntity = null;
        for (Object o : this.worldObj.loadedEntityList) {
            if (o instanceof EntityLivingBase && this.persistentAngerTarget.equals(((Entity) o).getUniqueID())) {
                this.angerTargetEntity = (EntityLivingBase) o;
                break;
            }
        }
        return this.angerTargetEntity;
    }

    private static boolean isValidPlayerTarget(EntityLivingBase target) {
        return target instanceof EntityPlayer && !((EntityPlayer) target).capabilities.disableDamage
            && target.worldObj.difficultySetting != EnumDifficulty.PEACEFUL;
    }

    public boolean isAngryAt(EntityLivingBase entity) {
        return Goals.canAttack(entity) && this.persistentAngerTarget != null
            && this.persistentAngerTarget.equals(entity.getUniqueID());
    }

    public void stopBeingAngry() {
        setRevengeTarget(null);
        this.persistentAngerTarget = null;
        this.ai.setTarget(null);
        this.angerEndTime = -1L;
    }

    /** NeutralMob.updatePersistentAnger (a bee does not stay angry just for having a target). */
    private void updatePersistentAnger() {
        EntityLivingBase previousTarget = getAttackTarget();
        if (previousTarget != null && previousTarget.getHealth() <= 0.0F
            && this.persistentAngerTarget != null
            && this.persistentAngerTarget.equals(previousTarget.getUniqueID())
            && previousTarget instanceof EntityLiving) {
            stopBeingAngry();
            return;
        }
        EntityLivingBase target = this.ai.getTarget();
        if (target != null) {
            boolean newTarget = this.persistentAngerTarget == null
                || !this.persistentAngerTarget.equals(target.getUniqueID());
            if (newTarget) {
                this.persistentAngerTarget = target.getUniqueID();
                startPersistentAngerTimer();
            }
        }
        if (this.persistentAngerTarget != null && !isAngry()) {
            stopBeingAngry();
        }
        EntityLivingBase angry = angerTarget();
        if (angry instanceof EntityPlayer && (((EntityPlayer) angry).capabilities.isCreativeMode
            || this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL)) {
            stopBeingAngry();
        }
    }

    // ------------------------------------------------------------------ the sting

    /** doHurtTarget: a sting (2), the stinger left in, poison (10 s in normal, 18 in hard); then it has stung. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        DamageSource source = new EntityDamageSource("sting", this);
        boolean wasHurt = target.attackEntityFrom(
            source,
            (int) getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue());
        if (wasHurt) {
            if (target instanceof EntityLivingBase) {
                EnchantmentHelper.func_151384_a((EntityLivingBase) target, this);
            }
            EnchantmentHelper.func_151385_b(this, target);
            if (target instanceof EntityLivingBase) {
                EntityLivingBase living = (EntityLivingBase) target;
                if (living instanceof EntityPlayer) {
                    Stingers.add((EntityPlayer) living);
                }
                int poisonTime = 0;
                if (this.worldObj.difficultySetting == EnumDifficulty.NORMAL) {
                    poisonTime = 10;
                } else if (this.worldObj.difficultySetting == EnumDifficulty.HARD) {
                    poisonTime = 18;
                }
                if (poisonTime > 0) {
                    living.addPotionEffect(new PotionEffect(Potion.poison.id, poisonTime * 20, 0));
                }
            }
            setHasStung(true);
            stopBeingAngry();
            playSound(FutureOld.MOD_ID + ":entity.bee.sting", 1.0F, 1.0F);
        }
        return wasHurt;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote && hasNectar()
            && this.numCropsGrownSincePollination < 10
            && this.rand.nextFloat() < 0.05F) {
            for (int i = 0; i < this.rand.nextInt(2) + 1; i++) {
                FutureOld.proxy.nectar(
                    this.worldObj,
                    this.posX - 0.3D + this.worldObj.rand.nextDouble() * 0.6D,
                    this.boundingBox.minY + this.height * 0.5D,
                    this.posZ - 0.3D + this.worldObj.rand.nextDouble() * 0.6D);
            }
        }
        this.rollAmountO = this.rollAmount;
        if (isRolling()) {
            this.rollAmount = Math.min(1.0F, this.rollAmount + 0.2F);
        } else {
            this.rollAmount = Math.max(0.0F, this.rollAmount - 0.24F);
        }
    }

    public float getRollAmount(float partial) {
        return this.rollAmountO + partial * (this.rollAmount - this.rollAmountO);
    }

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(this::customServerAiStep);
    }

    private void customServerAiStep() {
        boolean stung = hasStung();
        if (isInWater()) {
            this.underWaterTicks++;
        } else {
            this.underWaterTicks = 0;
        }
        if (this.underWaterTicks > 20) {
            attackEntityFrom(DamageSource.drown, 1.0F);
        }
        if (stung) {
            this.timeSinceSting++;
            if (this.timeSinceSting % 5 == 0
                && this.rand.nextInt(MathHelper.clamp_int(1200 - this.timeSinceSting, 1, 1200)) == 0) {
                attackEntityFrom(DamageSource.generic, getHealth());
            }
        }
        if (!hasNectar()) {
            this.ticksWithoutNectarSinceExitingHive++;
        }
        updatePersistentAnger();
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote) {
            if (this.stayOutOfHiveCountdown > 0) {
                this.stayOutOfHiveCountdown--;
            }
            if (this.remainingCooldownBeforeLocatingNewHive > 0) {
                this.remainingCooldownBeforeLocatingNewHive--;
            }
            if (this.remainingCooldownBeforeLocatingNewFlower > 0) {
                this.remainingCooldownBeforeLocatingNewFlower--;
            }
            EntityLivingBase target = this.ai.getTarget();
            setBeeFlag(
                FLAG_ROLL,
                isAngry() && !hasStung() && target != null && target.getDistanceSqToEntity(this) < 4.0D);
            if (this.ticksExisted % 20 == 0 && !isHiveValid()) {
                this.hivePos = null;
            }
            setBeeFlag(FLAG_ANGRY, isAngry());
            setBeeFlag(FLAG_NO_GRAVITY, this.ai.noGravity);
            // AgeableMob: the particles of a baby fed to grow
            if (this.forcedAgeTimer > 0) {
                if (this.forcedAgeTimer % 4 == 0) {
                    ((WorldServer) this.worldObj).func_147487_a(
                        "happyVillager",
                        this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                        this.boundingBox.minY + this.rand.nextDouble() * this.height + 0.5D,
                        this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                        1,
                        0.0D,
                        0.0D,
                        0.0D,
                        0.0D);
                }
                this.forcedAgeTimer--;
            }
        }
    }

    // ------------------------------------------------------------------ flying (26.3's travel)

    /** LivingEntity.travel for an omnidirectional flier: 26.3's inputs, and the vertical one. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.ai.jumping && (isInWater() || handleLavaMovement())) {
            // jumpInLiquid
            this.motionY += 0.01D;
        }
        boolean noGravity = this.worldObj.isRemote ? getBeeFlag(FLAG_NO_GRAVITY) : this.ai.noGravity;
        double gravity = noGravity ? 0.0D : 0.08D;
        float up = this.worldObj.isRemote ? 0.0F : this.ai.yya;
        if (isInWater() || handleLavaMovement()) {
            boolean water = isInWater();
            double oldY = this.posY;
            boolean falling = this.motionY <= 0.0D;
            moveRelative(0.02F, strafe, up, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (water) {
                if (this.isCollidedHorizontally && isOnLadder()) {
                    this.motionY = 0.2D;
                }
                this.motionX *= 0.8F;
                this.motionY *= 0.8F;
                this.motionZ *= 0.8F;
                fluidFalling(gravity, falling);
            } else {
                this.motionX *= 0.5D;
                this.motionY *= 0.5D;
                this.motionZ *= 0.5D;
                if (gravity != 0.0D) {
                    this.motionY -= gravity / 4.0D;
                }
            }
            if (this.isCollidedHorizontally
                && isOffsetPositionInLiquid(this.motionX, this.motionY + 0.6F - this.posY + oldY, this.motionZ)) {
                this.motionY = 0.3F;
            }
        } else {
            float blockFriction = 1.0F;
            if (this.onGround) {
                Block below = this.worldObj.getBlock(
                    MathHelper.floor_double(this.posX),
                    MathHelper.floor_double(this.boundingBox.minY - 0.5000001D),
                    MathHelper.floor_double(this.posZ));
                blockFriction = below.slipperiness;
            }
            float speed;
            if (this.onGround) {
                speed = blockFriction > 0.6D
                    ? getAIMoveSpeed() * (0.21600002F / (blockFriction * blockFriction * blockFriction))
                    : getAIMoveSpeed();
            } else {
                speed = 0.02F;
            }
            moveRelative(speed, strafe, up, forward);
            if (isOnLadder()) {
                this.motionX = MathHelper.clamp_double(this.motionX, -0.15F, 0.15F);
                this.motionZ = MathHelper.clamp_double(this.motionZ, -0.15F, 0.15F);
                this.fallDistance = 0.0F;
                if (this.motionY < -0.15D) {
                    this.motionY = -0.15D;
                }
            }
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.isCollidedHorizontally && isOnLadder()) {
                this.motionY = 0.2D;
            }
            double movementY = this.motionY - Levitation.gravity(this, gravity);
            float friction = blockFriction * 0.91F;
            this.motionX *= friction;
            this.motionY = movementY * 0.91F;
            this.motionZ *= friction;
        }
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
        if (f > 1.0F) {
            f = 1.0F;
        }
        this.limbSwingAmount += (f - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** getFluidFallingAdjustedMovement. */
    private void fluidFalling(double gravity, boolean falling) {
        if (gravity != 0.0D && !isSprinting()) {
            if (falling && Math.abs(this.motionY - 0.005D) >= 0.003D
                && Math.abs(this.motionY - gravity / 16.0D) < 0.003D) {
                this.motionY = -0.003D;
            } else {
                this.motionY -= gravity / 16.0D;
            }
        }
    }

    /** Entity.moveRelative with 26.3's three inputs, scaled down to 1 if longer. */
    private void moveRelative(float speed, float x, float y, float z) {
        double length = x * x + y * y + z * z;
        if (length < 1.0E-7D) {
            return;
        }
        double scale = speed / (length > 1.0D ? Math.sqrt(length) : 1.0D);
        double mx = x * scale;
        double my = y * scale;
        double mz = z * scale;
        float sin = MathHelper.sin(this.rotationYaw * (float) Math.PI / 180.0F);
        float cos = MathHelper.cos(this.rotationYaw * (float) Math.PI / 180.0F);
        this.motionX += mx * cos - mz * sin;
        this.motionY += my;
        this.motionZ += mz * cos + mx * sin;
    }

    /** No fall damage. */
    @Override
    protected void updateFallState(double y, boolean onGround) {}

    @Override
    protected void fall(float distance) {}

    /** No steps. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    public boolean isFlying() {
        return !this.onGround;
    }

    // ------------------------------------------------------------------ hurt, sounds, breeding

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable()) {
            return false;
        }
        if (!this.worldObj.isRemote) {
            this.beePollinateGoal.stopPollinating();
        }
        return super.attackEntityFrom(source, amount);
    }

    @Override
    protected String getLivingSound() {
        return null;
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.bee.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.bee.death";
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    protected Item getDropItem() {
        return null;
    }

    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityBee(this.worldObj);
    }

    /**
     * mobInteract: a flower with an effect for bees (the wither rose's wither) gives it that effect, eaten; the rest
     * is Animal's (breeding; a baby grows a tenth of what it has left).
     */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (isFood(held) && "wither_rose".equals(ModBlocks.idOf(held))) {
            usePlayerItem(player, held);
            if (!this.worldObj.isRemote) {
                addPotionEffect(new PotionEffect(Potion.wither.id, 40));
            }
            return true;
        }
        if (isFood(held) && AgeLock.canAgeUp(this)) {
            usePlayerItem(player, held);
            if (!this.worldObj.isRemote) {
                ageUp((int) ((-getGrowingAge() / 20) * 0.1F));
            }
            return true;
        }
        return super.interact(player);
    }

    private static void usePlayerItem(EntityPlayer player, ItemStack held) {
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    /** AgeableMob.ageUp(seconds, forced). */
    private void ageUp(int seconds) {
        int age = getGrowingAge();
        int before = age;
        age += seconds * 20;
        if (age > 0) {
            age = 0;
        }
        int delta = age - before;
        setGrowingAge(age);
        this.forcedAge += delta;
        if (this.forcedAgeTimer == 0) {
            this.forcedAgeTimer = 40;
        }
        if (getGrowingAge() == 0) {
            setGrowingAge(this.forcedAge);
        }
    }

    // ------------------------------------------------------------------ hive and flower

    public ChunkCoordinates getSavedFlowerPos() {
        return this.savedFlowerPos;
    }

    public boolean hasSavedFlowerPos() {
        return this.savedFlowerPos != null;
    }

    public void setSavedFlowerPos(ChunkCoordinates pos) {
        this.savedFlowerPos = pos;
    }

    public void setHivePos(ChunkCoordinates pos) {
        this.hivePos = pos;
    }

    public boolean hasHive() {
        return this.hivePos != null;
    }

    public void setStayOutOfHiveCountdown(int ticks) {
        this.stayOutOfHiveCountdown = ticks;
    }

    public void dropOffNectar() {
        setHasNectar(false);
        this.numCropsGrownSincePollination = 0;
    }

    private void dropHive() {
        this.hivePos = null;
        this.remainingCooldownBeforeLocatingNewHive = 200;
    }

    private void dropFlower() {
        this.savedFlowerPos = null;
        this.remainingCooldownBeforeLocatingNewFlower = 20 + this.rand.nextInt(41);
    }

    /** BlockPos.closerThan: the cell's corner within the distance of the bee's cell's corner. */
    private boolean closerThan(ChunkCoordinates pos, int distance) {
        double dx = pos.posX - MathHelper.floor_double(this.posX);
        double dy = pos.posY - MathHelper.floor_double(this.posY);
        double dz = pos.posZ - MathHelper.floor_double(this.posZ);
        return dx * dx + dy * dy + dz * dz < distance * distance;
    }

    private boolean isTooFarAway(ChunkCoordinates pos) {
        return !closerThan(pos, TOO_FAR_DISTANCE);
    }

    private BlockBeehive.Tile getBeehiveBlockEntity() {
        if (this.hivePos == null || isTooFarAway(this.hivePos)) {
            return null;
        }
        TileEntity te = this.worldObj.getTileEntity(this.hivePos.posX, this.hivePos.posY, this.hivePos.posZ);
        return te instanceof BlockBeehive.Tile ? (BlockBeehive.Tile) te : null;
    }

    private boolean isHiveValid() {
        return getBeehiveBlockEntity() != null;
    }

    private boolean isHiveNearFire() {
        BlockBeehive.Tile hive = getBeehiveBlockEntity();
        return hive != null && hive.isFireNearby();
    }

    private boolean doesHiveHaveSpace(ChunkCoordinates pos) {
        TileEntity te = this.worldObj.getTileEntity(pos.posX, pos.posY, pos.posZ);
        return te instanceof BlockBeehive.Tile && !((BlockBeehive.Tile) te).isFull();
    }

    /** The bees_stay_in_hive environment attribute: at night (the day's 12542 to 23460) and in rain. */
    public static boolean beesStayInHive(World world) {
        if (world.getRainStrength(1.0F) > 0.0F) {
            return true;
        }
        if (!world.provider.isSurfaceWorld()) {
            return false;
        }
        long t = world.getWorldTime() % 24000L;
        return t >= 12542L && t < 23460L;
    }

    private boolean wantsToEnterHive() {
        if (this.stayOutOfHiveCountdown <= 0 && !this.beePollinateGoal.isPollinating()
            && !hasStung()
            && this.ai.getTarget() == null) {
            boolean wants = hasNectar() || this.ticksWithoutNectarSinceExitingHive > 3600
                || beesStayInHive(this.worldObj);
            return wants && !isHiveNearFire();
        }
        return false;
    }

    /** pathfindRandomlyTowards: a random step toward the place (a half of the way when near). */
    private void pathfindRandomlyTowards(ChunkCoordinates target) {
        Vec3 targetVec = Vec3.createVectorHelper(target.posX + 0.5D, target.posY, target.posZ + 0.5D);
        int yAdjust = 0;
        int bx = MathHelper.floor_double(this.posX);
        int by = MathHelper.floor_double(this.posY);
        int bz = MathHelper.floor_double(this.posZ);
        int yDelta = (int) targetVec.yCoord - by;
        if (yDelta > 2) {
            yAdjust = 4;
        } else if (yDelta < -2) {
            yAdjust = -4;
        }
        int xzDist = 6;
        int yDist = 8;
        int dist = Math.abs(bx - target.posX) + Math.abs(by - target.posY) + Math.abs(bz - target.posZ);
        if (dist < 15) {
            xzDist = dist / 2;
            yDist = dist / 2;
        }
        Vec3 next = RandomPos.airTowards(this, xzDist, yDist, yAdjust, targetVec, (float) (Math.PI / 10));
        if (next != null) {
            this.ai.navigation.setMaxVisitedNodesMultiplier(0.5F);
            this.ai.navigation.moveTo(next.xCoord, next.yCoord, next.zCoord, 1.0D);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (this.hivePos != null) {
            tag.setIntArray("hive_pos", new int[] { this.hivePos.posX, this.hivePos.posY, this.hivePos.posZ });
        }
        if (this.savedFlowerPos != null) {
            tag.setIntArray(
                "flower_pos",
                new int[] { this.savedFlowerPos.posX, this.savedFlowerPos.posY, this.savedFlowerPos.posZ });
        }
        tag.setBoolean("HasNectar", hasNectar());
        tag.setBoolean("HasStung", hasStung());
        tag.setInteger("TicksSincePollination", this.ticksWithoutNectarSinceExitingHive);
        tag.setInteger("CannotEnterHiveTicks", this.stayOutOfHiveCountdown);
        tag.setInteger("CropsGrownSincePollination", this.numCropsGrownSincePollination);
        tag.setLong("anger_end_time", this.angerEndTime);
        if (this.persistentAngerTarget != null) {
            tag.setLong("angry_at_most", this.persistentAngerTarget.getMostSignificantBits());
            tag.setLong("angry_at_least", this.persistentAngerTarget.getLeastSignificantBits());
        }
        if (this.ai.noGravity) {
            tag.setBoolean("NoGravity", true);
        }
        tag.setInteger("ForcedAge", this.forcedAge);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setHasNectar(tag.getBoolean("HasNectar"));
        setHasStung(tag.getBoolean("HasStung"));
        this.ticksWithoutNectarSinceExitingHive = tag.getInteger("TicksSincePollination");
        this.stayOutOfHiveCountdown = tag.getInteger("CannotEnterHiveTicks");
        this.numCropsGrownSincePollination = tag.getInteger("CropsGrownSincePollination");
        this.hivePos = pos(tag, "hive_pos");
        this.savedFlowerPos = pos(tag, "flower_pos");
        this.angerEndTime = tag.hasKey("anger_end_time") ? tag.getLong("anger_end_time") : -1L;
        this.persistentAngerTarget = tag.hasKey("angry_at_most")
            ? new UUID(tag.getLong("angry_at_most"), tag.getLong("angry_at_least"))
            : null;
        if (!this.worldObj.isRemote) {
            this.ai.setTarget(angerTarget());
        }
        this.ai.noGravity = tag.getBoolean("NoGravity");
        this.forcedAge = tag.getInteger("ForcedAge");
    }

    private static ChunkCoordinates pos(NBTTagCompound tag, String key) {
        int[] a = tag.getIntArray(key);
        return a.length == 3 ? new ChunkCoordinates(a[0], a[1], a[2]) : null;
    }

    // ------------------------------------------------------------------ controls

    /** Bee$1: the bee's navigation, which stands still while it pollinates. */
    private final class BeeNavigation extends FlyingPathNavigation {

        BeeNavigation() {
            super(EntityBee.this.ai);
        }

        @Override
        public boolean isStableDestination(int x, int y, int z) {
            return !this.level.isAirBlock(x, y - 1, z);
        }

        @Override
        public void tick() {
            if (!EntityBee.this.beePollinateGoal.isPollinating()) {
                super.tick();
            }
        }
    }

    /** BeeLookControl: an angry bee turns no head; a pollinating one keeps its pitch. */
    private final class BeeLookControl extends LookControl {

        BeeLookControl() {
            super(EntityBee.this.ai);
        }

        @Override
        public void tick() {
            if (!isAngry()) {
                super.tick();
            }
        }

        @Override
        protected boolean resetXRotOnTick() {
            return !EntityBee.this.beePollinateGoal.isPollinating();
        }
    }

    // ------------------------------------------------------------------ goals

    /** BaseBeeGoal: none while angry. */
    private abstract class BaseBeeGoal extends Goal {

        abstract boolean canBeeUse();

        abstract boolean canBeeContinueToUse();

        @Override
        public boolean canUse() {
            return canBeeUse() && !isAngry();
        }

        @Override
        public boolean canContinueToUse() {
            return canBeeContinueToUse() && !isAngry();
        }
    }

    /** BeeAttackGoal: melee (1.4, following unseen targets) while angry and with its sting. */
    private final class AttackGoal extends Goals.MeleeAttack {

        AttackGoal() {
            super(EntityBee.this.ai, 1.4F, true);
        }

        @Override
        public boolean canUse() {
            return super.canUse() && isAngry() && !hasStung();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && isAngry() && !hasStung();
        }
    }

    /** BeeHurtByOtherGoal: bees about that see the attacker go after it too. */
    private final class HurtByOtherGoal extends Goals.HurtByTarget {

        HurtByOtherGoal() {
            super(EntityBee.this.ai);
        }

        @Override
        public HurtByOtherGoal setAlertOthers() {
            super.setAlertOthers();
            return this;
        }

        @Override
        public boolean canContinueToUse() {
            return isAngry() && super.canContinueToUse();
        }

        @Override
        protected void alertOther(net.minecraft.entity.EntityCreature other, EntityLivingBase hurtByMob) {
            if (other instanceof EntityBee && EntityBee.this.canEntityBeSeen(hurtByMob)) {
                ((EntityBee) other).ai.setTarget(hurtByMob);
            }
        }
    }

    /** BeeBecomeAngryTargetGoal: an angry bee with its sting targets the nearest player it is angry at. */
    private final class BecomeAngryTargetGoal extends Goals.NearestAttackablePlayer {

        BecomeAngryTargetGoal() {
            super(EntityBee.this.ai, 10, true, e -> isAngryAt(e));
        }

        private boolean beeCanTarget() {
            return isAngry() && !hasStung();
        }

        @Override
        public boolean canUse() {
            return beeCanTarget() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            if (beeCanTarget() && this.ai.getTarget() != null) {
                return super.canContinueToUse();
            }
            this.targetMob = null;
            return false;
        }
    }

    /** BeeEnterHiveGoal: within 2 of a hive with room, wanting in, it goes in. */
    private final class EnterHiveGoal extends BaseBeeGoal {

        @Override
        boolean canBeeUse() {
            if (EntityBee.this.hivePos != null && wantsToEnterHive()) {
                double dx = EntityBee.this.hivePos.posX + 0.5D - EntityBee.this.posX;
                double dy = EntityBee.this.hivePos.posY + 0.5D - EntityBee.this.posY;
                double dz = EntityBee.this.hivePos.posZ + 0.5D - EntityBee.this.posZ;
                if (dx * dx + dy * dy + dz * dz < 4.0D) {
                    BlockBeehive.Tile hive = getBeehiveBlockEntity();
                    if (hive != null) {
                        if (!hive.isFull()) {
                            return true;
                        }
                        EntityBee.this.hivePos = null;
                    }
                }
            }
            return false;
        }

        @Override
        boolean canBeeContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            BlockBeehive.Tile hive = getBeehiveBlockEntity();
            if (hive != null) {
                hive.addOccupant(EntityBee.this);
            }
        }
    }

    /** ValidateHiveGoal: every 1 to 2 s, a loaded hive that is no hive is forgotten. */
    private final class ValidateHiveGoal extends BaseBeeGoal {

        private final int cooldown = 20 + EntityBee.this.rand.nextInt(21);
        private long lastValidateTick = -1L;

        @Override
        public void start() {
            ChunkCoordinates h = EntityBee.this.hivePos;
            if (h != null && EntityBee.this.worldObj.blockExists(h.posX, h.posY, h.posZ) && !isHiveValid()) {
                dropHive();
            }
            this.lastValidateTick = EntityBee.this.worldObj.getTotalWorldTime();
        }

        @Override
        boolean canBeeUse() {
            return EntityBee.this.worldObj.getTotalWorldTime() > this.lastValidateTick + this.cooldown;
        }

        @Override
        boolean canBeeContinueToUse() {
            return false;
        }
    }

    /** ValidateFlowerGoal: every 1 to 2 s, a loaded flower that is gone is forgotten. */
    private final class ValidateFlowerGoal extends BaseBeeGoal {

        private final int cooldown = 20 + EntityBee.this.rand.nextInt(21);
        private long lastValidateTick = -1L;

        @Override
        public void start() {
            ChunkCoordinates f = EntityBee.this.savedFlowerPos;
            if (f != null && EntityBee.this.worldObj.blockExists(f.posX, f.posY, f.posZ)
                && !attractsBees(EntityBee.this.worldObj, f.posX, f.posY, f.posZ)) {
                dropFlower();
            }
            this.lastValidateTick = EntityBee.this.worldObj.getTotalWorldTime();
        }

        @Override
        boolean canBeeUse() {
            return EntityBee.this.worldObj.getTotalWorldTime() > this.lastValidateTick + this.cooldown;
        }

        @Override
        boolean canBeeContinueToUse() {
            return false;
        }
    }

    /** BeeLocateHiveGoal: every 10 s without a hive, the nearest one within 20 with room, not blacklisted. */
    private final class LocateHiveGoal extends BaseBeeGoal {

        @Override
        boolean canBeeUse() {
            return EntityBee.this.remainingCooldownBeforeLocatingNewHive == 0 && !hasHive() && wantsToEnterHive();
        }

        @Override
        boolean canBeeContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            EntityBee.this.remainingCooldownBeforeLocatingNewHive = 200;
            List<ChunkCoordinates> hives = findNearbyHivesWithSpace();
            if (!hives.isEmpty()) {
                for (ChunkCoordinates p : hives) {
                    if (!EntityBee.this.goToHiveGoal.isTargetBlacklisted(p)) {
                        EntityBee.this.hivePos = p;
                        return;
                    }
                }
                EntityBee.this.goToHiveGoal.clearBlacklist();
                EntityBee.this.hivePos = hives.get(0);
            }
        }

        /** The hives (26.3's bee_home points) within 20 of the bee, nearest first. */
        private List<ChunkCoordinates> findNearbyHivesWithSpace() {
            int bx = MathHelper.floor_double(EntityBee.this.posX);
            int by = MathHelper.floor_double(EntityBee.this.posY);
            int bz = MathHelper.floor_double(EntityBee.this.posZ);
            List<ChunkCoordinates> out = new ArrayList<>();
            for (Object o : EntityBee.this.worldObj.loadedTileEntityList) {
                if (o instanceof BlockBeehive.Tile) {
                    TileEntity te = (TileEntity) o;
                    ChunkCoordinates p = new ChunkCoordinates(te.xCoord, te.yCoord, te.zCoord);
                    if (p.getDistanceSquared(bx, by, bz) <= 400.0F && !te.isInvalid() && doesHiveHaveSpace(p)) {
                        out.add(p);
                    }
                }
            }
            out.sort((a, b) -> Float.compare(a.getDistanceSquared(bx, by, bz), b.getDistanceSquared(bx, by, bz)));
            return out;
        }
    }

    /** BeeGoToHiveGoal: flies home (2 min at most), randomly when far, by a path when within 16. */
    private final class GoToHiveGoal extends BaseBeeGoal {

        int travellingTicks;
        private final List<ChunkCoordinates> blacklistedTargets = new ArrayList<>();
        private Path lastPath;
        private int ticksStuck;

        GoToHiveGoal() {
            setFlags(MOVE);
        }

        @Override
        boolean canBeeUse() {
            ChunkCoordinates h = EntityBee.this.hivePos;
            return h != null && !isTooFarAway(h)
                && !hasHome()
                && wantsToEnterHive()
                && !hasReachedTarget(h)
                && EntityBee.this.worldObj.getBlock(h.posX, h.posY, h.posZ) instanceof BlockBeehive;
        }

        @Override
        boolean canBeeContinueToUse() {
            return canBeeUse();
        }

        @Override
        public void start() {
            this.travellingTicks = 0;
            this.ticksStuck = 0;
        }

        @Override
        public void stop() {
            this.travellingTicks = 0;
            this.ticksStuck = 0;
            EntityBee.this.ai.navigation.stop();
            EntityBee.this.ai.navigation.resetMaxVisitedNodesMultiplier();
        }

        @Override
        public void tick() {
            ChunkCoordinates h = EntityBee.this.hivePos;
            if (h == null) {
                return;
            }
            this.travellingTicks++;
            if (this.travellingTicks > adjustedTickDelay(2400)) {
                dropAndBlacklistHive();
            } else if (!EntityBee.this.ai.navigation.isInProgress()) {
                if (!closerThan(h, 16)) {
                    if (isTooFarAway(h)) {
                        dropHive();
                    } else {
                        pathfindRandomlyTowards(h);
                    }
                } else {
                    boolean canReachAllTheWayToTarget = pathfindDirectlyTowards(h);
                    if (!canReachAllTheWayToTarget) {
                        dropAndBlacklistHive();
                    } else if (this.lastPath != null && EntityBee.this.ai.navigation.getPath()
                        .sameAs(this.lastPath)) {
                            this.ticksStuck++;
                            if (this.ticksStuck > 60) {
                                dropHive();
                                this.ticksStuck = 0;
                            }
                        } else {
                            this.lastPath = EntityBee.this.ai.navigation.getPath();
                        }
                }
            }
        }

        private boolean pathfindDirectlyTowards(ChunkCoordinates target) {
            int closeEnough = closerThan(target, 3) ? 1 : 2;
            EntityBee.this.ai.navigation.setMaxVisitedNodesMultiplier(10.0F);
            EntityBee.this.ai.navigation.moveTo(target.posX, target.posY, target.posZ, closeEnough, 1.0D);
            Path p = EntityBee.this.ai.navigation.getPath();
            return p != null && p.canReach();
        }

        boolean isTargetBlacklisted(ChunkCoordinates target) {
            return this.blacklistedTargets.contains(target);
        }

        private void blacklistTarget(ChunkCoordinates target) {
            this.blacklistedTargets.add(target);
            while (this.blacklistedTargets.size() > 3) {
                this.blacklistedTargets.remove(0);
            }
        }

        void clearBlacklist() {
            this.blacklistedTargets.clear();
        }

        private void dropAndBlacklistHive() {
            if (EntityBee.this.hivePos != null) {
                blacklistTarget(EntityBee.this.hivePos);
            }
            dropHive();
        }

        private boolean hasReachedTarget(ChunkCoordinates target) {
            if (closerThan(target, 2)) {
                return true;
            }
            Path p = EntityBee.this.ai.navigation.getPath();
            return p != null && p.getTarget()
                .equals(target) && p.canReach() && p.isDone();
        }
    }

    /** BeeGoToKnownFlowerGoal: after 30 s without nectar, back to the flower it knows (2 min at most). */
    private final class GoToKnownFlowerGoal extends BaseBeeGoal {

        int travellingTicks;

        GoToKnownFlowerGoal() {
            setFlags(MOVE);
        }

        @Override
        boolean canBeeUse() {
            return EntityBee.this.savedFlowerPos != null && !hasHome()
                && EntityBee.this.ticksWithoutNectarSinceExitingHive > 600
                && !closerThan(EntityBee.this.savedFlowerPos, 2);
        }

        @Override
        boolean canBeeContinueToUse() {
            return canBeeUse();
        }

        @Override
        public void start() {
            this.travellingTicks = 0;
        }

        @Override
        public void stop() {
            this.travellingTicks = 0;
            EntityBee.this.ai.navigation.stop();
            EntityBee.this.ai.navigation.resetMaxVisitedNodesMultiplier();
        }

        @Override
        public void tick() {
            ChunkCoordinates f = EntityBee.this.savedFlowerPos;
            if (f == null) {
                return;
            }
            this.travellingTicks++;
            if (this.travellingTicks > adjustedTickDelay(2400)) {
                dropFlower();
            } else if (!EntityBee.this.ai.navigation.isInProgress()) {
                if (isTooFarAway(f)) {
                    dropFlower();
                } else {
                    pathfindRandomlyTowards(f);
                }
            }
        }
    }

    /** BeeGrowCropGoal: with nectar, 10 crops at most, over 30 ticks on average, one grows a stage under it. */
    private final class GrowCropGoal extends BaseBeeGoal {

        @Override
        boolean canBeeUse() {
            if (EntityBee.this.numCropsGrownSincePollination >= 10) {
                return false;
            }
            return !(EntityBee.this.rand.nextFloat() < 0.3F) && hasNectar() && isHiveValid();
        }

        @Override
        boolean canBeeContinueToUse() {
            return canBeeUse();
        }

        @Override
        public void tick() {
            if (EntityBee.this.rand.nextInt(adjustedTickDelay(30)) != 0) {
                return;
            }
            World world = EntityBee.this.worldObj;
            int x = MathHelper.floor_double(EntityBee.this.posX);
            int z = MathHelper.floor_double(EntityBee.this.posZ);
            for (int i = 1; i <= 2; i++) {
                int y = MathHelper.floor_double(EntityBee.this.posY) - i;
                if (!ModBlocks.isAnyBlock(data().growables, world, x, y, z)) {
                    continue;
                }
                Block b = world.getBlock(x, y, z);
                int meta = world.getBlockMetadata(x, y, z);
                int grown = -1;
                if (b instanceof com.futureold.block.BlockTorchflowerCrop) {
                    // A CropBlock: its next age, the torchflower after the last
                    com.futureold.block.BlockTorchflowerCrop.growByBee(world, x, y, z);
                    world.playAuxSFX(2005, x, y, z, 15);
                    EntityBee.this.numCropsGrownSincePollination++;
                    continue;
                }
                if (b instanceof com.futureold.block.BlockPitcherCrop) {
                    // Of bee_growables, but no CropBlock, stem, berry bush or cave vines: not grown
                    continue;
                }
                if (b instanceof com.futureold.block.BlockBeetroots) {
                    grown = com.futureold.block.BlockBeetroots.nextAge(meta);
                } else if (b instanceof BlockCrops) {
                    if (meta < 7) {
                        grown = meta + 1;
                    }
                } else if (b instanceof BlockStem) {
                    if (meta < 7) {
                        grown = meta + 1;
                    }
                } else if ("sweet_berry_bush".equals(ModBlocks.idAt(world, x, y, z))) {
                    if ((meta & 3) < 3) {
                        grown = meta + 1;
                    }
                } else if (b instanceof IGrowable) {
                    // Cave vines: bone meal, as a mob gives it
                    IGrowable g = (IGrowable) b;
                    if (g.func_149851_a(world, x, y, z, false)) {
                        g.func_149853_b(world, EntityBee.this.rand, x, y, z);
                        grown = world.getBlockMetadata(x, y, z);
                    }
                }
                if (grown >= 0) {
                    world.playAuxSFX(2005, x, y, z, 15);
                    world.setBlockMetadataWithNotify(x, y, z, grown, 3);
                    EntityBee.this.numCropsGrownSincePollination++;
                }
            }
        }
    }

    /** BeeWanderGoal: one time in 10 when idle, a random place, toward home when far from it. */
    private final class WanderGoal extends Goal {

        WanderGoal() {
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            return EntityBee.this.ai.navigation.isDone() && EntityBee.this.rand.nextInt(10) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return EntityBee.this.ai.navigation.isInProgress();
        }

        @Override
        public void start() {
            Vec3 target = findPos();
            if (target != null) {
                EntityBee.this.ai.navigation.moveTo(
                    EntityBee.this.ai.navigation.createPath(
                        MathHelper.floor_double(target.xCoord),
                        MathHelper.floor_double(target.yCoord),
                        MathHelper.floor_double(target.zCoord),
                        1),
                    1.0D);
            }
        }

        private Vec3 findPos() {
            double dx;
            double dz;
            if (isHiveValid() && !closerThan(EntityBee.this.hivePos, getWanderThreshold())) {
                double hx = EntityBee.this.hivePos.posX + 0.5D - EntityBee.this.posX;
                double hy = EntityBee.this.hivePos.posY + 0.5D - EntityBee.this.posY;
                double hz = EntityBee.this.hivePos.posZ + 0.5D - EntityBee.this.posZ;
                double len = Math.sqrt(hx * hx + hy * hy + hz * hz);
                dx = len < 1.0E-4D ? 0.0D : hx / len;
                dz = len < 1.0E-4D ? 0.0D : hz / len;
            } else {
                Vec3 view = getLook(0.0F);
                dx = view.xCoord;
                dz = view.zCoord;
            }
            Vec3 ground = RandomPos.hover(EntityBee.this, 8, 7, dx, dz, (float) (Math.PI / 2), 3, 1);
            return ground != null ? ground
                : RandomPos.airAndWater(EntityBee.this, 8, 4, -2, dx, dz, (float) (Math.PI / 2));
        }

        private int getWanderThreshold() {
            int reduction = !hasHive() && !hasSavedFlowerPos() ? 16 : 24;
            return 48 - reduction;
        }
    }

    /**
     * BeePollinateGoal: out of rain and without nectar, to a flower within 5 it can reach, hovering over it and
     * moving a bit about it; after 20 s of it the bee has nectar (it goes on 1 time in 5), after 30 s it gives up.
     */
    private final class PollinateGoal extends BaseBeeGoal {

        private int successfulPollinatingTicks;
        private int lastSoundPlayedTick;
        private boolean pollinating;
        private Vec3 hoverPos;
        private int pollinatingTicks;
        private Map<Long, Long> unreachableFlowerCache = new java.util.HashMap<>();

        PollinateGoal() {
            setFlags(MOVE);
        }

        @Override
        boolean canBeeUse() {
            if (EntityBee.this.remainingCooldownBeforeLocatingNewFlower > 0 || hasNectar()
                || EntityBee.this.worldObj.isRaining()) {
                return false;
            }
            ChunkCoordinates nearby = findNearbyFlower();
            if (nearby != null) {
                EntityBee.this.savedFlowerPos = nearby;
                EntityBee.this.ai.navigation.moveTo(nearby.posX + 0.5D, nearby.posY + 0.5D, nearby.posZ + 0.5D, 1.2F);
                return true;
            }
            EntityBee.this.remainingCooldownBeforeLocatingNewFlower = 20 + EntityBee.this.rand.nextInt(41);
            return false;
        }

        @Override
        boolean canBeeContinueToUse() {
            if (!this.pollinating || !hasSavedFlowerPos() || EntityBee.this.worldObj.isRaining()) {
                return false;
            }
            return hasPollinatedLongEnough() ? EntityBee.this.rand.nextFloat() < 0.2F : true;
        }

        private boolean hasPollinatedLongEnough() {
            return this.successfulPollinatingTicks > 400;
        }

        boolean isPollinating() {
            return this.pollinating;
        }

        void stopPollinating() {
            this.pollinating = false;
        }

        @Override
        public void start() {
            this.successfulPollinatingTicks = 0;
            this.pollinatingTicks = 0;
            this.lastSoundPlayedTick = 0;
            this.pollinating = true;
            EntityBee.this.ticksWithoutNectarSinceExitingHive = 0;
        }

        @Override
        public void stop() {
            if (hasPollinatedLongEnough()) {
                setHasNectar(true);
            }
            this.pollinating = false;
            EntityBee.this.ai.navigation.stop();
            EntityBee.this.remainingCooldownBeforeLocatingNewFlower = 200;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            ChunkCoordinates f = EntityBee.this.savedFlowerPos;
            if (f == null) {
                return;
            }
            this.pollinatingTicks++;
            if (this.pollinatingTicks > 600) {
                dropFlower();
                this.pollinating = false;
                EntityBee.this.remainingCooldownBeforeLocatingNewFlower = 200;
                return;
            }
            Vec3 flowerPos = Vec3.createVectorHelper(f.posX + 0.5D, f.posY + 0.6F, f.posZ + 0.5D);
            Vec3 beePos = Vec3.createVectorHelper(EntityBee.this.posX, EntityBee.this.posY, EntityBee.this.posZ);
            if (flowerPos.distanceTo(beePos) > 1.0D) {
                this.hoverPos = flowerPos;
                setWantedPos();
                return;
            }
            if (this.hoverPos == null) {
                this.hoverPos = flowerPos;
            }
            boolean arrivedAtHoverPos = beePos.distanceTo(this.hoverPos) <= 0.1D;
            boolean shouldSetWantedPos = true;
            if (!arrivedAtHoverPos && this.pollinatingTicks > 600) {
                dropFlower();
                return;
            }
            if (arrivedAtHoverPos) {
                if (EntityBee.this.rand.nextInt(25) == 0) {
                    this.hoverPos = Vec3.createVectorHelper(
                        flowerPos.xCoord + getOffset(),
                        flowerPos.yCoord,
                        flowerPos.zCoord + getOffset());
                    EntityBee.this.ai.navigation.stop();
                } else {
                    shouldSetWantedPos = false;
                }
                EntityBee.this.ai.lookControl.setLookAt(flowerPos.xCoord, flowerPos.yCoord, flowerPos.zCoord);
            }
            if (shouldSetWantedPos) {
                setWantedPos();
            }
            this.successfulPollinatingTicks++;
            if (EntityBee.this.rand.nextFloat() < 0.05F
                && this.successfulPollinatingTicks > this.lastSoundPlayedTick + 60) {
                this.lastSoundPlayedTick = this.successfulPollinatingTicks;
                playSound(FutureOld.MOD_ID + ":entity.bee.pollinate", 1.0F, 1.0F);
            }
        }

        private void setWantedPos() {
            EntityBee.this.ai.moveControl
                .setWantedPosition(this.hoverPos.xCoord, this.hoverPos.yCoord, this.hoverPos.zCoord, 0.35F);
        }

        private float getOffset() {
            return (EntityBee.this.rand.nextFloat() * 2.0F - 1.0F) * 0.33333334F;
        }

        /** The first flower in the box of 5 about the bee, by manhattan distance, it can reach. */
        private ChunkCoordinates findNearbyFlower() {
            Map<Long, Long> tempCache = new java.util.HashMap<>();
            World world = EntityBee.this.worldObj;
            int bx = MathHelper.floor_double(EntityBee.this.posX);
            int by = MathHelper.floor_double(EntityBee.this.posY);
            int bz = MathHelper.floor_double(EntityBee.this.posZ);
            ChunkCoordinates result = null;
            search: for (int[] d : ManhattanBox.offsets(5)) {
                int x = bx + d[0];
                int y = by + d[1];
                int z = bz + d[2];
                if (!attractsBees(world, x, y, z)) {
                    continue;
                }
                long key = (long) x & 0x3FFFFFFL | ((long) z & 0x3FFFFFFL) << 26 | ((long) y & 0xFFFL) << 52;
                Long until = this.unreachableFlowerCache.get(key);
                if (until != null && world.getTotalWorldTime() < until) {
                    tempCache.put(key, until);
                    continue;
                }
                Path path = EntityBee.this.ai.navigation.createPath(x, y, z, 1);
                if (path != null && path.canReach()) {
                    result = new ChunkCoordinates(x, y, z);
                    break search;
                }
                tempCache.put(key, world.getTotalWorldTime() + 600L);
            }
            this.unreachableFlowerCache = tempCache;
            return result;
        }
    }
}
