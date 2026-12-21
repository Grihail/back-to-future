package com.futureold.entity;

import java.util.Arrays;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ItemCrossbow;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Piglin: gold-loving mob run by PiglinAi, with crossbow or golden sword and an inventory. */
public class EntityPiglin extends EntityModPiglin {

    private static final UUID SPEED_MODIFIER_BABY_ID = UUID.fromString("766bfa64-11f3-11ea-8d71-362b9e155667");
    private static final float PROBABILITY_OF_SPAWNING_AS_BABY = 0.2F;
    private static final float CHANCE_OF_WEARING_EACH_ARMOUR_ITEM = 0.1F;
    private static final int MAX_PASSENGERS_ON_ONE_HOGLIN = 3;
    private static final int INVENTORY_SIZE = 8;

    private final Brain<EntityPiglin> brain;
    private final ItemStack[] inventory = new ItemStack[INVENTORY_SIZE];
    private boolean cannotHunt;
    /** EntityMob's peaceful removal is skipped after the tick's last step (see setDead). */
    private boolean peacefulCheck;

    public EntityPiglin(World world) {
        super(world);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityPiglin>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Players<>(),
                new Sensor.NearestItems<>(),
                new Sensor.HurtBy<>(),
                new PiglinAi.SpecificSensor()));
        this.brain.registerMemories(
            Memory.UNIVERSAL_ANGER,
            Memory.ATE_RECENTLY,
            Memory.SPEAR_FLEEING_TIME,
            Memory.SPEAR_FLEEING_POSITION,
            Memory.SPEAR_CHARGE_POSITION,
            Memory.SPEAR_ENGAGE_TIME);
        PiglinAi.addActivities(this.brain);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityPiglin.class, "piglin", 50, mod, 128, 3, true);
    }

    static String sound(String event) {
        return sound("piglin", event);
    }

    @Override
    public Brain<EntityPiglin> piglinBrain() {
        return this.brain;
    }

    /** createAttributes: health 16, speed 0.35, attack 5. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.35D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(5.0D);
    }

    // ------------------------------------------------------------------ the baby

    @Override
    public boolean isBaby() {
        return this.dataWatcher.getWatchableObjectByte(DATA_BABY) != 0;
    }

    /** setBaby: its size (BABY_DIMENSIONS) and, on the server, 20% more speed (ADD_MULTIPLIED_BASE). */
    public void setBaby(boolean baby) {
        this.dataWatcher.updateObject(DATA_BABY, (byte) (baby ? 1 : 0));
        if (!this.worldObj.isRemote) {
            IAttributeInstance speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            AttributeModifier old = speed.getModifier(SPEED_MODIFIER_BABY_ID);
            if (old != null) {
                speed.removeModifier(old);
            }
            if (baby) {
                speed.applyModifier(new AttributeModifier(SPEED_MODIFIER_BABY_ID, "baby", 0.2D, 1));
            }
        }
        refreshDimensions();
    }

    private void refreshDimensions() {
        boolean baby = isBaby();
        EntityHoglin.resize(this, baby ? 0.49F : 0.6F, baby ? 0.98F : 1.95F);
    }

    @Override
    public void onUpdate() {
        this.peacefulCheck = false;
        if (this.worldObj.isRemote && (isBaby() ? this.height != 0.98F : this.height != 1.95F)) {
            refreshDimensions();
        }
        super.onUpdate();
    }

    @Override
    public float getEyeHeight() {
        return isBaby() ? 0.78F : 1.79F;
    }

    /** BABY_DIMENSIONS: a baby's riders sit on its head (0.98), it sits 0.1875 into what it rides. */
    @Override
    public double getMountedYOffset() {
        return isBaby() ? 0.98D : super.getMountedYOffset();
    }

    @Override
    public double getYOffset() {
        return isBaby() ? -0.1875D : super.getYOffset();
    }

    /** startRiding: a baby on a hoglin rides the top of its riders, up to the third. */
    @Override
    public void startRiding(Entity vehicle) {
        if (isBaby() && vehicle instanceof EntityHoglin) {
            vehicle = getTopPassenger(vehicle, MAX_PASSENGERS_ON_ONE_HOGLIN);
        }
        super.startRiding(vehicle);
    }

    private static Entity getTopPassenger(Entity vehicle, int counter) {
        return counter != 1 && vehicle.riddenByEntity != null ? getTopPassenger(vehicle.riddenByEntity, counter - 1)
            : vehicle;
    }

    // ------------------------------------------------------------------ peaceful

    /** The last step of EntityLiving's tick (EntityMob's peaceful removal comes right after). */
    @Override
    protected void updateLeashedState() {
        super.updateLeashedState();
        this.peacefulCheck = true;
    }

    /** Not removed by EntityMob in peaceful (the piglin is not notInPeaceful). */
    @Override
    public void setDead() {
        if (this.peacefulCheck && !this.worldObj.isRemote && getHealth() > 0.0F) {
            this.peacefulCheck = false;
            return;
        }
        super.setDead();
    }

    // ------------------------------------------------------------------ hunting

    @Override
    public boolean canHunt() {
        return !this.cannotHunt;
    }

    // ------------------------------------------------------------------ ticks

    /** customServerAiStep: the brain, the activity, then AbstractPiglin's turning. */
    @Override
    protected void customServerAiStep() {
        this.brain.tick(this.worldObj, this);
        PiglinAi.updateActivity(this);
        super.customServerAiStep();
    }

    /** getBaseExperienceReward: its own 5 (no equipment bonus). */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return this.experienceValue;
    }

    @Override
    protected void finishConversion() {
        PiglinAi.cancelAdmiring(this);
        dropInventory();
        super.finishConversion();
    }

    // ------------------------------------------------------------------ weapons and arm poses

    /** canUseNonMeleeWeapon: a crossbow or a kinetic weapon (spear). */
    @Override
    public boolean canUseNonMeleeWeapon(ItemStack stack) {
        return stack.getItem() instanceof ItemCrossbow || isSpear(stack);
    }

    /** getPreferredWeaponType: piglin_preferred_weapons (crossbow, golden spear), none for a baby. */
    @Override
    public boolean isPreferredWeapon(ItemStack stack) {
        if (isBaby() || stack == null) {
            return false;
        }
        ItemStack goldenSpear = ModItems.stack("golden_spear", 1);
        return stack.getItem() instanceof ItemCrossbow || goldenSpear != null && stack.getItem() == goldenSpear.getItem();
    }

    @Override
    public boolean hasPreferredWeapon() {
        return !isBaby();
    }

    /** A loved item or preferred weapon replaces anything else and is not replaced. */
    @Override
    public int prefers(ItemStack stack, ItemStack current) {
        boolean newWanted = PiglinAi.isLovedItem(stack) || isPreferredWeapon(stack);
        boolean currentWanted = PiglinAi.isLovedItem(current) || isPreferredWeapon(current);
        if (newWanted && !currentWanted) {
            return 1;
        }
        return !newWanted && currentWanted ? -1 : 0;
    }

    /** canReplaceCurrentItem of its slot for the item (Mob's, with prefers). */
    boolean canReplaceCurrentItem(ItemStack stack) {
        int slot = net.minecraft.entity.EntityLiving.getArmorPosition(stack);
        ItemStack current = getEquipmentInSlot(slot);
        if (current == null) {
            return true;
        }
        return Monsters.canReplaceCurrentItem(this, this, stack, current, slot);
    }

    @Override
    public PiglinArmPose getArmPose() {
        if (isDancing()) {
            return PiglinArmPose.DANCING;
        }
        if (PiglinAi.isLovedItem(getOffhand())) {
            return PiglinArmPose.ADMIRING_ITEM;
        }
        if (isAggressive() && isHoldingMeleeWeapon()) {
            return PiglinArmPose.ATTACKING_WITH_MELEE_WEAPON;
        }
        if (isChargingCrossbow()) {
            return PiglinArmPose.CROSSBOW_CHARGE;
        }
        ItemStack held = getHeldItem();
        return held != null && held.getItem() instanceof ItemCrossbow && com.futureold.item.Crossbows.isCharged(held)
            ? PiglinArmPose.CROSSBOW_HOLD
            : PiglinArmPose.DEFAULT;
    }

    /** performRangedAttack: performCrossbowAttack at power 1.6. */
    @Override
    public void performRangedAttack(EntityLivingBase target, float power) {
        performCrossbowAttack(com.futureold.item.Crossbows.MOB_ARROW_POWER);
    }

    // ------------------------------------------------------------------ hands

    /** holdInMainHand: dropped whole when killed, and it stays. */
    void holdInMainHand(ItemStack stack) {
        setMainHandAndDropWhenKilled(stack);
        func_110163_bv();
    }

    /** holdInOffHand: dropped whole when killed; it stays unless it is the barter currency. */
    void holdInOffHand(ItemStack stack) {
        setOffhandAndDropWhenKilled(stack);
        if (!PiglinAi.isBarterCurrency(stack)) {
            func_110163_bv();
        }
    }

    /** The off hand's swing (throwing its bartered items): 1.7.10 swings the arm the client sees. */
    void swingOffhand() {
        swingItem();
    }

    // ------------------------------------------------------------------ the inventory (SimpleContainer of 8)

    /** SimpleContainer.addItem: onto stacks of the same item, then into empty slots; what is left over. */
    ItemStack addToInventory(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        ItemStack left = stack.copy();
        for (int i = 0; i < INVENTORY_SIZE && left.stackSize > 0; i++) {
            ItemStack s = this.inventory[i];
            if (s != null && s.isItemEqual(left) && ItemStack.areItemStackTagsEqual(s, left)) {
                int move = Math.min(left.stackSize, Math.min(s.getMaxStackSize(), 64) - s.stackSize);
                if (move > 0) {
                    s.stackSize += move;
                    left.stackSize -= move;
                }
            }
        }
        for (int i = 0; i < INVENTORY_SIZE && left.stackSize > 0; i++) {
            if (this.inventory[i] == null) {
                this.inventory[i] = left.copy();
                left.stackSize = 0;
            }
        }
        return left.stackSize > 0 ? left : null;
    }

    /** SimpleContainer.canAddItem: an empty slot or a stack of the same item with room. */
    boolean canAddToInventory(ItemStack stack) {
        for (ItemStack s : this.inventory) {
            if (s == null || s.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(s, stack)
                && s.stackSize < Math.min(s.getMaxStackSize(), 64)) {
                return true;
            }
        }
        return false;
    }

    /** The inventory's stacks (NEI's preview and tests read it). */
    public ItemStack[] inventory() {
        return this.inventory;
    }

    private void dropInventory() {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (this.inventory[i] != null) {
                entityDropItem(this.inventory[i], 0.0F);
                this.inventory[i] = null;
            }
        }
    }

    /** dropCustomDeathLoot: the equipment (Mob's), then all its inventory. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        dropInventory();
    }

    // ------------------------------------------------------------------ picking up and taking

    /** wantsToPickUp: mob griefing on and able to (Monsters checks those), as PiglinAi.wantsToPickup. */
    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return PiglinAi.wantsToPickup(this, stack);
    }

    @Override
    public boolean pickUpItem(EntityItem item) {
        PiglinAi.pickUpItem(this, item);
        return true;
    }

    /** mobInteract: a player's gold ingot is taken (PiglinAi.mobInteract); the client answers alike. */
    @Override
    public boolean interact(EntityPlayer player) {
        if (super.interact(player)) {
            return true;
        }
        if (this.worldObj.isRemote) {
            return PiglinAi.canAdmire(this, player.getHeldItem()) && getArmPose() != PiglinArmPose.ADMIRING_ITEM;
        }
        return PiglinAi.mobInteract(this, player);
    }

    @Override
    protected void wasHurtBy(EntityLivingBase attacker) {
        PiglinAi.wasHurtBy(this, attacker);
    }

    // ------------------------------------------------------------------ spawning

    /** Spawns as a baby 1 in 5, else an adult with a weapon and maybe golden armor. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        Monsters.followRangeBonus(this);
        if (this.rand.nextFloat() < PROBABILITY_OF_SPAWNING_AS_BABY) {
            setBaby(true);
        } else if (isAdult()) {
            setCurrentItemOrArmor(0, createSpawnWeapon());
        }
        PiglinAi.initMemories(this);
        if (isAdult()) {
            maybeWearArmor(4, new ItemStack(Items.golden_helmet));
            maybeWearArmor(3, new ItemStack(Items.golden_chestplate));
            maybeWearArmor(2, new ItemStack(Items.golden_leggings));
            maybeWearArmor(1, new ItemStack(Items.golden_boots));
        }
        Monsters.enchantEquipment(this);
        return groupData;
    }

    private void maybeWearArmor(int slot, ItemStack stack) {
        if (this.rand.nextFloat() < CHANCE_OF_WEARING_EACH_ARMOUR_ITEM) {
            setCurrentItemOrArmor(slot, stack);
        }
    }

    /** createSpawnWeapon: a crossbow half the time, else a golden sword (a golden spear one time in 10). */
    private ItemStack createSpawnWeapon() {
        if (this.rand.nextFloat() < 0.5F) {
            return ModItems.stack("crossbow", 1);
        }
        if (this.rand.nextInt(10) == 0) {
            ItemStack spear = ModItems.stack("golden_spear", 1);
            if (spear != null) {
                return spear;
            }
        }
        return new ItemStack(Items.golden_sword);
    }

    /** checkPiglinSpawnRules: not on a nether wart block; with Mob's obstruction test. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        String no = EntityHoglin.data().no_spawn_on;
        if (no != null && com.futureold.block.ModBlocks.isAnyBlock(java.util.Collections.singletonList(no), this.worldObj, x, y - 1, z)) {
            return false;
        }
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
        return this.worldObj.isRemote ? null : PiglinAi.getSoundForCurrentActivity(this);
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

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsBaby", isBaby());
        tag.setBoolean("CannotHunt", this.cannotHunt);
        NBTTagList list = new NBTTagList();
        for (ItemStack s : this.inventory) {
            if (s != null) {
                list.appendTag(s.writeToNBT(new NBTTagCompound()));
            }
        }
        tag.setTag("Inventory", list);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setBaby(tag.getBoolean("IsBaby"));
        this.cannotHunt = tag.getBoolean("CannotHunt");
        java.util.Arrays.fill(this.inventory, null);
        NBTTagList list = tag.getTagList("Inventory", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            ItemStack s = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(i));
            if (s != null) {
                addToInventory(s);
            }
        }
    }
}
