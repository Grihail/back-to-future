package com.futureold.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.BodyRotationControl;
import com.futureold.entity.ai.FlyingPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.PositionTracker;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** The allay: flies, collects items like the one it holds and brings them to its player or note block. */
public class EntityAllay extends EntityCreature implements AiMob, BrainMob, Sensor.ItemWanter {

    public static final float EYE_HEIGHT = 0.36F;
    private static final int LIFTING_ITEM_ANIMATION_DURATION = 5;
    private static final float DANCING_LOOP_DURATION = 55.0F;
    private static final float SPINNING_ANIMATION_DURATION = 15.0F;
    private static final int DUPLICATION_COOLDOWN_TICKS = 6000;
    private static final int NUM_OF_DUPLICATION_HEARTS = 3;
    public static final int MAX_NOTEBLOCK_DISTANCE = 1024;
    /** VibrationUser.VIBRATION_EVENT_LISTENER_RANGE. */
    private static final int VIBRATION_EVENT_LISTENER_RANGE = 16;
    /** GameEvent.JUKEBOX_PLAY's notification radius. */
    private static final int JUKEBOX_NOTIFICATION_RADIUS = 10;
    /** THROW_SOUND_PITCHES. */
    private static final float[] THROW_SOUND_PITCHES = { 0.5625F, 0.625F, 0.75F, 0.9375F, 1.0F, 1.0F, 1.125F, 1.25F,
        1.5F, 1.875F, 2.0F, 2.25F, 2.5F, 3.0F, 3.75F, 4.0F };

    // AllayAi
    private static final float SPEED_MULTIPLIER_WHEN_IDLING = 1.0F;
    private static final float SPEED_MULTIPLIER_WHEN_FOLLOWING_DEPOSIT_TARGET = 2.25F;
    private static final float SPEED_MULTIPLIER_WHEN_RETRIEVING_ITEM = 1.75F;
    private static final float SPEED_MULTIPLIER_WHEN_PANICKING = 2.5F;
    private static final int CLOSE_ENOUGH_TO_TARGET = 4;
    private static final int TOO_FAR_FROM_TARGET = 16;
    private static final int MAX_LOOK_DISTANCE = 6;
    private static final int MIN_WAIT_DURATION = 30;
    private static final int MAX_WAIT_DURATION = 60;
    private static final int TIME_TO_FORGET_NOTEBLOCK = 600;
    private static final int DISTANCE_TO_WANTED_ITEM = 32;
    private static final int GIVE_ITEM_TIMEOUT_DURATION = 20;
    private static final int ITEM_PICKUP_COOLDOWN_DURATION = 60;

    private static final int DATA_DANCING = 16;
    private static final int DATA_CAN_DUPLICATE = 17;

    /** The allays of the server's worlds: their vibration and jukebox listeners. */
    private static final Set<EntityAllay> LISTENERS = Collections.newSetFromMap(new WeakHashMap<>());

    private final MobAi ai;
    private final Brain<EntityAllay> brain;
    private final BodyRotationControl bodyControl;
    /** Its SimpleContainer of one slot. */
    private ItemStack inventory;
    private long duplicationCooldown = 0L;
    private int[] jukeboxPos;
    /** While set (move end to the end of onLivingUpdate) canPickUpLoot is false, so 1.7.10 does not loot. */
    private boolean vanillaLooting;

    // VibrationSystem.Data: the candidate of this tick (VibrationSelector) and the one on its way
    private double[] candidatePos;
    private float candidateDistance = -1.0F;
    private long candidateTick;
    private double[] currentVibrationPos;
    private float currentVibrationDistance;
    private int travelTimeInTicks;

    // client animation
    private float holdingItemAnimationTicks;
    private float holdingItemAnimationTicks0;
    private float dancingAnimationTicks;
    private float spinningAnimationTicks;
    private float spinningAnimationTicks0;

    public EntityAllay(World world) {
        super(world);
        setSize(0.35F, 0.6F);
        this.ai = new MobAi(this);
        this.ai.flyingSpeed = 0.1F;
        this.ai.moveControl = new MoveControl.Flying(this.ai, 20, true);
        this.ai.lookControl = new LookControl(this.ai);
        // createNavigation: no doors, floating, paths of 48
        FlyingPathNavigation navigation = new FlyingPathNavigation(this.ai);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        navigation.setRequiredPathLength(48.0F);
        this.ai.navigation = navigation;
        this.bodyControl = new BodyRotationControl(this.ai);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityAllay>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Players<>(),
                new Sensor.HurtBy<>(),
                new Sensor.NearestItems<>()));
        this.brain.registerMemories(
            Memory.LIKED_PLAYER,
            Memory.LIKED_NOTEBLOCK_POSITION,
            Memory.LIKED_NOTEBLOCK_COOLDOWN_TICKS);
        addActivities();
    }

    /** 26.3's client tracking range: 8 chunks, an update every 2 ticks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityAllay.class, "allay", 63, mod, 128, 2, true);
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
        this.dataWatcher.addObject(DATA_DANCING, (byte) 0);
        this.dataWatcher.addObject(DATA_CAN_DUPLICATE, (byte) 1);
    }

    /** createAttributes: Mob's (follow range 16), health 20, speed 0.1 (flying speed 0.1: its MobAi's), attack 2. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.1F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
    }

    @Override
    public float getEyeHeight() {
        return EYE_HEIGHT;
    }

    /** MobCategory.CREATURE. */
    @Override
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        return type == EnumCreatureType.creature;
    }

    /** removeWhenFarAway: never. */
    @Override
    protected boolean canDespawn() {
        return false;
    }

    // ------------------------------------------------------------------ the brain (AllayAi)

    private void addActivities() {
        Brain<EntityAllay> b = this.brain;
        b.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityAllay>(0.8F),
            new Behaviors.AnimalPanic<EntityAllay>(SPEED_MULTIPLIER_WHEN_PANICKING),
            new Behaviors.LookAtTargetSink<EntityAllay>(45, 90),
            new Behaviors.MoveToTargetSink<EntityAllay>(),
            new Behaviors.CountDownCooldownTicks<EntityAllay>(Memory.LIKED_NOTEBLOCK_COOLDOWN_TICKS),
            new Behaviors.CountDownCooldownTicks<EntityAllay>(Memory.ITEM_PICKUP_COOLDOWN_TICKS));
        b.addActivity(
            Activity.IDLE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            Behaviors.<EntityAllay>goToWantedItem(
                mob -> true,
                SPEED_MULTIPLIER_WHEN_RETRIEVING_ITEM,
                true,
                DISTANCE_TO_WANTED_ITEM),
            new Behaviors.GoAndGiveItemsToTarget<EntityAllay>(
                EntityAllay::getItemDepositPosition,
                SPEED_MULTIPLIER_WHEN_FOLLOWING_DEPOSIT_TARGET,
                GIVE_ITEM_TIMEOUT_DURATION,
                EntityAllay::throwItem,
                Memory.ITEM_PICKUP_COOLDOWN_TICKS,
                ITEM_PICKUP_COOLDOWN_DURATION,
                EntityAllay::hasItemToThrow),
            Behaviors.<EntityAllay>stayCloseToTarget(
                EntityAllay::getItemDepositPosition,
                body -> !hasWantedItem(body),
                CLOSE_ENOUGH_TO_TARGET,
                TOO_FAR_FROM_TARGET,
                SPEED_MULTIPLIER_WHEN_FOLLOWING_DEPOSIT_TARGET),
            Behaviors.<EntityAllay>setEntityLookTargetSometimes(
                e -> true,
                MAX_LOOK_DISTANCE,
                MIN_WAIT_DURATION,
                MAX_WAIT_DURATION),
            GateBehavior.<EntityAllay>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityAllay>strollFly(SPEED_MULTIPLIER_WHEN_IDLING),
                2,
                Behaviors.<EntityAllay>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3),
                2,
                new Behaviors.DoNothing<EntityAllay>(30, 60),
                1));
    }

    private static boolean hasItemToThrow(EntityAllay allay) {
        return allay.inventory != null;
    }

    private static boolean hasWantedItem(EntityCreature allay) {
        return Brain.of(allay)
            .hasMemoryValue(Memory.NEAREST_VISIBLE_WANTED_ITEM);
    }

    /** hearNoteblock: a note block it hears becomes its own unless it has one; its own's note keeps it 600 ticks. */
    private void hearNoteblock(int x, int y, int z) {
        int[] globalPos = { this.worldObj.provider.dimensionId, x, y, z };
        Optional<int[]> likedNoteblockPos = this.brain.getMemory(Memory.LIKED_NOTEBLOCK_POSITION);
        if (!likedNoteblockPos.isPresent()) {
            this.brain.setMemory(Memory.LIKED_NOTEBLOCK_POSITION, globalPos);
            this.brain.setMemory(Memory.LIKED_NOTEBLOCK_COOLDOWN_TICKS, TIME_TO_FORGET_NOTEBLOCK);
        } else if (Arrays.equals(likedNoteblockPos.get(), globalPos)) {
            this.brain.setMemory(Memory.LIKED_NOTEBLOCK_COOLDOWN_TICKS, TIME_TO_FORGET_NOTEBLOCK);
        }
    }

    /** getItemDepositPosition: over its note block while that holds, else at its player's eyes. */
    private static Optional<PositionTracker> getItemDepositPosition(EntityCreature body) {
        EntityAllay allay = (EntityAllay) body;
        Brain<?> brain = allay.brain;
        Optional<int[]> likedNoteblockPos = brain.getMemory(Memory.LIKED_NOTEBLOCK_POSITION);
        if (likedNoteblockPos.isPresent()) {
            int[] position = likedNoteblockPos.get();
            if (allay.shouldDepositItemsAtLikedNoteblock(position)) {
                return Optional.of(new PositionTracker.BlockPosTracker(position[1], position[2] + 1, position[3]));
            }
            brain.eraseMemory(Memory.LIKED_NOTEBLOCK_POSITION);
        }
        return allay.getLikedPlayer()
            .map(player -> new PositionTracker.EntityTracker(player, true));
    }

    /** shouldDepositItemsAtLikedNoteblock: close enough, still a note block, its note heard lately. */
    private boolean shouldDepositItemsAtLikedNoteblock(int[] likedNoteblockPos) {
        return isCloseEnough(likedNoteblockPos)
            && this.worldObj.getBlock(likedNoteblockPos[1], likedNoteblockPos[2], likedNoteblockPos[3])
                == Blocks.noteblock
            && this.brain.hasMemoryValue(Memory.LIKED_NOTEBLOCK_COOLDOWN_TICKS);
    }

    /** GlobalPos.isCloseEnough to its block: the same dimension, within 1024 on each axis. */
    private boolean isCloseEnough(int[] globalPos) {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        return globalPos[0] == this.worldObj.provider.dimensionId
            && Math.max(Math.abs(globalPos[1] - x), Math.max(Math.abs(globalPos[2] - y), Math.abs(globalPos[3] - z)))
                <= MAX_NOTEBLOCK_DISTANCE;
    }

    /** getLikedPlayer: its player in its world, in survival or creative, within 64. */
    public Optional<EntityPlayer> getLikedPlayer() {
        if (this.worldObj.isRemote) {
            return Optional.empty();
        }
        Optional<UUID> likedPlayer = this.brain.getMemory(Memory.LIKED_PLAYER);
        if (likedPlayer.isPresent()) {
            EntityPlayer player = this.worldObj.func_152378_a(likedPlayer.get());
            if (player instanceof EntityPlayerMP) {
                WorldSettings.GameType mode = ((EntityPlayerMP) player).theItemInWorldManager.getGameType();
                if ((mode == WorldSettings.GameType.SURVIVAL || mode == WorldSettings.GameType.CREATIVE)
                    && player.getDistanceSqToEntity(this) < 64.0D * 64.0D) {
                    return Optional.of(player);
                }
            }
        }
        return Optional.empty();
    }

    /** Throws one carried item toward the target, now and then with its sound. */
    private static void throwItem(World level, EntityAllay thrower, Vec3 targetPos) {
        ItemStack item = thrower.removeItem(1);
        if (item != null) {
            Behaviors.throwItem(
                thrower,
                item,
                targetPos.addVector(0.0D, 1.0D, 0.0D),
                0.2F,
                0.3F,
                0.2F,
                0.2F);
            // allay_drop_item_on_block: to its player, the block under the place
            ItemStack thrown = item;
            thrower.getLikedPlayer()
                .ifPresent(
                    player -> com.futureold.advancement.Triggers.itemOnBlock(
                        player,
                        "allay_drop_item_on_block",
                        level,
                        MathHelper.floor_double(targetPos.xCoord),
                        MathHelper.floor_double(targetPos.yCoord) - 1,
                        MathHelper.floor_double(targetPos.zCoord),
                        thrown));
            if (level.getTotalWorldTime() % 7L == 0L && level.rand.nextDouble() < 0.9D) {
                float pitch = THROW_SOUND_PITCHES[level.rand.nextInt(THROW_SOUND_PITCHES.length)];
                thrower.playSound(FutureOld.MOD_ID + ":entity.allay.item_thrown", 1.0F, pitch);
            }
        }
    }

    /** customServerAiStep: the brain, then its activity (AllayAi.updateActivity: idle). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            this.brain.setActiveActivityToFirstValid(Collections.singletonList(Activity.IDLE));
        });
        this.isJumping = this.ai.jumping;
    }

    /** The body turns by its BodyRotationControl. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        this.bodyControl.clientTick();
        return walked;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            this.holdingItemAnimationTicks0 = this.holdingItemAnimationTicks;
            if (hasItemInHand()) {
                this.holdingItemAnimationTicks = MathHelper
                    .clamp_float(this.holdingItemAnimationTicks + 1.0F, 0.0F, LIFTING_ITEM_ANIMATION_DURATION);
            } else {
                this.holdingItemAnimationTicks = MathHelper
                    .clamp_float(this.holdingItemAnimationTicks - 1.0F, 0.0F, LIFTING_ITEM_ANIMATION_DURATION);
            }
            if (isDancing()) {
                this.dancingAnimationTicks++;
                this.spinningAnimationTicks0 = this.spinningAnimationTicks;
                if (isSpinning()) {
                    this.spinningAnimationTicks++;
                } else {
                    this.spinningAnimationTicks--;
                }
                this.spinningAnimationTicks = MathHelper
                    .clamp_float(this.spinningAnimationTicks, 0.0F, SPINNING_ANIMATION_DURATION);
            } else {
                this.dancingAnimationTicks = 0.0F;
                this.spinningAnimationTicks = 0.0F;
                this.spinningAnimationTicks0 = 0.0F;
            }
        } else if (!this.isDead) {
            LISTENERS.add(this);
            tickVibration();
            if (isPanicking()) {
                setDancing(false);
            }
        }
    }

    @Override
    public void setDead() {
        super.setDead();
        LISTENERS.remove(this);
    }

    /** aiStep: 1.7.10's then 26.3's looting; healing 1 each 10 ticks; the dance's end; the duplication cooldown. */
    @Override
    public void onLivingUpdate() {
        // 1.7.10's looting runs after the AI and the move; it stays off from the move's end to here
        this.vanillaLooting = false;
        super.onLivingUpdate();
        this.vanillaLooting = false;
        pickUpLoot();
        if (!this.worldObj.isRemote && isEntityAlive() && this.ticksExisted % 10 == 0) {
            heal(1.0F);
        }
        if (isDancing() && shouldStopDancing() && this.ticksExisted % 20 == 0) {
            setDancing(false);
            this.jukeboxPos = null;
        }
        if (!this.worldObj.isRemote && this.duplicationCooldown > 0L) {
            setDuplicationCooldown(this.duplicationCooldown - 1L);
        }
    }

    // ------------------------------------------------------------------ flying (travelFlying)

    /** Flies at its move control's speed on the server only; the client animates the walk. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            this.prevLimbSwingAmount = this.limbSwingAmount;
            if (this.ridingEntity == null && isEntityAlive()) {
                double dx = this.posX - this.prevPosX;
                double dz = this.posZ - this.prevPosZ;
                float targetSpeed = Math.min(MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F, 1.0F);
                this.limbSwingAmount += (targetSpeed - this.limbSwingAmount) * 0.4F;
                this.limbSwing += this.limbSwingAmount;
            } else {
                this.prevLimbSwingAmount = this.limbSwingAmount = 0.0F;
                this.limbSwing = 0.0F;
            }
            return;
        }
        float speed = isInWater() || handleLavaMovement() ? 0.02F : getAIMoveSpeed();
        moveRelative(speed, strafe, this.ai.yya, forward);
        moveEntity(this.motionX, this.motionY, this.motionZ);
        double drag = isInWater() ? 0.8F : handleLavaMovement() ? 0.5D : 0.91F;
        this.motionX *= drag;
        this.motionY *= drag;
        this.motionZ *= drag;
        this.vanillaLooting = true;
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

    /** checkFallDamage: none. */
    @Override
    protected void updateFallState(double dy, boolean onGround) {}

    @Override
    protected void fall(float distance) {}

    /** playStepSound: none. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    /** isFlapping: off the ground. */
    public boolean isFlapping() {
        return !this.onGround;
    }

    // ------------------------------------------------------------------ the item it holds and carries

    public boolean hasItemInHand() {
        return getHeldItem() != null;
    }

    /** canPickUpLoot: holding something, its pickup cooldown over (never while 1.7.10's looting runs). */
    @Override
    public boolean canPickUpLoot() {
        return !this.vanillaLooting && !isOnPickupCooldown() && hasItemInHand();
    }

    private boolean isOnPickupCooldown() {
        return this.brain.hasMemoryValue(Memory.ITEM_PICKUP_COOLDOWN_TICKS);
    }

    /** What it carries (its SimpleContainer's one slot), or null. */
    public ItemStack getInventory() {
        return this.inventory;
    }

    /** wantsToPickUp: holding something like it, mobGriefing on, room for it. */
    @Override
    public boolean wantsToPickUp(ItemStack itemStack) {
        ItemStack itemInHand = getHeldItem();
        return itemInHand != null && this.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing") && canAddItem(itemStack)
            && allayConsidersItemEqual(itemInHand, itemStack);
    }

    /** Same item and, for potions, the same effects. */
    private static boolean allayConsidersItemEqual(ItemStack item1, ItemStack item2) {
        if (item1.getItem() != item2.getItem()
            || item1.getHasSubtypes() && item1.getItemDamage() != item2.getItemDamage()) {
            return false;
        }
        return potionTag(item1).equals(potionTag(item2));
    }

    private static Object potionTag(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey("CustomPotionEffects") ? tag.getTag("CustomPotionEffects") : "";
    }

    /** SimpleContainer.canAddItem: an empty slot, or one of the same item and data with room. */
    private boolean canAddItem(ItemStack stack) {
        ItemStack slot = this.inventory;
        return slot == null || sameItemSameComponents(slot, stack) && slot.stackSize < slot.getMaxStackSize();
    }

    private static boolean sameItemSameComponents(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    /** SimpleContainer.addItem: what does not fit is left. */
    private ItemStack addItem(ItemStack stack) {
        ItemStack remainder = stack.copy();
        if (this.inventory == null) {
            this.inventory = remainder;
            return null;
        }
        if (sameItemSameComponents(this.inventory, remainder)) {
            int moved = Math.min(remainder.stackSize, this.inventory.getMaxStackSize() - this.inventory.stackSize);
            if (moved > 0) {
                this.inventory.stackSize += moved;
                remainder.stackSize -= moved;
            }
        }
        return remainder.stackSize > 0 ? remainder : null;
    }

    /** SimpleContainer.removeItem(0, count). */
    private ItemStack removeItem(int count) {
        if (this.inventory == null) {
            return null;
        }
        ItemStack taken = this.inventory.splitStack(count);
        if (this.inventory.stackSize <= 0) {
            this.inventory = null;
        }
        return taken;
    }

    /** SimpleContainer.removeAllItems. */
    private List<ItemStack> removeAllItems() {
        List<ItemStack> all = new ArrayList<>();
        if (this.inventory != null) {
            all.add(this.inventory);
            this.inventory = null;
        }
        return all;
    }

    /** Picks up wanted items within 1 block. */
    @SuppressWarnings("unchecked")
    private void pickUpLoot() {
        if (this.worldObj.isRemote || !canPickUpLoot()
            || !isEntityAlive()
            || !this.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
            return;
        }
        for (EntityItem entity : (List<EntityItem>) this.worldObj
            .getEntitiesWithinAABB(EntityItem.class, this.boundingBox.expand(1.0D, 1.0D, 1.0D))) {
            ItemStack stack = entity.getEntityItem();
            if (!entity.isDead && stack != null && stack.stackSize > 0 && entity.delayBeforeCanPickup <= 0
                && wantsToPickUp(stack)) {
                pickUpItem(entity);
            }
        }
    }

    /** InventoryCarrier.pickUpItem: into its slot as much as fits, the pickup shown. */
    private void pickUpItem(EntityItem itemEntity) {
        ItemStack itemStack = itemEntity.getEntityItem();
        if (!wantsToPickUp(itemStack) || !canAddItem(itemStack)) {
            return;
        }
        int count = itemStack.stackSize;
        ItemStack remainder = addItem(itemStack);
        onItemPickup(itemEntity, count - (remainder == null ? 0 : remainder.stackSize));
        if (remainder == null) {
            itemEntity.setDead();
        } else {
            itemStack.stackSize = remainder.stackSize;
            itemEntity.setEntityItemStack(itemStack);
        }
    }

    // ------------------------------------------------------------------ interaction

    /** Duplicates with an amethyst shard while dancing, takes or returns the player's item. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack interactionItem = player.getCurrentEquippedItem();
        ItemStack itemInHand = getHeldItem();
        if (interactionItem != null && interactionItem.getItem() == Items.name_tag
            && interactionItem.hasDisplayName()) {
            return super.interact(player);
        }
        if (isDancing() && interactionItem != null && ModItems.is(interactionItem, "amethyst_shard") && canDuplicate()) {
            if (!this.worldObj.isRemote) {
                duplicateAllay();
                this.worldObj.setEntityState(this, (byte) 18);
                this.worldObj
                    .playSoundAtEntity(this, FutureOld.MOD_ID + ":block.amethyst_block.chime", 2.0F, 1.0F);
                removeInteractionItem(player, interactionItem);
            }
            return true;
        }
        if (itemInHand == null && interactionItem != null) {
            if (!this.worldObj.isRemote) {
                ItemStack itemToGive = interactionItem.copy();
                itemToGive.stackSize = 1;
                setCurrentItemOrArmor(0, itemToGive);
                removeInteractionItem(player, interactionItem);
                this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":entity.allay.item_given", 2.0F, 1.0F);
                this.brain.setMemory(Memory.LIKED_PLAYER, player.getUniqueID());
            }
            return true;
        }
        if (itemInHand != null && interactionItem == null) {
            if (!this.worldObj.isRemote) {
                setCurrentItemOrArmor(0, null);
                this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":entity.allay.item_taken", 2.0F, 1.0F);
                swingItem();
                for (ItemStack itemStack : removeAllItems()) {
                    Behaviors.throwItem(
                        this,
                        itemStack,
                        Vec3.createVectorHelper(this.posX, this.boundingBox.minY, this.posZ));
                }
                this.brain.eraseMemory(Memory.LIKED_PLAYER);
                player.inventory.addItemStackToInventory(itemInHand);
                player.inventoryContainer.detectAndSendChanges();
            }
            return true;
        }
        return super.interact(player);
    }

    /** ItemStack.consume(1, player): not in creative. */
    private static void removeInteractionItem(EntityPlayer player, ItemStack interactionItem) {
        if (!player.capabilities.isCreativeMode) {
            interactionItem.stackSize--;
            if (interactionItem.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    /** isLikedPlayer. */
    public boolean isLikedPlayer(Entity other) {
        if (!(other instanceof EntityPlayer)) {
            return false;
        }
        Optional<UUID> likedPlayer = this.brain.getMemory(Memory.LIKED_PLAYER);
        return likedPlayer.isPresent() && other.getUniqueID()
            .equals(likedPlayer.get());
    }

    @Override
    public boolean considersEntityAsAlly(Entity other) {
        return isLikedPlayer(other);
    }

    // ------------------------------------------------------------------ dancing and duplicating

    public boolean isDancing() {
        return this.dataWatcher.getWatchableObjectByte(DATA_DANCING) != 0;
    }

    /** setDancing: on the server, never starting while it panics. */
    public void setDancing(boolean isDancing) {
        if (!this.worldObj.isRemote && (!isDancing || !isPanicking())) {
            this.dataWatcher.updateObject(DATA_DANCING, (byte) (isDancing ? 1 : 0));
        }
    }

    /** shouldStopDancing: no jukebox, 10 or more from its middle, or no jukebox there now. */
    private boolean shouldStopDancing() {
        if (this.jukeboxPos == null) {
            return true;
        }
        double dx = this.jukeboxPos[0] + 0.5D - this.posX;
        double dy = this.jukeboxPos[1] + 0.5D - this.posY;
        double dz = this.jukeboxPos[2] + 0.5D - this.posZ;
        return dx * dx + dy * dy + dz * dz >= JUKEBOX_NOTIFICATION_RADIUS * JUKEBOX_NOTIFICATION_RADIUS
            || this.worldObj.getBlock(this.jukeboxPos[0], this.jukeboxPos[1], this.jukeboxPos[2]) != Blocks.jukebox;
    }

    /** setJukeboxPlaying: a jukebox playing starts the dance (if not dancing yet); its own stopping ends it. */
    public void setJukeboxPlaying(int x, int y, int z, boolean isPlaying) {
        if (isPlaying) {
            if (!isDancing()) {
                this.jukeboxPos = new int[] { x, y, z };
                setDancing(true);
            }
        } else if (this.jukeboxPos == null || this.jukeboxPos[0] == x && this.jukeboxPos[1] == y
            && this.jukeboxPos[2] == z) {
                this.jukeboxPos = null;
                setDancing(false);
            }
    }

    /** isSpinning: the first 15 ticks of each 55 of the dance. */
    public boolean isSpinning() {
        return this.dancingAnimationTicks % DANCING_LOOP_DURATION < SPINNING_ANIMATION_DURATION;
    }

    public float getHoldingItemAnimationProgress(float a) {
        return (this.holdingItemAnimationTicks0 + a * (this.holdingItemAnimationTicks - this.holdingItemAnimationTicks0))
            / LIFTING_ITEM_ANIMATION_DURATION;
    }

    public float getSpinningProgress(float a) {
        return (this.spinningAnimationTicks0 + a * (this.spinningAnimationTicks - this.spinningAnimationTicks0))
            / SPINNING_ANIMATION_DURATION;
    }

    private void setDuplicationCooldown(long duplicationCooldown) {
        this.duplicationCooldown = duplicationCooldown;
        this.dataWatcher.updateObject(DATA_CAN_DUPLICATE, (byte) (duplicationCooldown == 0L ? 1 : 0));
    }

    private void resetDuplicationCooldown() {
        setDuplicationCooldown(DUPLICATION_COOLDOWN_TICKS);
    }

    private boolean canDuplicate() {
        return this.dataWatcher.getWatchableObjectByte(DATA_CAN_DUPLICATE) != 0;
    }

    /** duplicateAllay: a new one where it is (kept), both resting. */
    private void duplicateAllay() {
        EntityAllay allay = new EntityAllay(this.worldObj);
        allay.setLocationAndAngles(this.posX, this.posY, this.posZ, allay.rotationYaw, allay.rotationPitch);
        allay.func_110163_bv();
        allay.resetDuplicationCooldown();
        resetDuplicationCooldown();
        this.worldObj.spawnEntityInWorld(allay);
    }

    /** handleEntityEvent 18: three hearts. */
    @Override
    @SideOnly(Side.CLIENT)
    public void handleHealthUpdate(byte id) {
        if (id == 18) {
            for (int i = 0; i < NUM_OF_DUPLICATION_HEARTS; i++) {
                double xd = this.rand.nextGaussian() * 0.02D;
                double yd = this.rand.nextGaussian() * 0.02D;
                double zd = this.rand.nextGaussian() * 0.02D;
                this.worldObj.spawnParticle(
                    "heart",
                    this.posX + this.width * (2.0D * this.rand.nextDouble() - 1.0D),
                    this.boundingBox.minY + this.height * this.rand.nextDouble() + 0.5D,
                    this.posZ + this.width * (2.0D * this.rand.nextDouble() - 1.0D),
                    xd,
                    yd,
                    zd);
            }
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ hearing (VibrationSystem, JukeboxListener)

    /** A note block played (note_block_play, the only event of allay_can_listen): the allays near hear it. */
    public static void noteBlockPlayed(World world, int x, int y, int z) {
        if (world.isRemote || LISTENERS.isEmpty()) {
            return;
        }
        for (EntityAllay a : new ArrayList<>(LISTENERS)) {
            if (a.worldObj == world && !a.isDead) {
                a.offerVibration(x, y, z);
            }
        }
    }

    /** JUKEBOX_PLAY and JUKEBOX_STOP_PLAY: told to the allays within 10 of their eyes. */
    public static void jukebox(World world, int x, int y, int z, boolean playing) {
        if (world.isRemote || LISTENERS.isEmpty()) {
            return;
        }
        for (EntityAllay a : new ArrayList<>(LISTENERS)) {
            if (a.worldObj == world && !a.isDead
                && a.eyeDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D)
                    <= JUKEBOX_NOTIFICATION_RADIUS * JUKEBOX_NOTIFICATION_RADIUS) {
                a.setJukeboxPlaying(x, y, z, playing);
            }
        }
    }

    private double eyeDistanceSq(double x, double y, double z) {
        double dx = x - this.posX;
        double dy = y - (this.posY + EYE_HEIGHT);
        double dz = z - this.posZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Hears a note block within 16 blocks with no wool in between; the nearest one wins. */
    private void offerVibration(int x, int y, int z) {
        double sx = x + 0.5D;
        double sy = y + 0.5D;
        double sz = z + 0.5D;
        double d = eyeDistanceSq(sx, sy, sz);
        if (d > VIBRATION_EVENT_LISTENER_RANGE * VIBRATION_EVENT_LISTENER_RANGE || this.currentVibrationPos != null
            || !canReceiveVibration(x, y, z)) {
            return;
        }
        if (com.futureold.block.Vibrations
            .occludedBetween(this.worldObj, sx, sy, sz, this.posX, this.posY + EYE_HEIGHT, this.posZ)) {
            return;
        }
        float distance = (float) Math.sqrt(d);
        long now = this.worldObj.getTotalWorldTime();
        // shouldReplaceVibration: none yet, or a nearer one of the same tick (one kind of event: no tie to break)
        if (this.candidatePos == null || now == this.candidateTick && distance < this.candidateDistance) {
            this.candidatePos = new double[] { sx, sy, sz };
            this.candidateDistance = distance;
            this.candidateTick = now;
        }
    }

    /** VibrationUser.canReceiveVibration: any without a note block of its own, else that one (close enough). */
    private boolean canReceiveVibration(int x, int y, int z) {
        Optional<int[]> maybeGlobalPos = this.brain.getMemory(Memory.LIKED_NOTEBLOCK_POSITION);
        if (!maybeGlobalPos.isPresent()) {
            return true;
        }
        int[] globalPos = maybeGlobalPos.get();
        return isCloseEnough(globalPos) && globalPos[1] == x && globalPos[2] == y && globalPos[3] == z;
    }

    /** Sends the heard vibration on its way and receives it on arrival. */
    private void tickVibration() {
        long now = this.worldObj.getTotalWorldTime();
        if (this.currentVibrationPos == null && this.candidatePos != null && this.candidateTick < now) {
            this.currentVibrationPos = this.candidatePos;
            this.currentVibrationDistance = this.candidateDistance;
            this.travelTimeInTicks = MathHelper.floor_float(this.candidateDistance);
            this.candidatePos = null;
            FutureOld.proxy.vibrationTo(
                this.worldObj,
                this.currentVibrationPos[0],
                this.currentVibrationPos[1],
                this.currentVibrationPos[2],
                this.posX,
                this.posY + EYE_HEIGHT,
                this.posZ,
                Math.max(1, this.travelTimeInTicks));
        }
        if (this.currentVibrationPos != null) {
            this.travelTimeInTicks--;
            if (this.travelTimeInTicks <= 0) {
                double[] p = this.currentVibrationPos;
                this.currentVibrationPos = null;
                hearNoteblock(
                    MathHelper.floor_double(p[0]),
                    MathHelper.floor_double(p[1]),
                    MathHelper.floor_double(p[2]));
            }
        }
    }

    // ------------------------------------------------------------------ damage, death

    /** hurtServer: its player cannot hurt it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isLikedPlayer(source.getEntity())) {
            return false;
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    /** dropEquipment: what it carries and holds, for sure. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        dropAllayEquipment();
    }

    private void dropAllayEquipment() {
        for (ItemStack stack : removeAllItems()) {
            entityDropItem(stack, 0.0F);
        }
        ItemStack itemStack = getHeldItem();
        if (itemStack != null && !com.futureold.item.ModEnchantments.vanishes(itemStack)) {
            entityDropItem(itemStack, 0.0F);
            setCurrentItemOrArmor(0, null);
        }
    }

    /** dropAllDeathLoot: the equipment drops even without doMobLoot (1.7.10 drops it only with). */
    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!this.worldObj.isRemote && !this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobLoot")) {
            dropAllayEquipment();
        }
    }

    /** No loot table of its own. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {}

    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return 0;
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + (hasItemInHand() ? ":entity.allay.ambient_with_item"
            : ":entity.allay.ambient_without_item");
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.allay.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.allay.death";
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    // ------------------------------------------------------------------ rendering

    /** AllayRenderer.getBlockLightLevel: block light 15, the sky's as it is. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        return super.getBrightnessForRender(partial) & 0xFFFF0000 | 15 << 4;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        NBTTagList items = new NBTTagList();
        if (this.inventory != null) {
            items.appendTag(this.inventory.writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("Inventory", items);
        NBTTagCompound listener = new NBTTagCompound();
        if (this.currentVibrationPos != null) {
            NBTTagCompound event = new NBTTagCompound();
            event.setString("game_event", "minecraft:note_block_play");
            event.setFloat("distance", this.currentVibrationDistance);
            NBTTagList pos = new NBTTagList();
            for (double v : this.currentVibrationPos) {
                pos.appendTag(new net.minecraft.nbt.NBTTagDouble(v));
            }
            event.setTag("pos", pos);
            listener.setTag("event", event);
            listener.setInteger("event_delay", this.travelTimeInTicks);
        }
        tag.setTag("listener", listener);
        tag.setLong("DuplicationCooldown", this.duplicationCooldown);
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        NBTTagList items = tag.getTagList("Inventory", 10);
        this.inventory = items.tagCount() > 0 ? ItemStack.loadItemStackFromNBT(items.getCompoundTagAt(0)) : null;
        NBTTagCompound listener = tag.getCompoundTag("listener");
        this.currentVibrationPos = null;
        if (listener.hasKey("event")) {
            NBTTagCompound event = listener.getCompoundTag("event");
            NBTTagList pos = event.getTagList("pos", 6);
            if (pos.tagCount() == 3) {
                this.currentVibrationPos = new double[] { pos.func_150309_d(0), pos.func_150309_d(1),
                    pos.func_150309_d(2) };
                this.currentVibrationDistance = event.getFloat("distance");
                this.travelTimeInTicks = listener.getInteger("event_delay");
            }
        }
        setDuplicationCooldown(tag.getInteger("DuplicationCooldown"));
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
