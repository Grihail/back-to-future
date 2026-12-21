package com.futureold.worldgen.commands.arguments.blocks;

import java.util.Optional;

import com.futureold.worldgen.core.HolderGetter;
import com.futureold.worldgen.core.registries.Registries;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.block.state.StateDefinition;
import com.futureold.worldgen.world.level.block.state.properties.Property;

/** Shim of 26.3's BlockStateParser: parses a block state string, throwing on bad input. */
public final class BlockStateParser {

    private BlockStateParser() {}

    public static BlockResult parseForBlock(final HolderGetter<Block> blocks, final String input, final boolean allowNbt) {
        String text = input.trim();
        int nbtStart = text.indexOf('{');
        if (nbtStart >= 0) {
            if (!allowNbt) {
                throw new IllegalArgumentException("Block NBT not allowed: " + input);
            }
            text = text.substring(0, nbtStart);
        }
        int open = text.indexOf('[');
        String name = open < 0 ? text : text.substring(0, open);
        Identifier id = Identifier.parse(name);
        Block block = blocks.get(ResourceKey.create(Registries.BLOCK, id))
            .orElseThrow(() -> new IllegalArgumentException("Unknown block type '" + id + "'"))
            .value();
        BlockState state = block.defaultBlockState();
        if (open >= 0) {
            int close = text.indexOf(']', open);
            if (close < 0) {
                throw new IllegalArgumentException("Expected end of properties: " + input);
            }
            StateDefinition<Block, BlockState> definition = block.getStateDefinition();
            for (String pair : text.substring(open + 1, close).split(",")) {
                if (pair.isBlank()) {
                    continue;
                }
                int eq = pair.indexOf('=');
                if (eq < 0) {
                    throw new IllegalArgumentException("Expected value for property: " + pair);
                }
                String key = pair.substring(0, eq).trim();
                Property<?> property = definition.getProperty(key);
                if (property == null) {
                    throw new IllegalArgumentException("Block " + id + " does not have property '" + key + "'");
                }
                state = setValue(state, property, pair.substring(eq + 1).trim(), input);
            }
        }
        return new BlockResult(state);
    }

    private static <T extends Comparable<T>> BlockState setValue(final BlockState state, final Property<T> property, final String value,
        final String input) {
        Optional<T> parsed = property.getValue(value);
        if (parsed.isEmpty()) {
            throw new IllegalArgumentException("Block " + input + " does not accept '" + value + "' for " + property.getName());
        }
        return state.setValue(property, parsed.get());
    }

    public record BlockResult(BlockState blockState) {}
}
