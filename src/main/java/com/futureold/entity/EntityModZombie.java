package com.futureold.entity;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MonsterGoals;
import com.futureold.item.ModItems;

/** 26.3 zombie base for the mod's zombies: goals, babies, reinforcements, drowning and freezing conversions. */
public abstract class EntityModZombie extends EntityModMonster {

    /** Attributes.SPAWN_REINFORCEMENTS_CHANCE (1.7.10's zombie's name, 0 to 1). */
    public static final IAttribute SPAWN_REINFORCEMENTS = new RangedAttribute(
        "zombie.spawnReinforcements",
        0.0D,
        0.0D,
        1.0D).setDescription("Spawn Reinforcements Chance");
    /** 1.7.10's zombie's baby speed boost (26.3's "baby": +50% of the base). */
    private static final UUID SPEED_MODIFIER_BABY = UUID.fromString("B9766B59-9566-4402-BC1F-2EE2A276D836");
    private static final UUID REINFORCEMENT_CALLER_CHARGE = UUID.fromString("6b6e3a0e-1b5f-4d63-a1c7-0b8e53d1b7a1");
    private static final UUID REINFORCEMENT_CALLEE_CHARGE = UUID.fromString("2f8d7a4c-3c1e-4c7e-9a7b-5d0b1e2a6c33");
    private static final UUID LEADER_ZOMBIE_BONUS = UUID.fromString("9d2c4b6e-71a5-4c2d-8f3e-1b0a5c7d9e21");
    private static final UUID ZOMBIE_RANDOM_SPAWN_BONUS = UUID.fromString("4e1f2a3b-5c6d-4e7f-8a9b-0c1d2e3f4a5b");
    /** Mob's RANDOM_SPAWN_BONUS_ID on the knockback resistance. */
    private static final UUID KNOCKBACK_SPAWN_BONUS = UUID.fromString("c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f");
    private static final int BABY = 17;
    private static final int CONVERTING = 18;

    /** Why it is finalized (EntitySpawnReason: the ones this asks about). */
    public enum SpawnReason {
        NATURAL, REINFORCEMENT, CONVERSION, JOCKEY
    }

    /** Zombie.ZombieGroupData. */
    public static class GroupData implements IEntityLivingData {

        public final boolean isBaby;
        public final boolean canSpawnJockey;

        public GroupData(boolean baby, boolean canSpawnJockey) {
            this.isBaby = baby;
            this.canSpawnJockey = canSpawnJockey;
        }
    }

    private final MonsterGoals.BreakDoor breakDoorGoal;
    private boolean canBreakDoors;
    protected SpawnReason spawnReason = SpawnReason.NATURAL;
    /** The drowning ConversionTracker: time with the eyes under water, and time left converting (-1: not). */
    private int inWaterTime;
    private int conversionTime = -1;
    /** The freezing ConversionTracker (26.4): time in powder snow, and time left converting (-1: not). */
    private int freezingTime;
    private int freezeConversionTime = -1;
    /** The bits of CONVERTING: drowning, freezing (DATA_DROWNED_CONVERSION_ID, DATA_FROSTBITE_CONVERSION_ID). */
    private static final int DROWNING_BIT = 1, FREEZING_BIT = 2;

    protected EntityModZombie(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        this.breakDoorGoal = new MonsterGoals.BreakDoor(this.ai);
        registerGoals();
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(BABY, (byte) 0);
        this.dataWatcher.addObject(CONVERTING, (byte) 0);
    }

    /** registerGoals (the turtle eggs stamped on), then addBehaviourGoals. */
    private void registerGoals() {
        this.ai.goalSelector.addGoal(4, new MonsterGoals.ZombieAttackTurtleEgg(this.ai, 1.0D, 3));
        this.ai.goalSelector.addGoal(8, new Goals.LookAtPlayer(this.ai, 8.0F));
        this.ai.goalSelector.addGoal(8, new Goals.RandomLookAround(this.ai));
        addBehaviourGoals();
    }

    /** addBehaviourGoals (from the constructor: a kind's own fields are not set yet). */
    protected void addBehaviourGoals() {
        this.ai.goalSelector.addGoal(2, new MonsterGoals.SpearUse(this.ai, 1.0D, 1.0D, 10.0F, 2.0F));
        this.ai.goalSelector.addGoal(3, new MonsterGoals.ZombieAttack(this.ai, 1.0D, false));
        this.ai.goalSelector.addGoal(6, new MonsterGoals.MoveThroughVillage(this.ai, 1.0D, true, 4, this::canBreakDoors));
        this.ai.goalSelector.addGoal(7, new Goals.WaterAvoidingRandomStroll(this.ai, 1.0D, 0.001F));
        this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai).setAlertOthers());
        this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityVillager.class, false));
        this.ai.targetSelector
            .addGoal(3, new Goals.NearestAttackableTarget(this.ai, net.minecraft.entity.monster.EntityIronGolem.class, true));
        this.ai.targetSelector
            .addGoal(5, new Goals.NearestAttackableTarget(this.ai, EntityTurtle.class, 10, true, EntityTurtle.BABY_ON_LAND));
    }

    /** createAttributes: Monster's, follow range 35, speed 0.23, attack 3 (armor 2: getTotalArmorValue). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(35.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.23D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
        getAttributeMap().registerAttribute(SPAWN_REINFORCEMENTS);
    }

    /** Attributes.ARMOR 2. */
    @Override
    public int getTotalArmorValue() {
        return Math.min(super.getTotalArmorValue() + 2, 20);
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    // ------------------------------------------------------------------ doors

    public boolean canBreakDoors() {
        return this.canBreakDoors;
    }

    /** setCanBreakDoors: the door-breaking goal and doors in its paths. */
    public void setCanBreakDoors(boolean canBreakDoors) {
        if (this.canBreakDoors != canBreakDoors) {
            this.canBreakDoors = canBreakDoors;
            this.ai.navigation.setCanOpenDoors(canBreakDoors);
            if (canBreakDoors) {
                this.ai.goalSelector.addGoal(1, this.breakDoorGoal);
            } else {
                this.ai.goalSelector.removeGoal(this.breakDoorGoal);
            }
        }
    }

    // ------------------------------------------------------------------ babies

    public boolean isBaby() {
        return this.dataWatcher.getWatchableObjectByte(BABY) != 0;
    }

    @Override
    public boolean isChild() {
        return isBaby();
    }

    /** setBaby: its size, and on the server half again its speed. */
    public void setBaby(boolean baby) {
        this.dataWatcher.updateObject(BABY, (byte) (baby ? 1 : 0));
        if (this.worldObj != null && !this.worldObj.isRemote) {
            IAttributeInstance speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            AttributeModifier old = speed.getModifier(SPEED_MODIFIER_BABY);
            if (old != null) {
                speed.removeModifier(old);
            }
            if (baby) {
                speed.applyModifier(new AttributeModifier(SPEED_MODIFIER_BABY, "Baby speed boost", 0.5D, 1));
            }
        }
        updateSize();
    }

    /** getDefaultDimensions: BABY_DIMENSIONS 0.49 by 0.98, else 0.6 by 1.95. */
    private void updateSize() {
        if (isBaby()) {
            setSize(0.49F, 0.98F);
        } else {
            setSize(0.6F, 1.95F);
        }
    }

    /** The eyes: 1.74, a baby's its kind's (BABY_DIMENSIONS.withEyeHeight). */
    @Override
    public float getEyeHeight() {
        return isBaby() ? babyEyeHeight() : 1.74F;
    }

    /** Zombie.BABY_DIMENSIONS' eye height (0.775). */
    protected float babyEyeHeight() {
        return 0.775F;
    }

    /** getBaseExperienceReward: a baby's is 2.5 times. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        int base = this.experienceValue;
        if (isBaby()) {
            this.experienceValue = (int) (this.experienceValue * 2.5F);
        }
        int xp = super.getExperiencePoints(player);
        this.experienceValue = base;
        return xp;
    }

    // ------------------------------------------------------------------ the tick

    @Override
    public void onUpdate() {
        if (this.worldObj.isRemote) {
            boolean small = this.width < 0.55F;
            if (small != isBaby()) {
                updateSize();
            }
        }
        super.onUpdate();
        if (!this.worldObj.isRemote && convertsInWater()) {
            tickDrowning();
        }
        if (!this.worldObj.isRemote && convertsWhenFreezing() && !this.isDead) {
            tickFreezing();
        }
    }

    protected boolean convertsInWater() {
        return true;
    }

    public boolean isUnderWaterConverting() {
        return (this.dataWatcher.getWatchableObjectByte(CONVERTING) & DROWNING_BIT) != 0;
    }

    /** 26.4's isFreezingConverting. */
    public boolean isFreezingConverting() {
        return (this.dataWatcher.getWatchableObjectByte(CONVERTING) & FREEZING_BIT) != 0;
    }

    private void setConverting(boolean converting) {
        setConvertingBit(DROWNING_BIT, converting);
    }

    private void setConvertingBit(int bit, boolean converting) {
        int b = this.dataWatcher.getWatchableObjectByte(CONVERTING);
        this.dataWatcher.updateObject(CONVERTING, (byte) (converting ? b | bit : b & ~bit));
    }

    /** ConversionTracker.tick: 600 ticks with the eyes in water, then 300 converting. */
    private void tickDrowning() {
        if (!isEntityAlive()) {
            return;
        }
        if (isInsideOfMaterial(Material.water)) {
            if (isUnderWaterConverting()) {
                this.conversionTime--;
                if (this.conversionTime < 0) {
                    doDrownedConversion();
                }
            } else {
                this.inWaterTime++;
                if (this.inWaterTime >= 600) {
                    this.conversionTime = 300;
                    setConverting(true);
                }
            }
        } else {
            this.inWaterTime = -1;
            setConverting(false);
        }
    }

    /** The mob it drowns into (convertsToWhenDrowning). */
    protected abstract EntityLiving createDrowned();

    /** Its level event on converting (getConversionSound): the sound, played here. */
    protected abstract void playConversionSound();

    /** Converts the zombie, keeping its equipment, with converted-zombie attributes and sound. */
    private void doDrownedConversion() {
        EntityLiving to = createDrowned();
        Conversion.single(this, to, true);
        handleAttributes(to, Monsters.specialMultiplier(this.worldObj, to.posX, to.posZ), SpawnReason.CONVERSION);
        playConversionSound();
    }

    /** 26.4's convertsWhenFreezing (not the frostbite, nor the zombie villager). */
    protected boolean convertsWhenFreezing() {
        return true;
    }

    /** Its freezing tracker's affliction: in powder snow (the tick before), no leather armor on. */
    private boolean isFreezing() {
        return com.futureold.block.BlockPowderSnow.wasIn(this)
            && !com.futureold.block.BlockPowderSnow.wearsFreezeImmune(this);
    }

    /** The freezing ConversionTracker.tick: 140 ticks in powder snow, then 300 converting. */
    private void tickFreezing() {
        if (!isEntityAlive()) {
            return;
        }
        if (isFreezing()) {
            if (isFreezingConverting()) {
                this.freezeConversionTime--;
                if (this.freezeConversionTime < 0) {
                    doFreezingConversion();
                }
            } else {
                this.freezingTime++;
                if (this.freezingTime >= 140) {
                    this.freezeConversionTime = 300;
                    setConvertingBit(FREEZING_BIT, true);
                }
            }
        } else {
            this.freezingTime = -1;
            setConvertingBit(FREEZING_BIT, false);
        }
    }

    /** The mob it freezes into (convertsToWhenFreezing): a frostbite. */
    protected EntityLiving createFrozen() {
        return new EntityFrostbite(this.worldObj);
    }

    /** Its level event on freezing (getFreezingConversionSound, 1056): the zombie's into a frostbite, played here. */
    protected void playFreezingConversionSound() {
        playSoundAt(this, "entity.zombie.converted_to_frostbite", this.rand.nextFloat() * 0.1F + 0.9F);
    }

    /** A conversion's level event sound at the mob: volume 2, the pitch given (hostile). */
    static void playSoundAt(Entity e, String sound, float pitch) {
        e.worldObj.playSoundEffect(e.posX, e.posY, e.posZ, com.futureold.FutureOld.MOD_ID + ":" + sound, 2.0F, pitch);
    }

    /** As the drowning: ConversionParams.single, then handleAttributes of a conversion and its sound. */
    private void doFreezingConversion() {
        EntityLiving to = createFrozen();
        Conversion.single(this, to, true);
        handleAttributes(to, Monsters.specialMultiplier(this.worldObj, to.posX, to.posZ), SpawnReason.CONVERSION);
        playFreezingConversionSound();
    }

    // ------------------------------------------------------------------ fighting

    /** On hard, a hurt zombie may call reinforcements of its kind nearby. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!super.attackEntityFrom(source, amount)) {
            return false;
        }
        if (this.worldObj.isRemote) {
            return true;
        }
        EntityLivingBase target = this.ai.getTarget();
        if (target == null && source.getEntity() instanceof EntityLivingBase) {
            target = (EntityLivingBase) source.getEntity();
        }
        if (target != null && this.worldObj.difficultySetting == EnumDifficulty.HARD
            && this.rand.nextFloat() < getEntityAttribute(SPAWN_REINFORCEMENTS).getAttributeValue()
            && this.worldObj.getGameRules()
                .getGameRuleBooleanValue("doMobSpawning")) {
            callReinforcement(target);
        }
        return true;
    }

    private void callReinforcement(EntityLivingBase target) {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        EntityModZombie reinforcement = createSameKind();
        if (reinforcement == null) {
            return;
        }
        // its spawn rules know it is a reinforcement (the drowned's need water then)
        reinforcement.spawnReason = SpawnReason.REINFORCEMENT;
        for (int i = 0; i < 50; i++) {
            int xt = x + nextInt(this.rand, 7, 40) * nextInt(this.rand, -1, 1);
            int yt = y + nextInt(this.rand, 7, 40) * nextInt(this.rand, -1, 1);
            int zt = z + nextInt(this.rand, 7, 40) * nextInt(this.rand, -1, 1);
            reinforcement.setPosition(xt + 0.5D, yt, zt + 0.5D);
            if (reinforcement.getCanSpawnHere() && (!reinforcement.needsSkyToSpawn() || Monsters.seesSky(reinforcement))
                && this.worldObj.getClosestPlayer(xt, yt, zt, 7.0D) == null) {
                reinforcement.ai.setTarget(target);
                reinforcement.spawnReason = SpawnReason.REINFORCEMENT;
                reinforcement.onSpawnWithEgg(null);
                reinforcement.spawnReason = SpawnReason.NATURAL;
                this.worldObj.spawnEntityInWorld(reinforcement);
                IAttributeInstance chance = getEntityAttribute(SPAWN_REINFORCEMENTS);
                AttributeModifier had = chance.getModifier(REINFORCEMENT_CALLER_CHARGE);
                double existing = had != null ? had.getAmount() : 0.0D;
                if (had != null) {
                    chance.removeModifier(had);
                }
                chance.applyModifier(
                    new AttributeModifier(REINFORCEMENT_CALLER_CHARGE, "Zombie reinforcement caller charge", existing - 0.05D, 0));
                reinforcement.getEntityAttribute(SPAWN_REINFORCEMENTS)
                    .applyModifier(
                        new AttributeModifier(REINFORCEMENT_CALLEE_CHARGE, "Zombie reinforcement callee charge", -0.05D, 0));
                return;
            }
        }
    }

    /** Mth.nextInt. */
    private static int nextInt(Random r, int min, int max) {
        return min >= max ? min : r.nextInt(max - min + 1) + min;
    }

    /** A new one of its kind (getType().create). */
    protected abstract EntityModZombie createSameKind();

    /** Melee hit; barehanded while burning it may set the target on fire. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        boolean result = super.attackEntityAsMob(target);
        if (result) {
            float difficulty = Monsters.effectiveDifficulty(this.worldObj, this.posX, this.posZ);
            if (getHeldItem() == null && isBurning() && this.rand.nextFloat() < difficulty * 0.3F) {
                target.setFire(2 * (int) difficulty);
            }
        }
        return result;
    }

    /** On normal (half the time) and hard, a villager it kills becomes a zombie villager. */
    @Override
    public void onKillEntity(EntityLivingBase entity) {
        super.onKillEntity(entity);
        if (entity instanceof EntityVillager) {
            EntityZombieVillager.convertVillager(this, (EntityVillager) entity);
        }
    }

    // ------------------------------------------------------------------ spawning

    /** Zombie.getSpawnAsBabyOdds: 5%. */
    public static boolean getSpawnAsBabyOdds(Random random) {
        return random.nextFloat() < 0.05F;
    }

    /** Spawn setup: loot pickup, baby chance, door breaking, equipment, Halloween head, attribute bonuses. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        Monsters.followRangeBonus(this);
        Random random = this.rand;
        float difficultyModifier = Monsters.specialMultiplier(this.worldObj, this.posX, this.posZ);
        if (this.spawnReason != SpawnReason.CONVERSION) {
            setCanPickUpLoot(random.nextFloat() < 0.55F * difficultyModifier);
        }
        if (groupData == null) {
            groupData = new GroupData(getSpawnAsBabyOdds(random), true);
        }
        if (groupData instanceof GroupData) {
            GroupData zombieData = (GroupData) groupData;
            if (zombieData.isBaby) {
                setBaby(true);
                if (zombieData.canSpawnJockey) {
                    spawnJockey(random);
                }
            }
            setCanBreakDoors(random.nextFloat() < difficultyModifier * 0.1F);
            if (this.spawnReason != SpawnReason.CONVERSION) {
                populateDefaultEquipmentSlots();
                Monsters.enchantEquipment(this);
            }
        }
        Monsters.halloween(this);
        handleAttributes(this, difficultyModifier, this.spawnReason);
        return groupData;
    }

    @SuppressWarnings("unchecked")
    private void spawnJockey(Random random) {
        if (random.nextFloat() < 0.05D) {
            List<EntityChicken> chickens = this.worldObj
                .getEntitiesWithinAABB(EntityChicken.class, this.boundingBox.expand(5.0D, 3.0D, 5.0D));
            for (EntityChicken chicken : chickens) {
                if (chicken.riddenByEntity == null) {
                    chicken.func_152117_i(true);
                    mountEntity(chicken);
                    return;
                }
            }
        } else if (random.nextFloat() < 0.05D) {
            EntityChicken chicken = new EntityChicken(this.worldObj);
            chicken.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
            chicken.onSpawnWithEgg(null);
            chicken.func_152117_i(true);
            this.worldObj.spawnEntityInWorld(chicken);
            mountEntity(chicken);
        }
    }

    /** populateDefaultEquipmentSlots: Mob's armor, then by 1% (5% on hard) an iron sword, spear (1 in 6 each) or shovel. */
    @Override
    protected void populateDefaultEquipmentSlots() {
        super.populateDefaultEquipmentSlots();
        if (this.rand.nextFloat() < (this.worldObj.difficultySetting == EnumDifficulty.HARD ? 0.05F : 0.01F)) {
            int r = this.rand.nextInt(6);
            ItemStack weapon;
            if (r == 0) {
                weapon = new ItemStack(Items.iron_sword);
            } else if (r == 1) {
                weapon = ModItems.stack("iron_spear", 1);
            } else {
                weapon = new ItemStack(Items.iron_shovel);
            }
            if (weapon != null) {
                setCurrentItemOrArmor(0, weapon);
            }
        }
    }

    /** Random attribute bonuses for any zombie, and a 5%-based chance to be a leader. */
    public static void handleAttributes(EntityLiving mob, float difficultyModifier, SpawnReason reason) {
        Random random = mob.getRNG();
        IAttributeInstance reinforcements = mob.getAttributeMap()
            .getAttributeInstanceByName(SPAWN_REINFORCEMENTS.getAttributeUnlocalizedName());
        if (reinforcements != null) {
            reinforcements.setBaseValue(random.nextDouble() * 0.1F);
        }
        replace(
            mob.getEntityAttribute(SharedMonsterAttributes.knockbackResistance),
            new AttributeModifier(KNOCKBACK_SPAWN_BONUS, "Random spawn bonus", random.nextDouble() * 0.05F, 0));
        double followRangeModifier = random.nextDouble() * 1.5D * difficultyModifier;
        if (followRangeModifier > 1.0D) {
            replace(
                mob.getEntityAttribute(SharedMonsterAttributes.followRange),
                new AttributeModifier(ZOMBIE_RANDOM_SPAWN_BONUS, "Random zombie-spawn bonus", followRangeModifier, 2));
        }
        if (random.nextFloat() < difficultyModifier * 0.05F) {
            if (reinforcements != null) {
                replace(
                    reinforcements,
                    new AttributeModifier(LEADER_ZOMBIE_BONUS, "Leader zombie bonus", random.nextDouble() * 0.25D + 0.5D, 0));
            }
            replace(
                mob.getEntityAttribute(SharedMonsterAttributes.maxHealth),
                new AttributeModifier(LEADER_ZOMBIE_BONUS, "Leader zombie bonus", random.nextDouble() * 3.0D + 1.0D, 2));
            if (reason != SpawnReason.CONVERSION) {
                mob.setHealth(mob.getMaxHealth());
            }
            if (mob instanceof EntityModZombie) {
                ((EntityModZombie) mob).setCanBreakDoors(true);
            } else if (mob instanceof EntityZombie) {
                ((EntityZombie) mob).func_146070_a(true);
            }
        }
    }

    /** addOrReplacePermanentModifier. */
    private static void replace(IAttributeInstance attribute, AttributeModifier modifier) {
        if (attribute == null) {
            return;
        }
        AttributeModifier old = attribute.getModifier(modifier.getID());
        if (old != null) {
            attribute.removeModifier(old);
        }
        attribute.applyModifier(modifier);
    }

    // ------------------------------------------------------------------ items

    /** canHoldItem: no eggs for a baby riding something. */
    @Override
    public boolean canHoldItem(ItemStack stack) {
        boolean egg = stack.getItem() == Items.egg;
        return !(egg && isBaby() && this.ridingEntity != null);
    }

    /** wantsToPickUp: not glow ink sacs. */
    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return !ModItems.is(stack, "glow_ink_sac") && super.wantsToPickUp(stack);
    }

    // ------------------------------------------------------------------ sounds

    /** playStepSound: its step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {
        playSound(getStepSound(), 0.15F, 1.0F);
    }

    protected abstract String getStepSound();

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsBaby", isBaby());
        tag.setBoolean("CanBreakDoors", canBreakDoors());
        if (convertsInWater()) {
            tag.setInteger("DrownedConversionTime", isUnderWaterConverting() ? this.conversionTime : -1);
            tag.setInteger("InWaterTime", isInsideOfMaterial(Material.water) ? this.inWaterTime : -1);
        }
        if (convertsWhenFreezing()) {
            tag.setInteger("FrostbiteConversionTime", isFreezingConverting() ? this.freezeConversionTime : -1);
            tag.setInteger("FreezingTime", isFreezing() ? this.freezingTime : -1);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setBaby(tag.getBoolean("IsBaby"));
        setCanBreakDoors(tag.getBoolean("CanBreakDoors"));
        if (convertsInWater()) {
            this.inWaterTime = tag.hasKey("InWaterTime") ? tag.getInteger("InWaterTime") : 0;
            int time = tag.hasKey("DrownedConversionTime") ? tag.getInteger("DrownedConversionTime") : -1;
            if (time != -1) {
                this.conversionTime = time;
                setConverting(true);
            } else {
                setConverting(false);
            }
        }
        if (convertsWhenFreezing()) {
            this.freezingTime = tag.hasKey("FreezingTime") ? tag.getInteger("FreezingTime") : 0;
            int time = tag.hasKey("FrostbiteConversionTime") ? tag.getInteger("FrostbiteConversionTime") : -1;
            if (time != -1) {
                this.freezeConversionTime = time;
                setConvertingBit(FREEZING_BIT, true);
            } else {
                setConvertingBit(FREEZING_BIT, false);
            }
        }
    }
}
