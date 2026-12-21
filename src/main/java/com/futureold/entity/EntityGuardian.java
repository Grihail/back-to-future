package com.futureold.entity;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.futureold.entity.ai.WaterBoundPathNavigation;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Guardian: swims in water, fires its beam at players, squid and axolotls, thorns when not swimming. */
public class EntityGuardian extends EntityMob implements AiMob, Preview {

    protected static final int ATTACK_TIME = 80;
    private static final int DATA_ID_MOVING = 16;
    private static final int DATA_ID_ATTACK_TARGET = 17;

    protected final MobAi ai;
    protected final Goals.RandomStroll randomStrollGoal;
    private float clientSideTailAnimation;
    private float clientSideTailAnimationO;
    private float clientSideTailAnimationSpeed;
    private float clientSideSpikesAnimation;
    private float clientSideSpikesAnimationO;
    private EntityLivingBase clientSideCachedAttackTarget;
    private int clientSideAttackTime;
    private boolean clientSideTouchedGround;
    /** The attack target's id last seen (onSyncedDataUpdated: 1.7.10's watcher tells no one). */
    private int clientSideAttackTargetId;
    private DamageSource deathSource;

    public EntityGuardian(World world) {
        super(world);
        setSize(0.85F, 0.85F);
        this.experienceValue = 10;
        this.ai = new MobAi(this);
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        this.ai.moveControl = new GuardianMoveControl();
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new WaterBoundPathNavigation(this.ai);
        this.clientSideTailAnimation = this.rand.nextFloat();
        this.clientSideTailAnimationO = this.clientSideTailAnimation;
        // registerGoals
        Goals.MoveTowardsRestriction goal = new Goals.MoveTowardsRestriction(this.ai, 1.0D);
        this.randomStrollGoal = new Goals.RandomStroll(this.ai, 1.0D, 80, true);
        this.ai.goalSelector.addGoal(4, new GuardianAttackGoal());
        this.ai.goalSelector.addGoal(5, goal);
        this.ai.goalSelector.addGoal(7, this.randomStrollGoal);
        this.ai.goalSelector.addGoal(8, new Goals.LookAtPlayer(this.ai, 8.0F));
        this.ai.goalSelector.addGoal(8, new Goals.LookAtPlayer(this.ai, EntityGuardian.class, 12.0F, 0.01F));
        this.ai.goalSelector.addGoal(9, new Goals.RandomLookAround(this.ai));
        this.randomStrollGoal.setFlags(Goal.MOVE | Goal.LOOK);
        goal.setFlags(Goal.MOVE | Goal.LOOK);
        this.ai.targetSelector.addGoal(
            1,
            new Goals.NearestAttackableTarget(this.ai, EntityLivingBase.class, 10, true, this::isAttackable));
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityGuardian.class, "guardian", 39, mod, 128, 3, true);
    }

    /** GuardianAttackSelector: players, squid and axolotls more than 3 away. */
    private boolean isAttackable(EntityLivingBase target) {
        return (target instanceof EntityPlayer || target instanceof EntitySquid || target instanceof EntityAxolotl)
            && target.getDistanceSqToEntity(this) > 9.0D;
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** createAttributes: Monster's (follow range 16), health 30, speed 0.5, attack 6. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.5D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
    }

    @Override
    public float getEyeHeight() {
        return 0.425F;
    }

    /** getMaxHeadXRot: 180. */
    @Override
    public int getMaxHeadXRot() {
        return 180;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_ID_MOVING, (byte) 0);
        this.dataWatcher.addObject(DATA_ID_ATTACK_TARGET, 0);
    }

    public boolean isMoving() {
        return this.dataWatcher.getWatchableObjectByte(DATA_ID_MOVING) != 0;
    }

    public void setMoving(boolean value) {
        this.dataWatcher.updateObject(DATA_ID_MOVING, (byte) (value ? 1 : 0));
    }

    public int getAttackDuration() {
        return ATTACK_TIME;
    }

    private void setActiveAttackTarget(int entityId) {
        this.dataWatcher.updateObject(DATA_ID_ATTACK_TARGET, entityId);
    }

    public boolean hasActiveAttackTarget() {
        return this.dataWatcher.getWatchableObjectInt(DATA_ID_ATTACK_TARGET) != 0;
    }

    /** getActiveAttackTarget: the client's is found by its id once (and kept), the server's is its target. */
    public EntityLivingBase getActiveAttackTarget() {
        if (!hasActiveAttackTarget()) {
            return null;
        }
        if (this.worldObj.isRemote) {
            if (this.clientSideCachedAttackTarget != null) {
                return this.clientSideCachedAttackTarget;
            }
            Entity e = this.worldObj.getEntityByID(this.dataWatcher.getWatchableObjectInt(DATA_ID_ATTACK_TARGET));
            if (e instanceof EntityLivingBase) {
                this.clientSideCachedAttackTarget = (EntityLivingBase) e;
                return this.clientSideCachedAttackTarget;
            }
            return null;
        }
        return this.ai.getTarget();
    }

    // ------------------------------------------------------------------ sounds

    /** getAmbientSoundInterval: 160. */
    @Override
    public int getTalkInterval() {
        return 160;
    }

    @Override
    protected String getLivingSound() {
        return sound(isInWater() ? "ambient" : "ambient_land");
    }

    @Override
    protected String getHurtSound() {
        return sound(isInWater() ? "hurt" : "hurt_land");
    }

    @Override
    protected String getDeathSound() {
        return sound(isInWater() ? "death" : "death_land");
    }

    protected String getFlopSound() {
        return sound("flop");
    }

    /** A sound of its kind (entity.guardian.*; the elder's own). */
    protected String sound(String name) {
        return FutureOld.MOD_ID + ":entity.guardian." + name;
    }

    /** MovementEmission.EVENTS: no step sounds. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    /** getWalkTargetValue: water is worth 10 and its light less a half, else Monster's (darker is better). */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return RandomPos.isWater(this.worldObj, x, y, z) ? 10.0F + this.worldObj.getLightBrightness(x, y, z) - 0.5F
            : 0.5F - this.worldObj.getLightBrightness(x, y, z);
    }

    /** can_breathe_under_water: it never drowns. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    // ------------------------------------------------------------------ tick

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(this::customServerAiStep);
        this.isJumping = this.ai.jumping;
    }

    /** Mob.customServerAiStep (the elder curses players about). */
    protected void customServerAiStep() {}

    /** Tail, spikes, bubbles and beam on the client; full air in water, hops on land. */
    @Override
    public void onLivingUpdate() {
        if (isEntityAlive()) {
            if (this.worldObj.isRemote) {
                clientTick();
            }
            if (isInWater()) {
                setAir(300);
            } else if (this.onGround && !this.worldObj.isRemote) {
                this.motionX += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
                this.motionY += 0.5D;
                this.motionZ += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.4F;
                this.rotationYaw = this.rand.nextFloat() * 360.0F;
                this.onGround = false;
                this.isAirBorne = true;
                this.velocityChanged = true;
            }
            if (hasActiveAttackTarget()) {
                this.rotationYaw = this.rotationYawHead;
            }
        }
        super.onLivingUpdate();
    }

    private void clientTick() {
        int targetId = this.dataWatcher.getWatchableObjectInt(DATA_ID_ATTACK_TARGET);
        if (targetId != this.clientSideAttackTargetId) {
            // onSyncedDataUpdated(DATA_ID_ATTACK_TARGET)
            this.clientSideAttackTargetId = targetId;
            this.clientSideAttackTime = 0;
            this.clientSideCachedAttackTarget = null;
        }
        this.clientSideTailAnimationO = this.clientSideTailAnimation;
        if (!isInWater()) {
            this.clientSideTailAnimationSpeed = 2.0F;
            double dy = this.posY - this.prevPosY;
            if (dy > 0.0D && this.clientSideTouchedGround) {
                this.worldObj.playSound(this.posX, this.posY, this.posZ, getFlopSound(), 1.0F, 1.0F, false);
            }
            this.clientSideTouchedGround = dy < 0.0D && World.doesBlockHaveSolidTopSurface(
                this.worldObj,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY) - 1,
                MathHelper.floor_double(this.posZ));
        } else if (isMoving()) {
            if (this.clientSideTailAnimationSpeed < 0.5F) {
                this.clientSideTailAnimationSpeed = 4.0F;
            } else {
                this.clientSideTailAnimationSpeed += (0.5F - this.clientSideTailAnimationSpeed) * 0.1F;
            }
        } else {
            this.clientSideTailAnimationSpeed += (0.125F - this.clientSideTailAnimationSpeed) * 0.2F;
        }
        this.clientSideTailAnimation += this.clientSideTailAnimationSpeed;
        this.clientSideSpikesAnimationO = this.clientSideSpikesAnimation;
        if (!isInWater()) {
            this.clientSideSpikesAnimation = this.rand.nextFloat();
        } else if (isMoving()) {
            this.clientSideSpikesAnimation += (0.0F - this.clientSideSpikesAnimation) * 0.25F;
        } else {
            this.clientSideSpikesAnimation += (1.0F - this.clientSideSpikesAnimation) * 0.06F;
        }
        if (isMoving() && isInWater()) {
            Vec3 view = viewVector(0.0F);
            for (int i = 0; i < 2; i++) {
                this.worldObj.spawnParticle(
                    "bubble",
                    this.posX + this.width * (2.0D * this.rand.nextDouble() - 1.0D) * 0.5D - view.xCoord * 1.5D,
                    this.posY + this.height * this.rand.nextDouble() - view.yCoord * 1.5D,
                    this.posZ + this.width * (2.0D * this.rand.nextDouble() - 1.0D) * 0.5D - view.zCoord * 1.5D,
                    0.0D,
                    0.0D,
                    0.0D);
            }
        }
        if (hasActiveAttackTarget()) {
            if (this.clientSideAttackTime < getAttackDuration()) {
                this.clientSideAttackTime++;
            }
            EntityLivingBase target = getActiveAttackTarget();
            if (target != null) {
                this.ai.lookControl.setLookAt(target, 90.0F, 90.0F);
                this.ai.lookControl.tick();
                double at = getAttackAnimationScale(0.0F);
                double eyeY = this.posY + getEyeHeight();
                double dx = target.posX - this.posX;
                double dy = target.boundingBox.minY + target.height * 0.5D - eyeY;
                double dz = target.posZ - this.posZ;
                double dd = Math.sqrt(dx * dx + dy * dy + dz * dz);
                dx /= dd;
                dy /= dd;
                dz /= dd;
                double dist = this.rand.nextDouble();
                while (dist < dd) {
                    dist += 1.8D - at + this.rand.nextDouble() * (1.7D - at);
                    this.worldObj.spawnParticle(
                        "bubble",
                        this.posX + dx * dist,
                        eyeY + dy * dist,
                        this.posZ + dz * dist,
                        0.0D,
                        0.0D,
                        0.0D);
                }
            }
        }
    }

    /** LivingEntity.getViewVector: by its pitch and its head's turn between the ticks. */
    public Vec3 viewVector(float a) {
        float xRot = (this.prevRotationPitch + (this.rotationPitch - this.prevRotationPitch) * a)
            * (float) (Math.PI / 180.0D);
        float yRot = -(this.prevRotationYawHead
            + MobAi.wrapDegrees(this.rotationYawHead - this.prevRotationYawHead) * a) * (float) (Math.PI / 180.0D);
        float yCos = MathHelper.cos(yRot);
        float ySin = MathHelper.sin(yRot);
        float xCos = MathHelper.cos(xRot);
        float xSin = MathHelper.sin(xRot);
        return Vec3.createVectorHelper(ySin * xCos, -xSin, yCos * xCos);
    }

    /** clientTick of one idling in water: the tail at 0.125 a tick, the spikes out (their animation at 1). */
    @Override
    public void previewAt(float ticks) {
        this.clientSideTailAnimationO = this.clientSideTailAnimation = ticks * 0.125F;
        this.clientSideSpikesAnimationO = this.clientSideSpikesAnimation = 1.0F;
    }

    public float getTailAnimation(float a) {
        return this.clientSideTailAnimationO + (this.clientSideTailAnimation - this.clientSideTailAnimationO) * a;
    }

    public float getSpikesAnimation(float a) {
        return this.clientSideSpikesAnimationO + (this.clientSideSpikesAnimation - this.clientSideSpikesAnimationO) * a;
    }

    public float getAttackAnimationScale(float a) {
        return (this.clientSideAttackTime + a) / getAttackDuration();
    }

    public float getClientSideAttackTime() {
        return this.clientSideAttackTime;
    }

    /** handleEntityEvent 21: the beam's sound (ClientPacketListener: GuardianAttackSoundInstance). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 21) {
            FutureOld.proxy.guardianAttackSound(this);
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** Only the server moves it; in water it swims slowly and sinks while idle. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateLimbs();
            return;
        }
        if (isInWater()) {
            moveRelative(0.1F, strafe, this.ai.yya, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            if (!isMoving() && this.ai.getTarget() == null) {
                this.motionY -= 0.005D;
            }
            updateLimbs();
        } else {
            super.moveEntityWithHeading(strafe, forward);
        }
    }

    private void updateLimbs() {
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        // calculateEntityAnimation(false): it is no FlyingAnimal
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

    /** In water by 26.3's test, since 1.7.10's misses a guardian half out at the surface. */
    @Override
    public boolean handleWaterMovement() {
        if (!Goals.touchesWater(this)) {
            return super.handleWaterMovement();
        }
        this.worldObj
            .handleMaterialAcceleration(this.boundingBox.contract(0.001D, 0.001D, 0.001D), Material.water, this);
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

    // ------------------------------------------------------------------ hurt

    /** When not swimming, hurts close attackers by 2 unless the hit was magic, thorns or an explosion. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote) {
            Entity direct = source.getSourceOfDamage();
            if (!isMoving() && !"magic".equals(source.getDamageType())
                && !"thorns".equals(source.getDamageType())
                && !source.isExplosion()
                && direct instanceof EntityLivingBase) {
                direct.attackEntityFrom(DamageSource.causeThornsDamage(this), 2.0F);
            }
            if (this.randomStrollGoal != null) {
                this.randomStrollGoal.trigger();
            }
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    @Override
    public boolean attackEntityAsMob(Entity target) {
        return this.ai.doHurtTarget(target);
    }

    // ------------------------------------------------------------------ spawning

    /** Spawns in water, not in peaceful, mostly out of the sky's sight. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        return (this.rand.nextInt(20) == 0 || !canSeeSkyFromBelowWater(x, y, z))
            && this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL
            && RandomPos.isWater(this.worldObj, x, y, z)
            && RandomPos.isWater(this.worldObj, x, y - 1, z)
            && this.worldObj.checkNoEntityCollision(this.boundingBox);
    }

    /** LevelReader.canSeeSkyFromBelowWater: sky over the sea's level, and nothing but liquids and clear blocks down. */
    private boolean canSeeSkyFromBelowWater(int x, int y, int z) {
        int seaLevel = this.worldObj.provider.getAverageGroundLevel();
        if (y >= seaLevel) {
            return this.worldObj.canBlockSeeTheSky(x, y, z);
        }
        if (!this.worldObj.canBlockSeeTheSky(x, seaLevel, z)) {
            return false;
        }
        for (int yy = seaLevel - 1; yy > y; yy--) {
            Block b = this.worldObj.getBlock(x, yy, z);
            if (b.getLightOpacity(this.worldObj, x, yy, z) > 0 && !b.getMaterial()
                .isLiquid()) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ drops

    @Override
    public void onDeath(DamageSource source) {
        this.deathSource = source;
        super.onDeath(source);
    }

    /** loot_table/entities/guardian (the elder's adds to it). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropLoot(recentlyHit, looting, 2);
    }

    /** The shards, the cod (of this weight) or crystals or nothing, and the rare fish of a player's kill. */
    protected void dropLoot(boolean recentlyHit, int looting, int codWeight) {
        int shards = this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        if (shards > 0) {
            drop(Data.get().prismarine_shard, shards);
        }
        int pick = this.rand.nextInt(codWeight + 2 + 1);
        if (pick < codWeight) {
            int n = 1 + Math.round(looting * this.rand.nextFloat());
            entityDropItem(new ItemStack(smeltsLoot() ? Items.cooked_fished : Items.fish, n, 0), 0.0F);
        } else if (pick < codWeight + 2) {
            int n = 1 + Math.round(looting * this.rand.nextFloat());
            drop(Data.get().prismarine_crystals, n);
        }
        float chance = looting > 0 ? 0.035F + 0.01F * (looting - 1) : 0.025F;
        if (recentlyHit && this.rand.nextFloat() < chance) {
            // gameplay/fishing/fish: cod 60, salmon 25, tropical fish 2, pufferfish 13 (the first two cook)
            int w = this.rand.nextInt(100);
            int meta = w < 60 ? 0 : w < 85 ? 1 : w < 87 ? 2 : 3;
            Item item = meta <= 1 && smeltsLoot() ? Items.cooked_fished : Items.fish;
            entityDropItem(new ItemStack(item, 1, meta), 0.0F);
        }
    }

    /** An item of the mod's (a reference), if the game has it. */
    protected void drop(String ref, int count) {
        ItemStack stack = ref == null ? null : Refs.stack(ref, count);
        if (stack != null) {
            entityDropItem(stack, 0.0F);
        }
    }

    /** furnace_smelt's condition: it is on fire, or the direct attacker's weapon has fire aspect (smelts_loot). */
    protected boolean smeltsLoot() {
        if (isBurning()) {
            return true;
        }
        Entity direct = this.deathSource == null ? null : this.deathSource.getSourceOfDamage();
        return direct instanceof EntityLivingBase && EnchantmentHelper
            .getEnchantmentLevel(Enchantment.fireAspect.effectId, ((EntityLivingBase) direct).getHeldItem()) > 0;
    }

    /** The rare drop is the loot table's (dropFewItems). */
    @Override
    protected void dropRareDrop(int superRare) {}

    @Override
    protected Item getDropItem() {
        return null;
    }

    /** The items of its loot (guardians.json, from the generator). */
    public static final class Data {

        public String prismarine_shard;
        public String prismarine_crystals;
        public String wet_sponge;
        public String tide_armor_trim_smithing_template;

        private static Data data;

        public static Data get() {
            if (data == null) {
                try (java.io.InputStream in = EntityGuardian.class
                    .getResourceAsStream("/assets/futureold/guardians.json")) {
                    data = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in, "UTF-8"), Data.class);
                } catch (Exception e) {
                    FutureOld.LOGGER.error("guardians.json", e);
                    data = new Data();
                }
            }
            return data;
        }
    }

    // ------------------------------------------------------------------ saving

    /** Mob's home (home_pos, home_radius), which 1.7.10 does not keep. */
    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (hasHome()) {
            ChunkCoordinates home = getHomePosition();
            tag.setInteger("home_radius", (int) func_110174_bM());
            tag.setIntArray("home_pos", new int[] { home.posX, home.posY, home.posZ });
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("home_radius")) {
            int radius = tag.getInteger("home_radius");
            int[] pos = tag.getIntArray("home_pos");
            if (radius >= 0 && pos.length == 3) {
                setHomeArea(pos[0], pos[1], pos[2], radius);
            } else if (radius >= 0) {
                setHomeArea(0, 0, 0, radius);
            }
        }
    }

    // ------------------------------------------------------------------ AI

    /** Beam attack: stops, stares and hurts the target at the end of the charge. */
    private final class GuardianAttackGoal extends Goal {

        private int attackTime;
        private final boolean elder;

        GuardianAttackGoal() {
            this.elder = EntityGuardian.this instanceof EntityElderGuardian;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase target = ai.getTarget();
            return target != null && target.isEntityAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse()
                && (this.elder || ai.getTarget() != null && getDistanceSqToEntity(ai.getTarget()) > 9.0D);
        }

        @Override
        public void start() {
            this.attackTime = -10;
            ai.navigation.stop();
            EntityLivingBase target = ai.getTarget();
            if (target != null) {
                ai.lookControl.setLookAt(target, 90.0F, 90.0F);
            }
            velocityChanged = true;
        }

        @Override
        public void stop() {
            setActiveAttackTarget(0);
            ai.setTarget(null);
            randomStrollGoal.trigger();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityLivingBase target = ai.getTarget();
            if (target == null) {
                return;
            }
            ai.navigation.stop();
            ai.lookControl.setLookAt(target, 90.0F, 90.0F);
            if (!canEntityBeSeen(target)) {
                ai.setTarget(null);
                return;
            }
            this.attackTime++;
            if (this.attackTime == 0) {
                setActiveAttackTarget(target.getEntityId());
                worldObj.setEntityState(EntityGuardian.this, (byte) 21);
            } else if (this.attackTime >= getAttackDuration()) {
                float magicDamage = 1.0F;
                if (worldObj.difficultySetting == EnumDifficulty.HARD) {
                    magicDamage += 2.0F;
                }
                if (this.elder) {
                    magicDamage += 2.0F;
                }
                target.attackEntityFrom(
                    DamageSource.causeIndirectMagicDamage(EntityGuardian.this, EntityGuardian.this),
                    magicDamage);
                ai.doHurtTarget(target);
                ai.setTarget(null);
            }
        }
    }

    /** Swim movement: turns and eases toward its target place with a wobble. */
    private final class GuardianMoveControl extends MoveControl {

        GuardianMoveControl() {
            super(EntityGuardian.this.ai);
        }

        @Override
        public void tick() {
            EntityGuardian mob = EntityGuardian.this;
            if (this.operation == Operation.MOVE_TO && !mob.ai.navigation.isDone()) {
                double dx = this.wantedX - mob.posX;
                double dy = this.wantedY - mob.posY;
                double dz = this.wantedZ - mob.posZ;
                double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double xd = dx / length;
                double yd = dy / length;
                double zd = dz / length;
                float yRotD = (float) (Math.atan2(dz, dx) * 180.0F / (float) Math.PI) - 90.0F;
                mob.rotationYaw = rotlerp(mob.rotationYaw, yRotD, 90.0F);
                mob.renderYawOffset = mob.rotationYaw;
                float targetSpeed = (float) (this.speedModifier * mob.ai.movementSpeed());
                float newSpeed = mob.ai.getSpeed() + 0.125F * (targetSpeed - mob.ai.getSpeed());
                mob.ai.setSpeed(newSpeed);
                double push = Math.sin((mob.ticksExisted + mob.getEntityId()) * 0.5D) * 0.05D;
                double cos = Math.cos(mob.rotationYaw * (float) (Math.PI / 180.0D));
                double sin = Math.sin(mob.rotationYaw * (float) (Math.PI / 180.0D));
                double yPush = Math.sin((mob.ticksExisted + mob.getEntityId()) * 0.75D) * 0.05D;
                mob.motionX += push * cos;
                mob.motionY += yPush * (sin + cos) * 0.25D + newSpeed * yd * 0.1D;
                mob.motionZ += push * sin;
                LookControl control = mob.ai.lookControl;
                double newLookX = mob.posX + xd * 2.0D;
                double newLookY = LookControl.eyeY(mob) + yd / length;
                double newLookZ = mob.posZ + zd * 2.0D;
                double oldLookX = control.getWantedX();
                double oldLookY = control.getWantedY();
                double oldLookZ = control.getWantedZ();
                if (!control.isLookingAtTarget()) {
                    oldLookX = newLookX;
                    oldLookY = newLookY;
                    oldLookZ = newLookZ;
                }
                control.setLookAt(
                    oldLookX + 0.125D * (newLookX - oldLookX),
                    oldLookY + 0.125D * (newLookY - oldLookY),
                    oldLookZ + 0.125D * (newLookZ - oldLookZ),
                    10.0F,
                    40.0F);
                mob.setMoving(true);
            } else {
                mob.ai.setSpeed(0.0F);
                mob.setMoving(false);
            }
        }
    }
}
