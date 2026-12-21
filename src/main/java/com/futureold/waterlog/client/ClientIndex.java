package com.futureold.waterlog.client;

import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.block.Block;

import com.futureold.waterlog.FluidKeys;
import com.futureold.waterlog.data.ChunkMask;

/** Client waterlog masks by chunk, readable off the client thread. */
public final class ClientIndex {

    private static final ConcurrentHashMap<Long, ChunkMask> MASKS = new ConcurrentHashMap<>();

    private ClientIndex() {}

    private static Long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    public static void put(int cx, int cz, ChunkMask mask) {
        if (mask == null || mask.isEmpty()) {
            MASKS.remove(key(cx, cz));
        } else {
            MASKS.put(key(cx, cz), mask);
        }
    }

    /** The mask of the chunk column, created (and indexed) if asked. */
    public static ChunkMask get(int cx, int cz, boolean create) {
        ChunkMask mask = MASKS.get(key(cx, cz));
        if (mask == null && create) {
            mask = MASKS.computeIfAbsent(key(cx, cz), k -> new ChunkMask());
        }
        return mask;
    }

    public static void remove(int cx, int cz) {
        MASKS.remove(key(cx, cz));
    }

    public static void clear() {
        MASKS.clear();
    }

    public static boolean isEmpty() {
        return MASKS.isEmpty();
    }

    /** The fluid block held by the cell (for water: the still water), or null. Any thread. */
    public static Block fluidBlockAt(int x, int y, int z) {
        if (MASKS.isEmpty()) {
            return null;
        }
        ChunkMask mask = MASKS.get(key(x >> 4, z >> 4));
        return mask == null ? null : FluidKeys.block(mask.get(x, y, z));
    }
}
