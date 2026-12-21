package com.futureold.worldgen.world.level;

import java.util.List;
import java.util.function.Predicate;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.world.level.levelgen.structure.Structure;
import com.futureold.worldgen.world.level.levelgen.structure.StructurePiece;
import com.futureold.worldgen.world.level.levelgen.structure.StructureStart;

/** Shim of 26.3's {@code StructureManager}: structure starts come from platform/Structures26. */
public class StructureManager {

    /** The valid starts whose box meets the chunk (26.3: the starts of the chunk's references). */
    @FunctionalInterface
    public interface References {

        List<StructureStart> startsReaching(int chunkX, int chunkZ);
    }

    private final References references;

    public StructureManager(final References references) {
        this.references = references;
    }

    public List<StructureStart> startsForStructure(final int sectionX, final int sectionZ, final Predicate<Structure> matcher) {
        return this.references.startsReaching(sectionX, sectionZ).stream().filter(s -> matcher.test(s.getStructure())).toList();
    }

    public List<StructureStart> startsForStructure(final int sectionX, final int sectionZ, final Structure structure) {
        return this.startsForStructure(sectionX, sectionZ, s -> s == structure);
    }

    public boolean shouldGenerateStructures() {
        return true;
    }

    public @Nullable StructureStart getStructureAt(final BlockPos blockPos, final Structure structure) {
        int sectionX = SectionPos.blockToSectionCoord(blockPos.getX());
        int sectionZ = SectionPos.blockToSectionCoord(blockPos.getZ());

        for (StructureStart structureStart : this.startsForStructure(sectionX, sectionZ, structure)) {
            if (structureStart.getBoundingBox().isInside(blockPos)) {
                return structureStart;
            }
        }

        return null;
    }

    public @Nullable StructureStart getStructureWithPieceAt(final int x, final int y, final int z, final Structure structure) {
        int sectionX = SectionPos.blockToSectionCoord(x);
        int sectionZ = SectionPos.blockToSectionCoord(z);

        for (StructureStart structureStart : this.startsForStructure(sectionX, sectionZ, structure)) {
            if (this.structureHasPieceAt(x, y, z, structureStart)) {
                return structureStart;
            }
        }

        return null;
    }

    public boolean structureHasPieceAt(final BlockPos blockPos, final StructureStart structureStart) {
        return this.structureHasPieceAt(blockPos.getX(), blockPos.getY(), blockPos.getZ(), structureStart);
    }

    public boolean structureHasPieceAt(final int x, final int y, final int z, final StructureStart structureStart) {
        for (StructurePiece piece : structureStart.getPieces()) {
            if (piece.getBoundingBox().isInside(x, y, z)) {
                return true;
            }
        }

        return false;
    }
}
