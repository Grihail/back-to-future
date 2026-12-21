package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;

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
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.grihail.modernposes.api.ModernPoses;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Dolphin: swims, needs air, gives dolphin's grace, plays with items and leads players to treasure. */
public class EntityDolphin extends EntityAgeable implements AiMob {

    public static final int TOTAL_AIR_SUPPLY = 4800;
    private static final int TOTAL_MOISTNESS_LEVEL = 2400;
    private static final int DATA_GOT_FISH = 16;
    private static final int DATA_MOISTNESS = 17;
    public static final float BABY_SCALE = 0.65F;

    private final MobAi ai;
    private int[] treasurePos;
    private int forcedAge;
    private int forcedAgeTimer;

    public EntityDolphin(World world) {
        super(world);
        setSize(0.9F, 0.6F);
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl.SmoothSwimming(this.ai, 85, 10, 0.02F, 0.1F, true);
        this.ai.lookControl = new LookControl.SmoothSwimming(this.ai, 10);
        this.ai.navigation = new WaterBoundPathNavigation(this.ai);
        // AgeableWaterCreature
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        setAir(TOTAL_AIR_SUPPLY);
        // registerGoals
        this.ai.goalSelector.addGoal(0, new Goals.BreathAir(this.ai));
        this.ai.goalSelector.addGoal(0, new Goals.TryFindWater(this.ai));
        this.ai.goalSelector.addGoal(1, new SwimToTreasureGoal());
        this.ai.goalSelector.addGoal(2, new SwimWithPlayerGoal(4.0D));
        this.ai.goalSelector.addGoal(4, new Goals.RandomSwimming(this.ai, 1.0D, 10));
        this.ai.goalSelector.addGoal(4, new Goals.RandomLookAround(this.ai));
        this.ai.goalSelector.addGoal(5, new Goals.LookAtPlayer(this.ai, 6.0F));
        this.ai.goalSelector.addGoal(5, new JumpGoal(10));
        this.ai.goalSelector.addGoal(6, new Goals.MeleeAttack(this.ai, 1.2F, true));
        this.ai.goalSelector.addGoal(7, new MoveToItemGoal());
        this.ai.goalSelector.addGoal(8, new PlayWithItemsGoal());
        this.ai.goalSelector.addGoal(
            8,
            new Goals.FollowPlayerRiddenEntity(
                this.ai,
                Entity.class,
                e -> (e instanceof EntityModBoat || e instanceof EntityBoat)
                    && e.riddenByEntity instanceof EntityPlayer ? (EntityPlayer) e.riddenByEntity : null));
        this.ai.goalSelector.addGoal(
            8,
            new Goals.FollowPlayerRiddenEntity(
                this.ai,
                EntityModNautilus.class,
                e -> ((EntityModNautilus) e).getControllingPlayer()));
        this.ai.goalSelector.addGoal(9, new Goals.AvoidEntity(this.ai, EntityGuardian.class, 8.0F, 1.0D, 1.0D));
        this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai, EntityGuardian.class) {

            @Override
            public boolean canUse() {
                return !isChild() && super.canUse();
            }
        }.setAlertOthers());
    }

    /** 26.3's client tracking range: 5 chunks (the default). */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityDolphin.class, "dolphin", 30, mod, 80, 3, true);
    }

    public static final class Data {

        /** fishes (references). */
        public List<String> fishes = Collections.emptyList();
        /** 1.7.10's biome id -> [weight, min, max]. */
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityDolphin.class.getResourceAsStream("/assets/futureold/dolphins.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("dolphins.json", e);
                data = new Data();
            }
        }
        return data;
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** getMaxHeadXRot, getMaxHeadYRot: 1. */
    @Override
    public int getMaxHeadXRot() {
        return 1;
    }

    @Override
    public int getMaxHeadYRot() {
        return 1;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_GOT_FISH, (byte) 0);
        this.dataWatcher.addObject(DATA_MOISTNESS, TOTAL_MOISTNESS_LEVEL);
    }

    public boolean gotFish() {
        return this.dataWatcher.getWatchableObjectByte(DATA_GOT_FISH) != 0;
    }

    public void setGotFish(boolean gotFish) {
        this.dataWatcher.updateObject(DATA_GOT_FISH, (byte) (gotFish ? 1 : 0));
    }

    public int getMoistnessLevel() {
        return this.dataWatcher.getWatchableObjectInt(DATA_MOISTNESS);
    }

    public void setMoistnessLevel(int level) {
        this.dataWatcher.updateObject(DATA_MOISTNESS, level);
    }

    /** createAttributes: Mob's (follow range 16), health 10, speed 1.2, attack damage 3. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(1.2F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
    }

    /** BABY_DIMENSIONS: 0.65 of it (0.585 by 0.39). */
    @Override
    public void setScaleForAge(boolean child) {
        float w = child ? 0.9F * BABY_SCALE : 0.9F;
        float h = child ? 0.6F * BABY_SCALE : 0.6F;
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

    @Override
    public float getEyeHeight() {
        return isChild() ? 0.09375F : 0.3F;
    }

    /** AgeableWaterCreature.getAmbientSoundInterval: 120. */
    @Override
    public int getTalkInterval() {
        return 120;
    }

    /** isPushedByFluid: not. */
    @Override
    public boolean isPushedByWater() {
        return false;
    }

    /** canAttack: not a baby (its target is let go). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(() -> {
            if (isChild() && this.ai.getTarget() != null) {
                this.ai.setTarget(null);
            }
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

    /** Mob.doHurtTarget, with playAttackSound. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        boolean hurt = this.ai.doHurtTarget(target);
        if (hurt) {
            playSound(FutureOld.MOD_ID + ":entity.dolphin.attack", 1.0F, 1.0F);
        }
        return hurt;
    }

    // ------------------------------------------------------------------ air, water, moisture

    /** 4800 air that drops in water and refills at once out of it. */
    @Override
    public void onEntityUpdate() {
        super.onEntityUpdate();
        if (!isInsideOfMaterial(Material.water)) {
            setAir(TOTAL_AIR_SUPPLY);
        }
    }

    /** Dries out and flops on land; leaves particles while swimming. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            if (isWet()) {
                setMoistnessLevel(TOTAL_MOISTNESS_LEVEL);
            } else {
                setMoistnessLevel(getMoistnessLevel() - 1);
                if (getMoistnessLevel() <= 0) {
                    attackEntityFrom(EntityNautilus.DRY_OUT, 1.0F);
                }
                if (this.onGround) {
                    this.motionX += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.2F;
                    this.motionY += 0.5D;
                    this.motionZ += (this.rand.nextFloat() * 2.0F - 1.0F) * 0.2F;
                    this.rotationYaw = this.rand.nextFloat() * 360.0F;
                    this.onGround = false;
                    this.isAirBorne = true;
                    this.velocityChanged = true;
                }
            }
        } else if (isInWater()) {
            double dx = this.posX - this.prevPosX;
            double dy = this.posY - this.prevPosY;
            double dz = this.posZ - this.prevPosZ;
            if (dx * dx + dy * dy + dz * dz > 0.03D) {
                Vec3 view = getLook(1.0F);
                float c = MathHelper.cos(this.rotationYaw * (float) (Math.PI / 180.0D)) * 0.3F;
                float s = MathHelper.sin(this.rotationYaw * (float) (Math.PI / 180.0D)) * 0.3F;
                float multiplier = 1.2F - this.rand.nextFloat() * 0.7F;
                for (int i = 0; i < 2; i++) {
                    FutureOld.proxy.dolphinSpeed(
                        this.worldObj,
                        this.posX - view.xCoord * multiplier + c,
                        this.posY - view.yCoord,
                        this.posZ - view.zCoord * multiplier + s);
                    FutureOld.proxy.dolphinSpeed(
                        this.worldObj,
                        this.posX - view.xCoord * multiplier - c,
                        this.posY - view.yCoord,
                        this.posZ - view.zCoord * multiplier - s);
                }
            }
        }
    }

    /** handleEntityEvent 38: happy villager particles about it (it found treasure). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 38) {
            for (int i = 0; i < 7; i++) {
                this.worldObj.spawnParticle(
                    "happyVillager",
                    this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                    this.boundingBox.minY + this.rand.nextDouble() * this.height + 0.2D,
                    this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                    this.rand.nextGaussian() * 0.01D,
                    this.rand.nextGaussian() * 0.01D,
                    this.rand.nextGaussian() * 0.01D);
            }
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** Swims in water; only the server moves it. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateLimbs();
            return;
        }
        if (isInWater()) {
            moveRelative(this.ai.getSpeed(), strafe, this.ai.yya, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            if (this.ai.getTarget() == null) {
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
        float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
        this.limbSwingAmount += (Math.min(f, 1.0F) - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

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

    // ------------------------------------------------------------------ items

    /** Picks up any item into an empty mouth. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote && isEntityAlive()
            && this.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")
            && getHeldItem() == null) {
            for (Object o : this.worldObj
                .getEntitiesWithinAABB(EntityItem.class, this.boundingBox.expand(1.0D, 0.0D, 1.0D))) {
                EntityItem item = (EntityItem) o;
                if (!item.isDead && item.getEntityItem() != null && item.delayBeforeCanPickup <= 0) {
                    setCurrentItemOrArmor(0, item.getEntityItem());
                    setEquipmentDropChance(0, 2.0F);
                    onItemPickup(item, item.getEntityItem().stackSize);
                    item.setDead();
                    break;
                }
            }
        }
        // AgeableMob: the particles of a baby fed to grow
        if (!this.worldObj.isRemote && this.forcedAgeTimer > 0) {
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

    /** ALLOWED_ITEMS: with no pickup delay, alive, in water. */
    private static boolean allowed(EntityItem e) {
        return e.delayBeforeCanPickup <= 0 && e.isEntityAlive() && e.isInWater();
    }

    @SuppressWarnings("unchecked")
    private List<EntityItem> itemsNear() {
        List<EntityItem> out = new java.util.ArrayList<>();
        for (Object o : this.worldObj
            .getEntitiesWithinAABB(EntityItem.class, this.boundingBox.expand(8.0D, 8.0D, 8.0D))) {
            if (allowed((EntityItem) o)) {
                out.add((EntityItem) o);
            }
        }
        return out;
    }

    /** ItemGoal.drop: thrown from 0.3 under its eyes, along its look at 0.3 (up 1.5 times), a little aside. */
    private void drop(ItemStack stack) {
        if (stack == null) {
            return;
        }
        EntityItem thrown = new EntityItem(
            this.worldObj,
            this.posX,
            this.posY + getEyeHeight() - 0.3F,
            this.posZ,
            stack);
        thrown.delayBeforeCanPickup = 40;
        thrown.func_145799_b(getCommandSenderName());
        float dir = this.rand.nextFloat() * (float) (Math.PI * 2.0D);
        float pow2 = 0.02F * this.rand.nextFloat();
        float yaw = this.rotationYaw * (float) (Math.PI / 180.0D);
        float pitch = this.rotationPitch * (float) (Math.PI / 180.0D);
        thrown.motionX = 0.3F * -MathHelper.sin(yaw) * MathHelper.cos(pitch) + MathHelper.cos(dir) * pow2;
        thrown.motionY = 0.3F * MathHelper.sin(pitch) * 1.5F;
        thrown.motionZ = 0.3F * MathHelper.cos(yaw) * MathHelper.cos(pitch) + MathHelper.sin(dir) * pow2;
        this.worldObj.spawnEntityInWorld(thrown);
    }

    private boolean dropItem() {
        ItemStack stack = getHeldItem();
        if (stack == null) {
            return false;
        }
        drop(stack);
        setCurrentItemOrArmor(0, null);
        return true;
    }

    // ------------------------------------------------------------------ feeding

    /** fishes. */
    public static boolean isFish(ItemStack stack) {
        return Refs.matchesAny(data().fishes, stack);
    }

    /** Fish grows a baby or makes an adult ready to lead to treasure. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && isFish(stack)) {
            if (!this.worldObj.isRemote) {
                playSound(FutureOld.MOD_ID + ":entity.dolphin.eat", 1.0F, 1.0F);
            }
            if (AgeLock.canAgeUp(this)) {
                usePlayerItem(player, stack);
                if (!this.worldObj.isRemote) {
                    ageUp((int) ((-getGrowingAge() / 20) * 0.1F));
                }
            } else {
                setGotFish(true);
                usePlayerItem(player, stack);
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
        setGrowingAge(age);
        this.forcedAge += age - before;
        if (this.forcedAgeTimer == 0) {
            this.forcedAgeTimer = 40;
        }
        if (getGrowingAge() == 0) {
            setGrowingAge(this.forcedAge);
        }
    }

    /** getBreedOffspring: a dolphin (only spawn eggs ask: it never breeds). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return new EntityDolphin(this.worldObj);
    }

    // ------------------------------------------------------------------ spawning, leash, despawning

    /** AgeableMobGroupData(0.1): after the first of a group, a baby one time in 10. */
    private static final class GroupData implements IEntityLivingData {

        int groupSize;
    }

    /** finalizeSpawn: full air, level; its group's babies. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        setAir(TOTAL_AIR_SUPPLY);
        this.rotationPitch = 0.0F;
        if (!(groupData instanceof GroupData)) {
            groupData = new GroupData();
        }
        GroupData group = (GroupData) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= 0.1F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** checkSurfaceAgeableWaterCreatureSpawnRules: 13 under the sea's level to it, water below and above. */
    @Override
    public boolean getCanSpawnHere() {
        int seaLevel = this.worldObj.provider.getAverageGroundLevel() - 1;
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        return y >= seaLevel - 13 && y <= seaLevel
            && this.worldObj.getBlock(x, y - 1, z)
                .getMaterial() == Material.water
            && this.worldObj.getBlock(x, y + 1, z)
                .getMaterial() == Material.water
            && this.worldObj.checkNoEntityCollision(this.boundingBox);
    }

    /** removeWhenFarAway with Mob.requiresCustomPersistence: not leashed, ridden nor riding. */
    @Override
    protected boolean canDespawn() {
        return !getLeashed() && this.riddenByEntity == null && this.ridingEntity == null;
    }

    /** The water creatures' cap; persistent ones are not counted. */
    @Override
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        if (forSpawnCount && (isNoDespawnRequired() || !canDespawn())) {
            return false;
        }
        return type == EnumCreatureType.waterCreature;
    }

    /** Can be leashed and swims close to the holder. */
    @Override
    protected void updateLeashedState() {
        super.updateLeashedState();
        Entity holder = getLeashedToEntity();
        if (this.worldObj.isRemote || !getLeashed() || holder == null || holder.worldObj != this.worldObj) {
            return;
        }
        double distanceTo = getDistanceToEntity(holder);
        if (distanceTo > 6.0D - holder.width - this.width) {
            return;
        }
        Vec3 delta = Vec3.createVectorHelper(holder.posX - this.posX, holder.posY - this.posY, holder.posZ - this.posZ)
            .normalize();
        double scale = Math.max(distanceTo - 2.0D, 0.0D);
        this.ai.navigation.moveTo(
            this.posX + delta.xCoord * scale,
            this.posY + delta.yCoord * scale,
            this.posZ + delta.zCoord * scale,
            1.0D);
    }

    // ------------------------------------------------------------------ sounds and drops

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + (isInWater() ? ":entity.dolphin.ambient_water" : ":entity.dolphin.ambient");
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.dolphin.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.dolphin.death";
    }

    @Override
    protected String getSplashSound() {
        return FutureOld.MOD_ID + ":entity.dolphin.splash";
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity.dolphin.swim";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    /** AgeableWaterCreature: 1 to 3. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return 1 + this.rand.nextInt(3);
    }

    /** The loot table: 0 or 1 cod (and 0 to looting more), cooked if it burns. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = this.rand.nextInt(2) + Math.round(looting * this.rand.nextFloat());
        if (n > 0) {
            entityDropItem(new ItemStack(isBurning() ? Items.cooked_fished : Items.fish, n, 0), 0.0F);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("GotFish", gotFish());
        tag.setInteger("Moistness", getMoistnessLevel());
        tag.setInteger("ForcedAge", this.forcedAge);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setGotFish(tag.getBoolean("GotFish"));
        setMoistnessLevel(tag.hasKey("Moistness") ? tag.getInteger("Moistness") : TOTAL_MOISTNESS_LEVEL);
        this.forcedAge = tag.getInteger("ForcedAge");
    }

    // ------------------------------------------------------------------ goals

    /** closeToNextPos: its path's target within 12 (of its center). */
    private boolean closeToNextPos() {
        com.futureold.entity.ai.Path path = this.ai.navigation.getPath();
        if (path == null) {
            return false;
        }
        net.minecraft.util.ChunkCoordinates t = path.getTarget();
        if (t == null) {
            return false;
        }
        double dx = t.posX + 0.5D - this.posX;
        double dy = t.posY + 0.5D - this.posY;
        double dz = t.posZ + 0.5D - this.posZ;
        return dx * dx + dy * dy + dz * dz < 144.0D;
    }

    /** With a fish, swims toward the nearest shipwreck or ocean ruin within 50 chunks. */
    private final class SwimToTreasureGoal extends Goal {

        private boolean stuck;

        SwimToTreasureGoal() {
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public boolean canUse() {
            return gotFish() && getAir() >= 100;
        }

        @Override
        public boolean canContinueToUse() {
            int[] t = EntityDolphin.this.treasurePos;
            return t != null && !near(t) && !this.stuck && getAir() >= 100;
        }

        private boolean near(int[] t) {
            double dx = t[0] + 0.5D - posX;
            double dz = t[2] + 0.5D - posZ;
            double dy = MathHelper.floor_double(posY) + 0.5D - posY;
            return dx * dx + dy * dy + dz * dz < 16.0D;
        }

        @Override
        public void start() {
            this.stuck = false;
            EntityDolphin.this.ai.navigation.stop();
            int[] found = findTreasure();
            if (found != null) {
                EntityDolphin.this.treasurePos = found;
                EntityDolphin.this.worldObj.setEntityState(EntityDolphin.this, (byte) 38);
            } else {
                this.stuck = true;
            }
        }

        /** Nearest treasure structure position, or null. */
        private int[] findTreasure() {
            if (worldObj.isRemote) {
                return null;
            }
            java.util.List<String> ids = com.futureold.command.LocateData.get().structure_tags.get("dolphin_located");
            if (ids == null || ids.isEmpty()) {
                return null;
            }
            com.futureold.command.StructureLocators.Found found = com.futureold.command.StructureLocators.nearest(
                worldObj, new java.util.LinkedHashSet<>(ids), MathHelper.floor_double(posX), MathHelper.floor_double(posZ), 50,
                null);
            return found == null ? null : new int[] { found.x, 0, found.z };
        }

        @Override
        public void stop() {
            int[] t = EntityDolphin.this.treasurePos;
            if (t == null || near(t) || this.stuck) {
                setGotFish(false);
            }
        }

        @Override
        public void tick() {
            int[] t = EntityDolphin.this.treasurePos;
            if (t == null) {
                return;
            }
            if (closeToNextPos() || EntityDolphin.this.ai.navigation.isDone()) {
                Vec3 treasure = Vec3.createVectorHelper(t[0] + 0.5D, t[1] + 0.5D, t[2] + 0.5D);
                Vec3 next = RandomPos.defaultPosTowards(EntityDolphin.this, 16, 1, treasure, Math.PI / 8.0D);
                if (next == null) {
                    next = RandomPos.defaultPosTowards(EntityDolphin.this, 8, 4, treasure, Math.PI / 2.0D);
                }
                if (next != null && !RandomPos.isWater(
                    worldObj,
                    MathHelper.floor_double(next.xCoord),
                    MathHelper.floor_double(next.yCoord),
                    MathHelper.floor_double(next.zCoord))) {
                    next = RandomPos.defaultPosTowards(EntityDolphin.this, 8, 5, treasure, Math.PI / 2.0D);
                }
                if (next == null) {
                    this.stuck = true;
                    return;
                }
                EntityDolphin.this.ai.lookControl
                    .setLookAt(next.xCoord, next.yCoord, next.zCoord, getMaxHeadYRot() + 20, getMaxHeadXRot());
                EntityDolphin.this.ai.navigation.moveTo(next.xCoord, next.yCoord, next.zCoord, 1.3D);
                if (rand.nextInt(adjustedTickDelay(80)) == 0) {
                    worldObj.setEntityState(EntityDolphin.this, (byte) 38);
                }
            }
        }
    }

    /** A player's swimming (Player.isSwimming): Modern Poses' swim pose. */
    static boolean isSwimming(EntityPlayer p) {
        return p.ridingEntity == null && "swim".equals(ModernPoses.poseName(p));
    }

    /** Swims along with a nearby swimming player and gives them dolphin's grace. */
    private final class SwimWithPlayerGoal extends Goal {

        private final double speedModifier;
        private EntityPlayer player;

        SwimWithPlayerGoal(double speedModifier) {
            this.speedModifier = speedModifier;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            this.player = Goals.nearestPlayer(EntityDolphin.this.ai, false, 10.0D, false, true, null);
            return this.player != null && isSwimming(this.player) && EntityDolphin.this.ai.getTarget() != this.player;
        }

        @Override
        public boolean canContinueToUse() {
            return this.player != null && isSwimming(this.player) && getDistanceSqToEntity(this.player) < 256.0D;
        }

        @Override
        public void start() {
            DolphinsGrace.give(this.player, 100);
        }

        @Override
        public void stop() {
            this.player = null;
            EntityDolphin.this.ai.navigation.stop();
        }

        @Override
        public void tick() {
            EntityDolphin.this.ai.lookControl.setLookAt(this.player, getMaxHeadYRot() + 20, getMaxHeadXRot());
            if (getDistanceSqToEntity(this.player) < 6.25D) {
                EntityDolphin.this.ai.navigation.stop();
            } else {
                EntityDolphin.this.ai.navigation.moveTo(this.player, this.speedModifier);
            }
            if (isSwimming(this.player) && this.player.getRNG()
                .nextInt(6) == 0) {
                DolphinsGrace.give(this.player, 100);
            }
        }
    }

    /** Leaps out of the water now and then when there's room ahead. */
    private final class JumpGoal extends Goal {

        private final int[] stepsToCheck = { 0, 1, 4, 5, 6, 7 };
        private final int interval;
        private boolean breached;

        JumpGoal(int interval) {
            this.interval = reducedTickDelay(interval);
            setFlags(MOVE | JUMP);
        }

        @Override
        public boolean canUse() {
            if (rand.nextInt(this.interval) != 0) {
                return false;
            }
            int[] d = Goals.FollowPlayerRiddenEntity.horizontalStep(rotationYaw);
            int x = MathHelper.floor_double(posX);
            int y = MathHelper.floor_double(posY);
            int z = MathHelper.floor_double(posZ);
            for (int i : this.stepsToCheck) {
                int px = x + d[0] * i;
                int pz = z + d[1] * i;
                if (!RandomPos.isWater(worldObj, px, y, pz) || !worldObj.isAirBlock(px, y + 1, pz)
                    || !worldObj.isAirBlock(px, y + 2, pz)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            double yd = motionY;
            return (!(yd * yd < 0.03F) || rotationPitch == 0.0F || !(Math.abs(rotationPitch) < 10.0F) || !isInWater())
                && !onGround;
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void start() {
            int[] d = Goals.FollowPlayerRiddenEntity.horizontalStep(rotationYaw);
            motionX += d[0] * 0.6D;
            motionY += 0.7D;
            motionZ += d[1] * 0.6D;
            EntityDolphin.this.ai.navigation.stop();
        }

        @Override
        public void stop() {
            rotationPitch = 0.0F;
        }

        @Override
        public void tick() {
            boolean alreadyBreached = this.breached;
            if (!alreadyBreached) {
                this.breached = RandomPos.isWater(
                    worldObj,
                    MathHelper.floor_double(posX),
                    MathHelper.floor_double(posY),
                    MathHelper.floor_double(posZ));
            }
            if (this.breached && !alreadyBreached) {
                playSound(FutureOld.MOD_ID + ":entity.dolphin.jump", 1.0F, 1.0F);
            }
            if (motionY * motionY < 0.03F && rotationPitch != 0.0F) {
                // Mth.rotLerp(0.2, xRot, 0)
                rotationPitch = rotationPitch + 0.2F * MathHelper.wrapAngleTo180_float(0.0F - rotationPitch);
            } else if (Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ) > 1.0E-5F) {
                double horizontal = Math.sqrt(motionX * motionX + motionZ * motionZ);
                rotationPitch = (float) (Math.atan2(-motionY, horizontal) * 180.0D / Math.PI);
            }
        }
    }

    /** Swims to an item in water and plays with it. */
    private final class MoveToItemGoal extends Goal {

        private int cooldown;

        MoveToItemGoal() {
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            return this.cooldown <= ticksExisted && !itemsNear().isEmpty();
        }

        @Override
        public void stop() {
            if (dropItem()) {
                this.cooldown = ticksExisted + rand.nextInt(100);
            }
        }

        @Override
        public void start() {
            List<EntityItem> items = itemsNear();
            if (!items.isEmpty()) {
                EntityDolphin.this.ai.navigation.moveTo(items.get(0), 1.2F);
                playSound(FutureOld.MOD_ID + ":entity.dolphin.play", 1.0F, 1.0F);
            }
            this.cooldown = 0;
        }

        @Override
        public void tick() {
            List<EntityItem> items = itemsNear();
            if (!items.isEmpty()) {
                EntityDolphin.this.ai.navigation.moveTo(items.get(0), 1.2F);
            }
        }
    }

    /** PlayWithItemsGoal: with an item in its mouth, it tosses it. */
    private final class PlayWithItemsGoal extends Goal {

        @Override
        public boolean canUse() {
            return getHeldItem() != null;
        }

        @Override
        public void stop() {
            dropItem();
        }

        @Override
        public void tick() {
            dropItem();
        }
    }
}
