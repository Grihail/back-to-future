package com.futureold.entity;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.command.IEntitySelector;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.futureold.FutureOld;
import com.futureold.block.BlockTurtleEgg;
import com.futureold.block.ModBlocks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Makes vanilla mobs hunt baby turtles on land and zombies stamp on turtle eggs. */
public final class TurtlePredators {

    /** NearestAttackableTargetGoal's random interval of 10 as 1.7.10's chance (its tasks look every 3 ticks). */
    private static final int CHANCE = 3;

    private static final IEntitySelector BABY_ON_LAND = e -> e instanceof EntityLivingBase
        && EntityTurtle.BABY_ON_LAND.test((EntityLivingBase) e);

    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (event.world.isRemote) {
            return;
        }
        Entity e = event.entity;
        if (e instanceof EntityZombie && !(e instanceof EntityPigZombie)) {
            EntityZombie zombie = (EntityZombie) e;
            zombie.tasks.addTask(4, new ZombieAttackTurtleEgg(zombie, 1.0D, 3));
            zombie.targetTasks.addTask(5, target(zombie, true));
        } else if (e instanceof EntitySkeleton) {
            EntitySkeleton skeleton = (EntitySkeleton) e;
            skeleton.targetTasks.addTask(3, target(skeleton, true));
        } else if (e instanceof EntityWolf) {
            EntityWolf wolf = (EntityWolf) e;
            wolf.targetTasks.addTask(6, new NonTamed(wolf));
        }
    }

    private static EntityAINearestAttackableTarget target(EntityCreature mob, boolean mustSee) {
        return new EntityAINearestAttackableTarget(mob, EntityTurtle.class, CHANCE, mustSee, false, BABY_ON_LAND);
    }

    /** NonTameRandomTargetGoal of baby turtles on land: not while tamed, not in sight. */
    static final class NonTamed extends EntityAINearestAttackableTarget {

        private final EntityTameable tamable;

        NonTamed(EntityTameable tamable) {
            super(tamable, EntityTurtle.class, CHANCE, false, false, BABY_ON_LAND);
            this.tamable = tamable;
        }

        @Override
        public boolean shouldExecute() {
            return !this.tamable.isTamed() && super.shouldExecute();
        }
    }

    /** Zombie goal to walk to turtle eggs within 24 and stamp on them until they break. */
    static final class ZombieAttackTurtleEgg extends EntityAIBase {

        private static final double ACCEPTED_DISTANCE = 1.14D;
        private final EntityCreature mob;
        private final double speedModifier;
        private final int searchRange = 24;
        private final int verticalSearchRange;
        private long nextStartTime;
        private int tryTicks;
        private int maxStayTicks;
        private boolean reachedTarget;
        private int ticksSinceReachedGoal;
        private final int[] blockPos = new int[3];

        ZombieAttackTurtleEgg(EntityCreature mob, double speedModifier, int verticalSearchRange) {
            this.mob = mob;
            this.speedModifier = speedModifier;
            this.verticalSearchRange = verticalSearchRange;
            // MOVE | JUMP
            setMutexBits(5);
        }

        private static Block egg() {
            return ModBlocks.get("turtle_egg");
        }

        @Override
        public boolean shouldExecute() {
            World world = this.mob.worldObj;
            if (!world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
                return false;
            }
            long now = world.getTotalWorldTime();
            if (now < this.nextStartTime) {
                return false;
            }
            if (findNearestBlock()) {
                this.nextStartTime = now + 20;
                return true;
            }
            this.nextStartTime = now + 200 + this.mob.getRNG()
                .nextInt(200);
            return false;
        }

        @Override
        public boolean continueExecuting() {
            return this.tryTicks >= -this.maxStayTicks && this.tryTicks <= 1200
                && isValidTarget(this.mob.worldObj, this.blockPos[0], this.blockPos[1], this.blockPos[2]);
        }

        @Override
        public void startExecuting() {
            moveToTarget();
            this.tryTicks = 0;
            Random r = this.mob.getRNG();
            this.maxStayTicks = r.nextInt(r.nextInt(1200) + 1200) + 1200;
            this.ticksSinceReachedGoal = 0;
        }

        @Override
        public void resetTask() {
            this.mob.fallDistance = 1.0F;
        }

        private void moveToTarget() {
            this.mob.getNavigator()
                .tryMoveToXYZ(this.blockPos[0] + 0.5D, this.blockPos[1] + 1, this.blockPos[2] + 0.5D, this.speedModifier);
        }

        @Override
        public void updateTask() {
            // MoveToBlockGoal.tick
            double dx = this.blockPos[0] + 0.5D - this.mob.posX;
            double dy = this.blockPos[1] + 1.5D - this.mob.posY;
            double dz = this.blockPos[2] + 0.5D - this.mob.posZ;
            if (!(dx * dx + dy * dy + dz * dz < ACCEPTED_DISTANCE * ACCEPTED_DISTANCE)) {
                this.reachedTarget = false;
                this.tryTicks++;
                if (this.tryTicks % 40 == 0) {
                    moveToTarget();
                }
            } else {
                this.reachedTarget = true;
                this.tryTicks--;
            }
            // RemoveBlockGoal.tick
            World world = this.mob.worldObj;
            int[] eatPos = posWithBlock(
                world,
                MathHelper.floor_double(this.mob.posX),
                MathHelper.floor_double(this.mob.posY),
                MathHelper.floor_double(this.mob.posZ));
            Random random = this.mob.getRNG();
            if (!this.reachedTarget || eatPos == null) {
                return;
            }
            if (this.ticksSinceReachedGoal > 0) {
                this.mob.motionY = 0.3D;
                ((WorldServer) world).func_147487_a(
                    "iconcrack_" + Item.getIdFromItem(Items.egg) + "_0",
                    eatPos[0] + 0.5D,
                    eatPos[1] + 0.7D,
                    eatPos[2] + 0.5D,
                    3,
                    (random.nextFloat() - 0.5D) * 0.08D,
                    (random.nextFloat() - 0.5D) * 0.08D,
                    (random.nextFloat() - 0.5D) * 0.08D,
                    0.15F);
            }
            if (this.ticksSinceReachedGoal % 2 == 0) {
                this.mob.motionY = -0.3D;
                if (this.ticksSinceReachedGoal % 6 == 0) {
                    world.playSoundEffect(
                        this.blockPos[0] + 0.5D,
                        this.blockPos[1] + 0.5D,
                        this.blockPos[2] + 0.5D,
                        FutureOld.MOD_ID + ":entity.zombie.destroy_egg",
                        0.5F,
                        0.9F + random.nextFloat() * 0.2F);
                }
            }
            if (this.ticksSinceReachedGoal > 60) {
                world.setBlockToAir(eatPos[0], eatPos[1], eatPos[2]);
                for (int i = 0; i < 20; i++) {
                    ((WorldServer) world).func_147487_a(
                        "explode",
                        eatPos[0] + 0.5D,
                        eatPos[1],
                        eatPos[2] + 0.5D,
                        1,
                        random.nextGaussian() * 0.02D,
                        random.nextGaussian() * 0.02D,
                        random.nextGaussian() * 0.02D,
                        0.15F);
                }
                BlockTurtleEgg.playBreakSound(world, eatPos[0], eatPos[1], eatPos[2]);
            }
            this.ticksSinceReachedGoal++;
        }

        /** The eggs there, else under it, west, east, north, south of it, or two under. */
        private static int[] posWithBlock(World world, int x, int y, int z) {
            Block egg = egg();
            int[][] at = { { x, y, z }, { x, y - 1, z }, { x - 1, y, z }, { x + 1, y, z }, { x, y, z - 1 },
                { x, y, z + 1 }, { x, y - 2, z } };
            for (int[] p : at) {
                if (world.getBlock(p[0], p[1], p[2]) == egg) {
                    return p;
                }
            }
            return null;
        }

        /** MoveToBlockGoal.findNearestBlock (its restriction, 1.7.10's home, too). */
        private boolean findNearestBlock() {
            int mx = MathHelper.floor_double(this.mob.posX);
            int my = MathHelper.floor_double(this.mob.posY);
            int mz = MathHelper.floor_double(this.mob.posZ);
            for (int y = 0; y <= this.verticalSearchRange; y = y > 0 ? -y : 1 - y) {
                for (int r = 0; r < this.searchRange; r++) {
                    for (int x = 0; x <= r; x = x > 0 ? -x : 1 - x) {
                        for (int z = x < r && x > -r ? r : 0; z <= r; z = z > 0 ? -z : 1 - z) {
                            int px = mx + x;
                            int py = my + y - 1;
                            int pz = mz + z;
                            if (this.mob.isWithinHomeDistance(px, py, pz)
                                && isValidTarget(this.mob.worldObj, px, py, pz)) {
                                this.blockPos[0] = px;
                                this.blockPos[1] = py;
                                this.blockPos[2] = pz;
                                return true;
                            }
                        }
                    }
                }
            }
            return false;
        }

        /** RemoveBlockGoal.isValidTarget: the eggs, in a loaded chunk, with air over them twice. */
        private static boolean isValidTarget(World world, int x, int y, int z) {
            Block egg = egg();
            return egg != null && world.blockExists(x, y, z)
                && world.getBlock(x, y, z) == egg
                && world.isAirBlock(x, y + 1, z)
                && world.isAirBlock(x, y + 2, z);
        }
    }
}
