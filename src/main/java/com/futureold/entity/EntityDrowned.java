package com.futureold.entity;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AmphibiousPathNavigation;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MonsterGoals;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.RandomPos;
import com.futureold.item.ItemSpear;
import com.futureold.item.ItemTrident;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Drowned: water zombie that swims, throws tridents, goes ashore at night and can ride a zombie nautilus. */
public class EntityDrowned extends EntityModZombie implements Goals.RangedAttacker, OffhandMob {

    private static final int DATA_SWIMMING = 20;
    private static final int DATA_OFFHAND = 21;
    /** Drowned.NAUTILUS_SHELL_CHANCE. */
    public static final float NAUTILUS_SHELL_CHANCE = 0.03F;

    private boolean searchingForLand;
    private float swimAmount;
    private float swimAmountO;

    public EntityDrowned(World world) {
        super(world);
        this.stepHeight = 1.0F;
        this.ai.moveControl = new DrownedMoveControl(this);
        this.ai.navigation = new AmphibiousPathNavigation(this.ai);
        this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityDrowned.class, "drowned", 49, mod, 128, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_SWIMMING, (byte) 0);
        this.dataWatcher.addObjectByDataType(DATA_OFFHAND, 5);
    }

    /** addBehaviourGoals. */
    @Override
    protected void addBehaviourGoals() {
        this.ai.goalSelector.addGoal(1, new GoToWater(this, 1.0D));
        this.ai.goalSelector.addGoal(2, new TridentAttack(this, 1.0D, 40, 10.0F));
        this.ai.goalSelector.addGoal(2, new Attack(this, 1.0D, false));
        this.ai.goalSelector.addGoal(5, new GoToBeach(this, 1.0D));
        this.ai.goalSelector.addGoal(6, new SwimUp(this, 1.0D, seaLevel(this.worldObj)));
        this.ai.goalSelector.addGoal(7, new Goals.RandomStroll(this.ai, 1.0D));
        this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai, EntityDrowned.class).setAlertOthers());
        this.ai.targetSelector
            .addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, 10, true, this::okTarget));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityVillager.class, false));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityIronGolem.class, true));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityAxolotl.class, true));
        this.ai.targetSelector
            .addGoal(5, new Goals.NearestAttackableTarget(this.ai, EntityTurtle.class, 10, true, EntityTurtle.BABY_ON_LAND));
    }

    /** Level.getSeaLevel of 1.7.10's worlds (the average ground level less 1: 63 on the surface). */
    static int seaLevel(World world) {
        return world == null ? 63 : world.provider.getAverageGroundLevel() - 1;
    }

    @Override
    protected boolean burnsInDaylight() {
        return true;
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    protected EntityLiving createDrowned() {
        return null;
    }

    @Override
    protected void playConversionSound() {}

    /** 26.4's convertsToWhenFreezing: in powder snow it becomes a zombie (1.7.10's). */
    @Override
    protected EntityLiving createFrozen() {
        return new net.minecraft.entity.monster.EntityZombie(this.worldObj);
    }

    /** 26.4's getFreezingConversionSound: level event 1058 (volume 2, pitch 0.8 to 1.2). */
    @Override
    protected void playFreezingConversionSound() {
        playSoundAt(
            this,
            "entity.drowned.converted_to_zombie",
            (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
    }

    @Override
    protected EntityModZombie createSameKind() {
        return new EntityDrowned(this.worldObj);
    }

    // ------------------------------------------------------------------ targets

    /** okTarget: at night (not bright outside), or a target in water. */
    public boolean okTarget(EntityLivingBase target) {
        return target != null && (!MonsterGoals.isBrightOutside(this.worldObj) || target.isInWater());
    }

    /** wantsToSwim: searching for land, or its target is in water. */
    public boolean wantsToSwim() {
        if (this.searchingForLand) {
            return true;
        }
        EntityLivingBase target = this.ai.getTarget();
        return target != null && target.isInWater();
    }

    public void setSearchingForLand(boolean searchingForLand) {
        this.searchingForLand = searchingForLand;
    }

    public boolean isSearchingForLand() {
        return this.searchingForLand;
    }

    /** Entity.isUnderWater: the eyes in water. */
    private boolean isUnderWater() {
        return isInsideOfMaterial(Material.water);
    }

    /** closeToNextPos: its path's target within 2. */
    boolean closeToNextPos() {
        com.futureold.entity.ai.Path path = this.ai.navigation.getPath();
        if (path != null) {
            ChunkCoordinates pos = path.getTarget();
            if (pos != null && getDistanceSq(pos.posX, pos.posY, pos.posZ) < 4.0D) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ swimming

    public boolean isSwimming() {
        return this.dataWatcher.getWatchableObjectByte(DATA_SWIMMING) != 0;
    }

    /** isVisuallySwimming: swimming, not riding. */
    public boolean isVisuallySwimming() {
        return isSwimming() && this.ridingEntity == null;
    }

    public float getSwimAmount(float partial) {
        return this.swimAmountO + (this.swimAmount - this.swimAmountO) * partial;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        // Drowned.updateSwimming (the server's), LivingEntity.updateSwimAmount
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DATA_SWIMMING, (byte) (isUnderWater() && wantsToSwim() ? 1 : 0));
        }
        this.swimAmountO = this.swimAmount;
        this.swimAmount = isVisuallySwimming() ? Math.min(1.0F, this.swimAmount + 0.09F)
            : Math.max(0.0F, this.swimAmount - 0.09F);
    }

    /** isPushedByFluid: not while swimming. */
    @Override
    public boolean isPushedByWater() {
        return !isSwimming();
    }

    /** travelInWater: under water and wanting to swim, moveRelative 0.01, slowed to 0.9 (the server's). */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (!this.worldObj.isRemote && isInWater() && isUnderWater() && wantsToSwim()) {
            moveFlying(strafe, forward, 0.01F);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.9D;
            this.motionY *= 0.9D;
            this.motionZ *= 0.9D;
            this.prevLimbSwingAmount = this.limbSwingAmount;
            double dx = this.posX - this.prevPosX;
            double dz = this.posZ - this.prevPosZ;
            float moved = MathHelper.sqrt_double(dx * dx + dz * dz) * 4.0F;
            this.limbSwingAmount += (Math.min(moved, 1.0F) - this.limbSwingAmount) * 0.4F;
            this.limbSwing += this.limbSwingAmount;
            return;
        }
        super.moveEntityWithHeading(strafe, forward);
    }

    /** rideTick: the body turned with a mob it rides. */
    @Override
    public void updateRidden() {
        super.updateRidden();
        if (this.ridingEntity instanceof EntityLiving) {
            this.renderYawOffset = ((EntityLiving) this.ridingEntity).renderYawOffset;
        }
    }

    // ------------------------------------------------------------------ the throw

    /** performRangedAttack. */
    @Override
    public void performRangedAttack(EntityLivingBase target, float power) {
        ItemStack held = getHeldItem();
        ItemStack trident = held != null && held.getItem() instanceof ItemTrident ? held : ModItems.stack("trident", 1);
        if (trident == null) {
            return;
        }
        EntityThrownTrident thrown = new EntityThrownTrident(this.worldObj, this, trident);
        double xd = target.posX - this.posX;
        double yd = target.boundingBox.minY + target.height / 3.0D - thrown.posY;
        double zd = target.posZ - this.posZ;
        double distanceToTarget = Math.sqrt(xd * xd + zd * zd);
        thrown.shoot(xd, yd + distanceToTarget * 0.2F, zd, 1.6F, 14 - this.worldObj.difficultySetting.getDifficultyId() * 4);
        this.worldObj.spawnEntityInWorld(thrown);
        playSound(FutureOld.MOD_ID + ":entity.drowned.shoot", 1.0F, 1.0F / (getRNG().nextFloat() * 0.4F + 0.8F));
    }

    // ------------------------------------------------------------------ the off hand

    /** The off hand's item (a nautilus shell from its spawn), or null. */
    @Override
    public ItemStack getOffhand() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_OFFHAND);
    }

    @Override
    public void setOffhand(ItemStack stack) {
        this.dataWatcher.updateObject(DATA_OFFHAND, stack);
    }

    // ------------------------------------------------------------------ spawning

    /** Set for structure spawns so they can ride a zombie nautilus like natural ones. */
    private boolean structureSpawn;

    public void setStructureSpawn() {
        this.structureSpawn = true;
    }

    /** Zombie's spawn, plus 3% nautilus shell in the off hand and sometimes a zombie nautilus mount. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        if (getOffhand() == null && this.rand.nextFloat() < NAUTILUS_SHELL_CHANCE) {
            setOffhand(ModItems.stack("nautilus_shell", 1));
        }
        ItemStack held = getHeldItem();
        if ((this.spawnedNaturally && this.spawnReason == SpawnReason.NATURAL || this.structureSpawn)
            && held != null
            && held.getItem() instanceof ItemTrident
            && this.rand.nextFloat() < 0.5F
            && !isBaby()
            && !isRiver()) {
            EntityZombieNautilus nautilus = new EntityZombieNautilus(this.worldObj);
            if (this.structureSpawn) {
                nautilus.func_110163_bv();
            }
            nautilus.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
            nautilus.onSpawnWithEgg(null);
            this.worldObj.spawnEntityInWorld(nautilus);
            mountEntity(nautilus);
        }
        return groupData;
    }

    /** more_frequent_drowned_spawns (is_river): the rivers, 26.3's of a world "Default (26.3)" or 1.7.10's. */
    private boolean isRiver() {
        String b = com.futureold.advancement.Biomes26.name(
            com.futureold.worldgen.platform.Biomes3D.point(this.worldObj, MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY), MathHelper.floor_double(this.posZ)));
        return "river".equals(b) || "frozen_river".equals(b);
    }

    /** populateDefaultEquipmentSlots: by 10% a trident (10 in 16) or a fishing rod; no armor. */
    @Override
    protected void populateDefaultEquipmentSlots() {
        if (this.rand.nextFloat() > 0.9F) {
            int r = this.rand.nextInt(16);
            ItemStack weapon = r < 10 ? ModItems.stack("trident", 1) : new ItemStack(Items.fishing_rod);
            if (weapon != null) {
                setCurrentItemOrArmor(0, weapon);
            }
        }
    }

    /** Needs water below and darkness; rare in rivers and the deep sea, spawners skip the roll. */
    @Override
    public boolean getCanSpawnHere() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        boolean spawner = !this.spawnedNaturally && this.spawnReason != SpawnReason.REINFORCEMENT;
        if (!isWater(this.worldObj.getBlock(x, y - 1, z)) && !spawner) {
            return false;
        }
        Random random = this.rand;
        boolean canMonsterSpawn = this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL
            && (spawner || Monsters.isDarkEnoughToSpawn(this.worldObj, x, y, z, random))
            && (spawner || isWater(this.worldObj.getBlock(x, y, z)));
        boolean placed;
        if (!canMonsterSpawn || !spawner && this.spawnReason != SpawnReason.REINFORCEMENT) {
            placed = isRiver() ? random.nextInt(15) == 0 && canMonsterSpawn
                : random.nextInt(40) == 0 && y < seaLevel(this.worldObj) - 5 && canMonsterSpawn;
        } else {
            placed = true;
        }
        return placed && this.worldObj.checkNoEntityCollision(this.boundingBox);
    }

    private static boolean isWater(Block b) {
        return b.getMaterial() == Material.water;
    }

    @Override
    protected boolean needsSkyToSpawn() {
        return false;
    }

    // ------------------------------------------------------------------ items

    /** wantsToPickUp: not spears (nor the zombie's glow ink sacs). */
    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return !(stack.getItem() instanceof ItemSpear) && super.wantsToPickUp(stack);
    }

    /** getPreferredWeaponType: drowned_preferred_weapons (the trident). */
    @Override
    public boolean isPreferredWeapon(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemTrident;
    }

    @Override
    public boolean hasPreferredWeapon() {
        return true;
    }

    // ------------------------------------------------------------------ loot

    /** loot_table/entities/drowned. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Random r = this.rand;
        int flesh = r.nextInt(3) + Math.round(looting * r.nextFloat());
        if (flesh > 0) {
            dropItem(Items.rotten_flesh, flesh);
        }
        float chance = looting > 0 ? 0.13F + 0.02F * (looting - 1) : 0.11F;
        if (recentlyHit && r.nextFloat() < chance) {
            ItemStack copper = ModItems.stack("copper_ingot", 1);
            if (copper != null) {
                entityDropItem(copper, 0.0F);
            }
        }
    }

    /** Mob.dropCustomDeathLoot: the off hand's guaranteed drop (whole), then 1.7.10's equipment. */
    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        super.dropEquipment(recentlyHit, looting);
        ItemStack off = getOffhand();
        if (off != null && !com.futureold.item.ModEnchantments.vanishes(off)) {
            entityDropItem(off.copy(), 0.0F);
            setOffhand(null);
        }
    }

    @Override
    protected void dropRareDrop(int superRare) {}

    // ------------------------------------------------------------------ sounds

    private String sound(String event) {
        return FutureOld.MOD_ID + ":entity.drowned." + event + (isInWater() ? "_water" : "");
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
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.drowned.step";
    }

    @Override
    protected String getSwimSound() {
        return FutureOld.MOD_ID + ":entity.drowned.swim";
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        ItemStack off = getOffhand();
        if (off != null) {
            tag.setTag("Offhand", off.writeToNBT(new NBTTagCompound()));
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("Offhand", 10)) {
            setOffhand(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Offhand")));
        }
    }

    // ------------------------------------------------------------------ its goals and move control

    /** DrownedMoveControl. */
    static final class DrownedMoveControl extends MoveControl {

        private final EntityDrowned drowned;

        DrownedMoveControl(EntityDrowned drowned) {
            super(drowned.ai);
            this.drowned = drowned;
        }

        @Override
        public void tick() {
            EntityDrowned d = this.drowned;
            EntityLivingBase target = d.ai.getTarget();
            if (d.wantsToSwim() && d.isInWater()) {
                if (target != null && target.posY > d.posY || d.isSearchingForLand()) {
                    d.motionY += 0.002D;
                }
                if (this.operation != Operation.MOVE_TO || d.ai.navigation.isDone()) {
                    d.ai.setSpeed(0.0F);
                    return;
                }
                double xd = this.wantedX - d.posX;
                double yd = this.wantedY - d.posY;
                double zd = this.wantedZ - d.posZ;
                double dd = Math.sqrt(xd * xd + yd * yd + zd * zd);
                yd /= dd;
                float yRotD = (float) (Math.atan2(zd, xd) * 180.0D / Math.PI) - 90.0F;
                d.rotationYaw = rotlerp(d.rotationYaw, yRotD, 90.0F);
                d.renderYawOffset = d.rotationYaw;
                float targetSpeed = (float) (this.speedModifier * d.ai.movementSpeed());
                float newSpeed = d.ai.getSpeed() + 0.125F * (targetSpeed - d.ai.getSpeed());
                d.ai.setSpeed(newSpeed);
                d.motionX += newSpeed * xd * 0.005D;
                d.motionY += newSpeed * yd * 0.1D;
                d.motionZ += newSpeed * zd * 0.005D;
            } else {
                if (!d.onGround) {
                    d.motionY -= 0.008D;
                }
                super.tick();
            }
        }
    }

    /** DrownedAttackGoal: the zombie's attack, while okTarget. */
    static final class Attack extends MonsterGoals.ZombieAttack {

        private final EntityDrowned drowned;

        Attack(EntityDrowned drowned, double speedModifier, boolean trackTarget) {
            super(drowned.ai, speedModifier, trackTarget);
            this.drowned = drowned;
        }

        @Override
        public boolean canUse() {
            return super.canUse() && this.drowned.okTarget(this.drowned.ai.getTarget());
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && this.drowned.okTarget(this.drowned.ai.getTarget());
        }
    }

    /** DrownedTridentAttackGoal: the ranged attack with a trident in hand, aggressive and using it. */
    static final class TridentAttack extends Goals.RangedAttack {

        private final EntityDrowned drowned;

        TridentAttack(EntityDrowned drowned, double speedModifier, int attackInterval, float attackRadius) {
            super(drowned.ai, speedModifier, attackInterval, attackRadius);
            this.drowned = drowned;
        }

        @Override
        public boolean canUse() {
            ItemStack held = this.drowned.getHeldItem();
            return super.canUse() && held != null && held.getItem() instanceof ItemTrident;
        }

        @Override
        public void start() {
            super.start();
            this.drowned.setAggressive(true);
            this.drowned.startUsingItem();
        }

        @Override
        public void stop() {
            super.stop();
            this.drowned.stopUsingItem();
            this.drowned.setAggressive(false);
        }
    }

    /** DrownedGoToWaterGoal: by day out of water, to a water block within 10 (2 up to 5 down; 10 tries). */
    static final class GoToWater extends Goal {

        private final EntityDrowned mob;
        private final double speedModifier;
        private double wantedX, wantedY, wantedZ;

        GoToWater(EntityDrowned mob, double speedModifier) {
            this.mob = mob;
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            if (!MonsterGoals.isBrightOutside(this.mob.worldObj) || this.mob.isInWater()) {
                return false;
            }
            Vec3 pos = getWaterPos();
            if (pos == null) {
                return false;
            }
            this.wantedX = pos.xCoord;
            this.wantedY = pos.yCoord;
            this.wantedZ = pos.zCoord;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.mob.ai.navigation.isDone();
        }

        @Override
        public void start() {
            this.mob.ai.navigation.moveTo(this.wantedX, this.wantedY, this.wantedZ, this.speedModifier);
        }

        private Vec3 getWaterPos() {
            Random random = this.mob.getRNG();
            int x = MathHelper.floor_double(this.mob.posX);
            int y = MathHelper.floor_double(this.mob.posY);
            int z = MathHelper.floor_double(this.mob.posZ);
            for (int i = 0; i < 10; i++) {
                int px = x + random.nextInt(20) - 10;
                int py = y + 2 - random.nextInt(8);
                int pz = z + random.nextInt(20) - 10;
                Block b = this.mob.worldObj.getBlock(px, py, pz);
                if (b == Blocks.water || b == Blocks.flowing_water) {
                    return Vec3.createVectorHelper(px + 0.5D, py, pz + 0.5D);
                }
            }
            return null;
        }
    }

    /** DrownedGoToBeachGoal: at night in water near the surface, to a block to stand on with two free above (8 by 2). */
    static final class GoToBeach extends Goals.MoveToBlock {

        private final EntityDrowned drowned;

        GoToBeach(EntityDrowned drowned, double speedModifier) {
            super(drowned.ai, speedModifier, 8, 2);
            this.drowned = drowned;
        }

        @Override
        public boolean canUse() {
            return super.canUse() && !MonsterGoals.isBrightOutside(this.drowned.worldObj)
                && this.drowned.isInWater()
                && this.drowned.posY >= seaLevel(this.drowned.worldObj) - 3;
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            return world.isAirBlock(x, y + 1, z) && world.isAirBlock(x, y + 2, z)
                && World.doesBlockHaveSolidTopSurface(world, x, y, z);
        }

        @Override
        public void start() {
            this.drowned.setSearchingForLand(false);
            super.start();
        }
    }

    /** DrownedSwimUpGoal: at night in water 2 below the sea level, up toward it (searching for land). */
    static final class SwimUp extends Goal {

        private final EntityDrowned drowned;
        private final double speedModifier;
        private final int seaLevel;
        private boolean stuck;

        SwimUp(EntityDrowned drowned, double speedModifier, int seaLevel) {
            this.drowned = drowned;
            this.speedModifier = speedModifier;
            this.seaLevel = seaLevel;
        }

        @Override
        public boolean canUse() {
            return !MonsterGoals.isBrightOutside(this.drowned.worldObj) && this.drowned.isInWater()
                && this.drowned.posY < this.seaLevel - 2;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && !this.stuck;
        }

        @Override
        public void tick() {
            if (this.drowned.posY < this.seaLevel - 1
                && (this.drowned.ai.navigation.isDone() || this.drowned.closeToNextPos())) {
                Vec3 nextPos = RandomPos.defaultPosTowards(
                    this.drowned,
                    4,
                    8,
                    Vec3.createVectorHelper(this.drowned.posX, this.seaLevel - 1, this.drowned.posZ),
                    Math.PI / 2.0D);
                if (nextPos == null) {
                    this.stuck = true;
                    return;
                }
                this.drowned.ai.navigation.moveTo(nextPos.xCoord, nextPos.yCoord, nextPos.zCoord, this.speedModifier);
            }
        }

        @Override
        public void start() {
            this.drowned.setSearchingForLand(true);
            this.stuck = false;
        }

        @Override
        public void stop() {
            this.drowned.setSearchingForLand(false);
        }
    }
}
