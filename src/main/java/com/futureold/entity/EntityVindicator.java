package com.futureold.entity;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MonsterGoals;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The vindicator: an axe illager; named Johnny it attacks every living thing, and breaks doors in raids. */
public class EntityVindicator extends EntityModIllager {

    private boolean isJohnny;

    public EntityVindicator(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        this.experienceValue = 5;
        registerRaiderGoals();
        registerGoals();
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityVindicator.class, "vindicator", 57, mod, 128, 3, true);
    }

    private void registerGoals() {
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, new Goals.AvoidEntity(this.ai, EntityCreaking.class, 8.0F, 1.0D, 1.2D));
        this.ai.goalSelector.addGoal(2, new BreakDoorInRaid(this));
        this.ai.goalSelector.addGoal(3, new RaiderOpenDoor(this));
        this.ai.goalSelector.addGoal(4, new HoldGroundAttack(this, 10.0F));
        this.ai.goalSelector.addGoal(5, new MonsterGoals.AggressiveMelee(this.ai, 1.0D, false));
        this.ai.targetSelector.addGoal(
            1,
            new Goals.HurtByTarget(this.ai, EntityModRaider.class, EntityWitch.class).setAlertOthers());
        this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityVillager.class, true));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityIronGolem.class, true));
        this.ai.targetSelector.addGoal(4, new JohnnyAttack(this));
        this.ai.goalSelector.addGoal(8, new Goals.RandomStroll(this.ai, 0.6D));
        this.ai.goalSelector.addGoal(9, new Goals.LookAtPlayer(this.ai, EntityPlayer.class, 3.0F, 1.0F));
        this.ai.goalSelector.addGoal(10, new Goals.LookAtPlayer(this.ai, EntityLiving.class, 8.0F, 0.02F));
    }

    /** createAttributes: Monster's, speed 0.35, follow range 12, health 24, attack 5. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.35D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(24.0D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(5.0D);
    }

    /** customServerAiStep: its paths go through doors only where it is raided. */
    @Override
    protected void customServerAiStep() {
        this.ai.navigation.setCanOpenDoors(
            Raids.isRaided(
                this.worldObj,
                net.minecraft.util.MathHelper.floor_double(this.posX),
                net.minecraft.util.MathHelper.floor_double(this.posY),
                net.minecraft.util.MathHelper.floor_double(this.posZ)));
    }

    /** applyRaidBuffs: an iron axe, by the raid's odds with Sharpness I (II after wave 5: raid/vindicator*). */
    @Override
    public void applyRaidBuffs(int wave, boolean isCaptain) {
        ItemStack axe = new ItemStack(Items.iron_axe);
        if (this.raid != null && this.rand.nextFloat() <= this.raid.getEnchantOdds()) {
            axe.addEnchantment(
                net.minecraft.enchantment.Enchantment.sharpness,
                wave > this.raid.getNumGroups(net.minecraft.world.EnumDifficulty.NORMAL) ? 2 : 1);
        }
        setCurrentItemOrArmor(0, axe);
    }

    /** In a raid on normal and hard, breaks closed doors now and then. */
    static final class BreakDoorInRaid extends MonsterGoals.BreakDoor {

        private final EntityVindicator vindicator;

        BreakDoorInRaid(EntityVindicator vindicator) {
            super(vindicator.ai);
            this.vindicator = vindicator;
            setFlags(MOVE);
        }

        @Override
        protected boolean validDifficulty() {
            net.minecraft.world.EnumDifficulty d = this.vindicator.worldObj.difficultySetting;
            return d == net.minecraft.world.EnumDifficulty.NORMAL || d == net.minecraft.world.EnumDifficulty.HARD;
        }

        @Override
        public boolean canContinueToUse() {
            return this.vindicator.hasActiveRaid() && super.canContinueToUse();
        }

        @Override
        public boolean canUse() {
            return this.vindicator.hasActiveRaid() && this.vindicator.getRNG()
                .nextInt(reducedTickDelay(10)) == 0 && super.canUse();
        }

        @Override
        public void start() {
            super.start();
            this.vindicator.setNoActionTime(0);
        }
    }

    /** getArmPose: aggressive, celebrating, or the arms crossed. */
    @Override
    public ArmPose getArmPose() {
        if (isAggressive()) {
            return ArmPose.ATTACKING;
        }
        return isCelebrating() ? ArmPose.CELEBRATING : ArmPose.CROSSED;
    }

    public boolean isJohnny() {
        return this.isJohnny;
    }

    /** setCustomName: "Johnny" makes it one (another name later does not undo it). */
    @Override
    public void setCustomNameTag(String name) {
        super.setCustomNameTag(name);
        if (!this.isJohnny && "Johnny".equals(name)) {
            this.isJohnny = true;
        }
    }

    // ------------------------------------------------------------------ spawning

    /** Raider spawn setup, then the iron axe outside raids and its enchanting. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        IEntityLivingData data = super.onSpawnWithEgg(groupData);
        this.ai.navigation.setCanOpenDoors(true);
        populateDefaultEquipmentSlots();
        Monsters.enchantEquipment(this);
        return data;
    }

    /** populateDefaultEquipmentSlots: an iron axe, out of a raid (Mob's armor not). */
    @Override
    protected void populateDefaultEquipmentSlots() {
        if (hasNoRaid()) {
            setCurrentItemOrArmor(0, new ItemStack(Items.iron_axe));
        }
    }

    /** Its loot table: killed by a player, 0 to 1 emerald, looting 0 to 1 more a level. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        if (!recentlyHit) {
            return;
        }
        int n = this.rand.nextInt(2);
        if (looting > 0) {
            n += Math.round(this.rand.nextFloat() * looting);
        }
        if (n > 0) {
            dropItem(Items.emerald, n);
        }
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.vindicator." + event;
    }

    @Override
    protected String getLivingSound() {
        return sound("ambient");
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
    public String getCelebrateSound() {
        return sound("celebrate");
    }

    @Override
    protected String getSwimSound() {
        return "game.hostile.swim";
    }

    @Override
    protected String getSplashSound() {
        return "game.hostile.swim.splash";
    }

    // ------------------------------------------------------------------ riding

    /** EntityType.passengerAttachments: 2.0 up. */
    @Override
    public double getMountedYOffset() {
        return 2.0D;
    }

    /** EntityType.ridingOffset: 0.6 into its vehicle. */
    @Override
    public double getYOffset() {
        return -0.6D;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (this.isJohnny) {
            tag.setBoolean("Johnny", true);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.isJohnny = tag.getBoolean("Johnny");
    }

    // ------------------------------------------------------------------ goals

    /** As Johnny, targets the nearest living thing it may attack, except armor stands. */
    private static final class JohnnyAttack extends Goals.NearestAttackableTarget {

        private final EntityVindicator vindicator;

        JohnnyAttack(EntityVindicator mob) {
            super(mob.ai, EntityLivingBase.class, 0, true, t -> !(t instanceof EntityArmorStand));
            this.vindicator = mob;
        }

        @Override
        public boolean canUse() {
            return this.vindicator.isJohnny && super.canUse();
        }

        @Override
        public void start() {
            super.start();
            this.vindicator.entityAge = 0;
        }
    }
}
