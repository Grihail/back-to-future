package com.futureold.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.stats.StatList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.futureold.FutureOld;
import com.futureold.block.BlockShelfMushroom;
import com.futureold.block.BlockSticky;
import com.futureold.block.Stuck;
import com.futureold.block.Vibrations;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.item.FrostWalker;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Sulfur cube: swallows a block and becomes a ball of its archetype; splits in two on death. */
public class EntitySulfurCube extends EntityAgeable implements AiMob, BucketMob {

    private static final int DATA_SIZE = 16;
    private static final int DATA_FROM_BUCKET = 17;
    private static final int DATA_MAX_FUSE = 18;
    private static final int DATA_BODY = 19;
    /** The server's onGround (26.3's clients get it from the server; 1.7.10's work it out by moving themselves). */
    private static final int DATA_ON_GROUND = 20;

    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 2;
    public static final int PICKUP_TIMER_DURATION = 100;
    private static final double PUSH_DISTANCE_THRESHOLD = 1.3F;
    private static final double MAX_PLAYER_PUSH_SPEED = 0.5D;
    private static final float PLAYER_PUSH_SPEED_SCALE_MULTIPLIER = 0.3F;
    private static final float VEHICLE_PUSH_SPEED_SCALE_MULTIPLIER = 0.16F;
    private static final float VERTICAL_PUSH_MULTIPLIER = 0.3F;
    private static final float HORIZONTAL_HIT_ANGLE_SCALE = 1.6F;
    private static final float VERTICAL_HIT_ANGLE_SCALE = 0.5F;
    private static final float VERTICAL_POSITION_ANGLE_SCALE = 0.8F;
    /** The gravity attribute's 0.08. */
    private static final double GRAVITY = 0.08D;

    private final MobAi ai;
    public float targetSquish;
    public float squish;
    public float oSquish;
    private boolean wasOnGround;
    private int pickupTimer;
    private int pushSoundCooldown;
    private boolean floatsInLiquids;
    private SulfurCubes.Explosion explosionData;
    private SulfurCubes.Knockback knockbackModifier = SulfurCubes.DEFAULT_KNOCKBACK;
    private SulfurCubes.Sounds soundSettings = SulfurCubes.DEFAULT_SOUNDS;
    private int fuse = -1;
    private int seenMaxFuse = -1;
    private int seenSize;
    private final List<SulfurCubes.ContactDamage> contactDamages = new ArrayList<>();
    /** The block the server last applied (collectEquipmentChanges' lastEquipmentItems of the body). */
    private ItemStack appliedBody;
    /** SulfurCube.activeLocationDependentEffects (26.4). */
    private final Set<SulfurCubes.LocationEffect> activeLocationEffects = new HashSet<>();
    /** LivingEntity.lastPos: the block it was last in (on the server). */
    private ChunkCoordinates lastPos;
    /** LivingEntity.jumping (its jump control's), and noJumpDelay. */
    private boolean jumping;
    private int noJumpDelay;
    private int forcedAge;
    private int forcedAgeTimer;
    private boolean lastChild;
    /** The tick a player's melee hit gave it 26.3's extra knockback: 1.7.10's own push after it is left out. */
    private int extraKnockbackTick = -1;

    public EntitySulfurCube(World world) {
        super(world);
        setSize(0.49F, 0.49F);
        this.ai = new MobAi(this);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.moveControl = new CubeMoveControl(this.ai);
        this.ai.lookControl = new CubeLookControl(this.ai);
        this.stepHeight = 0.6F;
        registerGoals();
        // EntityTypes' default size is 1; one never finalized (NEI's) is shown as an adult
        setCubeSize(MAX_SIZE, true);
    }

    public static void register(Object mod) {
        // clientTrackingRange 10
        EntityRegistry.registerModEntity(EntitySulfurCube.class, "sulfur_cube", 72, mod, 160, 3, true);
        SulfurCubes.registerDispensers();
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
        this.dataWatcher.addObject(DATA_SIZE, 1);
        this.dataWatcher.addObject(DATA_FROM_BUCKET, (byte) 0);
        this.dataWatcher.addObject(DATA_MAX_FUSE, -1);
        this.dataWatcher.addObjectByDataType(DATA_BODY, 5);
        this.dataWatcher.addObject(DATA_ON_GROUND, (byte) 0);
    }

    /** createSulfurCubeAttributes: Mob's (follow range 16), tempt range 8 (its tempt goal's); 26.3's new ones. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SulfurCubes.BOUNCINESS);
        getAttributeMap().registerAttribute(SulfurCubes.FRICTION_MODIFIER);
        getAttributeMap().registerAttribute(SulfurCubes.AIR_DRAG_MODIFIER);
        getAttributeMap().registerAttribute(SulfurCubes.EXPLOSION_KNOCKBACK_RESISTANCE);
    }

    private double attribute(IAttribute a) {
        return getEntityAttribute(a).getAttributeValue();
    }

    // ------------------------------------------------------------------ size and age

    public int getSize() {
        return this.dataWatcher.getWatchableObjectInt(DATA_SIZE);
    }

    public boolean isTiny() {
        return getSize() <= 1;
    }

    /** Sets its size, box, health and speed; a size-1 cube is a baby. */
    public void setCubeSize(int size, boolean updateHealth) {
        int actualSize = MathHelper.clamp_int(size, 1, 127);
        this.dataWatcher.updateObject(DATA_SIZE, actualSize);
        refreshDimensions();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(4 * actualSize);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.2F + 0.1F * actualSize);
        if (updateHealth) {
            setHealth(getMaxHealth());
        }
        if (updateHealth && actualSize == 1 && !isChild()) {
            setGrowingAge(-24000);
        }
    }

    /** refreshDimensions: 0.49 a side times its size, its place kept. */
    private void refreshDimensions() {
        double x = this.posX, y = this.posY, z = this.posZ;
        setScale(getSize());
        this.seenSize = getSize();
        setPosition(x, y, z);
    }

    /** Its scale is its size (EntityAgeable's of age is not); grown up (ageBoundaryReached) it is of size 2. */
    @Override
    public void setScaleForAge(boolean child) {
        if (this.dataWatcher == null) {
            return;
        }
        if (!this.worldObj.isRemote && this.lastChild && !child) {
            setCubeSize(MAX_SIZE, true);
        }
        this.lastChild = child;
    }

    @Override
    public float getEyeHeight() {
        return 0.175F * getSize();
    }

    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        // getBreedOffspring: a new one of size 1
        EntitySulfurCube child = new EntitySulfurCube(this.worldObj);
        child.setCubeSize(MIN_SIZE, true);
        return child;
    }

    /** AgeableMob.ageUp(seconds, forced): its age and forced age, the particles of being fed. */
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

    // ------------------------------------------------------------------ the swallowed block

    public ItemStack getBodyItem() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_BODY);
    }

    public boolean hasBodyItem() {
        return getBodyItem() != null;
    }

    /** setItemSlot(BODY): what collectEquipmentChanges does when it changes (on the server). */
    private void setBody(ItemStack stack) {
        ItemStack previous = this.appliedBody;
        this.dataWatcher.updateObject(DATA_BODY, stack == null ? null : stack.copy());
        if (!this.worldObj.isRemote && !ItemStack.areItemStacksEqual(previous, stack)) {
            bodyChanged(previous, stack);
            if (stack != null) {
                // turn at once, or a cube let out of a bucket would keep its old turn on clients
                snapToGrid();
            }
        }
        this.appliedBody = stack == null ? null : stack.copy();
    }

    /** Swaps goals and archetype modifiers when the held block changes. */
    private void bodyChanged(ItemStack previous, ItemStack current) {
        if (current != null) {
            this.ai.goalSelector.removeAllGoals(g -> true);
            this.ai.setSpeed(0.0F);
        } else {
            registerGoals();
        }
        for (AttributeModifier m : SulfurCubes.allModifiers()) {
            for (IAttribute a : new IAttribute[] { SharedMonsterAttributes.knockbackResistance, SulfurCubes.BOUNCINESS,
                SulfurCubes.FRICTION_MODIFIER, SulfurCubes.AIR_DRAG_MODIFIER,
                SulfurCubes.EXPLOSION_KNOCKBACK_RESISTANCE }) {
                IAttributeInstance i = getEntityAttribute(a);
                if (i.getModifier(m.getID()) != null) {
                    i.removeModifier(m);
                }
            }
        }
        this.floatsInLiquids = false;
        this.explosionData = null;
        this.contactDamages.clear();
        this.knockbackModifier = SulfurCubes.DEFAULT_KNOCKBACK;
        this.soundSettings = SulfurCubes.DEFAULT_SOUNDS;
        for (SulfurCubes.Archetype a : SulfurCubes.archetypes(current)) {
            if (a.buoyant) {
                this.floatsInLiquids = true;
            }
            if (a.explosion != null) {
                this.explosionData = a.explosion;
            }
            if (a.contact_damage != null) {
                this.contactDamages.add(a.contact_damage);
            }
            this.knockbackModifier = a.knockback;
            this.soundSettings = a.sounds;
            for (int k = 0; k < a.modifiers.size(); k++) {
                IAttributeInstance i = getEntityAttribute(SulfurCubes.attribute(a.modifiers.get(k).attribute));
                AttributeModifier m = a.built.get(k);
                if (i.getModifier(m.getID()) != null) {
                    i.removeModifier(m);
                }
                i.applyModifier(m);
            }
        }
        // maxUpStep: none while it holds one
        this.stepHeight = current != null ? 0.0F : 0.6F;
        this.activeLocationEffects.clear();
        List<SulfurCubes.Archetype> previousArchetypes = SulfurCubes.archetypes(previous);
        for (SulfurCubes.Archetype a : SulfurCubes.archetypes(current)) {
            if (previousArchetypes.contains(a)) {
                continue;
            }
            for (SulfurCubes.LocationEffect e : a.location_effects) {
                if (locationEffectRequirementsHold()) {
                    applyLocationEffect(e);
                    this.activeLocationEffects.add(e);
                }
            }
        }
    }

    /** Runs the held block's location effects while their requirements hold. */
    private void onChangedBlock() {
        for (SulfurCubes.Archetype a : SulfurCubes.archetypes(getBodyItem())) {
            for (SulfurCubes.LocationEffect e : a.location_effects) {
                if (locationEffectRequirementsHold()) {
                    applyLocationEffect(e);
                    this.activeLocationEffects.add(e);
                } else {
                    // onDeactivated: replace_disk has nothing to undo
                    this.activeLocationEffects.remove(e);
                }
            }
        }
    }

    /** The cold archetype's requirements: on the ground and not riding. */
    private boolean locationEffectRequirementsHold() {
        return this.onGround && this.ridingEntity == null;
    }

    /** ReplaceDisk.apply: a mob's only with mobGriefing. */
    private void applyLocationEffect(SulfurCubes.LocationEffect e) {
        if (this.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing")) {
            FrostWalker.freezeDisk(this, e.radius);
        }
    }

    /** The archetype's explosion: the server's (collectEquipmentChanges), worked out of the block on the client. */
    private SulfurCubes.Explosion explosion() {
        if (!this.worldObj.isRemote) {
            return this.explosionData;
        }
        for (SulfurCubes.Archetype a : SulfurCubes.archetypes(getBodyItem())) {
            if (a.explosion != null) {
                return a.explosion;
            }
        }
        return null;
    }

    public static boolean isSwallowableItem(ItemStack stack) {
        return SulfurCubes.isSwallowable(stack);
    }

    private static boolean isFood(ItemStack stack) {
        return SulfurCubes.isFood(stack);
    }

    /** An adult takes one of the stack, dropping what it held; true if it took it. */
    public boolean equipItem(ItemStack held) {
        if (isChild() || isPrimed()) {
            return false;
        }
        if (hasBodyItem()) {
            ItemStack swallowed = getBodyItem();
            if (held.getItem() == swallowed.getItem() && held.getItemDamage() == swallowed.getItemDamage()) {
                return false;
            }
            if (!this.worldObj.isRemote) {
                spawnAtTop(swallowed.copy());
            }
        }
        if (!this.worldObj.isRemote) {
            ItemStack one = held.copy();
            one.stackSize = 1;
            setBody(one);
        }
        playSound(sound("entity.sulfur_cube.absorb"), 1.0F, 1.0F);
        return true;
    }

    /** spawnAtLocation at getAttachments().getAverage(PASSENGER): its top. */
    private EntityItem spawnAtTop(ItemStack stack) {
        return entityDropItem(stack, this.height);
    }

    /** canHoldItem: nothing held, swallowable, an adult. */
    public boolean canHoldItem(ItemStack stack) {
        return !hasBodyItem() && isSwallowableItem(stack) && !isChild();
    }

    /** readyForShearing: holding a block, not lit (26.4). */
    public boolean readyForShearing() {
        return hasBodyItem() && !isPrimed();
    }

    /** shear: the block out over it; if it came out (26.4), its eject sound and nothing picked up for 100 ticks. */
    public void shear() {
        ItemStack stack = getBodyItem();
        setBody(null);
        if (stack != null && spawnAtTop(stack) != null) {
            playSound(sound("entity.sulfur_cube.eject"), 1.0F, 1.0F);
            this.pickupTimer = PICKUP_TIMER_DURATION;
        }
    }

    /** Picks up one swallowable item nearby when mob griefing is on and it holds nothing. */
    @SuppressWarnings("unchecked")
    private void pickUpLoot() {
        if (this.worldObj.isRemote || hasBodyItem() || !isEntityAlive()
            || !this.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
            return;
        }
        for (EntityItem item : (List<EntityItem>) this.worldObj
            .getEntitiesWithinAABB(EntityItem.class, this.boundingBox.expand(1.0D, 0.0D, 1.0D))) {
            ItemStack stack = item.getEntityItem();
            if (item.isDead || stack == null || stack.stackSize <= 0 || item.delayBeforeCanPickup > 0
                || !canHoldItem(stack) || this.pickupTimer > 0) {
                continue;
            }
            ItemStack one = stack.splitStack(1);
            if (stack.stackSize <= 0) {
                onItemPickup(item, 1);
                item.setDead();
            } else {
                item.setEntityItemStack(stack);
            }
            setBody(one);
            playSound(sound("entity.sulfur_cube.absorb"), 1.0F, 1.0F);
        }
    }

    // ------------------------------------------------------------------ the bucket

    public boolean fromBucket() {
        return this.dataWatcher.getWatchableObjectByte(DATA_FROM_BUCKET) != 0;
    }

    @Override
    public void setFromBucket(boolean fromBucket) {
        this.dataWatcher.updateObject(DATA_FROM_BUCKET, (byte) (fromBucket ? 1 : 0));
    }

    /** saveToBucketTag: Bucketable's, its block (SULFUR_CUBE_CONTENT), its age and age lock. */
    @Override
    public void saveToBucketTag(ItemStack bucket) {
        NBTTagCompound data = BucketMob.saveDefault(this, bucket);
        data.setInteger("age", getGrowingAge());
        data.setBoolean("age_locked", AgeLock.isLocked(this));
        if (hasBodyItem()) {
            bucket.getTagCompound()
                .setTag("sulfur_cube_content", getBodyItem().writeToNBT(new NBTTagCompound()));
        }
    }

    @Override
    public void loadFromBucketTag(NBTTagCompound data) {
        BucketMob.loadDefault(this, data);
        setGrowingAge(data.getInteger("age"));
        ((AgeLock.Lockable) this).futureold$setAgeLocked(data.getBoolean("age_locked"));
    }

    /** applyImplicitComponents of SULFUR_CUBE_CONTENT: the bucket's block in it. */
    public void setContent(ItemStack block) {
        setBody(block);
    }

    // ------------------------------------------------------------------ the fuse

    public int getFuse() {
        return this.fuse;
    }

    public boolean isPrimed() {
        return this.fuse >= 0;
    }

    public boolean canExplode() {
        return explosion() != null && isEntityAlive() && !isPrimed();
    }

    /** Lights the fuse once; it is invulnerable from then on. */
    public boolean primeTime(boolean imminent) {
        if (this.explosionData == null || !isEntityAlive() || this.worldObj.isRemote || isPrimed()) {
            return false;
        }
        int f = this.explosionData.fuse;
        int fuseTime = imminent ? this.rand.nextInt(Math.max(1, f / 4)) + f / 8 : f;
        this.fuse = fuseTime;
        this.dataWatcher.updateObject(DATA_MAX_FUSE, fuseTime);
        playSound("game.tnt.primed", getSoundVolume(), getSoundPitch());
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 10, this);
        return true;
    }

    /** Counts the fuse down and explodes at zero, leaving nothing. */
    private void tickFuse() {
        if (this.fuse > 0) {
            this.fuse--;
        }
        if (this.explosionData != null && this.fuse == 0 && !this.worldObj.isRemote) {
            clearLeashed(true, true);
            boolean griefing = this.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing");
            this.worldObj.newExplosion(
                this,
                this.posX,
                this.posY + this.height * 0.0625D,
                this.posZ,
                this.explosionData.power,
                this.explosionData.causes_fire,
                griefing);
            PotionEffects26.onKilled(this);
            super.setDead();
        }
    }

    /** primeWhenOnPoweredPosition: a signal at its block (its own or from a neighbor) lights it. */
    private void primeWhenOnPoweredPosition() {
        if (this.worldObj.isRemote || !canExplode()) {
            return;
        }
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        if (this.worldObj.getStrongestIndirectPower(x, y, z) != 0 || ownSignal(x, y, z) != 0) {
            primeTime(false);
        }
    }

    /** BlockState.getOwnSignal of a signal source: the most it gives to any side (1.7.10's isProvidingWeakPower). */
    private int ownSignal(int x, int y, int z) {
        Block b = this.worldObj.getBlock(x, y, z);
        if (!b.canProvidePower()) {
            return 0;
        }
        int best = 0;
        for (int side = 0; side < 6; side++) {
            best = Math.max(best, b.isProvidingWeakPower(this.worldObj, x, y, z, side));
        }
        return best;
    }

    // ------------------------------------------------------------------ ticking

    /** LivingEntity.checkFallDamage: landing after a fall runs onChangedBlock too (on the server). */
    @Override
    protected void fall(float distance) {
        if (!this.worldObj.isRemote && distance > 0.0F) {
            onChangedBlock();
        }
        super.fall(distance);
    }

    @Override
    public void onUpdate() {
        if (this.worldObj.isRemote) {
            int maxFuse = this.dataWatcher.getWatchableObjectInt(DATA_MAX_FUSE);
            if (maxFuse != this.seenMaxFuse) {
                // onSyncedDataUpdated(MAX_FUSE)
                this.seenMaxFuse = maxFuse;
                this.fuse = maxFuse;
            }
            if (getSize() != this.seenSize) {
                // onSyncedDataUpdated(ID_SIZE)
                refreshDimensions();
                this.rotationYaw = this.rotationYawHead;
                this.renderYawOffset = this.rotationYawHead;
            }
        }
        tickFuse();
        if (this.isDead) {
            return;
        }
        primeWhenOnPoweredPosition();
        // AbstractCubeMob.tick
        this.oSquish = this.squish;
        this.squish = this.squish + (this.targetSquish - this.squish) * 0.5F;
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DATA_ON_GROUND, (byte) (this.onGround ? 1 : 0));
        }
        boolean ground = this.worldObj.isRemote ? this.dataWatcher.getWatchableObjectByte(DATA_ON_GROUND) != 0
            : this.onGround;
        if (ground && !this.wasOnGround) {
            float size = this.width * 2.0F;
            float radius = size / 2.0F;
            for (int i = 0; i < size * 16.0F; i++) {
                float dir = this.rand.nextFloat() * (float) (Math.PI * 2);
                float d = this.rand.nextFloat() * 0.5F + 0.5F;
                float xd = MathHelper.sin(dir) * radius * d;
                float zd = MathHelper.cos(dir) * radius * d;
                if (this.worldObj.isRemote) {
                    FutureOld.proxy.sulfurCubeGoo(
                        this.worldObj,
                        this.posX + xd,
                        this.boundingBox.minY,
                        this.posZ + zd);
                }
            }
            if (!this.worldObj.isRemote) {
                playSound(
                    getSquishSound(),
                    getSoundVolume(),
                    ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F) / 0.8F);
            }
            this.targetSquish = -0.5F;
        } else if (!ground && this.wasOnGround) {
            this.targetSquish = 1.0F;
        }
        this.wasOnGround = ground;
        this.targetSquish *= 0.6F;
        if (this.worldObj.isRemote && hasBodyItem()) {
            // snap the turn to the grid every tick, since clients can drop a turn sent mid-jump
            snapToGrid();
        }
        // the cube mob's move control turns its body with it
        this.renderYawOffset = this.rotationYaw;
        this.prevRenderYawOffset = this.prevRotationYaw;
    }

    /** Mob.serverAiStep through its customServerAiStep; the jump its controls want (26.3's own, in travel). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(this::customServerAiStep);
        this.jumping = this.ai.jumping;
        this.isJumping = false;
    }

    private void customServerAiStep() {
        if (this.pickupTimer > 0) {
            this.pickupTimer--;
        }
        if (this.pushSoundCooldown > 0) {
            this.pushSoundCooldown--;
        }
    }

    @Override
    public void onLivingUpdate() {
        // LivingEntity.baseTick: onChangedBlock when its block changes
        if (!this.worldObj.isRemote) {
            ChunkCoordinates pos = new ChunkCoordinates(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ));
            if (!pos.equals(this.lastPos)) {
                this.lastPos = pos;
                onChangedBlock();
            }
        }
        super.onLivingUpdate();
        pickUpLoot();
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

    // ------------------------------------------------------------------ moving (26.3's travel, on the server)

    /** computeModifiedFriction. */
    private static float modifiedFriction(float friction, float modifier) {
        return MathHelper.clamp_float(1.0F - (1.0F - friction) * modifier, 0.0F, 1.0F);
    }

    /** omnidirectionalAirMover: while it holds a block. */
    private boolean omnidirectionalAirMover() {
        return hasBodyItem();
    }

    private float airDragModifier() {
        return (float) attribute(SulfurCubes.AIR_DRAG_MODIFIER);
    }

    /** getAirDrag. */
    private float getAirDrag() {
        return modifiedFriction(omnidirectionalAirMover() ? 0.91F : 0.98F, airDragModifier());
    }

    /** getEffectiveGravity: 0.08, slow falling's 0.01 when falling. */
    private double effectiveGravity() {
        return PotionEffects26.gravity(this, GRAVITY);
    }

    /** getFluidJumpThreshold: a fifth of its height. */
    private double fluidJumpThreshold() {
        return this.height * 0.2D;
    }

    /** Entity.getFluidHeight: how far over its feet the water (or lava) about it reaches. */
    private double fluidHeight(Material material) {
        AxisAlignedBB b = this.boundingBox;
        int x0 = MathHelper.floor_double(b.minX + 0.001D), x1 = MathHelper.ceiling_double_int(b.maxX - 0.001D);
        int y0 = MathHelper.floor_double(b.minY + 0.001D), y1 = MathHelper.ceiling_double_int(b.maxY - 0.001D);
        int z0 = MathHelper.floor_double(b.minZ + 0.001D), z1 = MathHelper.ceiling_double_int(b.maxZ - 0.001D);
        double height = 0.0D;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (this.worldObj.getBlock(x, y, z)
                        .getMaterial() != material) {
                        continue;
                    }
                    double top = y + (this.worldObj.getBlock(x, y + 1, z)
                        .getMaterial() == material ? 1.0D
                            : 1.0D - net.minecraft.block.BlockLiquid
                                .getLiquidHeightPercent(this.worldObj.getBlockMetadata(x, y, z)));
                    if (top >= b.minY + 0.001D) {
                        height = Math.max(top - (b.minY + 0.001D), height);
                    }
                }
            }
        }
        return height;
    }

    private boolean inLava() {
        return fluidHeight(Material.lava) > 0.0D;
    }

    private boolean isInLiquid() {
        return isInWater() || inLava();
    }

    /** 1.7.10 sees water only 0.4 into its box: a small cube would not; its whole box touching it is in (26.3's). */
    @Override
    public boolean handleWaterMovement() {
        boolean in = super.handleWaterMovement();
        if (!in && Goals.touchesWater(this)) {
            this.fallDistance = 0.0F;
            this.inWater = true;
            extinguish();
            in = true;
        }
        return in;
    }

    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            return;
        }
        if (this.noJumpDelay > 0) {
            this.noJumpDelay--;
        }
        if (this.jumping) {
            jumpAsLivingEntity();
        } else {
            this.noJumpDelay = 0;
        }
        if (isInLiquid()) {
            travelInFluid(strafe, forward);
        } else {
            travelInAir(strafe, forward);
        }
    }

    /** LivingEntity.aiStep's jump: from the ground (or shallow water), else up through the water or lava. */
    private void jumpAsLivingEntity() {
        boolean lava = inLava();
        double fluidHeight = lava ? fluidHeight(Material.lava) : fluidHeight(Material.water);
        boolean inWaterAndHasFluidHeight = isInWater() && fluidHeight > 0.0D;
        double threshold = fluidJumpThreshold();
        if (!inWaterAndHasFluidHeight || this.onGround && !(fluidHeight > threshold)) {
            if (!lava || this.onGround && !(fluidHeight > threshold)) {
                if ((this.onGround || inWaterAndHasFluidHeight && fluidHeight <= threshold) && this.noJumpDelay == 0) {
                    // jumpFromGround: its jump power straight up (AbstractCubeMob), with 1.7.10's jump event
                    double mx = this.motionX, mz = this.motionZ;
                    jump();
                    this.motionX = mx;
                    this.motionZ = mz;
                    this.velocityChanged = true;
                    this.noJumpDelay = 10;
                }
            } else {
                this.motionY += 0.04F;
            }
        } else {
            this.motionY += 0.04F;
        }
    }

    /** travelInAir: friction of the block under it and its friction modifier, its air drag, gravity or levitation. */
    private void travelInAir(float strafe, float forward) {
        int bx = MathHelper.floor_double(this.posX);
        int by = MathHelper.floor_double(this.boundingBox.minY - 0.500001D);
        int bz = MathHelper.floor_double(this.posZ);
        float blockFriction = this.onGround ? modifiedFriction(
            this.worldObj.getBlock(bx, by, bz).slipperiness,
            (float) attribute(SulfurCubes.FRICTION_MODIFIER)) : 1.0F;
        // handleRelativeFrictionAndCalculateMovement
        moveFlying(strafe, forward, frictionInfluencedSpeed(blockFriction));
        if (isOnLadder()) {
            // handleOnClimbable
            this.fallDistance = 0.0F;
            this.motionX = MathHelper.clamp_double(this.motionX, -0.15F, 0.15F);
            this.motionZ = MathHelper.clamp_double(this.motionZ, -0.15F, 0.15F);
            this.motionY = Math.max(this.motionY, -0.15F);
        }
        moveEntity(this.motionX, this.motionY, this.motionZ);
        double mx = this.motionX, my = this.motionY, mz = this.motionZ;
        if ((this.isCollidedHorizontally || this.jumping) && isOnLadder()) {
            my = 0.2D;
        }
        PotionEffect levitation = Levitation.of(this);
        if (levitation != null) {
            my += (0.05D * (levitation.getAmplifier() + 1) - my) * 0.2D;
        } else {
            my -= effectiveGravity();
        }
        float airDragModifier = airDragModifier();
        float airDrag = modifiedFriction(0.91F, airDragModifier);
        float friction = blockFriction * airDrag;
        float verticalFriction = omnidirectionalAirMover() ? airDrag : modifiedFriction(0.98F, airDragModifier);
        this.motionX = mx * friction;
        this.motionY = my * verticalFriction;
        this.motionZ = mz * friction;
    }

    /** getFrictionInfluencedSpeed: on the ground its speed (by slippery blocks' friction), in the air 0.02. */
    private float frictionInfluencedSpeed(float blockFriction) {
        if (this.onGround) {
            return blockFriction > 0.6F
                ? getAIMoveSpeed() * (0.21600002F / (blockFriction * blockFriction * blockFriction))
                : getAIMoveSpeed();
        }
        return 0.02F;
    }

    /** travelInFluid: in water or lava; then the buoyant ones float up by how deep they are (with a bob). */
    private void travelInFluid(float strafe, float forward) {
        boolean isFalling = this.motionY <= 0.0D;
        double oldY = this.posY;
        double baseGravity = effectiveGravity();
        boolean water = isInWater();
        if (water) {
            travelInWater(strafe, forward, baseGravity, isFalling, oldY);
        } else {
            travelInLava(strafe, forward, baseGravity, isFalling, oldY);
        }
        if (hasBodyItem() && this.floatsInLiquids) {
            float vibeAmount = 0.2F * MathHelper.sin(this.ticksExisted * 0.4F);
            double immersion = fluidHeight(water ? Material.water : Material.lava) - fluidJumpThreshold() + vibeAmount;
            if (immersion > 0.0D) {
                this.motionY += Math.min(1.0D, immersion) * 0.04F;
            }
        }
    }

    private void travelInWater(float strafe, float forward, double baseGravity, boolean isFalling, double oldY) {
        float slowDown = isSprinting() ? 0.9F : 0.8F;
        if (DolphinsGrace.has(this)) {
            slowDown = 0.96F;
        }
        moveFlying(strafe, forward, 0.02F);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        if (this.isCollidedHorizontally && isOnLadder()) {
            this.motionY = 0.2D;
        }
        this.motionX *= slowDown;
        this.motionY *= 0.8F;
        this.motionZ *= slowDown;
        fluidFallingAdjusted(baseGravity, isFalling);
        jumpOutOfFluid(oldY);
    }

    private void travelInLava(float strafe, float forward, double baseGravity, boolean isFalling, double oldY) {
        moveFlying(strafe, forward, 0.02F);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        if (fluidHeight(Material.lava) <= fluidJumpThreshold()) {
            // isInShallowFluid
            this.motionX *= 0.5D;
            this.motionY *= 0.8F;
            this.motionZ *= 0.5D;
            fluidFallingAdjusted(baseGravity, isFalling);
        } else {
            this.motionX *= 0.5D;
            this.motionY *= 0.5D;
            this.motionZ *= 0.5D;
        }
        if (baseGravity != 0.0D) {
            this.motionY -= baseGravity / 4.0D;
        }
        jumpOutOfFluid(oldY);
    }

    /** getFluidFallingAdjustedMovement. */
    private void fluidFallingAdjusted(double baseGravity, boolean isFalling) {
        if (baseGravity != 0.0D && !isSprinting()) {
            this.motionY = isFalling && Math.abs(this.motionY - 0.005D) >= 0.003D
                && Math.abs(this.motionY - baseGravity / 16.0D) < 0.003D ? -0.003D
                    : this.motionY - baseGravity / 16.0D;
        }
    }

    /** jumpOutOfFluid: against a wall with room 0.6 up, it springs out. */
    private void jumpOutOfFluid(double oldY) {
        if (this.isCollidedHorizontally
            && isOffsetPositionInLiquid(this.motionX, this.motionY + 0.6F - this.posY + oldY, this.motionZ)) {
            this.motionY = 0.3F;
        }
    }

    /** Bounces off walls, floors and ceilings by its bounciness on the server. */
    @Override
    public void moveEntity(double dx, double dy, double dz) {
        if (this.worldObj.isRemote || this.noClip || this.isInWeb || ((Stuck) this).futureold$isStuck()) {
            // a block holding it dropped its motion first (stuckSpeedMultiplier): nothing to turn back
            super.moveEntity(dx, dy, dz);
            return;
        }
        double cx = this.motionX, cy = this.motionY, cz = this.motionZ;
        double x0 = this.posX, y0 = this.posY, z0 = this.posZ;
        super.moveEntity(dx, dy, dz);
        double mx = this.posX - x0, my = this.posY - y0, mz = this.posZ - z0;
        boolean xCollision = Math.abs(mx - dx) >= 1.0E-5D;
        boolean zCollision = Math.abs(mz - dz) >= 1.0E-5D;
        boolean horizontalCollision = xCollision || zCollision;
        boolean movedVertically = Math.abs(dy) > 0.0D;
        boolean verticalCollision = this.isCollidedVertically;
        if (!(movedVertically && verticalCollision || horizontalCollision)) {
            return;
        }
        double restitution = attribute(SulfurCubes.BOUNCINESS);
        double nx = cx, ny = cy, nz = cz;
        if (xCollision) {
            nx = -cx * restitution;
        }
        if (zCollision) {
            nz = -cz * restitution;
        }
        boolean bounced = restitution > 0.0D && horizontalCollision;
        if (verticalCollision) {
            double motionY = this.motionY;
            this.motionY = cy;
            double gravity = effectiveGravity();
            this.motionY = motionY;
            if (dy < 0.0D) {
                Block effect = this.worldObj.getBlock(
                    MathHelper.floor_double(this.posX),
                    MathHelper.floor_double(this.posY - 0.2D),
                    MathHelper.floor_double(this.posZ));
                restitution = !(-cy <= gravity) && !suppressesBounce(effect)
                    ? Math.max(restitution, bounceRestitution(effect))
                    : 0.0D;
            }
            double gravityCompensation;
            double effectiveDrag;
            if (restitution > 0.0D) {
                double portionWithMovement = cy != 0.0D ? my / cy : 0.0D;
                gravityCompensation = portionWithMovement * gravity;
                effectiveDrag = 1.0D + portionWithMovement * (getAirDrag() - 1.0D);
                bounced = true;
            } else {
                gravityCompensation = 0.0D;
                effectiveDrag = 1.0D;
            }
            ny = (gravityCompensation - cy) * effectiveDrag * restitution;
        }
        if (bounced) {
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 2, this);
        }
        this.motionX = nx;
        this.motionY = ny;
        this.motionZ = nz;
    }

    /** suppresses_bounce: the honey block. */
    private static boolean suppressesBounce(Block b) {
        return b instanceof BlockSticky && ((BlockSticky) b).isHoney();
    }

    /** How bouncy a block is: slime 1, beds and shelf mushrooms 0.75. */
    private static double bounceRestitution(Block b) {
        if (b instanceof BlockSticky) {
            return ((BlockSticky) b).isHoney() ? 0.0D : 1.0D;
        }
        if (b instanceof BlockBed && !(b instanceof com.futureold.block.BlockStrawBed)
            || b instanceof BlockShelfMushroom) {
            return 0.75D;
        }
        return 0.0D;
    }

    // ------------------------------------------------------------------ pushing and contact

    /** doPush: and its contact damage to what it pushes. */
    @Override
    protected void collideWithEntity(Entity entity) {
        super.collideWithEntity(entity);
        applyContactDamage(entity);
    }

    /** playerTouch: a player near it pushes it (holding a block). */
    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (!this.worldObj.isRemote) {
            playerPush(player);
        }
    }

    /** A player nearby pushes it by their speed, with a push sound and contact damage. */
    private void playerPush(EntityPlayer player) {
        if (!hasBodyItem()) {
            return;
        }
        Entity pusher = player;
        while (pusher.ridingEntity != null) {
            pusher = pusher.ridingEntity;
        }
        double tx = this.posX - pusher.posX;
        double tz = this.posZ - pusher.posZ;
        double pusherFeetPosition = pusher.boundingBox.minY;
        double sulfurCubeBottomPosition = this.boundingBox.minY;
        double sulfurCubeTopPosition = sulfurCubeBottomPosition + this.height;
        double pusherTopPosition = pusherFeetPosition + (pusher.boundingBox.maxY - pusher.boundingBox.minY);
        if (Math.sqrt(tx * tx + tz * tz) < PUSH_DISTANCE_THRESHOLD && pusherFeetPosition <= sulfurCubeTopPosition
            && pusherTopPosition > sulfurCubeBottomPosition) {
            double knockback = Math.max(0.0D, 1.0D - attribute(SharedMonsterAttributes.knockbackResistance));
            double len = Math.sqrt(tx * tx + tz * tz);
            double px = len < 1.0E-4D ? 0.0D : tx / len * knockback;
            double pz = len < 1.0E-4D ? 0.0D : tz / len * knockback;
            float pushSpeedScale = player.ridingEntity != null ? VEHICLE_PUSH_SPEED_SCALE_MULTIPLIER
                : PLAYER_PUSH_SPEED_SCALE_MULTIPLIER;
            Vec3 known = Spears.movement(player);
            double playerSpeed = known.lengthVector() * 2.0D * pushSpeedScale;
            playerSpeed = MathHelper.clamp_double(playerSpeed, 0.0D, MAX_PLAYER_PUSH_SPEED);
            double vx = px * playerSpeed;
            double vy = (this.onGround ? knockback * VERTICAL_PUSH_MULTIPLIER : 0.0D) * playerSpeed;
            double vz = pz * playerSpeed;
            this.velocityChanged = true;
            float threshold = this.soundSettings.push_threshold;
            if (this.soundSettings.push != null && vx * vx + vy * vy + vz * vz > threshold * threshold
                && this.pushSoundCooldown <= 0) {
                this.pushSoundCooldown = (int) (this.soundSettings.push_cooldown * 20.0F);
                playSound(sound(this.soundSettings.push), 1.0F, 1.0F);
            }
            this.motionX += vx;
            this.motionY += vy;
            this.motionZ += vz;
            applyContactDamage(player);
        }
    }

    /** Applies the archetype's contact damage to what it touches, except the fire-immune. */
    private void applyContactDamage(Entity entity) {
        if (this.worldObj.isRemote || this.contactDamages.isEmpty() || entity.isImmuneToFire()) {
            return;
        }
        for (SulfurCubes.ContactDamage damage : this.contactDamages) {
            Entity source = !damage.attribute_to_source && !(entity instanceof EntityPlayer) ? null : this;
            entity.attackEntityFrom(SulfurCubes.hotDamage(source), damage.amount);
        }
    }

    // ------------------------------------------------------------------ hurt and knockback

    /** Holding a block, fire lights it and what it's immune to only knocks it back; lit, almost nothing hurts it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.worldObj.isRemote) {
            return false;
        }
        if (hasBodyItem()) {
            if (canExplode() && !isPrimed()) {
                Entity direct = source.getSourceOfDamage();
                if (source.isFireDamage() || direct instanceof EntityArrow && direct.isBurning()) {
                    primeTime(false);
                } else if (source.isExplosion()) {
                    primeTime(true);
                }
            }
            if (SulfurCubes.immuneWithBlock(source)) {
                if (!SulfurCubes.noKnockback(source)) {
                    dealDefaultKnockback(source, amount);
                    extraPlayerKnockback(source, amount);
                }
                return true;
            }
        }
        if (isPrimed() && !source.canHarmInCreative()) {
            return false;
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    /** Knockback away from the projectile or the direct source. */
    private void dealDefaultKnockback(DamageSource source, float damage) {
        double xd = 0.0D;
        double zd = 0.0D;
        Entity direct = source.getSourceOfDamage();
        if (direct instanceof net.minecraft.entity.IProjectile || direct instanceof EntityFireball
            || direct instanceof EntityThrowable) {
            xd = -direct.motionX;
            zd = -direct.motionZ;
        } else if (direct != null) {
            xd = direct.posX - this.posX;
            zd = direct.posZ - this.posZ;
        }
        knockback(0.4D, xd, zd, source.getEntity(), damage, false);
    }

    /** Extra knockback from a player's melee hit (Knockback and sprinting). */
    private void extraPlayerKnockback(DamageSource source, float damage) {
        if (!(source.getEntity() instanceof EntityPlayer) || source.getSourceOfDamage() != source.getEntity()
            || !"player".equals(source.getDamageType())) {
            return;
        }
        EntityPlayer player = (EntityPlayer) source.getEntity();
        int level = EnchantmentHelper.getKnockbackModifier(player, this);
        float knockback = level + (player.isSprinting() ? 0.5F : 0.0F);
        if (level > 0 || player.isSprinting()) {
            this.extraKnockbackTick = this.ticksExisted;
        }
        if (knockback > 0.0F) {
            float yaw = player.rotationYaw * (float) Math.PI / 180.0F;
            knockback(knockback, MathHelper.sin(yaw), -MathHelper.cos(yaw), player, damage, true);
        }
    }

    @Override
    public void addVelocity(double x, double y, double z) {
        if (this.extraKnockbackTick == this.ticksExisted) {
            this.extraKnockbackTick = -1;
            return;
        }
        super.addVelocity(x, y, z);
    }

    /** 1.7.10's knockback of a hurt (LivingEntity.hurtServer's): the cube's own while it holds a block. */
    @Override
    public void knockBack(Entity attacker, float damage, double x, double z) {
        if (attacker != null && hasBodyItem()) {
            knockback(0.4D, x, z, attacker, damage, false);
        } else {
            super.knockBack(attacker, damage, x, z);
        }
    }

    /** Knockback by the archetype, the hit angle and height, scaled by damage; without a block, the usual one. */
    private void knockback(double power, double xd, double zd, Entity attacker, float damage, boolean comesFromEffect) {
        if (attacker == null || !hasBodyItem()) {
            Armor.knockback(this, power, xd, zd);
            return;
        }
        float horizontalPower = this.knockbackModifier.horizontal;
        float verticalPower = this.knockbackModifier.vertical;
        float originalHorizontalPower = horizontalPower;
        float originalVerticalPower = verticalPower;
        double eyeY = LookControl.eyeY(attacker);
        float yaw = attacker.rotationYaw * (float) Math.PI / 180.0F;
        float pitch = attacker.rotationPitch * (float) Math.PI / 180.0F;
        // getLookAngle: calculateViewVector(xRot, yRot)
        double ax = -MathHelper.sin(yaw) * MathHelper.cos(pitch);
        double ay = -MathHelper.sin(pitch);
        double az = MathHelper.cos(yaw) * MathHelper.cos(pitch);
        double cx = (this.boundingBox.minX + this.boundingBox.maxX) / 2.0D;
        double cy = (this.boundingBox.minY + this.boundingBox.maxY) / 2.0D;
        double cz = (this.boundingBox.minZ + this.boundingBox.maxZ) / 2.0D;
        // applyHorizontalHitAngleScale
        double[] toTarget = normalize(cx - attacker.posX, cy - eyeY, cz - attacker.posZ);
        float angleDiff = (float) Math.atan2(
            ax * toTarget[2] - az * toTarget[0],
            ax * toTarget[0] + az * toTarget[2]);
        float[] newAngle = rotate((float) xd, (float) zd, angleDiff * HORIZONTAL_HIT_ANGLE_SCALE);
        // applyVerticalHitAnglePowerTransfer
        float targetHalfHeight = 0.5F * this.height;
        double[] toTop = normalize(cx - attacker.posX, cy + targetHalfHeight - eyeY, cz - attacker.posZ);
        double[] toBottom = normalize(cx - attacker.posX, cy - targetHalfHeight - eyeY, cz - attacker.posZ);
        float verticalHitAngleFactor = (float) clampedMap(ay, toTop[1], toBottom[1], -1.0D, 1.0D);
        float transferredPowerRatio = Math.abs(verticalHitAngleFactor * VERTICAL_HIT_ANGLE_SCALE);
        if (verticalHitAngleFactor < 0.0F) {
            transferredPowerRatio = -transferredPowerRatio;
        }
        horizontalPower = horizontalPower * (1.0F - transferredPowerRatio);
        verticalPower = verticalPower * (1.0F + transferredPowerRatio);
        // applyVerticalPositionAnglePowerRotation
        double fx = this.posX - attacker.posX;
        double fy = this.boundingBox.minY - attacker.boundingBox.minY;
        double fz = this.posZ - attacker.posZ;
        float verticalPositionAngle = (float) Math.atan2(-fy, Math.sqrt(fx * fx + fz * fz));
        float[] rotated = rotate(horizontalPower, verticalPower, -verticalPositionAngle * VERTICAL_POSITION_ANGLE_SCALE);
        float horizontalRatio = originalHorizontalPower > 0.0F ? Math.abs(rotated[0]) / originalHorizontalPower : 0.0F;
        float verticalRatio = originalVerticalPower > 0.0F ? Math.abs(rotated[1]) / originalVerticalPower : 0.0F;
        float maxRatio = Math.max(horizontalRatio, verticalRatio);
        if (maxRatio > 1.0F) {
            rotated[0] /= maxRatio;
            rotated[1] /= maxRatio;
        }
        horizontalPower = rotated[0];
        verticalPower = rotated[1];
        xd = newAngle[0];
        zd = newAngle[1];
        float powerMultiplier = MathHelper.sqrt_float(damage) * (comesFromEffect ? (float) power * 0.25F : 1.0F);
        horizontalPower *= powerMultiplier;
        verticalPower *= powerMultiplier;
        double knockBackResistance = attribute(SharedMonsterAttributes.knockbackResistance);
        horizontalPower *= (float) (1.0D - knockBackResistance);
        verticalPower *= (float) (1.0D - knockBackResistance);
        this.velocityChanged = true;
        horizontalPower *= 0.4F;
        horizontalPower = MathHelper.clamp_float(horizontalPower, -128.0F, 128.0F);
        verticalPower = MathHelper.clamp_float(verticalPower, -128.0F, 128.0F);
        double[] horizontal = normalize(xd, 0.0D, zd);
        this.motionX -= horizontal[0] * horizontalPower;
        this.motionY += verticalPower * 1.2D;
        this.motionZ -= horizontal[2] * horizontalPower;
        if (this.soundSettings.hit != null) {
            playSound(sound(this.soundSettings.hit), 1.0F, 1.0F);
        }
    }

    /** Vec3.normalize: none under 1e-5 long. */
    private static double[] normalize(double x, double y, double z) {
        double len = Math.sqrt(x * x + y * y + z * z);
        return len < 1.0E-5D ? new double[3] : new double[] { x / len, y / len, z / len };
    }

    /** Vec2.rotate (Mth's sine table). */
    private static float[] rotate(float x, float y, float angle) {
        float cos = MathHelper.cos(angle);
        float sin = MathHelper.sin(angle);
        return new float[] { x * cos - y * sin, y * cos + x * sin };
    }

    /** Mth.clampedMap. */
    private static double clampedMap(double value, double fromMin, double fromMax, double toMin, double toMax) {
        double t = (value - fromMin) / (fromMax - fromMin);
        if (t < 0.0D) {
            return toMin;
        }
        if (t > 1.0D) {
            return toMax;
        }
        return toMin + t * (toMax - toMin);
    }

    // ------------------------------------------------------------------ interaction

    /** Slime balls grow a small one; an adult can be lit, sheared, given a block or bucketed. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (isChild()) {
            if (held != null && isFood(held) && AgeLock.canAgeUp(this)) {
                int age = getGrowingAge();
                usePlayerItem(player, held);
                if (!this.worldObj.isRemote) {
                    ageUp((int) ((-age / 20) * 0.1F));
                    playSound(sound("entity.small_sulfur_cube.eat"), getSoundVolume(), getSoundPitch());
                }
                return true;
            }
            return super.interact(player);
        }
        if (isPrimed()) {
            return false;
        }
        boolean igniter = held != null && (held.getItem() == Items.flint_and_steel || held.getItem() == Items.fire_charge);
        if (canExplode() && igniter) {
            if (!this.worldObj.isRemote) {
                primeTime(false);
                // FlintAndSteelItem.playSound / FireChargeItem.playSound at its block (26.4)
                int bx = MathHelper.floor_double(this.posX);
                int by = MathHelper.floor_double(this.posY);
                int bz = MathHelper.floor_double(this.posZ);
                if (held.getItem() == Items.flint_and_steel) {
                    this.worldObj.playSoundEffect(
                        bx + 0.5D,
                        by + 0.5D,
                        bz + 0.5D,
                        "fire.ignite",
                        1.0F,
                        this.rand.nextFloat() * 0.4F + 0.8F);
                    held.damageItem(1, player);
                } else {
                    this.worldObj.playSoundEffect(
                        bx + 0.5D,
                        by + 0.5D,
                        bz + 0.5D,
                        FutureOld.MOD_ID + ":item.firecharge.use",
                        1.0F,
                        (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
                    usePlayerItem(player, held);
                }
                player.addStat(StatList.objectUseStats[net.minecraft.item.Item.getIdFromItem(held.getItem())], 1);
            }
            return true;
        }
        if (held != null && held.getItem() == Items.shears && readyForShearing()) {
            if (!this.worldObj.isRemote) {
                shear();
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                held.damageItem(1, player);
            }
            return true;
        }
        if (held != null && isSwallowableItem(held)) {
            boolean itWorked = equipItem(held);
            if (itWorked) {
                usePlayerItem(player, held);
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
            }
            return itWorked;
        }
        if (held != null && held.getItem() == Items.bucket && isEntityAlive()) {
            bucketMobPickup(player, held);
            return true;
        }
        return super.interact(player);
    }

    /** Bucketable.bucketMobPickup with an empty bucket: its fill sound, the bucket of it in the hand, its leash dropped. */
    private void bucketMobPickup(EntityPlayer player, ItemStack held) {
        playSound(sound("item.bucket.fill_sulfur_cube"), 1.0F, 1.0F);
        if (this.worldObj.isRemote) {
            return;
        }
        ItemStack bucket = ModItems.stack("sulfur_cube_bucket", 1);
        saveToBucketTag(bucket);
        // ItemUtils.createFilledResult(..., false): in creative it is added anyway
        if (player.capabilities.isCreativeMode) {
            player.inventory.addItemStackToInventory(bucket);
        } else if (--held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, bucket);
        } else if (!player.inventory.addItemStackToInventory(bucket)) {
            player.dropPlayerItemWithRandomChoice(bucket, false);
        }
        clearLeashed(true, true);
        setDead();
    }

    /** usePlayerItem: one used (not in creative). */
    private static void usePlayerItem(EntityPlayer player, ItemStack held) {
        if (!player.capabilities.isCreativeMode && --held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
    }

    /** canBeLeashed: while it holds a block. */
    @Override
    public boolean allowLeashing() {
        return !getLeashed() && hasBodyItem();
    }

    // ------------------------------------------------------------------ death, splitting, despawning

    /** An adult that died splits into two small ones. */
    @Override
    public void setDead() {
        int size = getSize();
        if (!this.worldObj.isRemote && size > 1 && getHealth() <= 0.0F && !this.isDead) {
            float xzCubeSpawnOffset = this.width / 2.0F;
            int halfSize = size / 2;
            int count = isPrimed() ? 0 : 2;
            ScorePlayerTeam team = (ScorePlayerTeam) getTeam();
            for (int i = 0; i < count; i++) {
                float xd = (i % 2 - 0.5F) * xzCubeSpawnOffset;
                float zd = (i / 2 - 0.5F) * xzCubeSpawnOffset;
                EntitySulfurCube cube = new EntitySulfurCube(this.worldObj);
                splitFrom(cube, team);
                cube.setCubeSize(halfSize, true);
                cube.setLocationAndAngles(
                    this.posX + xd,
                    this.posY + 0.5D,
                    this.posZ + zd,
                    this.rand.nextFloat() * 360.0F,
                    0.0F);
                cube.setGrowingAge(-24000);
                this.worldObj.spawnEntityInWorld(cube);
            }
        }
        super.setDead();
    }

    /** ConversionType.SPLIT_ON_DEATH's convertCommon (1.7.10 has no NoAI, silent, no-gravity flags or entity tags). */
    private void splitFrom(EntitySulfurCube to, ScorePlayerTeam team) {
        to.setAbsorptionAmount(getAbsorptionAmount());
        for (Object o : getActivePotionEffects()) {
            to.addPotionEffect(new PotionEffect((PotionEffect) o));
        }
        to.setGrowingAge(getGrowingAge());
        to.forcedAge = this.forcedAge;
        to.forcedAgeTimer = this.forcedAgeTimer;
        if (isNoDespawnRequired()) {
            to.func_110163_bv();
        }
        to.setAlwaysRenderNameTag(getAlwaysRenderNameTag());
        if (hasCustomNameTag()) {
            to.setCustomNameTag(getCustomNameTag());
        }
        to.hurtResistantTime = this.hurtResistantTime;
        to.timeUntilPortal = this.timeUntilPortal;
        // Bucketable (26.4): from a bucket, never despawning
        to.setFromBucket(fromBucket());
        if (team != null) {
            this.worldObj.getScoreboard()
                .func_151392_a(to.getUniqueID()
                    .toString(), team.getRegisteredName());
        }
    }

    /** Mob.dropCustomDeathLoot: the block it held always drops. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        ItemStack body = getBodyItem();
        if (body != null) {
            entityDropItem(body.copy(), 0.0F);
            setBody(null);
        }
    }

    /** getBaseExperienceReward: an adult's 1 or 2. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return isChild() ? 0 : 1 + this.rand.nextInt(2);
    }

    /** requiresCustomPersistence: holding a block or from a bucket it stays. */
    public boolean requiresCustomPersistence() {
        return hasBodyItem() || fromBucket();
    }

    @Override
    protected boolean canDespawn() {
        return !requiresCustomPersistence();
    }

    /** Of MobCategory.MONSTER; those that stay are not counted. */
    @Override
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        if (forSpawnCount && (isNoDespawnRequired() || requiresCustomPersistence())) {
            return false;
        }
        return type == EnumCreatureType.monster;
    }

    /** After a group's first, a baby 1 time in 20. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        super.onSpawnWithEgg(null);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= 0.05F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        setCubeSize(isChild() ? MIN_SIZE : MAX_SIZE, true);
        return groupData;
    }

    // ------------------------------------------------------------------ properties

    @Override
    public boolean canBreatheUnderwater() {
        return hasBodyItem() || super.canBreatheUnderwater();
    }

    /** getLightLevelDependentMagicValue: 1. */
    @Override
    public float getBrightness(float partial) {
        return 1.0F;
    }

    @Override
    public int getMaxHeadXRot() {
        return 0;
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String name) {
        return FutureOld.MOD_ID + ":" + name;
    }

    /** AbstractCubeMob: 0.4 a size. */
    @Override
    protected float getSoundVolume() {
        return 0.4F * getSize();
    }

    /** AbstractCubeMob.getSoundPitch: its jump's (1.4 small, 0.8 else). */
    private float cubeSoundPitch() {
        float pitchAdjuster = isTiny() ? 1.4F : 0.8F;
        return ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F) * pitchAdjuster;
    }

    @Override
    protected String getLivingSound() {
        return null;
    }

    @Override
    protected String getHurtSound() {
        return sound(isTiny() ? "entity.small_sulfur_cube.hurt" : "entity.sulfur_cube.hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound(isTiny() ? "entity.small_sulfur_cube.death" : "entity.sulfur_cube.death");
    }

    private String getSquishSound() {
        if (isTiny()) {
            return sound("entity.small_sulfur_cube.squish");
        }
        return sound(hasBodyItem() ? "entity.sulfur_cube.bounce" : "entity.sulfur_cube.squish");
    }

    private String getJumpSound() {
        return sound(isTiny() ? "entity.small_sulfur_cube.jump" : "entity.sulfur_cube.jump");
    }

    /** playStepSound: none while it holds a block. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        if (!hasBodyItem()) {
            super.func_145780_a(x, y, z, block);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Size", getSize() - 1);
        tag.setBoolean("wasOnGround", this.wasOnGround);
        tag.setInteger("pickup_timer", this.pickupTimer);
        tag.setBoolean("from_bucket", fromBucket());
        tag.setInteger("fuse", this.fuse);
        tag.setInteger("ForcedAge", this.forcedAge);
        NBTTagCompound equipment = new NBTTagCompound();
        if (hasBodyItem()) {
            equipment.setTag("body", getBodyItem().writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("equipment", equipment);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        this.pickupTimer = tag.getInteger("pickup_timer");
        setFromBucket(tag.getBoolean("from_bucket"));
        this.fuse = tag.hasKey("fuse") ? tag.getInteger("fuse") : -1;
        this.dataWatcher.updateObject(DATA_MAX_FUSE, this.fuse);
        setCubeSize(tag.getInteger("Size") + 1, false);
        super.readEntityFromNBT(tag);
        this.wasOnGround = tag.getBoolean("wasOnGround");
        this.forcedAge = tag.getInteger("ForcedAge");
        NBTTagCompound equipment = tag.getCompoundTag("equipment");
        setBody(equipment.hasKey("body") ? ItemStack.loadItemStackFromNBT(equipment.getCompoundTag("body")) : null);
    }

    // ------------------------------------------------------------------ goals and controls

    /** AbstractCubeMob.registerGoals with SulfurCube's: float, tempt, search for items, random direction, keep jumping. */
    private void registerGoals() {
        this.ai.goalSelector.addGoal(1, new CubeFloat());
        this.ai.goalSelector.addGoal(
            2,
            new CubeTempt(s -> isChild() ? isFood(s) : isSwallowableItem(s)));
        this.ai.goalSelector.addGoal(3, new SearchForItems());
        this.ai.goalSelector.addGoal(4, new RandomDirection());
        this.ai.goalSelector.addGoal(5, new KeepOnJumping());
    }

    /** getJumpDelay: 10 to 29 ticks. */
    private int getJumpDelay() {
        return this.rand.nextInt(20) + 10;
    }

    private CubeMoveControl cubeMove() {
        return this.ai.moveControl instanceof CubeMoveControl ? (CubeMoveControl) this.ai.moveControl : null;
    }

    /** Turns to its direction and hops when the delay is up; nothing while it holds a block. */
    private final class CubeMoveControl extends MoveControl {

        private float yRot;
        private int jumpDelay;
        private boolean isAggressive;

        CubeMoveControl(MobAi ai) {
            super(ai);
            this.yRot = 180.0F * ai.mob.rotationYaw / (float) Math.PI;
        }

        void setDirection(float yRot, boolean isAggressive) {
            this.yRot = yRot;
            this.isAggressive = isAggressive;
        }

        void setWantedMovement(double speedModifier) {
            this.speedModifier = speedModifier;
            this.operation = Operation.MOVE_TO;
        }

        @Override
        public void tick() {
            if (hasBodyItem()) {
                return;
            }
            EntitySulfurCube mob = EntitySulfurCube.this;
            mob.rotationYaw = rotlerp(mob.rotationYaw, this.yRot, 90.0F);
            mob.rotationYawHead = mob.rotationYaw;
            mob.renderYawOffset = mob.rotationYaw;
            if (this.operation != Operation.MOVE_TO) {
                mob.moveForward = 0.0F;
            } else {
                this.operation = Operation.WAIT;
                float speed = (float) (this.speedModifier * this.ai.movementSpeed());
                if (mob.onGround) {
                    this.ai.setSpeed(speed);
                    if (this.jumpDelay-- <= 0) {
                        this.jumpDelay = getJumpDelay();
                        if (this.isAggressive) {
                            this.jumpDelay /= 3;
                        }
                        this.ai.jump();
                        // doPlayJumpSound: of any size
                        playSound(getJumpSound(), getSoundVolume(), cubeSoundPitch());
                    } else {
                        mob.moveStrafing = 0.0F;
                        mob.moveForward = 0.0F;
                        this.ai.setSpeed(0.0F);
                    }
                } else {
                    this.ai.setSpeed(speed);
                }
            }
        }
    }

    /** SulfurCubeLookControl: holding a block it faces the nearest of the four ways (Mth.wrapDegrees90). */
    private final class CubeLookControl extends LookControl {

        CubeLookControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            if (!hasBodyItem()) {
                super.tick();
                return;
            }
            snapToGrid();
        }
    }

    /** SulfurCubeLookControl's turn: to the nearest of the four ways (Mth.wrapDegrees90), the head with it. */
    private void snapToGrid() {
        float closeAngle = this.rotationYaw % 90.0F;
        if (closeAngle >= 45.0F) {
            closeAngle -= 90.0F;
        }
        if (closeAngle < -45.0F) {
            closeAngle += 90.0F;
        }
        this.rotationYaw -= closeAngle;
        this.rotationYawHead = this.rotationYaw;
        this.renderYawOffset = this.rotationYaw;
    }

    /** CubeMobFloatGoal: in a liquid it jumps 4 times in 5 and moves on at 1.2. */
    private final class CubeFloat extends Goal {

        CubeFloat() {
            setFlags(JUMP | MOVE);
            EntitySulfurCube.this.ai.navigation.setCanFloat(true);
        }

        @Override
        public boolean canUse() {
            return isInLiquid() && cubeMove() != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (EntitySulfurCube.this.rand.nextFloat() < 0.8F) {
                EntitySulfurCube.this.ai.jump();
            }
            CubeMoveControl m = cubeMove();
            if (m != null) {
                m.setWantedMovement(1.2D);
            }
        }
    }

    /** CubeMobKeepOnJumpingGoal: not riding, it keeps moving on. */
    private final class KeepOnJumping extends Goal {

        KeepOnJumping() {
            setFlags(JUMP | MOVE);
        }

        @Override
        public boolean canUse() {
            return EntitySulfurCube.this.ridingEntity == null;
        }

        @Override
        public void tick() {
            CubeMoveControl m = cubeMove();
            if (m != null) {
                m.setWantedMovement(1.0D);
            }
        }
    }

    /** CubeMobRandomDirectionGoal: with no target, on the ground, in a liquid or levitating, a new way in 40 to 99 ticks. */
    private final class RandomDirection extends Goal {

        private float chosenDegrees;
        private int nextRandomizeTime;

        RandomDirection() {
            setFlags(LOOK);
        }

        @Override
        public boolean canUse() {
            EntitySulfurCube mob = EntitySulfurCube.this;
            return mob.ai.getTarget() == null
                && (mob.onGround || isInLiquid() || Levitation.of(mob) != null)
                && cubeMove() != null;
        }

        @Override
        public void tick() {
            if (--this.nextRandomizeTime <= 0) {
                this.nextRandomizeTime = adjustedTickDelay(40 + EntitySulfurCube.this.rand.nextInt(60));
                this.chosenDegrees = EntitySulfurCube.this.rand.nextInt(360);
            }
            CubeMoveControl m = cubeMove();
            if (m != null) {
                m.setDirection(this.chosenDegrees, false);
            }
        }
    }

    /** SulfurCubeTemptGoal (TemptGoal.ForNonPathfinders, range 8, stopping at 1): it turns to the player and hops. */
    private final class CubeTempt extends Goals.Tempt {

        CubeTempt(java.util.function.Predicate<ItemStack> items) {
            super(EntitySulfurCube.this.ai, 1.0D, items, false, 1.0D, 8.0D);
            setFlags(LOOK);
        }

        @Override
        protected void stopNavigation() {
            CubeMoveControl m = cubeMove();
            if (m != null) {
                m.setWantedMovement(0.0D);
            }
        }

        @Override
        protected void navigateTowards(EntityPlayer player) {
            faceEntity(player, 10.0F, 10.0F);
            CubeMoveControl m = cubeMove();
            if (m != null) {
                m.setDirection(EntitySulfurCube.this.rotationYaw, true);
            }
        }
    }

    /** An adult turns to the nearest swallowable item within 8 and hops to it. */
    private final class SearchForItems extends Goal {

        private EntityItem targetItem;

        SearchForItems() {
            setFlags(LOOK);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean canUse() {
            EntitySulfurCube mob = EntitySulfurCube.this;
            if (mob.isChild() || mob.pickupTimer > 0) {
                return false;
            }
            this.targetItem = null;
            double best = Double.MAX_VALUE;
            for (EntityItem item : (List<EntityItem>) mob.worldObj
                .getEntitiesWithinAABB(EntityItem.class, mob.boundingBox.expand(8.0D, 8.0D, 8.0D))) {
                if (item.delayBeforeCanPickup > 0 || !item.isEntityAlive()
                    || !isSwallowableItem(item.getEntityItem())) {
                    continue;
                }
                double d = item.getDistanceSq(mob.posX, mob.posY, mob.posZ);
                if (d < best) {
                    best = d;
                    this.targetItem = item;
                }
            }
            return this.targetItem != null;
        }

        @Override
        public void tick() {
            faceEntity(this.targetItem, 10.0F, 10.0F);
            CubeMoveControl m = cubeMove();
            if (m != null) {
                m.setDirection(EntitySulfurCube.this.rotationYaw, true);
            }
        }
    }
}
