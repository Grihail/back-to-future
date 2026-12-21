package com.futureold.waterlog.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import com.futureold.waterlog.MsgCell;
import com.futureold.waterlog.MsgChunk;
import com.futureold.waterlog.WaterlogState;
import com.futureold.waterlog.data.ChunkMask;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Client waterlogging: stores received cells in ClientIndex and redraws them. */
public final class WaterlogClient {

    private static Chunk loadedChunk(WorldClient world, int cx, int cz) {
        return world == null ? null : WaterlogState.loadedChunk(world, cx << 4, cz << 4);
    }

    public static void applyChunk(MsgChunk message) {
        WorldClient world = Minecraft.getMinecraft().theWorld;
        if (loadedChunk(world, message.chunkX, message.chunkZ) == null) {
            return;
        }
        ChunkMask mask = message.mask;
        ClientIndex.put(message.chunkX, message.chunkZ, mask);
        int x = message.chunkX << 4;
        int z = message.chunkZ << 4;
        mask.forEachSection(
            sy -> world.markBlockRangeForRenderUpdate(x - 1, (sy << 4) - 1, z - 1, x + 16, (sy << 4) + 16, z + 16));
    }

    public static void applyCell(MsgCell message) {
        WorldClient world = Minecraft.getMinecraft().theWorld;
        if (loadedChunk(world, message.x >> 4, message.z >> 4) == null) {
            return;
        }
        ChunkMask mask = ClientIndex.get(message.x >> 4, message.z >> 4, message.key >= 0);
        if (mask != null && mask.set(message.x, message.y, message.z, message.key)) {
            refresh(world, message.x, message.y, message.z);
        }
    }

    public static void refresh(World world, int x, int y, int z) {
        world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (event.world.isRemote) {
            Chunk chunk = event.getChunk();
            ClientIndex.remove(chunk.xPosition, chunk.zPosition);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world.isRemote) {
            ClientIndex.clear();
        }
    }
}
