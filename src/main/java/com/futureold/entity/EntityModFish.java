package com.futureold.entity;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.WaterBoundPathNavigation;
import com.futureold.item.ModItems;

/** Base for the mod's fish: swims, flops on land, goes in a bucket, despawns far away. */
public abstract class EntityModFish extends EntityCreature implements AiMob, BucketMob {

    private static final int DATA_FROM_BUCKET = 16;

    protected final MobAi ai;

    protected EntityModFish(World world) {
        super(world);
        this.ai = new MobAi(this);
        this.ai.moveControl = new FishMoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new WaterBoundPathNavigation(this.ai);
        // WaterAnimal
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        registerGoals();
    }

    /** AbstractFish.registerGoals. */
    protected void registerGoals() {
        this.ai.goalSelector.addGoal(0, new Goals.Panic(this.ai, 1.25D));
        this.ai.goalSelector
            .addGoal(2, new Goals.AvoidEntity(this.ai, EntityPlayer.class, 8.0F, 1.6D, 1.4D, e -> true));
        this.ai.goalSelector.addGoal(4, new FishSwimGoal());
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_FROM_BUCKET, (byte) 0);
    }

    /** createAttributes: Mob's (follow range 16, speed 0.7), health 3. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(3.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.7D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        this.ai.serverAiStep(() -> {});
        this.isJumping = this.ai.jumping;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    // ------------------------------------------------------------------ its kind

    /** getFlopSound. */
    protected abstract String flopSound();

    /** getBucketItemStack: its bucket (26.3's id). */
    protected abstract String bucket();

    /** The fish it drops (its loot table's first pool), with whether burning cooks it (furnace_smelt). */
    protected abstract void dropFish(boolean burning);

    /** getMaxSpawnClusterSize (8); a school's size (AbstractSchoolingFish.getMaxSchoolSize). */
    public int maxSchoolSize() {
        return 8;
    }

    /** AbstractFish.canRandomSwim. */
    protected boolean canRandomSwim() {
        return true;
    }

    // ------------------------------------------------------------------ a fish

    public boolean fromBucket() {
        return this.dataWatcher.getWatchableObjectByte(DATA_FROM_BUCKET) != 0;
    }

    @Override
    public void setFromBucket(boolean fromBucket) {
        this.dataWatcher.updateObject(DATA_FROM_BUCKET, (byte) (fromBucket ? 1 : 0));
    }

    /** AbstractFish.aiStep: out of water, on the ground, it flops. */
    @Override
    public void onLivingUpdate() {
        if (!isInWater() && this.onGround && this.isCollidedVertically) {
            this.motionX += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.05F;
            this.motionY += 0.4F;
            this.motionZ += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.05F;
            this.onGround = false;
            this.isAirBorne = true;
            playSound(flopSound(), getSoundVolume(), getSoundPitch());
        }
        super.onLivingUpdate();
    }

    /** WaterAnimal.baseTick: out of water its air runs out, then it is hurt 2 by drowning; in water it is full. */
    @Override
    public void onEntityUpdate() {
        int air = getAir();
        super.onEntityUpdate();
        if (!this.worldObj.isRemote) {
            if (isEntityAlive() && !isInWater()) {
                setAir(air - 1);
                if (getAir() == -20) {
                    setAir(0);
                    attackEntityFrom(DamageSource.drown, 2.0F);
                }
            } else {
                setAir(300);
            }
        }
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /** travel: in water AbstractFish.travelInWater (0.01 of its input, slowed to 0.9, sinking without a target). */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            // Only the server moves it (isControlledByLocalInstance): the client follows its positions
            limbSwing();
        } else if (isInWater()) {
            moveRelative(0.01F, strafe, this.ai.yya, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            if (this.ai.getTarget() == null) {
                this.motionY -= 0.005D;
            }
            limbSwing();
        } else {
            super.moveEntityWithHeading(strafe, forward);
        }
    }

    private void limbSwing() {
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
        this.limbSwingAmount += (Math.min(f, 1.0F) - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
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

    /** Uses 26.3's water test, which fits a fish's small box. */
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

    @Override
    public boolean isPushedByWater() {
        return false;
    }

    /** WaterAnimal.canBeLeashed: false. */
    @Override
    public boolean allowLeashing() {
        return false;
    }

    /** removeWhenFarAway: not from a bucket nor named. */
    @Override
    protected boolean canDespawn() {
        return !fromBucket() && !hasCustomNameTag();
    }

    /** checkDespawn with MobCategory.WATER_AMBIENT's distances: 64 and, by a chance of 1 in 800 a tick, 32. */
    @Override
    protected void despawnEntity() {
        if (isNoDespawnRequired() || !canDespawn()) {
            this.entityAge = 0;
            return;
        }
        net.minecraft.entity.player.EntityPlayer player = this.worldObj.getClosestPlayerToEntity(this, -1.0D);
        if (player == null) {
            return;
        }
        double d = player.getDistanceSqToEntity(this);
        if (d > 64.0D * 64.0D) {
            setDead();
        } else if (this.entityAge > 600 && this.rand.nextInt(800) == 0 && d > 32.0D * 32.0D) {
            setDead();
        } else if (d < 32.0D * 32.0D) {
            this.entityAge = 0;
        }
    }

    /** WaterAnimal.getBaseExperienceReward: 1 to 3. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return 1 + this.rand.nextInt(3);
    }

    /** Its loot table: its fish, and bone meal by a chance of 0.05. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropFish(isBurning());
        if (this.rand.nextFloat() < 0.05F) {
            entityDropItem(new ItemStack(Items.dye, 1, 15), 0.0F);
        }
    }

    @Override
    public int getTalkInterval() {
        return 120;
    }

    @Override
    protected String getLivingSound() {
        return null;
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity.fish.swim";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    // ------------------------------------------------------------------ the bucket

    /** mobInteract: a water bucket takes it up. */
    @Override
    public boolean interact(EntityPlayer player) {
        if (BucketMob.pickUp(this, player, ModItems.stack(bucket(), 1), FutureOld.MOD_ID + ":item.bucket.fill_fish")) {
            return true;
        }
        return super.interact(player);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        BucketMob.saveDefault(this, bucket);
    }

    @Override
    public void loadFromBucketTag(NBTTagCompound data) {
        BucketMob.loadDefault(this, data);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("FromBucket", fromBucket());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setFromBucket(tag.getBoolean("FromBucket"));
    }

    // ------------------------------------------------------------------ AI

    /** AbstractFish.FishSwimGoal: RandomSwimmingGoal (1.0, one time in 40) to a place in water within 10, 7 up or down. */
    private final class FishSwimGoal extends Goals.RandomStroll {

        FishSwimGoal() {
            super(EntityModFish.this.ai, 1.0D, 40, true);
        }

        @Override
        public boolean canUse() {
            return canRandomSwim() && super.canUse();
        }

        @Override
        protected net.minecraft.util.Vec3 getPosition() {
            return RandomPos.swimmablePos(EntityModFish.this, 10, 7);
        }
    }

    /** Fish swimming control: rises in water, speeds up and turns toward its path. */
    private static final class FishMoveControl extends MoveControl {

        FishMoveControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            if (this.mob.isInsideOfMaterial(Material.water)) {
                this.mob.motionY += 0.005D;
            }
            if (this.operation == Operation.MOVE_TO && !this.ai.navigation.isDone()) {
                float targetSpeed = (float) (this.speedModifier * this.ai.movementSpeed());
                float speed = this.ai.getSpeed();
                this.ai.setSpeed(speed + 0.125F * (targetSpeed - speed));
                double xd = this.wantedX - this.mob.posX;
                double yd = this.wantedY - this.mob.posY;
                double zd = this.wantedZ - this.mob.posZ;
                if (yd != 0.0D) {
                    double dd = Math.sqrt(xd * xd + yd * yd + zd * zd);
                    this.mob.motionY += this.ai.getSpeed() * (yd / dd) * 0.1D;
                }
                if (xd != 0.0D || zd != 0.0D) {
                    float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
                    this.mob.rotationYaw = rotlerp(this.mob.rotationYaw, yRotD, 90.0F);
                    this.mob.renderYawOffset = this.mob.rotationYaw;
                }
            } else {
                this.ai.setSpeed(0.0F);
            }
        }
    }
}
