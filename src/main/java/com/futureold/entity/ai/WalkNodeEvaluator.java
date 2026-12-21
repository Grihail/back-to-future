package com.futureold.entity.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/** Path cells for walking: four sides and open diagonals, stepping up and dropping within the allowed fall. */
public class WalkNodeEvaluator extends NodeEvaluator {

    /** Plane.HORIZONTAL: north, east, south, west (each one's clockwise is the next). */
    private static final int[][] HORIZONTAL = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };

    private final Map<Long, PathType> pathTypesByPosCacheByMob = new HashMap<>();
    private final Map<List<Double>, Boolean> collisionCache = new HashMap<>();
    private final Node[] reusableNeighbors = new Node[4];

    @Override
    public void prepare(AiMob owner) {
        super.prepare(owner);
        owner.onPathfindingStart();
    }

    @Override
    public void done() {
        if (this.owner != null) {
            this.owner.onPathfindingDone();
        }
        this.pathTypesByPosCacheByMob.clear();
        this.collisionCache.clear();
        super.done();
    }

    @Override
    public Node getStart() {
        int x = MathHelper.floor_double(this.mob.posX);
        int z = MathHelper.floor_double(this.mob.posZ);
        int startY = MathHelper.floor_double(this.mob.posY);
        if (this.owner.standsOnLava() && isLava(this.world, x, startY, z)) {
            // canStandOnFluid: up through the lava, from its top
            while (isLava(this.world, x, startY, z)) {
                startY++;
            }
            startY--;
        } else if (this.canFloat && this.mob.isInWater()) {
            while (RandomPos.isWater(this.world, x, startY, z)) {
                startY++;
            }
            startY--;
        } else if (this.mob.onGround) {
            startY = MathHelper.floor_double(this.mob.posY + 0.5D);
        } else {
            int y = MathHelper.floor_double(this.mob.posY + 1.0D);
            int floor = Height.scanFloor(this.world, y);
            while (y > floor) {
                startY = y;
                y--;
                if (!this.world.isAirBlock(x, y, z) && !PathTypes.pathfindableOnLand(this.world, x, y, z)) {
                    break;
                }
            }
        }
        if (!canStartAt(x, startY, z)) {
            AxisAlignedBB bb = this.mob.boundingBox;
            int x0 = MathHelper.floor_double(bb.minX);
            int x1 = MathHelper.floor_double(bb.maxX);
            int z0 = MathHelper.floor_double(bb.minZ);
            int z1 = MathHelper.floor_double(bb.maxZ);
            if (canStartAt(x0, startY, z0)) {
                return getStartNode(x0, startY, z0);
            }
            if (canStartAt(x0, startY, z1)) {
                return getStartNode(x0, startY, z1);
            }
            if (canStartAt(x1, startY, z0)) {
                return getStartNode(x1, startY, z0);
            }
            if (canStartAt(x1, startY, z1)) {
                return getStartNode(x1, startY, z1);
            }
        }
        return getStartNode(x, startY, z);
    }

    /** Lava there (FluidTags.LAVA: still or flowing). */
    public static boolean isLava(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial() == net.minecraft.block.material.Material.lava;
    }

    protected Node getStartNode(int x, int y, int z) {
        Node node = getNode(x, y, z);
        node.type = getCachedPathType(x, y, z);
        node.costMalus = malus(node.type);
        return node;
    }

    protected boolean canStartAt(int x, int y, int z) {
        PathType type = getCachedPathType(x, y, z);
        return type != PathType.OPEN && malus(type) >= 0.0F;
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int p = 0;
        int jumpSize = 0;
        PathType above = getCachedPathType(pos.x, pos.y + 1, pos.z);
        PathType current = getCachedPathType(pos.x, pos.y, pos.z);
        if (malus(above) >= 0.0F && current != PathType.STICKY_HONEY) {
            jumpSize = MathHelper.floor_float(Math.max(1.0F, this.mob.stepHeight));
        }
        double posHeight = getFloorLevel(pos.x, pos.y, pos.z);
        for (int d = 0; d < 4; d++) {
            int[] dir = HORIZONTAL[d];
            Node node = findAcceptedNode(pos.x + dir[0], pos.y, pos.z + dir[1], jumpSize, posHeight, dir, current);
            this.reusableNeighbors[d] = node;
            if (isNeighborValid(node, pos)) {
                neighbors[p++] = node;
            }
        }
        for (int d = 0; d < 4; d++) {
            int[] dir = HORIZONTAL[d];
            int[] second = HORIZONTAL[(d + 1) % 4];
            if (isDiagonalValid(pos, this.reusableNeighbors[d], this.reusableNeighbors[(d + 1) % 4])) {
                Node diagonal = findAcceptedNode(
                    pos.x + dir[0] + second[0],
                    pos.y,
                    pos.z + dir[1] + second[1],
                    jumpSize,
                    posHeight,
                    dir,
                    current);
                if (isDiagonalValid(diagonal)) {
                    neighbors[p++] = diagonal;
                }
            }
        }
        return p;
    }

    protected boolean isNeighborValid(Node neighbor, Node current) {
        return neighbor != null && !neighbor.closed && (neighbor.costMalus >= 0.0F || current.costMalus < 0.0F);
    }

    protected boolean isDiagonalValid(Node pos, Node ew, Node ns) {
        if (ns == null || ew == null || ns.y > pos.y || ew.y > pos.y) {
            return false;
        }
        if (ew.type == PathType.WALKABLE_DOOR || ns.type == PathType.WALKABLE_DOOR) {
            return false;
        }
        if (this.mob.width > 1.0F && (ew.costMalus > 0.0F || ns.costMalus > 0.0F)) {
            return false;
        }
        boolean canPassBetweenPosts = ns.type == PathType.FENCE && ew.type == PathType.FENCE && this.mob.width < 0.5D;
        return (ns.y < pos.y || ns.costMalus >= 0.0F || canPassBetweenPosts)
            && (ew.y < pos.y || ew.costMalus >= 0.0F || canPassBetweenPosts);
    }

    protected boolean isDiagonalValid(Node diagonal) {
        if (diagonal == null || diagonal.closed) {
            return false;
        }
        return diagonal.type != PathType.WALKABLE_DOOR && diagonal.costMalus >= 0.0F;
    }

    private static boolean doesBlockHavePartialCollision(PathType type) {
        return type == PathType.FENCE || type == PathType.DOOR_WOOD_CLOSED || type == PathType.DOOR_IRON_CLOSED;
    }

    private boolean canReachWithoutCollision(Node posTo) {
        AxisAlignedBB bb = this.mob.boundingBox.copy();
        double xs = bb.maxX - bb.minX;
        double ys = bb.maxY - bb.minY;
        double zs = bb.maxZ - bb.minZ;
        double dx = posTo.x - this.mob.posX + xs / 2.0D;
        double dy = posTo.y - this.mob.posY + ys / 2.0D;
        double dz = posTo.z - this.mob.posZ + zs / 2.0D;
        int steps = MathHelper.ceiling_double_int(Math.sqrt(dx * dx + dy * dy + dz * dz) / ((xs + ys + zs) / 3.0D));
        float scale = 1.0F / steps;
        dx *= scale;
        dy *= scale;
        dz *= scale;
        for (int i = 1; i <= steps; i++) {
            bb = bb.getOffsetBoundingBox(dx, dy, dz);
            if (hasCollisions(bb)) {
                return false;
            }
        }
        return true;
    }

    /** An amphibious mob's paths go through water as over land. */
    protected boolean isAmphibious() {
        return false;
    }

    protected double getFloorLevel(int x, int y, int z) {
        return (this.canFloat || isAmphibious()) && RandomPos.isWater(this.world, x, y, z) ? y + 0.5D
            : getFloorLevel(this.world, x, y, z);
    }

    /** The top of what is under a cell (the cell's bottom if nothing is). */
    public static double getFloorLevel(World world, int x, int y, int z) {
        double top = collisionTop(world, x, y - 1, z);
        return Double.isNaN(top) ? y - 1 : top;
    }

    /** The highest point of a block's collision (its boxes), NaN if it has none. */
    public static double collisionTop(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        List<AxisAlignedBB> boxes = new ArrayList<>();
        b.addCollisionBoxesToList(
            world,
            x,
            y,
            z,
            AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2, z + 1),
            boxes,
            null);
        double top = Double.NaN;
        for (AxisAlignedBB box : boxes) {
            if (Double.isNaN(top) || box.maxY > top) {
                top = box.maxY;
            }
        }
        return top;
    }

    protected Node findAcceptedNode(int x, int y, int z, int jumpSize, double nodeHeight, int[] travelDirection,
        PathType blockPathTypeCurrent) {
        Node best = null;
        double maxYTarget = getFloorLevel(x, y, z);
        if (maxYTarget - nodeHeight > getMobJumpHeight()) {
            return null;
        }
        PathType pathType = getCachedPathType(x, y, z);
        float pathCost = malus(pathType);
        if (pathCost >= 0.0F) {
            best = getNodeAndUpdateCostToMax(x, y, z, pathType, pathCost);
        }
        if (doesBlockHavePartialCollision(blockPathTypeCurrent) && best != null
            && best.costMalus >= 0.0F
            && !canReachWithoutCollision(best)) {
            best = null;
        }
        if (pathType == PathType.WALKABLE || isAmphibious() && pathType == PathType.WATER) {
            return best;
        }
        if ((best == null || best.costMalus < 0.0F) && jumpSize > 0
            && (pathType != PathType.FENCE || this.canWalkOverFences)
            && pathType != PathType.UNPASSABLE_RAIL
            && pathType != PathType.TRAPDOOR
            && pathType != PathType.POWDER_SNOW) {
            best = tryJumpOn(x, y, z, jumpSize, nodeHeight, travelDirection, blockPathTypeCurrent);
        } else if (!isAmphibious() && pathType == PathType.WATER && !this.canFloat) {
            best = tryFindFirstNonWaterBelow(x, y, z, best);
        } else if (pathType == PathType.OPEN) {
            best = tryFindFirstGroundNodeBelow(x, y, z);
        } else if (doesBlockHavePartialCollision(pathType) && best == null) {
            best = getClosedNode(x, y, z, pathType);
        }
        return best;
    }

    private double getMobJumpHeight() {
        return Math.max(1.125D, this.mob.stepHeight);
    }

    private Node getNodeAndUpdateCostToMax(int x, int y, int z, PathType pathType, float cost) {
        Node node = getNode(x, y, z);
        node.type = pathType;
        node.costMalus = Math.max(node.costMalus, cost);
        return node;
    }

    private Node getBlockedNode(int x, int y, int z) {
        Node node = getNode(x, y, z);
        node.type = PathType.BLOCKED;
        node.costMalus = -1.0F;
        return node;
    }

    private Node getClosedNode(int x, int y, int z, PathType pathType) {
        Node node = getNode(x, y, z);
        node.closed = true;
        node.type = pathType;
        node.costMalus = pathType.malus;
        return node;
    }

    private Node tryJumpOn(int x, int y, int z, int jumpSize, double nodeHeight, int[] travelDirection,
        PathType blockPathTypeCurrent) {
        Node nodeAbove = findAcceptedNode(x, y + 1, z, jumpSize - 1, nodeHeight, travelDirection, blockPathTypeCurrent);
        if (nodeAbove == null) {
            return null;
        }
        if (this.mob.width >= 1.0F) {
            return nodeAbove;
        }
        if (nodeAbove.type != PathType.OPEN && nodeAbove.type != PathType.WALKABLE) {
            return nodeAbove;
        }
        double centerX = x - travelDirection[0] + 0.5D;
        double centerZ = z - travelDirection[1] + 0.5D;
        double halfWidth = this.mob.width / 2.0D;
        AxisAlignedBB grow = AxisAlignedBB.getBoundingBox(
            centerX - halfWidth,
            getFloorLevel(MathHelper.floor_double(centerX), y + 1, MathHelper.floor_double(centerZ)) + 0.001D,
            centerZ - halfWidth,
            centerX + halfWidth,
            this.mob.height + getFloorLevel(nodeAbove.x, nodeAbove.y, nodeAbove.z) - 0.002D,
            centerZ + halfWidth);
        return hasCollisions(grow) ? null : nodeAbove;
    }

    private Node tryFindFirstNonWaterBelow(int x, int y, int z, Node best) {
        y--;
        int floor = Height.scanFloor(this.world, y);
        while (y > floor) {
            PathType pathTypeLocal = getCachedPathType(x, y, z);
            if (pathTypeLocal != PathType.WATER) {
                return best;
            }
            best = getNodeAndUpdateCostToMax(x, y, z, pathTypeLocal, malus(pathTypeLocal));
            y--;
        }
        return best;
    }

    private Node tryFindFirstGroundNodeBelow(int x, int y, int z) {
        int maxFall = this.owner.ai()
            .getMaxFallDistance();
        for (int currentY = y - 1, floor = Height.scanFloor(this.world, y); currentY >= floor; currentY--) {
            if (y - currentY > maxFall) {
                return getBlockedNode(x, currentY, z);
            }
            PathType pathType = getCachedPathType(x, currentY, z);
            float pathCost = malus(pathType);
            if (pathType != PathType.OPEN) {
                if (pathCost >= 0.0F) {
                    return getNodeAndUpdateCostToMax(x, currentY, z, pathType, pathCost);
                }
                return getBlockedNode(x, currentY, z);
            }
        }
        return getBlockedNode(x, y, z);
    }

    /** Level.noCollision for the mob (blocks, and entities one collides with), the same box asked once. */
    private boolean hasCollisions(AxisAlignedBB bb) {
        List<Double> key = Arrays.asList(bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ);
        Boolean c = this.collisionCache.get(key);
        if (c == null) {
            c = !this.world.getCollidingBoundingBoxes(this.mob, bb)
                .isEmpty();
            this.collisionCache.put(key, c);
        }
        return c;
    }

    protected PathType getCachedPathType(int x, int y, int z) {
        long key = (long) x & 0x3FFFFFFL | ((long) z & 0x3FFFFFFL) << 26 | ((long) y & 0xFFFL) << 52;
        PathType t = this.pathTypesByPosCacheByMob.get(key);
        if (t == null) {
            t = getPathTypeOfMob(x, y, z);
            this.pathTypesByPosCacheByMob.put(key, t);
        }
        return t;
    }

    /** The cells the mob's box takes from here, the worst of them. */
    protected PathType getPathTypeOfMob(int x, int y, int z) {
        Set<PathType> blockTypes = getPathTypeWithinMobBB(x, y, z);
        if (blockTypes.size() == 1) {
            return blockTypes.iterator()
                .next();
        }
        if (blockTypes.contains(PathType.FENCE)) {
            return PathType.FENCE;
        }
        if (blockTypes.contains(PathType.UNPASSABLE_RAIL)) {
            return PathType.UNPASSABLE_RAIL;
        }
        PathType highest = PathType.BLOCKED;
        float highestMalus = malus(highest);
        for (PathType pathType : blockTypes) {
            float m = malus(pathType);
            if (m < 0.0F) {
                return pathType;
            }
            if (m >= highestMalus) {
                highestMalus = m;
                highest = pathType;
            }
        }
        PathType current = getPathType(this.world, x, y, z);
        if (this.entityWidth > 1) {
            boolean cheaper = malus(current) < highestMalus;
            return cheaper && malus(PathType.BIG_MOBS_CLOSE_TO_DANGER) < highestMalus
                ? PathType.BIG_MOBS_CLOSE_TO_DANGER
                : highest;
        }
        return current == PathType.OPEN && highest != PathType.OPEN && highestMalus == 0.0F ? PathType.OPEN : highest;
    }

    private Set<PathType> getPathTypeWithinMobBB(int x, int y, int z) {
        EnumSet<PathType> blockTypes = EnumSet.noneOf(PathType.class);
        int mobX = MathHelper.floor_double(this.mob.posX);
        int mobY = MathHelper.floor_double(this.mob.posY);
        int mobZ = MathHelper.floor_double(this.mob.posZ);
        for (int dx = 0; dx < this.entityWidth; dx++) {
            for (int dy = 0; dy < this.entityHeight; dy++) {
                for (int dz = 0; dz < this.entityDepth; dz++) {
                    PathType blockType = getPathType(this.world, dx + x, dy + y, dz + z);
                    if (blockType == PathType.DOOR_WOOD_CLOSED && this.canOpenDoors && this.canPassDoors) {
                        blockType = PathType.WALKABLE_DOOR;
                    }
                    if (blockType == PathType.DOOR_OPEN && !this.canPassDoors) {
                        blockType = PathType.BLOCKED;
                    }
                    if (blockType == PathType.RAIL && getPathType(this.world, mobX, mobY, mobZ) != PathType.RAIL
                        && getPathType(this.world, mobX, mobY - 1, mobZ) != PathType.RAIL) {
                        blockType = PathType.UNPASSABLE_RAIL;
                    }
                    blockTypes.add(blockType);
                }
            }
        }
        return blockTypes;
    }

    @Override
    public PathType getPathType(World world, int x, int y, int z) {
        return getPathTypeStatic(world, x, y, z);
    }

    /** A walker's view of a cell: open air takes the kind of what is under it, and of what is about it. */
    public static PathType getPathTypeStatic(World world, int x, int y, int z) {
        PathType blockPathType = PathTypes.of(world, x, y, z);
        if (blockPathType == PathType.OPEN && y >= Height.minY(world) + 1) {
            switch (PathTypes.of(world, x, y - 1, z)) {
                case OPEN:
                case WATER:
                case LAVA:
                case WALKABLE:
                    return PathType.OPEN;
                case FIRE:
                    return PathType.FIRE;
                case DAMAGING:
                    return PathType.DAMAGING;
                case STICKY_HONEY:
                    return PathType.STICKY_HONEY;
                case POWDER_SNOW:
                    return PathType.ON_TOP_OF_POWDER_SNOW;
                case DAMAGE_CAUTIOUS:
                    return PathType.DAMAGE_CAUTIOUS;
                case TRAPDOOR:
                    return PathType.ON_TOP_OF_TRAPDOOR;
                default:
                    return checkNeighbourBlocks(world, x, y, z, PathType.WALKABLE);
            }
        }
        return blockPathType;
    }

    /** Danger or water about a cell (not above or below it). */
    public static PathType checkNeighbourBlocks(World world, int x, int y, int z, PathType blockPathType) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        PathType pathType = PathTypes.of(world, x + dx, y + dy, z + dz);
                        if (pathType == PathType.DAMAGING) {
                            return PathType.DAMAGING_IN_NEIGHBOR;
                        }
                        if (pathType == PathType.FIRE || pathType == PathType.LAVA) {
                            return PathType.FIRE_IN_NEIGHBOR;
                        }
                        if (pathType == PathType.WATER) {
                            return PathType.WATER_BORDER;
                        }
                        if (pathType == PathType.DAMAGE_CAUTIOUS) {
                            return PathType.DAMAGE_CAUTIOUS;
                        }
                    }
                }
            }
        }
        return blockPathType;
    }
}
