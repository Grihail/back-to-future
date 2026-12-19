package com.futureold.entity.ai;

import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 26.3's AmphibiousNodeEvaluator: a walker's cells and water too, up and down through it; while it searches, walking
 * costs the mob 6 and the water's edge 4 (water nothing, which stays). Water by something solid is the water's edge; a
 * mob that prefers shallow water pays 1 more for water 10 under the sea's level.
 */
public class AmphibiousNodeEvaluator extends WalkNodeEvaluator {

    /** Level.getSeaLevel of 1.7.10's surface (26.3's y: compat/Height.shift). */
    private static final int SEA_LEVEL = 63;
    private final boolean prefersShallowSwimming;
    private float oldWalkableCost;
    private float oldWaterBorderCost;

    public AmphibiousNodeEvaluator(boolean prefersShallowSwimming) {
        this.prefersShallowSwimming = prefersShallowSwimming;
    }

    @Override
    public void prepare(AiMob owner) {
        super.prepare(owner);
        MobAi ai = owner.ai();
        ai.setPathfindingMalus(PathType.WATER, 0.0F);
        this.oldWalkableCost = ai.getPathfindingMalus(PathType.WALKABLE);
        ai.setPathfindingMalus(PathType.WALKABLE, 6.0F);
        this.oldWaterBorderCost = ai.getPathfindingMalus(PathType.WATER_BORDER);
        ai.setPathfindingMalus(PathType.WATER_BORDER, 4.0F);
    }

    @Override
    public void done() {
        MobAi ai = this.owner.ai();
        ai.setPathfindingMalus(PathType.WALKABLE, this.oldWalkableCost);
        ai.setPathfindingMalus(PathType.WATER_BORDER, this.oldWaterBorderCost);
        super.done();
    }

    @Override
    public Node getStart() {
        if (!this.mob.isInWater()) {
            return super.getStart();
        }
        return getStartNode(
            MathHelper.floor_double(this.mob.boundingBox.minX),
            MathHelper.floor_double(this.mob.boundingBox.minY + 0.5D),
            MathHelper.floor_double(this.mob.boundingBox.minZ));
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int count = super.getNeighbors(neighbors, pos);
        PathType above = getCachedPathType(pos.x, pos.y + 1, pos.z);
        PathType current = getCachedPathType(pos.x, pos.y, pos.z);
        int jumpSize = malus(above) >= 0.0F && current != PathType.STICKY_HONEY
            ? MathHelper.floor_float(Math.max(1.0F, this.mob.stepHeight))
            : 0;
        double posHeight = getFloorLevel(pos.x, pos.y, pos.z);
        int[] still = { 0, 0 };
        Node upNode = findAcceptedNode(pos.x, pos.y + 1, pos.z, Math.max(0, jumpSize - 1), posHeight, still, current);
        Node downNode = findAcceptedNode(pos.x, pos.y - 1, pos.z, jumpSize, posHeight, still, current);
        if (isVerticalNeighborValid(upNode, pos)) {
            neighbors[count++] = upNode;
        }
        if (isVerticalNeighborValid(downNode, pos) && current != PathType.TRAPDOOR) {
            neighbors[count++] = downNode;
        }
        for (int i = 0; i < count; i++) {
            Node neighbor = neighbors[i];
            if (neighbor.type == PathType.WATER && this.prefersShallowSwimming && neighbor.y < com.futureold.compat.Height.from26(this.mob.worldObj, SEA_LEVEL) - 10) {
                neighbor.costMalus++;
            }
        }
        return count;
    }

    private boolean isVerticalNeighborValid(Node verticalNode, Node pos) {
        return isNeighborValid(verticalNode, pos) && verticalNode.type == PathType.WATER;
    }

    @Override
    protected boolean isAmphibious() {
        return true;
    }

    @Override
    public PathType getPathType(World world, int x, int y, int z) {
        PathType blockPathType = PathTypes.of(world, x, y, z);
        if (blockPathType == PathType.WATER) {
            int[][] dirs = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
            for (int[] d : dirs) {
                if (PathTypes.of(world, x + d[0], y + d[1], z + d[2]) == PathType.BLOCKED) {
                    return PathType.WATER_BORDER;
                }
            }
            return PathType.WATER;
        }
        return super.getPathType(world, x, y, z);
    }
}
