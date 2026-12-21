package com.futureold.entity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.command.IEntitySelector;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAIHurtByTarget;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.village.Village;
import net.minecraft.village.VillageDoorInfo;

import com.futureold.FutureOld;

/** Raid goals for vanilla witches: heal other raiders, travel to the raid, celebrate. */
public final class RaidWitch {

    /** 26.3's reducedTickDelay(200): its goals tick every other tick, the cooldown each tick. */
    private static final int HEAL_COOLDOWN = 100;

    private RaidWitch() {}

    /** The witch's own: the heal goal's cooldown, and the player goal let to attack. */
    public interface Goals {

        HealRaiders futureold$heal();

        AttackPlayers futureold$attackPlayers();
    }

    /** Its goals (constructor's end): the player target goal replaced, the raider goals added. */
    public static void registerGoals(EntityWitch witch, EntityAITasks tasks, EntityAITasks targetTasks,
        HealRaiders heal, AttackPlayers attackPlayers) {
        List<EntityAIBase> old = new ArrayList<>();
        for (Object o : targetTasks.taskEntries) {
            EntityAIBase action = ((EntityAITasks.EntityAITaskEntry) o).action;
            if (action instanceof EntityAINearestAttackableTarget || action instanceof EntityAIHurtByTarget) {
                old.add(action);
            }
        }
        for (EntityAIBase a : old) {
            targetTasks.removeTask(a);
        }
        targetTasks.addTask(1, new HurtByNotRaider(witch));
        targetTasks.addTask(2, heal);
        targetTasks.addTask(3, attackPlayers);
        tasks.addTask(3, new PathfindToRaid(witch));
        tasks.addTask(4, new MoveThroughVillage(witch, 1.05D, 1));
        tasks.addTask(5, new Celebration(witch));
    }

    private static Raider raider(EntityWitch witch) {
        return (Raider) witch;
    }

    /** Witch.aiStep's goals (server, alive), then Raider.aiStep. */
    public static void aiStep(EntityWitch witch) {
        Goals g = (Goals) witch;
        g.futureold$heal().cooldown--;
        g.futureold$attackPlayers().canAttack = g.futureold$heal().cooldown <= 0;
        EntityModRaider.raiderAiStep(raider(witch));
    }

    public static void die(EntityWitch witch, DamageSource source) {
        EntityModRaider.raiderDie(raider(witch), source);
    }

    public static void save(EntityWitch witch, NBTTagCompound tag) {
        Raider r = raider(witch);
        tag.setInteger("Wave", r.getWave());
        tag.setBoolean("CanJoinRaid", r.canJoinRaid());
        tag.setBoolean("PatrolLeader", r.isPatrolLeader());
        if (r.getCurrentRaid() != null && !witch.worldObj.isRemote) {
            int id = Raids.get(witch.worldObj)
                .getId(r.getCurrentRaid());
            if (id >= 0) {
                tag.setInteger("RaidId", id);
            }
        }
    }

    public static void load(EntityWitch witch, NBTTagCompound tag) {
        Raider r = raider(witch);
        r.setWave(tag.getInteger("Wave"));
        r.setCanJoinRaid(tag.getBoolean("CanJoinRaid"));
        r.setPatrolLeader(tag.getBoolean("PatrolLeader"));
        EntityModRaider.readRaid(r, tag);
    }

    /** Witch.performRangedAttack's sound, after the potion is thrown. */
    public static void witchThrow(EntityWitch witch) {
        witch.worldObj.playSoundEffect(witch.posX, witch.posY, witch.posZ,
            com.futureold.FutureOld.MOD_ID + ":entity.witch.throw", 1.0F, 0.8F + witch.getRNG()
                .nextFloat() * 0.4F);
    }

    /** Witch.aiStep's sound when it starts drinking a potion. */
    public static void witchDrink(EntityWitch witch) {
        witch.worldObj.playSoundEffect(witch.posX, witch.posY, witch.posZ,
            com.futureold.FutureOld.MOD_ID + ":entity.witch.drink", 1.0F, 0.8F + witch.getRNG()
                .nextFloat() * 0.4F);
    }

    /** Throws healing (at 4 health or less) or regeneration at a raider; true if it threw. */
    public static boolean throwAtRaider(EntityWitch witch, EntityLivingBase target) {
        if (!(target instanceof Raider)) {
            return false;
        }
        if (!witch.getAggressive()) {
            EntityPotion potion = new EntityPotion(witch.worldObj, witch, target.getHealth() <= 4.0F ? 16389 : 16385);
            potion.rotationPitch -= -20.0F;
            double dx = target.posX + target.motionX - witch.posX;
            double dy = target.posY + target.getEyeHeight() - 1.100000023841858D - witch.posY;
            double dz = target.posZ + target.motionZ - witch.posZ;
            float dist = MathHelper.sqrt_double(dx * dx + dz * dz);
            potion.setThrowableHeading(dx, dy + dist * 0.2F, dz, dist <= 2.0F ? 0.45F : 0.75F, 8.0F);
            witch.worldObj.spawnEntityInWorld(potion);
            witchThrow(witch);
            witch.setAttackTarget(null);
        }
        return true;
    }

    private static boolean inVillage(EntityLiving mob) {
        return Raids.isVillage(
            mob.worldObj,
            MathHelper.floor_double(mob.posX),
            MathHelper.floor_double(mob.posY),
            MathHelper.floor_double(mob.posZ));
    }

    // ------------------------------------------------------------------ target goals

    /** NearestHealableRaiderTargetGoal (see the class). */
    public static final class HealRaiders extends EntityAINearestAttackableTarget {

        private final EntityWitch witch;
        int cooldown;

        public HealRaiders(EntityWitch witch) {
            super(witch, EntityLiving.class, 0, true, false, new IEntitySelector() {

                @Override
                public boolean isEntityApplicable(net.minecraft.entity.Entity e) {
                    return e instanceof Raider && !(e instanceof EntityWitch) && raider(witch).hasActiveRaid();
                }
            });
            this.witch = witch;
        }

        @Override
        public boolean shouldExecute() {
            if (this.cooldown > 0 || !this.witch.getRNG()
                .nextBoolean()) {
                return false;
            }
            if (!raider(this.witch).hasActiveRaid()) {
                return false;
            }
            return super.shouldExecute();
        }

        @Override
        public void startExecuting() {
            this.cooldown = HEAL_COOLDOWN;
            super.startExecuting();
        }
    }

    /** NearestAttackableWitchTargetGoal: players, one time in 10, while it may attack. */
    public static final class AttackPlayers extends EntityAINearestAttackableTarget {

        boolean canAttack = true;

        public AttackPlayers(EntityWitch witch) {
            super(witch, EntityPlayer.class, 10, true);
        }

        @Override
        public boolean shouldExecute() {
            return this.canAttack && super.shouldExecute();
        }
    }

    /** HurtByTargetGoal(this, Raider.class): not at a raider that hurt it. */
    static final class HurtByNotRaider extends EntityAIHurtByTarget {

        private final EntityWitch witch;

        HurtByNotRaider(EntityWitch witch) {
            super(witch, false);
            this.witch = witch;
        }

        @Override
        public boolean shouldExecute() {
            return !(this.witch.getAITarget() instanceof Raider) && super.shouldExecute();
        }
    }

    // ------------------------------------------------------------------ raid goals

    /** PathfindToRaidGoal on 1.7.10's navigation (EntityModRaider.PathfindToRaid). */
    static final class PathfindToRaid extends EntityAIBase {

        private final EntityWitch mob;
        private int recruitmentTick;

        PathfindToRaid(EntityWitch mob) {
            this.mob = mob;
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            Raider r = raider(this.mob);
            return this.mob.getAttackTarget() == null && r.hasActiveRaid()
                && !r.getCurrentRaid()
                    .isOver()
                && !inVillage(this.mob);
        }

        @Override
        public boolean continueExecuting() {
            Raider r = raider(this.mob);
            return r.hasActiveRaid() && !r.getCurrentRaid()
                .isOver() && !inVillage(this.mob);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void updateTask() {
            Raider r = raider(this.mob);
            if (!r.hasActiveRaid()) {
                return;
            }
            Raid raid = r.getCurrentRaid();
            if (this.mob.ticksExisted > this.recruitmentTick) {
                this.recruitmentTick = this.mob.ticksExisted + 20;
                if (raid.isActive()) {
                    for (EntityLiving e : (List<EntityLiving>) this.mob.worldObj.getEntitiesWithinAABB(
                        EntityLiving.class,
                        this.mob.boundingBox.expand(16.0D, 16.0D, 16.0D))) {
                        if (e instanceof Raider && !((Raider) e).hasActiveRaid() && Raids.canJoinRaid((Raider) e)) {
                            raid.joinRaid(this.mob.worldObj, raid.getGroupsSpawned(), (Raider) e, null, true);
                        }
                    }
                }
            }
            if (this.mob.getNavigator()
                .noPath()) {
                Vec3 to = RandomPositionGenerator.findRandomTargetBlockTowards(
                    this.mob,
                    15,
                    4,
                    Vec3.createVectorHelper(raid.centerX() + 0.5D, raid.centerY(), raid.centerZ() + 0.5D));
                if (to != null) {
                    this.mob.getNavigator()
                        .tryMoveToXYZ(to.xCoord, to.yCoord, to.zCoord, 1.0D);
                }
            }
        }
    }

    /** RaiderMoveThroughVillageGoal on 1.7.10's navigation (EntityModRaider.RaiderMoveThroughVillage). */
    static final class MoveThroughVillage extends EntityAIBase {

        private final EntityWitch raider;
        private final double speedModifier;
        private final int distanceToPoi;
        private final List<int[]> visited = new ArrayList<>();
        private int[] poiPos;
        private boolean stuck;

        MoveThroughVillage(EntityWitch raider, double speedModifier, int distanceToPoi) {
            this.raider = raider;
            this.speedModifier = speedModifier;
            this.distanceToPoi = distanceToPoi;
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            if (this.visited.size() > 2) {
                this.visited.remove(0);
            }
            Raider r = raider(this.raider);
            return r.hasActiveRaid() && !r.getCurrentRaid()
                .isOver() && hasSuitablePoi() && this.raider.getAttackTarget() == null;
        }

        @SuppressWarnings("unchecked")
        private boolean hasSuitablePoi() {
            int bx = MathHelper.floor_double(this.raider.posX), by = MathHelper.floor_double(this.raider.posY),
                bz = MathHelper.floor_double(this.raider.posZ);
            List<int[]> candidates = new ArrayList<>();
            for (Pois.Poi p : Pois.inRange(this.raider.worldObj, bx, by, bz, 48, t -> t == Pois.HOME, Pois.Occupancy.ANY)) {
                if (notVisited(p.x, p.y, p.z)) {
                    candidates.add(p.pos());
                }
            }
            if (candidates.isEmpty() && this.raider.worldObj.villageCollectionObj != null) {
                for (Village v : (List<Village>) this.raider.worldObj.villageCollectionObj.getVillageList()) {
                    for (VillageDoorInfo d : (List<VillageDoorInfo>) v.getVillageDoorInfoList()) {
                        double dx = d.posX - bx, dy = d.posY - by, dz = d.posZ - bz;
                        if (dx * dx + dy * dy + dz * dz <= 48.0D * 48.0D && notVisited(d.posX, d.posY, d.posZ)) {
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

        private boolean notVisited(int x, int y, int z) {
            for (Iterator<int[]> it = this.visited.iterator(); it.hasNext();) {
                int[] v = it.next();
                if (v[0] == x && v[1] == y && v[2] == z) {
                    return false;
                }
            }
            return true;
        }

        private boolean closerToCenterThan(double dist) {
            double dx = this.poiPos[0] + 0.5D - this.raider.posX, dy = this.poiPos[1] + 0.5D - this.raider.posY,
                dz = this.poiPos[2] + 0.5D - this.raider.posZ;
            return dx * dx + dy * dy + dz * dz < dist * dist;
        }

        @Override
        public boolean continueExecuting() {
            if (this.raider.getNavigator()
                .noPath()) {
                return false;
            }
            return this.raider.getAttackTarget() == null
                && !closerToCenterThan(this.raider.width + this.distanceToPoi)
                && !this.stuck;
        }

        @Override
        public void startExecuting() {
            raider(this.raider).setNoActionTime(0);
            this.raider.getNavigator()
                .tryMoveToXYZ(this.poiPos[0], this.poiPos[1], this.poiPos[2], this.speedModifier);
            this.stuck = false;
        }

        @Override
        public void resetTask() {
            if (closerToCenterThan(this.distanceToPoi)) {
                this.visited.add(this.poiPos);
            }
        }

        @Override
        public void updateTask() {
            if (this.raider.getNavigator()
                .noPath()) {
                Vec3 poi = Vec3.createVectorHelper(this.poiPos[0] + 0.5D, this.poiPos[1], this.poiPos[2] + 0.5D);
                Vec3 next = RandomPositionGenerator.findRandomTargetBlockTowards(this.raider, 16, 7, poi);
                if (next == null) {
                    next = RandomPositionGenerator.findRandomTargetBlockTowards(this.raider, 8, 7, poi);
                }
                if (next == null) {
                    this.stuck = true;
                    return;
                }
                this.raider.getNavigator()
                    .tryMoveToXYZ(next.xCoord, next.yCoord, next.zCoord, this.speedModifier);
            }
        }
    }

    /** RaiderCelebration: in a lost raid, its sound one time in 100, a jump one time in 50 unless it rides. */
    static final class Celebration extends EntityAIBase {

        private final EntityWitch mob;

        Celebration(EntityWitch mob) {
            this.mob = mob;
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            Raid raid = raider(this.mob).getCurrentRaid();
            return this.mob.isEntityAlive() && this.mob.getAttackTarget() == null && raid != null && raid.isLoss();
        }

        @Override
        public void updateTask() {
            if (this.mob.getRNG()
                .nextInt(100) == 0) {
                this.mob.playSound(
                    FutureOld.MOD_ID + ":entity.witch.celebrate",
                    1.0F,
                    (this.mob.getRNG()
                        .nextFloat()
                        - this.mob.getRNG()
                            .nextFloat())
                        * 0.2F + 1.0F);
            }
            if (this.mob.ridingEntity == null && this.mob.getRNG()
                .nextInt(50) == 0) {
                this.mob.getJumpHelper()
                    .setJumping();
            }
        }
    }
}
