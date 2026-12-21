package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.material.Material;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** Llama: tameable pack animal with chest, carpet, spit attack and caravans. */
public class EntityLlama extends EntityModAnimal implements Goals.Mount, Goals.RangedAttacker {

    public static final String[] VARIANTS = { "creamy", "white", "brown", "gray" };
    /** DyeColor's names by 1.7.10's carpet meta (the wool's colors in 26.3's order). */
    public static final String[] COLORS = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };
    public static final int GUI = 8;

    private static final int MAX_STRENGTH = 5;
    private static final int DATA_FLAGS = 16;
    private static final int DATA_CHEST = 17;
    private static final int DATA_STRENGTH = 18;
    private static final int DATA_VARIANT = 19;
    private static final int DATA_BODY = 20;
    private static final int FLAG_TAME = 2;
    private static final int FLAG_BRED = 8;
    private static final int FLAG_EATING = 16;
    /** AbstractHorse.generateMaxHealth's bounds (15 + nextInt(8) + nextInt(9)), generateSpeed's (0 and 1). */
    private static final float MIN_HEALTH = 15.0F;
    private static final float MAX_HEALTH = 15.0F + 7 + 8;
    private static final double MIN_SPEED = 0.45D * 0.25D;
    private static final double MAX_SPEED = (0.45D + 0.9D) * 0.25D;
    /** Llama's passenger attachment (0, 1.37, -0.3); a player's vehicle attachment 0.6 (as EntityModBoat's). */
    private static final double PASSENGER_Y = 1.37D;
    private static final double PASSENGER_Z = -0.3D;

    protected InventoryBasic inventory;
    private int temper;
    private UUID owner;
    private boolean didSpit;
    EntityLlama caravanHead;
    EntityLlama caravanTail;
    private final Goals.Panic panic;

    public EntityLlama(World world) {
        super(world);
        setSize(0.9F, 1.87F);
        // the step height attribute: 1
        this.stepHeight = 1.0F;
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.navigation.setRequiredPathLength(40.0F);
        createInventory();
        // registerGoals
        this.panic = new Goals.Panic(this.ai, 1.2D);
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, new Goals.RunAroundLikeCrazy(this.ai, 1.2D));
        this.ai.goalSelector.addGoal(2, new FollowCaravanGoal(2.1D));
        this.ai.goalSelector.addGoal(3, new Goals.RangedAttack(this.ai, 1.25D, 40, 20.0F));
        this.ai.goalSelector.addGoal(3, this.panic);
        this.ai.goalSelector.addGoal(4, new Goals.Breed(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(5, new Goals.Tempt(this.ai, 1.25D, EntityLlama::isTemptItem, false));
        this.ai.goalSelector.addGoal(6, new Goals.FollowParent(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(7, new Goals.WaterAvoidingRandomStroll(this.ai, 0.7D, 0.001F));
        this.ai.goalSelector.addGoal(8, new Goals.LookAtPlayer(this.ai, 6.0F));
        this.ai.goalSelector.addGoal(9, new Goals.RandomLookAround(this.ai));
        this.ai.targetSelector.addGoal(1, new HurtByTargetGoal());
        this.ai.targetSelector.addGoal(2, new AttackWolfGoal());
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityLlama.class, "llama", 25, mod, 160, 3, true);
    }

    // ------------------------------------------------------------------ the llama's data

    public static final class Data {

        /** llama_food, llama_tempt_items (references). */
        public List<String> food = Collections.emptyList();
        public List<String> tempt = Collections.emptyList();
        /** 1.7.10's biome id -> [weight, min, max]. */
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityLlama.class.getResourceAsStream("/assets/futureold/llamas.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("llamas.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** llama_food: wheat, the hay bale. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    /** llama_tempt_items: the hay bale. */
    public static boolean isTemptItem(ItemStack stack) {
        return Refs.matchesAny(data().tempt, stack);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    /** A wool carpet (Equippable.llamaSwag: the body slot of llamas and trader llamas). */
    public static boolean isCarpet(ItemStack stack) {
        return stack != null && stack.getItem() == Item.getItemFromBlock(Blocks.carpet);
    }

    // ------------------------------------------------------------------ synced data

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_FLAGS, (byte) 0);
        this.dataWatcher.addObject(DATA_CHEST, (byte) 0);
        this.dataWatcher.addObject(DATA_STRENGTH, 0);
        this.dataWatcher.addObject(DATA_VARIANT, 0);
        this.dataWatcher.addObjectByDataType(DATA_BODY, 5);
    }

    private boolean getHorseFlag(int flag) {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & flag) != 0;
    }

    private void setHorseFlag(int flag, boolean value) {
        byte current = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        this.dataWatcher.updateObject(DATA_FLAGS, (byte) (value ? current | flag : current & ~flag));
    }

    @Override
    public boolean isTamed() {
        return getHorseFlag(FLAG_TAME);
    }

    public void setTamed(boolean tamed) {
        setHorseFlag(FLAG_TAME, tamed);
    }

    public boolean isBred() {
        return getHorseFlag(FLAG_BRED);
    }

    public void setBred(boolean bred) {
        setHorseFlag(FLAG_BRED, bred);
    }

    public boolean isEating() {
        return getHorseFlag(FLAG_EATING);
    }

    public void setEating(boolean eating) {
        setHorseFlag(FLAG_EATING, eating);
    }

    public boolean hasChest() {
        return this.dataWatcher.getWatchableObjectByte(DATA_CHEST) != 0;
    }

    public void setChest(boolean chest) {
        this.dataWatcher.updateObject(DATA_CHEST, (byte) (chest ? 1 : 0));
    }

    public int getStrength() {
        return this.dataWatcher.getWatchableObjectInt(DATA_STRENGTH);
    }

    private void setStrength(int strength) {
        this.dataWatcher.updateObject(DATA_STRENGTH, Math.max(1, Math.min(MAX_STRENGTH, strength)));
    }

    /** setRandomStrength: 1 to 3, one time in 25 1 to 5. */
    private void setRandomStrength() {
        int maxStrength = this.rand.nextFloat() < 0.04F ? 5 : 3;
        setStrength(1 + this.rand.nextInt(maxStrength));
    }

    /** Variant.byId: out of range is clamped. */
    public int getVariant() {
        return Math.max(0, Math.min(VARIANTS.length - 1, this.dataWatcher.getWatchableObjectInt(DATA_VARIANT)));
    }

    public void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_VARIANT, Math.max(0, Math.min(VARIANTS.length - 1, variant)));
    }

    /** The body slot: its carpet. */
    public ItemStack getBodyItem() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_BODY);
    }

    /** Sets the carpet slot with an equip sound. */
    public void setBodyItem(ItemStack stack) {
        ItemStack old = getBodyItem();
        this.dataWatcher.updateObject(DATA_BODY, stack == null ? null : stack.copy());
        if (stack == null) {
            this.dataWatcher.setObjectWatched(DATA_BODY);
        }
        if (this.worldObj.isRemote || this.ticksExisted == 0 || old == null && stack == null
            || old != null && stack != null && ItemStack.areItemStacksEqual(old, stack)) {
            return;
        }
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, stack == null ? 4 : 5, this);
        if (stack != null && isCarpet(stack)) {
            playSound(FutureOld.MOD_ID + ":entity.llama.swag", 1.0F, 1.0F);
        }
    }

    public boolean isWearingBodyArmor() {
        return isCarpet(getBodyItem());
    }

    public boolean isTraderLlama() {
        return false;
    }

    // ------------------------------------------------------------------ attributes and size

    /** Llama attributes: horse base with chested horse speed. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(53.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.175F);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    /** EntityTypes: eyes at 1.7765 (a baby's half). */
    @Override
    public float getEyeHeight() {
        return isChild() ? 1.7765F * 0.5F : 1.7765F;
    }

    // ------------------------------------------------------------------ inventory

    /** getInventoryColumns: its strength with a chest, else none. */
    public int getInventoryColumns() {
        return hasChest() ? getStrength() : 0;
    }

    public InventoryBasic getInventory() {
        return this.inventory;
    }

    /** createInventory: three rows of its columns, what fits of the old kept. */
    protected void createInventory() {
        InventoryBasic old = this.inventory;
        this.inventory = new InventoryBasic("futureold.llama", false, getInventoryColumns() * 3);
        if (old != null) {
            int max = Math.min(old.getSizeInventory(), this.inventory.getSizeInventory());
            for (int slot = 0; slot < max; slot++) {
                ItemStack stack = old.getStackInSlot(slot);
                if (stack != null) {
                    this.inventory.setInventorySlotContents(slot, stack.copy());
                }
            }
        }
    }

    /** hasInventoryChanged: the screen is of an inventory it no longer has. */
    public boolean hasInventoryChanged(InventoryBasic open) {
        return this.inventory != open;
    }

    /** openCustomInventoryScreen: tamed, not ridden by another. */
    public void openCustomInventoryScreen(EntityPlayer player) {
        if (!this.worldObj.isRemote && (this.riddenByEntity == null || this.riddenByEntity == player) && isTamed()) {
            player.openGui(FutureOld.instance, GUI, this.worldObj, getEntityId(), 0, 0);
        }
    }

    /** equipChest. */
    private void equipChest(EntityPlayer player, ItemStack stack) {
        setChest(true);
        playChestEquipsSound();
        usePlayerItem(player, stack);
        createInventory();
    }

    // ------------------------------------------------------------------ temper and taming

    @Override
    public int getTemper() {
        return this.temper;
    }

    public void setTemper(int temper) {
        this.temper = temper;
    }

    @Override
    public int getMaxTemper() {
        return 30;
    }

    @Override
    public int modifyTemper(int amount) {
        int t = MathHelper.clamp_int(getTemper() + amount, 0, getMaxTemper());
        setTemper(t);
        return t;
    }

    public UUID getOwnerId() {
        return this.owner;
    }

    @Override
    public void tameWithName(EntityPlayer player) {
        this.owner = player.getUniqueID();
        setTamed(true);
        if (!this.worldObj.isRemote) {
            com.futureold.advancement.Triggers.entity(player, "tame_animal", "entity", this);
        }
        this.worldObj.setEntityState(this, (byte) 7);
    }

    /** makeMad: its angry sound (a llama does not rear). */
    @Override
    public void makeMad() {
        if (!this.worldObj.isRemote) {
            playSound(getAngrySound(), getSoundVolume(), getSoundPitch());
        }
    }

    /** spawnTamingParticles: hearts (7) or smoke (6). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 7 || id == 6) {
            String particle = id == 7 ? "heart" : "smoke";
            for (int i = 0; i < 7; i++) {
                this.worldObj.spawnParticle(
                    particle,
                    this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                    this.boundingBox.minY + this.rand.nextDouble() * this.height + 0.5D,
                    this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                    this.rand.nextGaussian() * 0.02D,
                    this.rand.nextGaussian() * 0.02D,
                    this.rand.nextGaussian() * 0.02D);
            }
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ interaction

    /** Shears take off the carpet; otherwise horse-style interaction. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && stack.getItem() == Items.name_tag) {
            return false;
        }
        boolean done = mobInteract(player, stack);
        if (done && !this.worldObj.isRemote) {
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
        }
        return done;
    }

    private boolean mobInteract(EntityPlayer player, ItemStack stack) {
        // Entity.interact: shearing the carpet off (Mob.canShearEquipment: not ridden)
        if (stack != null && stack.getItem() == Items.shears
            && this.riddenByEntity == null
            && !player.isSneaking()
            && getBodyItem() != null) {
            if (!this.worldObj.isRemote) {
                ItemStack carpet = getBodyItem().copy();
                stack.damageItem(1, player);
                setBodyItem(null);
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                // spawned at its passenger attachment
                entityDropItem(carpet, (float) (isChild() ? PASSENGER_Y * 0.5D : PASSENGER_Y));
                playSound(FutureOld.MOD_ID + ":item.llama_carpet.unequip", 1.0F, 1.0F);
            }
            return true;
        }
        // AbstractChestedHorse.mobInteract
        boolean shouldOpenInventory = !isChild() && isTamed() && player.isSneaking();
        if (this.riddenByEntity == null && !shouldOpenInventory && stack != null) {
            if (isFood(stack)) {
                return fedFood(player, stack);
            }
            if (!isTamed()) {
                makeMad();
                return true;
            }
            if (!hasChest() && stack.getItem() == Item.getItemFromBlock(Blocks.chest)) {
                if (!this.worldObj.isRemote) {
                    equipChest(player, stack);
                }
                return true;
            }
        }
        // AbstractHorse.mobInteract
        if (this.riddenByEntity != null || isChild()) {
            return super.interact(player);
        }
        if (isTamed() && player.isSneaking()) {
            openCustomInventoryScreen(player);
            return true;
        }
        if (stack != null) {
            if (stack.getItem()
                .itemInteractionForEntity(stack, player, this)) {
                return true;
            }
            if (isCarpet(stack) && !isWearingBodyArmor()) {
                if (!this.worldObj.isRemote) {
                    ItemStack one = stack.copy();
                    one.stackSize = 1;
                    usePlayerItem(player, stack);
                    setBodyItem(one);
                }
                return true;
            }
        }
        doPlayerRide(player);
        return true;
    }

    /** fedFood: what it ate is used up. */
    private boolean fedFood(EntityPlayer player, ItemStack stack) {
        boolean ateFood = handleEating(player, stack);
        if (ateFood) {
            usePlayerItem(player, stack);
        }
        return ateFood || this.worldObj.isRemote;
    }

    /** Feeding with wheat or hay: heals, grows babies, adds temper, starts breeding. */
    protected boolean handleEating(EntityPlayer player, ItemStack stack) {
        int ageUp = 0;
        int temperUp = 0;
        float heal = 0.0F;
        boolean itemUsed = false;
        if (stack.getItem() == Items.wheat) {
            ageUp = 10;
            temperUp = 3;
            heal = 2.0F;
        } else if (stack.getItem() == Item.getItemFromBlock(Blocks.hay_block)) {
            ageUp = 90;
            temperUp = 6;
            heal = 10.0F;
            if (isTamed() && getGrowingAge() == 0 && !isInLove()) {
                itemUsed = true;
                func_146082_f(player);
            }
        }
        if (getHealth() < getMaxHealth() && heal > 0.0F) {
            heal(heal);
            itemUsed = true;
        }
        if (isChild() && ageUp > 0 && !AgeLock.isLocked(this)) {
            this.worldObj.spawnParticle(
                "happyVillager",
                this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                this.boundingBox.minY + this.rand.nextDouble() * this.height + 0.5D,
                this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                0.0D,
                0.0D,
                0.0D);
            if (!this.worldObj.isRemote) {
                addGrowth(ageUp);
                itemUsed = true;
            }
        }
        if (temperUp > 0 && (itemUsed || !isTamed()) && getTemper() < getMaxTemper() && !this.worldObj.isRemote) {
            modifyTemper(temperUp);
            itemUsed = true;
        }
        if (itemUsed && !this.worldObj.isRemote) {
            playSound(getEatingSound(), 1.0F, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
        }
        return itemUsed;
    }

    /** doPlayerRide: the player takes its turn and gets on. */
    protected void doPlayerRide(EntityPlayer player) {
        setEating(false);
        if (!this.worldObj.isRemote) {
            player.rotationYaw = this.rotationYaw;
            player.rotationPitch = this.rotationPitch;
            player.mountEntity(this);
        }
    }

    /** isImmobile: dying or eating. */
    @Override
    protected boolean isMovementBlocked() {
        return super.isMovementBlocked() || isEating();
    }

    /** isPushable: not with a rider. */
    @Override
    public boolean canBePushed() {
        return this.riddenByEntity == null;
    }

    @Override
    public boolean isOnLadder() {
        return false;
    }

    // ------------------------------------------------------------------ riding

    /** Places the rider on the llama's back. */
    @Override
    public void updateRiderPosition() {
        Entity rider = this.riddenByEntity;
        if (rider == null) {
            return;
        }
        double y = isChild() ? (1.87D - 0.25D) * 0.5D : PASSENGER_Y;
        double back = isChild() ? PASSENGER_Z * 0.5D : PASSENGER_Z;
        double yaw = this.rotationYaw * Math.PI / 180.0D;
        double feet = this.posY + y - (rider instanceof EntityPlayer ? 0.6D : 0.0D);
        // 1.7.10 puts a player's posY at feet + its offset (getYOffset: half a block under it)
        double py = rider instanceof EntityPlayer ? feet + 0.5D + rider.getYOffset() : feet + rider.yOffset;
        rider.setPosition(this.posX - Math.sin(yaw) * back, py, this.posZ + Math.cos(yaw) * back);
        if (rider instanceof EntityLivingBase) {
            ((EntityLivingBase) rider).renderYawOffset = this.renderYawOffset;
        }
    }

    @Override
    public double getMountedYOffset() {
        return PASSENGER_Y - 0.6D + 0.5D;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        // AbstractHorse.aiStep: one health back now and then
        if (!this.worldObj.isRemote && isEntityAlive()) {
            if (this.rand.nextInt(900) == 0 && this.deathTime == 0) {
                heal(1.0F);
            }
        }
        // the client's inventory takes the size of its chest
        if (this.worldObj.isRemote && this.inventory.getSizeInventory() != getInventoryColumns() * 3) {
            createInventory();
        }
    }

    /** A bred baby walks toward a bred adult when not in a caravan. */
    @Override
    protected void customServerAiStep() {
        if (!inCaravan() && isBred() && isChild() && !isEating()) {
            EntityLlama mommy = null;
            double best = Double.MAX_VALUE;
            for (Object o : this.worldObj.getEntitiesWithinAABB(EntityLlama.class, this.boundingBox
                .expand(16.0D, 16.0D, 16.0D))) {
                EntityLlama other = (EntityLlama) o;
                double d = getDistanceSqToEntity(other);
                if (other != this && other.isBred() && d <= 256.0D && d < best) {
                    best = d;
                    mommy = other;
                }
            }
            if (mommy != null && best > 4.0D) {
                this.ai.navigation.createPath(mommy, 0);
            }
        }
    }

    /** Walks up to the leash holder within the lead's slack. */
    @Override
    protected void updateLeashedState() {
        super.updateLeashedState();
        Entity holder = getLeashedToEntity();
        if (this.worldObj.isRemote || !getLeashed() || holder == null || holder.worldObj != this.worldObj) {
            return;
        }
        double distanceTo = getDistanceToEntity(holder);
        if (distanceTo > 6.0D - holder.width - this.width) {
            // onElasticLeashPull: eating stops
            if (isEating()) {
                setEating(false);
            }
            return;
        }
        if (isPanicking()) {
            return;
        }
        Vec3 delta = Vec3.createVectorHelper(holder.posX - this.posX, holder.posY - this.posY, holder.posZ - this.posZ)
            .normalize();
        double scale = Math.max(distanceTo - 2.0D, 0.0D);
        this.ai.navigation.moveTo(
            this.posX + delta.xCoord * scale,
            this.posY + delta.yCoord * scale,
            this.posZ + delta.zCoord * scale,
            2.0D);
    }

    /** PathfinderMob.isPanicking: a panic goal runs. */
    protected boolean isPanicking() {
        return this.ai.goalSelector.isRunning(this.panic);
    }

    // ------------------------------------------------------------------ caravan

    public void leaveCaravan() {
        if (this.caravanHead != null) {
            this.caravanHead.caravanTail = null;
        }
        this.caravanHead = null;
    }

    public void joinCaravan(EntityLlama head) {
        this.caravanHead = head;
        this.caravanHead.caravanTail = this;
    }

    public boolean hasCaravanTail() {
        return this.caravanTail != null;
    }

    public boolean inCaravan() {
        return this.caravanHead != null;
    }

    public EntityLlama getCaravanHead() {
        return this.caravanHead;
    }

    // ------------------------------------------------------------------ spitting

    @Override
    public void performRangedAttack(EntityLivingBase target, float power) {
        spit(target);
    }

    /** spit: toward a third of the target's height, raised by a fifth of the distance; power 1.5, uncertainty 10. */
    private void spit(EntityLivingBase target) {
        EntityLlamaSpit spit = new EntityLlamaSpit(this.worldObj, this);
        double xd = target.posX - this.posX;
        double yd = target.boundingBox.minY + target.height / 3.0D - spit.posY;
        double zd = target.posZ - this.posZ;
        double yo = Math.sqrt(xd * xd + zd * zd) * 0.2F;
        if (!this.worldObj.isRemote) {
            spit.shoot(xd, yd + yo, zd, 1.5F, 10.0F);
            this.worldObj.spawnEntityInWorld(spit);
        }
        if (!isSilent()) {
            playSound(
                FutureOld.MOD_ID + ":entity.llama.spit",
                1.0F,
                1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
        }
        this.didSpit = true;
    }

    private boolean isSilent() {
        return false;
    }

    // ------------------------------------------------------------------ hurt and falling

    /** Fall damage from 6 blocks at half, passed to the rider. */
    @Override
    protected void fall(float distance) {
        distance = ForgeHooks.onLivingFall(this, distance);
        if (distance <= 0.0F) {
            return;
        }
        int dmg = MathHelper.floor_double((distance + 1.0E-6D - 6.0D) * 0.5D);
        if (dmg <= 0) {
            return;
        }
        if (distance >= 6.0F) {
            attackEntityFrom(DamageSource.fall, dmg);
            Entity rider = this.riddenByEntity;
            float riderFall = rider instanceof EntityLivingBase
                ? ForgeHooks.onLivingFall((EntityLivingBase) rider, distance)
                : 0.0F;
            if (riderFall > 0.0F) {
                int riderDmg = MathHelper.floor_double(riderFall + 1.0E-6D - 3.0D);
                if (riderDmg > 0) {
                    rider.attackEntityFrom(DamageSource.fall, riderDmg);
                }
            }
        }
        Block block = this.worldObj.getBlock(
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY - 0.2D - this.yOffset),
            MathHelper.floor_double(this.posZ));
        if (block.getMaterial() != Material.air) {
            Block.SoundType st = block.stepSound;
            playSound(st.getStepResourcePath(), st.getVolume() * 0.5F, st.getPitch() * 0.75F);
        }
    }

    // ------------------------------------------------------------------ breeding and spawning

    /** canMate: another llama, both tamed adults at full health in love, neither riding nor ridden. */
    @Override
    public boolean canMateWith(net.minecraft.entity.passive.EntityAnimal partner) {
        return partner != this && partner instanceof EntityLlama && canParent() && ((EntityLlama) partner).canParent();
    }

    protected boolean canParent() {
        return this.riddenByEntity == null && this.ridingEntity == null
            && isTamed()
            && !isChild()
            && getHealth() >= getMaxHealth()
            && isInLove();
    }

    /** makeNewLlama. */
    protected EntityLlama makeNewLlama() {
        return new EntityLlama(this.worldObj);
    }

    /** Baby llama with mixed stats and one parent's coat. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityLlama baby = makeNewLlama();
        if (baby != null && partner instanceof EntityLlama) {
            EntityLlama other = (EntityLlama) partner;
            setOffspringAttribute(other, baby, SharedMonsterAttributes.maxHealth, MIN_HEALTH, MAX_HEALTH);
            setOffspringAttribute(other, baby, SharedMonsterAttributes.movementSpeed, MIN_SPEED, MAX_SPEED);
            baby.setHealth(baby.getMaxHealth());
            int babyStrength = this.rand.nextInt(Math.max(getStrength(), other.getStrength())) + 1;
            if (this.rand.nextFloat() < 0.03F) {
                babyStrength++;
            }
            baby.setStrength(babyStrength);
            baby.setVariant(this.rand.nextBoolean() ? getVariant() : other.getVariant());
        }
        return baby;
    }

    private void setOffspringAttribute(EntityLlama partner, EntityLlama baby,
        net.minecraft.entity.ai.attributes.IAttribute attribute, double min, double max) {
        double value = createOffspringAttribute(
            getEntityAttribute(attribute).getBaseValue(),
            partner.getEntityAttribute(attribute)
                .getBaseValue(),
            min,
            max);
        baby.getEntityAttribute(attribute)
            .setBaseValue(value);
    }

    /** AbstractHorse.createOffspringAttribute: about the parents' mean, reflected back within the bounds. */
    private double createOffspringAttribute(double a, double b, double min, double max) {
        a = MathHelper.clamp_double(a, min, max);
        b = MathHelper.clamp_double(b, min, max);
        double margin = 0.15D * (max - min);
        double range = Math.abs(a - b) + margin * 2.0D;
        double average = (a + b) / 2.0D;
        double babyQuality = (this.rand.nextDouble() + this.rand.nextDouble() + this.rand.nextDouble()) / 3.0D - 0.5D;
        double value = average + range * babyQuality;
        if (value > max) {
            return max - (value - max);
        }
        if (value < min) {
            return min + (min - value);
        }
        return value;
    }

    /** LlamaGroupData: the group's coat; AgeableMobGroupData(true): after the first, a baby one time in 20. */
    protected static class GroupData implements IEntityLivingData {

        final int variant;
        final boolean shouldSpawnBaby;
        int groupSize;

        GroupData(int variant, boolean shouldSpawnBaby) {
            this.variant = variant;
            this.shouldSpawnBaby = shouldSpawnBaby;
        }
    }

    /** Spawn setup: strength, group coat and health. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        setRandomStrength();
        int variant;
        if (groupData instanceof GroupData) {
            variant = ((GroupData) groupData).variant;
        } else {
            variant = this.rand.nextInt(VARIANTS.length);
            groupData = newGroupData(variant);
        }
        setVariant(variant);
        IAttributeInstance health = getEntityAttribute(SharedMonsterAttributes.maxHealth);
        health.setBaseValue(15.0F + this.rand.nextInt(8) + this.rand.nextInt(9));
        setHealth(getMaxHealth());
        GroupData group = (GroupData) groupData;
        if (group.shouldSpawnBaby && group.groupSize > 0 && this.rand.nextFloat() <= 0.05F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    protected GroupData newGroupData(int variant) {
        return new GroupData(variant, true);
    }

    /** AbstractHorse.getMaxSpawnClusterSize: 6 (1.7.10's default 4). */
    @Override
    public int getMaxSpawnedInChunk() {
        return 6;
    }

    // ------------------------------------------------------------------ sounds and drops

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.llama.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.llama.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.llama.death";
    }

    protected String getAngrySound() {
        return FutureOld.MOD_ID + ":entity.llama.angry";
    }

    protected String getEatingSound() {
        return FutureOld.MOD_ID + ":entity.llama.eat";
    }

    @Override
    protected void playEatingSound() {
        playSound(getEatingSound(), 1.0F, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F);
    }

    /** playChestEquipsSound: entity.llama.chest. */
    protected void playChestEquipsSound() {
        playSound(
            FutureOld.MOD_ID + ":entity.llama.chest",
            1.0F,
            (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
    }

    /** playStepSound: entity.llama.step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(FutureOld.MOD_ID + ":entity.llama.step", 0.15F, 1.0F);
    }

    /** AbstractHorse.getSoundVolume: 0.8. */
    @Override
    protected float getSoundVolume() {
        return 0.8F;
    }

    /** getAmbientSoundInterval: 400. */
    @Override
    public int getTalkInterval() {
        return 400;
    }

    /** The loot table: 0 to 2 leather, plus 0 to looting. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        if (n > 0) {
            entityDropItem(new ItemStack(Items.leather, n), 0.0F);
        }
    }

    /** dropEquipment: the carpet (a guaranteed drop), what the chest held, and the chest. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        if (this.worldObj.isRemote) {
            return;
        }
        if (getBodyItem() != null) {
            entityDropItem(getBodyItem().copy(), 0.0F);
            setBodyItem(null);
        }
        for (int i = 0; i < this.inventory.getSizeInventory(); i++) {
            ItemStack stack = this.inventory.getStackInSlot(i);
            // AbstractHorse.dropEquipment: not what Curse of Vanishing carries
            if (stack != null && !com.futureold.item.ModEnchantments.vanishes(stack)) {
                entityDropItem(stack, 0.0F);
            }
        }
        if (hasChest()) {
            entityDropItem(new ItemStack(Blocks.chest), 0.0F);
            setChest(false);
        }
    }

    // ------------------------------------------------------------------ saving

    /** EntityReference/UUIDUtil: a UUID as four ints. */
    public static int[] uuidToInts(UUID id) {
        long m = id.getMostSignificantBits();
        long l = id.getLeastSignificantBits();
        return new int[] { (int) (m >> 32), (int) m, (int) (l >> 32), (int) l };
    }

    public static UUID uuidFromInts(int[] a) {
        if (a == null || a.length != 4) {
            return null;
        }
        return new UUID(
            (long) a[0] << 32 | a[1] & 0xFFFFFFFFL,
            (long) a[2] << 32 | a[3] & 0xFFFFFFFFL);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        // AbstractHorse
        tag.setBoolean("EatingHaystack", isEating());
        tag.setBoolean("Bred", isBred());
        tag.setInteger("Temper", getTemper());
        tag.setBoolean("Tame", isTamed());
        if (this.owner != null) {
            tag.setIntArray("Owner", uuidToInts(this.owner));
        }
        // the body slot (Mob's equipment: "body_armor_item")
        if (getBodyItem() != null) {
            tag.setTag("body_armor_item", getBodyItem().writeToNBT(new NBTTagCompound()));
        }
        // AbstractChestedHorse
        tag.setBoolean("ChestedHorse", hasChest());
        if (hasChest()) {
            NBTTagList items = new NBTTagList();
            for (int i = 0; i < this.inventory.getSizeInventory(); i++) {
                ItemStack stack = this.inventory.getStackInSlot(i);
                if (stack != null) {
                    NBTTagCompound t = stack.writeToNBT(new NBTTagCompound());
                    t.setByte("Slot", (byte) i);
                    items.appendTag(t);
                }
            }
            tag.setTag("Items", items);
        }
        // Llama
        tag.setInteger("Variant", getVariant());
        tag.setInteger("Strength", getStrength());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        setStrength(tag.getInteger("Strength"));
        super.readEntityFromNBT(tag);
        setEating(tag.getBoolean("EatingHaystack"));
        setBred(tag.getBoolean("Bred"));
        setTemper(tag.getInteger("Temper"));
        setTamed(tag.getBoolean("Tame"));
        this.owner = uuidFromInts(tag.getIntArray("Owner"));
        setBodyItem(
            tag.hasKey("body_armor_item") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("body_armor_item"))
                : null);
        setChest(tag.getBoolean("ChestedHorse"));
        createInventory();
        if (hasChest()) {
            NBTTagList items = tag.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                NBTTagCompound t = items.getCompoundTagAt(i);
                int slot = t.getByte("Slot") & 255;
                if (slot < this.inventory.getSizeInventory()) {
                    this.inventory.setInventorySlotContents(slot, ItemStack.loadItemStackFromNBT(t));
                }
            }
        }
        setVariant(tag.getInteger("Variant"));
    }

    // ------------------------------------------------------------------ goals

    /** LlamaHurtByTargetGoal: having spat once, it lets the target go. */
    private final class HurtByTargetGoal extends Goals.HurtByTarget {

        HurtByTargetGoal() {
            super(EntityLlama.this.ai);
        }

        @Override
        public boolean canContinueToUse() {
            if (EntityLlama.this.didSpit) {
                EntityLlama.this.didSpit = false;
                return false;
            }
            return super.canContinueToUse();
        }
    }

    /** LlamaAttackWolfGoal: untamed wolves, within a quarter of its follow range. */
    private final class AttackWolfGoal extends Goals.NearestAttackableTarget {

        AttackWolfGoal() {
            super(EntityLlama.this.ai, EntityWolf.class, 16, false, e -> !((EntityWolf) e).isTamed());
        }

        @Override
        protected double getFollowDistance() {
            return super.getFollowDistance() * 0.25D;
        }
    }

    /** Joins and follows a caravan behind a leashed llama. */
    private final class FollowCaravanGoal extends Goal {

        private double speedModifier;
        private int distCheckCounter;

        FollowCaravanGoal(double speedModifier) {
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            EntityLlama llama = EntityLlama.this;
            if (llama.getLeashed() || llama.inCaravan()) {
                return false;
            }
            List<?> llamas = llama.worldObj
                .getEntitiesWithinAABB(EntityLlama.class, llama.boundingBox.expand(9.0D, 4.0D, 9.0D));
            EntityLlama closest = null;
            double closestDistSquare = Double.MAX_VALUE;
            for (Object o : llamas) {
                EntityLlama candidate = (EntityLlama) o;
                if (candidate != llama && candidate.inCaravan() && !candidate.hasCaravanTail()) {
                    double distSquare = llama.getDistanceSqToEntity(candidate);
                    if (!(distSquare > closestDistSquare)) {
                        closestDistSquare = distSquare;
                        closest = candidate;
                    }
                }
            }
            if (closest == null) {
                for (Object o : llamas) {
                    EntityLlama candidate = (EntityLlama) o;
                    if (candidate != llama && candidate.getLeashed() && !candidate.hasCaravanTail()) {
                        double distSquare = llama.getDistanceSqToEntity(candidate);
                        if (!(distSquare > closestDistSquare)) {
                            closestDistSquare = distSquare;
                            closest = candidate;
                        }
                    }
                }
            }
            if (closest == null || closestDistSquare < 4.0D) {
                return false;
            }
            if (!closest.getLeashed() && !firstIsLeashed(closest, 1)) {
                return false;
            }
            llama.joinCaravan(closest);
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            EntityLlama llama = EntityLlama.this;
            if (llama.inCaravan() && llama.getCaravanHead()
                .isEntityAlive() && firstIsLeashed(llama, 0)) {
                double distSqr = llama.getDistanceSqToEntity(llama.getCaravanHead());
                if (distSqr > 676.0D) {
                    if (this.speedModifier <= 3.0D) {
                        this.speedModifier *= 1.2D;
                        this.distCheckCounter = reducedTickDelay(40);
                        return true;
                    }
                    if (this.distCheckCounter == 0) {
                        return false;
                    }
                }
                if (this.distCheckCounter > 0) {
                    this.distCheckCounter--;
                }
                return true;
            }
            return false;
        }

        @Override
        public void stop() {
            EntityLlama.this.leaveCaravan();
            this.speedModifier = 2.1D;
        }

        @Override
        public void tick() {
            EntityLlama llama = EntityLlama.this;
            if (llama.inCaravan() && !(llama.getLeashedToEntity() instanceof EntityLeashKnot)) {
                EntityLlama follows = llama.getCaravanHead();
                double distanceTo = llama.getDistanceToEntity(follows);
                Vec3 delta = Vec3
                    .createVectorHelper(
                        follows.posX - llama.posX,
                        follows.posY - llama.posY,
                        follows.posZ - llama.posZ)
                    .normalize();
                double scale = Math.max(distanceTo - 2.0D, 0.0D);
                llama.ai.navigation.moveTo(
                    llama.posX + delta.xCoord * scale,
                    llama.posY + delta.yCoord * scale,
                    llama.posZ + delta.zCoord * scale,
                    this.speedModifier);
            }
        }

        private boolean firstIsLeashed(EntityLlama current, int counter) {
            if (counter > 8) {
                return false;
            }
            if (current.inCaravan()) {
                return current.getCaravanHead()
                    .getLeashed() ? true : firstIsLeashed(current.getCaravanHead(), ++counter);
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ others' ways with llamas

    /** Wolf's WolfAvoidEntityGoal of llamas (priority 3): 1.7.10's wolves get it. */
    public static final class WolfFear {

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (!event.world.isRemote && event.entity instanceof EntityWolf) {
                EntityWolf wolf = (EntityWolf) event.entity;
                wolf.tasks.addTask(3, new WolfAvoidLlama(wolf));
            }
        }
    }

    /** Llamas scare untamed wolves. */
    static final class WolfAvoidLlama extends EntityAIBase {

        private final EntityWolf wolf;
        private EntityLlama toAvoid;
        private PathEntity path;

        WolfAvoidLlama(EntityWolf wolf) {
            this.wolf = wolf;
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            this.toAvoid = null;
            double best = -1.0D;
            for (Object o : this.wolf.worldObj
                .getEntitiesWithinAABB(EntityLlama.class, this.wolf.boundingBox.expand(24.0D, 3.0D, 24.0D))) {
                EntityLlama e = (EntityLlama) o;
                if (e.isEntityAlive() && this.wolf.getDistanceSqToEntity(e) <= 24.0D * 24.0D
                    && this.wolf.getEntitySenses()
                        .canSee(e)) {
                    double d = this.wolf.getDistanceSqToEntity(e);
                    if (best == -1.0D || d < best) {
                        best = d;
                        this.toAvoid = e;
                    }
                }
            }
            if (this.toAvoid == null) {
                return false;
            }
            Vec3 pos = RandomPositionGenerator.findRandomTargetBlockAwayFrom(
                this.wolf,
                16,
                7,
                Vec3.createVectorHelper(this.toAvoid.posX, this.toAvoid.posY, this.toAvoid.posZ));
            if (pos == null || this.toAvoid.getDistanceSq(pos.xCoord, pos.yCoord, pos.zCoord)
                < this.toAvoid.getDistanceSqToEntity(this.wolf)) {
                return false;
            }
            this.path = this.wolf.getNavigator()
                .getPathToXYZ(pos.xCoord, pos.yCoord, pos.zCoord);
            if (this.path == null) {
                return false;
            }
            return !this.wolf.isTamed() && this.toAvoid.getStrength() >= this.wolf.getRNG()
                .nextInt(5);
        }

        @Override
        public boolean continueExecuting() {
            return !this.wolf.getNavigator()
                .noPath();
        }

        @Override
        public void startExecuting() {
            this.wolf.getNavigator()
                .setPath(this.path, 1.5D);
        }

        @Override
        public void resetTask() {
            this.toAvoid = null;
        }

        @Override
        public void updateTask() {
            this.wolf.getNavigator()
                .setSpeed(1.5D);
        }
    }

    /** Dispenser puts carpets and chests on tamed llamas. */
    public static void registerDispensing() {
        Item carpet = Item.getItemFromBlock(Blocks.carpet);
        Item chest = Item.getItemFromBlock(Blocks.chest);
        IBehaviorDispenseItem oldCarpet = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(carpet);
        IBehaviorDispenseItem oldChest = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(chest);
        BlockDispenser.dispenseBehaviorRegistry.putObject(carpet, new Dispense(oldCarpet, false));
        BlockDispenser.dispenseBehaviorRegistry.putObject(chest, new Dispense(oldChest, true));
    }

    /** OptionalDispenseItemBehavior: on success the dispenser's sound and smoke, else the old behavior. */
    private static final class Dispense implements IBehaviorDispenseItem {

        private final IBehaviorDispenseItem fallback;
        private final boolean chest;

        Dispense(IBehaviorDispenseItem fallback, boolean chest) {
            this.fallback = fallback != null ? fallback : new BehaviorDefaultDispenseItem();
            this.chest = chest;
        }

        @Override
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
            for (Object o : source.getWorld()
                .getEntitiesWithinAABB(EntityLlama.class, box)) {
                EntityLlama llama = (EntityLlama) o;
                if (!llama.isEntityAlive() || !llama.isTamed()) {
                    continue;
                }
                boolean done = false;
                if (this.chest && !llama.hasChest()) {
                    llama.setChest(true);
                    llama.createInventory();
                    stack.splitStack(1);
                    done = true;
                } else if (!this.chest && llama.getBodyItem() == null) {
                    llama.setBodyItem(stack.splitStack(1));
                    llama.func_110163_bv();
                    done = true;
                }
                if (done) {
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
            }
            return this.fallback.dispense(source, stack);
        }
    }
}
