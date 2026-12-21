package com.futureold.entity;

import java.util.Random;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MonsterGoals;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.PathType;
import com.futureold.item.ItemWindCharge;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Frostbite: a snow zombie that throws ice balls from range and freezes with its melee hit. */
public class EntityFrostbite extends EntityModZombie implements Goals.RangedAttacker {

    /** RangedZombie.isRanged: its ranged goal is running. */
    private boolean isRanged;

    public EntityFrostbite(World world) {
        super(world);
        this.ai.setPathfindingMalus(PathType.POWDER_SNOW, 0.0F);
        this.ai.setPathfindingMalus(PathType.ON_TOP_OF_POWDER_SNOW, 0.0F);
    }

    /** 26.4's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityFrostbite.class, "frostbite", 76, mod, 128, 3, true);
    }

    /** addBehaviourGoals. */
    @Override
    protected void addBehaviourGoals() {
        this.ai.goalSelector.addGoal(
            1,
            new RangedAttack(this, 1.0D, this::getRangedAttackIntervalMin, this::getRangedAttackIntervalMax, 16.0F));
        this.ai.goalSelector.addGoal(2, new MonsterGoals.ZombieAttack(this.ai, 1.0D, false, 30));
        this.ai.goalSelector.addGoal(3, new Goals.RandomStroll(this.ai, 1.0D));
        this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai).setAlertOthers());
        this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityVillager.class, false));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityIronGolem.class, true));
        this.ai.targetSelector
            .addGoal(5, new Goals.NearestAttackableTarget(this.ai, EntityTurtle.class, 10, true, EntityTurtle.BABY_ON_LAND));
    }

    /** createAttributes: the zombie's, 24 health, speed 0.21. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(24.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.21D);
    }

    @Override
    protected boolean burnsInDaylight() {
        return true;
    }

    @Override
    protected EntityModZombie createSameKind() {
        return new EntityFrostbite(this.worldObj);
    }

    /** convertsToWhenDrowning: a zombie (1.7.10's). */
    @Override
    protected EntityLiving createDrowned() {
        return new EntityZombie(this.worldObj);
    }

    /** getConversionSound: level event 1057 (volume 2, pitch 0.9 to 1). */
    @Override
    protected void playConversionSound() {
        playSoundAt(this, "entity.frostbite.converted_to_zombie", this.rand.nextFloat() * 0.1F + 0.9F);
    }

    @Override
    protected boolean convertsWhenFreezing() {
        return false;
    }

    // ------------------------------------------------------------------ fighting

    /** The ice ball (getRangedWeaponType). */
    private static boolean isIceBall(ItemStack stack) {
        return ModItems.is(stack, "ice_ball");
    }

    /** doHurtTarget: a hit freezes a living target 60 ticks. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        boolean result = super.attackEntityAsMob(target);
        if (result && target instanceof EntityLivingBase && PotionEffects26.FREEZING != null) {
            ((EntityLivingBase) target).addPotionEffect(new PotionEffect(PotionEffects26.FREEZING.id, 60));
        }
        return result;
    }

    /** getRangedAttackIntervalMin: 20 ticks (easy 60, hard 15). */
    private int getRangedAttackIntervalMin() {
        switch (this.worldObj.difficultySetting) {
            case EASY:
                return 60;
            case HARD:
                return 15;
            default:
                return 20;
        }
    }

    /** getRangedAttackIntervalMax: 40 ticks (easy 60, hard 30). */
    private int getRangedAttackIntervalMax() {
        switch (this.worldObj.difficultySetting) {
            case EASY:
                return 60;
            case HARD:
                return 30;
            default:
                return 40;
        }
    }

    /** Throws an ice ball at the target and swings. */
    @Override
    public void performRangedAttack(EntityLivingBase target, float power) {
        EntityIceBall ball = new EntityIceBall(this.worldObj, this);
        double xd = target.posX - this.posX;
        double yd = target.boundingBox.minY + target.height / 3.0D - ball.posY;
        double zd = target.posZ - this.posZ;
        double distanceToTarget = Math.sqrt(xd * xd + zd * zd);
        ItemWindCharge.shoot(
            ball,
            xd,
            yd + distanceToTarget * 0.12D,
            zd,
            1.6F,
            14 - this.worldObj.difficultySetting.getDifficultyId() * 4);
        this.worldObj.spawnEntityInWorld(ball);
        playSound(
            FutureOld.MOD_ID + ":entity.frostbite.throw",
            1.0F,
            0.4F / (this.rand.nextFloat() * 0.4F + 0.8F));
        swingItem();
    }

    /** Whether to throw: ice ball in hand, target within 16 and far enough or unreachable. */
    boolean shouldDoRangedAttack() {
        if (!isIceBall(getHeldItem())) {
            return false;
        }
        EntityLivingBase target = this.ai.getTarget();
        if (target == null || !target.isEntityAlive()) {
            return false;
        }
        double distSqr = getDistanceSq(target.posX, target.posY, target.posZ);
        if (distSqr > 16.0D * 16.0D) {
            return false;
        }
        float rangeThreshold = this.isRanged ? 9.0F : 25.0F;
        if (distSqr >= rangeThreshold) {
            return true;
        }
        if (Goals.isWithinMeleeAttackRange(this, target)) {
            return false;
        }
        Path path = this.ai.navigation.getPath() != null ? this.ai.navigation.getPath()
            : this.ai.navigation.createPath(target, 0);
        if (path == null) {
            return false;
        }
        ChunkCoordinates end = path.getTarget();
        return end != null && end.posX == MathHelper.floor_double(target.posX)
            && end.posY == MathHelper.floor_double(target.posY)
            && end.posZ == MathHelper.floor_double(target.posZ)
            && !path.canReach();
    }

    /** Ranged attack goal that throws while it should and stays aggressive. */
    static final class RangedAttack extends Goals.RangedAttack {

        private final EntityFrostbite zombie;

        RangedAttack(EntityFrostbite zombie, double speedModifier, java.util.function.IntSupplier attackIntervalMin,
            java.util.function.IntSupplier attackIntervalMax, float attackRadius) {
            super(zombie.ai, speedModifier, attackIntervalMin, attackIntervalMax, attackRadius);
            this.zombie = zombie;
        }

        @Override
        public boolean canUse() {
            return super.canUse() && this.zombie.shouldDoRangedAttack();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && this.zombie.shouldDoRangedAttack();
        }

        @Override
        public void start() {
            super.start();
            this.zombie.setAggressive(true);
            this.zombie.isRanged = true;
        }

        @Override
        public void stop() {
            super.stop();
            this.zombie.setAggressive(false);
            this.zombie.isRanged = false;
        }

        @Override
        protected boolean stopWhenInRange() {
            return false;
        }
    }

    // ------------------------------------------------------------------ spawning and items

    /** populateDefaultEquipmentSlots: by a quarter an ice ball in its hand (no armor). */
    @Override
    protected void populateDefaultEquipmentSlots() {
        if (this.rand.nextFloat() > 0.75F) {
            ItemStack ball = ModItems.stack("ice_ball", 1);
            if (ball != null) {
                setCurrentItemOrArmor(0, ball);
            }
        }
    }

    /** checkColdVariantSpawnRules: the sky above any powder snow, none needed in spawns_cold_variants_underground. */
    @Override
    protected boolean seesSkyToSpawn() {
        return Monsters.coldVariantSeesSky(this);
    }

    /** getPreferredWeaponType: frostbite_preferred_weapons (the ice ball). */
    @Override
    public boolean isPreferredWeapon(ItemStack stack) {
        return stack != null && isIceBall(stack);
    }

    @Override
    public boolean hasPreferredWeapon() {
        return true;
    }

    // ------------------------------------------------------------------ loot

    /** loot_table/entities/frostbite. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Random r = this.rand;
        int flesh = r.nextInt(3) + Math.round(looting * r.nextFloat());
        if (flesh > 0) {
            dropItem(Items.rotten_flesh, flesh);
        }
        int balls = r.nextInt(4) + Math.round(looting * r.nextFloat());
        ItemStack ball = balls > 0 ? ModItems.stack("ice_ball", balls) : null;
        if (ball != null) {
            entityDropItem(ball, 0.0F);
        }
    }

    @Override
    protected void dropRareDrop(int superRare) {}

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.frostbite.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.frostbite.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.frostbite.death";
    }

    @Override
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.frostbite.step";
    }
}
