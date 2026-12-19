package com.futureold;

import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * An unloaded world is emptied: its chunks, entities, tile entities and pending ticks go. 1.7.10 forgets a world by
 * dropping it, so any static or singleton anywhere (any mod's) that still holds the world, one of its entities or tiles
 * kept all of it: every exit to the menu left a whole server of chunks behind, until the heap filled and the game froze
 * on full collections. Mods fix such holders one by one (Hodgepodge has dozens); this makes whatever is left hold an
 * empty shell instead. Server worlds — after they are saved, flushed and out of DimensionManager
 * ({@code MixinDimensionManagerHollow}: dimension unload and server stop); client worlds — when Minecraft.loadWorld
 * has replaced them ({@code MixinMinecraftHollow}). Each part is emptied by a mixin on its class.
 */
public final class WorldHollow {

    private static final Logger LOG = LogManager.getLogger("futureold-memory");

    /** A part of a world that empties itself: World, ChunkProviderServer, ChunkProviderClient, EntityTracker. */
    public interface Part {

        /** Returns how many objects (chunks or entities) it let go. */
        int futureold$hollow();
    }

    /** WorldServer's own collections (pending ticks, entity ids, tracker). */
    public interface Server {

        void futureold$hollowServer();
    }

    /** WorldClient's own collections (entities, spawn queue). */
    public interface Client {

        void futureold$hollowClient();
    }

    private WorldHollow() {}

    public static void hollow(World world) {
        if (world == null) {
            return;
        }
        // Each part on its own: another mod's replacement of one collection that cannot be cleared spares only that one.
        int chunks = 0;
        int entities = 0;
        try {
            if (world.getChunkProvider() instanceof Part provider) {
                chunks = provider.futureold$hollow();
            }
        } catch (Throwable e) {
            LOG.warn("Could not empty the chunks of an unloaded world", e);
        }
        try {
            if (world instanceof Server server) {
                server.futureold$hollowServer();
            }
            if (world instanceof Client client) {
                client.futureold$hollowClient();
            }
        } catch (Throwable e) {
            LOG.warn("Could not empty the ticks and entity maps of an unloaded world", e);
        }
        try {
            entities = ((Part) world).futureold$hollow();
        } catch (Throwable e) {
            LOG.warn("Could not empty the entity lists of an unloaded world", e);
        }
        LOG.info(
            "Emptied unloaded {} world of dimension {}: {} chunks, {} entities",
            world instanceof WorldServer ? "server" : "client",
            world.provider == null ? "?" : world.provider.dimensionId,
            chunks,
            entities);
    }
}
