package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;

import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;

/** Where a player appears in a {@link WorldType26} world: 26.3's PlayerSpawnFinder. */
public final class PlayerSpawn26 {

    /** 26.3's game rule respawn_radius by default (1.7.10 has no such rule). */
    private static final int RESPAWN_RADIUS = 10;
    private static final int ABSOLUTE_MAX_ATTEMPTS = 1024;
    /** EntityTypes.PLAYER's dimensions. */
    private static final double PLAYER_WIDTH = 0.6, PLAYER_HEIGHT = 1.8;

    private PlayerSpawn26() {}

    /** The spawn point of a player in this world, or null when it is not a world of 26.4 ({@link WorldTypes26}). */
    public static ChunkCoordinates find(WorldProvider provider) {
        World level = provider.worldObj;
        if (provider.dimensionId != 0 || !WorldTypes26.is26(level)) {
            return null;
        }
        ChunkCoordinates spawnSuggestion = level.getSpawnPoint();
        // PlayerSpawnFinder.findSpawn (no world border in 1.7.10)
        if (level.getWorldInfo().getGameType() == WorldSettings.GameType.ADVENTURE) {
            return fixupSpawnHeight(level, spawnSuggestion);
        }
        int radius = RESPAWN_RADIUS;
        long squareSide = radius * 2L + 1L;
        int candidateCount = (int) Math.min(ABSOLUTE_MAX_ATTEMPTS, squareSide * squareSide);
        int coprime = getCoprime(candidateCount);
        int offset = level.rand.nextInt(candidateCount);
        // scheduleNext, one candidate after another
        for (int candidateIndex = 0; candidateIndex < candidateCount; candidateIndex++) {
            int value = (offset + coprime * candidateIndex) % candidateCount;
            int deltaX = value % (radius * 2 + 1);
            int deltaZ = value / (radius * 2 + 1);
            int targetX = spawnSuggestion.posX + deltaX - radius;
            int targetZ = spawnSuggestion.posZ + deltaZ - radius;
            ChunkCoordinates spawnPos = getLevelRespawnPos(level, targetX, targetZ, spawnSuggestion.posY);
            if (spawnPos != null && noCollisionNoLiquid(level, spawnPos.posX, spawnPos.posY, spawnPos.posZ)) {
                return spawnPos;
            }
        }
        return fixupSpawnHeight(level, spawnSuggestion);
    }

    private static ChunkCoordinates fixupSpawnHeight(World level, ChunkCoordinates spawnPos) {
        int x = spawnPos.posX, y = spawnPos.posY, z = spawnPos.posZ;
        int maxY = Height.scanCeiling(level, y);
        int minY = Height.scanFloor(level, y);

        while (!noCollisionNoLiquid(level, x, y, z) && y < maxY) {
            y++;
        }

        y--;

        while (noCollisionNoLiquid(level, x, y, z) && y > minY) {
            y--;
        }

        y++;
        return new ChunkCoordinates(x, y, z);
    }

    private static boolean noCollisionNoLiquid(World level, int x, int y, int z) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + 0.5 - PLAYER_WIDTH / 2, y, z + 0.5 - PLAYER_WIDTH / 2,
            x + 0.5 + PLAYER_WIDTH / 2, y + PLAYER_HEIGHT, z + 0.5 + PLAYER_WIDTH / 2);
        return level.func_147461_a(box).isEmpty() && !level.isAnyLiquid(box);
    }

    private static int getCoprime(final int possibleOrigins) {
        return possibleOrigins <= 16 ? possibleOrigins - 1 : 17;
    }

    // PlayerSpawnFinder.getLevelRespawnPos (the overworld: no ceiling); the heightmaps by a scan of the column
    private static ChunkCoordinates getLevelRespawnPos(World level, int x, int z, int nearY) {
        int ceiling = Height.scanCeiling(level, nearY);
        int floor = Height.scanFloor(level, nearY);
        int surface = Integer.MIN_VALUE, topY = Integer.MIN_VALUE, oceanFloor = Integer.MIN_VALUE;
        for (int y = ceiling; y >= floor; y--) {
            Block block = level.getBlock(x, y, z);
            Material m = block.getMaterial();
            if (m == Material.air) {
                continue;
            }
            if (surface == Integer.MIN_VALUE) {
                surface = y; // WORLD_SURFACE: not air
            }
            if (topY == Integer.MIN_VALUE && (m.blocksMovement() || m.isLiquid())) {
                topY = y; // MOTION_BLOCKING: blocks motion or a fluid
            }
            if (m.blocksMovement()) {
                oceanFloor = y; // OCEAN_FLOOR: blocks motion
                break;
            }
        }
        if (topY == Integer.MIN_VALUE) {
            return null;
        }

        if (surface <= topY && surface > oceanFloor) {
            return null;
        }

        for (int y = topY + 1; y >= floor; y--) {
            Block block = level.getBlock(x, y, z);
            if (block.getMaterial().isLiquid() || Waterlog.isWaterlogged(level, x, y, z)) {
                break;
            }

            if (topFaceFull(level, block, x, y, z)) {
                return new ChunkCoordinates(x, y + 1, z);
            }
        }

        return null;
    }

    /** Block.isFaceFull(collision shape, UP): a collision box covers the whole top of the block. */
    private static boolean topFaceFull(World level, Block block, int x, int y, int z) {
        List<AxisAlignedBB> boxes = new ArrayList<>();
        try {
            block.addCollisionBoxesToList(level, x, y, z, AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1), boxes, null);
        } catch (RuntimeException e) {
            return false; // a block of another mod that wants an entity
        }
        double e = 1.0E-7;
        for (AxisAlignedBB b : boxes) {
            if (b.minX <= x + e && b.maxX >= x + 1 - e && b.minZ <= z + e && b.maxZ >= z + 1 - e && b.maxY >= y + 1 - e) {
                return true;
            }
        }
        return false;
    }
}
