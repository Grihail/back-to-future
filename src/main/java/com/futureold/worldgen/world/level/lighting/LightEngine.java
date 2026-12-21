package com.futureold.worldgen.world.level.lighting;

import com.futureold.worldgen.core.Direction;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.phys.shapes.Shapes;
import com.futureold.worldgen.world.phys.shapes.VoxelShape;

/** LightEngine shim: static helpers for a block's light properties. */
public abstract class LightEngine {

    private LightEngine() {}

    public static boolean hasDifferentLightProperties(final BlockState oldState, final BlockState newState) {
        return newState == oldState
            ? false
            : newState.getLightDampening() != oldState.getLightDampening()
                || newState.getLightEmission() != oldState.getLightEmission()
                || newState.useShapeForLightOcclusion()
                || oldState.useShapeForLightOcclusion();
    }

    public static int getLightDampeningInto(final BlockState fromState, final BlockState toState, final Direction direction, final int simpleOpacity) {
        boolean fromEmpty = isEmptyShape(fromState);
        boolean toEmpty = isEmptyShape(toState);
        if (fromEmpty && toEmpty) {
            return simpleOpacity;
        }

        VoxelShape fromShape = fromEmpty ? Shapes.empty() : fromState.getOcclusionShape();
        VoxelShape toShape = toEmpty ? Shapes.empty() : toState.getOcclusionShape();
        return Shapes.mergedFaceOccludes(fromShape, toShape, direction) ? 16 : simpleOpacity;
    }

    public static VoxelShape getOcclusionShape(final BlockState state, final Direction direction) {
        return isEmptyShape(state) ? Shapes.empty() : state.getFaceOcclusionShape(direction);
    }

    protected static boolean isEmptyShape(final BlockState state) {
        return !state.canOcclude() || !state.useShapeForLightOcclusion();
    }
}
