package com.futureold.entity.ai.brain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.block.BlockCopperChest;
import com.futureold.entity.EntityCat;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.Node;
import com.futureold.entity.ai.Path;

/** Copper golem moves items from copper chests into chests and trapped chests. */
public class TransportItemsBetweenContainers<E extends EntityCreature> extends Behavior<E> {

    public static final int TARGET_INTERACTION_TIME = 60;
    private static final int VISITED_POSITIONS_MEMORY_TIME = 6000;
    private static final int TRANSPORTED_ITEM_MAX_STACK_SIZE = 16;
    private static final int MAX_VISITED_POSITIONS = 10;
    private static final int MAX_UNREACHABLE_POSITIONS = 50;
    private static final int PASSENGER_MOB_TARGET_SEARCH_DISTANCE = 1;
    private static final int IDLE_COOLDOWN = 140;
    private static final double CLOSE_ENOUGH_TO_START_QUEUING_DISTANCE = 3.0D;
    private static final double CLOSE_ENOUGH_TO_START_INTERACTING_WITH_TARGET_DISTANCE = 0.5D;
    private static final double CLOSE_ENOUGH_TO_START_INTERACTING_WITH_TARGET_PATH_END_DISTANCE = 1.0D;
    private static final double CLOSE_ENOUGH_TO_CONTINUE_INTERACTING_WITH_TARGET = 2.0D;

    /** ContainerInteractionState. */
    public enum ContainerInteractionState {
        PICKUP_ITEM,
        PICKUP_NO_ITEM,
        PLACE_ITEM,
        PLACE_NO_ITEM
    }

    /** TransportItemState. */
    private enum TransportItemState {
        TRAVELLING,
        QUEUING,
        INTERACTING
    }

    /** OnTargetReachedInteraction: done each tick it looks into the target. */
    public interface OnTargetReachedInteraction {

        void accept(EntityCreature body, TransportItemTarget target, int ticksSinceReachingTarget);
    }

    /** A chest target: place, inventory (null when blocked), tile and block. */
    public static final class TransportItemTarget {

        public final int x, y, z;
        public final IInventory container;
        public final TileEntity blockEntity;
        public final Block block;

        TransportItemTarget(int x, int y, int z, IInventory container, TileEntity blockEntity, Block block) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.container = container;
            this.blockEntity = blockEntity;
            this.block = block;
        }

        /** tryCreatePossibleTarget: none when the chest gives no container. */
        public static TransportItemTarget tryCreatePossibleTarget(TileEntity blockEntity, World level) {
            int x = blockEntity.xCoord, y = blockEntity.yCoord, z = blockEntity.zCoord;
            Block block = level.getBlock(x, y, z);
            IInventory container = getBlockEntityContainer(blockEntity, block, level, x, y, z);
            return container != null ? new TransportItemTarget(x, y, z, container, blockEntity, block) : null;
        }

        public static TransportItemTarget tryCreatePossibleTarget(int x, int y, int z, World level) {
            TileEntity blockEntity = level.getTileEntity(x, y, z);
            return blockEntity == null ? null : tryCreatePossibleTarget(blockEntity, level);
        }

        /** ChestBlock.getContainer(.., false): none when blocked; a double chest both halves. */
        private static IInventory getBlockEntityContainer(TileEntity blockEntity, Block block, World level, int x, int y,
            int z) {
            if (block instanceof BlockChest) {
                return ((BlockChest) block).func_149951_m(level, x, y, z);
            }
            if (block instanceof BlockCopperChest) {
                return BlockCopperChest.container(level, x, y, z);
            }
            return blockEntity instanceof IInventory ? (IInventory) blockEntity : null;
        }
    }

    private final float speedModifier;
    private final int horizontalSearchDistance;
    private final int verticalSearchDistance;
    private final Predicate<Block> sourceBlockType;
    private final Predicate<Block> destinationBlockType;
    private final Predicate<TransportItemTarget> shouldQueueForTarget;
    private final Consumer<EntityCreature> onStartTravelling;
    private final Map<ContainerInteractionState, OnTargetReachedInteraction> onTargetInteractionActions;
    private TransportItemTarget target;
    private TransportItemState state;
    private ContainerInteractionState interactionState;
    private int ticksSinceReachingTarget;

    public TransportItemsBetweenContainers(float speedModifier, Predicate<Block> sourceBlockType,
        Predicate<Block> destinationBlockType, int horizontalSearchDistance, int verticalSearchDistance,
        Map<ContainerInteractionState, OnTargetReachedInteraction> onTargetInteractionActions,
        Consumer<EntityCreature> onStartTravelling, Predicate<TransportItemTarget> shouldQueueForTarget) {
        super(
            Behaviors.mem(
                Memory.VISITED_BLOCK_POSITIONS,
                Memory.Status.REGISTERED,
                Memory.UNREACHABLE_TRANSPORT_BLOCK_POSITIONS,
                Memory.Status.REGISTERED,
                Memory.TRANSPORT_ITEMS_COOLDOWN_TICKS,
                Memory.Status.VALUE_ABSENT,
                Memory.IS_PANICKING,
                Memory.Status.VALUE_ABSENT));
        this.speedModifier = speedModifier;
        this.sourceBlockType = sourceBlockType;
        this.destinationBlockType = destinationBlockType;
        this.horizontalSearchDistance = horizontalSearchDistance;
        this.verticalSearchDistance = verticalSearchDistance;
        this.onStartTravelling = onStartTravelling;
        this.shouldQueueForTarget = shouldQueueForTarget;
        this.onTargetInteractionActions = onTargetInteractionActions;
        this.state = TransportItemState.TRAVELLING;
    }

    private static MobAi ai(EntityCreature body) {
        return Behaviors.ai(body);
    }

    @Override
    protected void start(World level, E body, long timestamp) {
        if (ai(body).navigation instanceof GroundPathNavigation) {
            ((GroundPathNavigation) ai(body).navigation).setCanPathToTargetsBelowSurface(true);
        }
    }

    @Override
    protected boolean checkExtraStartConditions(World level, E body) {
        return !body.getLeashed();
    }

    @Override
    protected boolean canStillUse(World level, E body, long timestamp) {
        return !Brain.of(body)
            .hasMemoryValue(Memory.TRANSPORT_ITEMS_COOLDOWN_TICKS) && !isPanicking(body) && !body.getLeashed();
    }

    private static boolean isPanicking(EntityCreature body) {
        return Brain.of(body)
            .hasMemoryValue(Memory.IS_PANICKING);
    }

    @Override
    protected boolean timedOut(long timestamp) {
        return false;
    }

    @Override
    protected void tick(World level, E body, long timestamp) {
        boolean updatedInvalidTarget = updateInvalidTarget(level, body);
        if (this.target == null) {
            stop(level, body, timestamp);
        } else if (!updatedInvalidTarget) {
            if (this.state == TransportItemState.QUEUING) {
                onQueuingForTarget(this.target, level, body);
            }
            if (this.state == TransportItemState.TRAVELLING) {
                onTravelToTarget(this.target, level, body);
            }
            if (this.state == TransportItemState.INTERACTING) {
                onReachedTarget(this.target, level, body);
            }
        }
    }

    private boolean updateInvalidTarget(World level, E body) {
        if (!hasValidTarget(level, body)) {
            stopTargetingCurrentTarget(body);
            TransportItemTarget found = getTransportTarget(level, body);
            if (found != null) {
                this.target = found;
                onStartTravelling(body);
                setVisitedBlockPos(body, level, found.x, found.y, found.z);
            } else {
                enterCooldownAfterNoMatchingTargetFound(body);
            }
            return true;
        }
        return false;
    }

    private void onQueuingForTarget(TransportItemTarget target, World level, E body) {
        if (!isAnotherMobInteractingWithTarget(target, level)) {
            resumeTravelling(body);
        }
    }

    protected void onTravelToTarget(TransportItemTarget target, World level, E body) {
        if (isWithinTargetDistance(CLOSE_ENOUGH_TO_START_QUEUING_DISTANCE, target, level, body, getCenterPos(body))
            && isAnotherMobInteractingWithTarget(target, level)) {
            startQueuing(body);
        } else if (isWithinTargetDistance(getInteractionRange(body), target, level, body, getCenterPos(body))) {
            startOnReachedTargetInteraction(target, body);
        } else {
            walkTowardsTarget(body);
        }
    }

    private Vec3 getCenterPos(E body) {
        return setMiddleYPosition(body, body.posX, body.posY, body.posZ);
    }

    protected void onReachedTarget(TransportItemTarget target, World level, E body) {
        if (!isWithinTargetDistance(
            CLOSE_ENOUGH_TO_CONTINUE_INTERACTING_WITH_TARGET,
            target,
            level,
            body,
            getCenterPos(body))) {
            onStartTravelling(body);
        } else {
            this.ticksSinceReachingTarget++;
            onTargetInteraction(target, body);
            if (this.ticksSinceReachingTarget >= TARGET_INTERACTION_TIME) {
                IInventory container = target.container;
                if (isPickingUpItems(body)) {
                    if (matchesGettingItemsRequirement(container)) {
                        pickUpItems(body, container);
                    } else {
                        stopTargetingCurrentTarget(body);
                    }
                } else if (matchesLeavingItemsRequirement(body, container)) {
                    putDownItem(body, container);
                } else {
                    stopTargetingCurrentTarget(body);
                }
                onStartTravelling(body);
            }
        }
    }

    private void startQueuing(E body) {
        stopInPlace(body);
        this.state = TransportItemState.QUEUING;
    }

    private void resumeTravelling(E body) {
        this.state = TransportItemState.TRAVELLING;
        walkTowardsTarget(body);
    }

    private void walkTowardsTarget(E body) {
        if (this.target != null) {
            Behaviors.setWalkAndLookTargetMemories(
                body,
                new PositionTracker.BlockPosTracker(this.target.x, this.target.y, this.target.z),
                this.speedModifier,
                0);
        }
    }

    /** The interaction to come: what its look shows from the start (taking, or putting, or failing at either). */
    private void startOnReachedTargetInteraction(TransportItemTarget target, E body) {
        IInventory container = target.container;
        if (isPickingUpItems(body)) {
            this.interactionState = matchesGettingItemsRequirement(container) ? ContainerInteractionState.PICKUP_ITEM
                : ContainerInteractionState.PICKUP_NO_ITEM;
        } else {
            this.interactionState = matchesLeavingItemsRequirement(body, container)
                ? ContainerInteractionState.PLACE_ITEM
                : ContainerInteractionState.PLACE_NO_ITEM;
        }
        this.state = TransportItemState.INTERACTING;
    }

    private void onStartTravelling(E body) {
        this.onStartTravelling.accept(body);
        this.state = TransportItemState.TRAVELLING;
        this.interactionState = null;
        this.ticksSinceReachingTarget = 0;
    }

    private void onTargetInteraction(TransportItemTarget target, E body) {
        Brain.of(body)
            .setMemory(Memory.LOOK_TARGET, new PositionTracker.BlockPosTracker(target.x, target.y, target.z));
        stopInPlace(body);
        if (this.interactionState != null) {
            OnTargetReachedInteraction action = this.onTargetInteractionActions.get(this.interactionState);
            if (action != null) {
                action.accept(body, target, this.ticksSinceReachingTarget);
            }
        }
    }

    // ------------------------------------------------------------------ finding a target

    /** The nearest chest tile (by its center) of the chunks about that it may pick. */
    private TransportItemTarget getTransportTarget(World level, E body) {
        int[] area = getTargetSearchArea(body);
        List<int[]> visitedPositions = getVisitedPositions(body);
        List<int[]> unreachablePositions = getUnreachablePositions(body);
        int cx = MathHelper.floor_double(body.posX) >> 4;
        int cz = MathHelper.floor_double(body.posZ) >> 4;
        int range = Math.floorDiv(getHorizontalSearchDistance(body), 16) + 1;
        TransportItemTarget found = null;
        double closestDistance = Float.MAX_VALUE;
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                // getChunkNow: a loaded chunk only
                if (!level.getChunkProvider()
                    .chunkExists(cx + dx, cz + dz)) {
                    continue;
                }
                Chunk chunk = level.getChunkFromChunkCoords(cx + dx, cz + dz);
                for (Object o : new ArrayList<>(chunk.chunkTileEntityMap.values())) {
                    if (!(o instanceof TileEntityChest || o instanceof BlockCopperChest.Tile)
                        || ((TileEntity) o).isInvalid()) {
                        continue;
                    }
                    TileEntity te = (TileEntity) o;
                    double ddx = te.xCoord + 0.5D - body.posX;
                    double ddy = te.yCoord + 0.5D - body.posY;
                    double ddz = te.zCoord + 0.5D - body.posZ;
                    double distance = ddx * ddx + ddy * ddy + ddz * ddz;
                    if (distance < closestDistance) {
                        TransportItemTarget valid = isTargetValidToPick(
                            body,
                            level,
                            te,
                            visitedPositions,
                            unreachablePositions,
                            area);
                        if (valid != null) {
                            found = valid;
                            closestDistance = distance;
                        }
                    }
                }
            }
        }
        return found;
    }

    private TransportItemTarget isTargetValidToPick(E body, World level, TileEntity blockEntity,
        List<int[]> visitedPositions, List<int[]> unreachablePositions, int[] area) {
        int x = blockEntity.xCoord, y = blockEntity.yCoord, z = blockEntity.zCoord;
        // AABB.contains of the block's box grown by the distances
        boolean isWithinSearchArea = x >= area[0] && x < area[3]
            && y >= area[1]
            && y < area[4]
            && z >= area[2]
            && z < area[5];
        if (!isWithinSearchArea) {
            return null;
        }
        TransportItemTarget t = TransportItemTarget.tryCreatePossibleTarget(blockEntity, level);
        if (t == null) {
            return null;
        }
        boolean isValidTarget = isWantedBlock(body, t.block)
            && !isPositionAlreadyVisited(visitedPositions, unreachablePositions, t, level);
        return isValidTarget ? t : null;
    }

    private boolean hasValidTarget(World level, E body) {
        boolean targetIsOfValidType = this.target != null && isWantedBlock(body, this.target.block)
            && targetHasNotChanged(level, this.target);
        if (targetIsOfValidType && !isTargetBlocked(level, this.target)) {
            if (this.state != TransportItemState.TRAVELLING) {
                return true;
            }
            if (hasValidTravellingPath(level, this.target, body)) {
                return true;
            }
            markVisitedBlockPosAsUnreachable(body, level, this.target.x, this.target.y, this.target.z);
        }
        return false;
    }

    private boolean hasValidTravellingPath(World level, TransportItemTarget target, E body) {
        Path path = ai(body).navigation.getPath() == null ? ai(body).navigation.createPath(target.x, target.y, target.z, 0)
            : ai(body).navigation.getPath();
        Vec3 posFromWhichToReachTarget = getPositionToReachTargetFrom(path, body);
        boolean canReachTarget = isWithinTargetDistance(
            getInteractionRange(body),
            target,
            level,
            body,
            posFromWhichToReachTarget);
        boolean hasNotYetCreatedPathToTarget = path == null && !canReachTarget;
        return hasNotYetCreatedPathToTarget
            || targetIsReachableFromPosition(level, canReachTarget, posFromWhichToReachTarget, target, body);
    }

    private Vec3 getPositionToReachTargetFrom(Path path, E body) {
        boolean haveNoValidPath = path == null || path.getEndNode() == null;
        if (haveNoValidPath) {
            return setMiddleYPosition(body, body.posX, body.posY, body.posZ);
        }
        Node end = path.getEndNode();
        return setMiddleYPosition(body, end.x + 0.5D, end.y, end.z + 0.5D);
    }

    private Vec3 setMiddleYPosition(E body, double x, double y, double z) {
        return Vec3.createVectorHelper(x, y + (body.boundingBox.maxY - body.boundingBox.minY) / 2.0D, z);
    }

    /** ChestBlock.isChestBlockedAt: a block over it (the copper chest's own test), or a sitting cat on it. */
    private static boolean isTargetBlocked(World level, TransportItemTarget target) {
        if (target.block instanceof BlockCopperChest) {
            return BlockCopperChest.blocked(level, target.x, target.y, target.z);
        }
        return isVanillaChestBlockedAt(level, target.x, target.y, target.z);
    }

    /** BlockChest.func_149951_m's test of one half: a solid underside over it, or a sitting ocelot or cat on it. */
    private static boolean isVanillaChestBlockedAt(World level, int x, int y, int z) {
        if (level.isSideSolid(x, y + 1, z, ForgeDirection.DOWN)) {
            return true;
        }
        for (Object o : level.getEntitiesWithinAABB(
            EntityOcelot.class,
            AxisAlignedBB.getBoundingBox(x, y + 1, z, x + 1, y + 2, z + 1))) {
            if (((EntityOcelot) o).isSitting()) {
                return true;
            }
        }
        return EntityCat.sittingOn(level, x, y, z);
    }

    private static boolean targetHasNotChanged(World level, TransportItemTarget target) {
        return target.blockEntity == level.getTileEntity(target.x, target.y, target.z) && !target.blockEntity.isInvalid();
    }

    /** getConnectedTargets: a double chest's other half too. */
    private static List<TransportItemTarget> getConnectedTargets(TransportItemTarget target, World level) {
        int[] other = connectedPos(target, level);
        if (other != null) {
            TransportItemTarget connected = TransportItemTarget.tryCreatePossibleTarget(other[0], other[1], other[2], level);
            if (connected != null) {
                List<TransportItemTarget> both = new ArrayList<>(2);
                both.add(target);
                both.add(connected);
                return both;
            }
        }
        return Collections.singletonList(target);
    }

    /** ChestBlock.getConnectedBlockPos of a double chest's half: the copper chest's partner, or vanilla's neighbor. */
    public static int[] connectedPos(TransportItemTarget target, World level) {
        if (target.block instanceof BlockCopperChest) {
            return BlockCopperChest.partnerPos(level, target.x, target.y, target.z);
        }
        if (target.block instanceof BlockChest) {
            for (ForgeDirection d : new ForgeDirection[] { ForgeDirection.WEST, ForgeDirection.EAST,
                ForgeDirection.NORTH, ForgeDirection.SOUTH }) {
                if (level.getBlock(target.x + d.offsetX, target.y, target.z + d.offsetZ) == target.block) {
                    return new int[] { target.x + d.offsetX, target.y, target.z + d.offsetZ };
                }
            }
        }
        return null;
    }

    /** The box grown from its block: {minX, minY, minZ, maxX, maxY, maxZ}. */
    private int[] getTargetSearchArea(E body) {
        int h = getHorizontalSearchDistance(body);
        int v = getVerticalSearchDistance(body);
        int bx = MathHelper.floor_double(body.posX);
        int by = MathHelper.floor_double(body.posY);
        int bz = MathHelper.floor_double(body.posZ);
        return new int[] { bx - h, by - v, bz - h, bx + 1 + h, by + 1 + v, bz + 1 + h };
    }

    private int getHorizontalSearchDistance(E body) {
        return body.ridingEntity != null ? PASSENGER_MOB_TARGET_SEARCH_DISTANCE : this.horizontalSearchDistance;
    }

    private int getVerticalSearchDistance(E body) {
        return body.ridingEntity != null ? PASSENGER_MOB_TARGET_SEARCH_DISTANCE : this.verticalSearchDistance;
    }

    private static List<int[]> getVisitedPositions(EntityCreature body) {
        return Brain.of(body)
            .getMemory(Memory.VISITED_BLOCK_POSITIONS)
            .orElse(Collections.emptyList());
    }

    private static List<int[]> getUnreachablePositions(EntityCreature body) {
        return Brain.of(body)
            .getMemory(Memory.UNREACHABLE_TRANSPORT_BLOCK_POSITIONS)
            .orElse(Collections.emptyList());
    }

    private static int[] globalPos(World level, int x, int y, int z) {
        return new int[] { level.provider.dimensionId, x, y, z };
    }

    private static boolean contains(List<int[]> positions, int[] pos) {
        for (int[] p : positions) {
            if (java.util.Arrays.equals(p, pos)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPositionAlreadyVisited(List<int[]> visitedPositions, List<int[]> unreachablePositions,
        TransportItemTarget target, World level) {
        for (TransportItemTarget t : getConnectedTargets(target, level)) {
            int[] pos = globalPos(level, t.x, t.y, t.z);
            if (contains(visitedPositions, pos) || contains(unreachablePositions, pos)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasFinishedPath(EntityCreature body) {
        Path path = ai(body).navigation.getPath();
        return path != null && path.isDone();
    }

    /** setVisitedBlockPos: past 10, it gives up for a while. */
    protected void setVisitedBlockPos(E body, World level, int x, int y, int z) {
        List<int[]> visitedPositions = new ArrayList<>(getVisitedPositions(body));
        int[] pos = globalPos(level, x, y, z);
        if (!contains(visitedPositions, pos)) {
            visitedPositions.add(pos);
        }
        if (visitedPositions.size() > MAX_VISITED_POSITIONS) {
            enterCooldownAfterNoMatchingTargetFound(body);
        } else {
            Brain.of(body)
                .setMemoryWithExpiry(Memory.VISITED_BLOCK_POSITIONS, visitedPositions, VISITED_POSITIONS_MEMORY_TIME);
        }
    }

    /** markVisitedBlockPosAsUnreachable: past 50, it gives up for a while. */
    protected void markVisitedBlockPosAsUnreachable(E body, World level, int x, int y, int z) {
        int[] pos = globalPos(level, x, y, z);
        List<int[]> visitedPositions = new ArrayList<>(getVisitedPositions(body));
        visitedPositions.removeIf(p -> java.util.Arrays.equals(p, pos));
        List<int[]> unreachablePositions = new ArrayList<>(getUnreachablePositions(body));
        if (!contains(unreachablePositions, pos)) {
            unreachablePositions.add(pos);
        }
        if (unreachablePositions.size() > MAX_UNREACHABLE_POSITIONS) {
            enterCooldownAfterNoMatchingTargetFound(body);
        } else {
            Brain<?> brain = Brain.of(body);
            brain.setMemoryWithExpiry(Memory.VISITED_BLOCK_POSITIONS, visitedPositions, VISITED_POSITIONS_MEMORY_TIME);
            brain.setMemoryWithExpiry(
                Memory.UNREACHABLE_TRANSPORT_BLOCK_POSITIONS,
                unreachablePositions,
                VISITED_POSITIONS_MEMORY_TIME);
        }
    }

    private boolean isWantedBlock(E body, Block block) {
        return isPickingUpItems(body) ? this.sourceBlockType.test(block) : this.destinationBlockType.test(block);
    }

    private static double getInteractionRange(EntityCreature body) {
        return hasFinishedPath(body) ? CLOSE_ENOUGH_TO_START_INTERACTING_WITH_TARGET_PATH_END_DISTANCE
            : CLOSE_ENOUGH_TO_START_INTERACTING_WITH_TARGET_DISTANCE;
    }

    /** Its box, put at the place, meets the chest's collision box grown by the distance (0.5 up and down). */
    private boolean isWithinTargetDistance(double distance, TransportItemTarget target, World level, E body,
        Vec3 fromPos) {
        double w = body.boundingBox.maxX - body.boundingBox.minX;
        double h = body.boundingBox.maxY - body.boundingBox.minY;
        double d = body.boundingBox.maxZ - body.boundingBox.minZ;
        AxisAlignedBB moved = AxisAlignedBB.getBoundingBox(
            fromPos.xCoord - w / 2.0D,
            fromPos.yCoord - h / 2.0D,
            fromPos.zCoord - d / 2.0D,
            fromPos.xCoord + w / 2.0D,
            fromPos.yCoord + h / 2.0D,
            fromPos.zCoord + d / 2.0D);
        Block block = level.getBlock(target.x, target.y, target.z);
        block.setBlockBoundsBasedOnState(level, target.x, target.y, target.z);
        AxisAlignedBB shape = block.getCollisionBoundingBoxFromPool(level, target.x, target.y, target.z);
        if (shape == null) {
            shape = AxisAlignedBB.getBoundingBox(target.x, target.y, target.z, target.x + 1, target.y + 1, target.z + 1);
        }
        return shape.expand(distance, 0.5D, distance)
            .intersectsWith(moved);
    }

    private boolean targetIsReachableFromPosition(World level, boolean canReachTarget, Vec3 pos,
        TransportItemTarget target, E body) {
        return canReachTarget && canSeeAnyTargetSide(target, level, pos);
    }

    /** A ray of collision shapes (no fluids) from there to the middle of one of its six faces hits it. */
    private static boolean canSeeAnyTargetSide(TransportItemTarget target, World level, Vec3 eyePosition) {
        double cx = target.x + 0.5D, cy = target.y + 0.5D, cz = target.z + 0.5D;
        for (ForgeDirection d : new ForgeDirection[] { ForgeDirection.DOWN, ForgeDirection.UP, ForgeDirection.NORTH,
            ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST }) {
            Vec3 from = Vec3.createVectorHelper(eyePosition.xCoord, eyePosition.yCoord, eyePosition.zCoord);
            Vec3 to = Vec3.createVectorHelper(cx + 0.5D * d.offsetX, cy + 0.5D * d.offsetY, cz + 0.5D * d.offsetZ);
            MovingObjectPosition hit = level.func_147447_a(from, to, false, true, false);
            if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && hit.blockX == target.x
                && hit.blockY == target.y
                && hit.blockZ == target.z) {
                return true;
            }
        }
        return false;
    }

    private boolean isAnotherMobInteractingWithTarget(TransportItemTarget target, World level) {
        for (TransportItemTarget t : getConnectedTargets(target, level)) {
            if (this.shouldQueueForTarget.test(t)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ taking and putting

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0;
    }

    private static boolean isPickingUpItems(EntityCreature body) {
        return isEmpty(body.getHeldItem());
    }

    private static boolean isContainerEmpty(IInventory container) {
        for (int i = 0; i < container.getSizeInventory(); i++) {
            if (!isEmpty(container.getStackInSlot(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesGettingItemsRequirement(IInventory container) {
        return !isContainerEmpty(container);
    }

    private static boolean matchesLeavingItemsRequirement(EntityCreature body, IInventory container) {
        return isContainerEmpty(container) || hasItemMatchingHandItem(body, container);
    }

    /** ItemStack.isSameItem (see the class's notes). */
    public static boolean isSameItem(ItemStack a, ItemStack b) {
        if (isEmpty(a) || isEmpty(b) || a.getItem() != b.getItem()) {
            return false;
        }
        Item item = a.getItem();
        return !item.getHasSubtypes() || item instanceof ItemPotion || a.getItemDamage() == b.getItemDamage();
    }

    /** ItemStack.isSameItemSameComponents: the same item, damage and tag. */
    private static boolean isSameItemSameComponents(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static boolean hasItemMatchingHandItem(EntityCreature body, IInventory container) {
        ItemStack mainHandItem = body.getHeldItem();
        for (int i = 0; i < container.getSizeInventory(); i++) {
            if (isSameItem(container.getStackInSlot(i), mainHandItem)) {
                return true;
            }
        }
        return false;
    }

    /** pickUpItems: up to 16 of the first stack into its hand, dropped for sure when it dies. */
    private void pickUpItems(E body, IInventory container) {
        body.setCurrentItemOrArmor(0, pickupItemFromContainer(container));
        body.setEquipmentDropChance(0, 2.0F);
        container.markDirty();
        clearMemoriesAfterMatchingTargetFound(body);
    }

    private void putDownItem(E body, IInventory container) {
        ItemStack itemsLeftAfterVisitingChest = addItemsToContainer(body, container);
        container.markDirty();
        body.setCurrentItemOrArmor(0, itemsLeftAfterVisitingChest);
        if (isEmpty(itemsLeftAfterVisitingChest)) {
            clearMemoriesAfterMatchingTargetFound(body);
        } else {
            stopTargetingCurrentTarget(body);
        }
    }

    private static ItemStack pickupItemFromContainer(IInventory container) {
        for (int slot = 0; slot < container.getSizeInventory(); slot++) {
            ItemStack itemStack = container.getStackInSlot(slot);
            if (!isEmpty(itemStack)) {
                int itemCount = Math.min(itemStack.stackSize, TRANSPORTED_ITEM_MAX_STACK_SIZE);
                return container.decrStackSize(slot, itemCount);
            }
        }
        return null;
    }

    /** Puts the held stack into the first empty slot or onto matching stacks. */
    private static ItemStack addItemsToContainer(EntityCreature body, IInventory container) {
        ItemStack itemStack = body.getHeldItem();
        for (int slot = 0; slot < container.getSizeInventory(); slot++) {
            ItemStack containerItemStack = container.getStackInSlot(slot);
            if (isEmpty(containerItemStack)) {
                container.setInventorySlotContents(slot, itemStack);
                return null;
            }
            int max = Math.min(containerItemStack.getMaxStackSize(), container.getInventoryStackLimit());
            if (isSameItemSameComponents(containerItemStack, itemStack) && containerItemStack.stackSize < max) {
                int countThatCanBeAdded = max - containerItemStack.stackSize;
                int countToAdd = Math.min(countThatCanBeAdded, itemStack.stackSize);
                containerItemStack.stackSize += countToAdd;
                itemStack.stackSize -= countThatCanBeAdded;
                container.setInventorySlotContents(slot, containerItemStack);
                if (isEmpty(itemStack)) {
                    return null;
                }
            }
        }
        return itemStack;
    }

    // ------------------------------------------------------------------ stopping

    protected void stopTargetingCurrentTarget(E body) {
        this.ticksSinceReachingTarget = 0;
        this.target = null;
        ai(body).navigation.stop();
        Brain.of(body)
            .eraseMemory(Memory.WALK_TARGET);
    }

    protected void clearMemoriesAfterMatchingTargetFound(E body) {
        stopTargetingCurrentTarget(body);
        Brain<?> brain = Brain.of(body);
        brain.eraseMemory(Memory.VISITED_BLOCK_POSITIONS);
        brain.eraseMemory(Memory.UNREACHABLE_TRANSPORT_BLOCK_POSITIONS);
    }

    private void enterCooldownAfterNoMatchingTargetFound(E body) {
        stopTargetingCurrentTarget(body);
        Brain<?> brain = Brain.of(body);
        brain.setMemory(Memory.TRANSPORT_ITEMS_COOLDOWN_TICKS, IDLE_COOLDOWN);
        brain.eraseMemory(Memory.VISITED_BLOCK_POSITIONS);
        brain.eraseMemory(Memory.UNREACHABLE_TRANSPORT_BLOCK_POSITIONS);
    }

    @Override
    protected void stop(World level, E body, long timestamp) {
        onStartTravelling(body);
        if (ai(body).navigation instanceof GroundPathNavigation) {
            ((GroundPathNavigation) ai(body).navigation).setCanPathToTargetsBelowSurface(false);
        }
    }

    /** Mob.stopInPlace: no path, no input, no horizontal motion. */
    private static void stopInPlace(EntityCreature mob) {
        ai(mob).navigation.stop();
        mob.moveStrafing = 0.0F;
        ai(mob).yya = 0.0F;
        ai(mob).setSpeed(0.0F);
        mob.motionX = 0.0D;
        mob.motionZ = 0.0D;
    }

    /** The destination of the copper golem: vanilla's chest and trapped chest. */
    public static boolean isChestOrTrappedChest(Block block) {
        return block == Blocks.chest || block == Blocks.trapped_chest;
    }
}
