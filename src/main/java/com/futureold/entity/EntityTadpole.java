package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.block.Block;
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
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The tadpole: swims, flops and dries out of water, grows into a frog in 20 min (sooner on slime balls). */
public class EntityTadpole extends EntityCreature implements AiMob, BrainMob, BucketMob, AgeLock.Grows {

    public static final int TICKS_TO_BE_FROG = 24000;
    private static final int DATA_AGE_LOCKED = 16;

    private final MobAi ai;
    private final Brain<EntityTadpole> brain;
    private int age;

    public EntityTadpole(World world) {
        super(world);
        setSize(0.4F, 0.3F);
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl.SmoothSwimming(this.ai, 85, 10, 0.02F, 0.1F, true);
        this.ai.lookControl = new LookControl.SmoothSwimming(this.ai, 10);
        this.ai.navigation = new WaterBoundPathNavigation(this.ai);
        // WaterAnimal
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        // AbstractFish.registerGoals
        this.ai.goalSelector.addGoal(0, new Goals.Panic(this.ai, 1.25D));
        this.ai.goalSelector
            .addGoal(2, new Goals.AvoidEntity(this.ai, EntityPlayer.class, 8.0F, 1.6D, 1.4D, e -> true));
        this.ai.goalSelector.addGoal(4, new FishSwimGoal());
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityTadpole>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Tempting<>(EntityFrog::isFood, 10.0D)));
        // TadpoleAi.getActivities
        this.brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.AnimalPanic<EntityTadpole>(2.0F),
            new Behaviors.LookAtTargetSink<EntityTadpole>(45, 90),
            new Behaviors.MoveToTargetSink<EntityTadpole>(),
            new Behaviors.CountDownCooldownTicks<EntityTadpole>(Memory.TEMPTATION_COOLDOWN_TICKS));
        this.brain.addActivity(
            Activity.IDLE,
            Collections.emptyMap(),
            Brain.none(),
            0,
            Behaviors.<EntityTadpole>setEntityLookTargetSometimes(Behaviors.PLAYER, 6.0F, 30, 60),
            1,
            new Behaviors.FollowTemptation<EntityTadpole>(1.25F),
            2,
            new GateBehavior<EntityTadpole>(
                Behaviors.mem(Memory.WALK_TARGET, Memory.Status.VALUE_ABSENT),
                Collections.emptySet(),
                GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.TRY_ALL,
                Behaviors.<EntityTadpole>swim(0.5F),
                2,
                Behaviors.<EntityTadpole>setWalkTargetFromLookTarget(0.5F, 3),
                3,
                OneShot.<EntityTadpole>triggerIf(EntityTadpole::isInWater),
                5));
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityTadpole.class, "tadpole", 9, mod, 160, 3, true);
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
        this.dataWatcher.addObject(DATA_AGE_LOCKED, (byte) 0);
    }

    /** createAttributes: Animal's (follow range 16, tempt range 10), speed 1, health 6. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(6.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(1.0D);
    }

    @Override
    public float getEyeHeight() {
        return 0.19500001F;
    }

    /** Mob.serverAiStep through customServerAiStep: the brain, then its activity (TadpoleAi.updateActivity). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            this.brain.setActiveActivityToFirstValid(Collections.singletonList(Activity.IDLE));
        });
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

    // ------------------------------------------------------------------ a fish

    /** AbstractFish.aiStep: out of water, on the ground, it flops; Tadpole.aiStep: it ages (on the server). */
    @Override
    public void onLivingUpdate() {
        if (!isInWater() && this.onGround && this.isCollidedVertically) {
            this.motionX += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.05F;
            this.motionY += 0.4F;
            this.motionZ += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.05F;
            this.onGround = false;
            this.isAirBorne = true;
            playSound(FutureOld.MOD_ID + ":entity.tadpole.flop", getSoundVolume(), getSoundPitch());
        }
        super.onLivingUpdate();
        if (!this.worldObj.isRemote && !isAgeLocked()) {
            setAge(this.age + 1);
        }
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
            this.prevLimbSwingAmount = this.limbSwingAmount;
            double dx = this.posX - this.prevPosX;
            double dz = this.posZ - this.prevPosZ;
            float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
            this.limbSwingAmount += (Math.min(f, 1.0F) - this.limbSwingAmount) * 0.4F;
            this.limbSwing += this.limbSwingAmount;
        } else if (isInWater()) {
            float up = this.ai.yya;
            moveRelative(0.01F, strafe, up, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            if (this.ai.getTarget() == null) {
                this.motionY -= 0.005D;
            }
            this.prevLimbSwingAmount = this.limbSwingAmount;
            double dx = this.posX - this.prevPosX;
            double dz = this.posZ - this.prevPosZ;
            float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
            this.limbSwingAmount += (Math.min(f, 1.0F) - this.limbSwingAmount) * 0.4F;
            this.limbSwing += this.limbSwingAmount;
        } else {
            super.moveEntityWithHeading(strafe, forward);
        }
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

    /** In water by 26.3's touch test, with the splash of getting in; else vanilla's (milk). */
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

    /** fromBucket (always, for a tadpole): it never despawns. */
    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return 0;
    }

    /** WaterAnimal.checkSpawnObstruction: nothing in its place. */
    @Override
    public boolean getCanSpawnHere() {
        return this.worldObj.checkNoEntityCollision(this.boundingBox);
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
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.tadpole.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.tadpole.death";
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity.fish.swim";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    // ------------------------------------------------------------------ growing up

    public boolean isAgeLocked() {
        return this.dataWatcher.getWatchableObjectByte(DATA_AGE_LOCKED) != 0;
    }

    public void setAgeLocked(boolean locked) {
        this.dataWatcher.updateObject(DATA_AGE_LOCKED, (byte) (locked ? 1 : 0));
    }

    public int getAge() {
        return this.age;
    }

    @Override
    public boolean futureold$isAgeLocked() {
        return isAgeLocked();
    }

    @Override
    public void futureold$setAgeLocked(boolean locked) {
        setAgeLocked(locked);
    }

    /** A tadpole always takes a golden dandelion. */
    @Override
    public boolean futureold$lockable() {
        return true;
    }

    /** setAgeLockedData of a golden dandelion: locked or not, it starts growing up from the start. */
    @Override
    public void futureold$lockAge(boolean locked) {
        setAgeLocked(locked);
        setAge(0);
    }

    private void setAge(int newAge) {
        this.age = newAge;
        if (this.age >= TICKS_TO_BE_FROG) {
            ageUp();
        }
    }

    /** Turns into a frog that stays, with the grow-up sound. */
    private void ageUp() {
        if (this.worldObj.isRemote || this.isDead) {
            return;
        }
        EntityFrog frog = new EntityFrog(this.worldObj);
        frog.copyLocationAndAnglesFrom(this);
        frog.renderYawOffset = this.renderYawOffset;
        frog.rotationYawHead = this.rotationYawHead;
        if (hasCustomNameTag()) {
            frog.setCustomNameTag(getCustomNameTag());
            frog.setAlwaysRenderNameTag(getAlwaysRenderNameTag());
        }
        frog.onSpawnWithEgg(null);
        frog.func_110163_bv();
        this.worldObj.spawnEntityInWorld(frog);
        playSound(FutureOld.MOD_ID + ":entity.tadpole.grow_up", 0.15F, 1.0F);
        setDead();
    }

    /** mobInteract: slime balls feed it (not age-locked); a water bucket takes it up; else the mob's. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && EntityFrog.isFood(stack) && !isAgeLocked()) {
            if (!player.capabilities.isCreativeMode && --stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            // AgeableMob.getSpeedUpSecondsWhenFeeding of the ticks left
            int ticksLeft = Math.max(0, TICKS_TO_BE_FROG - this.age);
            if (!this.worldObj.isRemote) {
                setAge(this.age + (int) ((ticksLeft / 20) * 0.1F) * 20);
            } else {
                this.worldObj.spawnParticle(
                    "happyVillager",
                    this.posX + this.width * (2.0D * this.rand.nextDouble() - 1.0D),
                    this.boundingBox.minY + this.height * this.rand.nextDouble() + 0.5D,
                    this.posZ + this.width * (2.0D * this.rand.nextDouble() - 1.0D),
                    0.0D,
                    0.0D,
                    0.0D);
            }
            return true;
        }
        if (stack != null && stack.getItem() == Items.water_bucket && isEntityAlive()) {
            playSound(FutureOld.MOD_ID + ":item.bucket.fill_tadpole", 1.0F, 1.0F);
            if (!this.worldObj.isRemote) {
                ItemStack bucket = ModItems.stack("tadpole_bucket", 1);
                saveToBucketTag(bucket);
                // ItemUtils.createFilledResult
                if (player.capabilities.isCreativeMode) {
                    if (!player.inventory.hasItemStack(bucket)) {
                        player.inventory.addItemStackToInventory(bucket);
                    }
                } else if (--stack.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, bucket);
                } else if (!player.inventory.addItemStackToInventory(bucket)) {
                    player.dropPlayerItemWithRandomChoice(bucket, false);
                }
                setDead();
            }
            return true;
        }
        return super.interact(player);
    }

    /** A tadpole is always as from a bucket: it never despawns. */
    @Override
    public void setFromBucket(boolean fromBucket) {}

    /** saveToBucketTag: its name (the bucket's), health, persistence, age and its lock. */
    @Override
    public void saveToBucketTag(ItemStack bucket) {
        if (hasCustomNameTag()) {
            bucket.setStackDisplayName(getCustomNameTag());
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setFloat("Health", getHealth());
        if (isNoDespawnRequired()) {
            data.setBoolean("PersistenceRequired", true);
        }
        data.setInteger("Age", this.age);
        data.setBoolean("AgeLocked", isAgeLocked());
        if (!bucket.hasTagCompound()) {
            bucket.setTagCompound(new NBTTagCompound());
        }
        bucket.getTagCompound()
            .setTag("BucketEntityData", data);
    }

    /** loadFromBucketTag. */
    @Override
    public void loadFromBucketTag(NBTTagCompound data) {
        if (data.hasKey("Health")) {
            setHealth(data.getFloat("Health"));
        }
        if (data.getBoolean("PersistenceRequired")) {
            func_110163_bv();
        }
        if (data.hasKey("Age")) {
            // setAge: one old enough grows up on its first tick
            this.age = data.getInteger("Age");
        }
        setAgeLocked(data.getBoolean("AgeLocked"));
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("FromBucket", true);
        tag.setInteger("Age", this.age);
        tag.setBoolean("AgeLocked", isAgeLocked());
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.age = tag.getInteger("Age");
        setAgeLocked(tag.getBoolean("AgeLocked"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ goals

    /** AbstractFish.FishSwimGoal: RandomSwimmingGoal (1.0, one time in 20) to a random place in water within 10. */
    private final class FishSwimGoal extends Goals.RandomStroll {

        FishSwimGoal() {
            super(EntityTadpole.this.ai, 1.0D, 40, true);
        }

        @Override
        protected net.minecraft.util.Vec3 getPosition() {
            return RandomPos.swimmablePos(EntityTadpole.this, 10, 7);
        }
    }
}
