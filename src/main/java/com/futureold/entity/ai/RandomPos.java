package com.futureold.entity.ai;

import java.util.Random;
import java.util.function.Supplier;

import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityCreature;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;

/** Random position picking for mob goals: 10 tries, best-valued cell wins. */
public final class RandomPos {

    private static final float SQRT_OF_TWO = (float) Math.sqrt(2.0D);

    private RandomPos() {}

    /** HoverRandomPos.getPos: a cell on the ground that way, then a few above it. */
    public static Vec3 hover(AiMob owner, int horizontalDist, int verticalDist, double xDir, double zDir,
        float maxXzRadiansDifference, int hoverMaxHeight, int hoverMinHeight) {
        EntityCreature mob = owner.ai().mob;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(owner, () -> {
            int[] direction = generateRandomDirectionWithinRadians(
                mob.getRNG(),
                0.0D,
                horizontalDist,
                verticalDist,
                0,
                xDir,
                zDir,
                maxXzRadiansDifference);
            if (direction == null) {
                return null;
            }
            int[] pos = landTowardDirection(owner, horizontalDist, restrict, direction);
            if (pos == null) {
                return null;
            }
            pos = moveUpToAboveSolid(
                mob.worldObj,
                pos,
                mob.getRNG()
                    .nextInt(hoverMaxHeight - hoverMinHeight + 1) + hoverMinHeight,
                Height.maxY(mob.worldObj));
            return !isWater(mob.worldObj, pos) && !hasMalus(owner, pos) ? pos : null;
        });
    }

    /** AirAndWaterRandomPos.getPos. */
    public static Vec3 airAndWater(AiMob owner, int horizontalDist, int verticalDist, int flyingHeight, double xDir,
        double zDir, double maxXzRadiansDifference) {
        boolean restrict = mobRestricted(owner.ai().mob, horizontalDist);
        return generateRandomPos(
            owner,
            () -> airAndWaterPos(
                owner,
                horizontalDist,
                verticalDist,
                flyingHeight,
                xDir,
                zDir,
                maxXzRadiansDifference,
                restrict));
    }

    /** AirRandomPos.getPosTowards: a cell out of water toward a place. */
    public static Vec3 airTowards(AiMob owner, int horizontalDist, int verticalDist, int flyingHeight, Vec3 towardsPos,
        double maxXzRadiansFromDir) {
        EntityCreature mob = owner.ai().mob;
        double dx = towardsPos.xCoord - mob.posX;
        double dz = towardsPos.zCoord - mob.posZ;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(owner, () -> {
            int[] pos = airAndWaterPos(
                owner,
                horizontalDist,
                verticalDist,
                flyingHeight,
                dx,
                dz,
                maxXzRadiansFromDir,
                restrict);
            return pos != null && !isWater(mob.worldObj, pos) ? pos : null;
        });
    }

    private static int[] airAndWaterPos(AiMob owner, int horizontalDist, int verticalDist, int flyingHeight,
        double xDir, double zDir, double maxXzRadiansDifference, boolean restrict) {
        EntityCreature mob = owner.ai().mob;
        int[] direction = generateRandomDirectionWithinRadians(
            mob.getRNG(),
            0.0D,
            horizontalDist,
            verticalDist,
            flyingHeight,
            xDir,
            zDir,
            maxXzRadiansDifference);
        if (direction == null) {
            return null;
        }
        int[] pos = towardDirection(mob, horizontalDist, mob.getRNG(), direction);
        if (Height.isOutside(mob.worldObj, pos[1]) || isRestricted(restrict, mob, pos)) {
            return null;
        }
        pos = moveUpOutOfSolid(mob.worldObj, pos, Height.maxY(mob.worldObj));
        return hasMalus(owner, pos) ? null : pos;
    }

    /** DefaultRandomPos.getPos: a cell about the mob where it could stand, of no malus. */
    public static Vec3 defaultPos(AiMob owner, int horizontalDist, int verticalDist) {
        EntityCreature mob = owner.ai().mob;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(
            owner,
            () -> defaultTowardDirection(
                owner,
                horizontalDist,
                restrict,
                generateRandomDirection(mob.getRNG(), horizontalDist, verticalDist)));
    }

    /** DefaultRandomPos.getPosAway: such a cell away from a place (within 90 degrees of straight away). */
    public static Vec3 defaultPosAway(AiMob owner, int horizontalDist, int verticalDist, double avoidX, double avoidZ) {
        EntityCreature mob = owner.ai().mob;
        double dx = mob.posX - avoidX;
        double dz = mob.posZ - avoidZ;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(owner, () -> {
            int[] direction = generateRandomDirectionWithinRadians(
                mob.getRNG(),
                0.0D,
                horizontalDist,
                verticalDist,
                0,
                dx,
                dz,
                (float) (Math.PI / 2));
            return direction == null ? null : defaultTowardDirection(owner, horizontalDist, restrict, direction);
        });
    }

    /** DefaultRandomPos.getPosTowards: such a cell toward a place (within the angle of straight toward it). */
    public static Vec3 defaultPosTowards(AiMob owner, int horizontalDist, int verticalDist, Vec3 towardsPos,
        double maxXzRadiansFromDir) {
        EntityCreature mob = owner.ai().mob;
        double dx = towardsPos.xCoord - mob.posX;
        double dz = towardsPos.zCoord - mob.posZ;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(owner, () -> {
            int[] direction = generateRandomDirectionWithinRadians(
                mob.getRNG(),
                0.0D,
                horizontalDist,
                verticalDist,
                0,
                dx,
                dz,
                maxXzRadiansFromDir);
            return direction == null ? null : defaultTowardDirection(owner, horizontalDist, restrict, direction);
        });
    }

    /** BehaviorUtils.getRandomSwimmablePos: DefaultRandomPos.getPos, tried again (10 times at most) out of water. */
    public static Vec3 swimmablePos(AiMob owner, int horizontalDist, int verticalDist) {
        World world = owner.ai().mob.worldObj;
        Vec3 targetPos = defaultPos(owner, horizontalDist, verticalDist);
        int count = 0;
        while (targetPos != null
            && !isWater(
                world,
                MathHelper.floor_double(targetPos.xCoord),
                MathHelper.floor_double(targetPos.yCoord),
                MathHelper.floor_double(targetPos.zCoord))
            && count++ < 10) {
            targetPos = defaultPos(owner, horizontalDist, verticalDist);
        }
        return targetPos;
    }

    private static int[] defaultTowardDirection(AiMob owner, int horizontalDist, boolean restrict, int[] direction) {
        int[] pos = landTowardDirection(owner, horizontalDist, restrict, direction);
        return pos != null && !hasMalus(owner, pos) ? pos : null;
    }

    /** LandRandomPos.getPos: a cell where the mob could stand, out of what is solid there, not water nor of malus. */
    public static Vec3 landPos(AiMob owner, int horizontalDist, int verticalDist) {
        EntityCreature mob = owner.ai().mob;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(owner, () -> {
            int[] pos = landTowardDirection(
                owner,
                horizontalDist,
                restrict,
                generateRandomDirection(mob.getRNG(), horizontalDist, verticalDist));
            if (pos == null) {
                return null;
            }
            pos = moveUpOutOfSolid(mob.worldObj, pos, Height.maxY(mob.worldObj));
            return !isWater(mob.worldObj, pos) && !hasMalus(owner, pos) ? pos : null;
        });
    }

    /** LandRandomPos.getPos(mob, h, v, positionWeight): the best of 10 such cells by the weight. */
    public static Vec3 landPos(AiMob owner, int horizontalDist, int verticalDist,
        java.util.function.ToDoubleFunction<int[]> weight) {
        EntityCreature mob = owner.ai().mob;
        boolean restrict = mobRestricted(mob, horizontalDist);
        double bestWeight = Double.NEGATIVE_INFINITY;
        int[] bestPos = null;
        for (int i = 0; i < 10; i++) {
            int[] pos = landTowardDirection(
                owner,
                horizontalDist,
                restrict,
                generateRandomDirection(mob.getRNG(), horizontalDist, verticalDist));
            if (pos == null) {
                continue;
            }
            pos = moveUpOutOfSolid(mob.worldObj, pos, Height.maxY(mob.worldObj));
            if (isWater(mob.worldObj, pos) || hasMalus(owner, pos)) {
                continue;
            }
            double w = weight.applyAsDouble(pos);
            if (w > bestWeight) {
                bestWeight = w;
                bestPos = pos;
            }
        }
        return bestPos == null ? null : Vec3.createVectorHelper(bestPos[0] + 0.5D, bestPos[1], bestPos[2] + 0.5D);
    }

    /** A random land position away from a place. */
    public static Vec3 landPosAway(AiMob owner, int horizontalDist, int verticalDist, Vec3 avoidPos) {
        return landPosAway(owner, 0.0D, horizontalDist, verticalDist, avoidPos);
    }

    /** LandRandomPos.getPosAway with a least distance (SpearUseGoal's backing off). */
    public static Vec3 landPosAway(AiMob owner, double minHorizontalDist, double horizontalDist, int verticalDist,
        Vec3 avoidPos) {
        EntityCreature mob = owner.ai().mob;
        double dx = mob.posX - avoidPos.xCoord;
        double dy = mob.boundingBox.minY - avoidPos.yCoord;
        double dz = mob.posZ - avoidPos.zCoord;
        if (dx * dx + dy * dy + dz * dz == 0.0D) {
            dx = mob.getRNG()
                .nextDouble() - 0.5D;
            dz = mob.getRNG()
                .nextDouble() - 0.5D;
        }
        double dirX = dx;
        double dirZ = dz;
        boolean restrict = mobRestricted(mob, horizontalDist);
        return generateRandomPos(owner, () -> {
            int[] direction = generateRandomDirectionWithinRadians(
                mob.getRNG(),
                minHorizontalDist,
                horizontalDist,
                verticalDist,
                0,
                dirX,
                dirZ,
                (float) (Math.PI / 2));
            if (direction == null) {
                return null;
            }
            int[] pos = landTowardDirection(owner, horizontalDist, restrict, direction);
            if (pos == null) {
                return null;
            }
            pos = moveUpOutOfSolid(mob.worldObj, pos, Height.maxY(mob.worldObj));
            return !isWater(mob.worldObj, pos) && !hasMalus(owner, pos) ? pos : null;
        });
    }

    public static int[] generateRandomDirection(Random random, int horizontalDist, int verticalDist) {
        int xt = random.nextInt(2 * horizontalDist + 1) - horizontalDist;
        int yt = random.nextInt(2 * verticalDist + 1) - verticalDist;
        int zt = random.nextInt(2 * horizontalDist + 1) - horizontalDist;
        return new int[] { xt, yt, zt };
    }

    public static int[] generateRandomDirectionWithinRadians(Random random, double minHorizontalDist,
        double maxHorizontalDist, int verticalDist, int flyingHeight, double xDir, double zDir,
        double maxXzRadiansFromDir) {
        double yRadiansCenter = Math.atan2(zDir, xDir) - (float) (Math.PI / 2);
        double yRadians = yRadiansCenter + (2.0F * random.nextFloat() - 1.0F) * maxXzRadiansFromDir;
        double t = Math.sqrt(random.nextDouble());
        double dist = (minHorizontalDist + t * (maxHorizontalDist - minHorizontalDist)) * SQRT_OF_TWO;
        double xt = -dist * Math.sin(yRadians);
        double zt = dist * Math.cos(yRadians);
        if (Math.abs(xt) > maxHorizontalDist || Math.abs(zt) > maxHorizontalDist) {
            return null;
        }
        int yt = random.nextInt(2 * verticalDist + 1) - verticalDist + flyingHeight;
        return new int[] { MathHelper.floor_double(xt), yt, MathHelper.floor_double(zt) };
    }

    /** RandomPos.generateRandomPosTowardDirection: the offset from the mob, pulled toward its home if it has one. */
    public static int[] towardDirection(EntityCreature mob, double xzDist, Random random, int[] direction) {
        double xt = direction[0];
        double zt = direction[2];
        if (mob.hasHome() && xzDist > 1.0D) {
            ChunkCoordinates center = mob.getHomePosition();
            if (mob.posX > center.posX) {
                xt -= random.nextDouble() * xzDist / 2.0D;
            } else {
                xt += random.nextDouble() * xzDist / 2.0D;
            }
            if (mob.posZ > center.posZ) {
                zt -= random.nextDouble() * xzDist / 2.0D;
            } else {
                zt += random.nextDouble() * xzDist / 2.0D;
            }
        }
        return new int[] { MathHelper.floor_double(xt + mob.posX), MathHelper.floor_double(direction[1] + mob.posY),
            MathHelper.floor_double(zt + mob.posZ) };
    }

    /** LandRandomPos.generateRandomPosTowardDirection: such a cell, where the mob could stand. */
    private static int[] landTowardDirection(AiMob owner, double horizontalDist, boolean restrict, int[] direction) {
        EntityCreature mob = owner.ai().mob;
        int[] pos = towardDirection(mob, horizontalDist, mob.getRNG(), direction);
        return !Height.isOutside(mob.worldObj, pos[1]) && !isRestricted(restrict, mob, pos)
            && owner.ai().navigation.isStableDestination(pos[0], pos[1], pos[2]) ? pos : null;
    }

    public static int[] moveUpOutOfSolid(World world, int[] pos, int maxY) {
        if (!isSolid(world, pos[0], pos[1], pos[2])) {
            return pos;
        }
        maxY = Math.min(maxY, Height.scanCeiling(world, pos[1]));
        int y = pos[1] + 1;
        while (y <= maxY && isSolid(world, pos[0], y, pos[2])) {
            y++;
        }
        return new int[] { pos[0], y, pos[2] };
    }

    public static int[] moveUpToAboveSolid(World world, int[] pos, int aboveSolidAmount, int maxY) {
        if (!isSolid(world, pos[0], pos[1], pos[2])) {
            return pos;
        }
        maxY = Math.min(maxY, Height.scanCeiling(world, pos[1]));
        int y = pos[1] + 1;
        while (y <= maxY && isSolid(world, pos[0], y, pos[2])) {
            y++;
        }
        int firstNonSolidY = y;
        while (y <= maxY && y - firstNonSolidY < aboveSolidAmount) {
            y++;
            if (isSolid(world, pos[0], y, pos[2])) {
                y--;
                break;
            }
        }
        return new int[] { pos[0], y, pos[2] };
    }

    /** The best of 10 tries by the mob's walk target value, at the bottom middle of its cell. */
    public static Vec3 generateRandomPos(AiMob owner, Supplier<int[]> posSupplier) {
        double bestWeight = Double.NEGATIVE_INFINITY;
        int[] bestPos = null;
        for (int i = 0; i < 10; i++) {
            int[] pos = posSupplier.get();
            if (pos != null) {
                double value = owner.getWalkTargetValue(pos[0], pos[1], pos[2]);
                if (value > bestWeight) {
                    bestWeight = value;
                    bestPos = pos;
                }
            }
        }
        return bestPos == null ? null : Vec3.createVectorHelper(bestPos[0] + 0.5D, bestPos[1], bestPos[2] + 0.5D);
    }

    // ------------------------------------------------------------------ GoalUtils

    public static boolean mobRestricted(EntityCreature mob, double horizontalDist) {
        if (!mob.hasHome()) {
            return false;
        }
        ChunkCoordinates home = mob.getHomePosition();
        double r = mob.func_110174_bM() + horizontalDist + 1.0D;
        double dx = home.posX + 0.5D - mob.posX;
        double dy = home.posY + 0.5D - mob.posY;
        double dz = home.posZ + 0.5D - mob.posZ;
        return dx * dx + dy * dy + dz * dz < r * r;
    }

    public static boolean isRestricted(boolean restrict, EntityCreature mob, int[] pos) {
        return restrict && !mob.isWithinHomeDistance(pos[0], pos[1], pos[2]);
    }

    public static boolean isWater(World world, int[] pos) {
        return isWater(world, pos[0], pos[1], pos[2]);
    }

    /** Water there (a waterlogged block too). */
    public static boolean isWater(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial() == Material.water || Waterlog.isWaterlogged(world, x, y, z);
    }

    private static boolean hasMalus(AiMob owner, int[] pos) {
        return owner.ai()
            .getPathfindingMalus(WalkNodeEvaluator.getPathTypeStatic(owner.ai().mob.worldObj, pos[0], pos[1], pos[2]))
            != 0.0F;
    }

    /** BlockState.isSolid: a collision box big enough on average (0.73), or a block high. */
    public static boolean isSolid(World world, int x, int y, int z) {
        AxisAlignedBB box = world.getBlock(x, y, z)
            .getCollisionBoundingBoxFromPool(world, x, y, z);
        if (box == null) {
            return false;
        }
        double sx = box.maxX - box.minX;
        double sy = box.maxY - box.minY;
        double sz = box.maxZ - box.minZ;
        return (sx + sy + sz) / 3.0D >= 0.7291666666666666D || sy >= 1.0D;
    }
}
