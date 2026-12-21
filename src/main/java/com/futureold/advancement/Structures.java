package com.futureold.advancement;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderGenerate;
import net.minecraft.world.gen.ChunkProviderHell;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.gen.structure.MapGenStructure;

import com.futureold.mixins.early.AccessorChunkProviderGenerate;

/** Structures at a place: 1.7.10's found by their pieces, other mods' via register, 26.3 world's via Locate26. */
public final class Structures {

    /** Whether a structure is at a block of a world. */
    public interface Finder {

        boolean isAt(World world, int x, int y, int z);
    }

    private static final Map<String, Finder> FINDERS = new ConcurrentHashMap<>();

    static {
        register("fortress", (w, x, y, z) -> {
            IChunkProvider g = generator(w);
            return g instanceof ChunkProviderHell && has(((ChunkProviderHell) g).genNetherBridge, x, y, z);
        });
        register("stronghold", (w, x, y, z) -> {
            IChunkProvider g = generator(w);
            return g instanceof ChunkProviderGenerate
                && has(((AccessorChunkProviderGenerate) g).futureold$stronghold(), x, y, z);
        });
    }

    private Structures() {}

    /** Tells of a structure of 26.3's name (fortress, bastion_remnant, end_city...); a later one is asked first. */
    public static void register(String name, Finder finder) {
        Finder before = FINDERS.get(name);
        FINDERS.put(name, before == null ? finder : (w, x, y, z) -> finder.isAt(w, x, y, z) || before.isAt(w, x, y, z));
    }

    /** Whether any of these structures is at the block (server). */
    public static boolean at(World world, int x, int y, int z, List<String> names) {
        if (!(world instanceof WorldServer)) {
            return false;
        }
        for (String n : names) {
            Finder f = FINDERS.get(n);
            if (f != null && f.isAt(world, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private static IChunkProvider generator(World w) {
        ChunkProviderServer s = ((WorldServer) w).theChunkProviderServer;
        return s == null ? null : s.currentChunkProvider;
    }

    private static boolean has(MapGenStructure gen, int x, int y, int z) {
        return gen != null && gen.hasStructureAt(x, y, z);
    }
}
