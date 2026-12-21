package com.futureold.entity.ai;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.entity.EntityCreature;
import net.minecraft.util.MathHelper;

/** Where the mob wants to go and how fast; walkers turn, walk and jump. */
public class MoveControl {

    public enum Operation {
        WAIT,
        MOVE_TO,
        STRAFE,
        JUMPING
    }

    protected final MobAi ai;
    protected final EntityCreature mob;
    protected double wantedX;
    protected double wantedY;
    protected double wantedZ;
    protected double speedModifier;
    protected Operation operation = Operation.WAIT;

    protected float strafeForwards;
    protected float strafeRight;

    public MoveControl(MobAi ai) {
        this.ai = ai;
        this.mob = ai.mob;
    }

    public boolean hasWanted() {
        return this.operation == Operation.MOVE_TO;
    }

    public double getSpeedModifier() {
        return this.speedModifier;
    }

    public double getWantedX() {
        return this.wantedX;
    }

    public double getWantedY() {
        return this.wantedY;
    }

    public double getWantedZ() {
        return this.wantedZ;
    }

    public void setWantedPosition(double x, double y, double z, double speedModifier) {
        this.wantedX = x;
        this.wantedY = y;
        this.wantedZ = z;
        this.speedModifier = speedModifier;
        if (this.operation != Operation.JUMPING) {
            this.operation = Operation.MOVE_TO;
        }
    }

    /** setWait: nowhere to go. */
    public void setWait() {
        this.operation = Operation.WAIT;
    }

    public void strafe(float forwards, float right) {
        this.operation = Operation.STRAFE;
        this.strafeForwards = forwards;
        this.strafeRight = right;
        this.speedModifier = 0.25D;
    }

    public void tick() {
        if (this.operation == Operation.STRAFE) {
            float speed = (float) this.ai.movementSpeed();
            float speedModified = (float) this.speedModifier * speed;
            float xa = this.strafeForwards;
            float za = this.strafeRight;
            float dist = MathHelper.sqrt_float(xa * xa + za * za);
            if (dist < 1.0F) {
                dist = 1.0F;
            }
            dist = speedModified / dist;
            xa *= dist;
            za *= dist;
            float sin = MathHelper.sin(this.mob.rotationYaw * (float) (Math.PI / 180.0D));
            float cos = MathHelper.cos(this.mob.rotationYaw * (float) (Math.PI / 180.0D));
            float dx = xa * cos - za * sin;
            float dz = za * cos + xa * sin;
            if (!isWalkable(dx, dz)) {
                this.strafeForwards = 1.0F;
                this.strafeRight = 0.0F;
            }
            this.ai.setSpeed(speedModified);
            this.mob.moveForward = this.strafeForwards;
            this.mob.moveStrafing = this.strafeRight;
            this.operation = Operation.WAIT;
        } else if (this.operation == Operation.MOVE_TO) {
            this.operation = Operation.WAIT;
            double xd = this.wantedX - this.mob.posX;
            double zd = this.wantedZ - this.mob.posZ;
            double yd = this.wantedY - this.mob.posY;
            double dd = xd * xd + yd * yd + zd * zd;
            if (dd < 2.5000003E-7F) {
                this.mob.setMoveForward(0.0F);
                return;
            }
            float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
            this.mob.rotationYaw = rotlerp(this.mob.rotationYaw, yRotD, 90.0F);
            this.ai.setSpeed((float) (this.speedModifier * this.ai.movementSpeed()));
            int x = MathHelper.floor_double(this.mob.posX);
            int y = MathHelper.floor_double(this.mob.posY);
            int z = MathHelper.floor_double(this.mob.posZ);
            Block block = this.mob.worldObj.getBlock(x, y, z);
            double top = WalkNodeEvaluator.collisionTop(this.mob.worldObj, x, y, z);
            if (yd > this.mob.stepHeight && xd * xd + zd * zd < Math.max(1.0F, this.mob.width)
                || !Double.isNaN(top) && this.mob.posY < top
                    && !(block instanceof BlockDoor)
                    && !(block instanceof BlockFence)) {
                this.ai.jump();
                this.operation = Operation.JUMPING;
            }
        } else if (this.operation == Operation.JUMPING) {
            this.ai.setSpeed((float) (this.speedModifier * this.ai.movementSpeed()));
            if (this.mob.onGround || this.mob.isInWater() || this.mob.handleLavaMovement()) {
                this.operation = Operation.WAIT;
            }
        } else {
            this.mob.setMoveForward(0.0F);
        }
    }

    /** The cell the strafe goes to is one to walk on. */
    private boolean isWalkable(float dx, float dz) {
        PathNavigation nav = this.ai.navigation;
        if (nav != null) {
            return nav.getNodeEvaluator()
                .getPathType(
                    this.mob.worldObj,
                    MathHelper.floor_double(this.mob.posX + dx),
                    MathHelper.floor_double(this.mob.posY),
                    MathHelper.floor_double(this.mob.posZ + dz))
                == PathType.WALKABLE;
        }
        return true;
    }

    protected float rotlerp(float a, float b, float max) {
        float diff = MathHelper.wrapAngleTo180_float(b - a);
        if (diff > max) {
            diff = max;
        }
        if (diff < -max) {
            diff = -max;
        }
        float result = a + diff;
        if (result < 0.0F) {
            result += 360.0F;
        } else if (result > 360.0F) {
            result -= 360.0F;
        }
        return result;
    }

    /** Flying move control: turns and flies toward the target at a steady speed. */
    public static class Flying extends MoveControl {

        private final int maxTurn;
        private final boolean hoversInPlace;

        public Flying(MobAi ai, int maxTurn, boolean hoversInPlace) {
            super(ai);
            this.maxTurn = maxTurn;
            this.hoversInPlace = hoversInPlace;
        }

        @Override
        public void tick() {
            if (this.operation == Operation.MOVE_TO) {
                this.operation = Operation.WAIT;
                this.ai.noGravity = true;
                double xd = this.wantedX - this.mob.posX;
                double yd = this.wantedY - this.mob.posY;
                double zd = this.wantedZ - this.mob.posZ;
                double dd = xd * xd + yd * yd + zd * zd;
                if (dd < 2.5000003E-7F) {
                    this.ai.yya = 0.0F;
                    this.mob.setMoveForward(0.0F);
                    return;
                }
                float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
                this.mob.rotationYaw = rotlerp(this.mob.rotationYaw, yRotD, 90.0F);
                float speed;
                if (this.mob.onGround) {
                    speed = (float) (this.speedModifier * this.ai.movementSpeed());
                } else {
                    speed = (float) (this.speedModifier * this.ai.flyingSpeed);
                }
                this.ai.setSpeed(speed);
                double sd = Math.sqrt(xd * xd + zd * zd);
                if (Math.abs(yd) > 1.0E-5F || Math.abs(sd) > 1.0E-5F) {
                    float xRotD = (float) (-(Math.atan2(yd, sd) * 180.0F / (float) Math.PI));
                    this.ai.setXRot(rotlerp(this.mob.rotationPitch, xRotD, this.maxTurn));
                    this.ai.yya = yd > 0.0D ? speed : -speed;
                }
            } else {
                if (!this.hoversInPlace) {
                    this.ai.noGravity = false;
                }
                this.ai.yya = 0.0F;
                this.mob.setMoveForward(0.0F);
            }
        }
    }

    /** Ghast move control: pushes toward the target every few ticks if the way is clear. */
    public static class Ghast extends MoveControl {

        /** What the careful mob keeps away from (HAPPY_GHAST_AVOIDS). */
        public interface Avoids {

            boolean avoids(net.minecraft.world.World world, int x, int y, int z);
        }

        private int floatDuration;
        private final boolean careful;
        private final java.util.function.BooleanSupplier shouldBeStopped;
        private final Runnable stopInPlace;
        private final Avoids avoids;

        public Ghast(MobAi ai, boolean careful, java.util.function.BooleanSupplier shouldBeStopped,
            Runnable stopInPlace, Avoids avoids) {
            super(ai);
            this.careful = careful;
            this.shouldBeStopped = shouldBeStopped;
            this.stopInPlace = stopInPlace;
            this.avoids = avoids;
        }

        @Override
        public void tick() {
            if (this.shouldBeStopped.getAsBoolean()) {
                this.operation = Operation.WAIT;
                this.stopInPlace.run();
            }
            if (this.operation == Operation.MOVE_TO && this.floatDuration-- <= 0) {
                this.floatDuration = this.floatDuration + this.mob.getRNG()
                    .nextInt(5) + 2;
                double tx = this.wantedX - this.mob.posX;
                double ty = this.wantedY - this.mob.posY;
                double tz = this.wantedZ - this.mob.posZ;
                if (canReach(tx, ty, tz)) {
                    double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
                    double k = len < 1.0E-4D ? 0.0D : this.ai.flyingSpeed * 5.0D / 3.0D / len;
                    this.mob.motionX += tx * k;
                    this.mob.motionY += ty * k;
                    this.mob.motionZ += tz * k;
                } else {
                    this.operation = Operation.WAIT;
                }
            }
        }

        private boolean canReach(double tx, double ty, double tz) {
            net.minecraft.util.AxisAlignedBB aabb = this.mob.boundingBox;
            net.minecraft.util.AxisAlignedBB atDestination = aabb.getOffsetBoundingBox(tx, ty, tz);
            net.minecraft.world.World world = this.mob.worldObj;
            if (this.careful) {
                // BlockPos.betweenClosed of the box a block bigger
                int x0 = MathHelper.floor_double(atDestination.minX - 1.0D);
                int y0 = MathHelper.floor_double(atDestination.minY - 1.0D);
                int z0 = MathHelper.floor_double(atDestination.minZ - 1.0D);
                int x1 = MathHelper.floor_double(atDestination.maxX + 1.0D);
                int y1 = MathHelper.floor_double(atDestination.maxY + 1.0D);
                int z1 = MathHelper.floor_double(atDestination.maxZ + 1.0D);
                for (int x = x0; x <= x1; x++) {
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            if (!blockTraversalPossible(world, null, null, x, y, z, false, false)) {
                                return false;
                            }
                        }
                    }
                }
            }
            boolean isInWater = this.mob.isInWater();
            boolean isInLava = this.mob.handleLavaMovement();
            double[] start = { this.mob.posX, this.mob.boundingBox.minY, this.mob.posZ };
            double[] end = { start[0] + tx, start[1] + ty, start[2] + tz };
            return forEachBlockIntersectedBetween(start, end, atDestination, (x, y, z) -> intersects(aabb, x, y, z)
                || blockTraversalPossible(world, start, end, x, y, z, isInWater, isInLava));
        }

        private static boolean intersects(net.minecraft.util.AxisAlignedBB b, int x, int y, int z) {
            return b.minX < x + 1 && b.maxX > x && b.minY < y + 1 && b.maxY > y && b.minZ < z + 1 && b.maxZ > z;
        }

        private boolean blockTraversalPossible(net.minecraft.world.World world, double[] start, double[] end, int x,
            int y, int z, boolean canPathThroughWater, boolean canPathThroughLava) {
            Block block = world.getBlock(x, y, z);
            boolean fluidHere = block.getMaterial()
                .isLiquid() || com.futureold.waterlog.Waterlog.isWaterlogged(world, x, y, z);
            if (block.getMaterial() == net.minecraft.block.material.Material.air) {
                return true;
            }
            boolean preciseBlockCollisions = start != null && end != null;
            java.util.List<net.minecraft.util.AxisAlignedBB> shape = collisionShape(world, block, x, y, z);
            boolean pathNoCollisions = preciseBlockCollisions ? !collidedWithShapeMovingFrom(start, end, shape)
                : shape.isEmpty();
            if (!this.careful) {
                return pathNoCollisions;
            }
            if (this.avoids.avoids(world, x, y, z)) {
                return false;
            }
            if (fluidHere) {
                boolean lava = block.getMaterial() == net.minecraft.block.material.Material.lava;
                boolean water = !lava && (block.getMaterial() == net.minecraft.block.material.Material.water
                    || com.futureold.waterlog.Waterlog.isWaterlogged(world, x, y, z));
                if (water || lava) {
                    if (!preciseBlockCollisions || collidedWithShapeMovingFrom(
                        start,
                        end,
                        java.util.Collections.singletonList(fluidBox(world, block, x, y, z)))) {
                        return water ? canPathThroughWater : canPathThroughLava;
                    }
                }
            }
            return pathNoCollisions;
        }

        /** FluidState.getAABB: the fluid's height in its cell (full under the same fluid). */
        private static net.minecraft.util.AxisAlignedBB fluidBox(net.minecraft.world.World world, Block block, int x,
            int y, int z) {
            double h;
            if (!block.getMaterial()
                .isLiquid()) {
                // a waterlogged block holds a source
                h = 8.0D / 9.0D;
            } else if (world.getBlock(x, y + 1, z)
                .getMaterial() == block.getMaterial()) {
                h = 1.0D;
            } else {
                h = 1.0D - net.minecraft.block.BlockLiquid.getLiquidHeightPercent(world.getBlockMetadata(x, y, z));
            }
            return net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + h, z + 1);
        }

        @SuppressWarnings("unchecked")
        private java.util.List<net.minecraft.util.AxisAlignedBB> collisionShape(net.minecraft.world.World world,
            Block block, int x, int y, int z) {
            java.util.List<net.minecraft.util.AxisAlignedBB> list = new java.util.ArrayList<>();
            block.addCollisionBoxesToList(
                world,
                x,
                y,
                z,
                net.minecraft.util.AxisAlignedBB.getBoundingBox(x - 1, y - 1, z - 1, x + 2, y + 2, z + 2),
                list,
                this.mob);
            return list;
        }

        /** Entity.collidedWithShapeMovingFrom: the box swept from start to end meets one of the boxes. */
        private boolean collidedWithShapeMovingFrom(double[] from, double[] to,
            java.util.List<net.minecraft.util.AxisAlignedBB> boxes) {
            double hw = this.mob.width / 2.0D;
            double hh = this.mob.height / 2.0D;
            net.minecraft.util.Vec3 a = net.minecraft.util.Vec3.createVectorHelper(from[0], from[1] + hh, from[2]);
            net.minecraft.util.Vec3 b = net.minecraft.util.Vec3.createVectorHelper(to[0], to[1] + hh, to[2]);
            for (net.minecraft.util.AxisAlignedBB s : boxes) {
                // AABB.collidedAlongVector
                net.minecraft.util.AxisAlignedBB inflated = s.expand(hw - 1.0E-7D, hh - 1.0E-7D, hw - 1.0E-7D);
                if (contains(inflated, b) || contains(inflated, a) || inflated.calculateIntercept(a, b) != null) {
                    return true;
                }
            }
            return false;
        }

        private static boolean contains(net.minecraft.util.AxisAlignedBB box, net.minecraft.util.Vec3 v) {
            return v.xCoord >= box.minX && v.xCoord < box.maxX && v.yCoord >= box.minY && v.yCoord < box.maxY
                && v.zCoord >= box.minZ && v.zCoord < box.maxZ;
        }

        private interface Visitor {

            boolean visit(int x, int y, int z);
        }

        /** Visits each block the box crosses on its way from start to end. */
        private static boolean forEachBlockIntersectedBetween(double[] from, double[] to,
            net.minecraft.util.AxisAlignedBB atTarget, Visitor visitor) {
            double dx = to[0] - from[0];
            double dy = to[1] - from[1];
            double dz = to[2] - from[2];
            if (dx * dx + dy * dy + dz * dz < 1.0E-5F * 1.0E-5F) {
                return box(atTarget, null, visitor);
            }
            java.util.Set<Long> visited = new java.util.HashSet<>();
            if (!box(atTarget.getOffsetBoundingBox(-dx, -dy, -dz), visited, visitor)) {
                return false;
            }
            if (!addCollisionsAlongTravel(visited, dx, dy, dz, atTarget, visitor)) {
                return false;
            }
            return box(atTarget, visited, visitor);
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (long) z & 0x3FFFFFFL;
        }

        /** The blocks from the box's min corner to its max (BlockPos.betweenCornersInDirection), not yet visited. */
        private static boolean box(net.minecraft.util.AxisAlignedBB b, java.util.Set<Long> visited, Visitor visitor) {
            return cells(
                MathHelper.floor_double(b.minX),
                MathHelper.floor_double(b.minY),
                MathHelper.floor_double(b.minZ),
                MathHelper.floor_double(b.maxX),
                MathHelper.floor_double(b.maxY),
                MathHelper.floor_double(b.maxZ),
                visited,
                visitor);
        }

        private static boolean cells(int ax, int ay, int az, int bx, int by, int bz, java.util.Set<Long> visited,
            Visitor visitor) {
            for (int x = Math.min(ax, bx); x <= Math.max(ax, bx); x++) {
                for (int y = Math.min(ay, by); y <= Math.max(ay, by); y++) {
                    for (int z = Math.min(az, bz); z <= Math.max(az, bz); z++) {
                        if ((visited == null || visited.add(key(x, y, z))) && !visitor.visit(x, y, z)) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        private static int sign(double d) {
            return d == 0.0D ? 0 : d > 0.0D ? 1 : -1;
        }

        private static double frac(double d) {
            return d - Math.floor(d);
        }

        /** BlockGetter.getFurthestCorner (as 26.3 has it). */
        private static int[] furthestCorner(double dx, double dy, double dz) {
            double xDot = Math.abs(dx);
            double yDot = Math.abs(dy);
            double zDot = Math.abs(dz);
            int xSign = dx >= 0.0D ? 1 : -1;
            int ySign = dy >= 0.0D ? 1 : -1;
            int zSign = dz >= 0.0D ? 1 : -1;
            if (xDot <= yDot && xDot <= zDot) {
                return new int[] { -xSign, -zSign, ySign };
            }
            return yDot <= zDot ? new int[] { zSign, -ySign, -xSign } : new int[] { -ySign, xSign, -zSign };
        }

        /** BlockGetter.addCollisionsAlongTravel: false if the visitor stopped. */
        private static boolean addCollisionsAlongTravel(java.util.Set<Long> visited, double mx, double my, double mz,
            net.minecraft.util.AxisAlignedBB atTarget, Visitor visitor) {
            double sx = atTarget.maxX - atTarget.minX;
            double sy = atTarget.maxY - atTarget.minY;
            double sz = atTarget.maxZ - atTarget.minZ;
            int[] c = furthestCorner(mx, my, mz);
            double toX = (atTarget.minX + atTarget.maxX) / 2.0D + sx * 0.5D * c[0];
            double toY = (atTarget.minY + atTarget.maxY) / 2.0D + sy * 0.5D * c[1];
            double toZ = (atTarget.minZ + atTarget.maxZ) / 2.0D + sz * 0.5D * c[2];
            double fromX = toX - mx;
            double fromY = toY - my;
            double fromZ = toZ - mz;
            int bx = MathHelper.floor_double(fromX);
            int by = MathHelper.floor_double(fromY);
            int bz = MathHelper.floor_double(fromZ);
            int signX = sign(mx);
            int signY = sign(my);
            int signZ = sign(mz);
            double tDeltaX = signX == 0 ? Double.MAX_VALUE : signX / mx;
            double tDeltaY = signY == 0 ? Double.MAX_VALUE : signY / my;
            double tDeltaZ = signZ == 0 ? Double.MAX_VALUE : signZ / mz;
            double tX = tDeltaX * (signX > 0 ? 1.0D - frac(fromX) : frac(fromX));
            double tY = tDeltaY * (signY > 0 ? 1.0D - frac(fromY) : frac(fromY));
            double tZ = tDeltaZ * (signZ > 0 ? 1.0D - frac(fromZ) : frac(fromZ));
            net.minecraft.util.Vec3 fromCorner = net.minecraft.util.Vec3.createVectorHelper(fromX, fromY, fromZ);
            net.minecraft.util.Vec3 toCorner = net.minecraft.util.Vec3.createVectorHelper(toX, toY, toZ);
            while (tX <= 1.0D || tY <= 1.0D || tZ <= 1.0D) {
                if (tX < tY) {
                    if (tX < tZ) {
                        bx += signX;
                        tX += tDeltaX;
                    } else {
                        bz += signZ;
                        tZ += tDeltaZ;
                    }
                } else if (tY < tZ) {
                    by += signY;
                    tY += tDeltaY;
                } else {
                    bz += signZ;
                    tZ += tDeltaZ;
                }
                net.minecraft.util.MovingObjectPosition hit = net.minecraft.util.AxisAlignedBB
                    .getBoundingBox(bx, by, bz, bx + 1, by + 1, bz + 1)
                    .calculateIntercept(fromCorner, toCorner);
                if (hit != null) {
                    net.minecraft.util.Vec3 p = hit.hitVec;
                    double hx = MathHelper.clamp_double(p.xCoord, bx + 1.0E-5F, bx + 1.0D - 1.0E-5F);
                    double hy = MathHelper.clamp_double(p.yCoord, by + 1.0E-5F, by + 1.0D - 1.0E-5F);
                    double hz = MathHelper.clamp_double(p.zCoord, bz + 1.0E-5F, bz + 1.0D - 1.0E-5F);
                    int ox = MathHelper.floor_double(hx - sx * c[0]);
                    int oy = MathHelper.floor_double(hy - sy * c[1]);
                    int oz = MathHelper.floor_double(hz - sz * c[2]);
                    if (!cells(bx, by, bz, ox, oy, oz, visited, visitor)) {
                        return false;
                    }
                }
            }
            return true;
        }
    }

    /** Smooth swimming: turns body, head and pitch toward the target in water. */
    public static class SmoothSwimming extends MoveControl {

        private final int maxTurnX;
        private final int maxTurnY;
        private final float inWaterSpeedModifier;
        private final float outsideWaterSpeedModifier;
        private final boolean applyGravity;

        public SmoothSwimming(MobAi ai, int maxTurnX, int maxTurnY, float inWaterSpeedModifier,
            float outsideWaterSpeedModifier, boolean applyGravity) {
            super(ai);
            this.maxTurnX = maxTurnX;
            this.maxTurnY = maxTurnY;
            this.inWaterSpeedModifier = inWaterSpeedModifier;
            this.outsideWaterSpeedModifier = outsideWaterSpeedModifier;
            this.applyGravity = applyGravity;
        }

        @Override
        public void tick() {
            if (this.applyGravity && this.mob.isInWater()) {
                this.mob.motionY += 0.005D;
            }
            if (this.operation == Operation.MOVE_TO && !this.ai.navigation.isDone()) {
                double xd = this.wantedX - this.mob.posX;
                double yd = this.wantedY - this.mob.posY;
                double zd = this.wantedZ - this.mob.posZ;
                double dd = xd * xd + yd * yd + zd * zd;
                if (dd < 2.5000003E-7F) {
                    this.mob.moveForward = 0.0F;
                } else {
                    float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
                    this.mob.rotationYaw = rotlerp(this.mob.rotationYaw, yRotD, this.maxTurnY);
                    this.mob.renderYawOffset = this.mob.rotationYaw;
                    this.mob.rotationYawHead = this.mob.rotationYaw;
                    float speed = (float) (this.speedModifier * this.ai.movementSpeed());
                    if (this.mob.isInWater()) {
                        this.ai.setSpeed(speed * this.inWaterSpeedModifier);
                        double sqrt = Math.sqrt(xd * xd + zd * zd);
                        if (Math.abs(yd) > 1.0E-5F || Math.abs(sqrt) > 1.0E-5F) {
                            float xRotD = -((float) (Math.atan2(yd, sqrt) * 180.0F / (float) Math.PI));
                            xRotD = MathHelper.clamp_float(MobAi.wrapDegrees(xRotD), -this.maxTurnX, this.maxTurnX);
                            this.ai.setXRot(MobAi.rotateTowards(this.mob.rotationPitch, xRotD, 5.0F));
                        }
                        float cos = MathHelper.cos(this.mob.rotationPitch * (float) (Math.PI / 180.0D));
                        float sin = MathHelper.sin(this.mob.rotationPitch * (float) (Math.PI / 180.0D));
                        this.mob.moveForward = cos * speed;
                        this.ai.yya = -sin * speed;
                    } else {
                        float leftToTurn = Math.abs(MobAi.wrapDegrees(this.mob.rotationYaw - yRotD));
                        float turningSpeedFactor = 1.0F
                            - MathHelper.clamp_float((leftToTurn - 10.0F) / 50.0F, 0.0F, 1.0F);
                        this.ai.setSpeed(speed * this.outsideWaterSpeedModifier * turningSpeedFactor);
                    }
                }
            } else {
                this.ai.setSpeed(0.0F);
                this.mob.moveStrafing = 0.0F;
                this.ai.yya = 0.0F;
                this.mob.moveForward = 0.0F;
            }
        }
    }
}
