package com.futureold.entity.ai;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/** Path cells for swimming: six sides and the diagonals between them, water if the whole box is. */
public class SwimNodeEvaluator extends NodeEvaluator {

    /** Direction.values(): down, up, north, south, west, east. */
    private static final int[][] DIRECTIONS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    /** Plane.HORIZONTAL (north, east, south, west) as indices of DIRECTIONS, each one's clockwise the next. */
    private static final int[] HORIZONTAL = { 2, 5, 3, 4 };

    private final boolean allowBreaching;
    private final Map<Long, PathType> pathTypesByPosCache = new HashMap<>();

    public SwimNodeEvaluator(boolean allowBreaching) {
        this.allowBreaching = allowBreaching;
    }

    @Override
    public void prepare(AiMob owner) {
        super.prepare(owner);
        this.pathTypesByPosCache.clear();
    }

    @Override
    public void done() {
        super.done();
        this.pathTypesByPosCache.clear();
    }

    @Override
    public Node getStart() {
        return getNode(
            MathHelper.floor_double(this.mob.boundingBox.minX),
            MathHelper.floor_double(this.mob.boundingBox.minY + 0.5D),
            MathHelper.floor_double(this.mob.boundingBox.minZ));
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int count = 0;
        Node[] nodes = new Node[6];
        for (int i = 0; i < 6; i++) {
            int[] d = DIRECTIONS[i];
            Node node = findAcceptedNode(pos.x + d[0], pos.y + d[1], pos.z + d[2]);
            nodes[i] = node;
            if (node != null && !node.closed) {
                neighbors[count++] = node;
            }
        }
        for (int h = 0; h < 4; h++) {
            int a = HORIZONTAL[h];
            int b = HORIZONTAL[(h + 1) % 4];
            if (hasMalus(nodes[a]) && hasMalus(nodes[b])) {
                Node diagonal = findAcceptedNode(
                    pos.x + DIRECTIONS[a][0] + DIRECTIONS[b][0],
                    pos.y,
                    pos.z + DIRECTIONS[a][2] + DIRECTIONS[b][2]);
                if (diagonal != null && !diagonal.closed) {
                    neighbors[count++] = diagonal;
                }
            }
        }
        return count;
    }

    private static boolean hasMalus(Node node) {
        return node != null && node.costMalus >= 0.0F;
    }

    protected Node findAcceptedNode(int x, int y, int z) {
        Node best = null;
        PathType pathType = getCachedBlockType(x, y, z);
        if (this.allowBreaching && pathType == PathType.BREACH || pathType == PathType.WATER) {
            float pathCost = malus(pathType);
            if (pathCost >= 0.0F) {
                best = getNode(x, y, z);
                best.type = pathType;
                best.costMalus = Math.max(best.costMalus, pathCost);
                if (!RandomPos.isWater(this.world, x, y, z)) {
                    best.costMalus += 8.0F;
                }
            }
        }
        return best;
    }

    private PathType getCachedBlockType(int x, int y, int z) {
        long key = (long) x & 0x3FFFFFFL | ((long) z & 0x3FFFFFFL) << 26 | ((long) y & 0xFFFL) << 52;
        return this.pathTypesByPosCache.computeIfAbsent(key, k -> getPathType(this.world, x, y, z));
    }

    @Override
    public PathType getPathType(World world, int x, int y, int z) {
        int lx = x;
        int ly = y;
        int lz = z;
        int width = this.mob != null ? this.entityWidth : 1;
        int height = this.mob != null ? this.entityHeight : 1;
        int depth = this.mob != null ? this.entityDepth : 1;
        for (int xx = x; xx < x + width; xx++) {
            for (int yy = y; yy < y + height; yy++) {
                for (int zz = z; zz < z + depth; zz++) {
                    boolean water = RandomPos.isWater(world, xx, yy, zz);
                    // BlockState.isPathfindable(WATER) of the one below: water there
                    if (!water && world.getBlock(xx, yy, zz)
                        .getMaterial() == net.minecraft.block.material.Material.air
                        && RandomPos.isWater(world, xx, yy - 1, zz)) {
                        return PathType.BREACH;
                    }
                    if (!water) {
                        return PathType.BLOCKED;
                    }
                    lx = xx;
                    ly = yy;
                    lz = zz;
                }
            }
        }
        return RandomPos.isWater(world, lx, ly, lz) ? PathType.WATER : PathType.BLOCKED;
    }
}
