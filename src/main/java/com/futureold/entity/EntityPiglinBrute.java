package com.futureold.entity;

import java.util.Arrays;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Piglin brute: strong guard with a golden axe that never barters or hunts. */
public class EntityPiglinBrute extends EntityModPiglin {

    private final Brain<EntityPiglinBrute> brain;

    public EntityPiglinBrute(World world) {
        super(world);
        this.experienceValue = 20;
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityPiglinBrute>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Players<>(),
                new Sensor.NearestItems<>(),
                new Sensor.HurtBy<>(),
                new PiglinAi.BruteSpecificSensor()));
        this.brain.registerMemories(Memory.NEAREST_VISIBLE_ADULT_PIGLINS);
        PiglinAi.addBruteActivities(this.brain);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityPiglinBrute.class, "piglin_brute", 51, mod, 128, 3, true);
    }

    static String sound(String event) {
        return sound("piglin_brute", event);
    }

    @Override
    public Brain<EntityPiglinBrute> piglinBrain() {
        return this.brain;
    }

    /** createAttributes: health 50, speed 0.35, attack 7, follow range 12. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(50.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.35D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(7.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(12.0D);
    }

    @Override
    public boolean canHunt() {
        return false;
    }

    /** wantsToPickUp: a golden axe only (then Mob's rules). */
    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return stack != null && stack.getItem() == Items.golden_axe;
    }

    @Override
    public PiglinArmPose getArmPose() {
        return isAggressive() && isHoldingMeleeWeapon() ? PiglinArmPose.ATTACKING_WITH_MELEE_WEAPON
            : PiglinArmPose.DEFAULT;
    }

    /** customServerAiStep: the brain, the activity and its sound, then AbstractPiglin's turning. */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        PiglinAi.updateBruteActivity(this);
        PiglinAi.maybePlayBruteActivitySound(this);
        super.customServerAiStep();
    }

    /** notInPeaceful (EntityMob removes it). */
    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
            setDead();
            return;
        }
        super.onUpdate();
    }

    @Override
    protected void wasHurtBy(EntityLivingBase attacker) {
        if (!(attacker instanceof EntityModPiglin)) {
            PiglinAi.maybeRetaliate(this, attacker);
        }
    }

    /** finalizeSpawn: home here, a golden axe; Mob's follow range bonus. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        Monsters.followRangeBonus(this);
        PiglinAi.initBruteMemories(this);
        setCurrentItemOrArmor(0, new ItemStack(Items.golden_axe));
        return groupData;
    }

    /** It spawns only with structures (no spawn placement of its own in 26.3): Mob's obstruction test. */
    @Override
    public boolean getCanSpawnHere() {
        return this.worldObj.checkNoEntityCollision(this.boundingBox)
            && this.worldObj.getCollidingBoundingBoxes(this, this.boundingBox)
                .isEmpty()
            && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    @Override
    protected boolean needsSkyToSpawn() {
        return false;
    }

    // ------------------------------------------------------------------ sounds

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
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {
        playSound(sound("step"), 0.15F, 1.0F);
    }

    @Override
    protected String convertedSound() {
        return sound("converted_to_zombified");
    }
}
