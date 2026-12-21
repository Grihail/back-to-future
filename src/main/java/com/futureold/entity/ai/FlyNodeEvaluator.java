package com.futureold.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/** Pathfinding through the air: 26 neighbors, diagonals only through open sides. */
public class FlyNodeEvaluator extends WalkNodeEvaluator {

    private int mobX;
    private int mobY;
    private int mobZ;

    @Override
    public void prepare(AiMob owner) {
        super.prepare(owner);
        this.mobX = MathHelper.floor_double(this.mob.posX);
        this.mobY = MathHelper.floor_double(this.mob.posY);
        this.mobZ = MathHelper.floor_double(this.mob.posZ);
    }

    @Override
    public Node getStart() {
        int sx = MathHelper.floor_double(this.mob.posX);
        int sz = MathHelper.floor_double(this.mob.posZ);
        int startY;
        if (this.canFloat && this.mob.isInWater()) {
            startY = MathHelper.floor_double(this.mob.posY);
            while (this.world.getBlock(sx, startY, sz)
                .getMaterial() == Material.water) {
                startY++;
            }
        } else {
            startY = MathHelper.floor_double(this.mob.posY + 0.5D);
        }
        if (!canStartAt(sx, startY, sz)) {
            for (int[] p : startCandidates()) {
                if (canStartAt(p[0], p[1], p[2])) {
                    return getStartNode(p[0], p[1], p[2]);
                }
            }
        }
        return getStartNode(sx, startY, sz);
    }

    @Override
    protected boolean canStartAt(int x, int y, int z) {
        return malus(getCachedPathType(x, y, z)) >= 0.0F;
    }

    /** iteratePathfindingStartNodeCandidatePositions: the box's corners, or 10 cells of it grown to 1.1 if small. */
    private List<int[]> startCandidates() {
        AxisAlignedBB bb = this.mob.boundingBox;
        List<int[]> out = new ArrayList<>();
        double sx = bb.maxX - bb.minX;
        double sy = bb.maxY - bb.minY;
        double sz = bb.maxZ - bb.minZ;
        if ((sx + sy + sz) / 3.0D >= 1.0D) {
            out.add(new int[] { MathHelper.floor_double(bb.minX), this.mobY, MathHelper.floor_double(bb.minZ) });
            out.add(new int[] { MathHelper.floor_double(bb.minX), this.mobY, MathHelper.floor_double(bb.maxZ) });
            out.add(new int[] { MathHelper.floor_double(bb.maxX), this.mobY, MathHelper.floor_double(bb.minZ) });
            out.add(new int[] { MathHelper.floor_double(bb.maxX), this.mobY, MathHelper.floor_double(bb.maxZ) });
            return out;
        }
        double px = Math.max(0.0D, 1.1F - sx);
        double py = Math.max(0.0D, 1.1F - sy);
        double pz = Math.max(0.0D, 1.1F - sz);
        int x0 = MathHelper.floor_double(bb.minX - px);
        int y0 = MathHelper.floor_double(bb.minY - py);
        int z0 = MathHelper.floor_double(bb.minZ - pz);
        int x1 = MathHelper.floor_double(bb.maxX + px);
        int y1 = MathHelper.floor_double(bb.maxY + py);
        int z1 = MathHelper.floor_double(bb.maxZ + pz);
        java.util.Random r = this.mob.getRNG();
        for (int i = 0; i < 10; i++) {
            out.add(
                new int[] { x0 + r.nextInt(x1 - x0 + 1), y0 + r.nextInt(y1 - y0 + 1), z0 + r.nextInt(z1 - z0 + 1) });
        }
        return out;
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int count = 0;
        Node south = findAcceptedNode(pos.x, pos.y, pos.z + 1);
        if (isOpen(south)) {
            neighbors[count++] = south;
        }
        Node west = findAcceptedNode(pos.x - 1, pos.y, pos.z);
        if (isOpen(west)) {
            neighbors[count++] = west;
        }
        Node east = findAcceptedNode(pos.x + 1, pos.y, pos.z);
        if (isOpen(east)) {
            neighbors[count++] = east;
        }
        Node north = findAcceptedNode(pos.x, pos.y, pos.z - 1);
        if (isOpen(north)) {
            neighbors[count++] = north;
        }
        Node up = findAcceptedNode(pos.x, pos.y + 1, pos.z);
        if (isOpen(up)) {
            neighbors[count++] = up;
        }
        Node down = findAcceptedNode(pos.x, pos.y - 1, pos.z);
        if (isOpen(down)) {
            neighbors[count++] = down;
        }
        Node southUp = findAcceptedNode(pos.x, pos.y + 1, pos.z + 1);
        if (isOpen(southUp) && hasMalus(south) && hasMalus(up)) {
            neighbors[count++] = southUp;
        }
        Node westUp = findAcceptedNode(pos.x - 1, pos.y + 1, pos.z);
        if (isOpen(westUp) && hasMalus(west) && hasMalus(up)) {
            neighbors[count++] = westUp;
        }
        Node eastUp = findAcceptedNode(pos.x + 1, pos.y + 1, pos.z);
        if (isOpen(eastUp) && hasMalus(east) && hasMalus(up)) {
            neighbors[count++] = eastUp;
        }
        Node northUp = findAcceptedNode(pos.x, pos.y + 1, pos.z - 1);
        if (isOpen(northUp) && hasMalus(north) && hasMalus(up)) {
            neighbors[count++] = northUp;
        }
        Node southDown = findAcceptedNode(pos.x, pos.y - 1, pos.z + 1);
        if (isOpen(southDown) && hasMalus(south) && hasMalus(down)) {
            neighbors[count++] = southDown;
        }
        Node westDown = findAcceptedNode(pos.x - 1, pos.y - 1, pos.z);
        if (isOpen(westDown) && hasMalus(west) && hasMalus(down)) {
            neighbors[count++] = westDown;
        }
        Node eastDown = findAcceptedNode(pos.x + 1, pos.y - 1, pos.z);
        if (isOpen(eastDown) && hasMalus(east) && hasMalus(down)) {
            neighbors[count++] = eastDown;
        }
        Node northDown = findAcceptedNode(pos.x, pos.y - 1, pos.z - 1);
        if (isOpen(northDown) && hasMalus(north) && hasMalus(down)) {
            neighbors[count++] = northDown;
        }
        Node northEast = findAcceptedNode(pos.x + 1, pos.y, pos.z - 1);
        if (isOpen(northEast) && hasMalus(north) && hasMalus(east)) {
            neighbors[count++] = northEast;
        }
        Node southEast = findAcceptedNode(pos.x + 1, pos.y, pos.z + 1);
        if (isOpen(southEast) && hasMalus(south) && hasMalus(east)) {
            neighbors[count++] = southEast;
        }
        Node northWest = findAcceptedNode(pos.x - 1, pos.y, pos.z - 1);
        if (isOpen(northWest) && hasMalus(north) && hasMalus(west)) {
            neighbors[count++] = northWest;
        }
        Node southWest = findAcceptedNode(pos.x - 1, pos.y, pos.z + 1);
        if (isOpen(southWest) && hasMalus(south) && hasMalus(west)) {
            neighbors[count++] = southWest;
        }
        Node northEastUp = findAcceptedNode(pos.x + 1, pos.y + 1, pos.z - 1);
        if (isOpen(northEastUp) && hasMalus(
            northEast) && hasMalus(north) && hasMalus(east) && hasMalus(up) && hasMalus(northUp) && hasMalus(eastUp)) {
            neighbors[count++] = northEastUp;
        }
        Node southEastUp = findAcceptedNode(pos.x + 1, pos.y + 1, pos.z + 1);
        if (isOpen(southEastUp) && hasMalus(
            southEast) && hasMalus(south) && hasMalus(east) && hasMalus(up) && hasMalus(southUp) && hasMalus(eastUp)) {
            neighbors[count++] = southEastUp;
        }
        Node northWestUp = findAcceptedNode(pos.x - 1, pos.y + 1, pos.z - 1);
        if (isOpen(northWestUp) && hasMalus(
            northWest) && hasMalus(north) && hasMalus(west) && hasMalus(up) && hasMalus(northUp) && hasMalus(westUp)) {
            neighbors[count++] = northWestUp;
        }
        Node southWestUp = findAcceptedNode(pos.x - 1, pos.y + 1, pos.z + 1);
        if (isOpen(southWestUp) && hasMalus(
            southWest) && hasMalus(south) && hasMalus(west) && hasMalus(up) && hasMalus(southUp) && hasMalus(westUp)) {
            neighbors[count++] = southWestUp;
        }
        Node northEastDown = findAcceptedNode(pos.x + 1, pos.y - 1, pos.z - 1);
        if (isOpen(northEastDown) && hasMalus(northEast)
            && hasMalus(north)
            && hasMalus(east)
            && hasMalus(down)
            && hasMalus(northDown)
            && hasMalus(eastDown)) {
            neighbors[count++] = northEastDown;
        }
        Node southEastDown = findAcceptedNode(pos.x + 1, pos.y - 1, pos.z + 1);
        if (isOpen(southEastDown) && hasMalus(southEast)
            && hasMalus(south)
            && hasMalus(east)
            && hasMalus(down)
            && hasMalus(southDown)
            && hasMalus(eastDown)) {
            neighbors[count++] = southEastDown;
        }
        Node northWestDown = findAcceptedNode(pos.x - 1, pos.y - 1, pos.z - 1);
        if (isOpen(northWestDown) && hasMalus(northWest)
            && hasMalus(north)
            && hasMalus(west)
            && hasMalus(down)
            && hasMalus(northDown)
            && hasMalus(westDown)) {
            neighbors[count++] = northWestDown;
        }
        Node southWestDown = findAcceptedNode(pos.x - 1, pos.y - 1, pos.z + 1);
        if (isOpen(southWestDown) && hasMalus(southWest)
            && hasMalus(south)
            && hasMalus(west)
            && hasMalus(down)
            && hasMalus(southDown)
            && hasMalus(westDown)) {
            neighbors[count++] = southWestDown;
        }
        return count;
    }

    private static boolean hasMalus(Node node) {
        return node != null && node.costMalus >= 0.0F;
    }

    private static boolean isOpen(Node node) {
        return node != null && !node.closed;
    }

    private Node findAcceptedNode(int x, int y, int z) {
        Node best = null;
        PathType pathType = getCachedPathType(x, y, z);
        float pathCost = malus(pathType);
        if (pathCost >= 0.0F) {
            best = getNode(x, y, z);
            best.type = pathType;
            best.costMalus = Math.max(best.costMalus, pathCost);
            if (pathType == PathType.WALKABLE) {
                best.costMalus++;
            }
        }
        return best;
    }

    /** The flying getPathType: open air takes the kind of what is under it, and of what is about it. */
    @Override
    public PathType getPathType(World world, int x, int y, int z) {
        PathType blockPathType = PathTypes.of(world, x, y, z);
        if (blockPathType == PathType.OPEN && y >= Height.minY(world) + 1) {
            PathType below = PathTypes.of(world, x, y - 1, z);
            if (below == PathType.FIRE || below == PathType.LAVA) {
                blockPathType = PathType.FIRE;
            } else if (below == PathType.DAMAGING) {
                blockPathType = PathType.DAMAGING;
            } else if (below == PathType.COCOA) {
                blockPathType = PathType.COCOA;
            } else if (below == PathType.FENCE) {
                if (x != this.mobX || y - 1 != this.mobY || z != this.mobZ) {
                    blockPathType = PathType.FENCE;
                }
            } else {
                blockPathType = below != PathType.WALKABLE && below != PathType.OPEN && below != PathType.WATER
                    ? PathType.WALKABLE
                    : PathType.OPEN;
            }
        }
        if (blockPathType == PathType.WALKABLE || blockPathType == PathType.OPEN) {
            blockPathType = checkNeighbourBlocks(world, x, y, z, blockPathType);
        }
        return blockPathType;
    }
}
