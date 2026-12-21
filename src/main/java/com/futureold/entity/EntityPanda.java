package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.item.ModItems;
import com.google.gson.Gson;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Panda: genes and personalities, eats bamboo and cake, sneezes, rolls and lies on its back. */
public class EntityPanda extends EntityModAnimal {

    private static final int UNHAPPY_COUNTER = 16;
    private static final int SNEEZE_COUNTER = 17;
    private static final int EAT_COUNTER = 18;
    private static final int MAIN_GENE_ID = 19;
    private static final int HIDDEN_GENE_ID = 20;
    private static final int DATA_ID_FLAGS = 21;
    private static final int FLAG_SNEEZE = 2;
    private static final int FLAG_ROLL = 4;
    private static final int FLAG_SIT = 8;
    private static final int FLAG_ON_BACK = 16;
    public static final int TOTAL_ROLL_STEPS = 32;
    private static final int TOTAL_UNHAPPY_TIME = 32;

    /** Panda.Gene, by its id. */
    public enum Gene {

        NORMAL("normal", false),
        LAZY("lazy", false),
        WORRIED("worried", false),
        PLAYFUL("playful", false),
        BROWN("brown", true),
        WEAK("weak", true),
        AGGRESSIVE("aggressive", false);

        public final String serializedName;
        private final boolean isRecessive;

        Gene(String name, boolean isRecessive) {
            this.serializedName = name;
            this.isRecessive = isRecessive;
        }

        /** ByIdMap.continuous with ZERO. */
        public static Gene byId(int id) {
            Gene[] all = values();
            return id >= 0 && id < all.length ? all[id] : NORMAL;
        }

        static Gene byName(String name) {
            for (Gene g : values()) {
                if (g.serializedName.equals(name)) {
                    return g;
                }
            }
            return null;
        }

        static Gene getVariantFromGenes(Gene mainGene, Gene hiddenGene) {
            if (mainGene.isRecessive) {
                return mainGene == hiddenGene ? mainGene : NORMAL;
            }
            return mainGene;
        }

        static Gene getRandom(java.util.Random random) {
            int nextInt = random.nextInt(16);
            if (nextInt == 0) {
                return LAZY;
            } else if (nextInt == 1) {
                return WORRIED;
            } else if (nextInt == 2) {
                return PLAYFUL;
            } else if (nextInt == 4) {
                return AGGRESSIVE;
            } else if (nextInt < 9) {
                return WEAK;
            } else {
                return nextInt < 11 ? BROWN : NORMAL;
            }
        }
    }

    boolean gotBamboo;
    boolean didBite;
    public int rollCounter;
    private double rollDeltaX;
    private double rollDeltaZ;
    private float sitAmount;
    private float sitAmountO;
    private float onBackAmount;
    private float onBackAmountO;
    private float rollAmount;
    private float rollAmountO;
    private final PandaLookAtPlayerGoal lookAtPlayerGoal;

    public EntityPanda(World world) {
        super(world);
        setSize(1.3F, 1.25F);
        this.ai.moveControl = new PandaMoveControl();
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // the constructor's: built grown, every panda picks up
        setCanPickUpLoot(true);
        // registerGoals
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(2, new PandaPanicGoal(2.0D));
        this.ai.goalSelector.addGoal(2, new PandaBreedGoal(1.0D));
        this.ai.goalSelector.addGoal(3, new PandaAttackGoal(1.2F, true));
        this.ai.goalSelector.addGoal(4, new Goals.Tempt(this.ai, 1.0D, EntityPanda::isPandaFood, false));
        this.ai.goalSelector.addGoal(6, new PandaAvoidGoal(EntityPlayer.class, 8.0F, e -> true));
        // Monster: 1.7.10's EntityMob (the mod's monsters among them) and the warden
        this.ai.goalSelector.addGoal(
            6,
            new PandaAvoidGoal(EntityLivingBase.class, 4.0F, e -> e instanceof EntityMob || e instanceof EntityWarden));
        this.ai.goalSelector.addGoal(7, new PandaSitGoal());
        this.ai.goalSelector.addGoal(8, new PandaLieOnBackGoal());
        this.ai.goalSelector.addGoal(8, new PandaSneezeGoal());
        this.lookAtPlayerGoal = new PandaLookAtPlayerGoal(6.0F);
        this.ai.goalSelector.addGoal(9, this.lookAtPlayerGoal);
        this.ai.goalSelector.addGoal(10, new Goals.RandomLookAround(this.ai));
        this.ai.goalSelector.addGoal(12, new PandaRollGoal());
        this.ai.goalSelector.addGoal(13, new Goals.FollowParent(this.ai, 1.25D));
        this.ai.goalSelector.addGoal(14, new Goals.WaterAvoidingRandomStroll(this.ai, 1.0D, 0.001F));
        this.ai.targetSelector.addGoal(1, new PandaHurtByTargetGoal().setAlertOthers());
    }

    public static void register(Object mod) {
        // clientTrackingRange 10
        EntityRegistry.registerModEntity(EntityPanda.class, "panda", 71, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(UNHAPPY_COUNTER, 0);
        this.dataWatcher.addObject(SNEEZE_COUNTER, 0);
        this.dataWatcher.addObject(EAT_COUNTER, 0);
        this.dataWatcher.addObject(MAIN_GENE_ID, (byte) 0);
        this.dataWatcher.addObject(HIDDEN_GENE_ID, (byte) 0);
        this.dataWatcher.addObject(DATA_ID_FLAGS, (byte) 0);
    }

    /** createAttributes: Animal's (health 20), speed 0.15, attack damage 6. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.15F);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
    }

    /** Eyes: a baby's 0.28125 (BABY_DIMENSIONS), an adult's 0.85 of its height. */
    @Override
    public float getEyeHeight() {
        return isChild() ? 0.28125F : 1.25F * 0.85F;
    }

    // ------------------------------------------------------------------ data

    public static final class Data {

        /** panda_food, panda_eats_from_ground (references); the bamboo stalk it breeds by. */
        public List<String> food = Collections.emptyList();
        public List<String> eats_from_ground = Collections.emptyList();
        public String bamboo = "";
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityPanda.class.getResourceAsStream("/assets/futureold/pandas.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("pandas.json", e);
                data = new Data();
            }
        }
        return data;
    }

    static boolean isPandaFood(ItemStack stack) {
        return stack != null && Refs.matchesAny(data().food, stack);
    }

    private static boolean eatsFromGround(ItemStack stack) {
        return stack != null && Refs.matchesAny(data().eats_from_ground, stack);
    }

    // ------------------------------------------------------------------ state

    public int getUnhappyCounter() {
        return this.dataWatcher.getWatchableObjectInt(UNHAPPY_COUNTER);
    }

    public void setUnhappyCounter(int value) {
        this.dataWatcher.updateObject(UNHAPPY_COUNTER, value);
    }

    public boolean isSneezing() {
        return getPandaFlag(FLAG_SNEEZE);
    }

    public boolean isSitting() {
        return getPandaFlag(FLAG_SIT);
    }

    public void sit(boolean value) {
        setPandaFlag(FLAG_SIT, value);
    }

    public boolean isOnBack() {
        return getPandaFlag(FLAG_ON_BACK);
    }

    public void setOnBack(boolean value) {
        setPandaFlag(FLAG_ON_BACK, value);
    }

    public boolean isEating() {
        return getEatCounter() > 0;
    }

    public void eat(boolean value) {
        setEatCounter(value ? 1 : 0);
    }

    private int getEatCounter() {
        return this.dataWatcher.getWatchableObjectInt(EAT_COUNTER);
    }

    private void setEatCounter(int value) {
        this.dataWatcher.updateObject(EAT_COUNTER, value);
    }

    public void sneeze(boolean value) {
        setPandaFlag(FLAG_SNEEZE, value);
        if (!value) {
            setSneezeCounter(0);
        }
    }

    public int getSneezeCounter() {
        return this.dataWatcher.getWatchableObjectInt(SNEEZE_COUNTER);
    }

    public void setSneezeCounter(int value) {
        this.dataWatcher.updateObject(SNEEZE_COUNTER, value);
    }

    public Gene getMainGene() {
        return Gene.byId(this.dataWatcher.getWatchableObjectByte(MAIN_GENE_ID));
    }

    public void setMainGene(Gene gene) {
        this.dataWatcher.updateObject(MAIN_GENE_ID, (byte) gene.ordinal());
    }

    public Gene getHiddenGene() {
        return Gene.byId(this.dataWatcher.getWatchableObjectByte(HIDDEN_GENE_ID));
    }

    public void setHiddenGene(Gene gene) {
        this.dataWatcher.updateObject(HIDDEN_GENE_ID, (byte) gene.ordinal());
    }

    public boolean isRolling() {
        return getPandaFlag(FLAG_ROLL);
    }

    public void roll(boolean value) {
        setPandaFlag(FLAG_ROLL, value);
    }

    private boolean getPandaFlag(int flag) {
        return (this.dataWatcher.getWatchableObjectByte(DATA_ID_FLAGS) & flag) != 0;
    }

    private void setPandaFlag(int flag, boolean value) {
        byte current = this.dataWatcher.getWatchableObjectByte(DATA_ID_FLAGS);
        this.dataWatcher.updateObject(DATA_ID_FLAGS, (byte) (value ? current | flag : current & ~flag));
    }

    public Gene getVariant() {
        return Gene.getVariantFromGenes(getMainGene(), getHiddenGene());
    }

    public boolean isLazy() {
        return getVariant() == Gene.LAZY;
    }

    public boolean isWorried() {
        return getVariant() == Gene.WORRIED;
    }

    public boolean isPlayful() {
        return getVariant() == Gene.PLAYFUL;
    }

    public boolean isBrown() {
        return getVariant() == Gene.BROWN;
    }

    public boolean isWeak() {
        return getVariant() == Gene.WEAK;
    }

    public boolean isAggressive() {
        return getVariant() == Gene.AGGRESSIVE;
    }

    /** isScared: worried, in a thunderstorm. */
    public boolean isScared() {
        return isWorried() && this.worldObj.isThundering();
    }

    /** canPerformAction: not on its back, scared, eating, rolling or sitting. */
    public boolean canPerformAction() {
        return !isOnBack() && !isScared() && !isEating() && !isRolling() && !isSitting();
    }

    public float getSitAmount(float a) {
        return this.sitAmountO + (this.sitAmount - this.sitAmountO) * a;
    }

    public float getLieOnBackAmount(float a) {
        return this.onBackAmountO + (this.onBackAmount - this.onBackAmountO) * a;
    }

    public float getRollAmount(float a) {
        return this.rollAmountO + (this.rollAmount - this.rollAmountO) * a;
    }

    /** canBeLeashed: never. */
    @Override
    public boolean allowLeashing() {
        return false;
    }

    // ------------------------------------------------------------------ genes and spawning

    /** finalizeSpawn: random genes, their attributes; AgeableMobGroupData(0.2): after the first, 1 in 5 a baby. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        setMainGene(Gene.getRandom(this.rand));
        setHiddenGene(Gene.getRandom(this.rand));
        setAttributes();
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof EntityHoglin.AgeableGroup)) {
            groupData = new EntityHoglin.AgeableGroup();
        }
        EntityHoglin.AgeableGroup group = (EntityHoglin.AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= 0.2F) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** setGeneFromParents: one of each parent's genes as main and hidden, either way; each 1 in 32 mutates. */
    void setGeneFromParents(EntityPanda parent1, EntityPanda parent2) {
        if (parent2 == null) {
            if (this.rand.nextBoolean()) {
                setMainGene(parent1.getOneOfGenesRandomly());
                setHiddenGene(Gene.getRandom(this.rand));
            } else {
                setMainGene(Gene.getRandom(this.rand));
                setHiddenGene(parent1.getOneOfGenesRandomly());
            }
        } else if (this.rand.nextBoolean()) {
            setMainGene(parent1.getOneOfGenesRandomly());
            setHiddenGene(parent2.getOneOfGenesRandomly());
        } else {
            setMainGene(parent2.getOneOfGenesRandomly());
            setHiddenGene(parent1.getOneOfGenesRandomly());
        }
        if (this.rand.nextInt(32) == 0) {
            setMainGene(Gene.getRandom(this.rand));
        }
        if (this.rand.nextInt(32) == 0) {
            setHiddenGene(Gene.getRandom(this.rand));
        }
    }

    private Gene getOneOfGenesRandomly() {
        return this.rand.nextBoolean() ? getMainGene() : getHiddenGene();
    }

    /** setAttributes: a weak one's 10 health (its health no more), a lazy one's speed 0.07. */
    public void setAttributes() {
        if (isWeak()) {
            getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
            if (getHealth() > getMaxHealth()) {
                setHealth(getMaxHealth());
            }
        }
        if (isLazy()) {
            getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.07F);
        }
    }

    /** getBreedOffspring: a panda of its parents' genes (a spawn egg used on one: of its genes and random ones). */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityPanda baby = new EntityPanda(this.worldObj);
        baby.setGeneFromParents(this, partner instanceof EntityPanda ? (EntityPanda) partner : null);
        baby.setAttributes();
        return baby;
    }

    /** isFood: panda_food. */
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isPandaFood(stack);
    }

    // ------------------------------------------------------------------ ticking

    /** Per-tick panda behaviors: thunder scare, unhappy bleat, sneeze, roll, sit and eat. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (isWorried()) {
            if (this.worldObj.isThundering() && !isInWater()) {
                sit(true);
                eat(false);
            } else if (!isEating()) {
                sit(false);
            }
        }
        EntityLivingBase target = this.ai.getTarget();
        if (target == null) {
            this.gotBamboo = false;
            this.didBite = false;
        }
        if (getUnhappyCounter() > 0) {
            if (target != null) {
                faceEntity(target, 90.0F, 90.0F);
            }
            if (!this.worldObj.isRemote && (getUnhappyCounter() == 29 || getUnhappyCounter() == 14)) {
                playSound(FutureOld.MOD_ID + ":entity.panda.cant_breed", 1.0F, 1.0F);
            }
            setUnhappyCounter(getUnhappyCounter() - 1);
        }
        if (isSneezing()) {
            setSneezeCounter(getSneezeCounter() + 1);
            if (getSneezeCounter() > 20) {
                sneeze(false);
                afterSneeze();
            } else if (getSneezeCounter() == 1 && !this.worldObj.isRemote) {
                playSound(FutureOld.MOD_ID + ":entity.panda.pre_sneeze", 1.0F, 1.0F);
            }
        }
        if (isRolling()) {
            handleRoll();
        } else {
            this.rollCounter = 0;
        }
        if (isSitting()) {
            this.rotationPitch = 0.0F;
        }
        updateSitAmount();
        handleEating();
        updateOnBackAnimation();
        updateRollAmount();
    }

    /** handleEating: it starts eating what it holds sitting; eating long enough, what it picked up is gone. */
    private void handleEating() {
        ItemStack held = getHeldItem();
        if (!isEating() && isSitting() && !isScared() && held != null && this.rand.nextInt(80) == 1) {
            eat(true);
        } else if (held == null || !isSitting()) {
            eat(false);
        }
        if (isEating()) {
            addEatingParticles();
            if (!this.worldObj.isRemote && getEatCounter() > 80 && this.rand.nextInt(20) == 1) {
                if (getEatCounter() > 100 && eatsFromGround(getHeldItem())) {
                    setCurrentItemOrArmor(0, null);
                    sit(false);
                }
                eat(false);
                return;
            }
            setEatCounter(getEatCounter() + 1);
        }
    }

    /** Eating sound and crumbs every 5 ticks. */
    private void addEatingParticles() {
        if (getEatCounter() % 5 != 0) {
            return;
        }
        if (!this.worldObj.isRemote) {
            playSound(
                FutureOld.MOD_ID + ":entity.panda.eat",
                0.5F + 0.5F * this.rand.nextInt(2),
                (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
            return;
        }
        ItemStack heldItem = getHeldItem();
        if (heldItem == null) {
            return;
        }
        String particle = "iconcrack_" + Item.getIdFromItem(heldItem.getItem()) + "_" + heldItem.getItemDamage();
        for (int i = 0; i < 6; i++) {
            Vec3 velocity = Vec3.createVectorHelper(
                (this.rand.nextFloat() - 0.5D) * 0.1D,
                this.rand.nextFloat() * 0.1D + 0.1D,
                (this.rand.nextFloat() - 0.5D) * 0.1D);
            velocity.rotateAroundX(-this.rotationPitch * (float) (Math.PI / 180.0D));
            velocity.rotateAroundY(-this.rotationYaw * (float) (Math.PI / 180.0D));
            Vec3 position = Vec3.createVectorHelper(
                (this.rand.nextFloat() - 0.5D) * 0.8D,
                -this.rand.nextFloat() * 0.6D - 0.3D,
                1.0D + (this.rand.nextFloat() - 0.5D) * 0.4D);
            position.rotateAroundY(-this.renderYawOffset * (float) (Math.PI / 180.0D));
            this.worldObj.spawnParticle(
                particle,
                position.xCoord + this.posX,
                position.yCoord + this.boundingBox.minY + getEyeHeight() + 1.0D,
                position.zCoord + this.posZ,
                velocity.xCoord,
                velocity.yCoord + 0.05D,
                velocity.zCoord);
        }
    }

    private void updateSitAmount() {
        this.sitAmountO = this.sitAmount;
        this.sitAmount = isSitting() ? Math.min(1.0F, this.sitAmount + 0.15F) : Math.max(0.0F, this.sitAmount - 0.19F);
    }

    private void updateOnBackAnimation() {
        this.onBackAmountO = this.onBackAmount;
        this.onBackAmount = isOnBack() ? Math.min(1.0F, this.onBackAmount + 0.15F)
            : Math.max(0.0F, this.onBackAmount - 0.19F);
    }

    private void updateRollAmount() {
        this.rollAmountO = this.rollAmount;
        this.rollAmount = isRolling() ? Math.min(1.0F, this.rollAmount + 0.15F)
            : Math.max(0.0F, this.rollAmount - 0.19F);
    }

    /** Rolls forward and hops for 32 steps. */
    private void handleRoll() {
        this.rollCounter++;
        if (this.rollCounter > TOTAL_ROLL_STEPS) {
            roll(false);
            return;
        }
        if (this.worldObj.isRemote) {
            return;
        }
        if (this.rollCounter == 1) {
            float angle = this.rotationYaw * (float) (Math.PI / 180.0D);
            float multiplier = isChild() ? 0.1F : 0.2F;
            this.rollDeltaX = this.motionX + -MathHelper.sin(angle) * multiplier;
            this.rollDeltaZ = this.motionZ + MathHelper.cos(angle) * multiplier;
            this.motionX = this.rollDeltaX;
            this.motionY = 0.27D;
            this.motionZ = this.rollDeltaZ;
        } else if (this.rollCounter != 7 && this.rollCounter != 15 && this.rollCounter != 23) {
            this.motionX = this.rollDeltaX;
            this.motionZ = this.rollDeltaZ;
        } else {
            this.motionX = 0.0D;
            this.motionY = this.onGround ? 0.27D : this.motionY;
            this.motionZ = 0.0D;
        }
    }

    /** Sneeze particle, sound, nearby pandas jump, and maybe a slime ball. */
    private void afterSneeze() {
        if (this.worldObj.isRemote) {
            FutureOld.proxy.pandaSneeze(
                this.worldObj,
                this.posX - (this.width + 1.0F) * 0.5D * MathHelper.sin(this.renderYawOffset * (float) (Math.PI / 180.0D)),
                this.boundingBox.minY + getEyeHeight() - 0.1F,
                this.posZ + (this.width + 1.0F) * 0.5D * MathHelper.cos(this.renderYawOffset * (float) (Math.PI / 180.0D)),
                this.motionX,
                0.0D,
                this.motionZ);
            return;
        }
        playSound(FutureOld.MOD_ID + ":entity.panda.sneeze", 1.0F, 1.0F);
        for (Object o : this.worldObj.getEntitiesWithinAABB(EntityPanda.class, this.boundingBox.expand(10.0D, 10.0D, 10.0D))) {
            EntityPanda panda = (EntityPanda) o;
            if (!panda.isChild() && panda.onGround && !panda.isInWater() && panda.canPerformAction()) {
                panda.jump();
            }
        }
        if (this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobLoot") && this.rand.nextInt(700) == 0) {
            entityDropItem(new ItemStack(Items.slime_ball), 0.0F);
        }
    }

    /** Mob.aiStep's looting by its own pickUpItem (1.7.10's turned off). */
    @Override
    public void onLivingUpdate() {
        boolean canPickUp = canPickUpLoot();
        setCanPickUpLoot(false);
        super.onLivingUpdate();
        setCanPickUpLoot(canPickUp);
        Monsters.pickUpLoot(this, this.picker);
    }

    /** pickUpItem: with its hand empty, bamboo or cake on the ground taken whole into it, a guaranteed drop. */
    private void pickUpItem(EntityItem entity) {
        if (getHeldItem() == null && canPickUpAndEat(entity)) {
            ItemStack itemStack = entity.getEntityItem();
            onItemPickup(entity, itemStack.stackSize);
            setCurrentItemOrArmor(0, itemStack);
            setEquipmentDropChance(0, 2.0F);
            entity.setDead();
        }
    }

    /** canPickUpAndEat: of panda_eats_from_ground, alive, without a pickup delay. */
    static boolean canPickUpAndEat(EntityItem entity) {
        return eatsFromGround(entity.getEntityItem()) && entity.isEntityAlive() && entity.delayBeforeCanPickup <= 0;
    }

    private final Monsters.Picker picker = new Monsters.Picker() {

        @Override
        public boolean wantsToPickUp(ItemStack stack) {
            return true;
        }

        @Override
        public boolean isPreferredWeapon(ItemStack stack) {
            return false;
        }

        @Override
        public boolean hasPreferredWeapon() {
            return false;
        }

        @Override
        public boolean pickUpItem(EntityItem item) {
            EntityPanda.this.pickUpItem(item);
            return true;
        }
    };

    /** tryToSit: out of water, still, sitting. */
    private void tryToSit() {
        if (!isInWater()) {
            setMoveForward(0.0F);
            this.ai.navigation.stop();
            sit(true);
        }
    }

    // ------------------------------------------------------------------ interaction

    /** Turns over when on its back, feeds on bamboo or sits to eat it. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (isScared()) {
            return false;
        }
        if (isOnBack()) {
            if (!this.worldObj.isRemote) {
                setOnBack(false);
            }
            return true;
        }
        if (!isPandaFood(stack)) {
            return false;
        }
        if (this.ai.getTarget() != null) {
            this.gotBamboo = true;
        }
        if (AgeLock.canAgeUp(this)) {
            if (!this.worldObj.isRemote) {
                usePlayerItem(player, stack);
                ageUp((int) (-getGrowingAge() / 20 * 0.1F));
            }
            return true;
        }
        if (isChild()) {
            return false;
        }
        if (!this.worldObj.isRemote && getGrowingAge() == 0 && canFallInLove()) {
            usePlayerItem(player, stack);
            func_146082_f(player);
            return true;
        }
        if (this.worldObj.isRemote || isSitting() || isInWater()) {
            return false;
        }
        tryToSit();
        eat(true);
        ItemStack pandasCurrentItem = getHeldItem();
        if (pandasCurrentItem != null && !player.capabilities.isCreativeMode) {
            entityDropItem(pandasCurrentItem, 0.0F);
        }
        setCurrentItemOrArmor(0, new ItemStack(stack.getItem(), 1, stack.getItemDamage()));
        usePlayerItem(player, stack);
        return true;
    }

    // ------------------------------------------------------------------ fighting

    /** doHurtTarget: one not aggressive bites once; its bite's sound (playAttackSound). */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        if (!isAggressive()) {
            this.didBite = true;
        }
        boolean hurt = this.ai.doHurtTargetWithWeapon(target);
        if (hurt) {
            playSound(FutureOld.MOD_ID + ":entity.panda.bite", 1.0F, 1.0F);
        }
        return hurt;
    }

    /** hurtServer: it stops sitting. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote) {
            sit(false);
        }
        return super.attackEntityFrom(source, amount);
    }

    /** LivingEntity.jumpFromGround, for a sneeze's neighbours. */
    @Override
    public void jump() {
        super.jump();
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        if (isAggressive()) {
            return FutureOld.MOD_ID + ":entity.panda.aggressive_ambient";
        }
        return FutureOld.MOD_ID + (isWorried() ? ":entity.panda.worried_ambient" : ":entity.panda.ambient");
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.panda.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.panda.death";
    }

    /** playStepSound: its step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(FutureOld.MOD_ID + ":entity.panda.step", 0.15F, 1.0F);
    }

    // ------------------------------------------------------------------ drops

    /** loot_table/entities/panda: one bamboo. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        ItemStack bamboo = ModItems.stack("bamboo", 1);
        if (bamboo != null) {
            entityDropItem(bamboo, 0.0F);
        }
    }

    /** What it holds is a guaranteed drop (then 1.7.10's equipment by its chances). */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        ItemStack itemStack = getHeldItem();
        if (itemStack != null) {
            entityDropItem(itemStack, 0.0F);
            setCurrentItemOrArmor(0, null);
        }
        super.dropEquipment(recentlyHit, looting);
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
        tag.setString("MainGene", getMainGene().serializedName);
        tag.setString("HiddenGene", getHiddenGene().serializedName);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        Gene main = Gene.byName(tag.getString("MainGene"));
        Gene hidden = Gene.byName(tag.getString("HiddenGene"));
        setMainGene(main == null ? Gene.NORMAL : main);
        setHiddenGene(hidden == null ? Gene.NORMAL : hidden);
    }

    // ------------------------------------------------------------------ goals

    /** PandaMoveControl: it moves only while it may act. */
    private final class PandaMoveControl extends MoveControl {

        PandaMoveControl() {
            super(EntityPanda.this.ai);
        }

        @Override
        public void tick() {
            if (canPerformAction()) {
                super.tick();
            }
        }
    }

    /** PandaPanicGoal (the environment's causes): sitting, it stops. */
    private final class PandaPanicGoal extends Goals.Panic {

        PandaPanicGoal(double speedModifier) {
            super(EntityPanda.this.ai, speedModifier);
        }

        @Override
        protected boolean shouldPanic() {
            DamageSource source = this.ai.getLastDamageSource();
            return source != null && Goals.isPanicEnvironmentalCause(source);
        }

        @Override
        public boolean canContinueToUse() {
            if (isSitting()) {
                this.ai.navigation.stop();
                return false;
            }
            return super.canContinueToUse();
        }
    }

    /** Breeds only with bamboo nearby, else gets unhappy and looks at the nearest player. */
    private final class PandaBreedGoal extends Goals.Breed {

        private int unhappyCooldown;

        PandaBreedGoal(double speedModifier) {
            super(EntityPanda.this.ai, speedModifier);
        }

        @Override
        public boolean canUse() {
            if (!super.canUse() || getUnhappyCounter() != 0) {
                return false;
            }
            if (canFindBamboo()) {
                return true;
            }
            if (this.unhappyCooldown <= EntityPanda.this.ticksExisted) {
                setUnhappyCounter(TOTAL_UNHAPPY_TIME);
                this.unhappyCooldown = EntityPanda.this.ticksExisted + 600;
                EntityPlayer player = Goals.nearestPlayer(this.ai, false, 8.0D, true, true, null);
                EntityPanda.this.lookAtPlayerGoal.setTarget(player);
            }
            return false;
        }

        /** canFindBamboo: rings out to 7 about its cell, 0 to 2 up, as 26.3 walks them. */
        private boolean canFindBamboo() {
            World world = EntityPanda.this.worldObj;
            int px = MathHelper.floor_double(EntityPanda.this.posX);
            int py = MathHelper.floor_double(EntityPanda.this.posY);
            int pz = MathHelper.floor_double(EntityPanda.this.posZ);
            String bamboo = data().bamboo;
            for (int yOff = 0; yOff < 3; yOff++) {
                for (int r = 0; r < 8; r++) {
                    for (int x = 0; x <= r; x = x > 0 ? -x : 1 - x) {
                        for (int z = x < r && x > -r ? r : 0; z <= r; z = z > 0 ? -z : 1 - z) {
                            int bx = px + x, by = py + yOff, bz = pz + z;
                            if (Refs.matches(bamboo, world.getBlock(bx, by, bz), world.getBlockMetadata(bx, by, bz))) {
                                return true;
                            }
                        }
                    }
                }
            }
            return false;
        }
    }

    /** PandaAttackGoal: while it may act. */
    private final class PandaAttackGoal extends Goals.MeleeAttack {

        PandaAttackGoal(double speedModifier, boolean trackTarget) {
            super(EntityPanda.this.ai, speedModifier, trackTarget);
        }

        @Override
        public boolean canUse() {
            return canPerformAction() && super.canUse();
        }
    }

    /** PandaAvoidGoal (2.0 walking and running, NO_SPECTATORS): a worried one that may act. */
    private final class PandaAvoidGoal extends Goals.AvoidEntity {

        PandaAvoidGoal(Class<? extends EntityLivingBase> avoidClass, float maxDist,
            java.util.function.Predicate<EntityLivingBase> selector) {
            super(EntityPanda.this.ai, avoidClass, maxDist, 2.0D, 2.0D, selector);
        }

        @Override
        public boolean canUse() {
            return isWorried() && canPerformAction() && super.canUse();
        }
    }

    /** Sits to eat what it holds, or goes for bamboo or cake nearby. */
    private final class PandaSitGoal extends Goal {

        private int cooldown;

        PandaSitGoal() {
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            if (this.cooldown > EntityPanda.this.ticksExisted || isChild() || isInWater() || !canPerformAction()
                || getUnhappyCounter() > 0) {
                return false;
            }
            return getHeldItem() != null || !nearbyFood(6.0D).isEmpty();
        }

        @SuppressWarnings("unchecked")
        private List<EntityItem> nearbyFood(double range) {
            List<EntityItem> items = new java.util.ArrayList<>();
            for (EntityItem item : (List<EntityItem>) EntityPanda.this.worldObj
                .getEntitiesWithinAABB(EntityItem.class, EntityPanda.this.boundingBox.expand(range, range, range))) {
                if (canPickUpAndEat(item)) {
                    items.add(item);
                }
            }
            return items;
        }

        @Override
        public boolean canContinueToUse() {
            return !isInWater() && (isLazy() || EntityPanda.this.rand.nextInt(reducedTickDelay(600)) != 1)
                && EntityPanda.this.rand.nextInt(reducedTickDelay(2000)) != 1;
        }

        @Override
        public void tick() {
            if (!isSitting() && getHeldItem() != null) {
                tryToSit();
            }
        }

        @Override
        public void start() {
            if (getHeldItem() == null) {
                List<EntityItem> items = nearbyFood(8.0D);
                if (!items.isEmpty()) {
                    EntityPanda.this.ai.navigation.moveTo(items.get(0), 1.2F);
                }
            } else {
                tryToSit();
            }
            this.cooldown = 0;
        }

        @Override
        public void stop() {
            ItemStack itemStack = getHeldItem();
            if (itemStack != null) {
                entityDropItem(itemStack, 0.0F);
                setCurrentItemOrArmor(0, null);
                int waitSeconds = isLazy() ? EntityPanda.this.rand.nextInt(50) + 10
                    : EntityPanda.this.rand.nextInt(150) + 10;
                this.cooldown = EntityPanda.this.ticksExisted + waitSeconds * 20;
            }
            sit(false);
        }
    }

    /** PandaLieOnBackGoal: a lazy one able to act, 1 in 400 a check, 10 s after the last; it gets up now and then. */
    private final class PandaLieOnBackGoal extends Goal {

        private int cooldown;

        @Override
        public boolean canUse() {
            return this.cooldown < EntityPanda.this.ticksExisted && isLazy() && canPerformAction()
                && EntityPanda.this.rand.nextInt(reducedTickDelay(400)) == 1;
        }

        @Override
        public boolean canContinueToUse() {
            return !isInWater() && (isLazy() || EntityPanda.this.rand.nextInt(reducedTickDelay(600)) != 1)
                && EntityPanda.this.rand.nextInt(reducedTickDelay(2000)) != 1;
        }

        @Override
        public void start() {
            setOnBack(true);
            this.cooldown = 0;
        }

        @Override
        public void stop() {
            setOnBack(false);
            this.cooldown = EntityPanda.this.ticksExisted + 200;
        }
    }

    /** PandaSneezeGoal: a baby that may act, 1 in 6000 a check (a weak one 1 in 500 first). */
    private final class PandaSneezeGoal extends Goal {

        @Override
        public boolean canUse() {
            if (!isChild() || !canPerformAction()) {
                return false;
            }
            return isWeak() && EntityPanda.this.rand.nextInt(reducedTickDelay(500)) == 1
                || EntityPanda.this.rand.nextInt(reducedTickDelay(6000)) == 1;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            sneeze(true);
        }
    }

    /** Looks at its own target or the nearest player while it may act. */
    private final class PandaLookAtPlayerGoal extends Goals.LookAtPlayer {

        PandaLookAtPlayerGoal(float lookDistance) {
            super(EntityPanda.this.ai, EntityPlayer.class, lookDistance, 0.02F);
        }

        void setTarget(EntityLivingBase entity) {
            this.lookAt = entity;
        }

        @Override
        public boolean canContinueToUse() {
            return this.lookAt != null && super.canContinueToUse();
        }

        @Override
        public boolean canUse() {
            if (EntityPanda.this.rand.nextFloat() >= this.probability) {
                return false;
            }
            if (this.lookAt == null) {
                this.lookAt = Goals.nearestPlayer(
                    this.ai,
                    false,
                    this.lookDistance,
                    true,
                    true,
                    p -> Goals.notRiding(EntityPanda.this, p));
            }
            return canPerformAction() && this.lookAt != null;
        }

        @Override
        public void tick() {
            if (this.lookAt != null) {
                super.tick();
            }
        }
    }

    /** Babies and playful pandas roll now and then, or over an edge. */
    private final class PandaRollGoal extends Goal {

        PandaRollGoal() {
            setFlags(MOVE | LOOK | JUMP);
        }

        @Override
        public boolean canUse() {
            if (!(isChild() || isPlayful()) || !EntityPanda.this.onGround || !canPerformAction()) {
                return false;
            }
            float angle = EntityPanda.this.rotationYaw * (float) (Math.PI / 180.0D);
            float xDir = -MathHelper.sin(angle);
            float zDir = MathHelper.cos(angle);
            int xStep = Math.abs(xDir) > 0.5F ? (int) Math.signum(xDir) : 0;
            int zStep = Math.abs(zDir) > 0.5F ? (int) Math.signum(zDir) : 0;
            int x = MathHelper.floor_double(EntityPanda.this.posX) + xStep;
            int y = MathHelper.floor_double(EntityPanda.this.posY) - 1;
            int z = MathHelper.floor_double(EntityPanda.this.posZ) + zStep;
            if (EntityPanda.this.worldObj.getBlock(x, y, z)
                .isAir(EntityPanda.this.worldObj, x, y, z)) {
                return true;
            }
            return isPlayful() && EntityPanda.this.rand.nextInt(reducedTickDelay(60)) == 1
                || EntityPanda.this.rand.nextInt(reducedTickDelay(500)) == 1;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            roll(true);
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }
    }

    /** Only aggressive pandas join in; drops the target after one bite. */
    private final class PandaHurtByTargetGoal extends Goals.HurtByTarget {

        PandaHurtByTargetGoal() {
            super(EntityPanda.this.ai);
        }

        @Override
        public boolean canContinueToUse() {
            if (!EntityPanda.this.gotBamboo && !EntityPanda.this.didBite) {
                return super.canContinueToUse();
            }
            this.ai.setTarget(null);
            return false;
        }

        @Override
        protected void alertOther(net.minecraft.entity.EntityCreature other, EntityLivingBase hurtByMob) {
            if (other instanceof EntityPanda && ((EntityPanda) other).isAggressive()) {
                ((EntityPanda) other).ai.setTarget(hurtByMob);
            }
        }
    }
}
