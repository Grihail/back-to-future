package com.futureold.entity.ai;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityGhast;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.entity.EntityModTamable;

/** 26.3's common goals, and TargetingConditions, for mobs run by {@link MobAi}. */
public final class Goals {

    private Goals() {}

    // ------------------------------------------------------------------ targeting

    /** Mob.canAttack: not a ghast, nor a player in peaceful, in creative or dead. */
    public static boolean canAttack(EntityLivingBase target) {
        if (target instanceof EntityGhast) {
            return false;
        }
        if (target instanceof EntityPlayer && target.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
            return false;
        }
        return canBeSeenAsEnemy(target);
    }

    private static boolean canBeSeenAsEnemy(EntityLivingBase target) {
        if (target instanceof EntityPlayer && ((EntityPlayer) target).capabilities.disableDamage) {
            return false;
        }
        // Axolotl.canBeSeenAsEnemy: not while it plays dead
        if (target instanceof com.futureold.entity.EntityAxolotl
            && ((com.futureold.entity.EntityAxolotl) target).isPlayingDead()) {
            return false;
        }
        return !target.isEntityInvulnerable() && target.isEntityAlive();
    }

    /** Height above the highest motion-blocking block, ignoring leaves. */
    public static int motionBlockingNoLeavesHeight(World level, int x, int z) {
        int minY = com.futureold.compat.Height.minY(level);
        if (com.futureold.compat.Height.isCubic(level)) {
            // a column millions high: ExtendedHeight's surface index instead of a scan
            int top = com.futureold.compat.Height.cubicSurfaceTop(level, x, z);
            return top == Integer.MIN_VALUE ? minY : top;
        }
        if (!level.blockExists(x, minY, z)) {
            return minY;
        }
        for (int y = com.futureold.compat.Height.maxY(level); y >= minY; y--) {
            net.minecraft.block.Block b = level.getBlock(x, y, z);
            if (b.getMaterial() == net.minecraft.block.material.Material.leaves
                || b instanceof net.minecraft.block.BlockLeavesBase) {
                continue;
            }
            if (b.getMaterial()
                .blocksMovement()
                || b.getMaterial()
                    .isLiquid()
                || com.futureold.waterlog.Waterlog.isWaterlogged(level, x, y, z)) {
                return y + 1;
            }
        }
        return minY;
    }

    /** TargetingConditions.test (range 0: any distance). */
    public static boolean test(MobAi ai, EntityLivingBase target, boolean combat, double range,
        boolean checkLineOfSight, boolean testInvisible, Predicate<EntityLivingBase> selector) {
        EntityCreature mob = ai.mob;
        // canBeSeenByAnyone: alive, not a spectator
        if (mob == target || !target.isEntityAlive() || com.futureold.spectator.Spectators.is(target)) {
            return false;
        }
        if (selector != null && !selector.test(target)) {
            return false;
        }
        if (combat && (!canAttack(target) || !ai.owner.canAttackTarget(target)
            || mob.isOnSameTeam(target)
            || AiMob.isAlliedTo(mob, target))) {
            return false;
        }
        if (range > 0.0D) {
            double modifier = testInvisible ? visibilityPercent(target, mob) : 1.0D;
            double visibilityDistance = Math.max(range * modifier, 2.0D);
            if (mob.getDistanceSq(target.posX, target.posY, target.posZ) > visibilityDistance * visibilityDistance) {
                return false;
            }
        }
        return !checkLineOfSight || mob.getEntitySenses()
            .canSee(target);
    }

    /** How visible the target is: less when sneaking or invisible, half with a piglin head for piglins. */
    private static double visibilityPercent(EntityLivingBase target, net.minecraft.entity.Entity targeting) {
        double v = 1.0D;
        if (target.isSneaking()) {
            v *= 0.8D;
        }
        if (target.isInvisible()) {
            float cover = target instanceof EntityPlayer ? ((EntityPlayer) target).getArmorVisibility() : 0.0F;
            if (cover < 0.1F) {
                cover = 0.1F;
            }
            v *= 0.7D * cover;
        }
        if (targeting instanceof com.futureold.entity.EntityModPiglin
            && com.futureold.block.BlockDragonHead.ItemDragonHead.worn(target, "piglin_head")) {
            v *= 0.5D;
        }
        return Math.min(Math.max(v, 0.0D), 10.0D);
    }

    /** The nearest player the conditions allow (from the mob's eyes). */
    public static EntityPlayer nearestPlayer(MobAi ai, boolean combat, double range, boolean checkLineOfSight,
        boolean testInvisible, Predicate<EntityLivingBase> selector) {
        EntityCreature mob = ai.mob;
        double eyeY = LookControl.eyeY(mob);
        EntityPlayer best = null;
        double bestDist = -1.0D;
        for (Object o : mob.worldObj.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (test(ai, p, combat, range, checkLineOfSight, testInvisible, selector)) {
                double d = p.getDistanceSq(mob.posX, eyeY, mob.posZ);
                if (bestDist == -1.0D || d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
        }
        return best;
    }

    /** True if the target is within melee reach, counting the mount's box when riding. */
    public static boolean isWithinMeleeAttackRange(EntityCreature mob, EntityLivingBase target) {
        double reach = Math.sqrt(2.04F) - 0.6F;
        if (mob instanceof AiMob) {
            reach -= ((AiMob) mob).attackBoxDeflate();
        }
        return attackBoundingBox(mob).expand(reach, 0.0D, reach)
            .intersectsWith(target.boundingBox);
    }

    /** Mob.getAttackBoundingBox: its box, as wide as its mount's too while it rides. */
    public static net.minecraft.util.AxisAlignedBB attackBoundingBox(EntityCreature mob) {
        net.minecraft.entity.Entity vehicle = mob.ridingEntity;
        if (vehicle instanceof com.futureold.entity.EntityBoatSeat
            && ((com.futureold.entity.EntityBoatSeat) vehicle).vehicle() != null) {
            vehicle = ((com.futureold.entity.EntityBoatSeat) vehicle).vehicle();
        }
        net.minecraft.util.AxisAlignedBB own = mob.boundingBox;
        if (vehicle == null) {
            return own;
        }
        net.minecraft.util.AxisAlignedBB mount = vehicle.boundingBox;
        return net.minecraft.util.AxisAlignedBB.getBoundingBox(
            Math.min(own.minX, mount.minX),
            own.minY,
            Math.min(own.minZ, mount.minZ),
            Math.max(own.maxX, mount.maxX),
            own.maxY,
            Math.max(own.maxZ, mount.maxZ));
    }

    // ------------------------------------------------------------------ goals

    /** 26.3's MeleeAttackGoal: goes after its target and hits it when in reach, once a second. */
    public static class MeleeAttack extends Goal {

        protected final MobAi ai;
        protected final EntityCreature mob;
        private final double speedModifier;
        private final boolean followingTargetEvenIfNotSeen;
        private Path path;
        private double pathedTargetX;
        private double pathedTargetY;
        private double pathedTargetZ;
        private int ticksUntilNextPathRecalculation;
        private int ticksUntilNextAttack;
        private long lastCanUseCheck;
        private final int attackInterval;

        public MeleeAttack(MobAi ai, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            this(ai, speedModifier, followingTargetEvenIfNotSeen, 20);
        }

        /** 26.4's MeleeAttackGoal with its own attack interval (the frostbite's 30). */
        public MeleeAttack(MobAi ai, double speedModifier, boolean followingTargetEvenIfNotSeen, int attackInterval) {
            this.ai = ai;
            this.mob = ai.mob;
            this.speedModifier = speedModifier;
            this.followingTargetEvenIfNotSeen = followingTargetEvenIfNotSeen;
            this.attackInterval = attackInterval;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            long time = this.mob.worldObj.getTotalWorldTime();
            if (time - this.lastCanUseCheck < 20L) {
                return false;
            }
            this.lastCanUseCheck = time;
            EntityLivingBase target = this.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                return false;
            }
            this.path = this.ai.navigation.createPath(target, 0);
            return this.path != null || isWithinMeleeAttackRange(this.mob, target);
        }

        @Override
        public boolean canContinueToUse() {
            EntityLivingBase target = this.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                return false;
            }
            if (!this.followingTargetEvenIfNotSeen) {
                return !this.ai.navigation.isDone();
            }
            if (!this.mob.isWithinHomeDistance(
                net.minecraft.util.MathHelper.floor_double(target.posX),
                net.minecraft.util.MathHelper.floor_double(target.posY),
                net.minecraft.util.MathHelper.floor_double(target.posZ))) {
                return false;
            }
            return !(target instanceof EntityPlayer && ((EntityPlayer) target).capabilities.disableDamage);
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.path, this.speedModifier);
            this.ticksUntilNextPathRecalculation = 0;
            this.ticksUntilNextAttack = 0;
        }

        @Override
        public void stop() {
            EntityLivingBase target = this.ai.getTarget();
            if (target instanceof EntityPlayer && ((EntityPlayer) target).capabilities.disableDamage) {
                this.ai.setTarget(null);
            }
            this.ai.navigation.stop();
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
            this.ai.lookControl.setLookAt(target, 30.0F, 30.0F);
            this.ticksUntilNextPathRecalculation = Math.max(this.ticksUntilNextPathRecalculation - 1, 0);
            if ((this.followingTargetEvenIfNotSeen || this.mob.getEntitySenses()
                .canSee(target))
                && this.ticksUntilNextPathRecalculation <= 0
                && (this.pathedTargetX == 0.0D && this.pathedTargetY == 0.0D && this.pathedTargetZ == 0.0D
                    || target.getDistanceSq(this.pathedTargetX, this.pathedTargetY, this.pathedTargetZ) >= 1.0D
                    || this.mob.getRNG()
                        .nextFloat() < 0.05F)) {
                this.pathedTargetX = target.posX;
                this.pathedTargetY = target.boundingBox.minY;
                this.pathedTargetZ = target.posZ;
                this.ticksUntilNextPathRecalculation = 4 + this.mob.getRNG()
                    .nextInt(7);
                double targetDistanceSqr = this.mob.getDistanceSqToEntity(target);
                if (targetDistanceSqr > 1024.0D) {
                    this.ticksUntilNextPathRecalculation += 10;
                } else if (targetDistanceSqr > 256.0D) {
                    this.ticksUntilNextPathRecalculation += 5;
                }
                if (!this.ai.navigation.moveTo(target, 0, this.speedModifier)) {
                    this.ticksUntilNextPathRecalculation += 15;
                }
                this.ticksUntilNextPathRecalculation = adjustedTickDelay(this.ticksUntilNextPathRecalculation);
            }
            this.ticksUntilNextAttack = Math.max(this.ticksUntilNextAttack - 1, 0);
            checkAndPerformAttack(target);
        }

        /** checkAndPerformAttack: when it may, a swing and a hit. */
        protected void checkAndPerformAttack(EntityLivingBase target) {
            if (canPerformAttack(target)) {
                resetAttackCooldown();
                this.mob.swingItem();
                this.mob.attackEntityAsMob(target);
            }
        }

        /** resetAttackCooldown: its interval (a second) until the next. */
        protected void resetAttackCooldown() {
            this.ticksUntilNextAttack = adjustedTickDelay(this.attackInterval);
        }

        /** isTimeToAttack: the wait over. */
        protected boolean isTimeToAttack() {
            return this.ticksUntilNextAttack <= 0;
        }

        /** canPerformAttack: its time come, in reach and in sight. */
        protected boolean canPerformAttack(EntityLivingBase target) {
            return isTimeToAttack() && isWithinMeleeAttackRange(this.mob, target)
                && this.mob.getEntitySenses()
                    .canSee(target);
        }

        /** MeleeAttackGoal.getTicksUntilNextAttack. */
        protected int getTicksUntilNextAttack() {
            return this.ticksUntilNextAttack;
        }

        /** MeleeAttackGoal.getAttackInterval: its interval (a second). */
        protected int getAttackInterval() {
            return adjustedTickDelay(this.attackInterval);
        }
    }

    /** Follows a player holding its food, stopping 2.5 blocks away. */
    public static class Tempt extends Goal {

        protected final MobAi ai;
        private final double speedModifier;
        private final Predicate<ItemStack> items;
        private final boolean canScare;
        private final double stopDistance;
        /** The mob's TEMPT_RANGE (10, the attribute's default; the happy ghast's 16). */
        private final double temptRange;
        private double px;
        private double py;
        private double pz;
        private double pRotX;
        private double pRotY;
        protected EntityPlayer player;
        private int calmDown;
        private boolean isRunning;

        public Tempt(MobAi ai, double speedModifier, Predicate<ItemStack> items) {
            this(ai, speedModifier, items, false);
        }

        public Tempt(MobAi ai, double speedModifier, Predicate<ItemStack> items, boolean canScare) {
            this(ai, speedModifier, items, canScare, 2.5D, 10.0D);
        }

        public Tempt(MobAi ai, double speedModifier, Predicate<ItemStack> items, boolean canScare,
            double stopDistance, double temptRange) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            this.items = items;
            this.canScare = canScare;
            this.stopDistance = stopDistance;
            this.temptRange = temptRange;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            if (this.calmDown > 0) {
                this.calmDown--;
                return false;
            }
            this.player = nearestPlayer(this.ai, false, this.temptRange, false, true, p -> {
                ItemStack held = ((EntityPlayer) p).getHeldItem();
                return held != null && this.items.test(held);
            });
            return this.player != null;
        }

        @Override
        public boolean canContinueToUse() {
            if (canScare()) {
                if (this.ai.mob.getDistanceSqToEntity(this.player) < 36.0D) {
                    if (this.player.getDistanceSq(this.px, this.py, this.pz) > 0.010000000000000002D) {
                        return false;
                    }
                    if (Math.abs(this.player.rotationPitch - this.pRotX) > 5.0D
                        || Math.abs(this.player.rotationYaw - this.pRotY) > 5.0D) {
                        return false;
                    }
                } else {
                    this.px = this.player.posX;
                    this.py = this.player.posY;
                    this.pz = this.player.posZ;
                }
                this.pRotX = this.player.rotationPitch;
                this.pRotY = this.player.rotationYaw;
            }
            return canUse();
        }

        protected boolean canScare() {
            return this.canScare;
        }

        @Override
        public void start() {
            this.px = this.player.posX;
            this.py = this.player.posY;
            this.pz = this.player.posZ;
            this.isRunning = true;
        }

        @Override
        public void stop() {
            this.player = null;
            stopNavigation();
            this.calmDown = reducedTickDelay(100);
            this.isRunning = false;
        }

        @Override
        public void tick() {
            this.ai.lookControl
                .setLookAt(this.player, this.ai.owner.getMaxHeadYRot() + 20, this.ai.owner.getMaxHeadXRot());
            if (this.ai.mob.getDistanceSqToEntity(this.player) < this.stopDistance * this.stopDistance) {
                stopNavigation();
            } else {
                navigateTowards(this.player);
            }
        }

        protected void stopNavigation() {
            this.ai.navigation.stop();
        }

        protected void navigateTowards(EntityPlayer player) {
            this.ai.navigation.moveTo(player, this.speedModifier);
        }

        public boolean isRunning() {
            return this.isRunning;
        }
    }

    /** Tempt for mobs without pathfinding, like the happy ghast. */
    public static class TemptForNonPathfinders extends Tempt {

        private final double speed;

        public TemptForNonPathfinders(MobAi ai, double speedModifier, Predicate<ItemStack> items, boolean canScare,
            double stopDistance, double temptRange) {
            super(ai, speedModifier, items, canScare, stopDistance, temptRange);
            this.speed = speedModifier;
        }

        @Override
        protected void stopNavigation() {
            this.ai.moveControl.setWait();
        }

        @Override
        protected void navigateTowards(EntityPlayer player) {
            EntityCreature mob = this.ai.mob;
            double f = mob.getRNG()
                .nextDouble();
            double x = mob.posX + (player.posX - mob.posX) * f;
            double y = mob.boundingBox.minY + (LookControl.eyeY(player) - mob.boundingBox.minY) * f;
            double z = mob.posZ + (player.posZ - mob.posZ) * f;
            this.ai.moveControl.setWantedPosition(x, y, z, this.speed);
        }
    }

    /** Floats to a random place within 16 blocks, as the ghast does. */
    public static class RandomFloatAround extends Goal {

        private final MobAi ai;
        private final int distanceToBlocks;

        public RandomFloatAround(MobAi ai, int distanceToBlocks) {
            this.ai = ai;
            this.distanceToBlocks = distanceToBlocks;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            MoveControl moveControl = this.ai.moveControl;
            if (!moveControl.hasWanted()) {
                return true;
            }
            EntityCreature mob = this.ai.mob;
            double xd = moveControl.getWantedX() - mob.posX;
            double yd = moveControl.getWantedY() - mob.posY;
            double zd = moveControl.getWantedZ() - mob.posZ;
            double dd = xd * xd + yd * yd + zd * zd;
            return dd < 1.0D || dd > 3600.0D;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            double[] result = getSuitableFlyToPosition(this.ai.mob, this.distanceToBlocks);
            this.ai.moveControl.setWantedPosition(result[0], result[1], result[2], 1.0D);
        }

        public static double[] getSuitableFlyToPosition(EntityCreature mob, int distanceToBlocks) {
            World level = mob.worldObj;
            java.util.Random random = mob.getRNG();
            double[] result = null;
            for (int i = 0; i < 64; i++) {
                result = chooseRandomPositionWithRestriction(mob, random);
                if (result != null && isGoodTarget(level, result, distanceToBlocks)) {
                    return result;
                }
            }
            if (result == null) {
                result = chooseRandomPosition(mob, random);
            }
            int x = MathHelper.floor_double(result[0]);
            int y = MathHelper.floor_double(result[1]);
            int z = MathHelper.floor_double(result[2]);
            int heightY = motionBlockingHeight(level, x, z);
            if (heightY < y && heightY > com.futureold.compat.Height.minY(level)) {
                result = new double[] { result[0], mob.posY - Math.abs(mob.posY - result[1]), result[2] };
            }
            return result;
        }

        /** Height above the highest motion-blocking block. */
        public static int motionBlockingHeight(World level, int x, int z) {
            int minY = com.futureold.compat.Height.minY(level);
            if (com.futureold.compat.Height.isCubic(level)) {
                int top = com.futureold.compat.Height.cubicSurfaceTop(level, x, z);
                return top == Integer.MIN_VALUE ? minY : top;
            }
            if (!level.blockExists(x, minY, z)) {
                return minY;
            }
            for (int y = com.futureold.compat.Height.maxY(level); y >= minY; y--) {
                net.minecraft.block.Block b = level.getBlock(x, y, z);
                if (b.getMaterial()
                    .blocksMovement()
                    || b.getMaterial()
                        .isLiquid()
                    || com.futureold.waterlog.Waterlog.isWaterlogged(level, x, y, z)) {
                    return y + 1;
                }
            }
            return minY;
        }

        private static boolean isGoodTarget(World level, double[] target, int distanceToBlocks) {
            if (distanceToBlocks <= 0) {
                return true;
            }
            int x = MathHelper.floor_double(target[0]);
            int y = MathHelper.floor_double(target[1]);
            int z = MathHelper.floor_double(target[2]);
            if (!level.isAirBlock(x, y, z)) {
                return false;
            }
            for (net.minecraftforge.common.util.ForgeDirection dir : net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
                for (int i = 1; i < distanceToBlocks; i++) {
                    if (!level.isAirBlock(x + dir.offsetX * i, y + dir.offsetY * i, z + dir.offsetZ * i)) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static double[] chooseRandomPosition(EntityCreature mob, java.util.Random random) {
            double x = mob.posX + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            double y = mob.posY + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            double z = mob.posZ + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            return new double[] { x, y, z };
        }

        private static double[] chooseRandomPositionWithRestriction(EntityCreature mob, java.util.Random random) {
            double[] target = chooseRandomPosition(mob, random);
            return mob.hasHome() && !mob.isWithinHomeDistance(
                MathHelper.floor_double(target[0]),
                MathHelper.floor_double(target[1]),
                MathHelper.floor_double(target[2])) ? null : target;
        }
    }

    /** 26.3's BreedGoal: an animal in love goes to another of its kind in love within 8 and, after 3 s, breeds. */
    public static class Breed extends Goal {

        protected final MobAi ai;
        protected final EntityAnimal animal;
        private final double speedModifier;
        protected EntityAnimal partner;
        private int loveTime;

        public Breed(MobAi ai, double speedModifier) {
            this.ai = ai;
            this.animal = (EntityAnimal) ai.mob;
            this.speedModifier = speedModifier;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            if (!this.animal.isInLove()) {
                return false;
            }
            this.partner = getFreePartner();
            return this.partner != null;
        }

        @Override
        public boolean canContinueToUse() {
            return this.partner.isEntityAlive() && this.partner.isInLove() && this.loveTime < 60;
        }

        @Override
        public void stop() {
            this.partner = null;
            this.loveTime = 0;
        }

        @Override
        public void tick() {
            this.ai.lookControl.setLookAt(this.partner, 10.0F, this.ai.owner.getMaxHeadXRot());
            this.ai.navigation.moveTo(this.partner, this.speedModifier);
            this.loveTime++;
            if (this.loveTime >= adjustedTickDelay(60) && this.animal.getDistanceSqToEntity(this.partner) < 9.0D) {
                breed();
            }
        }

        /** breed: Animal.spawnChildFromBreeding (the turtle's gets an egg instead). */
        protected void breed() {
            spawnChildFromBreeding(this.animal, this.partner);
        }

        private EntityAnimal getFreePartner() {
            List<?> animals = this.animal.worldObj
                .getEntitiesWithinAABB(this.animal.getClass(), this.animal.boundingBox.expand(8.0D, 8.0D, 8.0D));
            double dist = Double.MAX_VALUE;
            EntityAnimal best = null;
            for (Object o : animals) {
                EntityAnimal other = (EntityAnimal) o;
                if (other != this.animal && other.isEntityAlive()
                    && this.animal.canMateWith(other)
                    && this.animal.getDistanceSqToEntity(other) < dist) {
                    best = other;
                    dist = this.animal.getDistanceSqToEntity(other);
                }
            }
            return best;
        }
    }

    /** Animal.spawnChildFromBreeding: a baby at the parent, the parents' 5 min wait, hearts, 1 to 7 experience. */
    public static void spawnChildFromBreeding(EntityAnimal parent, EntityAnimal partner) {
        EntityAgeable child = parent.createChild(partner);
        if (child != null) {
            child.setGrowingAge(-24000);
            child.setLocationAndAngles(parent.posX, parent.posY, parent.posZ, 0.0F, 0.0F);
        }
        parent.setGrowingAge(6000);
        partner.setGrowingAge(6000);
        parent.resetInLove();
        partner.resetInLove();
        parent.worldObj.setEntityState(parent, (byte) 18);
        if (child != null) {
            parent.worldObj.spawnEntityInWorld(child);
        }
        com.futureold.advancement.Triggers.bred(parent, partner, child);
        if (parent.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobLoot")) {
            parent.worldObj.spawnEntityInWorld(
                new EntityXPOrb(
                    parent.worldObj,
                    parent.posX,
                    parent.posY,
                    parent.posZ,
                    parent.getRNG()
                        .nextInt(7) + 1));
        }
    }

    /** 26.3's FollowParentGoal: a baby goes to the nearest grown one of its kind (8 about, 4 up and down). */
    public static class FollowParent extends Goal {

        private final MobAi ai;
        private final EntityAgeable animal;
        private final double speedModifier;
        private EntityAgeable parent;
        private int timeToRecalcPath;

        public FollowParent(MobAi ai, double speedModifier) {
            this.ai = ai;
            this.animal = (EntityAgeable) ai.mob;
            this.speedModifier = speedModifier;
        }

        @Override
        public boolean canUse() {
            if (this.animal.getGrowingAge() >= 0) {
                return false;
            }
            List<?> parents = this.animal.worldObj
                .getEntitiesWithinAABB(this.animal.getClass(), this.animal.boundingBox.expand(8.0D, 4.0D, 8.0D));
            EntityAgeable closest = null;
            double closestDistSqr = Double.MAX_VALUE;
            for (Object o : parents) {
                EntityAgeable p = (EntityAgeable) o;
                if (p.getGrowingAge() >= 0) {
                    double d = this.animal.getDistanceSqToEntity(p);
                    if (!(d > closestDistSqr)) {
                        closestDistSqr = d;
                        closest = p;
                    }
                }
            }
            if (closest == null || closestDistSqr < 9.0D) {
                return false;
            }
            this.parent = closest;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.animal.getGrowingAge() >= 0 || !this.parent.isEntityAlive()) {
                return false;
            }
            double d = this.animal.getDistanceSqToEntity(this.parent);
            return !(d < 9.0D) && !(d > 256.0D);
        }

        @Override
        public void start() {
            this.timeToRecalcPath = 0;
        }

        @Override
        public void stop() {
            this.parent = null;
        }

        @Override
        public void tick() {
            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = adjustedTickDelay(10);
                this.ai.navigation.moveTo(this.parent, this.speedModifier);
            }
        }
    }

    /** 26.3's FloatGoal: in water deeper than the mob's jump threshold, or lava, it jumps 4 ticks in 5. */
    public static class Float extends Goal {

        private final MobAi ai;

        public Float(MobAi ai) {
            this.ai = ai;
            setFlags(JUMP);
            ai.navigation.setCanFloat(true);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            // getFluidJumpThreshold: none for mobs whose eyes are lower than 0.4
            double threshold = mob.getEyeHeight() < 0.4F ? 0.0D : 0.4D;
            return waterHeight(mob) > threshold || mob.handleLavaMovement();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (this.ai.mob.getRNG()
                .nextFloat() < 0.8F) {
                this.ai.jump();
            }
        }
    }

    /** 26.3's TargetGoal: keeps a target in follow range, and in sight unless lost for long enough. */
    public abstract static class TargetGoal extends Goal {

        protected final MobAi ai;
        protected final boolean mustSee;
        private int unseenTicks;
        protected EntityLivingBase targetMob;
        protected int unseenMemoryTicks = 60;

        protected TargetGoal(MobAi ai, boolean mustSee) {
            this.ai = ai;
            this.mustSee = mustSee;
        }

        /** getFollowDistance: the follow range (some goals look less far). */
        protected double getFollowDistance() {
            return this.ai.followRange();
        }

        /** setUnseenMemoryTicks: how long a target out of sight is kept. */
        public TargetGoal setUnseenMemoryTicks(int ticks) {
            this.unseenMemoryTicks = ticks;
            return this;
        }

        @Override
        public boolean canContinueToUse() {
            EntityLivingBase target = this.ai.getTarget();
            if (target == null) {
                target = this.targetMob;
            }
            if (target == null || !canAttack(target) || this.ai.mob.isOnSameTeam(target)) {
                return false;
            }
            double within = getFollowDistance();
            if (this.ai.mob.getDistanceSqToEntity(target) > within * within) {
                return false;
            }
            if (this.mustSee) {
                if (this.ai.mob.getEntitySenses()
                    .canSee(target)) {
                    this.unseenTicks = 0;
                } else if (++this.unseenTicks > reducedTickDelay(this.unseenMemoryTicks)) {
                    return false;
                }
            }
            this.ai.setTarget(target);
            return true;
        }

        @Override
        public void start() {
            this.unseenTicks = 0;
        }

        @Override
        public void stop() {
            this.ai.setTarget(null);
            this.targetMob = null;
        }
    }

    /** Targets what hurt it last and may alert others of its kind nearby. */
    public static class HurtByTarget extends TargetGoal {

        private boolean alertSameType;
        private int timestamp;
        private final Class<?>[] toIgnoreDamage;

        /** Hurt by one of these kinds, it does not answer. */
        public HurtByTarget(MobAi ai, Class<?>... ignoreDamageFromTheseTypes) {
            super(ai, true);
            this.toIgnoreDamage = ignoreDamageFromTheseTypes;
            setFlags(TARGET);
        }

        public HurtByTarget setAlertOthers() {
            this.alertSameType = true;
            return this;
        }

        @Override
        public boolean canUse() {
            int ts = this.ai.mob.func_142015_aE();
            EntityLivingBase lastHurtByMob = this.ai.mob.getAITarget();
            if (ts != this.timestamp && lastHurtByMob != null) {
                for (Class<?> ignoreClass : this.toIgnoreDamage) {
                    if (ignoreClass.isAssignableFrom(lastHurtByMob.getClass())) {
                        return false;
                    }
                }
                return test(this.ai, lastHurtByMob, true, 0.0D, false, false, null) && this.ai.mob.isWithinHomeDistance(
                    net.minecraft.util.MathHelper.floor_double(lastHurtByMob.posX),
                    net.minecraft.util.MathHelper.floor_double(lastHurtByMob.posY),
                    net.minecraft.util.MathHelper.floor_double(lastHurtByMob.posZ));
            }
            return false;
        }

        @Override
        public void start() {
            this.ai.setTarget(this.ai.mob.getAITarget());
            this.targetMob = this.ai.getTarget();
            this.timestamp = this.ai.mob.func_142015_aE();
            this.unseenMemoryTicks = 300;
            if (this.alertSameType) {
                alertOthers();
            }
            super.start();
        }

        protected void alertOthers() {
            EntityCreature mob = this.ai.mob;
            double within = getFollowDistance();
            AxisAlignedBB box = AxisAlignedBB
                .getBoundingBox(mob.posX, mob.posY, mob.posZ, mob.posX + 1.0D, mob.posY + 1.0D, mob.posZ + 1.0D)
                .expand(within, 10.0D, within);
            for (Object o : mob.worldObj.getEntitiesWithinAABB(mob.getClass(), box)) {
                EntityCreature other = (EntityCreature) o;
                if (mob != other && ((AiMob) other).ai()
                    .getTarget() == null && !other.isOnSameTeam(mob.getAITarget())) {
                    alertOther(other, mob.getAITarget());
                }
            }
        }

        protected void alertOther(EntityCreature other, EntityLivingBase hurtByMob) {
            ((AiMob) other).ai()
                .setTarget(hurtByMob);
        }
    }

    /** Now and then targets the nearest visible attackable entity of a kind. */
    public static class NearestAttackableTarget extends TargetGoal {

        protected final Class<? extends EntityLivingBase> targetType;
        protected final int randomInterval;
        protected EntityLivingBase target;
        private final Predicate<EntityLivingBase> selector;

        public NearestAttackableTarget(MobAi ai, Class<? extends EntityLivingBase> targetType, boolean mustSee) {
            this(ai, targetType, 10, mustSee, null);
        }

        public NearestAttackableTarget(MobAi ai, Class<? extends EntityLivingBase> targetType, int randomInterval,
            boolean mustSee, Predicate<EntityLivingBase> selector) {
            super(ai, mustSee);
            this.targetType = targetType;
            this.randomInterval = reducedTickDelay(randomInterval);
            this.selector = selector;
            setFlags(TARGET);
        }

        @Override
        public boolean canUse() {
            if (this.randomInterval > 0 && this.ai.mob.getRNG()
                .nextInt(this.randomInterval) != 0) {
                return false;
            }
            findTarget();
            return this.target != null;
        }

        /** Where it looks for targets other than players: its box grown by the follow range. */
        protected AxisAlignedBB getTargetSearchArea(double followDistance) {
            return this.ai.mob.boundingBox.expand(followDistance, followDistance, followDistance);
        }

        /** The players, or the entities of its kind in its search area, nearest its eyes. */
        protected void findTarget() {
            double range = getFollowDistance();
            if (EntityPlayer.class.isAssignableFrom(this.targetType)) {
                this.target = nearestPlayer(this.ai, true, range, true, true, this.selector);
                return;
            }
            EntityCreature mob = this.ai.mob;
            double eyeY = LookControl.eyeY(mob);
            this.target = null;
            double best = -1.0D;
            for (Object o : mob.worldObj.getEntitiesWithinAABB(this.targetType, getTargetSearchArea(range))) {
                EntityLivingBase e = (EntityLivingBase) o;
                if (test(this.ai, e, true, range, true, true, this.selector)) {
                    double d = e.getDistanceSq(mob.posX, eyeY, mob.posZ);
                    if (best == -1.0D || d < best) {
                        best = d;
                        this.target = e;
                    }
                }
            }
        }

        @Override
        public void start() {
            this.ai.setTarget(this.target);
            super.start();
        }
    }

    /** NearestAttackableTargetGoal of players. */
    public static class NearestAttackablePlayer extends NearestAttackableTarget {

        public NearestAttackablePlayer(MobAi ai, int randomInterval, boolean mustSee,
            Predicate<EntityLivingBase> selector) {
            super(ai, EntityPlayer.class, randomInterval, mustSee, selector);
        }
    }

    /** Jumps out of powder snow it can walk on. */
    public static class ClimbOnTopOfPowderSnow extends Goal {

        private final MobAi ai;

        public ClimbOnTopOfPowderSnow(MobAi ai) {
            this.ai = ai;
            setFlags(JUMP);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            if (!com.futureold.block.BlockPowderSnow.wasIn(mob)
                || !com.futureold.block.BlockPowderSnow.canWalkOn(mob)) {
                return false;
            }
            int x = MathHelper.floor_double(mob.posX);
            int y = MathHelper.floor_double(mob.posY) + 1;
            int z = MathHelper.floor_double(mob.posZ);
            return mob.worldObj.getBlock(x, y, z) instanceof com.futureold.block.BlockPowderSnow
                || Double.isNaN(WalkNodeEvaluator.collisionTop(mob.worldObj, x, y, z));
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            this.ai.jump();
        }
    }

    /** The damage types of 26.3's panic_causes that 1.7.10 (and the mod) has. */
    private static final java.util.Set<String> PANIC_CAUSES = new java.util.HashSet<>(
        java.util.Arrays.asList(
            "cactus",
            "freeze",
            "hotFloor",
            com.futureold.entity.SulfurCubes.HOT,
            "inFire",
            "lava",
            "onFire",
            "arrow",
            "explosion",
            "explosion.player",
            "fireball",
            "indirectMagic",
            "magic",
            "mob",
            "player",
            "mace_smash",
            "sting",
            "thrown",
            "wither"));

    public static boolean isPanicCause(DamageSource source) {
        return PANIC_CAUSES.contains(source.getDamageType());
    }

    /** The panic damage types that 1.7.10 has: cactus, freezing, hot floor, fire, lava. */
    private static final java.util.Set<String> PANIC_ENVIRONMENTAL_CAUSES = new java.util.HashSet<>(
        java.util.Arrays
            .asList("cactus", "freeze", "hotFloor", com.futureold.entity.SulfurCubes.HOT, "inFire", "lava", "onFire"));

    public static boolean isPanicEnvironmentalCause(DamageSource source) {
        return PANIC_ENVIRONMENTAL_CAUSES.contains(source.getDamageType());
    }

    /** Runs to a random place when hurt, or to water when burning. */
    public static class Panic extends Goal {

        protected final MobAi ai;
        protected final double speedModifier;
        protected double posX;
        protected double posY;
        protected double posZ;
        protected boolean isRunning;

        public Panic(MobAi ai, double speedModifier) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            if (!shouldPanic()) {
                return false;
            }
            if (this.ai.mob.isBurning()) {
                int[] water = lookForWater(5);
                if (water != null) {
                    this.posX = water[0];
                    this.posY = water[1];
                    this.posZ = water[2];
                    return true;
                }
            }
            return findRandomPosition();
        }

        protected boolean shouldPanic() {
            DamageSource source = this.ai.getLastDamageSource();
            return source != null && isPanicCause(source);
        }

        protected boolean findRandomPosition() {
            Vec3 pos = RandomPos.defaultPos(this.ai.owner, 5, 4);
            if (pos == null) {
                return false;
            }
            this.posX = pos.xCoord;
            this.posY = pos.yCoord;
            this.posZ = pos.zCoord;
            return true;
        }

        public boolean isRunning() {
            return this.isRunning;
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.posX, this.posY, this.posZ, this.speedModifier);
            this.isRunning = true;
        }

        @Override
        public void stop() {
            this.isRunning = false;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.ai.navigation.isDone();
        }

        /** Water nearest by Manhattan distance (1 up and down), if the mob's cell has no collision. */
        protected int[] lookForWater(int xzDist) {
            EntityCreature mob = this.ai.mob;
            World world = mob.worldObj;
            int x = MathHelper.floor_double(mob.posX);
            int y = MathHelper.floor_double(mob.posY);
            int z = MathHelper.floor_double(mob.posZ);
            if (!Double.isNaN(WalkNodeEvaluator.collisionTop(world, x, y, z))) {
                return null;
            }
            for (int d = 0; d <= xzDist * 2 + 1; d++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -xzDist; dx <= xzDist; dx++) {
                        for (int dz = -xzDist; dz <= xzDist; dz++) {
                            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == d
                                && RandomPos.isWater(world, x + dx, y + dy, z + dz)) {
                                return new int[] { x + dx, y + dy, z + dz };
                            }
                        }
                    }
                }
            }
            return null;
        }
    }

    /** Mob.hasControllingPassenger: a mob rides it. */
    static boolean hasControllingPassenger(EntityCreature mob) {
        return mob.riddenByEntity instanceof net.minecraft.entity.EntityLiving;
    }

    /** Now and then walks to a random place within 10 blocks. */
    public static class RandomStroll extends Goal {

        protected final MobAi ai;
        protected double wantedX;
        protected double wantedY;
        protected double wantedZ;
        protected final double speedModifier;
        protected int interval;
        protected boolean forceTrigger;
        private final boolean checkNoActionTime;

        public RandomStroll(MobAi ai, double speedModifier) {
            this(ai, speedModifier, 120, true);
        }

        public RandomStroll(MobAi ai, double speedModifier, int interval, boolean checkNoActionTime) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            this.interval = interval;
            this.checkNoActionTime = checkNoActionTime;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            if (hasControllingPassenger(this.ai.mob)) {
                return false;
            }
            if (!this.forceTrigger) {
                if (this.checkNoActionTime && this.ai.mob.getAge() >= 100) {
                    return false;
                }
                if (this.ai.mob.getRNG()
                    .nextInt(reducedTickDelay(this.interval)) != 0) {
                    return false;
                }
            }
            Vec3 pos = getPosition();
            if (pos == null) {
                return false;
            }
            this.wantedX = pos.xCoord;
            this.wantedY = pos.yCoord;
            this.wantedZ = pos.zCoord;
            this.forceTrigger = false;
            return true;
        }

        protected Vec3 getPosition() {
            return RandomPos.defaultPos(this.ai.owner, 10, 7);
        }

        @Override
        public boolean canContinueToUse() {
            return !this.ai.navigation.isDone() && !hasControllingPassenger(this.ai.mob);
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.wantedX, this.wantedY, this.wantedZ, this.speedModifier);
        }

        @Override
        public void stop() {
            this.ai.navigation.stop();
        }

        public void trigger() {
            this.forceTrigger = true;
        }

        public void setInterval(int interval) {
            this.interval = interval;
        }
    }

    /** Walks back toward its home when outside it. */
    public static class MoveTowardsRestriction extends Goal {

        private final MobAi ai;
        private double wantedX;
        private double wantedY;
        private double wantedZ;
        private final double speedModifier;

        public MoveTowardsRestriction(MobAi ai, double speedModifier) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            if (mob.isWithinHomeDistanceCurrentPosition()) {
                return false;
            }
            net.minecraft.util.ChunkCoordinates home = mob.getHomePosition();
            Vec3 pos = RandomPos.defaultPosTowards(
                this.ai.owner,
                16,
                7,
                Vec3.createVectorHelper(home.posX + 0.5D, home.posY, home.posZ + 0.5D),
                Math.PI / 2.0D);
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
    }

    /** 26.3's WaterAvoidingRandomStrollGoal: on land mostly (out of water, always) to a place out of water. */
    public static class WaterAvoidingRandomStroll extends RandomStroll {

        protected final float probability;

        public WaterAvoidingRandomStroll(MobAi ai, double speedModifier, float probability) {
            super(ai, speedModifier);
            this.probability = probability;
        }

        @Override
        protected Vec3 getPosition() {
            if (this.ai.mob.isInWater()) {
                Vec3 pos = RandomPos.landPos(this.ai.owner, 15, 7);
                return pos == null ? super.getPosition() : pos;
            }
            return this.ai.mob.getRNG()
                .nextFloat() >= this.probability ? RandomPos.landPos(this.ai.owner, 10, 7) : super.getPosition();
        }
    }

    /** Picks a random flying spot nearby, avoiding water. */
    public static class WaterAvoidingRandomFlying extends WaterAvoidingRandomStroll {

        public WaterAvoidingRandomFlying(MobAi ai, double speedModifier) {
            super(ai, speedModifier, 0.001F);
        }

        @Override
        protected Vec3 getPosition() {
            // getViewVector(0): its look by its rotations
            EntityCreature mob = this.ai.mob;
            float yaw = mob.rotationYaw * (float) (Math.PI / 180.0D);
            float pitch = mob.rotationPitch * (float) (Math.PI / 180.0D);
            double xDir = -MathHelper.sin(yaw) * MathHelper.cos(pitch);
            double zDir = MathHelper.cos(yaw) * MathHelper.cos(pitch);
            Vec3 ground = RandomPos.hover(this.ai.owner, 8, 7, xDir, zDir, (float) (Math.PI / 2), 3, 1);
            return ground != null ? ground
                : RandomPos.airAndWater(this.ai.owner, 8, 4, -2, xDir, zDir, (float) (Math.PI / 2));
        }
    }

    /** Follows a mob of another kind nearby, stopping close to it. */
    public static class FollowMob extends Goal {

        private final MobAi ai;
        private final double speedModifier;
        private final float stopDistance;
        private final float areaSize;
        private net.minecraft.entity.EntityLiving followingMob;
        private int timeToRecalcPath;
        private float oldWaterCost;

        public FollowMob(MobAi ai, double speedModifier, float stopDistance, float areaSize) {
            this.ai = ai;
            this.speedModifier = speedModifier;
            this.stopDistance = stopDistance;
            this.areaSize = areaSize;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            for (Object o : mob.worldObj.getEntitiesWithinAABB(
                net.minecraft.entity.EntityLiving.class,
                mob.boundingBox.expand(this.areaSize, this.areaSize, this.areaSize))) {
                net.minecraft.entity.EntityLiving other = (net.minecraft.entity.EntityLiving) o;
                if (other.getClass() != mob.getClass() && !other.isInvisible()) {
                    this.followingMob = other;
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return this.followingMob != null && !this.ai.navigation.isDone()
                && this.ai.mob.getDistanceSqToEntity(this.followingMob) > this.stopDistance * this.stopDistance;
        }

        @Override
        public void start() {
            this.timeToRecalcPath = 0;
            this.oldWaterCost = this.ai.getPathfindingMalus(PathType.WATER);
            this.ai.setPathfindingMalus(PathType.WATER, 0.0F);
        }

        @Override
        public void stop() {
            this.followingMob = null;
            this.ai.navigation.stop();
            this.ai.setPathfindingMalus(PathType.WATER, this.oldWaterCost);
        }

        @Override
        public void tick() {
            EntityCreature mob = this.ai.mob;
            if (this.followingMob == null || mob.getLeashed()) {
                return;
            }
            this.ai.lookControl.setLookAt(this.followingMob, 10.0F, this.ai.owner.getMaxHeadXRot());
            if (--this.timeToRecalcPath > 0) {
                return;
            }
            this.timeToRecalcPath = adjustedTickDelay(10);
            double xxd = mob.posX - this.followingMob.posX;
            double yyd = mob.posY - this.followingMob.posY;
            double zzd = mob.posZ - this.followingMob.posZ;
            double distSqr = xxd * xxd + yyd * yyd + zzd * zzd;
            if (!(distSqr <= this.stopDistance * this.stopDistance)) {
                this.ai.navigation.moveTo(this.followingMob, this.speedModifier);
                return;
            }
            this.ai.navigation.stop();
            // its distance squared to the stop distance itself (26.3's), or the other looking at its feet
            boolean looksAtIt = false;
            if (this.followingMob instanceof AiMob) {
                LookControl look = ((AiMob) this.followingMob).ai().lookControl;
                looksAtIt = look.getWantedX() == mob.posX && look.getWantedY() == mob.posY
                    && look.getWantedZ() == mob.posZ;
            }
            if (distSqr <= this.stopDistance || looksAtIt) {
                double deltaX = this.followingMob.posX - mob.posX;
                double deltaZ = this.followingMob.posZ - mob.posZ;
                this.ai.navigation.moveTo(mob.posX - deltaX, mob.posY, mob.posZ - deltaZ, this.speedModifier);
            }
        }
    }

    /** EntitySelector.notRiding: an entity that is not riding (on anything that rides) the mob. */
    public static boolean notRiding(Entity mob, Entity target) {
        while (target.ridingEntity != null) {
            target = target.ridingEntity;
            if (target == mob) {
                return false;
            }
        }
        return true;
    }

    /** Now and then looks at the nearest player for 2 to 4 seconds. */
    public static class LookAtPlayer extends Goal {

        protected final MobAi ai;
        protected Entity lookAt;
        protected final float lookDistance;
        private int lookTime;
        protected final float probability;
        private final boolean onlyHorizontal;
        /** lookAtType: players (EntityPlayer), or the living things of a class. */
        protected final Class<? extends EntityLivingBase> lookAtType;

        public LookAtPlayer(MobAi ai, float lookDistance) {
            this(ai, lookDistance, 0.02F);
        }

        public LookAtPlayer(MobAi ai, float lookDistance, float probability) {
            this(ai, lookDistance, probability, false);
        }

        public LookAtPlayer(MobAi ai, float lookDistance, float probability, boolean onlyHorizontal) {
            this(ai, EntityPlayer.class, lookDistance, probability, onlyHorizontal);
        }

        /** LookAtPlayerGoal of another kind (a guardian at guardians). */
        public LookAtPlayer(MobAi ai, Class<? extends EntityLivingBase> lookAtType, float lookDistance,
            float probability) {
            this(ai, lookAtType, lookDistance, probability, false);
        }

        public LookAtPlayer(MobAi ai, Class<? extends EntityLivingBase> lookAtType, float lookDistance,
            float probability, boolean onlyHorizontal) {
            this.ai = ai;
            this.lookAtType = lookAtType;
            this.lookDistance = lookDistance;
            this.probability = probability;
            this.onlyHorizontal = onlyHorizontal;
            setFlags(LOOK);
        }

        @Override
        public boolean canUse() {
            if (this.ai.mob.getRNG()
                .nextFloat() >= this.probability) {
                return false;
            }
            if (this.ai.getTarget() != null) {
                this.lookAt = this.ai.getTarget();
            }
            if (this.lookAtType == EntityPlayer.class) {
                this.lookAt = nearestPlayer(
                    this.ai,
                    false,
                    this.lookDistance,
                    true,
                    true,
                    p -> notRiding(this.ai.mob, p));
            } else {
                // getNearestEntity of those in its box grown by the distance (3 up and down), from its eyes
                EntityCreature mob = this.ai.mob;
                double eyeY = LookControl.eyeY(mob);
                EntityLivingBase best = null;
                double bestDist = -1.0D;
                for (Object o : mob.worldObj.getEntitiesWithinAABB(
                    this.lookAtType,
                    mob.boundingBox.expand(this.lookDistance, 3.0D, this.lookDistance))) {
                    EntityLivingBase e = (EntityLivingBase) o;
                    if (test(this.ai, e, false, this.lookDistance, true, true, null)) {
                        double d = e.getDistanceSq(mob.posX, eyeY, mob.posZ);
                        if (bestDist == -1.0D || d < bestDist) {
                            bestDist = d;
                            best = e;
                        }
                    }
                }
                this.lookAt = best;
            }
            return this.lookAt != null;
        }

        @Override
        public boolean canContinueToUse() {
            if (!this.lookAt.isEntityAlive()) {
                return false;
            }
            return !(this.ai.mob.getDistanceSqToEntity(this.lookAt) > this.lookDistance * this.lookDistance)
                && this.lookTime > 0;
        }

        @Override
        public void start() {
            this.lookTime = adjustedTickDelay(
                40 + this.ai.mob.getRNG()
                    .nextInt(40));
        }

        @Override
        public void stop() {
            this.lookAt = null;
        }

        @Override
        public void tick() {
            if (this.lookAt.isEntityAlive()) {
                double targetY = this.onlyHorizontal ? LookControl.eyeY(this.ai.mob) : LookControl.eyeY(this.lookAt);
                this.ai.lookControl.setLookAt(this.lookAt.posX, targetY, this.lookAt.posZ);
                this.lookTime--;
            }
        }
    }

    /** 26.3's RandomLookAroundGoal: now and then (2% a check) it looks 1 to 2 s a random way, level. */
    public static class RandomLookAround extends Goal {

        private final MobAi ai;
        private double relX;
        private double relZ;
        private int lookTime;

        public RandomLookAround(MobAi ai) {
            this.ai = ai;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            return this.ai.mob.getRNG()
                .nextFloat() < 0.02F;
        }

        @Override
        public boolean canContinueToUse() {
            return this.lookTime >= 0;
        }

        @Override
        public void start() {
            double rnd = (Math.PI * 2) * this.ai.mob.getRNG()
                .nextDouble();
            this.relX = Math.cos(rnd);
            this.relZ = Math.sin(rnd);
            this.lookTime = 20 + this.ai.mob.getRNG()
                .nextInt(20);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            this.lookTime--;
            EntityCreature mob = this.ai.mob;
            this.ai.lookControl.setLookAt(mob.posX + this.relX, LookControl.eyeY(mob), mob.posZ + this.relZ);
        }
    }

    /** Runs away from the nearest entity of a kind. */
    public static class AvoidEntity extends Goal {

        protected final MobAi ai;
        private final double walkSpeedModifier;
        private final double sprintSpeedModifier;
        protected EntityLivingBase toAvoid;
        protected final float maxDist;
        protected Path path;
        protected final Class<? extends EntityLivingBase> avoidClass;
        private final Predicate<EntityLivingBase> selector;

        /** With EntitySelector.NO_CREATIVE_OR_SPECTATOR. */
        public AvoidEntity(MobAi ai, Class<? extends EntityLivingBase> avoidClass, float maxDist,
            double walkSpeedModifier, double sprintSpeedModifier) {
            this(
                ai,
                avoidClass,
                maxDist,
                walkSpeedModifier,
                sprintSpeedModifier,
                e -> !(e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isCreativeMode));
        }

        /** With its own selector (EntitySelector.NO_SPECTATORS: any, the world's search finding no spectators). */
        public AvoidEntity(MobAi ai, Class<? extends EntityLivingBase> avoidClass, float maxDist,
            double walkSpeedModifier, double sprintSpeedModifier, Predicate<EntityLivingBase> selector) {
            this.ai = ai;
            this.avoidClass = avoidClass;
            this.maxDist = maxDist;
            this.walkSpeedModifier = walkSpeedModifier;
            this.sprintSpeedModifier = sprintSpeedModifier;
            this.selector = selector;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            this.toAvoid = null;
            double best = -1.0D;
            for (Object o : mob.worldObj
                .getEntitiesWithinAABB(this.avoidClass, mob.boundingBox.expand(this.maxDist, 3.0D, this.maxDist))) {
                EntityLivingBase e = (EntityLivingBase) o;
                if (test(this.ai, e, true, this.maxDist, true, true, this.selector)) {
                    double d = e.getDistanceSq(mob.posX, mob.posY, mob.posZ);
                    if (best == -1.0D || d < best) {
                        best = d;
                        this.toAvoid = e;
                    }
                }
            }
            if (this.toAvoid == null) {
                return false;
            }
            Vec3 pos = RandomPos.defaultPosAway(this.ai.owner, 16, 7, this.toAvoid.posX, this.toAvoid.posZ);
            if (pos == null) {
                return false;
            }
            if (this.toAvoid.getDistanceSq(pos.xCoord, pos.yCoord, pos.zCoord)
                < this.toAvoid.getDistanceSqToEntity(mob)) {
                return false;
            }
            this.path = this.ai.navigation.createPath(pos.xCoord, pos.yCoord, pos.zCoord, 0);
            return this.path != null;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.ai.navigation.isDone();
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.path, this.walkSpeedModifier);
        }

        @Override
        public void stop() {
            this.toAvoid = null;
        }

        @Override
        public void tick() {
            if (this.ai.mob.getDistanceSqToEntity(this.toAvoid) < 49.0D) {
                this.ai.navigation.setSpeedModifier(this.sprintSpeedModifier);
            } else {
                this.ai.navigation.setSpeedModifier(this.walkSpeedModifier);
            }
        }
    }

    /** Goes to the nearest fitting block and stays on it a while. */
    public abstract static class MoveToBlock extends Goal {

        protected final MobAi ai;
        protected final EntityCreature mob;
        public final double speedModifier;
        protected int nextStartTick;
        protected int tryTicks;
        private int maxStayTicks;
        protected int[] blockPos = new int[3];
        private boolean reachedTarget;
        private final int searchRange;
        private final int verticalSearchRange;
        protected int verticalSearchStart;

        protected MoveToBlock(MobAi ai, double speedModifier, int searchRange) {
            this(ai, speedModifier, searchRange, 1);
        }

        protected MoveToBlock(MobAi ai, double speedModifier, int searchRange, int verticalSearchRange) {
            this.ai = ai;
            this.mob = ai.mob;
            this.speedModifier = speedModifier;
            this.searchRange = searchRange;
            this.verticalSearchRange = verticalSearchRange;
            setFlags(MOVE | JUMP);
        }

        @Override
        public boolean canUse() {
            if (this.nextStartTick > 0) {
                this.nextStartTick--;
                return false;
            }
            this.nextStartTick = nextStartTick();
            return findNearestBlock();
        }

        protected int nextStartTick() {
            return reducedTickDelay(
                200 + this.mob.getRNG()
                    .nextInt(200));
        }

        @Override
        public boolean canContinueToUse() {
            return this.tryTicks >= -this.maxStayTicks && this.tryTicks <= 1200
                && isValidTarget(this.mob.worldObj, this.blockPos[0], this.blockPos[1], this.blockPos[2]);
        }

        @Override
        public void start() {
            this.ai.navigation
                .moveTo(this.blockPos[0] + 0.5D, this.blockPos[1] + 1, this.blockPos[2] + 0.5D, this.speedModifier);
            this.tryTicks = 0;
            java.util.Random r = this.mob.getRNG();
            this.maxStayTicks = r.nextInt(r.nextInt(1200) + 1200) + 1200;
        }

        public double acceptedDistance() {
            return 1.0D;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        /** getMoveToTarget: over the block (the strider's: the block itself). */
        protected int[] getMoveToTarget() {
            return new int[] { this.blockPos[0], this.blockPos[1] + 1, this.blockPos[2] };
        }

        @Override
        public void tick() {
            int[] target = getMoveToTarget();
            int x = target[0];
            int y = target[1];
            int z = target[2];
            double dx = x + 0.5D - this.mob.posX;
            double dy = y + 0.5D - this.mob.posY;
            double dz = z + 0.5D - this.mob.posZ;
            if (!(dx * dx + dy * dy + dz * dz < acceptedDistance() * acceptedDistance())) {
                this.reachedTarget = false;
                this.tryTicks++;
                if (shouldRecalculatePath()) {
                    this.ai.navigation.moveTo(x + 0.5D, y, z + 0.5D, this.speedModifier);
                }
            } else {
                this.reachedTarget = true;
                this.tryTicks--;
            }
        }

        public boolean shouldRecalculatePath() {
            return this.tryTicks % 40 == 0;
        }

        protected boolean isReachedTarget() {
            return this.reachedTarget;
        }

        protected boolean findNearestBlock() {
            int mx = MathHelper.floor_double(this.mob.posX);
            int my = MathHelper.floor_double(this.mob.posY);
            int mz = MathHelper.floor_double(this.mob.posZ);
            for (int y = this.verticalSearchStart; y <= this.verticalSearchRange; y = y > 0 ? -y : 1 - y) {
                for (int r = 0; r < this.searchRange; r++) {
                    for (int x = 0; x <= r; x = x > 0 ? -x : 1 - x) {
                        for (int z = x < r && x > -r ? r : 0; z <= r; z = z > 0 ? -z : 1 - z) {
                            int px = mx + x;
                            int py = my + y - 1;
                            int pz = mz + z;
                            if (this.mob.isWithinHomeDistance(px, py, pz)
                                && isValidTarget(this.mob.worldObj, px, py, pz)) {
                                this.blockPos = new int[] { px, py, pz };
                                return true;
                            }
                        }
                    }
                }
            }
            return false;
        }

        protected abstract boolean isValidTarget(World world, int x, int y, int z);
    }

    /** Goes to a block of its kind and stamps on it until it breaks. */
    public abstract static class RemoveBlock extends MoveToBlock {

        private final net.minecraft.block.Block blockToRemove;
        private int ticksSinceReachedGoal;

        protected RemoveBlock(MobAi ai, net.minecraft.block.Block blockToRemove, double speedModifier,
            int verticalSearchRange) {
            super(ai, speedModifier, 24, verticalSearchRange);
            this.blockToRemove = blockToRemove;
        }

        @Override
        public boolean canUse() {
            if (!this.mob.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
                return false;
            }
            if (this.nextStartTick > 0) {
                this.nextStartTick--;
                return false;
            }
            if (findNearestBlock()) {
                this.nextStartTick = reducedTickDelay(20);
                return true;
            }
            this.nextStartTick = nextStartTick();
            return false;
        }

        @Override
        public void stop() {
            super.stop();
            this.mob.fallDistance = 1.0F;
        }

        @Override
        public void start() {
            super.start();
            this.ticksSinceReachedGoal = 0;
        }

        /** playDestroyProgressSound: none by default. */
        protected void playDestroyProgressSound(World world, int x, int y, int z) {}

        /** playBreakSound: none by default. */
        protected void playBreakSound(World world, int x, int y, int z) {}

        @Override
        public void tick() {
            super.tick();
            World world = this.mob.worldObj;
            int[] eatPos = getPosWithBlock(
                world,
                MathHelper.floor_double(this.mob.posX),
                MathHelper.floor_double(this.mob.posY),
                MathHelper.floor_double(this.mob.posZ));
            java.util.Random random = this.mob.getRNG();
            if (isReachedTarget() && eatPos != null) {
                if (this.ticksSinceReachedGoal > 0) {
                    this.mob.motionY = 0.3D;
                    if (world instanceof net.minecraft.world.WorldServer) {
                        // ItemParticleOption(ITEM, Items.EGG), 3 with that spread at speed 0.15
                        ((net.minecraft.world.WorldServer) world).func_147487_a(
                            "iconcrack_" + net.minecraft.item.Item.getIdFromItem(net.minecraft.init.Items.egg) + "_0",
                            eatPos[0] + 0.5D,
                            eatPos[1] + 0.7D,
                            eatPos[2] + 0.5D,
                            3,
                            (random.nextFloat() - 0.5D) * 0.08D,
                            (random.nextFloat() - 0.5D) * 0.08D,
                            (random.nextFloat() - 0.5D) * 0.08D,
                            0.15F);
                    }
                }
                if (this.ticksSinceReachedGoal % 2 == 0) {
                    this.mob.motionY = -0.3D;
                    if (this.ticksSinceReachedGoal % 6 == 0) {
                        playDestroyProgressSound(world, this.blockPos[0], this.blockPos[1], this.blockPos[2]);
                    }
                }
                if (this.ticksSinceReachedGoal > 60) {
                    world.setBlockToAir(eatPos[0], eatPos[1], eatPos[2]);
                    if (!world.isRemote) {
                        for (int i = 0; i < 20; i++) {
                            double xa = random.nextGaussian() * 0.02D;
                            double ya = random.nextGaussian() * 0.02D;
                            double za = random.nextGaussian() * 0.02D;
                            // POOF
                            ((net.minecraft.world.WorldServer) world).func_147487_a(
                                "explode",
                                eatPos[0] + 0.5D,
                                eatPos[1],
                                eatPos[2] + 0.5D,
                                1,
                                xa,
                                ya,
                                za,
                                0.15F);
                        }
                        playBreakSound(world, eatPos[0], eatPos[1], eatPos[2]);
                    }
                }
                this.ticksSinceReachedGoal++;
            }
        }

        /** The block there, else under it, west, east, north, south of it, or two under. */
        private int[] getPosWithBlock(World world, int x, int y, int z) {
            if (world.getBlock(x, y, z) == this.blockToRemove) {
                return new int[] { x, y, z };
            }
            int[][] neighbours = { { x, y - 1, z }, { x - 1, y, z }, { x + 1, y, z }, { x, y, z - 1 },
                { x, y, z + 1 }, { x, y - 2, z } };
            for (int[] n : neighbours) {
                if (world.getBlock(n[0], n[1], n[2]) == this.blockToRemove) {
                    return n;
                }
            }
            return null;
        }

        @Override
        protected boolean isValidTarget(World world, int x, int y, int z) {
            return world.blockExists(x, y, z) && world.getBlock(x, y, z) == this.blockToRemove
                && world.isAirBlock(x, y + 1, z)
                && world.isAirBlock(x, y + 2, z);
        }
    }

    /** At night, wanders toward the village. */
    public static class StrollThroughVillage extends Goal {

        private static final int DISTANCE_THRESHOLD = 10;
        protected final MobAi ai;
        private final int interval;
        private int[] wantedPos;

        public StrollThroughVillage(MobAi ai, int interval) {
            this.ai = ai;
            this.interval = reducedTickDelay(interval);
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            if (hasControllingPassenger(mob)) {
                return false;
            }
            if (MonsterGoals.isBrightOutside(mob.worldObj)) {
                return false;
            }
            if (mob.getRNG()
                .nextInt(this.interval) != 0) {
                return false;
            }
            World level = mob.worldObj;
            int x = MathHelper.floor_double(mob.posX);
            int y = MathHelper.floor_double(mob.posY);
            int z = MathHelper.floor_double(mob.posZ);
            // isCloseToVillage(pos, 6)
            if (com.futureold.entity.Pois.sectionsToVillage(level, x >> 4, y >> 4, z >> 4) > 6) {
                return false;
            }
            Vec3 landPos = RandomPos.landPos(
                this.ai.owner,
                15,
                7,
                p -> -com.futureold.entity.Pois.sectionsToVillage(level, p[0] >> 4, p[1] >> 4, p[2] >> 4));
            this.wantedPos = landPos == null ? null
                : new int[] { MathHelper.floor_double(landPos.xCoord), MathHelper.floor_double(landPos.yCoord),
                    MathHelper.floor_double(landPos.zCoord) };
            return this.wantedPos != null;
        }

        @Override
        public boolean canContinueToUse() {
            net.minecraft.util.ChunkCoordinates target = this.ai.navigation.getTargetPos();
            return this.wantedPos != null && !this.ai.navigation.isDone()
                && target != null
                && target.posX == this.wantedPos[0]
                && target.posY == this.wantedPos[1]
                && target.posZ == this.wantedPos[2];
        }

        @Override
        public void tick() {
            if (this.wantedPos == null) {
                return;
            }
            EntityCreature mob = this.ai.mob;
            PathNavigation navigation = this.ai.navigation;
            double cx = this.wantedPos[0] + 0.5D;
            double cy = this.wantedPos[1] + 0.5D;
            double cz = this.wantedPos[2] + 0.5D;
            if (navigation.isDone() && !(mob.getDistanceSq(cx, cy, cz) < DISTANCE_THRESHOLD * DISTANCE_THRESHOLD)) {
                // longDistanceTarget: the bottom middle of the place, four tenths of the way back toward the mob
                double lx = this.wantedPos[0] + 0.5D;
                double ly = this.wantedPos[1];
                double lz = this.wantedPos[2] + 0.5D;
                lx += (mob.posX - lx) * 0.4D;
                ly += (mob.posY - ly) * 0.4D;
                lz += (mob.posZ - lz) * 0.4D;
                double dx = lx - mob.posX;
                double dy = ly - mob.posY;
                double dz = lz - mob.posZ;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 1.0E-5D) {
                    dx = dy = dz = 0.0D;
                } else {
                    dx /= len;
                    dy /= len;
                    dz /= len;
                }
                int px = MathHelper.floor_double(dx * 10.0D + mob.posX);
                int pz = MathHelper.floor_double(dz * 10.0D + mob.posZ);
                int py = motionBlockingNoLeavesHeight(mob.worldObj, px, pz);
                if (!navigation.moveTo(px, py, pz, 1.0D)) {
                    moveRandomly();
                }
            }
        }

        private void moveRandomly() {
            EntityCreature mob = this.ai.mob;
            java.util.Random random = mob.getRNG();
            int px = MathHelper.floor_double(mob.posX) - 8 + random.nextInt(16);
            int pz = MathHelper.floor_double(mob.posZ) - 8 + random.nextInt(16);
            int py = motionBlockingNoLeavesHeight(mob.worldObj, px, pz);
            this.ai.navigation.moveTo(px, py, pz, 1.0D);
        }
    }

    /** 26.3's LeapAtTargetGoal: on the ground, 2 to 4 from its target, now and then it leaps at it. */
    public static class LeapAtTarget extends Goal {

        private final MobAi ai;
        private EntityLivingBase target;
        private final float yd;

        public LeapAtTarget(MobAi ai, float yd) {
            this.ai = ai;
            this.yd = yd;
            setFlags(JUMP | MOVE);
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            if (hasControllingPassenger(mob)) {
                return false;
            }
            this.target = this.ai.getTarget();
            if (this.target == null) {
                return false;
            }
            double d = mob.getDistanceSqToEntity(this.target);
            if (d < 4.0D || d > 16.0D) {
                return false;
            }
            return mob.onGround && mob.getRNG()
                .nextInt(reducedTickDelay(5)) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.ai.mob.onGround;
        }

        @Override
        public void start() {
            EntityCreature mob = this.ai.mob;
            double dx = this.target.posX - mob.posX;
            double dz = this.target.posZ - mob.posZ;
            double lengthSqr = dx * dx + dz * dz;
            if (lengthSqr > 1.0E-7D) {
                double length = Math.sqrt(lengthSqr);
                dx = dx / length * 0.4D + mob.motionX * 0.2D;
                dz = dz / length * 0.4D + mob.motionZ * 0.2D;
            }
            mob.motionX = dx;
            mob.motionY = this.yd;
            mob.motionZ = dz;
        }
    }

    /** Ocelot attack: sneaks up, sprints the last 4 blocks, hits once a second. */
    public static class OcelotAttack extends Goal {

        private final MobAi ai;
        private EntityLivingBase target;
        private int attackTime;

        public OcelotAttack(MobAi ai) {
            this.ai = ai;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase bestTarget = this.ai.getTarget();
            if (bestTarget == null) {
                return false;
            }
            this.target = bestTarget;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (!this.target.isEntityAlive()) {
                return false;
            }
            return !(this.ai.mob.getDistanceSqToEntity(this.target) > 225.0D)
                && (!this.ai.navigation.isDone() || canUse());
        }

        @Override
        public void stop() {
            this.target = null;
            this.ai.navigation.stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityCreature mob = this.ai.mob;
            this.ai.lookControl.setLookAt(this.target, 30.0F, 30.0F);
            double meleeRadiusSqr = mob.width * 2.0F * mob.width * 2.0F;
            double distSqr = mob.getDistanceSq(this.target.posX, this.target.posY, this.target.posZ);
            double speedModifier = 0.8D;
            if (distSqr > meleeRadiusSqr && distSqr < 16.0D) {
                speedModifier = 1.33D;
            } else if (distSqr < 225.0D) {
                speedModifier = 0.6D;
            }
            this.ai.navigation.moveTo(this.target, speedModifier);
            this.attackTime = Math.max(this.attackTime - 1, 0);
            if (!(distSqr > meleeRadiusSqr) && this.attackTime <= 0) {
                this.attackTime = 20;
                mob.attackEntityAsMob(this.target);
            }
        }
    }

    /** Follows its owner and teleports near when 12 or more blocks away. */
    public static class FollowOwner extends Goal {

        private final EntityModTamable tamable;
        private EntityLivingBase owner;
        private final double speedModifier;
        private int timeToRecalcPath;
        private final float stopDistance;
        private final float startDistance;
        private float oldWaterCost;

        public FollowOwner(EntityModTamable tamable, double speedModifier, float startDistance, float stopDistance) {
            this.tamable = tamable;
            this.speedModifier = speedModifier;
            this.startDistance = startDistance;
            this.stopDistance = stopDistance;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase owner = this.tamable.getOwner();
            if (owner == null || this.tamable.unableToMoveToOwner()
                || this.tamable.getDistanceSqToEntity(owner) < this.startDistance * this.startDistance) {
                return false;
            }
            this.owner = owner;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.tamable.ai().navigation.isDone() || this.tamable.unableToMoveToOwner()) {
                return false;
            }
            return !(this.tamable.getDistanceSqToEntity(this.owner) <= this.stopDistance * this.stopDistance);
        }

        @Override
        public void start() {
            this.timeToRecalcPath = 0;
            this.oldWaterCost = this.tamable.ai()
                .getPathfindingMalus(PathType.WATER);
            this.tamable.ai()
                .setPathfindingMalus(PathType.WATER, 0.0F);
        }

        @Override
        public void stop() {
            this.owner = null;
            this.tamable.ai().navigation.stop();
            this.tamable.ai()
                .setPathfindingMalus(PathType.WATER, this.oldWaterCost);
        }

        @Override
        public void tick() {
            MobAi ai = this.tamable.ai();
            boolean isOwnerFarAway = this.tamable.shouldTryTeleportToOwner();
            if (!isOwnerFarAway) {
                ai.lookControl.setLookAt(this.owner, 10.0F, this.tamable.getMaxHeadXRot());
            }
            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = adjustedTickDelay(10);
                if (isOwnerFarAway) {
                    this.tamable.tryToTeleportToOwner();
                } else {
                    ai.navigation.moveTo(this.owner, this.speedModifier);
                }
            }
        }
    }

    /** Sits when ordered, on the ground and out of water. */
    public static class SitWhenOrderedTo extends Goal {

        private final EntityModTamable mob;

        public SitWhenOrderedTo(EntityModTamable mob) {
            this.mob = mob;
            setFlags(JUMP | MOVE);
        }

        @Override
        public boolean canContinueToUse() {
            return this.mob.isOrderedToSit();
        }

        @Override
        public boolean canUse() {
            boolean orderedToSit = this.mob.isOrderedToSit();
            if (!orderedToSit && !this.mob.isTamed()) {
                return false;
            }
            if (this.mob.isInWater() || !this.mob.onGround) {
                return false;
            }
            EntityLivingBase owner = this.mob.getOwner();
            if (owner == null || owner.worldObj != this.mob.worldObj) {
                return true;
            }
            return (!(this.mob.getDistanceSqToEntity(owner) < 144.0D) || owner.getAITarget() == null) && orderedToSit;
        }

        @Override
        public void start() {
            this.mob.ai().navigation.stop();
            this.mob.setInSittingPose(true);
        }

        @Override
        public void stop() {
            this.mob.setInSittingPose(false);
        }
    }

    /** How deep in water the mob is (26.3's fluid height): the highest water surface over its feet, 0 if none. */
    public static double waterHeight(Entity mob) {
        AxisAlignedBB bb = mob.boundingBox.contract(0.001D, 0.001D, 0.001D);
        int x0 = net.minecraft.util.MathHelper.floor_double(bb.minX);
        int x1 = net.minecraft.util.MathHelper.ceiling_double_int(bb.maxX);
        int y0 = net.minecraft.util.MathHelper.floor_double(bb.minY);
        int y1 = net.minecraft.util.MathHelper.ceiling_double_int(bb.maxY);
        int z0 = net.minecraft.util.MathHelper.floor_double(bb.minZ);
        int z1 = net.minecraft.util.MathHelper.ceiling_double_int(bb.maxZ);
        double height = 0.0D;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    net.minecraft.block.Block b = mob.worldObj.getBlock(x, y, z);
                    if (b.getMaterial() == net.minecraft.block.material.Material.water) {
                        double surface = y + 1
                            - net.minecraft.block.BlockLiquid
                                .getLiquidHeightPercent(mob.worldObj.getBlockMetadata(x, y, z));
                        if (surface >= bb.minY) {
                            height = Math.max(surface - bb.minY, height);
                        }
                    }
                }
            }
        }
        return height;
    }

    /** True if water in its box reaches its feet; 1.7.10's test misses small mobs. */
    public static boolean touchesWater(Entity mob) {
        AxisAlignedBB bb = mob.boundingBox.contract(0.001D, 0.001D, 0.001D);
        int x0 = net.minecraft.util.MathHelper.floor_double(bb.minX);
        int x1 = net.minecraft.util.MathHelper.ceiling_double_int(bb.maxX);
        int y0 = net.minecraft.util.MathHelper.floor_double(bb.minY);
        int y1 = net.minecraft.util.MathHelper.ceiling_double_int(bb.maxY);
        int z0 = net.minecraft.util.MathHelper.floor_double(bb.minZ);
        int z1 = net.minecraft.util.MathHelper.ceiling_double_int(bb.maxZ);
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    net.minecraft.block.Block b = mob.worldObj.getBlock(x, y, z);
                    double surface;
                    if (b.getMaterial() == net.minecraft.block.material.Material.water) {
                        surface = y + 1
                            - net.minecraft.block.BlockLiquid
                                .getLiquidHeightPercent(mob.worldObj.getBlockMetadata(x, y, z));
                    } else if (RandomPos.isWater(mob.worldObj, x, y, z)) {
                        surface = y + 1;
                    } else {
                        continue;
                    }
                    if (surface >= bb.minY) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** An entity is one of the given ones. */
    public static boolean isOneOf(Entity e, Class<?>... classes) {
        for (Class<?> c : classes) {
            if (c.isInstance(e)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ ranged attacks and mounts

    /** 26.3's RangedAttackMob: what a ranged attack does. */
    public interface RangedAttacker {

        void performRangedAttack(EntityLivingBase target, float power);
    }

    /** Ranged attack: approaches to range and shoots when it sees the target. */
    public static class RangedAttack extends Goal {

        private final MobAi ai;
        private final RangedAttacker rangedAttackMob;
        private EntityLivingBase target;
        private int attackTime = -1;
        private final double speedModifier;
        private int seeTime;
        private final java.util.function.IntSupplier attackIntervalMin;
        private final java.util.function.IntSupplier attackIntervalMax;
        private final float attackRadius;
        private final float attackRadiusSqr;

        public RangedAttack(MobAi ai, double speedModifier, int attackInterval, float attackRadius) {
            this(ai, speedModifier, attackInterval, attackInterval, attackRadius);
        }

        public RangedAttack(MobAi ai, double speedModifier, int attackIntervalMin, int attackIntervalMax,
            float attackRadius) {
            this(ai, speedModifier, () -> attackIntervalMin, () -> attackIntervalMax, attackRadius);
        }

        /** 26.4's: the intervals asked each time (the frostbite's by difficulty). */
        public RangedAttack(MobAi ai, double speedModifier, java.util.function.IntSupplier attackIntervalMin,
            java.util.function.IntSupplier attackIntervalMax, float attackRadius) {
            this.ai = ai;
            this.rangedAttackMob = (RangedAttacker) ai.mob;
            this.speedModifier = speedModifier;
            this.attackIntervalMin = attackIntervalMin;
            this.attackIntervalMax = attackIntervalMax;
            this.attackRadius = attackRadius;
            this.attackRadiusSqr = attackRadius * attackRadius;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase bestTarget = this.ai.getTarget();
            if (bestTarget != null && bestTarget.isEntityAlive()) {
                this.target = bestTarget;
                return true;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() || this.target.isEntityAlive() && !this.ai.navigation.isDone();
        }

        @Override
        public void stop() {
            this.target = null;
            this.seeTime = 0;
            this.attackTime = -1;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityCreature mob = this.ai.mob;
            double targetDistSqr = mob.getDistanceSq(this.target.posX, this.target.posY, this.target.posZ);
            boolean hasLineOfSight = mob.getEntitySenses()
                .canSee(this.target);
            if (hasLineOfSight) {
                this.seeTime++;
            } else {
                this.seeTime = 0;
            }
            if (!(targetDistSqr > this.attackRadiusSqr) && this.seeTime >= 5 && stopWhenInRange()) {
                this.ai.navigation.stop();
            } else {
                this.ai.navigation.moveTo(this.target, this.speedModifier);
            }
            this.ai.lookControl.setLookAt(this.target, 30.0F, 30.0F);
            if (--this.attackTime == 0) {
                if (!hasLineOfSight) {
                    return;
                }
                float dist = (float) Math.sqrt(targetDistSqr) / this.attackRadius;
                float power = MathHelper.clamp_float(dist, 0.1F, 1.0F);
                this.rangedAttackMob.performRangedAttack(this.target, power);
                this.attackTime = MathHelper.floor_float(
                    dist * (this.attackIntervalMax.getAsInt() - this.attackIntervalMin.getAsInt())
                        + this.attackIntervalMin.getAsInt());
            } else if (this.attackTime < 0) {
                double t = Math.sqrt(targetDistSqr) / this.attackRadius;
                this.attackTime = MathHelper.floor_double(
                    this.attackIntervalMin.getAsInt()
                        + t * (this.attackIntervalMax.getAsInt() - this.attackIntervalMin.getAsInt()));
            }
        }

        /** 26.4's stopWhenInRange: stopping within the radius once it has seen the target 5 ticks. */
        protected boolean stopWhenInRange() {
            return true;
        }
    }

    /** What 26.3's RunAroundLikeCrazyGoal asks of its AbstractHorse. */
    public interface Mount {

        boolean isTamed();

        int getTemper();

        int getMaxTemper();

        int modifyTemper(int amount);

        /** tameWithName: the player its owner, tamed, the hearts shown. */
        void tameWithName(EntityPlayer player);

        /** makeMad: rearing if it can, its angry sound. */
        void makeMad();
    }

    /** An untamed mount runs around with its rider until it is tamed or throws them off. */
    public static class RunAroundLikeCrazy extends Goal {

        private final MobAi ai;
        private final Mount horse;
        private final double speedModifier;
        private double posX;
        private double posY;
        private double posZ;

        public RunAroundLikeCrazy(MobAi ai, double speedModifier) {
            this.ai = ai;
            this.horse = (Mount) ai.mob;
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            if (!this.horse.isTamed() && this.ai.mob.riddenByEntity != null) {
                Vec3 pos = RandomPos.defaultPos(this.ai.owner, 5, 4);
                if (pos == null) {
                    return false;
                }
                this.posX = pos.xCoord;
                this.posY = pos.yCoord;
                this.posZ = pos.zCoord;
                return true;
            }
            return false;
        }

        @Override
        public void start() {
            this.ai.navigation.moveTo(this.posX, this.posY, this.posZ, this.speedModifier);
        }

        @Override
        public boolean canContinueToUse() {
            return !this.horse.isTamed() && !this.ai.navigation.isDone() && this.ai.mob.riddenByEntity != null;
        }

        @Override
        public void tick() {
            EntityCreature mob = this.ai.mob;
            if (!this.horse.isTamed() && mob.getRNG()
                .nextInt(adjustedTickDelay(50)) == 0) {
                Entity passenger = mob.riddenByEntity;
                if (passenger == null) {
                    return;
                }
                if (passenger instanceof EntityPlayer) {
                    int temper = this.horse.getTemper();
                    int maxTemper = this.horse.getMaxTemper();
                    if (maxTemper > 0 && mob.getRNG()
                        .nextInt(maxTemper) < temper) {
                        this.horse.tameWithName((EntityPlayer) passenger);
                        return;
                    }
                    this.horse.modifyTemper(5);
                }
                passenger.mountEntity(null);
                this.horse.makeMad();
                mob.worldObj.setEntityState(mob, (byte) 6);
            }
        }
    }

    // ------------------------------------------------------------------ water creatures

    /** Entity.moveRelative of a mob's own input (xxa, yya, zza) at a speed, then Entity.move: its own push. */
    static void pushSelf(MobAi ai, float speed) {
        EntityCreature mob = ai.mob;
        double x = mob.moveStrafing;
        double y = ai.yya;
        double z = mob.moveForward;
        double length = x * x + y * y + z * z;
        if (length >= 1.0E-7D) {
            if (length > 1.0D) {
                double l = Math.sqrt(length);
                x /= l;
                y /= l;
                z /= l;
            }
            x *= speed;
            y *= speed;
            z *= speed;
            float sin = MathHelper.sin(mob.rotationYaw * (float) (Math.PI / 180.0D));
            float cos = MathHelper.cos(mob.rotationYaw * (float) (Math.PI / 180.0D));
            mob.motionX += x * cos - z * sin;
            mob.motionY += y;
            mob.motionZ += z * cos + x * sin;
        }
        mob.moveEntity(mob.motionX, mob.motionY, mob.motionZ);
    }

    /** Swims up for air when its air is low. */
    public static class BreathAir extends Goal {

        private final MobAi ai;

        public BreathAir(MobAi ai) {
            this.ai = ai;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            return this.ai.mob.getAir() < 140;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void start() {
            this.ai.navigation.stop();
            findAirPosition();
        }

        private void findAirPosition() {
            EntityCreature mob = this.ai.mob;
            World world = mob.worldObj;
            int x = MathHelper.floor_double(mob.posX);
            int y = MathHelper.floor_double(mob.posY);
            int z = MathHelper.floor_double(mob.posZ);
            int[] dest = null;
            for (int yy = y; yy <= y + 8 && dest == null; yy++) {
                net.minecraft.block.Block b = world.getBlock(x, yy, z);
                // givesAir: no fluid or a bubble column, passable on land
                boolean air = !b.getMaterial()
                    .isLiquid()
                    || com.futureold.block.Water.isSource(world, x, yy, z)
                        && com.futureold.block.WaterEvents.column(world, x, yy, z) != 0;
                if (air && b.getBlocksMovement(world, x, yy, z)) {
                    dest = new int[] { x, yy, z };
                }
            }
            if (dest == null) {
                dest = new int[] { x, MathHelper.floor_double(mob.posY + 8.0D), z };
            }
            this.ai.navigation.moveTo(dest[0], dest[1] + 1, dest[2], 1.0D);
        }

        @Override
        public void tick() {
            findAirPosition();
            pushSelf(this.ai, 0.02F);
        }
    }

    /** 26.3's TryFindLiquidGoal of water: on the ground out of water, it heads for water within 2 about and below. */
    public static class TryFindWater extends Goal {

        private final MobAi ai;

        public TryFindWater(MobAi ai) {
            this.ai = ai;
        }

        @Override
        public boolean canUse() {
            EntityCreature mob = this.ai.mob;
            return mob.onGround && !isWater(mob.worldObj, mob.posX, mob.posY, mob.posZ);
        }

        @Override
        public void start() {
            EntityCreature mob = this.ai.mob;
            int x0 = MathHelper.floor_double(mob.posX - 2.0D);
            int y0 = MathHelper.floor_double(mob.posY - 2.0D);
            int z0 = MathHelper.floor_double(mob.posZ - 2.0D);
            int x1 = MathHelper.floor_double(mob.posX + 2.0D);
            int y1 = MathHelper.floor_double(mob.posY);
            int z1 = MathHelper.floor_double(mob.posZ + 2.0D);
            // BlockPos.betweenClosed: x fastest, then y, then z
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        if (RandomPos.isWater(mob.worldObj, x, y, z)) {
                            this.ai.moveControl.setWantedPosition(x, y, z, 1.0D);
                            return;
                        }
                    }
                }
            }
        }

        private static boolean isWater(World world, double x, double y, double z) {
            return RandomPos.isWater(
                world,
                MathHelper.floor_double(x),
                MathHelper.floor_double(y),
                MathHelper.floor_double(z));
        }
    }

    /** 26.3's RandomSwimmingGoal: a random stroll to a place in water (BehaviorUtils.getRandomSwimmablePos 10, 7). */
    public static class RandomSwimming extends RandomStroll {

        public RandomSwimming(MobAi ai, double speedModifier, int interval) {
            super(ai, speedModifier, interval, true);
        }

        @Override
        protected Vec3 getPosition() {
            return RandomPos.swimmablePos(this.ai.owner, 10, 7);
        }
    }

    /** Follows a nearby boat or vehicle steered by a player. */
    public static class FollowPlayerRiddenEntity extends Goal {

        private int timeToRecalcPath;
        private final MobAi ai;
        private final Class<? extends Entity> entityTypeToFollow;
        private final java.util.function.Function<Entity, EntityPlayer> controller;
        private EntityPlayer following;
        private boolean goInDirection;

        /** controller: the vehicle's getControllingPassenger, a player (or null). */
        public FollowPlayerRiddenEntity(MobAi ai, Class<? extends Entity> entityTypeToFollow,
            java.util.function.Function<Entity, EntityPlayer> controller) {
            this.ai = ai;
            this.entityTypeToFollow = entityTypeToFollow;
            this.controller = controller;
        }

        /** Entity.hasMovedHorizontallyRecently: its last tick's move. */
        private static boolean movedHorizontally(Entity e) {
            Entity moved = e.ridingEntity != null ? e.ridingEntity : e;
            double dx = moved.posX - moved.lastTickPosX;
            double dz = moved.posZ - moved.lastTickPosZ;
            return Math.sqrt(dx * dx + dz * dz) > 1.0E-5D;
        }

        @Override
        public boolean canUse() {
            if (this.following != null && movedHorizontally(this.following)) {
                return true;
            }
            for (Object o : this.ai.mob.worldObj
                .getEntitiesWithinAABB(this.entityTypeToFollow, this.ai.mob.boundingBox.expand(5.0D, 5.0D, 5.0D))) {
                EntityPlayer p = this.controller.apply((Entity) o);
                if (p != null && movedHorizontally(p)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean isInterruptable() {
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return this.following != null && this.following.ridingEntity != null && movedHorizontally(this.following);
        }

        @Override
        public void start() {
            for (Object o : this.ai.mob.worldObj
                .getEntitiesWithinAABB(this.entityTypeToFollow, this.ai.mob.boundingBox.expand(5.0D, 5.0D, 5.0D))) {
                EntityPlayer p = this.controller.apply((Entity) o);
                if (p != null) {
                    this.following = p;
                    break;
                }
            }
            this.timeToRecalcPath = 0;
            this.goInDirection = false;
        }

        @Override
        public void stop() {
            this.following = null;
        }

        @Override
        public void tick() {
            pushSelf(this.ai, this.goInDirection ? 0.01F : 0.015F);
            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = adjustedTickDelay(10);
                EntityPlayer p = this.following;
                int px = MathHelper.floor_double(p.posX);
                int py = MathHelper.floor_double(p.boundingBox.minY);
                int pz = MathHelper.floor_double(p.posZ);
                if (!this.goInDirection) {
                    // its facing (Entity.getDirection), the opposite of it, a block lower
                    int[] d = horizontalStep(p.rotationYaw);
                    this.ai.navigation.moveTo(px - d[0], py - 1, pz - d[1], 1.0D);
                    if (this.ai.mob.getDistanceToEntity(p) < 4.0F) {
                        this.timeToRecalcPath = 0;
                        this.goInDirection = true;
                    }
                } else {
                    // getMotionDirection: Entity.getDirection, its facing
                    int[] d = horizontalStep(p.rotationYaw);
                    this.ai.navigation.moveTo(px + d[0] * 10, py - 1, pz + d[1] * 10, 1.0D);
                    if (this.ai.mob.getDistanceToEntity(p) > 12.0F) {
                        this.timeToRecalcPath = 0;
                        this.goInDirection = false;
                    }
                }
            }
        }

        /** Direction.fromYRot: the step of the horizontal direction a yaw faces. */
        public static int[] horizontalStep(float yaw) {
            int i = MathHelper.floor_double(yaw / 90.0D + 0.5D) & 3;
            switch (i) {
                case 0:
                    return new int[] { 0, 1 };
                case 1:
                    return new int[] { -1, 0 };
                case 2:
                    return new int[] { 0, -1 };
                default:
                    return new int[] { 1, 0 };
            }
        }
    }
}
