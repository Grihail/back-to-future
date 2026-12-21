package com.futureold.worldgen.world.level;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.DifficultyInstance;
import com.futureold.worldgen.world.entity.Entity;
import com.futureold.worldgen.world.level.block.entity.BlockEntity;
import com.futureold.worldgen.world.level.chunk.ChunkGenerator;

/** Shim of 26.3's {@code ServerLevelAccessor}: in generation, the region (WorldGenLevel). */
public interface ServerLevelAccessor extends LevelAccessor {

    /** The block entity at a position, or null. */
    @Nullable
    BlockEntity getBlockEntity(BlockPos pos);

    /** 26.3's BlockGetter.getBlockEntity(pos, type): the entity of the block if it is of the kind. */
    default <T extends BlockEntity> java.util.Optional<T> getBlockEntity(final BlockPos pos,
        final com.futureold.worldgen.world.level.block.entity.BlockEntityType<T> type) {
        return type.of(this.getBlockEntity(pos));
    }

    /** What 26.3 reaches through {@code getLevel()}: the level's seed and generator. */
    Level getLevel();

    /** Keeps a structure's mob in its chunk until the game makes it. */
    default void addFreshEntityWithPassengers(final Entity entity) {
        this.addFreshEntity(entity);
    }

    /** 26.3's; the game's mob reads its own local difficulty when it is placed. */
    default DifficultyInstance getCurrentDifficultyAt(final BlockPos pos) {
        return DifficultyInstance.NONE;
    }

    /** What 26.3 reaches through {@code getLevel()}: the server level. */
    interface Level {

        ChunkSource getChunkSource();

        long getSeed();

        /** What 26.3 reaches through {@code getServer()}: the structure templates (template features: fossils, wells). */
        default Server getServer() {
            return Server.INSTANCE;
        }
    }

    /** 26.3's MinecraftServer at generation: the mod's structure templates (one manager, the same for every world). */
    final class Server {

        static final Server INSTANCE = new Server();

        private Server() {}

        public com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureTemplateManager getStructureTemplateManager() {
            return com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureTemplateManager.INSTANCE;
        }
    }

    interface ChunkSource {

        ChunkGenerator getGenerator();
    }
}
