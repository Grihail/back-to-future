package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;

import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MonsterGoals;
import com.futureold.entity.ai.MoveControl;
import com.futureold.item.ItemSpear;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Base for the mod's humanoid monsters: ported AI, item use, loot pickup and spawn rules. */
public abstract class EntityModMonster extends EntityMob
    implements MonsterGoals.Monster, Monsters.Picker, Conversion.DropChances {

    /** Mob's DATA_MOB_FLAGS_ID (aggressive 4) and LivingEntity's item use (1: the main hand in use). */
    private static final int FLAGS = 16;
    private static final int USING = 19;
    private static final int FLAG_AGGRESSIVE = 4;
    /** 26.3's entity event 2 (a kinetic weapon hit something): the hit feedback of the spear's pose. */
    public static final byte EVENT_KINETIC_HIT = 62;

    protected final MobAi ai;
    private int useTicks;
    /** Client: ticks of item use, and since the last kinetic hit (for the poses). */
    public int clientUseTicks;
    public int ticksSinceKineticHit = Integer.MAX_VALUE / 2;

    protected EntityModMonster(World world) {
        super(world);
        this.experienceValue = 5;
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(FLAGS, (byte) 0);
        this.dataWatcher.addObject(USING, (byte) 0);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    // ------------------------------------------------------------------ flags

    public boolean isAggressive() {
        return (this.dataWatcher.getWatchableObjectByte(FLAGS) & FLAG_AGGRESSIVE) != 0;
    }

    @Override
    public void setAggressive(boolean aggressive) {
        byte b = this.dataWatcher.getWatchableObjectByte(FLAGS);
        this.dataWatcher.updateObject(FLAGS, (byte) (aggressive ? b | FLAG_AGGRESSIVE : b & ~FLAG_AGGRESSIVE));
    }

    @Override
    public boolean isUsingItem() {
        return this.dataWatcher.getWatchableObjectByte(USING) != 0;
    }

    @Override
    public void startUsingItem() {
        ItemStack held = getHeldItem();
        if (held == null || isUsingItem()) {
            return;
        }
        this.useTicks = 0;
        this.dataWatcher.updateObject(USING, (byte) 1);
        if (held.getItem() instanceof ItemSpear) {
            Spears.startMobCharge(this);
        }
    }

    @Override
    public void stopUsingItem() {
        this.useTicks = 0;
        this.dataWatcher.updateObject(USING, (byte) 0);
    }

    /** Gives the item one more use tick (a crossbow loads there), then stops using it. */
    public void releaseUsingItem() {
        ItemStack held = getHeldItem();
        if (!this.worldObj.isRemote && isUsingItem()
            && held != null
            && held.getItem() instanceof com.futureold.item.ItemCrossbow) {
            tickUse(held, this.useTicks);
            this.useTicks++;
        }
        stopUsingItem();
    }

    @Override
    public int getTicksUsingItem() {
        return isUsingItem() ? this.useTicks : 0;
    }

    /** LivingEntity.updatingUsingItem (server): a spear's charge hits each tick of its use. */
    private void tickItemUse() {
        if (!isUsingItem()) {
            return;
        }
        ItemStack held = getHeldItem();
        if (held == null) {
            stopUsingItem();
            return;
        }
        tickUse(held, this.useTicks);
        this.useTicks++;
        if (held.getItem() instanceof ItemSpear
            && Spears.mobCharge(this, held, (ItemSpear) held.getItem(), this.useTicks)) {
            this.worldObj.setEntityState(this, EVENT_KINETIC_HIT);
        }
    }

    /** LivingEntity.updateUsingItem's onUseTick of another item than a spear (the ticks it has been used). */
    protected void tickUse(ItemStack held, int ticksUsed) {}

    /** Whether its item use ticks before its AI (LivingEntity.tick's order; the piglin's crossbow needs it). */
    protected boolean useTickBeforeAi() {
        return false;
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == EVENT_KINETIC_HIT) {
            this.ticksSinceKineticHit = 0;
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ ticks

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(this::customServerAiStep);
        this.isJumping = this.ai.jumping;
    }

    /** Mob.customServerAiStep. */
    protected void customServerAiStep() {}

    /** Mob.aiStep: 1.7.10's looting replaced by 26.3's; the item use. */
    @Override
    public void onLivingUpdate() {
        boolean canPickUp = canPickUpLoot();
        if (!this.worldObj.isRemote && useTickBeforeAi()) {
            tickItemUse();
        }
        setCanPickUpLoot(false);
        super.onLivingUpdate();
        setCanPickUpLoot(canPickUp);
        if (!this.worldObj.isRemote && burnsInDaylight()) {
            burnUndead();
        }
        if (this.worldObj.isRemote) {
            this.clientUseTicks = isUsingItem() ? this.clientUseTicks + 1 : 0;
            this.ticksSinceKineticHit++;
        } else {
            Monsters.pickUpLoot(this, this);
            if (!useTickBeforeAi()) {
                tickItemUse();
            }
        }
    }

    // ------------------------------------------------------------------ the sun

    /** Of burn_in_daylight (the stray, the bogged, the drowned; not the husk nor the parched). */
    protected boolean burnsInDaylight() {
        return false;
    }

    /** Burns in the sun unless a helmet takes the damage. */
    private void burnUndead() {
        if (!isEntityAlive() || !isSunBurnTick()) {
            return;
        }
        ItemStack helmet = getEquipmentInSlot(4);
        if (helmet != null) {
            if (helmet.isItemStackDamageable()) {
                helmet.setItemDamage(helmet.getItemDamageForDisplay() + this.rand.nextInt(2));
                if (helmet.getItemDamageForDisplay() >= helmet.getMaxDamage()) {
                    renderBrokenItemStack(helmet);
                    setCurrentItemOrArmor(4, null);
                }
            }
        } else {
            setFire(8);
        }
    }

    /** True on a tick when the sun may set it on fire. */
    private boolean isSunBurnTick() {
        if (!this.worldObj.isDaytime()) {
            return false;
        }
        float br = getBrightness(1.0F);
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY + getEyeHeight());
        int z = MathHelper.floor_double(this.posZ);
        boolean nonBurnable = isWet() || com.futureold.block.BlockPowderSnow.wasIn(this);
        return br > 0.5F && this.rand.nextFloat() * 30.0F < (br - 0.4F) * 2.0F
            && !nonBurnable
            && this.worldObj.canBlockSeeTheSky(x, y, z);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    /** Monster.getWalkTargetValue: darker is better (0.5 less the brightness). */
    @Override
    public float getBlockPathWeight(int x, int y, int z) {
        return 0.5F - this.worldObj.getLightBrightness(x, y, z);
    }

    // ------------------------------------------------------------------ spawning

    /** Monster.checkMonsterSpawnRules (the sky of a surface monster: its CheckSpawn handler). */
    @Override
    public boolean getCanSpawnHere() {
        return Monsters.monsterSpawnRules(this);
    }

    /** Whether 26.3 spawns it with checkSurfaceMonstersSpawnRules (the sky, for natural spawns). */
    protected boolean needsSkyToSpawn() {
        return true;
    }

    /** The sky check of its natural spawn (canSeeSky at its place; the stray's above powder snow). */
    protected boolean seesSkyToSpawn() {
        return Monsters.seesSky(this);
    }

    /** Whether it is being spawned naturally (the natural spawning's CheckSpawn came first, entity/spawn: EntitySpawnReason.NATURAL). */
    protected boolean spawnedNaturally;

    /** Natural spawns (the CheckSpawn of entity/spawn/NaturalSpawner26) of a surface monster need the sky as well. */
    public static final class SpawnRules {

        @SubscribeEvent
        public void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
            if (event.entityLiving instanceof EntityModMonster) {
                EntityModMonster m = (EntityModMonster) event.entityLiving;
                if (m.needsSkyToSpawn() && !m.seesSkyToSpawn()) {
                    event.setResult(Event.Result.DENY);
                }
                // EntitySpawnReason.NATURAL: only the natural spawning asks this
                m.spawnedNaturally = true;
            }
        }
    }

    // ------------------------------------------------------------------ equipment

    @Override
    public float dropChance(int slot) {
        return this.equipmentDropChances[slot];
    }

    /** Mob.populateDefaultEquipmentSlots: the armor of its tier (1.7.10's, with 26.3's tiers: MixinEntityLiving). */
    protected void populateDefaultEquipmentSlots() {
        addRandomArmor();
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return canHoldItem(stack);
    }

    /** Mob.canHoldItem. */
    public boolean canHoldItem(ItemStack stack) {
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

    /** The mob's weapon attack (1.7.10's EntityMob: the held weapon's damage, its enchantments, knockback, fire). */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        return super.attackEntityAsMob(target);
    }
}
