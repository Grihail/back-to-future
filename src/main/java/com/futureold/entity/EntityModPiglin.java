package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.Crossbows;
import com.futureold.item.ItemCrossbow;
import com.futureold.item.ItemSpear;

/** Base piglin: picks up loot, opens doors, avoids fire, zombifies after 15 s outside the Nether. */
public abstract class EntityModPiglin extends EntityModMonster implements BrainMob, Behaviors.MeleeMob,
    Behaviors.NonMeleeWeaponUser, Behaviors.CrossbowMob, Sensor.ItemWanter, Behaviors.Rider, OffhandMob {

    private static final int DATA_IMMUNE_TO_ZOMBIFICATION = 20;
    protected static final int DATA_BABY = 21;
    private static final int DATA_CHARGING_CROSSBOW = 22;
    private static final int DATA_DANCING = 23;
    private static final int DATA_OFFHAND = 24;
    public static final int CONVERSION_TIME = 300;

    protected int timeInOverworld;
    private float offhandDropChance = 0.085F;

    protected EntityModPiglin(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        setCanPickUpLoot(true);
        this.ai.navigation.setCanOpenDoors(true);
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.experienceValue = 5;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_IMMUNE_TO_ZOMBIFICATION, (byte) 0);
        this.dataWatcher.addObject(DATA_BABY, (byte) 0);
        this.dataWatcher.addObject(DATA_CHARGING_CROSSBOW, (byte) 0);
        this.dataWatcher.addObject(DATA_DANCING, (byte) 0);
        this.dataWatcher.addObjectByDataType(DATA_OFFHAND, 5);
    }

    /** Monster.createMonsterAttributes (follow range 16, attack damage). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16.0D);
    }

    /** Not undead (1.7.10's EntityMob of the mod is). */
    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEFINED;
    }

    @Override
    public float getEyeHeight() {
        return 1.79F;
    }

    public abstract Brain<? extends EntityModPiglin> piglinBrain();

    @Override
    public Brain<?> getBrain() {
        return piglinBrain();
    }

    /** The brain's attack target (Mob.getTarget of a brain mob). */
    @Override
    public EntityLivingBase getAttackTarget() {
        return piglinBrain() == null ? null
            : piglinBrain().getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    /** canHunt: whether it hunts hoglins. */
    public abstract boolean canHunt();

    public boolean isBaby() {
        return false;
    }

    public boolean isAdult() {
        return !isBaby();
    }

    @Override
    public boolean isChild() {
        return isBaby();
    }

    public abstract PiglinArmPose getArmPose();

    /** 26.3's PiglinArmPose. */
    public enum PiglinArmPose {
        ATTACKING_WITH_MELEE_WEAPON, CROSSBOW_HOLD, CROSSBOW_CHARGE, ADMIRING_ITEM, DANCING, DEFAULT
    }

    // ------------------------------------------------------------------ the off hand

    @Override
    public ItemStack getOffhand() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_OFFHAND);
    }

    @Override
    public void setOffhand(ItemStack stack) {
        this.dataWatcher.updateObject(DATA_OFFHAND, stack);
    }

    /** setItemSlotAndDropWhenKilled(OFFHAND): held, and dropped whole when it dies. */
    protected void setOffhandAndDropWhenKilled(ItemStack stack) {
        setOffhand(stack);
        this.offhandDropChance = 2.0F;
    }

    /** setItemSlotAndDropWhenKilled(MAINHAND). */
    protected void setMainHandAndDropWhenKilled(ItemStack stack) {
        setCurrentItemOrArmor(0, stack);
        setEquipmentDropChance(0, 2.0F);
    }

    /** LivingEntity.isHolding of either hand. */
    public boolean isHolding(java.util.function.Predicate<ItemStack> test) {
        ItemStack main = getHeldItem();
        ItemStack off = getOffhand();
        return main != null && test.test(main) || off != null && test.test(off);
    }

    /** Mob.dropCustomDeathLoot of the off hand: by its chance (a whole one surely), as 1.7.10's other slots. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        ItemStack off = getOffhand();
        if (off == null || com.futureold.item.ModEnchantments.vanishes(off)) {
            return;
        }
        boolean whole = this.offhandDropChance > 1.0F;
        if ((recentlyHit || whole) && this.rand.nextFloat() - looting * 0.01F < this.offhandDropChance) {
            ItemStack drop = off.copy();
            if (!whole && drop.isItemStackDamageable()) {
                int max = Math.max(drop.getMaxDamage() - 25, 1);
                int dmg = drop.getMaxDamage() - this.rand.nextInt(this.rand.nextInt(max) + 1);
                drop.setItemDamage(MathHelper.clamp_int(dmg, 1, max));
            }
            entityDropItem(drop, 0.0F);
        }
        setOffhand(null);
    }

    // ------------------------------------------------------------------ weapons

    /** isHoldingMeleeWeapon: the main hand's item has a Tool (swords, tools, hoes, shears; not a spear). */
    protected boolean isHoldingMeleeWeapon() {
        ItemStack held = getHeldItem();
        return held != null && (held.getItem() instanceof ItemSword || held.getItem() instanceof ItemTool
            || held.getItem() instanceof ItemHoe
            || held.getItem() instanceof ItemShears);
    }

    /** canUseNonMeleeWeapon: Mob's none (the piglin's: crossbows and spears). */
    public boolean canUseNonMeleeWeapon(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isHoldingUsableNonMeleeWeapon() {
        return isHolding(this::canUseNonMeleeWeapon);
    }

    @Override
    public boolean usesProjectileWeaponInMainHand() {
        ItemStack held = getHeldItem();
        return held != null && held.getItem() instanceof ItemCrossbow && canUseNonMeleeWeapon(held);
    }

    @Override
    public boolean isHoldingCrossbow() {
        return isHolding(s -> s.getItem() instanceof ItemCrossbow);
    }

    public boolean isChargingCrossbow() {
        return this.dataWatcher.getWatchableObjectByte(DATA_CHARGING_CROSSBOW) != 0;
    }

    @Override
    public void setChargingCrossbow(boolean charging) {
        this.dataWatcher.updateObject(DATA_CHARGING_CROSSBOW, (byte) (charging ? 1 : 0));
    }

    public boolean isDancing() {
        return this.dataWatcher.getWatchableObjectByte(DATA_DANCING) != 0;
    }

    public void setDancing(boolean dancing) {
        this.dataWatcher.updateObject(DATA_DANCING, (byte) (dancing ? 1 : 0));
    }

    @Override
    public void startUsingCrossbow() {
        startUsingItem();
    }

    @Override
    public ItemStack getUseItem() {
        return isUsingItem() ? getHeldItem() : null;
    }


    /** CrossbowAttackMob.performCrossbowAttack: its crossbow shoots at the target, then onCrossbowAttackPerformed. */
    protected void performCrossbowAttack(float power) {
        Crossbows.performMobAttack(this, power, getAttackTarget());
        // onCrossbowAttackPerformed: noActionTime = 0
        this.entityAge = 0;
    }

    @Override
    public void performRangedAttack(EntityLivingBase target, float power) {}

    @Override
    protected boolean useTickBeforeAi() {
        return true;
    }

    /** The item use of a crossbow (LivingEntity.updateUsingItem: its onUseTick with the ticks left) besides a spear's. */
    @Override
    protected void tickUse(ItemStack held, int ticksUsed) {
        if (held.getItem() instanceof ItemCrossbow) {
            ((ItemCrossbow) held.getItem()).onUseTick(this.worldObj, this, held, 72000 - ticksUsed);
        }
    }

    // ------------------------------------------------------------------ fighting

    /** Mob.doHurtTarget (MeleeAttack's hit): the swing is MeleeAttack's own. */
    @Override
    public boolean doHurtTarget(Entity target) {
        return attackEntityAsMob(target);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote && source.getEntity() instanceof EntityLivingBase) {
            wasHurtBy((EntityLivingBase) source.getEntity());
        }
        return hurt;
    }

    /** hurtServer's PiglinAi.wasHurtBy (PiglinBruteAi's). */
    protected abstract void wasHurtBy(EntityLivingBase attacker);

    // ------------------------------------------------------------------ riding

    /** EntityType.passengerAttachments: 2.0125 up. */
    @Override
    public double getMountedYOffset() {
        return 2.0125D;
    }

    /** EntityType.ridingOffset: 0.7 into its vehicle. */
    @Override
    public double getYOffset() {
        return -0.7D;
    }

    @Override
    public void startRiding(Entity vehicle) {
        if (vehicle.riddenByEntity == null) {
            mountEntity(vehicle);
        }
    }

    // ------------------------------------------------------------------ turning into a zombified piglin

    public void setImmuneToZombification(boolean immune) {
        this.dataWatcher.updateObject(DATA_IMMUNE_TO_ZOMBIFICATION, (byte) (immune ? 1 : 0));
    }

    protected boolean isImmuneToZombification() {
        return this.dataWatcher.getWatchableObjectByte(DATA_IMMUNE_TO_ZOMBIFICATION) != 0;
    }

    /** isConverting: not immune and in a world where piglins zombify (all but the Nether). */
    public boolean isConverting() {
        return !isImmuneToZombification() && !this.worldObj.provider.isHellWorld;
    }

    /** customServerAiStep: out of the Nether more than 300 ticks, it turns. */
    @Override
    protected void customServerAiStep() {
        if (isConverting()) {
            this.timeInOverworld++;
        } else {
            this.timeInOverworld = 0;
        }
        if (this.timeInOverworld > CONVERSION_TIME) {
            if (this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL) {
                makeSound(convertedSound());
            }
            finishConversion();
        }
    }

    protected abstract String convertedSound();

    /** Turns into a zombie pigman with 10 s of nausea; the off-hand item drops. */
    protected void finishConversion() {
        // EntityType.create: no zombified piglin in peaceful (not allowed there): it stays, shaking
        if (this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
            return;
        }
        ItemStack off = getOffhand();
        if (off != null) {
            entityDropItem(off, 0.0F);
            setOffhand(null);
        }
        EntityPigZombie zombified = new EntityPigZombie(this.worldObj);
        boolean canPickUp = canPickUpLoot();
        Conversion.single(this, zombified, true);
        zombified.setCanPickUpLoot(canPickUp);
        zombified.addPotionEffect(new PotionEffect(Potion.confusion.id, 200, 0));
    }

    // ------------------------------------------------------------------ sounds

    static String sound(String mob, String event) {
        return FutureOld.MOD_ID + ":entity." + mob + "." + event;
    }

    /** makeSound: at its volume and voice pitch. */
    void makeSound(String sound) {
        if (sound != null) {
            playSound(sound, getSoundVolume(), getSoundPitch());
        }
    }

    /** playAmbientSound: only while idle. */
    @Override
    public void playLivingSound() {
        if (PiglinAi.isIdle(this)) {
            super.playLivingSound();
        }
    }

    @Override
    protected String getSwimSound() {
        return "game.hostile.swim";
    }

    @Override
    protected String getSplashSound() {
        return "game.hostile.swim.splash";
    }

    // ------------------------------------------------------------------ picking up

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return canHoldItem(stack);
    }

    /** Mob.pickUpItem by its own way (Piglin.pickUpItem), else Mob's. */
    @Override
    public boolean pickUpItem(EntityItem item) {
        return false;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsImmuneToZombification", isImmuneToZombification());
        tag.setInteger("TimeInOverworld", this.timeInOverworld);
        ItemStack off = getOffhand();
        if (off != null) {
            tag.setTag("Offhand", off.writeToNBT(new NBTTagCompound()));
        }
        tag.setFloat("OffhandDropChance", this.offhandDropChance);
        tag.setTag("Brain", piglinBrain().save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setCanPickUpLoot(!tag.hasKey("CanPickUpLoot") || tag.getBoolean("CanPickUpLoot"));
        setImmuneToZombification(tag.getBoolean("IsImmuneToZombification"));
        this.timeInOverworld = tag.getInteger("TimeInOverworld");
        setOffhand(tag.hasKey("Offhand", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Offhand")) : null);
        if (tag.hasKey("OffhandDropChance")) {
            this.offhandDropChance = tag.getFloat("OffhandDropChance");
        }
        piglinBrain().load(tag.getCompoundTag("Brain"));
    }

    /** A spear in the hand (KINETIC_WEAPON). */
    static boolean isSpear(ItemStack s) {
        return s != null && s.getItem() instanceof ItemSpear;
    }
}
