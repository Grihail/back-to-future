package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.MapGenBase;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.ChunkProviderEvent;
import net.minecraftforge.event.terraingen.InitMapGenEvent;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.futureold.compat.Height;

/**
 * The terrain step of 1.7.10's generators for other mods (docs/world-compat.md): ChunkProviderGenerate and
 * ChunkProviderHell hand a chunk's blocks, as an array of 0…255, to {@code ReplaceBiomeBlocks} and then to their cave
 * and ravine generators, which mods replace or wrap through {@code InitMapGenEvent} (NTM's oil, bedrock oil and craters:
 * a MapGenBase after the caves). The 26.3 terrain has neither step: the chunk made, here its blocks of y 0…255 of the
 * world (for other mods the world starts at 0: compat/Height.shift) go to the event and to the generators mods gave in
 * place of the vanilla ones, which carve nothing, and the blocks they changed are written into the chunk. Server thread,
 * the chunk not in the world yet (ChunkProvider26.assembled).
 */
final class ModdedMapGens {

    /** The vanilla generator handed to InitMapGenEvent: 26.3 made the caves and ravines already. */
    private static final class None extends MapGenBase {

        @Override
        public void func_151539_a(IChunkProvider provider, World world, int cx, int cz, Block[] blocks) {}
    }

    private static final int HEIGHT = 256;

    private final World world;
    private final IChunkProvider provider;
    private final MapGenBase[] gens;

    private ModdedMapGens(World world, IChunkProvider provider, MapGenBase[] gens) {
        this.world = world;
        this.provider = provider;
        this.gens = gens;
    }

    /** A dimension's generators of other mods, asked for as ChunkProviderGenerate's and ChunkProviderHell's are. */
    static ModdedMapGens of(World world, IChunkProvider provider, Terrain26.Dimension dimension) {
        if (world == null || world.isRemote) {
            return null;
        }
        InitMapGenEvent.EventType[] types = switch (dimension) {
            case OVERWORLD -> new InitMapGenEvent.EventType[] { InitMapGenEvent.EventType.CAVE, InitMapGenEvent.EventType.RAVINE };
            case NETHER -> new InitMapGenEvent.EventType[] { InitMapGenEvent.EventType.NETHER_CAVE };
            default -> new InitMapGenEvent.EventType[0];
        };
        List<MapGenBase> gens = new ArrayList<>();
        for (InitMapGenEvent.EventType type : types) {
            MapGenBase none = new None();
            MapGenBase gen = TerrainGen.getModdedMapGen(none, type);
            if (gen != null && gen != none) {
                gens.add(gen);
            }
        }
        return new ModdedMapGens(world, provider, gens.toArray(new MapGenBase[0]));
    }

    /** The step for a chunk made; true when a mod changed a block. */
    boolean apply(Chunk chunk) {
        int cx = chunk.xPosition, cz = chunk.zPosition;
        Block[] blocks = new Block[16 * 16 * HEIGHT];
        byte[] metas = new byte[blocks.length];
        int bottom = Math.max(0, Height.minY(world)), top = Math.min(HEIGHT - 1, Height.maxY(world));
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int column = (x * 16 + z) * HEIGHT;
                for (int y = bottom; y <= top; y++) {
                    Block block = chunk.getBlock(x, y, z);
                    if (block != Blocks.air) {
                        blocks[column + y] = block;
                        metas[column + y] = (byte) chunk.getBlockMetadata(x, y, z);
                    }
                }
            }
        }
        Block[] before = blocks.clone();
        byte[] metasBefore = metas.clone();
        BiomeGenBase[] biomes = world.getWorldChunkManager().loadBlockGeneratorData(null, cx * 16, cz * 16, 16, 16);
        // its result is ignored: the surface of 26.3 is made already
        MinecraftForge.EVENT_BUS.post(new ChunkProviderEvent.ReplaceBiomeBlocks(provider, cx, cz, blocks, metas, biomes, world));
        for (MapGenBase gen : gens) {
            gen.func_151539_a(provider, world, cx, cz, blocks);
        }
        boolean changed = false;
        boolean sky = !world.provider.hasNoSky;
        int minY = Height.minY(world);
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == before[i] && metas[i] == metasBefore[i]) {
                continue;
            }
            int y = i % HEIGHT, x = i / HEIGHT / 16, z = i / HEIGHT % 16;
            int index = y - minY >> 4;
            if (y < bottom || y > top || index < 0 || index >= sections.length) {
                continue;
            }
            Block block = blocks[i] == null ? Blocks.air : blocks[i];
            ExtendedBlockStorage section = sections[index];
            if (section == null) {
                if (block == Blocks.air) {
                    continue;
                }
                section = sections[index] = new ExtendedBlockStorage(y >> 4 << 4, sky);
            }
            section.func_150818_a(x, y & 15, z, block);
            section.setExtBlockMetadata(x, y & 15, z, metas[i] & 15);
            changed = true;
        }
        return changed;
    }
}
