package com.futureold.entity.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.village.Village;
import net.minecraft.village.VillageDoorInfo;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.compat.BreakData;
import com.futureold.entity.Monsters;
import com.futureold.item.ItemSpear;

/** 26.3 monster goals: zombie attack, bow, crossbow, sun, doors, villages and spear. */
public final class MonsterGoals {

    private MonsterGoals() {}

    /** What the goals ask of the mob (Mob's aggressive flag, LivingEntity's item use, RangedAttackMob). */
    public interface Monster extends AiMob {

        void setAggressive(boolean aggressive);

        boolean isUsingItem();

        /** startUsingItem(MAIN_HAND). */
        void startUsingItem();

        void stopUsingItem();

        int getTicksUsingItem();

        /** RangedAttackMob.performRangedAttack (skeletons). */
        default void performRangedAttack(EntityLivingBase target, float power) {}
    }

    /** GoalUtils.hasGroundPathNavigation. */
    static boolean hasGroundPathNavigation(MobAi ai) {
        return ai.navigation instanceof GroundPathNavigation;
    }

    /** Level.isBrightOutside: daytime (the sky not darkened 4 or more), not in a fixed-time dimension. */
    public static boolean isBrightOutside(World w) {
        return !w.provider.hasNoSky && w.skylightSubtracted < 4;
    }

    // ------------------------------------------------------------------ zombies

    /** ZombieAttackGoal: a melee attack with the arms raised (aggressive) from its fifth tick in the second half of its wait. */
    public static class ZombieAttack extends Goals.MeleeAttack {

        private final Monster zombie;
        private int raiseArmTicks;

        public ZombieAttack(MobAi ai, double speedModifier, boolean trackTarget) {
            super(ai, speedModifier, trackTarget);
            this.zombie = (Monster) ai.owner;
        }

        /** 26.4's ZombieAttackGoal with its own attack interval. */
        public ZombieAttack(MobAi ai, double speedModifier, boolean trackTarget, int attackInterval) {
            super(ai, speedModifier, trackTarget, attackInterval);
            this.zombie = (Monster) ai.owner;
        }

        @Override
        public void start() {
            super.start();
            this.raiseArmTicks = 0;
        }

        @Override
        public void stop() {
            super.stop();
            this.zombie.setAggressive(false);
        }

        @Override
        public void tick() {
            super.tick();
            this.raiseArmTicks++;
            this.zombie.setAggressive(this.raiseArmTicks >= 5 && getTicksUntilNextAttack() < getAttackInterval() / 2);
        }
    }

    // ------------------------------------------------------------------ skeletons

    /** AbstractSkeleton's melee goal: a MeleeAttackGoal that makes it aggressive while it runs. */
    public static class AggressiveMelee extends Goals.MeleeAttack {

        private final Monster mob;

        public AggressiveMelee(MobAi ai, double speedModifier, boolean trackTarget) {
            super(ai, speedModifier, trackTarget);
            this.mob = (Monster) ai.owner;
        }

        @Override
        public void start() {
            super.start();
            this.mob.setAggressive(true);
        }

        @Override
        public void stop() {
            super.stop();
            this.mob.setAggressive(false);
        }
    }

    /** Bow attack: approaches, strafes, draws and shoots on an interval. */
    public static class RangedBowAttack extends Goal {

        private final MobAi ai;
        private final Monster mob;
        private final double speedModifier;
        private int attackIntervalMin;
        private final float attackRadiusSqr;
        private int attackTime = -1;
        private int seeTime;
        private boolean strafingClockwise;
        private boolean strafingBackwards;
        private int strafingTime = -1;
        private final java.util.function.Predicate<ItemStack> isBow;

        public RangedBowAttack(MobAi ai, double speedModifier, int attackIntervalMin, float attackRadius,
            java.util.function.Predicate<ItemStack> isBow) {
            this.ai = ai;
            this.mob = (Monster) ai.owner;
            this.speedModifier = speedModifier;
            this.attackIntervalMin = attackIntervalMin;
            this.attackRadiusSqr = attackRadius * attackRadius;
            this.isBow = isBow;
            setFlags(MOVE | LOOK);
        }

        public void setMinAttackInterval(int ticks) {
            this.attackIntervalMin = ticks;
        }

        @Override
        public boolean canUse() {
            return this.ai.getTarget() != null && isHoldingBow();
        }

        protected boolean isHoldingBow() {
            ItemStack held = this.ai.mob.getHeldItem();
            return held != null && this.isBow.test(held);
        }

        @Override
        public boolean canContinueToUse() {
            return (canUse() || !this.ai.navigation.isDone()) && isHoldingBow();
        }

        @Override
        public void start() {
            this.mob.setAggressive(true);
        }

        @Override
        public void stop() {
            this.mob.setAggressive(false);
            this.seeTime = 0;
            this.attackTime = -1;
            this.mob.stopUsingItem();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityLivingBase target = this.ai.getTarget();
            if (target == null) {
                return;
            }
            EntityCreature m = this.ai.mob;
            double targetDistSqr = m.getDistanceSq(target.posX, target.boundingBox.minY, target.posZ);
            boolean hasLineOfSight = m.getEntitySenses()
                .canSee(target);
            boolean hadLineOfSight = this.seeTime > 0;
            if (hasLineOfSight != hadLineOfSight) {
                this.seeTime = 0;
            }
            if (hasLineOfSight) {
                this.seeTime++;
            } else {
                this.seeTime--;
            }
            if (!(targetDistSqr > this.attackRadiusSqr) && this.seeTime >= 20) {
                this.ai.navigation.stop();
                this.strafingTime++;
            } else {
                this.ai.navigation.moveTo(target, this.speedModifier);
                this.strafingTime = -1;
            }
            if (this.strafingTime >= 20) {
                if (m.getRNG()
                    .nextFloat() < 0.3D) {
                    this.strafingClockwise = !this.strafingClockwise;
                }
                if (m.getRNG()
                    .nextFloat() < 0.3D) {
                    this.strafingBackwards = !this.strafingBackwards;
                }
                this.strafingTime = 0;
            }
            if (this.strafingTime > -1) {
                if (targetDistSqr > this.attackRadiusSqr * 0.75F) {
                    this.strafingBackwards = false;
                } else if (targetDistSqr < this.attackRadiusSqr * 0.25F) {
                    this.strafingBackwards = true;
                }
                this.ai.moveControl.strafe(this.strafingBackwards ? -0.5F : 0.5F, this.strafingClockwise ? 0.5F : -0.5F);
                if (m.ridingEntity instanceof EntityLiving) {
                    ((EntityLiving) m.ridingEntity).faceEntity(target, 30.0F, 30.0F);
                }
                m.faceEntity(target, 30.0F, 30.0F);
            } else {
                this.ai.lookControl.setLookAt(target, 30.0F, 30.0F);
            }
            if (this.mob.isUsingItem()) {
                if (!hasLineOfSight && this.seeTime < -60) {
                    this.mob.stopUsingItem();
                } else if (hasLineOfSight) {
                    int pullTime = this.mob.getTicksUsingItem();
                    if (pullTime >= 20) {
                        this.mob.stopUsingItem();
                        this.mob.performRangedAttack(target, powerForTime(pullTime));
                        this.attackTime = this.attackIntervalMin;
                    }
                }
            } else if (--this.attackTime <= 0 && this.seeTime >= -60) {
                this.mob.startUsingItem();
            }
        }

        /** BowItem.getPowerForTime. */
        public static float powerForTime(int timeHeld) {
            float pow = timeHeld / 20.0F;
            pow = (pow * pow + pow * 2.0F) / 3.0F;
            return Math.min(pow, 1.0F);
        }
    }

    /** CrossbowAttackMob (and the item use its goal asks for): the pillager's. */
    public interface CrossbowAttackMob extends Monster {

        /** CrossbowAttackMob.setChargingCrossbow (the arms' pose). */
        void setChargingCrossbow(boolean charging);

        /** LivingEntity.getUseItem: the stack in use, or null. */
        ItemStack getUseItem();

        /** LivingEntity.releaseUsingItem (the crossbow's last tick of use loads it). */
        void releaseUsingItem();
    }

    /** Crossbow attack: approaches, charges, waits and shoots when it sees the target. */
    public static class RangedCrossbowAttack extends Goal {

        private enum CrossbowState {
            UNCHARGED, CHARGING, CHARGED, READY_TO_ATTACK
        }

        private final MobAi ai;
        private final CrossbowAttackMob mob;
        private CrossbowState crossbowState = CrossbowState.UNCHARGED;
        private final double speedModifier;
        private final float attackRadiusSqr;
        private int seeTime;
        private int attackDelay;
        private int updatePathDelay;

        public RangedCrossbowAttack(MobAi ai, double speedModifier, float attackRadius) {
            this.ai = ai;
            this.mob = (CrossbowAttackMob) ai.owner;
            this.speedModifier = speedModifier;
            this.attackRadiusSqr = attackRadius * attackRadius;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            return isValidTarget() && isHoldingCrossbow();
        }

        private boolean isHoldingCrossbow() {
            ItemStack held = this.ai.mob.getHeldItem();
            return held != null && held.getItem() instanceof com.futureold.item.ItemCrossbow;
        }

        @Override
        public boolean canContinueToUse() {
            return isValidTarget() && (canUse() || !this.ai.navigation.isDone()) && isHoldingCrossbow();
        }

        private boolean isValidTarget() {
            return this.ai.getTarget() != null && this.ai.getTarget()
                .isEntityAlive();
        }

        @Override
        public void stop() {
            this.mob.setAggressive(false);
            this.ai.setTarget(null);
            this.seeTime = 0;
            if (this.mob.isUsingItem()) {
                ItemStack use = this.mob.getUseItem();
                this.mob.stopUsingItem();
                this.mob.setChargingCrossbow(false);
                if (use != null) {
                    com.futureold.item.Crossbows.setCharged(use, new ArrayList<>());
                }
            }
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityLivingBase target = this.ai.getTarget();
            if (target == null) {
                return;
            }
            EntityCreature m = this.ai.mob;
            boolean hasLineOfSight = m.getEntitySenses()
                .canSee(target);
            boolean hadLineOfSight = this.seeTime > 0;
            if (hasLineOfSight != hadLineOfSight) {
                this.seeTime = 0;
            }
            if (hasLineOfSight) {
                this.seeTime++;
            } else {
                this.seeTime--;
            }
            double distanceToSqr = m.getDistanceSqToEntity(target);
            boolean needsToMove = (distanceToSqr > this.attackRadiusSqr || this.seeTime < 5) && this.attackDelay == 0;
            if (needsToMove) {
                this.updatePathDelay--;
                if (this.updatePathDelay <= 0) {
                    this.ai.navigation.moveTo(target, canRun() ? this.speedModifier : this.speedModifier * 0.5D);
                    // PATHFINDING_DELAY_RANGE: 1 to 2 seconds
                    this.updatePathDelay = 20 + m.getRNG()
                        .nextInt(21);
                }
            } else {
                this.updatePathDelay = 0;
                this.ai.navigation.stop();
            }
            this.ai.lookControl.setLookAt(target, 30.0F, 30.0F);
            if (this.crossbowState == CrossbowState.UNCHARGED) {
                if (!needsToMove) {
                    this.mob.startUsingItem();
                    this.crossbowState = CrossbowState.CHARGING;
                    this.mob.setChargingCrossbow(true);
                }
            } else if (this.crossbowState == CrossbowState.CHARGING) {
                if (!this.mob.isUsingItem()) {
                    this.crossbowState = CrossbowState.UNCHARGED;
                }
                int pullTime = this.mob.getTicksUsingItem();
                ItemStack useItem = this.mob.getUseItem();
                if (useItem != null && pullTime >= com.futureold.item.Crossbows.chargeDuration(useItem)) {
                    this.mob.releaseUsingItem();
                    this.crossbowState = CrossbowState.CHARGED;
                    this.attackDelay = 20 + m.getRNG()
                        .nextInt(20);
                    this.mob.setChargingCrossbow(false);
                }
            } else if (this.crossbowState == CrossbowState.CHARGED) {
                this.attackDelay--;
                if (this.attackDelay == 0) {
                    this.crossbowState = CrossbowState.READY_TO_ATTACK;
                }
            } else if (this.crossbowState == CrossbowState.READY_TO_ATTACK && hasLineOfSight) {
                this.mob.performRangedAttack(target, 1.0F);
                this.crossbowState = CrossbowState.UNCHARGED;
            }
        }

        private boolean canRun() {
            return this.crossbowState == CrossbowState.UNCHARGED;
        }
    }

    /** RestrictSunGoal: by day, without a helmet, its paths keep out of the sun. */
    public static class RestrictSun extends Goal {

        private final MobAi ai;

        public RestrictSun(MobAi ai) {
            this.ai = ai;
        }

        @Override
        public boolean canUse() {
            return isBrightOutside(this.ai.mob.worldObj) && this.ai.mob.getEquipmentInSlot(4) == null
                && hasGroundPathNavigation(this.ai);
        }

        @Override
        public void start() {
            if (this.ai.navigation instanceof GroundPathNavigation) {
                ((GroundPathNavigation) this.ai.navigation).setAvoidSun(true);
            }
        }

        @Override
        public void stop() {
            if (this.ai.navigation instanceof GroundPathNavigation) {
                ((GroundPathNavigation) this.ai.navigation).setAvoidSun(false);
            }
        }
    }

    /** FleeSunGoal: burning by day under the sky, without a target or a helmet, it runs to a shaded, darker place. */
    public static class FleeSun extends Goal {

        private final MobAi ai;
        private final double speedModifier;
        private double wantedX;
        private double wantedY;
        private double wantedZ;

        public FleeSun(MobAi ai, double speedModifier) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            EntityCreature m = this.ai.mob;
            if (this.ai.getTarget() != null || !isBrightOutside(m.worldObj) || !m.isBurning()) {
                return false;
            }
            if (!m.worldObj.canBlockSeeTheSky(
                MathHelper.floor_double(m.posX),
                MathHelper.floor_double(m.posY),
                MathHelper.floor_double(m.posZ))) {
                return false;
            }
            return m.getEquipmentInSlot(4) == null && setWantedPos();
        }

        protected boolean setWantedPos() {
            Vec3 pos = getHidePos();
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
            return !this.ai.navigation.isDone();
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.wantedX, this.wantedY, this.wantedZ, this.speedModifier);
        }

        protected Vec3 getHidePos() {
            EntityCreature m = this.ai.mob;
            Random random = m.getRNG();
            int x = MathHelper.floor_double(m.posX);
            int y = MathHelper.floor_double(m.posY);
            int z = MathHelper.floor_double(m.posZ);
            for (int i = 0; i < 10; i++) {
                int rx = x + random.nextInt(20) - 10;
                int ry = y + random.nextInt(6) - 3;
                int rz = z + random.nextInt(20) - 10;
                if (!m.worldObj.canBlockSeeTheSky(rx, ry, rz) && m.getBlockPathWeight(rx, ry, rz) < 0.0F) {
                    return Vec3.createVectorHelper(rx + 0.5D, ry, rz + 0.5D);
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------ doors

    /** Base goal for a wooden door on the mob's path. */
    public abstract static class DoorInteract extends Goal {

        protected final MobAi ai;
        protected int doorX;
        protected int doorY;
        protected int doorZ;
        protected boolean hasDoor;
        private boolean passed;
        private float doorOpenDirX;
        private float doorOpenDirZ;

        protected DoorInteract(MobAi ai) {
            this.ai = ai;
        }

        protected boolean isOpen() {
            if (!this.hasDoor) {
                return false;
            }
            World w = this.ai.mob.worldObj;
            if (!(w.getBlock(this.doorX, this.doorY, this.doorZ) instanceof net.minecraft.block.BlockDoor)) {
                this.hasDoor = false;
                return false;
            }
            return Monsters.isDoorOpen(w, this.doorX, this.doorY, this.doorZ);
        }

        private void setDoor(int x, int y, int z) {
            this.doorX = x;
            this.doorY = y;
            this.doorZ = z;
        }

        @Override
        public boolean canUse() {
            EntityCreature m = this.ai.mob;
            if (!hasGroundPathNavigation(this.ai) || !m.isCollidedHorizontally) {
                return false;
            }
            Path path = this.ai.navigation.getPath();
            if (path == null || path.isDone()) {
                return false;
            }
            for (int i = 0; i < Math.min(path.getNextNodeIndex() + 2, path.getNodeCount()); i++) {
                Node node = path.getNode(i);
                setDoor(node.x, node.y + 1, node.z);
                double dx = this.doorX - m.posX;
                double dz = this.doorZ - m.posZ;
                if (!(dx * dx + dz * dz > 2.25D)) {
                    this.hasDoor = Monsters.isWoodenDoor(m.worldObj, this.doorX, this.doorY, this.doorZ);
                    if (this.hasDoor) {
                        return true;
                    }
                }
            }
            setDoor(
                MathHelper.floor_double(m.posX),
                MathHelper.floor_double(m.posY) + 1,
                MathHelper.floor_double(m.posZ));
            this.hasDoor = Monsters.isWoodenDoor(m.worldObj, this.doorX, this.doorY, this.doorZ);
            return this.hasDoor;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.passed;
        }

        @Override
        public void start() {
            this.passed = false;
            this.doorOpenDirX = (float) (this.doorX + 0.5D - this.ai.mob.posX);
            this.doorOpenDirZ = (float) (this.doorZ + 0.5D - this.ai.mob.posZ);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            float newDoorDirX = (float) (this.doorX + 0.5D - this.ai.mob.posX);
            float newDoorDirZ = (float) (this.doorZ + 0.5D - this.ai.mob.posZ);
            if (this.doorOpenDirX * newDoorDirX + this.doorOpenDirZ * newDoorDirZ < 0.0F) {
                this.passed = true;
            }
        }
    }

    /** Breaks a closed door on hard difficulty after beating on it. */
    public static class BreakDoor extends DoorInteract {

        private static final int DOOR_BREAK_TIME = 240;
        private int breakTime;
        private int lastBreakProgress = -1;

        public BreakDoor(MobAi ai) {
            super(ai);
        }

        /** The zombie's DOOR_BREAKING_PREDICATE: hard (the vindicator's: normal and hard). */
        protected boolean validDifficulty() {
            return this.ai.mob.worldObj.difficultySetting == EnumDifficulty.HARD;
        }

        @Override
        public boolean canUse() {
            if (!super.canUse()) {
                return false;
            }
            return this.ai.mob.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing") && validDifficulty() && !isOpen();
        }

        @Override
        public void start() {
            super.start();
            this.breakTime = 0;
        }

        @Override
        public boolean canContinueToUse() {
            EntityCreature m = this.ai.mob;
            double dx = this.doorX + 0.5D - m.posX;
            double dy = this.doorY + 0.5D - m.posY;
            double dz = this.doorZ + 0.5D - m.posZ;
            return this.breakTime <= DOOR_BREAK_TIME && !isOpen() && dx * dx + dy * dy + dz * dz < 4.0D && validDifficulty();
        }

        @Override
        public void stop() {
            super.stop();
            this.ai.mob.worldObj
                .destroyBlockInWorldPartially(this.ai.mob.getEntityId(), this.doorX, this.doorY, this.doorZ, -1);
        }

        @Override
        public void tick() {
            super.tick();
            EntityCreature m = this.ai.mob;
            World w = m.worldObj;
            if (m.getRNG()
                .nextInt(20) == 0) {
                w.playAuxSFX(1010, this.doorX, this.doorY, this.doorZ, 0);
                if (!m.isSwingInProgress) {
                    m.swingItem();
                }
            }
            this.breakTime++;
            int progress = (int) ((float) this.breakTime / DOOR_BREAK_TIME * 10.0F);
            if (progress != this.lastBreakProgress) {
                w.destroyBlockInWorldPartially(m.getEntityId(), this.doorX, this.doorY, this.doorZ, progress);
                this.lastBreakProgress = progress;
            }
            if (this.breakTime == DOOR_BREAK_TIME && validDifficulty()) {
                Block door = w.getBlock(this.doorX, this.doorY, this.doorZ);
                int meta = w.getBlockMetadata(this.doorX, this.doorY, this.doorZ);
                int lower = (meta & 8) != 0 ? this.doorY - 1 : this.doorY;
                w.setBlock(this.doorX, lower + 1, this.doorZ, net.minecraft.init.Blocks.air, 0, 2);
                w.setBlock(this.doorX, lower, this.doorZ, net.minecraft.init.Blocks.air, 0, 2);
                w.notifyBlocksOfNeighborChange(this.doorX, lower, this.doorZ, net.minecraft.init.Blocks.air);
                w.notifyBlocksOfNeighborChange(this.doorX, lower + 1, this.doorZ, net.minecraft.init.Blocks.air);
                w.markBlockForUpdate(this.doorX, lower, this.doorZ);
                w.markBlockForUpdate(this.doorX, lower + 1, this.doorZ);
                w.playAuxSFX(1012, this.doorX, this.doorY, this.doorZ, 0);
                w.playAuxSFX(2001, this.doorX, this.doorY, this.doorZ, BreakData.of(door, meta));
            }
        }
    }

    // ------------------------------------------------------------------ villages

    /** At night walks to unvisited spots in a nearby village. */
    public static class MoveThroughVillage extends Goal {

        private final MobAi ai;
        private final double speedModifier;
        private final boolean onlyAtNight;
        private final int distanceToPoi;
        private final java.util.function.BooleanSupplier canDealWithDoors;
        private final List<int[]> visited = new ArrayList<>();
        private int[] poiPos;
        private Path path;

        public MoveThroughVillage(MobAi ai, double speedModifier, boolean onlyAtNight, int distanceToPoi,
            java.util.function.BooleanSupplier canDealWithDoors) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            this.onlyAtNight = onlyAtNight;
            this.distanceToPoi = distanceToPoi;
            this.canDealWithDoors = canDealWithDoors;
            setFlags(MOVE);
        }

        private Village village(int x, int y, int z, int radius) {
            World w = this.ai.mob.worldObj;
            return w.villageCollectionObj == null ? null : w.villageCollectionObj.findNearestVillage(x, y, z, radius);
        }

        /** The nearest place not visited within 10 of a position, of the village (POI find in 10). */
        private int[] findPoi(Village v, int x, int y, int z) {
            int[] best = null;
            double bestDist = Double.MAX_VALUE;
            for (Object o : v.getVillageDoorInfoList()) {
                VillageDoorInfo d = (VillageDoorInfo) o;
                if (Math.abs(d.posX - x) > 10 || Math.abs(d.posY - y) > 10 || Math.abs(d.posZ - z) > 10) {
                    continue;
                }
                int[] p = { d.posX, d.posY, d.posZ };
                if (!hasNotVisited(p)) {
                    continue;
                }
                double dist = d.getDistanceSquared(x, y, z);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = p;
                }
            }
            return best;
        }

        @Override
        public boolean canUse() {
            if (!hasGroundPathNavigation(this.ai)) {
                return false;
            }
            updateVisited();
            EntityCreature m = this.ai.mob;
            if (this.onlyAtNight && isBrightOutside(m.worldObj)) {
                return false;
            }
            int x = MathHelper.floor_double(m.posX);
            int y = MathHelper.floor_double(m.posY);
            int z = MathHelper.floor_double(m.posZ);
            Village near = village(x, y, z, 96);
            if (near == null) {
                return false;
            }
            Vec3 landPos = RandomPos.landPos(this.ai.owner, 15, 7);
            if (landPos == null) {
                return false;
            }
            int lx = MathHelper.floor_double(landPos.xCoord);
            int ly = MathHelper.floor_double(landPos.yCoord);
            int lz = MathHelper.floor_double(landPos.zCoord);
            Village there = village(lx, ly, lz, 0);
            int[] target = there == null ? null : findPoi(there, lx, ly, lz);
            if (target == null) {
                return false;
            }
            this.poiPos = target;
            PathNavigation nav = this.ai.navigation;
            nav.setCanOpenDoors(this.canDealWithDoors.getAsBoolean());
            this.path = nav.createPath(target[0], target[1], target[2], 0);
            nav.setCanOpenDoors(true);
            if (this.path == null) {
                Vec3 partial = RandomPos.defaultPosTowards(
                    this.ai.owner,
                    10,
                    7,
                    Vec3.createVectorHelper(target[0] + 0.5D, target[1], target[2] + 0.5D),
                    (float) (Math.PI / 2));
                if (partial == null) {
                    return false;
                }
                nav.setCanOpenDoors(this.canDealWithDoors.getAsBoolean());
                this.path = nav.createPath(partial.xCoord, partial.yCoord, partial.zCoord, 0);
                nav.setCanOpenDoors(true);
                if (this.path == null) {
                    return false;
                }
            }
            for (int i = 0; i < this.path.getNodeCount(); i++) {
                Node node = this.path.getNode(i);
                if (Monsters.isWoodenDoor(m.worldObj, node.x, node.y + 1, node.z)) {
                    this.path = nav.createPath(node.x, node.y, node.z, 0);
                    break;
                }
            }
            return this.path != null;
        }

        private boolean closerToCenterThan(double dist) {
            EntityCreature m = this.ai.mob;
            double dx = this.poiPos[0] + 0.5D - m.posX;
            double dy = this.poiPos[1] + 0.5D - m.posY;
            double dz = this.poiPos[2] + 0.5D - m.posZ;
            return dx * dx + dy * dy + dz * dz < dist * dist;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.ai.navigation.isDone() && !closerToCenterThan(this.ai.mob.width + this.distanceToPoi);
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.path, this.speedModifier);
        }

        @Override
        public void stop() {
            if (this.ai.navigation.isDone() || closerToCenterThan(this.distanceToPoi)) {
                this.visited.add(this.poiPos);
            }
        }

        private boolean hasNotVisited(int[] poi) {
            for (int[] v : this.visited) {
                if (v[0] == poi[0] && v[1] == poi[1] && v[2] == poi[2]) {
                    return false;
                }
            }
            return true;
        }

        private void updateVisited() {
            if (this.visited.size() > 15) {
                this.visited.remove(0);
            }
        }
    }

    // ------------------------------------------------------------------ spears

    /** Spear attack: approaches, raises the spear, charges, backs off and repeats. */
    public static class SpearUse extends Goal {

        private static final double MAX_FLEEING_TIME = reducedTickDelay(100);
        private final MobAi ai;
        private final Monster mob;
        private final double speedModifierWhenCharging;
        private final double speedModifierWhenRepositioning;
        private final float approachDistanceSq;
        private final float targetInRangeRadiusSq;
        private State state;

        public SpearUse(MobAi ai, double speedModifierWhenCharging, double speedModifierWhenRepositioning,
            float approachDistance, float targetInRangeRadius) {
            this.ai = ai;
            this.mob = (Monster) ai.owner;
            this.speedModifierWhenCharging = speedModifierWhenCharging;
            this.speedModifierWhenRepositioning = speedModifierWhenRepositioning;
            this.approachDistanceSq = approachDistance * approachDistance;
            this.targetInRangeRadiusSq = targetInRangeRadius * targetInRangeRadius;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            return ableToAttack() && !this.mob.isUsingItem();
        }

        private boolean ableToAttack() {
            ItemStack held = this.ai.mob.getHeldItem();
            return this.ai.getTarget() != null && held != null && held.getItem() instanceof ItemSpear;
        }

        /** KineticWeapon.computeDamageUseDuration (reducedTickDelay of it). */
        private int getKineticWeaponUseDuration() {
            ItemStack held = this.ai.mob.getHeldItem();
            if (held == null || !(held.getItem() instanceof ItemSpear)) {
                return 0;
            }
            ItemSpear spear = (ItemSpear) held.getItem();
            return reducedTickDelay(spear.delayTicks(held) + spear.damageTicks(held));
        }

        @Override
        public boolean canContinueToUse() {
            return this.state != null && !this.state.done && ableToAttack();
        }

        @Override
        public void start() {
            this.mob.setAggressive(true);
            this.state = new State();
        }

        @Override
        public void stop() {
            this.ai.navigation.stop();
            this.mob.setAggressive(false);
            this.state = null;
            this.mob.stopUsingItem();
        }

        @Override
        public void tick() {
            if (this.state == null) {
                return;
            }
            EntityCreature m = this.ai.mob;
            EntityLivingBase target = this.ai.getTarget();
            if (target == null) {
                return;
            }
            double targetDistSqr = m.getDistanceSq(target.posX, target.boundingBox.minY, target.posZ);
            // the root vehicle's Mob.chargeSpeedModifier (1; a camel husk's 4), a seat standing for its vehicle
            net.minecraft.entity.Entity mount = m;
            while (mount.ridingEntity != null) {
                mount = mount.ridingEntity;
                if (mount instanceof com.futureold.entity.EntityBoatSeat
                    && ((com.futureold.entity.EntityBoatSeat) mount).vehicle() != null) {
                    mount = ((com.futureold.entity.EntityBoatSeat) mount).vehicle();
                }
            }
            float speedModifier = mount instanceof com.futureold.entity.EntityCamel
                ? ((com.futureold.entity.EntityCamel) mount).chargeSpeedModifier()
                : 1.0F;
            int mountDistance = m.ridingEntity != null ? 2 : 0;
            m.faceEntity(target, 30.0F, 30.0F);
            this.ai.lookControl.setLookAt(target, 30.0F, 30.0F);
            if (this.state.notEngagedYet()) {
                if (targetDistSqr > this.approachDistanceSq) {
                    this.ai.navigation.moveTo(target, speedModifier * this.speedModifierWhenRepositioning);
                    return;
                }
                this.state.startEngagement(getKineticWeaponUseDuration());
                this.mob.startUsingItem();
            }
            Vec3 targetPos = Vec3.createVectorHelper(target.posX, target.boundingBox.minY, target.posZ);
            if (this.state.tickAndCheckEngagement()) {
                this.mob.stopUsingItem();
                double distance = Math.sqrt(targetDistSqr);
                this.state.awayPos = RandomPos.landPosAway(
                    this.ai.owner,
                    Math.max(0.0D, 9 + mountDistance - distance),
                    Math.max(1.0D, 11 + mountDistance - distance),
                    7,
                    targetPos);
                this.state.fleeingTime = 1;
            }
            if (!this.state.tickAndCheckFleeing()) {
                if (this.state.awayPos != null) {
                    this.ai.navigation.moveTo(
                        this.state.awayPos.xCoord,
                        this.state.awayPos.yCoord,
                        this.state.awayPos.zCoord,
                        speedModifier * this.speedModifierWhenRepositioning);
                    if (this.ai.navigation.isDone()) {
                        if (this.state.fleeingTime > 0) {
                            this.state.done = true;
                            return;
                        }
                        this.state.awayPos = null;
                    }
                } else {
                    this.ai.navigation.moveTo(target, speedModifier * this.speedModifierWhenCharging);
                    if (targetDistSqr < this.targetInRangeRadiusSq || this.ai.navigation.isDone()) {
                        double distance = Math.sqrt(targetDistSqr);
                        this.state.awayPos = RandomPos
                            .landPosAway(this.ai.owner, 6 + mountDistance - distance, 7 + mountDistance - distance, 7, targetPos);
                    }
                }
            }
        }

        /** SpearUseGoal.SpearUseState. */
        private static final class State {

            private int engageTime = -1;
            private int fleeingTime = -1;
            private boolean done;
            private Vec3 awayPos;

            boolean notEngagedYet() {
                return this.engageTime < 0;
            }

            void startEngagement(int spearDownTime) {
                this.engageTime = spearDownTime;
            }

            boolean tickAndCheckEngagement() {
                if (this.engageTime > 0) {
                    this.engageTime--;
                    return this.engageTime == 0;
                }
                return false;
            }

            boolean tickAndCheckFleeing() {
                if (this.fleeingTime > 0) {
                    this.fleeingTime++;
                    if (this.fleeingTime > MAX_FLEEING_TIME) {
                        this.done = true;
                        return true;
                    }
                }
                return false;
            }
        }
    }

    /** Zombies stomp turtle eggs. */
    public static class ZombieAttackTurtleEgg extends Goals.RemoveBlock {

        public ZombieAttackTurtleEgg(MobAi ai, double speedModifier, int verticalSearchRange) {
            super(ai, com.futureold.block.ModBlocks.get("turtle_egg"), speedModifier, verticalSearchRange);
        }

        @Override
        protected void playDestroyProgressSound(World world, int x, int y, int z) {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                com.futureold.FutureOld.MOD_ID + ":entity.zombie.destroy_egg",
                0.5F,
                0.9F + this.mob.getRNG()
                    .nextFloat() * 0.2F);
        }

        @Override
        protected void playBreakSound(World world, int x, int y, int z) {
            com.futureold.block.BlockTurtleEgg.playBreakSound(world, x, y, z);
        }

        @Override
        public double acceptedDistance() {
            return 1.14D;
        }
    }
}
