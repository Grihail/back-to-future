package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.google.gson.Gson;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Polar bear: neutral, defends its cubs, stands up and roars before it strikes. */
public class EntityPolarBear extends EntityModAnimal implements NeutralMob {

    private static final int DATA_STANDING_ID = 16;
    private static final float STAND_ANIMATION_TICKS = 6.0F;
    private static final float WIDTH = 1.4F;
    private static final float HEIGHT = 1.4F;
    private static final float BABY_SIZE = 0.7F;

    private float clientSideStandAnimationO;
    private float clientSideStandAnimation;
    private int warningSoundTicks;
    private long persistentAngerEndTime = NO_ANGER_END_TIME;
    private EntityReference persistentAngerTarget;
    private DamageSource deathSource;

    public EntityPolarBear(World world) {
        super(world);
        setSize(WIDTH, HEIGHT);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // registerGoals
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, new PolarBearMeleeAttackGoal());
        this.ai.goalSelector.addGoal(1, new PolarBearPanicGoal(2.0D));
        this.ai.goalSelector.addGoal(4, new Goals.FollowParent(this.ai, 1.25D));
        this.ai.goalSelector.addGoal(5, new Goals.RandomStroll(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(6, new Goals.LookAtPlayer(this.ai, EntityPlayer.class, 6.0F, 0.02F));
        this.ai.goalSelector.addGoal(7, new Goals.RandomLookAround(this.ai));
        this.ai.targetSelector.addGoal(1, new PolarBearHurtByTargetGoal());
        this.ai.targetSelector.addGoal(2, new PolarBearAttackPlayersGoal());
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, 10, true, this::isAngryAt));
        this.ai.targetSelector
            .addGoal(4, new Goals.NearestAttackableTarget(this.ai, EntityFox.class, 10, true, e -> !isChild()));
        // 5: ResetUniversalAngerTargetGoal, which only acts with universal anger (off in 26.3, absent in 1.7.10)
    }

    public static void register(Object mod) {
        // clientTrackingRange 10
        EntityRegistry.registerModEntity(EntityPolarBear.class, "polar_bear", 69, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_STANDING_ID, (byte) 0);
    }

    /** createAttributes: Animal's, health 30, follow range 20, speed 0.25, attack damage 6. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
    }

    // ------------------------------------------------------------------ size

    /** getDefaultDimensions: 1.4 by 1.4, a baby 0.7 by 0.7; standing (the client's), its height times 1 + the stand. */
    @Override
    public void setScaleForAge(boolean child) {
        updateSize(child);
    }

    private void updateSize(boolean child) {
        float w = child ? BABY_SIZE : WIDTH;
        float h = (child ? BABY_SIZE : HEIGHT) * (1.0F + this.clientSideStandAnimation / STAND_ANIMATION_TICKS);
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

    /** Eyes: a baby's 0.34375, an adult's 0.85 of its height; standing, scaled with the height. */
    @Override
    public float getEyeHeight() {
        float stand = 1.0F + this.clientSideStandAnimation / STAND_ANIMATION_TICKS;
        return isChild() ? 0.34375F * stand : HEIGHT * 0.85F * stand;
    }

    // ------------------------------------------------------------------ data

    public static final class Data {

        /** animals_spawnable_on, polar_bears_spawnable_on_alternate (references). */
        public List<String> spawnable_on = Collections.emptyList();
        public List<String> spawnable_on_alternate = Collections.emptyList();
        /** 1.7.10's vanilla biomes of polar_bears_spawn_on_alternate_blocks. */
        public List<Integer> alternate_biomes = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityPolarBear.class.getResourceAsStream("/assets/futureold/polar_bears.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("polar_bears.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** isFood: nothing (it cannot be bred). */
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    /** getBreedOffspring: a polar bear (a spawn egg used on one makes a baby). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityPolarBear(this.worldObj);
    }

    // ------------------------------------------------------------------ spawning

    /** finalizeSpawn: AgeableMobGroupData(1.0): every one of a group after the first is a baby. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= 1.0F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** Spawns on ice in frozen oceans, else like other animals. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        Block below = this.worldObj.getBlock(x, y - 1, z);
        int meta = this.worldObj.getBlockMetadata(x, y - 1, z);
        List<String> on = alternateBiome(com.futureold.worldgen.platform.Biomes3D.point(this.worldObj, x, y, z)) ? data().spawnable_on_alternate
            : data().spawnable_on;
        boolean onBlock = false;
        for (String ref : on) {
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

    private static boolean alternateBiome(BiomeGenBase biome) {
        if (biome == null) {
            return false;
        }
        if (TemperatureVariants.vanilla(biome)) {
            return data().alternate_biomes.contains(biome.biomeID);
        }
        return BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.OCEAN)
            && BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SNOWY);
    }

    // ------------------------------------------------------------------ anger (NeutralMob)

    /** PERSISTENT_ANGER_TIME: 20 to 39 s. */
    @Override
    public void startPersistentAngerTimer() {
        setTimeToRemainAngry(400 + this.rand.nextInt(381));
    }

    @Override
    public long getPersistentAngerEndTime() {
        return this.persistentAngerEndTime;
    }

    @Override
    public void setPersistentAngerEndTime(long endTime) {
        this.persistentAngerEndTime = endTime;
    }

    @Override
    public EntityReference getPersistentAngerTarget() {
        return this.persistentAngerTarget;
    }

    @Override
    public void setPersistentAngerTarget(EntityReference target) {
        this.persistentAngerTarget = target;
    }

    // ------------------------------------------------------------------ standing

    public boolean isStanding() {
        return this.dataWatcher.getWatchableObjectByte(DATA_STANDING_ID) != 0;
    }

    public void setStanding(boolean value) {
        this.dataWatcher.updateObject(DATA_STANDING_ID, (byte) (value ? 1 : 0));
    }

    public float getStandingAnimationScale(float a) {
        return (this.clientSideStandAnimationO + (this.clientSideStandAnimation - this.clientSideStandAnimationO) * a)
            / STAND_ANIMATION_TICKS;
    }

    /** tick: the client's stand (its size with it), the warning's wait, the anger kept up on the server. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            if (this.clientSideStandAnimation != this.clientSideStandAnimationO) {
                updateSize(isChild());
            }
            this.clientSideStandAnimationO = this.clientSideStandAnimation;
            if (isStanding()) {
                this.clientSideStandAnimation = MathHelper
                    .clamp_float(this.clientSideStandAnimation + 1.0F, 0.0F, STAND_ANIMATION_TICKS);
            } else {
                this.clientSideStandAnimation = MathHelper
                    .clamp_float(this.clientSideStandAnimation - 1.0F, 0.0F, STAND_ANIMATION_TICKS);
            }
        }
        if (this.warningSoundTicks > 0) {
            this.warningSoundTicks--;
        }
        if (!this.worldObj.isRemote) {
            updatePersistentAnger(true);
        }
    }

    // ------------------------------------------------------------------ movement

    /** Uses 26.3's water check so a baby is seen in water too. */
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

    /** Swims at 26.3's speed in water; 1.7.10 movement elsewhere and on the client. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote || !isInWater() || handleLavaMovement()) {
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
        double oldY = this.posY;
        boolean isFalling = this.motionY <= 0.0D;
        float slowDown = isSprinting() ? 0.9F : 0.98F;
        // moveRelative(0.02, input): the input, its length at most 1, times the speed, turned by the yaw
        float yya = this.ai.yya;
        float input = strafe * strafe + yya * yya + forward * forward;
        if (input >= 1.0E-7F) {
            float len = MathHelper.sqrt_float(input);
            if (len < 1.0F) {
                len = 1.0F;
            }
            float f = 0.02F / len;
            float xa = strafe * f;
            float za = forward * f;
            float sin = MathHelper.sin(this.rotationYaw * (float) Math.PI / 180.0F);
            float cos = MathHelper.cos(this.rotationYaw * (float) Math.PI / 180.0F);
            this.motionX += xa * cos - za * sin;
            this.motionY += yya * f;
            this.motionZ += za * cos + xa * sin;
        }
        moveEntity(this.motionX, this.motionY, this.motionZ);
        if (this.isCollidedHorizontally && isOnLadder()) {
            this.motionY = 0.2D;
        }
        this.motionX *= slowDown;
        this.motionY *= 0.8F;
        this.motionZ *= slowDown;
        // getFluidFallingAdjustedMovement (gravity 0.08)
        double baseGravity = 0.08D;
        if (!isSprinting()) {
            this.motionY = isFalling && Math.abs(this.motionY - 0.005D) >= 0.003D
                && Math.abs(this.motionY - baseGravity / 16.0D) < 0.003D ? -0.003D : this.motionY - baseGravity / 16.0D;
        }
        // jumpOutOfFluid
        if (this.isCollidedHorizontally
            && isOffsetPositionInLiquid(this.motionX, this.motionY + 0.6D - this.posY + oldY, this.motionZ)) {
            this.motionY = 0.3D;
        }
        // LivingEntity's limb swing (1.7.10's moveEntityWithHeading's end)
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float swing = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
        if (swing > 1.0F) {
            swing = 1.0F;
        }
        this.limbSwingAmount += (swing - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    // ------------------------------------------------------------------ fighting

    /** Mob.doHurtTarget. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        return this.ai.doHurtTarget(target);
    }

    /** playWarningSound: its roar, then 2 s before another. */
    void playWarningSound() {
        if (this.warningSoundTicks <= 0) {
            playSound(FutureOld.MOD_ID + ":entity.polar_bear.warning", getSoundVolume(), getSoundPitch());
            this.warningSoundTicks = 40;
        }
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + (isChild() ? ":entity.polar_bear.ambient_baby" : ":entity.polar_bear.ambient");
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.polar_bear.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.polar_bear.death";
    }

    /** playStepSound: its step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(FutureOld.MOD_ID + ":entity.polar_bear.step", 0.15F, 1.0F);
    }

    // ------------------------------------------------------------------ drops

    @Override
    public void onDeath(DamageSource source) {
        this.deathSource = source;
        super.onDeath(source);
    }

    /** Drops cod or salmon, cooked if it burns or is killed with Fire Aspect. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int meta = this.rand.nextInt(4) < 3 ? 0 : 1;
        int n = this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        if (n > 0) {
            Item item = smeltsLoot() ? Items.cooked_fished : Items.fish;
            entityDropItem(new ItemStack(item, n, meta), 0.0F);
        }
    }

    /** furnace_smelt's condition: it is on fire, or the direct attacker's weapon has fire aspect (smelts_loot). */
    private boolean smeltsLoot() {
        if (isBurning()) {
            return true;
        }
        Entity direct = this.deathSource == null ? null : this.deathSource.getSourceOfDamage();
        return direct instanceof EntityLivingBase && EnchantmentHelper
            .getEnchantmentLevel(Enchantment.fireAspect.effectId, ((EntityLivingBase) direct).getHeldItem()) > 0;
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
        addPersistentAngerSaveData(tag);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        readPersistentAngerSaveData(tag);
    }

    // ------------------------------------------------------------------ goals

    /** PanicGoal with its causes: a baby's any panic cause, an adult's only the environment's. */
    private final class PolarBearPanicGoal extends Goals.Panic {

        PolarBearPanicGoal(double speedModifier) {
            super(EntityPolarBear.this.ai, speedModifier);
        }

        @Override
        protected boolean shouldPanic() {
            DamageSource source = this.ai.getLastDamageSource();
            return source != null
                && (isChild() ? Goals.isPanicCause(source) : Goals.isPanicEnvironmentalCause(source));
        }
    }

    /** PolarBearHurtByTargetGoal: a baby alerts the grown bears and gives up its own target. */
    private final class PolarBearHurtByTargetGoal extends Goals.HurtByTarget {

        PolarBearHurtByTargetGoal() {
            super(EntityPolarBear.this.ai);
        }

        @Override
        public void start() {
            super.start();
            if (isChild()) {
                alertOthers();
                stop();
            }
        }

        @Override
        protected void alertOther(EntityCreature other, EntityLivingBase hurtByMob) {
            if (other instanceof EntityPolarBear && !other.isChild()) {
                super.alertOther(other, hurtByMob);
            }
        }
    }

    /** Attacks the nearest player while a cub is near. */
    private final class PolarBearAttackPlayersGoal extends Goals.NearestAttackableTarget {

        PolarBearAttackPlayersGoal() {
            super(EntityPolarBear.this.ai, EntityPlayer.class, 20, true, null);
        }

        @Override
        public boolean canUse() {
            if (isChild()) {
                return false;
            }
            if (super.canUse()) {
                AxisAlignedBB box = EntityPolarBear.this.boundingBox.expand(8.0D, 4.0D, 8.0D);
                for (Object o : EntityPolarBear.this.worldObj.getEntitiesWithinAABB(EntityPolarBear.class, box)) {
                    if (((EntityPolarBear) o).isChild()) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        protected double getFollowDistance() {
            return super.getFollowDistance() * 0.5D;
        }
    }

    /** Stands up and roars just before it strikes. */
    private final class PolarBearMeleeAttackGoal extends Goals.MeleeAttack {

        PolarBearMeleeAttackGoal() {
            super(EntityPolarBear.this.ai, 1.25D, true);
        }

        @Override
        protected void checkAndPerformAttack(EntityLivingBase target) {
            if (canPerformAttack(target)) {
                resetAttackCooldown();
                attackEntityAsMob(target);
                setStanding(false);
            } else if (getDistanceSqToEntity(target) < (target.width + 3.0F) * (target.width + 3.0F)) {
                if (isTimeToAttack()) {
                    setStanding(false);
                    resetAttackCooldown();
                }
                if (getTicksUntilNextAttack() <= 10) {
                    setStanding(true);
                    playWarningSound();
                }
            } else {
                resetAttackCooldown();
                setStanding(false);
            }
        }

        @Override
        public void stop() {
            setStanding(false);
            super.stop();
        }
    }
}
