package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The hoglin: hostile animal that throws its target, bred with crimson fungus, zombifies outside the Nether. */
public class EntityHoglin extends EntityModAnimal implements IMob, HoglinBase, BrainMob, Behaviors.MeleeMob,
    Conversion.DropChances {

    private static final int DATA_IMMUNE_TO_ZOMBIFICATION = 16;
    public static final int CONVERSION_TIME = 300;
    private static final float ADULT_WIDTH = 1.3964844F, ADULT_HEIGHT = 1.4F;
    private static final float BABY_WIDTH = 0.75F, BABY_HEIGHT = 0.85F;
    /** AgeableMobGroupData(true)'s chance of a baby after a group's first. */
    private static final float GROUP_BABY_SPAWN_CHANCE = 0.05F;

    private final Brain<EntityHoglin> brain;
    private int attackAnimationRemainingTicks;
    private int timeInOverworld;
    private boolean cannotBeHunted;
    /** What killed it (for the loot's furnace_smelt of the killer's weapon). */
    private DamageSource deathSource;

    public EntityHoglin(World world) {
        super(world);
        setSize(ADULT_WIDTH, ADULT_HEIGHT);
        this.experienceValue = 5;
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // Animal's
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityHoglin>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Players<>(),
                new Sensor.Adult<>(),
                new HoglinAi.SpecificSensor()));
        HoglinAi.addActivities(this.brain);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityHoglin.class, "hoglin", 31, mod, 128, 3, true);
    }

    // ------------------------------------------------------------------ the hoglin's data

    public static final class Data {

        /** hoglin_food (references). */
        public List<String> food = Collections.emptyList();
        /** hoglin_repellents: its blocks, and the plants of its potted ones (references). */
        public List<String> repellents = Collections.emptyList();
        public List<String> potted_repellents = Collections.emptyList();
        /** What it likes to walk on (crimson nylium) and what it does not spawn on (the nether wart block). */
        public String nylium;
        public String no_spawn_on;
        /** 1.7.10's biome id -> [weight, min, max] (monsters). */
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = EntityHoglin.class.getResourceAsStream("/assets/futureold/hoglins.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Data>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("hoglins.json", e);
                data = new Data();
            }
        }
        return data;
    }

    // ------------------------------------------------------------------ attributes, size, age

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_IMMUNE_TO_ZOMBIFICATION, (byte) 0);
    }

    /** createAttributes: Monster's (follow range 16), health 40, speed 0.3, knockback resistance 0.6, attack 6. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(40.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3D);
        getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(0.6D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
    }

    /** passengerAttachments: 1.49375 up (a baby's BABY_DIMENSIONS have none: its top, 0.85). */
    @Override
    public double getMountedYOffset() {
        return isChild() ? BABY_HEIGHT : 1.49375D;
    }

    /** BABY_DIMENSIONS: 0.75 by 0.85 (26.3's own, not half of it). */
    @Override
    public void setScaleForAge(boolean child) {
        resize(this, child ? BABY_WIDTH : ADULT_WIDTH, child ? BABY_HEIGHT : ADULT_HEIGHT);
    }

    /** refreshDimensions: the box grown or shrunk about its feet, pushed off what it grew into. */
    static void resize(Entity e, float w, float h) {
        if (w != e.width || h != e.height) {
            float old = e.width;
            e.width = w;
            e.height = h;
            e.boundingBox.minX = e.posX - w / 2.0D;
            e.boundingBox.minZ = e.posZ - w / 2.0D;
            e.boundingBox.maxX = e.boundingBox.minX + w;
            e.boundingBox.maxZ = e.boundingBox.minZ + w;
            e.boundingBox.maxY = e.boundingBox.minY + h;
            if (w > old && e.ticksExisted > 0 && !e.worldObj.isRemote) {
                e.moveEntity(old - w, 0.0D, old - w);
            }
        }
    }

    /** Eyes at 0.85 of its height; a baby's at 0.625. */
    @Override
    public float getEyeHeight() {
        return isChild() ? 0.625F : ADULT_HEIGHT * 0.85F;
    }

    /** AgeableMob.setAge: crossing 0 is ageBoundaryReached. */
    @Override
    public void setGrowingAge(int age) {
        int old = getGrowingAge();
        super.setGrowingAge(age);
        if (old < 0 && age >= 0 || old >= 0 && age < 0) {
            ageBoundaryReached();
        }
    }

    /** ageBoundaryReached: a baby gives 3 experience and hits 0.5, an adult 5 and 6. */
    private void ageBoundaryReached() {
        if (isChild()) {
            this.experienceValue = 3;
            getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(0.5D);
        } else {
            this.experienceValue = 5;
            getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
        }
    }

    public boolean isAdult() {
        return !isChild();
    }

    // ------------------------------------------------------------------ brain

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    Brain<EntityHoglin> hoglinBrain() {
        return this.brain;
    }

    @Override
    public EntityLivingBase getAttackTarget() {
        return this.brain == null ? null
            : this.brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    /** customServerAiStep: the brain, the activity, then the turning (out of the Nether 300 ticks, it turns). */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        HoglinAi.updateActivity(this);
        if (isConverting()) {
            this.timeInOverworld++;
            if (this.timeInOverworld > CONVERSION_TIME) {
                makeSound(sound("converted_to_zombified"));
                finishConversion();
            }
        } else {
            this.timeInOverworld = 0;
        }
    }

    /** aiStep: the attack animation runs down (both sides); notInPeaceful. */
    @Override
    public void onLivingUpdate() {
        if (this.attackAnimationRemainingTicks > 0) {
            this.attackAnimationRemainingTicks--;
        }
        super.onLivingUpdate();
    }

    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
            setDead();
            return;
        }
        super.onUpdate();
    }

    @Override
    public int getAttackAnimationRemainingTicks() {
        return this.attackAnimationRemainingTicks;
    }

    /** getWalkTargetValue: none near a repellent, 10 over crimson nylium, else 0. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        if (HoglinAi.isPosNearNearestRepellent(this, x, y, z)) {
            return -1.0F;
        }
        String nylium = data().nylium;
        return nylium != null && ModBlocks.isAnyBlock(Collections.singletonList(nylium), this.worldObj, x, y - 1, z)
            ? 10.0F
            : 0.0F;
    }

    // ------------------------------------------------------------------ turning into a zoglin

    /** isConverting: not immune and in a world where piglins zombify (all but the Nether). */
    public boolean isConverting() {
        return !isImmuneToZombification() && !this.worldObj.provider.isHellWorld;
    }

    public void setImmuneToZombification(boolean immune) {
        this.dataWatcher.updateObject(DATA_IMMUNE_TO_ZOMBIFICATION, (byte) (immune ? 1 : 0));
    }

    private boolean isImmuneToZombification() {
        return this.dataWatcher.getWatchableObjectByte(DATA_IMMUNE_TO_ZOMBIFICATION) != 0;
    }

    public boolean canBeHunted() {
        return isAdult() && !this.cannotBeHunted;
    }

    /** finishConversion: a zoglin of it (ConversionType.SINGLE, its equipment kept), with 10 s of nausea. */
    private void finishConversion() {
        EntityZoglin zoglin = new EntityZoglin(this.worldObj);
        zoglin.setRecentHit(this.recentlyHit, this.attackingPlayer);
        Conversion.single(this, zoglin, true);
        zoglin.addPotionEffect(new PotionEffect(Potion.confusion.id, 200, 0));
    }

    @Override
    public float dropChance(int slot) {
        return this.equipmentDropChances[slot];
    }

    // ------------------------------------------------------------------ fighting

    /** doHurtTarget: the attack animation (and the client's), its sound, its herd told, the hit and the throw. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) target;
        this.attackAnimationRemainingTicks = ATTACK_ANIMATION_DURATION;
        this.worldObj.setEntityState(this, (byte) 4);
        makeSound(sound("attack"));
        HoglinAi.onHitTarget(this, living);
        return HoglinBase.hurtAndThrowTarget(this, living);
    }

    /** blockedByItem: an adult throws the one whose shield stopped it. */
    @Override
    public void blockedByItem(EntityLivingBase defender) {
        if (isAdult()) {
            HoglinBase.throwTarget(this, defender);
        }
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 4) {
            this.attackAnimationRemainingTicks = ATTACK_ANIMATION_DURATION;
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** hurtServer: its brain learns who hurt it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote && source.getEntity() instanceof EntityLivingBase) {
            HoglinAi.wasHurtBy(this, (EntityLivingBase) source.getEntity());
        }
        return hurt;
    }

    /** canBeLeashed: yes (1.7.10 leashes no IMob). */
    @Override
    public boolean allowLeashing() {
        return !getLeashed();
    }

    // ------------------------------------------------------------------ breeding and food

    /** hoglin_food: crimson fungus. */
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    /** canFallInLove: not while pacified. */
    @Override
    protected boolean canFallInLove() {
        return !HoglinAi.isPacified(this) && super.canFallInLove();
    }

    /** mobInteract: what it took makes it persistent. */
    @Override
    public boolean interact(EntityPlayer player) {
        boolean took = super.interact(player);
        if (took && !this.worldObj.isRemote) {
            func_110163_bv();
        }
        return took;
    }

    /** getBreedOffspring: a persistent baby hoglin. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        EntityHoglin offspring = new EntityHoglin(this.worldObj);
        offspring.func_110163_bv();
        return offspring;
    }

    // ------------------------------------------------------------------ spawning and despawning

    /** finalizeSpawn: a baby one time in 5, then AgeableMob's (after a group's first, one time in 20). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        if (this.worldObj.rand.nextFloat() < PROBABILITY_OF_SPAWNING_AS_BABY) {
            setGrowingAge(-24000);
        }
        groupData = super.onSpawnWithEgg(groupData);
        if (!(groupData instanceof AgeableGroup)) {
            groupData = new AgeableGroup();
        }
        AgeableGroup group = (AgeableGroup) groupData;
        if (group.groupSize > 0 && this.rand.nextFloat() <= GROUP_BABY_SPAWN_CHANCE) {
            setGrowingAge(-24000);
        }
        group.groupSize++;
        return groupData;
    }

    /** AgeableMobGroupData: how many of the group spawned. */
    static final class AgeableGroup implements IEntityLivingData {

        int groupSize;
    }

    /** Spawn rules: not on a nether wart block, plus Mob's own checks. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        String no = data().no_spawn_on;
        if (no != null && ModBlocks.isAnyBlock(Collections.singletonList(no), this.worldObj, x, y - 1, z)) {
            return false;
        }
        return this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox)
            && getWalkTargetValue(x, y, z) >= 0.0F;
    }

    /** removeWhenFarAway: yes, unless leashed or riding (requiresCustomPersistence). */
    @Override
    protected boolean canDespawn() {
        return !getLeashed() && this.ridingEntity == null;
    }

    /** Its category's cap only (MONSTER; 1.7.10 would count an EntityAnimal as a creature too), persistent ones not. */
    @Override
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        if (forSpawnCount && (isNoDespawnRequired() || !canDespawn())) {
            return false;
        }
        return type == EnumCreatureType.monster;
    }

    // ------------------------------------------------------------------ sounds

    static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.hoglin." + event;
    }

    /** makeSound: at its volume and voice pitch. */
    void makeSound(String sound) {
        playSound(sound, getSoundVolume(), getSoundPitch());
    }

    /** getAmbientSound: its activity's (the server's; 1.7.10 plays mob sounds from the server). */
    @Override
    protected String getLivingSound() {
        return this.worldObj.isRemote ? null : HoglinAi.getSoundForCurrentActivity(this);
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
    protected String getSwimSound() {
        return "game.hostile.swim";
    }

    @Override
    protected String getSplashSound() {
        return "game.hostile.swim.splash";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {
        playSound(sound("step"), 0.15F, 1.0F);
    }

    // ------------------------------------------------------------------ death and loot

    /** shouldDropExperience: a baby too (its own 3). */
    @Override
    protected boolean func_146066_aG() {
        return true;
    }

    /** getBaseExperienceReward: its own (not EntityAnimal's 1 to 3). */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return this.experienceValue;
    }

    @Override
    public void onDeath(DamageSource source) {
        this.deathSource = source;
        super.onDeath(source);
    }

    /** Loot: porkchops (cooked if burning) and leather, more with looting; babies drop none. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        if (isChild()) {
            return;
        }
        Entity direct = this.deathSource == null ? null : this.deathSource.getSourceOfDamage();
        boolean cooked = isBurning() || direct instanceof EntityLivingBase
            && EnchantmentHelper.getFireAspectModifier((EntityLivingBase) direct) > 0;
        int pork = 2 + this.rand.nextInt(3) + Math.round(looting * this.rand.nextFloat());
        entityDropItem(new ItemStack(cooked ? Items.cooked_porkchop : Items.porkchop, pork), 0.0F);
        int leather = this.rand.nextInt(2) + Math.round(looting * this.rand.nextFloat());
        if (leather > 0) {
            entityDropItem(new ItemStack(Items.leather, leather), 0.0F);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsImmuneToZombification", isImmuneToZombification());
        tag.setInteger("TimeInOverworld", this.timeInOverworld);
        tag.setBoolean("CannotBeHunted", this.cannotBeHunted);
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setImmuneToZombification(tag.getBoolean("IsImmuneToZombification"));
        this.timeInOverworld = tag.getInteger("TimeInOverworld");
        this.cannotBeHunted = tag.getBoolean("CannotBeHunted");
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
