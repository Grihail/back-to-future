package com.futureold.entity;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MonsterGoals;
import com.futureold.item.ItemSpear;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Base of the mod's skeletons: sun avoidance, bow or melee attack, arrows, loot. */
public abstract class EntityModSkeleton extends EntityModMonster {

    private final MonsterGoals.RangedBowAttack bowGoal;
    private final MonsterGoals.AggressiveMelee meleeGoal;

    protected EntityModSkeleton(World world) {
        super(world);
        setSize(0.6F, 1.99F);
        this.bowGoal = new MonsterGoals.RangedBowAttack(this.ai, 1.0D, 20, 15.0F, EntityModSkeleton::isBow);
        this.meleeGoal = new MonsterGoals.AggressiveMelee(this.ai, 1.2D, false);
        registerGoals();
        reassessWeaponGoal();
    }

    private void registerGoals() {
        this.ai.goalSelector.addGoal(2, new MonsterGoals.RestrictSun(this.ai));
        this.ai.goalSelector.addGoal(3, new MonsterGoals.FleeSun(this.ai, 1.0D));
        this.ai.goalSelector.addGoal(3, new Goals.AvoidEntity(this.ai, EntityWolf.class, 6.0F, 1.0D, 1.2D));
        this.ai.goalSelector.addGoal(5, new Goals.WaterAvoidingRandomStroll(this.ai, 1.0D, 0.001F));
        this.ai.goalSelector.addGoal(6, new Goals.LookAtPlayer(this.ai, 8.0F));
        this.ai.goalSelector.addGoal(6, new Goals.RandomLookAround(this.ai));
        this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai));
        this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityIronGolem.class, true));
        this.ai.targetSelector
            .addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityTurtle.class, 10, true, EntityTurtle.BABY_ON_LAND));
    }

    /** createAttributes: Monster's, speed 0.25. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    @Override
    public float getEyeHeight() {
        return 1.74F;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    static boolean isBow(ItemStack s) {
        return s != null && s.getItem() == Items.bow;
    }

    // ------------------------------------------------------------------ weapons

    /** getHardAttackInterval / getAttackInterval: 20 and 40 ticks between shots. */
    protected int getHardAttackInterval() {
        return 20;
    }

    protected int getAttackInterval() {
        return 40;
    }

    /** reassessWeaponGoal: the bow goal (its interval by the difficulty) with a bow, else the melee one. */
    public void reassessWeaponGoal() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        this.ai.goalSelector.removeGoal(this.meleeGoal);
        this.ai.goalSelector.removeGoal(this.bowGoal);
        if (isBow(getHeldItem())) {
            int min = this.worldObj.difficultySetting != EnumDifficulty.HARD ? getAttackInterval()
                : getHardAttackInterval();
            this.bowGoal.setMinAttackInterval(min);
            this.ai.goalSelector.addGoal(4, this.bowGoal);
        } else {
            this.ai.goalSelector.addGoal(4, this.meleeGoal);
        }
    }

    /** onEquipItem: its hand changed (the weapon goal again). */
    @Override
    public void setCurrentItemOrArmor(int slot, ItemStack stack) {
        super.setCurrentItemOrArmor(slot, stack);
        if (slot == 0 && this.bowGoal != null) {
            reassessWeaponGoal();
        }
    }

    /** performRangedAttack. */
    @Override
    public void performRangedAttack(EntityLivingBase target, float power) {
        ItemStack bow = getHeldItem();
        EntityArrow arrow = new EntityArrow(this.worldObj, this.posX, this.posY + getEyeHeight() - 0.1D, this.posZ);
        arrow.shootingEntity = this;
        arrow.canBePickedUp = 0;
        int difficulty = this.worldObj.difficultySetting.getDifficultyId();
        arrow.setDamage(power * 2.0F + 0.11D * difficulty + 0.57425D * (this.rand.nextDouble() - this.rand.nextDouble()));
        int powerLevel = EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId, bow);
        if (powerLevel > 0) {
            arrow.setDamage(arrow.getDamage() + powerLevel * 0.5D + 0.5D);
        }
        int punch = EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, bow);
        if (punch > 0) {
            arrow.setKnockbackStrength(punch);
        }
        if (EnchantmentHelper.getEnchantmentLevel(Enchantment.flame.effectId, bow) > 0) {
            arrow.setFire(100);
        }
        modifyArrow(arrow);
        double xd = target.posX - this.posX;
        double yd = target.boundingBox.minY + target.height / 3.0D - arrow.posY;
        double zd = target.posZ - this.posZ;
        double distanceToTarget = Math.sqrt(xd * xd + zd * zd);
        arrow.setThrowableHeading(xd, yd + distanceToTarget * 0.2F, zd, 1.6F, 14 - difficulty * 4);
        this.worldObj.spawnEntityInWorld(arrow);
        playSound(com.futureold.FutureOld.MOD_ID + ":entity.skeleton.shoot", 1.0F, 1.0F / (getRNG().nextFloat() * 0.4F + 0.8F));
    }

    /** getArrow's own part (a parched's weakness). */
    protected void modifyArrow(EntityArrow arrow) {}

    // ------------------------------------------------------------------ spawning

    /** On spawn: a bow, its enchantments, the weapon goal, item pickup chance, a Halloween head. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        Monsters.followRangeBonus(this);
        populateDefaultEquipmentSlots();
        Monsters.enchantEquipment(this);
        reassessWeaponGoal();
        setCanPickUpLoot(this.rand.nextFloat() < 0.55F * Monsters.specialMultiplier(this.worldObj, this.posX, this.posZ));
        Monsters.halloween(this);
        return groupData;
    }

    @Override
    protected void populateDefaultEquipmentSlots() {
        super.populateDefaultEquipmentSlots();
        setCurrentItemOrArmor(0, new ItemStack(Items.bow));
    }

    @Override
    public boolean isPreferredWeapon(ItemStack stack) {
        return isBow(stack);
    }

    @Override
    public boolean hasPreferredWeapon() {
        return true;
    }

    /** wantsToPickUp: not spears. */
    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return !(stack.getItem() instanceof ItemSpear) && super.wantsToPickUp(stack);
    }

    @Override
    public void readEntityFromNBT(net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        reassessWeaponGoal();
    }

    /** Skeleton loot: arrows, bones, and a tipped arrow when killed by a player. */
    protected void dropSkeletonLoot(boolean recentlyHit, int looting, int tippedPotionDamage) {
        java.util.Random r = this.rand;
        int arrows = r.nextInt(3) + Math.round(looting * r.nextFloat());
        if (arrows > 0) {
            dropItem(Items.arrow, arrows);
        }
        int bones = r.nextInt(3) + Math.round(looting * r.nextFloat());
        if (bones > 0) {
            dropItem(Items.bone, bones);
        }
        if (recentlyHit) {
            int tipped = Math.min(r.nextInt(2) + Math.round(looting * r.nextFloat()), 1);
            ItemStack s = tipped > 0 ? com.futureold.item.ModItems.stack("tipped_arrow", tipped) : null;
            if (s != null) {
                s.setItemDamage(tippedPotionDamage);
                entityDropItem(s, 0.0F);
            }
        }
    }

    @Override
    protected void dropRareDrop(int superRare) {}

    // ------------------------------------------------------------------ sounds

    /** playStepSound: its step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {
        playSound(getStepSound(), 0.15F, 1.0F);
    }

    protected abstract String getStepSound();

    // ------------------------------------------------------------------ others

    /** Wolves hunt skeletons (Wolf: NearestAttackableTargetGoal of AbstractSkeleton, not seen through walls). */
    public static final class WolfPrey {

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (event.entity instanceof EntityWolf && !event.world.isRemote) {
                EntityWolf wolf = (EntityWolf) event.entity;
                wolf.targetTasks.addTask(
                    5,
                    new net.minecraft.entity.ai.EntityAINearestAttackableTarget(wolf, EntityModSkeleton.class, 0, false));
            }
        }

        /** A creeper killed by a skeleton drops a disc (creeper_drop_music_discs: 13 to wait). */
        @SubscribeEvent
        public void onDrops(LivingDropsEvent event) {
            if (event.entityLiving instanceof EntityCreeper && event.source.getEntity() instanceof EntityModSkeleton) {
                int first = Item.getIdFromItem(Items.record_13);
                int last = Item.getIdFromItem(Items.record_wait);
                Item disc = Item.getItemById(first + event.entityLiving.getRNG()
                    .nextInt(last - first + 1));
                event.drops.add(
                    new net.minecraft.entity.item.EntityItem(
                        event.entityLiving.worldObj,
                        event.entityLiving.posX,
                        event.entityLiving.posY,
                        event.entityLiving.posZ,
                        new ItemStack(disc)));
            }
        }
    }
}
