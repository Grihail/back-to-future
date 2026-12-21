package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.block.BlockDispenser;
import net.minecraft.block.material.Material;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.WaterBoundPathNavigation;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.NearestVisibleLivingEntities;
import com.futureold.item.ItemNautilusArmor;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

/** Base for the nautilus and zombie nautilus: tamable, saddled and steered under water with a dash. */
public abstract class EntityModNautilus extends EntityModTamable implements BrainMob {

    public static final int GUI = 9;
    private static final int DATA_DASH = 18;
    private static final int DATA_SADDLE = 19;
    private static final int DATA_BODY = 20;
    private static final int DASH_COOLDOWN_TICKS = 40;
    private static final double PASSENGER_Y = 1.1375D;

    private int dashCooldown;
    protected float playerJumpPendingScale;
    /** The one ANGRY_AT names, while it is that one (BehaviorUtils.getLivingEntityFromUUIDMemory, cached). */
    private EntityLivingBase angryAtCache;

    protected EntityModNautilus(World world) {
        super(world);
        setSize(0.875F, 0.95F);
        this.ai.moveControl = new MoveControl.SmoothSwimming(this.ai, 85, 10, 0.011F, 0.0F, true);
        this.ai.lookControl = new LookControl.SmoothSwimming(this.ai, 10);
        this.ai.navigation = new WaterBoundPathNavigation(this.ai);
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
    }

    // ------------------------------------------------------------------ data

    public static final class Data {

        /** nautilus_food, nautilus_taming_items, nautilus_bucket_food (references); the pufferfish's entity. */
        public List<String> food = Collections.emptyList();
        public List<String> taming = Collections.emptyList();
        public List<String> bucket_food = Collections.emptyList();
        /** 1.7.10's biome id -> [weight, min, max] (water creatures). */
        /** spawns_coral_variant_zombie_nautilus: 1.7.10's biome ids. */
        public List<Integer> coral = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityModNautilus.class.getResourceAsStream("/assets/futureold/nautiluses.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("nautiluses.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** isFood: untamed adults take the taming items (pufferfish), others any fish. */
    public boolean isFood(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        return !isTamed() && !isChild() ? Refs.matchesAny(data().taming, stack) : Refs.matchesAny(data().food, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    /** NautilusAi.getTemptations: nautilus_food. */
    public static boolean isTemptation(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    /** usePlayerItem: a bucket of fish leaves its water bucket (ItemUtils.createFilledResult). */
    protected void usePlayerItemNautilus(EntityPlayer player, ItemStack held) {
        if (Refs.matchesAny(data().bucket_food, held)) {
            ItemStack water = new ItemStack(Items.water_bucket);
            if (player.capabilities.isCreativeMode) {
                if (!player.inventory.hasItemStack(water)) {
                    player.inventory.addItemStackToInventory(water);
                }
                return;
            }
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, water);
            } else if (!player.inventory.addItemStackToInventory(water)) {
                player.dropPlayerItemWithRandomChoice(water, false);
            }
            return;
        }
        usePlayerItem(player, held);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_DASH, (byte) 0);
        this.dataWatcher.addObjectByDataType(DATA_SADDLE, 5);
        this.dataWatcher.addObjectByDataType(DATA_BODY, 5);
    }

    public boolean isDashing() {
        return this.dataWatcher.getWatchableObjectByte(DATA_DASH) != 0;
    }

    public void setDashing(boolean dashing) {
        this.dataWatcher.updateObject(DATA_DASH, (byte) (dashing ? 1 : 0));
    }

    public ItemStack getSaddle() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_SADDLE);
    }

    public ItemStack getBodyArmor() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_BODY);
    }

    public boolean isSaddled() {
        return getSaddle() != null;
    }

    /** setItemSlot(SADDLE), with onEquipItem: its equip sound (under water its own) and EQUIP/UNEQUIP. */
    public void setSaddle(ItemStack stack) {
        ItemStack old = getSaddle();
        setWatched(DATA_SADDLE, stack);
        if (stack != null && old == null) {
            onEquip(true, true);
        } else if (stack == null && old != null) {
            onEquip(false, true);
        }
    }

    /** setItemSlot(BODY): item.armor.equip_nautilus. */
    public void setBodyArmor(ItemStack stack) {
        ItemStack old = getBodyArmor();
        setWatched(DATA_BODY, stack);
        if (stack != null && old == null) {
            onEquip(true, false);
        } else if (stack == null && old != null) {
            onEquip(false, false);
        }
    }

    private void setWatched(int id, ItemStack stack) {
        this.dataWatcher.updateObject(id, stack == null ? null : stack.copy());
        if (stack == null) {
            this.dataWatcher.setObjectWatched(id);
        }
    }

    /** Plays the equip sound only for one already in the world, so loading a chunk does not load it again. */
    private void onEquip(boolean on, boolean saddle) {
        if (this.worldObj == null || this.worldObj.isRemote || this.ticksExisted == 0 || !this.addedToChunk) {
            return;
        }
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, on ? 5 : 4, this);
        if (on) {
            String sound = saddle
                ? isUnderWater() ? "item.nautilus_saddle_underwater_equip" : "item.nautilus_saddle_equip"
                : "item.armor.equip_nautilus";
            playSound(FutureOld.MOD_ID + ":" + sound, 1.0F, 1.0F);
        }
    }

    /** isUnderWater: its eyes in water. */
    public boolean isUnderWater() {
        return isInsideOfMaterial(Material.water);
    }

    /** canUseSlot(SADDLE/BODY): alive, grown and tamed. */
    public boolean canUseEquipmentSlots() {
        return isEntityAlive() && !isChild() && isTamed();
    }

    // ------------------------------------------------------------------ attributes and size

    /** createAttributes: Animal's (follow range 16), health 15, speed 1, attack damage 3, knockback resistance 0.3. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(15.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(1.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(0.3F);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
    }

    @Override
    public float getEyeHeight() {
        return isChild() ? 0.2751F * 0.5F : 0.2751F;
    }

    /** The armor of its body armor (the armor material's body value). */
    @Override
    public int getTotalArmorValue() {
        ItemStack body = getBodyArmor();
        return super.getTotalArmorValue() + (ItemNautilusArmor.is(body) ? ((ItemNautilusArmor) body.getItem())
            .defense() : 0);
    }

    /** The toughness of its body armor (entity/Armor). */
    public float bodyToughness() {
        ItemStack body = getBodyArmor();
        return ItemNautilusArmor.is(body) ? ((ItemNautilusArmor) body.getItem()).toughness() : 0.0F;
    }

    /** The knockback resistance of its body armor (entity/Armor). */
    public float bodyKnockbackResistance() {
        ItemStack body = getBodyArmor();
        return ItemNautilusArmor.is(body) ? ((ItemNautilusArmor) body.getItem()).knockbackResistance() : 0.0F;
    }

    /** canBeAffected: not poison. */
    @Override
    public boolean isPotionApplicable(PotionEffect effect) {
        return effect.getPotionID() != Potion.poison.id && super.isPotionApplicable(effect);
    }

    /** isPushedByFluid: not. */
    @Override
    public boolean isPushedByWater() {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /** checkSpawnObstruction: nothing in its way. */
    @Override
    public boolean getCanSpawnHere() {
        int seaLevel = this.worldObj.provider.getAverageGroundLevel() - 1;
        int y = MathHelper.floor_double(this.posY);
        int x = MathHelper.floor_double(this.posX);
        int z = MathHelper.floor_double(this.posZ);
        return y >= seaLevel - 25 && y <= seaLevel - 5
            && this.worldObj.getBlock(x, y - 1, z)
                .getMaterial() == Material.water
            && this.worldObj.getBlock(x, y + 1, z)
                .getMaterial() == Material.water
            && this.worldObj.checkNoEntityCollision(this.boundingBox);
    }

    /** An untamed one despawns unless leashed or riding. */
    @Override
    protected boolean canDespawn() {
        return !isTamed() && !getLeashed() && this.riddenByEntity == null && this.ridingEntity == null;
    }

    /** Counts in its own category's cap, water creature or monster, not by class. */
    @Override
    public boolean isCreatureType(net.minecraft.entity.EnumCreatureType type, boolean forSpawnCount) {
        if (forSpawnCount && (isNoDespawnRequired() || !canDespawn())) {
            return false;
        }
        return type == category();
    }

    protected net.minecraft.entity.EnumCreatureType category() {
        return net.minecraft.entity.EnumCreatureType.waterCreature;
    }

    /** PathfinderMob.isPanicking: the brain remembers it panics (the leash's walk to its holder waits). */
    @Override
    public boolean isPanicking() {
        return brain().hasMemoryValue(Memory.IS_PANICKING);
    }

    // ------------------------------------------------------------------ brain

    protected abstract Brain<? extends EntityModNautilus> brain();

    @Override
    public Brain<?> getBrain() {
        return brain();
    }

    /** NautilusAi.ATTACK_TARGET_CONDITIONS: forCombat, armor stands only with mob griefing. */
    protected final Predicate<EntityLivingBase> attackTargetConditions() {
        return e -> Goals.test(
            this.ai,
            e,
            true,
            0.0D,
            true,
            true,
            t -> !(t instanceof EntityArmorStand) || this.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing"));
    }

    /** initMemories: the first attack on others after 2 to 3 min. */
    protected void initMemories() {
        brain().setMemory(Memory.ATTACK_TARGET_COOLDOWN, Behaviors.sample(this.rand, 2400, 3600));
    }

    /** Its attack target: what it is angry at, else sometimes a nearby pufferfish. */
    protected Optional<EntityLivingBase> findNearestValidAttackTarget(EntityModNautilus body) {
        if (Behaviors.isBreeding(body) || !body.isInWater() || body.isChild() || body.isTamed()) {
            return Optional.empty();
        }
        EntityLivingBase angry = angryAt();
        if (angry != null && angry.isInWater()
            && com.futureold.entity.ai.brain.Sensor.isEntityAttackableIgnoringLineOfSight(body, angry)) {
            return Optional.of(angry);
        }
        Brain<?> brain = body.brain();
        if (brain.hasMemoryValue(Memory.ATTACK_TARGET_COOLDOWN)) {
            return Optional.empty();
        }
        brain.setMemory(Memory.ATTACK_TARGET_COOLDOWN, Behaviors.sample(this.rand, 2400, 3600));
        if (this.rand.nextFloat() < 0.5F) {
            return Optional.empty();
        }
        Optional<NearestVisibleLivingEntities> visible = brain.getMemory(Memory.NEAREST_VISIBLE_LIVING_ENTITIES);
        return visible.isPresent()
            ? visible.get()
                .findClosest(e -> e.isInWater() && e instanceof EntityPufferfish)
            : Optional.empty();
    }

    private EntityLivingBase angryAt() {
        Optional<UUID> id = brain().getMemory(Memory.ANGRY_AT);
        if (!id.isPresent()) {
            this.angryAtCache = null;
            return null;
        }
        if (this.angryAtCache != null && this.angryAtCache.getUniqueID()
            .equals(id.get()) && !this.angryAtCache.isDead) {
            return this.angryAtCache;
        }
        this.angryAtCache = null;
        for (Object o : this.worldObj.loadedEntityList) {
            if (o instanceof EntityLivingBase && id.get()
                .equals(((EntityLivingBase) o).getUniqueID())) {
                this.angryAtCache = (EntityLivingBase) o;
                break;
            }
        }
        return this.angryAtCache;
    }

    /** NautilusAi.setAngerTarget: angry 400 ticks at one it may attack (seen or not). */
    protected void setAngerTarget(EntityLivingBase target) {
        if (com.futureold.entity.ai.brain.Sensor.isEntityAttackableIgnoringLineOfSight(this, target)) {
            brain().eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
            brain().setMemoryWithExpiry(Memory.ANGRY_AT, target.getUniqueID(), 400L);
            this.angryAtCache = target;
        }
    }

    /** isAggravated: angry or with an attack target. */
    protected boolean isAggravated() {
        return brain().hasMemoryValue(Memory.ANGRY_AT) || brain().hasMemoryValue(Memory.ATTACK_TARGET);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote && source.getEntity() instanceof EntityLivingBase) {
            setAngerTarget((EntityLivingBase) source.getEntity());
        }
        return hurt;
    }

    /** The brain's step, then checkRestriction (TamableAnimal's after). */
    @Override
    protected void customServerAiStep() {
        tickBrain();
        checkRestriction();
    }

    protected abstract void tickBrain();

    /** Keeps a tamed one near where it was left. */
    private void checkRestriction() {
        if (!getLeashed() && this.riddenByEntity == null && isTamed()) {
            int radius = !isChild() && getSaddle() == null ? 32 : 16;
            int x = MathHelper.floor_double(this.posX);
            int y = MathHelper.floor_double(this.posY);
            int z = MathHelper.floor_double(this.posZ);
            ChunkCoordinates home = getHomePosition();
            boolean near = hasHome() && home.getDistanceSquared(x, y, z) < (radius + 8) * (radius + 8);
            if (!hasHome() || !near || radius != (int) func_110174_bM()) {
                setHomeArea(x, y, z, radius);
            }
        }
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            applyEffects();
            if (isDashing() && this.dashCooldown < 35) {
                setDashing(false);
            }
            if (this.dashCooldown > 0) {
                this.dashCooldown--;
                if (this.dashCooldown == 0) {
                    String ready = getDashReadySound();
                    if (ready != null) {
                        playSound(ready, getSoundVolume(), getSoundPitch());
                    }
                }
            }
        }
        if (this.worldObj.isRemote && isInWater()) {
            spawnBubbles();
        }
    }

    /** applyEffects: its player rider gets 3 s of the breath of the nautilus, again every 2 s. */
    private void applyEffects() {
        if (this.riddenByEntity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) this.riddenByEntity;
            boolean hasEffect = BreathOfTheNautilus.has(player);
            if (!hasEffect || this.worldObj.getTotalWorldTime() % 40L == 0L) {
                BreathOfTheNautilus.give(player, 60);
            }
        }
    }

    /** spawnBubbles: from its mouth (behind it), more the faster it goes. */
    private void spawnBubbles() {
        double speed = Math.sqrt(this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ);
        double chance = MathHelper.clamp_double(speed * 2.0D, 0.15F, 1.0D);
        if (this.rand.nextFloat() < chance) {
            float xRot = MathHelper.clamp_float(this.rotationPitch, -10.0F, 10.0F);
            Vec3 mouth = viewVector(xRot, this.rotationYaw);
            double spread = this.rand.nextDouble() * 0.8D * (1.0D + speed);
            double dx = (this.rand.nextFloat() - 0.5D) * spread;
            double dy = (this.rand.nextFloat() - 0.5D) * spread;
            double dz = (this.rand.nextFloat() - 0.5D) * spread;
            this.worldObj.spawnParticle(
                "bubble",
                this.posX - mouth.xCoord * 1.1D,
                this.posY - mouth.yCoord + 0.25D,
                this.posZ - mouth.zCoord * 1.1D,
                dx,
                dy,
                dz);
        }
    }

    /** Entity.calculateViewVector. */
    private static Vec3 viewVector(float xRot, float yRot) {
        float x = xRot * (float) (Math.PI / 180.0D);
        float y = -yRot * (float) (Math.PI / 180.0D);
        float yc = MathHelper.cos(y);
        float ys = MathHelper.sin(y);
        float xc = MathHelper.cos(x);
        float xs = MathHelper.sin(x);
        return Vec3.createVectorHelper(ys * xc, -xs, yc * xc);
    }

    // ------------------------------------------------------------------ movement

    /** The saddled player rider, else a mob riding it first. */
    @Override
    public EntityLivingBase getControllingPassenger() {
        EntityPlayer player = getControllingPlayer();
        if (player != null) {
            return player;
        }
        return this.riddenByEntity instanceof net.minecraft.entity.EntityLiving
            && !(this.riddenByEntity instanceof net.minecraft.entity.monster.EntitySlime)
            && !(this.riddenByEntity instanceof EntitySulfurCube)
                ? (EntityLivingBase) this.riddenByEntity
                : null;
    }

    /** The player that steers it: one on it while it is saddled. */
    public EntityPlayer getControllingPlayer() {
        return isSaddled() && this.riddenByEntity instanceof EntityPlayer ? (EntityPlayer) this.riddenByEntity : null;
    }

    /** Moves only on the server: by its rider or its AI, swimming in water and walking on land. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            updateLimbs();
            return;
        }
        EntityPlayer controller = getControllingPlayer();
        float up = this.ai.yya;
        float speed = this.ai.getSpeed();
        if (controller != null) {
            // getRiddenInput: forward and up by its look, backward at half
            strafe = controller.moveStrafing;
            forward = 0.0F;
            up = 0.0F;
            if (controller.moveForward != 0.0F) {
                float forwardLook = MathHelper.cos(controller.rotationPitch * (float) (Math.PI / 180.0D));
                float upLook = -MathHelper.sin(controller.rotationPitch * (float) (Math.PI / 180.0D));
                if (controller.moveForward < 0.0F) {
                    forwardLook *= -0.5F;
                    upLook *= -0.5F;
                }
                up = upLook;
                forward = forwardLook;
            }
            tickRidden(controller);
            speed = (float) (isInWater() ? 0.0325F * movementSpeed() : 0.02F * movementSpeed());
            this.ai.setSpeed(speed);
        }
        if (isInWater()) {
            moveRelative(speed, strafe, up, forward);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            updateLimbs();
        } else if (controller != null) {
            this.jumpMovementFactor = speed * 0.1F;
            setAIMoveSpeed(speed);
            super.moveEntityWithHeading(strafe, forward);
        } else {
            super.moveEntityWithHeading(strafe, forward);
        }
    }

    private double movementSpeed() {
        return getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
    }

    private void updateLimbs() {
        this.prevLimbSwingAmount = this.limbSwingAmount;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float f = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
        this.limbSwingAmount += (Math.min(f, 1.0F) - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** Turns halfway to the rider's look each tick and makes a pending dash. */
    private void tickRidden(EntityPlayer controller) {
        float yRot = this.rotationYaw;
        float diff = MathHelper.wrapAngleTo180_float(controller.rotationYaw - yRot);
        yRot += diff * 0.5F;
        this.rotationYaw = yRot;
        this.rotationPitch = controller.rotationPitch * 0.5F;
        this.prevRotationYaw = this.renderYawOffset = this.rotationYawHead = yRot;
        if (this.playerJumpPendingScale > 0.0F && !this.isJumping) {
            executeRidersJump(this.playerJumpPendingScale, controller);
        }
        this.playerJumpPendingScale = 0.0F;
    }

    /** executeRidersJump: along the rider's look, 1.2 in water (0.5 on land) times the charge and its speed. */
    private void executeRidersJump(float amount, EntityPlayer controller) {
        Vec3 look = controller.getLookVec();
        double k = (isInWater() ? 1.2F : 0.5F) * amount * movementSpeed();
        this.motionX += look.xCoord * k;
        this.motionY += look.yCoord * k;
        this.motionZ += look.zCoord * k;
        this.dashCooldown = DASH_COOLDOWN_TICKS;
        setDashing(true);
        this.velocityChanged = true;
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

    /** canJump: saddled. */
    public boolean canJump() {
        return isSaddled();
    }

    /** The rider released the jump: plays its sound and dashes if ready. */
    public void onRiderJump(int jumpAmount) {
        if (!canJump() || jumpAmount <= 0) {
            return;
        }
        if (this.dashCooldown <= 0) {
            String dash = getDashSound();
            if (dash != null) {
                playSound(dash, getSoundVolume(), getSoundPitch());
            }
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this.riddenByEntity);
            setDashing(true);
            this.playerJumpPendingScale = jumpAmount >= 90 ? 1.0F : 0.4F + 0.4F * jumpAmount / 90.0F;
        }
    }

    public int getJumpCooldown() {
        return this.dashCooldown;
    }

    /** Passenger attachment 1.1375 (a baby's 0.5); a player's feet 0.6 under it (as EntityModBoat's). */
    @Override
    public double getMountedYOffset() {
        return (isChild() ? 0.5D : PASSENGER_Y) - 0.6D + 0.5D;
    }

    @Override
    public boolean shouldDismountInWater(Entity rider) {
        return false;
    }

    // ------------------------------------------------------------------ interaction

    /** Shears take its armor, then its saddle; otherwise the usual interaction. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (!this.worldObj.isRemote) {
            func_110163_bv();
        }
        if (stack != null && stack.getItem() == Items.name_tag) {
            return false;
        }
        // Entity.interact's lead: any player leashes it when it may be (1.7.10 lets only the owner leash a tamed one)
        if (stack != null && stack.getItem() == Items.lead && !(getLeashedToEntity() instanceof EntityPlayer)) {
            // canHaveALeashAttachedTo: one tied elsewhere (a fence) drops that lead first
            boolean wasLeashed = getLeashed();
            if (wasLeashed ? canBeLeashedNow() : allowLeashing()) {
                if (!this.worldObj.isRemote) {
                    if (wasLeashed) {
                        clearLeashed(true, true);
                    }
                    setLeashedToEntity(player, true);
                    if (!player.capabilities.isCreativeMode) {
                        stack.stackSize--;
                    }
                }
                return true;
            }
        }
        if (stack != null && stack.getItem() == Items.shears && this.riddenByEntity == null && !player.isSneaking()) {
            ItemStack off = getBodyArmor() != null ? getBodyArmor() : getSaddle();
            if (off != null) {
                if (!this.worldObj.isRemote) {
                    boolean armor = off == getBodyArmor();
                    stack.damageItem(1, player);
                    if (armor) {
                        setBodyArmor(null);
                    } else {
                        setSaddle(null);
                    }
                    Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                    entityDropItem(off.copy(), (float) (isChild() ? 0.5D : PASSENGER_Y));
                    playSound(
                        FutureOld.MOD_ID + ":" + (armor ? "item.armor.unequip_nautilus" : "item.saddle.unequip"),
                        1.0F,
                        1.0F);
                }
                return true;
            }
        }
        return mobInteract(player, stack);
    }

    private boolean mobInteract(EntityPlayer player, ItemStack stack) {
        if (isChild()) {
            return animalInteract(player, stack);
        }
        if (isTamed() && player.isSneaking()) {
            openCustomInventoryScreen(player);
            return true;
        }
        if (stack != null) {
            if (!isTamed() && isFood(stack)) {
                if (!this.worldObj.isRemote) {
                    usePlayerItemNautilus(player, stack);
                    tryToTame(player);
                }
                return true;
            }
            if (isFood(stack) && getHealth() < getMaxHealth()) {
                // TamableAnimal.feed(2, 1): twice its food, else 1
                float heal = stack.getItem() instanceof ItemFood
                    ? 2.0F * ((ItemFood) stack.getItem()).func_150905_g(stack)
                    : 1.0F;
                usePlayerItemNautilus(player, stack);
                heal(heal);
                playEatingSound();
                return true;
            }
            // Item.interactLivingEntity: a saddle or nautilus armor on a tamed adult (equipOnInteract)
            if (canUseEquipmentSlots()) {
                if (stack.getItem() == Items.saddle && getSaddle() == null) {
                    if (!this.worldObj.isRemote) {
                        ItemStack one = stack.copy();
                        one.stackSize = 1;
                        usePlayerItem(player, stack);
                        setSaddle(one);
                    }
                    return true;
                }
                if (ItemNautilusArmor.is(stack) && getBodyArmor() == null) {
                    if (!this.worldObj.isRemote) {
                        ItemStack one = stack.copy();
                        one.stackSize = 1;
                        usePlayerItem(player, stack);
                        setBodyArmor(one);
                    }
                    return true;
                }
            }
        }
        if (isTamed() && !player.isSneaking() && !isFood(stack)) {
            doPlayerRide(player);
            return true;
        }
        return animalInteract(player, stack);
    }

    /** Animal.mobInteract: food makes a grown one at age 0 fall in love, or a baby grow a tenth of what it has left. */
    private boolean animalInteract(EntityPlayer player, ItemStack stack) {
        if (stack != null && isFood(stack)) {
            int age = getGrowingAge();
            if (!this.worldObj.isRemote && age == 0 && !isInLove()) {
                usePlayerItemNautilus(player, stack);
                func_146082_f(player);
                playEatingSound();
                return true;
            }
            if (AgeLock.canAgeUp(this)) {
                usePlayerItemNautilus(player, stack);
                if (!this.worldObj.isRemote) {
                    addGrowth((int) ((-age / 20) * 0.1F));
                }
                playEatingSound();
                return true;
            }
            if (this.worldObj.isRemote) {
                return true;
            }
        }
        return false;
    }

    /** tryToTame: 1 in 3 tamed (its path stopped, hearts), else smoke; its eating sound. */
    private void tryToTame(EntityPlayer player) {
        if (this.rand.nextInt(3) == 0) {
            tame(player);
            this.ai.navigation.stop();
            this.worldObj.setEntityState(this, (byte) 7);
        } else {
            this.worldObj.setEntityState(this, (byte) 6);
        }
        playEatingSound();
    }

    /** doPlayerRide: on it, its home dropped if no one is. */
    protected void doPlayerRide(EntityPlayer player) {
        if (!this.worldObj.isRemote && this.riddenByEntity == null) {
            player.mountEntity(this);
            if (this.riddenByEntity == null) {
                detachHome();
            }
        }
    }

    /** openCustomInventoryScreen: tamed, not ridden by another. */
    public void openCustomInventoryScreen(EntityPlayer player) {
        if (!this.worldObj.isRemote && (this.riddenByEntity == null || this.riddenByEntity == player) && isTamed()) {
            player.openGui(FutureOld.instance, GUI, this.worldObj, getEntityId(), 0, 0);
        }
    }

    /** canBeLeashed: not aggravated. */
    @Override
    public boolean allowLeashing() {
        return canBeLeashedNow() && super.allowLeashing();
    }

    /** canBeLeashed of 26.3 (whether or not it is leashed now). */
    protected boolean canBeLeashedNow() {
        return !isAggravated();
    }

    // ------------------------------------------------------------------ spawning, breeding, sounds

    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        initMemories();
        return super.onSpawnWithEgg(groupData);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return null;
    }

    protected String getDashSound() {
        return null;
    }

    protected String getDashReadySound() {
        return null;
    }

    /** playStepSound: none. */
    @Override
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {}

    /** Its saddle and armor drop (guaranteed). */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        if (getSaddle() != null) {
            entityDropItem(getSaddle().copy(), 0.0F);
            setSaddle(null);
        }
        if (getBodyArmor() != null) {
            entityDropItem(getBodyArmor().copy(), 0.0F);
            setBodyArmor(null);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        // Mob's equipment: "equipment" {saddle, body}
        NBTTagCompound equipment = new NBTTagCompound();
        if (getSaddle() != null) {
            equipment.setTag("saddle", getSaddle().writeToNBT(new NBTTagCompound()));
        }
        if (getBodyArmor() != null) {
            equipment.setTag("body", getBodyArmor().writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("equipment", equipment);
        tag.setTag("Brain", brain().save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        setSaddle(equipment.hasKey("saddle") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("saddle")) : null);
        setBodyArmor(equipment.hasKey("body") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("body")) : null);
        brain().load(tag.getCompoundTag("Brain"));
    }

    // ------------------------------------------------------------------ dispensers

    /** The dispenser's saddle and nautilus armor: onto a tamed adult before it without one; else what it did before. */
    public static void registerDispensing() {
        Item[] items = new Item[6];
        items[0] = Items.saddle;
        int n = 1;
        for (Object o : Item.itemRegistry) {
            if (o instanceof ItemNautilusArmor && n < items.length) {
                items[n++] = (Item) o;
            }
        }
        for (int i = 0; i < n; i++) {
            IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
                .getObject(items[i]);
            BlockDispenser.dispenseBehaviorRegistry.putObject(items[i], new Dispense(old));
        }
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
            boolean saddle = stack.getItem() == Items.saddle;
            for (Object o : source.getWorld()
                .getEntitiesWithinAABB(EntityModNautilus.class, box)) {
                EntityModNautilus n = (EntityModNautilus) o;
                if (!n.canUseEquipmentSlots() || (saddle ? n.getSaddle() : n.getBodyArmor()) != null) {
                    continue;
                }
                ItemStack one = stack.splitStack(1);
                if (saddle) {
                    n.setSaddle(one);
                } else {
                    n.setBodyArmor(one);
                }
                n.func_110163_bv();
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
