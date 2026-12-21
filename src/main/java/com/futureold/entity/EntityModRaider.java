package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.village.Village;
import net.minecraft.village.VillageDoorInfo;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;

import com.futureold.block.OminousBanner;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.Path;
import com.futureold.entity.ai.PathNavigation;
import com.futureold.entity.ai.RandomPos;

import cpw.mods.fml.common.eventhandler.Event;

/** Patrolling and raiding monster: patrols, captains, joining and fighting raids. */
public abstract class EntityModRaider extends EntityModMonster implements Raider {

    private static final int DATA_CELEBRATING = 20;

    /** The EntitySpawnReason of the next onSpawnWithEgg (the patrol's, an event's and a structure's matter here). */
    public enum SpawnReason {
        OTHER, PATROL, EVENT, STRUCTURE
    }

    protected SpawnReason spawnReason = SpawnReason.OTHER;

    /** The reason of the next onSpawnWithEgg (a structure's mob: worldgen/platform/Entities26). */
    public void setSpawnReason(SpawnReason reason) {
        this.spawnReason = reason;
    }

    private int[] patrolTarget;
    private boolean patrolLeader;
    private boolean patrolling;
    private int wave;
    private boolean canJoinRaid;
    protected Raid raid;
    private int ticksOutsideRaid;

    protected EntityModRaider(World world) {
        super(world);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_CELEBRATING, (byte) 0);
    }

    /** PatrollingMonster.registerGoals and Raider.registerGoals. */
    protected void registerRaiderGoals() {
        this.ai.goalSelector.addGoal(4, new LongDistancePatrol(this, 0.7D, 0.595D));
        this.ai.goalSelector.addGoal(1, new ObtainRaidLeaderBanner(this));
        this.ai.goalSelector.addGoal(3, new PathfindToRaid(this));
        this.ai.goalSelector.addGoal(4, new RaiderMoveThroughVillage(this, 1.05F, 1));
        this.ai.goalSelector.addGoal(5, new RaiderCelebration(this));
    }

    // ------------------------------------------------------------------ raids

    /** Raider.hasActiveRaid: in a raid that is active. */
    @Override
    public boolean hasActiveRaid() {
        return this.raid != null && this.raid.isActive();
    }

    /** Raider.getCurrentRaid() == null. */
    public boolean hasNoRaid() {
        return this.raid == null;
    }

    @Override
    public Raid getCurrentRaid() {
        return this.raid;
    }

    @Override
    public void setCurrentRaid(Raid raid) {
        this.raid = raid;
    }

    @Override
    public boolean canJoinRaid() {
        return this.canJoinRaid;
    }

    @Override
    public void setCanJoinRaid(boolean canJoinRaid) {
        this.canJoinRaid = canJoinRaid;
    }

    @Override
    public int getWave() {
        return this.wave;
    }

    @Override
    public void setWave(int wave) {
        this.wave = wave;
    }

    @Override
    public int getTicksOutsideRaid() {
        return this.ticksOutsideRaid;
    }

    @Override
    public void setTicksOutsideRaid(int ticks) {
        this.ticksOutsideRaid = ticks;
    }

    @Override
    public int getNoActionTime() {
        return this.entityAge;
    }

    @Override
    public void setNoActionTime(int ticks) {
        this.entityAge = ticks;
    }

    /** applyRaidBuffs: none (the evoker's, the ravager's); the pillager's and the vindicator's their own. */
    @Override
    public void applyRaidBuffs(int wave, boolean isCaptain) {}

    public boolean isCelebrating() {
        return this.dataWatcher.getWatchableObjectByte(DATA_CELEBRATING) != 0;
    }

    public void setCelebrating(boolean celebrating) {
        this.dataWatcher.updateObject(DATA_CELEBRATING, (byte) (celebrating ? 1 : 0));
    }

    /** Raider.getCelebrateSound. */
    public abstract String getCelebrateSound();

    /** Raider.isCaptain: the ominous banner on its head, and a patrol leader. */
    public boolean isCaptain() {
        return OminousBanner.matches(getEquipmentInSlot(4)) && isPatrolLeader();
    }

    // ------------------------------------------------------------------ patrols

    @Override
    public boolean canBeLeader() {
        return true;
    }

    /** Raider.canJoinPatrol: not in an active raid. */
    public boolean canJoinPatrol() {
        return !hasActiveRaid();
    }

    public void setPatrolTarget(int x, int y, int z) {
        this.patrolTarget = new int[] { x, y, z };
        this.patrolling = true;
    }

    public int[] getPatrolTarget() {
        return this.patrolTarget;
    }

    public boolean hasPatrolTarget() {
        return this.patrolTarget != null;
    }

    @Override
    public void setPatrolLeader(boolean isLeader) {
        this.patrolLeader = isLeader;
        this.patrolling = true;
    }

    @Override
    public boolean isPatrolLeader() {
        return this.patrolLeader;
    }

    /** findPatrolTarget: up to 500 blocks off sideways, at its height. */
    public void findPatrolTarget() {
        this.patrolTarget = new int[] { MathHelper.floor_double(this.posX) - 500 + this.rand.nextInt(1000),
            MathHelper.floor_double(this.posY), MathHelper.floor_double(this.posZ) - 500 + this.rand.nextInt(1000) };
        this.patrolling = true;
    }

    protected boolean isPatrolling() {
        return this.patrolling;
    }

    protected void setPatrolling(boolean value) {
        this.patrolling = value;
    }

    /** Spawns one patrol member here if spawn rules allow; false if not. */
    public static boolean spawnPatrolMember(EntityModRaider mob, World world, int x, int y, int z, boolean isLeader) {
        if (!Monsters.isValidEmptySpawnBlock(world, x, y, z)) {
            return false;
        }
        mob.setLocationAndAngles(x, y, z, 0.0F, 0.0F);
        if (!mob.patrollingSpawnRules()) {
            return false;
        }
        if (isLeader) {
            mob.setPatrolLeader(true);
            mob.findPatrolTarget();
        }
        mob.spawnReason = SpawnReason.PATROL;
        mob.onSpawnWithEgg(null);
        world.spawnEntityInWorld(mob);
        return true;
    }

    // ------------------------------------------------------------------ spawning

    /** Sometimes makes a patrol leader with the ominous banner; patrol members patrol. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        SpawnReason reason = this.spawnReason;
        this.spawnReason = SpawnReason.OTHER;
        if (reason != SpawnReason.PATROL && reason != SpawnReason.EVENT
            && reason != SpawnReason.STRUCTURE
            && this.worldObj.rand.nextFloat() < 0.06F
            && canBeLeader()) {
            this.patrolLeader = true;
        }
        if (isPatrolLeader()) {
            setCurrentItemOrArmor(4, OminousBanner.create());
            setEquipmentDropChance(4, 2.0F);
        }
        if (reason == SpawnReason.PATROL) {
            this.patrolling = true;
        }
        setCanJoinRaid(true);
        Monsters.followRangeBonus(this);
        return groupData;
    }

    /** Spawns only at block light 8 or less. */
    @Override
    public boolean getCanSpawnHere() {
        return patrollingSpawnRules();
    }

    private boolean patrollingSpawnRules() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.boundingBox.minY);
        int z = MathHelper.floor_double(this.posZ);
        if (this.worldObj.getSavedLightValue(EnumSkyBlock.Block, x, y, z) > 8) {
            return false;
        }
        return Monsters.anyLightMonsterSpawnRules(this);
    }

    /** Not a surface monster (checkPatrollingMonsterSpawnRules asks for no sky). */
    @Override
    protected boolean needsSkyToSpawn() {
        return false;
    }

    // ------------------------------------------------------------------ ticks

    /** Idle time grows by 2 a tick regardless of light. */
    @Override
    public void onLivingUpdate() {
        if (!this.worldObj.isRemote && isEntityAlive()) {
            raiderAiStep(this);
        }
        boolean bright = getBrightness(1.0F) > 0.5F;
        super.onLivingUpdate();
        if (!bright) {
            this.entityAge += 2;
        }
    }

    /** Joins the raid where it stands each second; a player or golem target keeps it busy. */
    static void raiderAiStep(Raider raider) {
        EntityLiving mob = raider.raiderMob();
        if (!raider.canJoinRaid()) {
            return;
        }
        Raid current = raider.getCurrentRaid();
        if (current == null) {
            if (mob.worldObj.getTotalWorldTime() % 20L == 0L) {
                Raid nearby = Raids.getRaidAt(
                    mob.worldObj,
                    MathHelper.floor_double(mob.posX),
                    MathHelper.floor_double(mob.posY),
                    MathHelper.floor_double(mob.posZ));
                if (nearby != null && Raids.canJoinRaid(raider)) {
                    nearby.joinRaid(mob.worldObj, nearby.getGroupsSpawned(), raider, null, true);
                }
            }
        } else {
            EntityLivingBase target = mob instanceof com.futureold.entity.ai.AiMob
                ? ((com.futureold.entity.ai.AiMob) mob).ai()
                    .getTarget()
                : mob.getAttackTarget();
            if (target instanceof EntityPlayer || target instanceof EntityIronGolem) {
                raider.setNoActionTime(0);
            }
        }
    }

    /** On death in a raid: the wave loses its leader, the killer becomes a hero, it leaves the raid. */
    static void raiderDie(Raider raider, DamageSource source) {
        EntityLiving mob = raider.raiderMob();
        if (mob.worldObj.isRemote) {
            return;
        }
        Raid raidWhenKilled = raider.getCurrentRaid();
        if (raidWhenKilled != null) {
            if (raider.isPatrolLeader()) {
                raidWhenKilled.removeLeader(raider.getWave());
            }
            Entity killer = source.getEntity();
            if (killer instanceof EntityPlayer) {
                raidWhenKilled.addHeroOfTheVillage(killer);
            }
            raidWhenKilled.removeFromRaid(mob.worldObj, raider, false);
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        raiderDie(this, source);
        super.onDeath(source);
    }

    /** Raider.hurtServer: the raid's bar shows it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (!this.worldObj.isRemote && hasActiveRaid()) {
            this.raid.updateBossbar();
        }
        return hurt;
    }

    /** Raider.requiresCustomPersistence and removeWhenFarAway: not despawned in a raid. */
    @Override
    protected boolean canDespawn() {
        return this.raid == null && super.canDespawn();
    }

    /** In a leaderless raid wave, picking up the ominous banner makes it the leader. */
    @Override
    public boolean pickUpItem(EntityItem entity) {
        ItemStack stack = entity.getEntityItem();
        boolean hasRaidLeader = hasActiveRaid() && this.raid.getLeader(getWave()) != null;
        if (hasActiveRaid() && !hasRaidLeader && OminousBanner.matches(stack)) {
            ItemStack current = getEquipmentInSlot(4);
            if (current != null && Math.max(this.rand.nextFloat() - 0.1F, 0.0F) < dropChance(4)) {
                entityDropItem(current, 0.0F);
            }
            onItemPickup(entity, stack.stackSize);
            setCurrentItemOrArmor(4, stack);
            setEquipmentDropChance(4, 2.0F);
            entity.setDead();
            this.raid.setLeader(getWave(), this);
            setPatrolLeader(true);
            return true;
        }
        return false;
    }

    /** A patroller despawns only beyond 128 blocks of every player. */
    @Override
    protected void despawnEntity() {
        if (!this.patrolling || this.raid != null) {
            super.despawnEntity();
            return;
        }
        if (isNoDespawnRequired()) {
            this.entityAge = 0;
            return;
        }
        if ((this.entityAge & 0x1F) == 0x1F) {
            Event.Result result = ForgeEventFactory.canEntityDespawn(this);
            if (result != Event.Result.DEFAULT) {
                if (result == Event.Result.DENY) {
                    this.entityAge = 0;
                } else {
                    setDead();
                }
                return;
            }
        }
        EntityPlayer player = this.worldObj.getClosestPlayerToEntity(this, -1.0D);
        if (player != null) {
            double d = player.getDistanceSqToEntity(this);
            if (canDespawn() && d > 16384.0D) {
                setDead();
            } else if (d < 1024.0D) {
                this.entityAge = 0;
            }
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (this.patrolTarget != null) {
            tag.setIntArray("patrol_target", this.patrolTarget.clone());
        }
        tag.setBoolean("PatrolLeader", this.patrolLeader);
        tag.setBoolean("Patrolling", this.patrolling);
        tag.setInteger("Wave", this.wave);
        tag.setBoolean("CanJoinRaid", this.canJoinRaid);
        if (this.raid != null && !this.worldObj.isRemote) {
            int id = Raids.get(this.worldObj)
                .getId(this.raid);
            if (id >= 0) {
                tag.setInteger("RaidId", id);
            }
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        int[] target = tag.getIntArray("patrol_target");
        this.patrolTarget = target.length == 3 ? target.clone() : null;
        this.patrolLeader = tag.getBoolean("PatrolLeader");
        this.patrolling = tag.getBoolean("Patrolling");
        this.wave = tag.getInteger("Wave");
        this.canJoinRaid = tag.getBoolean("CanJoinRaid");
        readRaid(this, tag);
    }

    /** Raider.readAdditionalSaveData's raid: back in its raid's wave (health not counted again), a leader leading. */
    static void readRaid(Raider raider, NBTTagCompound tag) {
        EntityLiving mob = raider.raiderMob();
        if (mob.worldObj == null || mob.worldObj.isRemote || !tag.hasKey("RaidId")) {
            return;
        }
        Raid r = Raids.get(mob.worldObj)
            .get(tag.getInteger("RaidId"));
        raider.setCurrentRaid(r);
        if (r != null) {
            r.addWaveMob(mob.worldObj, raider.getWave(), raider, false);
            if (raider.isPatrolLeader()) {
                r.setLeader(raider.getWave(), raider);
            }
        }
    }

    // ------------------------------------------------------------------ goals

    /** Long distance patrol: walks a leader and its companions toward a far target. */
    public static class LongDistancePatrol extends Goal {

        private static final int NAVIGATION_FAILED_COOLDOWN = 200;
        private final EntityModRaider mob;
        private final double speedModifier;
        private final double leaderSpeedModifier;
        private long cooldownUntil = -1L;

        public LongDistancePatrol(EntityModRaider mob, double speedModifier, double leaderSpeedModifier) {
            this.mob = mob;
            this.speedModifier = speedModifier;
            this.leaderSpeedModifier = leaderSpeedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            boolean isOnCooldown = this.mob.worldObj.getTotalWorldTime() < this.cooldownUntil;
            return this.mob.isPatrolling() && this.mob.ai.getTarget() == null
                && this.mob.getControllingPassenger() == null
                && this.mob.hasPatrolTarget()
                && !isOnCooldown;
        }

        @Override
        public void tick() {
            boolean patrolLeader = this.mob.isPatrolLeader();
            PathNavigation navigation = this.mob.ai.navigation;
            if (!navigation.isDone()) {
                return;
            }
            List<EntityModRaider> companions = findPatrolCompanions();
            int[] t = this.mob.getPatrolTarget();
            if (this.mob.isPatrolling() && companions.isEmpty()) {
                this.mob.setPatrolling(false);
            } else if (patrolLeader && closerToCenterThan(t, this.mob, 10.0D)) {
                this.mob.findPatrolTarget();
            } else {
                // Vec3.atBottomCenterOf(target); the way from it to the mob, turned and shortened, from it
                double tx = t[0] + 0.5D, ty = t[1], tz = t[2] + 0.5D;
                double dx = this.mob.posX - tx, dy = this.mob.posY - ty, dz = this.mob.posZ - tz;
                // Vec3.yRot(90.0F): radians
                double cos = Math.cos(90.0F), sin = Math.sin(90.0F);
                double rx = dx * cos + dz * sin, rz = dz * cos - dx * sin;
                double lx = rx * 0.4D + tx, ly = dy * 0.4D + ty, lz = rz * 0.4D + tz;
                // 10 blocks from the mob toward it
                double mx = lx - this.mob.posX, my = ly - this.mob.posY, mz = lz - this.mob.posZ;
                double len = Math.sqrt(mx * mx + my * my + mz * mz);
                if (len < 1.0E-5D) {
                    mx = my = mz = 0.0D;
                } else {
                    mx /= len;
                    my /= len;
                    mz /= len;
                }
                int px = MathHelper.floor_double(mx * 10.0D + this.mob.posX);
                int pz = MathHelper.floor_double(mz * 10.0D + this.mob.posZ);
                int py = Goals.motionBlockingNoLeavesHeight(this.mob.worldObj, px, pz);
                if (!navigation.moveTo(px, py, pz, patrolLeader ? this.leaderSpeedModifier : this.speedModifier)) {
                    moveRandomly();
                    this.cooldownUntil = this.mob.worldObj.getTotalWorldTime() + NAVIGATION_FAILED_COOLDOWN;
                } else if (patrolLeader) {
                    for (EntityModRaider companion : companions) {
                        companion.setPatrolTarget(px, py, pz);
                    }
                }
            }
        }

        /** BlockPos.closerToCenterThan: the block's middle nearer than the distance. */
        private static boolean closerToCenterThan(int[] t, EntityModRaider m, double dist) {
            double dx = t[0] + 0.5D - m.posX, dy = t[1] + 0.5D - m.posY, dz = t[2] + 0.5D - m.posZ;
            return dx * dx + dy * dy + dz * dz < dist * dist;
        }

        @SuppressWarnings("unchecked")
        private List<EntityModRaider> findPatrolCompanions() {
            List<EntityModRaider> out = new ArrayList<>();
            AxisAlignedBB box = this.mob.boundingBox.expand(16.0D, 16.0D, 16.0D);
            for (EntityModRaider r : (List<EntityModRaider>) this.mob.worldObj
                .getEntitiesWithinAABB(EntityModRaider.class, box)) {
                if (r != this.mob && r.canJoinPatrol()) {
                    out.add(r);
                }
            }
            return out;
        }

        private boolean moveRandomly() {
            java.util.Random random = this.mob.getRNG();
            int x = MathHelper.floor_double(this.mob.posX) - 8 + random.nextInt(16);
            int z = MathHelper.floor_double(this.mob.posZ) - 8 + random.nextInt(16);
            int y = Goals.motionBlockingNoLeavesHeight(this.mob.worldObj, x, z);
            return this.mob.ai.navigation.moveTo(x, y, z, this.speedModifier);
        }
    }

    /** Out of a raid: halts, warns nearby raiders, then attacks once the target comes close. */
    public static class HoldGroundAttack extends Goal {

        private final EntityModRaider mob;
        private final float hostileRadiusSqr;

        public HoldGroundAttack(EntityModRaider mob, float hostileRadius) {
            this.mob = mob;
            this.hostileRadiusSqr = hostileRadius * hostileRadius;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase lastHurtByMob = this.mob.getAITarget();
            return this.mob.hasNoRaid() && this.mob.isPatrolling()
                && this.mob.ai.getTarget() != null
                && !this.mob.isAggressive()
                && !(lastHurtByMob instanceof EntityPlayer);
        }

        @Override
        public void start() {
            this.mob.ai.navigation.stop();
            for (EntityModRaider entity : nearbyRaiders()) {
                entity.ai.setTarget(this.mob.ai.getTarget());
            }
        }

        @Override
        public void stop() {
            EntityLivingBase target = this.mob.ai.getTarget();
            if (target != null) {
                for (EntityModRaider entity : nearbyRaiders()) {
                    entity.ai.setTarget(target);
                    entity.setAggressive(true);
                }
                this.mob.setAggressive(true);
            }
        }

        /** shoutTargeting (non-combat, 8 blocks, unseen, invisibility untested) within the box grown by 8. */
        @SuppressWarnings("unchecked")
        private List<EntityModRaider> nearbyRaiders() {
            List<EntityModRaider> out = new ArrayList<>();
            AxisAlignedBB box = this.mob.boundingBox.expand(8.0D, 8.0D, 8.0D);
            for (EntityModRaider r : (List<EntityModRaider>) this.mob.worldObj
                .getEntitiesWithinAABB(EntityModRaider.class, box)) {
                if (Goals.test(this.mob.ai, r, false, 8.0D, false, false, null)) {
                    out.add(r);
                }
            }
            return out;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityLivingBase target = this.mob.ai.getTarget();
            if (target == null) {
                return;
            }
            if (this.mob.getDistanceSqToEntity(target) > this.hostileRadiusSqr) {
                this.mob.ai.lookControl.setLookAt(target, 30.0F, 30.0F);
                if (this.mob.getRNG()
                    .nextInt(50) == 0) {
                    this.mob.playLivingSound();
                }
            } else {
                this.mob.setAggressive(true);
            }
        }
    }

    // ------------------------------------------------------------------ raid goals

    /** The celebrating sound (Raider.makeSound of getCelebrateSound). */
    void makeCelebrateSound() {
        playSound(getCelebrateSound(), getSoundVolume(), getSoundPitch());
    }

    /** Raider.ALLOWED_ITEMS: an ominous banner lying with no pickup delay. */
    static boolean allowedBanner(EntityItem e) {
        return e.delayBeforeCanPickup <= 0 && e.isEntityAlive() && OminousBanner.matches(e.getEntityItem());
    }

    /** Goes for a fallen leader's ominous banner to lead the wave. */
    public static class ObtainRaidLeaderBanner extends Goal {

        private final EntityModRaider mob;
        private java.util.Map<Integer, Long> unreachableBannerCache = new java.util.HashMap<>();
        private Path pathToBanner;
        private EntityItem pursuedBannerItemEntity;

        public ObtainRaidLeaderBanner(EntityModRaider mob) {
            this.mob = mob;
            setFlags(MOVE);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean canUse() {
            if (cannotPickUpBanner()) {
                return false;
            }
            java.util.Map<Integer, Long> tempCache = new java.util.HashMap<>();
            double followRange = this.mob
                .getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.followRange)
                .getAttributeValue();
            long time = this.mob.worldObj.getTotalWorldTime();
            for (EntityItem banner : (List<EntityItem>) this.mob.worldObj
                .getEntitiesWithinAABB(EntityItem.class, this.mob.boundingBox.expand(followRange, 8.0D, followRange))) {
                if (!allowedBanner(banner)) {
                    continue;
                }
                Long until = this.unreachableBannerCache.get(banner.getEntityId());
                if (until != null && time < until) {
                    tempCache.put(banner.getEntityId(), until);
                } else {
                    Path path = this.mob.ai.navigation.createPath(banner, 1);
                    if (path != null && path.canReach()) {
                        this.pathToBanner = path;
                        this.pursuedBannerItemEntity = banner;
                        return true;
                    }
                    tempCache.put(banner.getEntityId(), time + 600L);
                }
            }
            this.unreachableBannerCache = tempCache;
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.pursuedBannerItemEntity == null || this.pathToBanner == null) {
                return false;
            }
            if (this.pursuedBannerItemEntity.isDead) {
                return false;
            }
            return !this.pathToBanner.isDone() && !cannotPickUpBanner();
        }

        private boolean cannotPickUpBanner() {
            if (!this.mob.hasActiveRaid() || this.mob.raid.isOver() || !this.mob.canBeLeader()) {
                return true;
            }
            if (OminousBanner.matches(this.mob.getEquipmentInSlot(4))) {
                return true;
            }
            Raider leader = this.mob.raid.getLeader(this.mob.getWave());
            return leader != null && leader.raiderMob()
                .isEntityAlive();
        }

        @Override
        public void start() {
            this.mob.ai.navigation.moveTo(this.pathToBanner, 1.15D);
        }

        @Override
        public void stop() {
            this.pathToBanner = null;
            this.pursuedBannerItemEntity = null;
        }

        @Override
        public void tick() {
            if (this.pursuedBannerItemEntity != null
                && this.pursuedBannerItemEntity.getDistanceSqToEntity(this.mob) < 1.414D * 1.414D) {
                this.mob.pickUpItem(this.pursuedBannerItemEntity);
            }
        }
    }

    /** Walks toward the raid's center, recruiting idle raiders on the way. */
    public static class PathfindToRaid extends Goal {

        private final EntityModRaider mob;
        private int recruitmentTick;

        public PathfindToRaid(EntityModRaider mob) {
            this.mob = mob;
            setFlags(MOVE);
        }

        private boolean inVillage() {
            return Raids.isVillage(
                this.mob.worldObj,
                MathHelper.floor_double(this.mob.posX),
                MathHelper.floor_double(this.mob.posY),
                MathHelper.floor_double(this.mob.posZ));
        }

        @Override
        public boolean canUse() {
            return this.mob.ai.getTarget() == null && this.mob.getControllingPassenger() == null
                && this.mob.hasActiveRaid()
                && !this.mob.raid.isOver()
                && !inVillage();
        }

        @Override
        public boolean canContinueToUse() {
            return this.mob.hasActiveRaid() && !this.mob.raid.isOver() && !inVillage();
        }

        @Override
        public void tick() {
            if (!this.mob.hasActiveRaid()) {
                return;
            }
            Raid raid = this.mob.raid;
            if (this.mob.ticksExisted > this.recruitmentTick) {
                this.recruitmentTick = this.mob.ticksExisted + 20;
                recruitNearby(raid);
            }
            if (this.mob.ai.navigation.isDone()) {
                Vec3 posTowards = RandomPos.defaultPosTowards(
                    this.mob,
                    15,
                    4,
                    Vec3.createVectorHelper(raid.centerX() + 0.5D, raid.centerY(), raid.centerZ() + 0.5D),
                    Math.PI / 2);
                if (posTowards != null) {
                    this.mob.ai.navigation.moveTo(posTowards.xCoord, posTowards.yCoord, posTowards.zCoord, 1.0D);
                }
            }
        }

        @SuppressWarnings("unchecked")
        private void recruitNearby(Raid raid) {
            if (!raid.isActive()) {
                return;
            }
            for (EntityLiving e : (List<EntityLiving>) this.mob.worldObj
                .getEntitiesWithinAABB(EntityLiving.class, this.mob.boundingBox.expand(16.0D, 16.0D, 16.0D))) {
                if (e instanceof Raider && !((Raider) e).hasActiveRaid() && Raids.canJoinRaid((Raider) e)) {
                    raid.joinRaid(this.mob.worldObj, raid.getGroupsSpawned(), (Raider) e, null, true);
                }
            }
        }
    }

    /** Walks through the raided village from home to home (beds, else 1.7.10 village doors). */
    public static class RaiderMoveThroughVillage extends Goal {

        private final EntityModRaider raider;
        private final double speedModifier;
        private int[] poiPos;
        private final List<int[]> visited = new ArrayList<>();
        private final int distanceToPoi;
        private boolean stuck;

        public RaiderMoveThroughVillage(EntityModRaider mob, double speedModifier, int distanceToPoi) {
            this.raider = mob;
            this.speedModifier = speedModifier;
            this.distanceToPoi = distanceToPoi;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            updateVisited();
            return isValidRaid() && hasSuitablePoi() && this.raider.ai.getTarget() == null;
        }

        private boolean isValidRaid() {
            return this.raider.hasActiveRaid() && !this.raider.raid.isOver();
        }

        @SuppressWarnings("unchecked")
        private boolean hasSuitablePoi() {
            int bx = MathHelper.floor_double(this.raider.posX), by = MathHelper.floor_double(this.raider.posY),
                bz = MathHelper.floor_double(this.raider.posZ);
            List<int[]> candidates = new ArrayList<>();
            for (Pois.Poi p : Pois.inRange(this.raider.worldObj, bx, by, bz, 48, t -> t == Pois.HOME, Pois.Occupancy.ANY)) {
                if (hasNotVisited(p.x, p.y, p.z)) {
                    candidates.add(p.pos());
                }
            }
            if (candidates.isEmpty() && this.raider.worldObj.villageCollectionObj != null) {
                for (Village v : (List<Village>) this.raider.worldObj.villageCollectionObj.getVillageList()) {
                    for (VillageDoorInfo d : (List<VillageDoorInfo>) v.getVillageDoorInfoList()) {
                        double dx = d.posX - bx, dy = d.posY - by, dz = d.posZ - bz;
                        if (dx * dx + dy * dy + dz * dz <= 48.0D * 48.0D && hasNotVisited(d.posX, d.posY, d.posZ)) {
                            candidates.add(new int[] { d.posX, d.posY, d.posZ });
                        }
                    }
                }
            }
            if (candidates.isEmpty()) {
                return false;
            }
            this.poiPos = candidates.get(
                this.raider.getRNG()
                    .nextInt(candidates.size()));
            return true;
        }

        private boolean closerToCenterThan(double dist) {
            double dx = this.poiPos[0] + 0.5D - this.raider.posX, dy = this.poiPos[1] + 0.5D - this.raider.posY,
                dz = this.poiPos[2] + 0.5D - this.raider.posZ;
            return dx * dx + dy * dy + dz * dz < dist * dist;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.raider.ai.navigation.isDone()) {
                return false;
            }
            return this.raider.ai.getTarget() == null && !closerToCenterThan(this.raider.width + this.distanceToPoi)
                && !this.stuck;
        }

        @Override
        public void stop() {
            if (closerToCenterThan(this.distanceToPoi)) {
                this.visited.add(this.poiPos);
            }
        }

        @Override
        public void start() {
            this.raider.setNoActionTime(0);
            this.raider.ai.navigation.moveTo(this.poiPos[0], this.poiPos[1], this.poiPos[2], this.speedModifier);
            this.stuck = false;
        }

        @Override
        public void tick() {
            if (this.raider.ai.navigation.isDone()) {
                Vec3 poiVec = Vec3.createVectorHelper(this.poiPos[0] + 0.5D, this.poiPos[1], this.poiPos[2] + 0.5D);
                Vec3 nextPos = RandomPos.defaultPosTowards(this.raider, 16, 7, poiVec, Math.PI / 10);
                if (nextPos == null) {
                    nextPos = RandomPos.defaultPosTowards(this.raider, 8, 7, poiVec, Math.PI / 2);
                }
                if (nextPos == null) {
                    this.stuck = true;
                    return;
                }
                this.raider.ai.navigation.moveTo(nextPos.xCoord, nextPos.yCoord, nextPos.zCoord, this.speedModifier);
            }
        }

        private boolean hasNotVisited(int x, int y, int z) {
            for (int[] v : this.visited) {
                if (v[0] == x && v[1] == y && v[2] == z) {
                    return false;
                }
            }
            return true;
        }

        private void updateVisited() {
            if (this.visited.size() > 2) {
                this.visited.remove(0);
            }
        }
    }

    /** Celebrates a lost raid: its sound and jumps. */
    public static class RaiderCelebration extends Goal {

        private final EntityModRaider mob;

        public RaiderCelebration(EntityModRaider mob) {
            this.mob = mob;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            Raid raid = this.mob.raid;
            return this.mob.isEntityAlive() && this.mob.ai.getTarget() == null && raid != null && raid.isLoss();
        }

        @Override
        public void start() {
            this.mob.setCelebrating(true);
        }

        @Override
        public void stop() {
            this.mob.setCelebrating(false);
        }

        @Override
        public void tick() {
            if (this.mob.getRNG()
                .nextInt(adjustedTickDelay(100)) == 0) {
                this.mob.makeCelebrateSound();
            }
            if (this.mob.ridingEntity == null && this.mob.getRNG()
                .nextInt(adjustedTickDelay(50)) == 0) {
                this.mob.ai.jumpControl.jump();
            }
        }
    }

}
