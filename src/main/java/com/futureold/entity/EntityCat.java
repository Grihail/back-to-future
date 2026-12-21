package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIAvoidEntity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.block.ModBlocks;
import com.futureold.compat.Height;
import com.futureold.content.Refs;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Cat: tamed with fish, sits, lies on beds and chests, sleeps by its owner and brings gifts. */
public class EntityCat extends EntityModTamable {

    public static final double TEMPT_SPEED_MOD = 0.6D;
    public static final double WALK_SPEED_MOD = 0.8D;
    public static final double SPRINT_SPEED_MOD = 1.33D;
    /** CatVariants, in their order (the watcher's index). */
    public static final String[] VARIANTS = { "tabby", "black", "red", "siamese", "british_shorthair", "calico",
        "persian", "ragdoll", "white", "jellie", "all_black" };
    private static final int ALL_BLACK = 10;
    /** CatSoundVariants: the classic sounds and the royal ones. */
    private static final String[] SOUND_VARIANTS = { "classic", "royal" };
    private static final int DATA_VARIANT = 18;
    private static final int DATA_FLAGS = 19;
    private static final int DATA_COLLAR_COLOR = 20;
    private static final int DATA_SOUND_VARIANT = 21;
    private static final int FLAG_LYING = 1;
    private static final int FLAG_RELAX_STATE_ONE = 2;
    /** DyeColor.RED. */
    private static final int DEFAULT_COLLAR_COLOR = 14;

    private CatAvoidEntityGoal avoidPlayersGoal;
    private final CatTemptGoal temptGoal;
    private final TamablePanicGoal panicGoal;
    private float lieDownAmount;
    private float lieDownAmountO;
    private float lieDownAmountTail;
    private float lieDownAmountOTail;
    private boolean isLyingOnTopOfSleepingPlayer;
    private float relaxStateOneAmount;
    private float relaxStateOneAmountO;
    private int forcedAge;
    private int forcedAgeTimer;

    public EntityCat(World world) {
        super(world);
        setSize(0.6F, 0.7F);
        this.stepHeight = 0.6F;
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // registerGoals
        this.temptGoal = new CatTemptGoal();
        this.panicGoal = new TamablePanicGoal(1.5D);
        this.ai.goalSelector.addGoal(1, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, this.panicGoal);
        this.ai.goalSelector.addGoal(2, new Goals.SitWhenOrderedTo(this));
        this.ai.goalSelector.addGoal(3, new CatRelaxOnOwnerGoal());
        this.ai.goalSelector.addGoal(4, this.temptGoal);
        this.ai.goalSelector.addGoal(5, new CatLieOnBlockGoal());
        this.ai.goalSelector.addGoal(6, new Goals.FollowOwner(this, 1.0D, 10.0F, 5.0F));
        this.ai.goalSelector.addGoal(7, new CatSitOnBlockGoal());
        this.ai.goalSelector.addGoal(8, new Goals.LeapAtTarget(this.ai, 0.3F));
        this.ai.goalSelector.addGoal(9, new Goals.OcelotAttack(this.ai));
        this.ai.goalSelector.addGoal(10, new Goals.Breed(this.ai, 0.8D));
        this.ai.goalSelector.addGoal(11, new Goals.WaterAvoidingRandomStroll(this.ai, 0.8D, 1.0000001E-5F));
        this.ai.goalSelector.addGoal(12, new Goals.LookAtPlayer(this.ai, 10.0F));
        // The targets: rabbits, turtles' babies on land
        this.ai.targetSelector.addGoal(1, new NonTameRandomTargetGoal(EntityRabbit.class, false, null));
        this.ai.targetSelector.addGoal(1, new NonTameRandomTargetGoal(EntityTurtle.class, false, EntityTurtle.BABY_ON_LAND));
        reassessTameGoals();
    }

    public static void register(Object mod) {
        cpw.mods.fml.common.registry.EntityRegistry.registerModEntity(EntityCat.class, "cat", 6, mod, 128, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_VARIANT, (byte) 1);
        this.dataWatcher.addObject(DATA_FLAGS, (byte) 0);
        this.dataWatcher.addObject(DATA_COLLAR_COLOR, (byte) DEFAULT_COLLAR_COLOR);
        this.dataWatcher.addObject(DATA_SOUND_VARIANT, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3F);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
    }

    @Override
    public float getEyeHeight() {
        return isChild() ? 0.34375F : 0.35F;
    }

    /** Animal.getWalkTargetValue: grass is worth 10, else the light less a half. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return this.worldObj.getBlock(x, y - 1, z) == Blocks.grass ? 10.0F
            : this.worldObj.getLightBrightness(x, y, z) - 0.5F;
    }

    // ------------------------------------------------------------------ the cat's data

    public static final class Data {

        /** Food (cat_food), beds to lie on (cats_can_lie_on), blocks to sit on (cats_can_sit_on). */
        public List<String> food = Collections.emptyList();
        public List<String> lie_on = Collections.emptyList();
        public List<String> sit_on = Collections.emptyList();
        /** Where a cat leaving a gift does not go (cat_does_not_teleport_to). */
        public List<String> no_teleport = Collections.emptyList();
        /** The morning gift: an item reference and its weight (cat_morning_gift). */
        public List<Gift> gift = Collections.emptyList();
    }

    public static final class Gift {

        public String item;
        public int weight;
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityCat.class.getResourceAsStream("/assets/futureold/cats.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("cats.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** cat_food: cod and salmon. */
    public static boolean isFood(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        for (String ref : data().food) {
            ItemStack s = Refs.stack(ref, 1);
            if (s != null && s.getItem() == stack.getItem()
                && (s.getItemDamage() == OreDictionary.WILDCARD_VALUE || s.getItemDamage() == stack.getItemDamage())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return isFood(stack);
    }

    // ------------------------------------------------------------------ state

    public int getVariant() {
        return MathHelper.clamp_int(this.dataWatcher.getWatchableObjectByte(DATA_VARIANT), 0, VARIANTS.length - 1);
    }

    private void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_VARIANT, (byte) variant);
    }

    private boolean isRoyal() {
        return this.dataWatcher.getWatchableObjectByte(DATA_SOUND_VARIANT) == 1;
    }

    private void setSoundVariant(int variant) {
        this.dataWatcher.updateObject(DATA_SOUND_VARIANT, (byte) variant);
    }

    private boolean getCatFlag(int flag) {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & flag) != 0;
    }

    private void setCatFlag(int flag, boolean value) {
        byte b = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        this.dataWatcher.updateObject(DATA_FLAGS, (byte) (value ? b | flag : b & ~flag));
    }

    public boolean isLying() {
        return getCatFlag(FLAG_LYING);
    }

    public void setLying(boolean value) {
        setCatFlag(FLAG_LYING, value);
    }

    private boolean isRelaxStateOne() {
        return getCatFlag(FLAG_RELAX_STATE_ONE);
    }

    private void setRelaxStateOne(boolean value) {
        setCatFlag(FLAG_RELAX_STATE_ONE, value);
    }

    /** The collar's color (DyeColor's id). */
    public int getCollarColor() {
        return this.dataWatcher.getWatchableObjectByte(DATA_COLLAR_COLOR) & 15;
    }

    private void setCollarColor(int color) {
        this.dataWatcher.updateObject(DATA_COLLAR_COLOR, (byte) color);
    }

    @Override
    public boolean isPanicking() {
        return this.ai.goalSelector.isRunning(this.panicGoal);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("variant", "minecraft:" + VARIANTS[getVariant()]);
        tag.setString("sound_variant", "minecraft:" + SOUND_VARIANTS[isRoyal() ? 1 : 0]);
        tag.setByte("CollarColor", (byte) getCollarColor());
        tag.setInteger("ForcedAge", this.forcedAge);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        String variant = tag.getString("variant");
        for (int i = 0; i < VARIANTS.length; i++) {
            if (variant.equals("minecraft:" + VARIANTS[i])) {
                setVariant(i);
            }
        }
        setSoundVariant("minecraft:royal".equals(tag.getString("sound_variant")) ? 1 : 0);
        setCollarColor(tag.hasKey("CollarColor") ? tag.getByte("CollarColor") & 15 : DEFAULT_COLLAR_COLOR);
        this.forcedAge = tag.getInteger("ForcedAge");
    }

    // ------------------------------------------------------------------ spawning

    /** Coat by spawn place (all black in a swamp hut or at full moon) and classic or royal sounds. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        if (CatSpawner.inSwampHut(this.worldObj, x, y, z)) {
            setVariant(ALL_BLACK);
        } else {
            int count = this.worldObj.getCurrentMoonPhaseFactor() >= 0.9F ? VARIANTS.length : ALL_BLACK;
            setVariant(this.rand.nextInt(count));
        }
        setSoundVariant(this.rand.nextInt(SOUND_VARIANTS.length));
        return groupData;
    }

    /** removeWhenFarAway: a stray goes after 2 minutes. */
    @Override
    protected boolean canDespawn() {
        return !isTamed() && this.ticksExisted > 2400;
    }

    // ------------------------------------------------------------------ the AI

    /** A cat walking at the tempting speed crouches, at the sprinting one runs. */
    @Override
    protected void customServerAiStep() {
        if (this.ai.moveControl.hasWanted()) {
            double speed = this.ai.moveControl.getSpeedModifier();
            setSneaking(speed == TEMPT_SPEED_MOD);
            setSprinting(speed == SPRINT_SPEED_MOD);
        } else {
            setSneaking(false);
            setSprinting(false);
        }
    }

    @Override
    protected void onTameChanged() {
        reassessTameGoals();
    }

    /** A stray avoids players. */
    private void reassessTameGoals() {
        if (this.avoidPlayersGoal == null) {
            this.avoidPlayersGoal = new CatAvoidEntityGoal();
        }
        this.ai.goalSelector.removeGoal(this.avoidPlayersGoal);
        if (!isTamed()) {
            this.ai.goalSelector.addGoal(4, this.avoidPlayersGoal);
        }
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.temptGoal.isRunning() && !isTamed() && this.ticksExisted % 100 == 0) {
            playSound(sound("beg_for_food"), 1.0F, 1.0F);
        }
        handleLieDown();
    }

    private void handleLieDown() {
        if ((isLying() || isRelaxStateOne()) && this.ticksExisted % 5 == 0) {
            playSound(sound("purr"), 0.6F + 0.4F * (this.rand.nextFloat() - this.rand.nextFloat()), 1.0F);
        }
        updateLieDownAmount();
        updateRelaxStateOneAmount();
        this.isLyingOnTopOfSleepingPlayer = false;
        if (isLying()) {
            int x = MathHelper.floor_double(this.posX);
            int y = MathHelper.floor_double(this.posY);
            int z = MathHelper.floor_double(this.posZ);
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - 2, y - 2, z - 2, x + 3, y + 3, z + 3);
            for (Object o : this.worldObj.getEntitiesWithinAABB(EntityPlayer.class, box)) {
                if (((EntityPlayer) o).isPlayerSleeping()) {
                    this.isLyingOnTopOfSleepingPlayer = true;
                    break;
                }
            }
        }
    }

    public boolean isLyingOnTopOfSleepingPlayer() {
        return this.isLyingOnTopOfSleepingPlayer;
    }

    private void updateLieDownAmount() {
        this.lieDownAmountO = this.lieDownAmount;
        this.lieDownAmountOTail = this.lieDownAmountTail;
        if (isLying()) {
            this.lieDownAmount = Math.min(1.0F, this.lieDownAmount + 0.15F);
            this.lieDownAmountTail = Math.min(1.0F, this.lieDownAmountTail + 0.08F);
        } else {
            this.lieDownAmount = Math.max(0.0F, this.lieDownAmount - 0.22F);
            this.lieDownAmountTail = Math.max(0.0F, this.lieDownAmountTail - 0.13F);
        }
    }

    private void updateRelaxStateOneAmount() {
        this.relaxStateOneAmountO = this.relaxStateOneAmount;
        if (isRelaxStateOne()) {
            this.relaxStateOneAmount = Math.min(1.0F, this.relaxStateOneAmount + 0.1F);
        } else {
            this.relaxStateOneAmount = Math.max(0.0F, this.relaxStateOneAmount - 0.13F);
        }
    }

    public float getLieDownAmount(float a) {
        return this.lieDownAmountO + a * (this.lieDownAmount - this.lieDownAmountO);
    }

    public float getLieDownAmountTail(float a) {
        return this.lieDownAmountOTail + a * (this.lieDownAmountTail - this.lieDownAmountOTail);
    }

    public float getRelaxStateOneAmount(float a) {
        return this.relaxStateOneAmountO + a * (this.relaxStateOneAmount - this.relaxStateOneAmountO);
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        // AgeableMob: the particles of a baby fed to grow
        if (!this.worldObj.isRemote && this.forcedAgeTimer > 0) {
            if (this.forcedAgeTimer % 4 == 0) {
                ((net.minecraft.world.WorldServer) this.worldObj).func_147487_a(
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

    // ------------------------------------------------------------------ sounds

    /** Cat.hiss: its set's hiss (a phantom swooping near). */
    public void hiss() {
        playSound(sound("hiss"), getSoundVolume(), getSoundPitch());
    }

    /** The sound of the cat's set (CatSoundVariant: a baby's are the same for both). */
    private String sound(String name) {
        String set = isChild() ? "baby_cat" : isRoyal() ? "cat_royal" : "cat";
        return FutureOld.MOD_ID + ":entity." + set + "." + name;
    }

    @Override
    protected String getLivingSound() {
        if (isTamed()) {
            if (isInLove()) {
                return sound("purr");
            }
            return this.rand.nextInt(4) == 0 ? sound("purreow") : sound("ambient");
        }
        return sound("stray_ambient");
    }

    @Override
    public int getTalkInterval() {
        return 120;
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    @Override
    protected void playEatingSound() {
        playSound(sound("eat"), 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ drops, breeding

    /** entities/cat: 0 to 2 string. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = this.rand.nextInt(3);
        if (n > 0) {
            entityDropItem(new ItemStack(Items.string, n), 0.0F);
        }
    }

    /** Mob.doHurtTarget: its attack damage (3). */
    @Override
    public boolean attackEntityAsMob(net.minecraft.entity.Entity target) {
        return this.ai.doHurtTarget(target);
    }

    /** A kitten of either parent's coat; of tame parents, tame too, its collar their colors mixed. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityCat baby = new EntityCat(this.worldObj);
        if (partner instanceof EntityCat) {
            EntityCat partnerCat = (EntityCat) partner;
            baby.setVariant(this.rand.nextBoolean() ? getVariant() : partnerCat.getVariant());
            if (isTamed()) {
                baby.setOwnerUUID(getOwnerUUID());
                baby.setTamed(true);
                baby.setCollarColor(mixedColor(getCollarColor(), partnerCat.getCollarColor()));
            }
        }
        return baby;
    }

    /** DyeColor.getMixedColor: what crafting the two dyes makes, else either. */
    private int mixedColor(int c1, int c2) {
        for (ItemStack d1 : OreDictionary.getOres(BannerPatterns.dyeName(c1))) {
            for (ItemStack d2 : OreDictionary.getOres(BannerPatterns.dyeName(c2))) {
                InventoryCrafting input = new InventoryCrafting(new Container() {

                    @Override
                    public boolean canInteractWith(EntityPlayer player) {
                        return false;
                    }
                }, 2, 1);
                input.setInventorySlotContents(0, single(d1));
                input.setInventorySlotContents(1, single(d2));
                ItemStack result = CraftingManager.getInstance()
                    .findMatchingRecipe(input, this.worldObj);
                int color = BannerPatterns.dyeColor(result);
                if (color >= 0) {
                    return color;
                }
            }
        }
        return this.rand.nextBoolean() ? c1 : c2;
    }

    private static ItemStack single(ItemStack s) {
        ItemStack one = s.copy();
        one.stackSize = 1;
        if (one.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            one.setItemDamage(0);
        }
        return one;
    }

    /** Only tame cats mate, with tame ones. */
    @Override
    public boolean canMateWith(EntityAnimal partner) {
        if (!isTamed() || !(partner instanceof EntityCat)) {
            return false;
        }
        return ((EntityCat) partner).isTamed() && super.canMateWith(partner);
    }

    // ------------------------------------------------------------------ interaction

    /** Owner dyes the collar, feeds or toggles sitting; a stray may get tamed by food. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (isTamed()) {
            if (isOwnedBy(player)) {
                int color = BannerPatterns.dyeColor(stack);
                if (color >= 0) {
                    if (color != getCollarColor()) {
                        if (!this.worldObj.isRemote) {
                            setCollarColor(color);
                            usePlayerItem(player, stack);
                            func_110163_bv();
                        }
                        return true;
                    }
                } else if (isFood(stack) && getHealth() < getMaxHealth()) {
                    if (!this.worldObj.isRemote) {
                        feed(player, stack, 1.0F, 1.0F);
                    }
                    return true;
                }
                if (!animalInteract(player)) {
                    setOrderedToSit(!isOrderedToSit());
                }
                return true;
            }
        } else if (isFood(stack)) {
            if (!this.worldObj.isRemote) {
                usePlayerItem(player, stack);
                tryToTame(player);
                func_110163_bv();
                playEatingSound();
            }
            return true;
        }
        boolean interact = animalInteract(player);
        if (interact) {
            func_110163_bv();
        }
        return interact;
    }

    /** Animal.mobInteract: food makes a cat of age 0 fall in love, or a kitten grow; then the rest of 1.7.10's. */
    private boolean animalInteract(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (isFood(stack)) {
            int age = getGrowingAge();
            if (!this.worldObj.isRemote && age == 0 && !isInLove()) {
                usePlayerItem(player, stack);
                func_146082_f(player);
                playEatingSound();
                return true;
            }
            if (AgeLock.canAgeUp(this)) {
                usePlayerItem(player, stack);
                if (!this.worldObj.isRemote) {
                    ageUp((int) ((-age / 20) * 0.1F));
                }
                playEatingSound();
                return true;
            }
            if (this.worldObj.isRemote) {
                return true;
            }
        }
        return super.interact(player);
    }

    /** AgeableMob.ageUp(seconds, forced). */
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

    private void tryToTame(EntityPlayer player) {
        if (this.rand.nextInt(3) == 0) {
            tame(player);
            setOrderedToSit(true);
            this.worldObj.setEntityState(this, (byte) 7);
        } else {
            this.worldObj.setEntityState(this, (byte) 6);
        }
    }

    // ------------------------------------------------------------------ blocks

    /** ChestBlock.isCatSittingOnChest: a cat in its sitting pose on the chest. */
    public static boolean sittingOn(World world, int x, int y, int z) {
        for (Object o : world
            .getEntitiesWithinAABB(EntityCat.class, AxisAlignedBB.getBoundingBox(x, y + 1, z, x + 1, y + 2, z + 1))) {
            if (((EntityCat) o).isInSittingPose()) {
                return true;
            }
        }
        return false;
    }

    /** Creeper.registerGoals: creepers avoid cats as 1.7.10's do ocelots (within 6, faster within 7). */
    public static final class CreeperFear {

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (!event.world.isRemote && event.entity instanceof EntityCreeper) {
                EntityCreeper creeper = (EntityCreeper) event.entity;
                creeper.tasks.addTask(3, new EntityAIAvoidEntity(creeper, EntityCat.class, 6.0F, 1.0D, 1.2D));
            }
        }
    }

    private static boolean canLieOn(World world, int x, int y, int z) {
        return ModBlocks.isAnyBlock(data().lie_on, world, x, y, z);
    }

    // ------------------------------------------------------------------ goals

    /** CatAvoidEntityGoal: a stray avoids players within 16, running off when within 7. */
    private final class CatAvoidEntityGoal extends Goals.AvoidEntity {

        CatAvoidEntityGoal() {
            super(EntityCat.this.ai, EntityPlayer.class, 16.0F, WALK_SPEED_MOD, SPRINT_SPEED_MOD);
        }

        @Override
        public boolean canUse() {
            return !isTamed() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !isTamed() && super.canContinueToUse();
        }
    }

    /** CatTemptGoal: a stray follows its food, scared off but by a player it took to now and then. */
    private final class CatTemptGoal extends Goals.Tempt {

        private EntityPlayer selectedPlayer;

        CatTemptGoal() {
            super(EntityCat.this.ai, TEMPT_SPEED_MOD, EntityCat::isFood, true);
        }

        @Override
        public void tick() {
            super.tick();
            if (this.selectedPlayer == null && EntityCat.this.rand.nextInt(adjustedTickDelay(600)) == 0) {
                this.selectedPlayer = this.player;
            } else if (EntityCat.this.rand.nextInt(adjustedTickDelay(500)) == 0) {
                this.selectedPlayer = null;
            }
        }

        @Override
        protected boolean canScare() {
            return (this.selectedPlayer == null || !this.selectedPlayer.equals(this.player)) && super.canScare();
        }

        @Override
        public boolean canUse() {
            return super.canUse() && !isTamed();
        }
    }

    /** Lies on the foot of its sleeping owner's bed and may leave a gift in the morning. */
    private final class CatRelaxOnOwnerGoal extends Goal {

        private EntityPlayer ownerPlayer;
        private int[] goalPos;
        private int onBedTicks;
        /** The owner sleeps at night (not in a daytime thunderstorm, which 1.7.10 wakes into the morning too). */
        private boolean ownerSleepsAtNight;

        @Override
        public boolean canUse() {
            if (!isTamed() || isOrderedToSit()) {
                return false;
            }
            EntityLivingBase owner = getOwner();
            if (!(owner instanceof EntityPlayer)) {
                return false;
            }
            this.ownerPlayer = (EntityPlayer) owner;
            if (!this.ownerPlayer.isPlayerSleeping() || getDistanceSqToEntity(this.ownerPlayer) > 100.0D) {
                return false;
            }
            int x = MathHelper.floor_double(this.ownerPlayer.posX);
            int y = MathHelper.floor_double(this.ownerPlayer.posY);
            int z = MathHelper.floor_double(this.ownerPlayer.posZ);
            if (!canLieOn(EntityCat.this.worldObj, x, y, z)) {
                return false;
            }
            Block b = EntityCat.this.worldObj.getBlock(x, y, z);
            if (b instanceof BlockBed) {
                int[] d = BlockBed.field_149981_a[BlockBed
                    .getDirection(EntityCat.this.worldObj.getBlockMetadata(x, y, z))];
                this.goalPos = new int[] { x - d[0], y, z - d[1] };
            } else {
                this.goalPos = new int[] { x, y, z };
            }
            return !spaceIsOccupied();
        }

        private boolean spaceIsOccupied() {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                this.goalPos[0] - 2,
                this.goalPos[1] - 2,
                this.goalPos[2] - 2,
                this.goalPos[0] + 3,
                this.goalPos[1] + 3,
                this.goalPos[2] + 3);
            for (Object o : EntityCat.this.worldObj.getEntitiesWithinAABB(EntityCat.class, box)) {
                EntityCat other = (EntityCat) o;
                if (other != EntityCat.this && (other.isLying() || other.isRelaxStateOne())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.ownerPlayer != null && this.ownerPlayer.isPlayerSleeping()) {
                this.ownerSleepsAtNight = isNight(EntityCat.this.worldObj);
            }
            return isTamed() && !isOrderedToSit()
                && this.ownerPlayer != null
                && this.ownerPlayer.isPlayerSleeping()
                && this.goalPos != null
                && !spaceIsOccupied();
        }

        @Override
        public void start() {
            this.ownerSleepsAtNight = isNight(EntityCat.this.worldObj);
            if (this.goalPos != null) {
                setInSittingPose(false);
                EntityCat.this.ai.navigation.moveTo(this.goalPos[0], this.goalPos[1], this.goalPos[2], 1.1F);
            }
        }

        @Override
        public void stop() {
            setLying(false);
            if (sleepTimer(this.ownerPlayer) >= 100 && this.ownerSleepsAtNight
                && EntityCat.this.rand.nextFloat() < giftChance()) {
                giveMorningGift();
            }
            this.ownerSleepsAtNight = false;
            this.onBedTicks = 0;
            setRelaxStateOne(false);
            EntityCat.this.ai.navigation.stop();
        }

        /** A night one may sleep (26.3's bed rule: 12542 to 23459 of the day, in rain 12010 to 23991). */
        private boolean isNight(World world) {
            long t = world.getWorldTime() % 24000L;
            return world.isRaining() ? t >= 12010L && t < 23992L : t >= 12542L && t < 23460L;
        }

        /** The day timeline's cat_waking_up_gift_chance: 0.7 from 23667 to 362 of the day, in the overworld. */
        private float giftChance() {
            if (!EntityCat.this.worldObj.provider.isSurfaceWorld()) {
                return 0.0F;
            }
            long t = EntityCat.this.worldObj.getWorldTime() % 24000L;
            return t >= 23667L || t < 362L ? 0.7F : 0.0F;
        }

        /** Somewhere about (or its leash holder), then one of cat_morning_gift dropped before it. */
        private void giveMorningGift() {
            EntityCat cat = EntityCat.this;
            Entity at = cat.getLeashed() && cat.getLeashedToEntity() != null ? cat.getLeashedToEntity() : cat;
            int x = MathHelper.floor_double(at.posX);
            int y = MathHelper.floor_double(at.posY);
            int z = MathHelper.floor_double(at.posZ);
            randomTeleport(x + cat.rand.nextInt(11) - 5, y + cat.rand.nextInt(5) - 2, z + cat.rand.nextInt(11) - 5);
            ItemStack gift = pickGift();
            if (gift == null) {
                return;
            }
            x = MathHelper.floor_double(cat.posX);
            y = MathHelper.floor_double(cat.posY);
            z = MathHelper.floor_double(cat.posZ);
            float rot = cat.renderYawOffset * (float) (Math.PI / 180.0D);
            cat.worldObj.spawnEntityInWorld(
                new EntityItem(cat.worldObj, x - MathHelper.sin(rot), y, z + MathHelper.cos(rot), gift));
        }

        private ItemStack pickGift() {
            int total = 0;
            for (Gift g : data().gift) {
                total += g.weight;
            }
            if (total <= 0) {
                return null;
            }
            int r = EntityCat.this.rand.nextInt(total);
            for (Gift g : data().gift) {
                r -= g.weight;
                if (r < 0) {
                    return Refs.stack(g.item, 1);
                }
            }
            return null;
        }

        @Override
        public void tick() {
            if (this.ownerPlayer != null && this.goalPos != null) {
                setInSittingPose(false);
                EntityCat.this.ai.navigation.moveTo(this.goalPos[0], this.goalPos[1], this.goalPos[2], 1.1F);
                if (getDistanceSqToEntity(this.ownerPlayer) < 2.5D) {
                    this.onBedTicks++;
                    if (this.onBedTicks > adjustedTickDelay(16)) {
                        setLying(true);
                        setRelaxStateOne(false);
                    } else {
                        faceEntity(this.ownerPlayer, 45.0F, 45.0F);
                        setRelaxStateOne(true);
                    }
                } else {
                    setLying(false);
                }
            }
        }
    }

    /** EntityPlayer.sleepTimer (1.7.10 gives it the client only): 100 on waking from a full sleep, for 10 ticks. */
    private static final java.lang.reflect.Field SLEEP_TIMER = cpw.mods.fml.relauncher.ReflectionHelper
        .findField(EntityPlayer.class, "sleepTimer", "field_71076_b");

    private static int sleepTimer(EntityPlayer player) {
        try {
            return SLEEP_TIMER.getInt(player);
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    /** Teleports down to a solid block where it fits with no liquid around. */
    private boolean randomTeleport(int x, int y, int z) {
        World world = this.worldObj;
        double px = x;
        double pz = z;
        double py = y;
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        int by = y;
        int floor = Height.scanFloor(world, y);
        while (by > floor) {
            by--;
            Block b = world.getBlock(x, by, z);
            if (b.getMaterial()
                .blocksMovement()) {
                if (ModBlocks.isAnyBlock(data().no_teleport, world, x, by, z)) {
                    return false;
                }
                double halfW = this.width / 2.0D;
                AxisAlignedBB box = AxisAlignedBB
                    .getBoundingBox(px - halfW, py, pz - halfW, px + halfW, py + this.height, pz + halfW);
                if (!world.getCollidingBoundingBoxes(this, box)
                    .isEmpty() || world.isAnyLiquid(box)) {
                    return false;
                }
                for (int bx = MathHelper.floor_double(box.minX); bx <= MathHelper.floor_double(box.maxX); bx++) {
                    for (int yy = MathHelper.floor_double(box.minY); yy <= MathHelper.floor_double(box.maxY); yy++) {
                        for (int bz = MathHelper.floor_double(box.minZ); bz
                            <= MathHelper.floor_double(box.maxZ); bz++) {
                            if (ModBlocks.isAnyBlock(data().no_teleport, world, bx, yy, bz)) {
                                return false;
                            }
                        }
                    }
                }
                setPositionAndUpdate(px, py, pz);
                this.ai.navigation.stop();
                return true;
            }
            py--;
        }
        return false;
    }

    /** CatLieOnBlockGoal: a tame cat lies on a bed within 8 (2 down to 6 up), now and then. */
    private final class CatLieOnBlockGoal extends Goals.MoveToBlock {

        CatLieOnBlockGoal() {
            super(EntityCat.this.ai, 1.1D, 8, 6);
            this.verticalSearchStart = -2;
            setFlags(JUMP | MOVE);
        }

        @Override
        public boolean canUse() {
            return isTamed() && !isOrderedToSit() && !isLying() && super.canUse();
        }

        @Override
        public void start() {
            super.start();
            setInSittingPose(false);
        }

        @Override
        protected int nextStartTick() {
            return 40;
        }

        @Override
        public void stop() {
            super.stop();
            setLying(false);
        }

        @Override
        public void tick() {
            super.tick();
            setInSittingPose(false);
            if (!isReachedTarget()) {
                setLying(false);
            } else if (!isLying()) {
                setLying(true);
            }
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            return world.isAirBlock(x, y + 1, z) && canLieOn(world, x, y, z);
        }
    }

    /** CatSitOnBlockGoal: a tame cat sits on a shut chest, a lit furnace or a bed's foot within 8. */
    private final class CatSitOnBlockGoal extends Goals.MoveToBlock {

        CatSitOnBlockGoal() {
            super(EntityCat.this.ai, WALK_SPEED_MOD, 8);
        }

        @Override
        public boolean canUse() {
            return isTamed() && !isOrderedToSit() && super.canUse();
        }

        @Override
        public void start() {
            super.start();
            setInSittingPose(false);
        }

        @Override
        public void stop() {
            super.stop();
            setInSittingPose(false);
        }

        @Override
        public void tick() {
            super.tick();
            setInSittingPose(isReachedTarget());
        }

        /** Of cats_can_sit_on (1.7.10's lit furnace is a block of its own): a chest none has open, a lit furnace. */
        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            if (!world.isAirBlock(x, y + 1, z)) {
                return false;
            }
            Block b = world.getBlock(x, y, z);
            if (b == Blocks.lit_furnace) {
                return ModBlocks.isAnyBlock(data().sit_on, world, x, y, z)
                    || data().sit_on.contains("minecraft:furnace:0");
            }
            if (!ModBlocks.isAnyBlock(data().sit_on, world, x, y, z)) {
                return false;
            }
            if (b == Blocks.chest) {
                TileEntity te = world.getTileEntity(x, y, z);
                return te instanceof TileEntityChest && ((TileEntityChest) te).numPlayersUsing < 1;
            }
            if (b == Blocks.furnace) {
                return false;
            }
            if (b instanceof BlockBed) {
                return !BlockBed.isBlockHeadOfBed(world.getBlockMetadata(x, y, z));
            }
            return true;
        }
    }
}
