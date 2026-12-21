package com.futureold.entity.ai;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.block.BlockCauldron;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/** Finds and follows paths, gives up when stuck, and repaths when a block on the path changes. */
public abstract class PathNavigation {

    /** The navigations of each world that follow a path (26.3's ServerLevel.navigatingMobs). */
    private static final Map<World, Set<PathNavigation>> NAVIGATING = new WeakHashMap<>();

    protected final MobAi ai;
    protected final EntityCreature mob;
    protected final World level;
    protected Path path;
    protected double speedModifier;
    protected int tick;
    protected int lastStuckCheck;
    protected Vec3 lastStuckCheckPos = Vec3.createVectorHelper(0, 0, 0);
    protected ChunkCoordinates timeoutCachedNode = new ChunkCoordinates();
    protected long timeoutTimer;
    protected long lastTimeoutCheck;
    protected double timeoutLimit;
    protected float maxDistanceToWaypoint = 0.5F;
    protected boolean hasDelayedRecomputation;
    protected long timeLastRecompute;
    protected final NodeEvaluator nodeEvaluator;
    private ChunkCoordinates targetPos;
    private int reachRange;
    private float maxVisitedNodesMultiplier = 1.0F;
    private final PathFinder pathFinder;
    private boolean isStuck;
    private float requiredPathLength = 16.0F;

    protected PathNavigation(MobAi ai, NodeEvaluator nodeEvaluator) {
        this.ai = ai;
        this.mob = ai.mob;
        this.level = this.mob.worldObj;
        this.nodeEvaluator = nodeEvaluator;
        this.pathFinder = createPathFinder(
            nodeEvaluator,
            MathHelper.floor_double(
                this.mob.getEntityAttribute(SharedMonsterAttributes.followRange)
                    .getBaseValue() * 16.0D));
        if (!this.level.isRemote) {
            Set<PathNavigation> set = NAVIGATING.get(this.level);
            if (set == null) {
                set = Collections.newSetFromMap(new WeakHashMap<PathNavigation, Boolean>());
                NAVIGATING.put(this.level, set);
            }
            set.add(this);
        }
    }

    /** createPathFinder (a mob's own: the warden's). */
    protected PathFinder createPathFinder(NodeEvaluator nodeEvaluator, int maxVisitedNodes) {
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    /** Repaths navigations whose remaining path passes near the changed block. */
    public static void blockChanged(World world, int x, int y, int z) {
        Set<PathNavigation> set = NAVIGATING.get(world);
        if (set == null) {
            return;
        }
        for (PathNavigation nav : set.toArray(new PathNavigation[0])) {
            if (!nav.mob.isDead && nav.shouldRecomputePath(x, y, z)) {
                nav.recomputePath();
            }
        }
    }

    public void setRequiredPathLength(float length) {
        this.requiredPathLength = length;
        this.pathFinder.setMaxVisitedNodes(MathHelper.floor_float(getMaxPathLength() * 16.0F));
    }

    private float getMaxPathLength() {
        return Math.max((float) this.ai.followRange(), this.requiredPathLength);
    }

    public void resetMaxVisitedNodesMultiplier() {
        this.maxVisitedNodesMultiplier = 1.0F;
    }

    public void setMaxVisitedNodesMultiplier(float m) {
        this.maxVisitedNodesMultiplier = m;
    }

    public NodeEvaluator getNodeEvaluator() {
        return this.nodeEvaluator;
    }

    public void setSpeedModifier(double speedModifier) {
        this.speedModifier = speedModifier;
    }

    public void setCanOpenDoors(boolean canOpenDoors) {
        this.nodeEvaluator.canOpenDoors = canOpenDoors;
    }

    public void setCanFloat(boolean canFloat) {
        this.nodeEvaluator.canFloat = canFloat;
    }

    public boolean canFloat() {
        return this.nodeEvaluator.canFloat;
    }

    public void recomputePath() {
        if (this.level.getTotalWorldTime() - this.timeLastRecompute <= 20L || !canUpdatePath()) {
            this.hasDelayedRecomputation = true;
        } else if (this.targetPos != null) {
            this.path = null;
            this.path = createPath(this.targetPos.posX, this.targetPos.posY, this.targetPos.posZ, this.reachRange);
            this.timeLastRecompute = this.level.getTotalWorldTime();
            this.hasDelayedRecomputation = false;
        }
    }

    public Path createPath(int x, int y, int z, int reachRange) {
        return createPath(Collections.singleton(new ChunkCoordinates(x, y, z)), reachRange);
    }

    public final Path createPath(double x, double y, double z, int reachRange) {
        return createPath(
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z),
            reachRange);
    }

    /** To the cell the target is in. */
    public Path createPath(Entity target, int reachRange) {
        return createPath(
            Collections.singleton(
                new ChunkCoordinates(
                    MathHelper.floor_double(target.posX),
                    MathHelper.floor_double(target.posY),
                    MathHelper.floor_double(target.posZ))),
            reachRange);
    }

    /** To a cell, the path no longer than given. */
    public Path createPath(int x, int y, int z, int reachRange, float maxPathLength) {
        return createPath(Collections.singleton(new ChunkCoordinates(x, y, z)), reachRange, maxPathLength);
    }

    protected Path createPath(Set<ChunkCoordinates> targets, int reachRange) {
        return createPath(targets, reachRange, getMaxPathLength());
    }

    /** createPath(Set, reachRange): to the nearest it reaches of several cells (AcquirePoi.findPathToPois). */
    public Path createPathToAny(Set<ChunkCoordinates> targets, int reachRange) {
        return createPath(targets, reachRange);
    }

    protected Path createPath(Set<ChunkCoordinates> targets, int reachRange, float maxPathLength) {
        if (targets.isEmpty()) {
            return null;
        }
        if (this.mob.posY < Height.minY(this.mob.worldObj)) {
            return null;
        }
        if (!canUpdatePath()) {
            return null;
        }
        if (this.path != null && !this.path.isDone() && targets.contains(this.targetPos)) {
            return this.path;
        }
        Path found = this.pathFinder
            .findPath(this.ai.owner, targets, maxPathLength, reachRange, this.maxVisitedNodesMultiplier);
        if (found != null && found.getTarget() != null) {
            this.targetPos = found.getTarget();
            this.reachRange = reachRange;
            resetStuckTimeout();
        }
        return found;
    }

    public boolean moveTo(double x, double y, double z, double speedModifier) {
        return moveTo(createPath(x, y, z, 1), speedModifier);
    }

    public boolean moveTo(double x, double y, double z, int reachRange, double speedModifier) {
        return moveTo(createPath(x, y, z, reachRange), speedModifier);
    }

    public boolean moveTo(Entity target, double speedModifier) {
        return moveTo(target, 1, speedModifier);
    }

    public boolean moveTo(Entity target, int reachRange, double speedModifier) {
        Path newPath = createPath(target, reachRange);
        return newPath != null && moveTo(newPath, speedModifier);
    }

    public boolean moveTo(Path newPath, double speedModifier) {
        if (newPath == null) {
            this.path = null;
            return false;
        }
        if (!newPath.sameAs(this.path)) {
            this.path = newPath;
        }
        if (isDone()) {
            return false;
        }
        trimPath();
        if (this.path.getNodeCount() <= 0) {
            return false;
        }
        this.speedModifier = speedModifier;
        this.lastStuckCheck = this.tick;
        this.lastStuckCheckPos = getTempMobPos();
        return true;
    }

    public Path getPath() {
        return this.path;
    }

    /** getTargetPos: the cell of the last path found, or none. */
    public ChunkCoordinates getTargetPos() {
        return this.targetPos;
    }

    public void tick() {
        this.tick++;
        if (this.hasDelayedRecomputation) {
            recomputePath();
        }
        if (!isDone()) {
            if (canUpdatePath()) {
                followThePath();
            } else if (this.path != null && !this.path.isDone()) {
                Vec3 mobPos = getTempMobPos();
                Vec3 pos = this.path.getNextEntityPos(this.mob);
                if (mobPos.yCoord > pos.yCoord && !this.mob.onGround
                    && MathHelper.floor_double(mobPos.xCoord) == MathHelper.floor_double(pos.xCoord)
                    && MathHelper.floor_double(mobPos.zCoord) == MathHelper.floor_double(pos.zCoord)) {
                    this.path.advance();
                }
            }
            if (!isDone()) {
                Vec3 target = this.path.getNextEntityPos(this.mob);
                this.ai.moveControl
                    .setWantedPosition(target.xCoord, getGroundY(target), target.zCoord, this.speedModifier);
            }
        }
    }

    /** Over air the target's own height, else the top of what is under it. */
    protected double getGroundY(Vec3 target) {
        int x = MathHelper.floor_double(target.xCoord);
        int y = MathHelper.floor_double(target.yCoord);
        int z = MathHelper.floor_double(target.zCoord);
        return this.level.isAirBlock(x, y - 1, z) ? target.yCoord
            : WalkNodeEvaluator.getFloorLevel(this.level, x, y, z);
    }

    protected void followThePath() {
        Vec3 mobPos = getTempMobPos();
        this.maxDistanceToWaypoint = this.mob.width > 0.75F ? this.mob.width / 2.0F : 0.75F - this.mob.width / 2.0F;
        Node current = this.path.getNextNode();
        double xDistance = Math.abs(this.mob.posX - (current.x + 0.5D));
        double yDistance = Math.abs(this.mob.posY - current.y);
        double zDistance = Math.abs(this.mob.posZ - (current.z + 0.5D));
        boolean isCloseEnoughToCurrentNode = xDistance < this.maxDistanceToWaypoint
            && zDistance < this.maxDistanceToWaypoint
            && yDistance < getMaxVerticalDistanceToWaypoint();
        if (isCloseEnoughToCurrentNode || canCutCorner(current.type) && shouldTargetNextNodeInDirection(mobPos)) {
            this.path.advance();
        }
        doStuckDetection(mobPos);
    }

    private static Vec3 bottomCenter(Node n) {
        return Vec3.createVectorHelper(n.x + 0.5D, n.y, n.z + 0.5D);
    }

    private boolean shouldTargetNextNodeInDirection(Vec3 mobPosition) {
        if (this.path.getNextNodeIndex() + 1 >= this.path.getNodeCount()) {
            return false;
        }
        Vec3 currentNode = bottomCenter(this.path.getNextNode());
        if (!(mobPosition.squareDistanceTo(currentNode) < 4.0D)) {
            return false;
        }
        if (canMoveDirectly(mobPosition, this.path.getNextEntityPos(this.mob))) {
            return true;
        }
        Vec3 nextNode = bottomCenter(this.path.getNode(this.path.getNextNodeIndex() + 1));
        // 1.7.10's a.subtract(b) is b - a
        Vec3 mobToCurrent = mobPosition.subtract(currentNode);
        Vec3 mobToNext = mobPosition.subtract(nextNode);
        double mobToCurrentSqr = mobToCurrent.lengthVector() * mobToCurrent.lengthVector();
        double mobToNextSqr = mobToNext.lengthVector() * mobToNext.lengthVector();
        boolean closerToNextThanCurrent = mobToNextSqr < mobToCurrentSqr;
        boolean withinCurrentBlock = mobToCurrentSqr < 0.5D;
        if (!closerToNextThanCurrent && !withinCurrentBlock) {
            return false;
        }
        return mobToNext.normalize()
            .dotProduct(mobToCurrent.normalize()) < 0.0D;
    }

    protected void doStuckDetection(Vec3 mobPos) {
        float speed = this.ai.getSpeed();
        if (this.tick - this.lastStuckCheck > 100) {
            float effectiveSpeed = speed >= 1.0F ? speed : speed * speed;
            float thresholdDistance = effectiveSpeed * 100.0F * 0.25F;
            if (mobPos.squareDistanceTo(this.lastStuckCheckPos) < thresholdDistance * thresholdDistance) {
                this.isStuck = true;
                stop();
            } else {
                this.isStuck = false;
            }
            this.lastStuckCheck = this.tick;
            this.lastStuckCheckPos = mobPos;
        }
        if (this.path != null && !this.path.isDone()) {
            Node n = this.path.getNextNode();
            ChunkCoordinates pos = new ChunkCoordinates(n.x, n.y, n.z);
            long time = this.level.getTotalWorldTime();
            if (pos.equals(this.timeoutCachedNode)) {
                this.timeoutTimer = this.timeoutTimer + (time - this.lastTimeoutCheck);
            } else {
                this.timeoutCachedNode = pos;
                double distToNode = mobPos.distanceTo(bottomCenter(n));
                this.timeoutLimit = speed > 0.0F ? distToNode / speed * 20.0D : 0.0D;
            }
            if (this.timeoutLimit > 0.0D && this.timeoutTimer > this.timeoutLimit * 3.0D) {
                resetStuckTimeout();
                stop();
            }
            this.lastTimeoutCheck = time;
        }
    }

    private void resetStuckTimeout() {
        this.timeoutCachedNode = new ChunkCoordinates();
        this.timeoutTimer = 0L;
        this.timeoutLimit = 0.0D;
        this.isStuck = false;
    }

    public boolean isDone() {
        return this.path == null || this.path.isDone();
    }

    public boolean isInProgress() {
        return !isDone();
    }

    public boolean isStuck() {
        return this.isStuck;
    }

    public void stop() {
        this.path = null;
    }

    /** Where the mob counts as being (a swimmer's surface for a walker). */
    protected abstract Vec3 getTempMobPos();

    protected abstract boolean canUpdatePath();

    /** Over a cauldron, a path goes a block higher. */
    protected void trimPath() {
        if (this.path == null) {
            return;
        }
        for (int i = 0; i < this.path.getNodeCount(); i++) {
            Node node = this.path.getNode(i);
            Node next = i + 1 < this.path.getNodeCount() ? this.path.getNode(i + 1) : null;
            if (this.level.getBlock(node.x, node.y, node.z) instanceof BlockCauldron
                || "lava_cauldron".equals(com.futureold.block.ModBlocks.idAt(this.level, node.x, node.y, node.z))) {
                this.path.replaceNode(i, node.cloneAndMove(node.x, node.y + 1, node.z));
                if (next != null && node.y >= next.y) {
                    this.path.replaceNode(i + 1, node.cloneAndMove(next.x, node.y + 1, next.z));
                }
            }
        }
    }

    protected boolean canMoveDirectly(Vec3 start, Vec3 stop) {
        return false;
    }

    /** isClearForMovementBetween: nothing solid (nor, if asked, any liquid) between and half the mob's height there. */
    protected boolean isClearForMovementBetween(Vec3 start, Vec3 stop, boolean blockedByFluids) {
        Vec3 from = Vec3.createVectorHelper(start.xCoord, start.yCoord, start.zCoord);
        Vec3 to = Vec3.createVectorHelper(stop.xCoord, stop.yCoord + this.mob.height * 0.5D, stop.zCoord);
        return this.level.func_147447_a(from, to, blockedByFluids, true, false) == null;
    }

    public boolean canCutCorner(PathType type) {
        return type != PathType.FIRE_IN_NEIGHBOR && type != PathType.DAMAGING_IN_NEIGHBOR
            && type != PathType.WALKABLE_DOOR;
    }

    /** A place to stand: a full opaque block under it (BlockState.isSolidRender). */
    public boolean isStableDestination(int x, int y, int z) {
        return this.level.getBlock(x, y - 1, z)
            .isNormalCube();
    }

    public boolean shouldRecomputePath(int x, int y, int z) {
        if (this.hasDelayedRecomputation) {
            return false;
        }
        if (this.path != null && !this.path.isDone() && this.path.getNodeCount() != 0) {
            Node target = this.path.getEndNode();
            double mx = (target.x + this.mob.posX) / 2.0D;
            double my = (target.y + this.mob.posY) / 2.0D;
            double mz = (target.z + this.mob.posZ) / 2.0D;
            double dx = x + 0.5D - mx;
            double dy = y + 0.5D - my;
            double dz = z + 0.5D - mz;
            double r = this.path.getNodeCount() - this.path.getNextNodeIndex();
            return dx * dx + dy * dy + dz * dz < r * r;
        }
        return false;
    }

    public float getMaxVerticalDistanceToWaypoint() {
        return 1.0F;
    }
}
