package com.futureold.worldgen.platform;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.futureold.worldgen.core.Registry;
import com.futureold.worldgen.core.registries.BuiltInRegistries;
import com.futureold.worldgen.core.registries.Registries;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.biome.MultiNoiseBiomeSourceParameterList;
import com.futureold.worldgen.world.level.levelgen.NoiseGeneratorSettings;
import com.futureold.worldgen.world.level.levelgen.carver.WorldCarver;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityFunctions;
import com.futureold.worldgen.world.level.levelgen.material.condition.MaterialCondition;
import com.futureold.worldgen.world.level.levelgen.material.rule.MaterialRule;
import com.futureold.worldgen.world.level.levelgen.synth.NormalNoise;

/** 26.3 worldgen registries by key, data-driven and built-in. */
public final class WorldgenRegistries {

    private static final Map<ResourceKey<?>, Supplier<Registry<?>>> FACTORIES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<?>, Registry<?>> REGISTRIES = new ConcurrentHashMap<>();

    static {
        BuiltInRegistries.bootstrap();
        // RegistryDataLoader.WORLDGEN_REGISTRIES (the ones the port reads so far)
        FACTORIES.put(Registries.NOISE_SETTINGS, () -> Registry.data(Registries.NOISE_SETTINGS, NoiseGeneratorSettings.DIRECT_CODEC));
        FACTORIES.put(Registries.NOISE, () -> Registry.data(Registries.NOISE, NormalNoise.DIRECT_CODEC));
        FACTORIES.put(Registries.DENSITY_FUNCTION, () -> Registry.data(Registries.DENSITY_FUNCTION, DensityFunctions.DIRECT_CODEC));
        FACTORIES.put(Registries.MATERIAL_RULE, () -> Registry.data(Registries.MATERIAL_RULE, MaterialRule.DIRECT_CODEC));
        FACTORIES.put(Registries.MATERIAL_CONDITION, () -> Registry.data(Registries.MATERIAL_CONDITION, MaterialCondition.DIRECT_CODEC));
        FACTORIES.put(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST,
            () -> Registry.data(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST, MultiNoiseBiomeSourceParameterList.DIRECT_CODEC));
        FACTORIES.put(Registries.CARVER, () -> Registry.data(Registries.CARVER, WorldCarver.DIRECT_CODEC));
        FACTORIES.put(Registries.FEATURE, () -> Registry.data(Registries.FEATURE, com.futureold.worldgen.world.level.levelgen.feature.Feature.DIRECT_CODEC));
        FACTORIES.put(Registries.PLACED_FEATURE,
            () -> Registry.data(Registries.PLACED_FEATURE, com.futureold.worldgen.world.level.levelgen.placement.PlacedFeature.DIRECT_CODEC));
        FACTORIES.put(Registries.BLOCK_STATE_PROVIDER, () -> Registry.data(Registries.BLOCK_STATE_PROVIDER,
            com.futureold.worldgen.world.level.levelgen.feature.stateproviders.BlockStateProvider.DIRECT_CODEC));
        // structures: an entry is read when asked (one of a structure type not ported yet fails to decode)
        FACTORIES.put(Registries.STRUCTURE, () -> Registry.data(Registries.STRUCTURE, com.futureold.worldgen.world.level.levelgen.structure.Structure.DIRECT_CODEC));
        FACTORIES.put(Registries.STRUCTURE_SET,
            () -> Registry.data(Registries.STRUCTURE_SET, com.futureold.worldgen.world.level.levelgen.structure.StructureSet.DIRECT_CODEC));
        // jigsaw structures: template pools and the processor lists of their elements
        FACTORIES.put(Registries.TEMPLATE_POOL, () -> Registry.data(Registries.TEMPLATE_POOL,
            com.futureold.worldgen.world.level.levelgen.structure.pools.StructureTemplatePool.DIRECT_CODEC));
        FACTORIES.put(Registries.PROCESSOR_LIST, () -> Registry.data(Registries.PROCESSOR_LIST,
            com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureProcessorType.DIRECT_CODEC));
        // built in
        FACTORIES.put(Registries.BLOCK, () -> BuiltInRegistries.BLOCK);
        FACTORIES.put(Registries.FLUID, () -> BuiltInRegistries.FLUID);
        FACTORIES.put(Registries.BIOME, () -> Registry.data(Registries.BIOME, Biome.DIRECT_CODEC));
    }

    private WorldgenRegistries() {}

    @SuppressWarnings("unchecked")
    public static <T> Registry<T> registry(ResourceKey<? extends Registry<T>> key) {
        Registry<?> r = REGISTRIES.get(key);
        if (r == null) {
            synchronized (REGISTRIES) {
                r = REGISTRIES.get(key);
                if (r == null) {
                    Supplier<Registry<?>> f = FACTORIES.get(key);
                    if (f == null) {
                        throw new IllegalStateException("No registry " + key + " in the port (platform/WorldgenRegistries)");
                    }
                    r = f.get();
                    REGISTRIES.put(key, r);
                }
            }
        }
        return (Registry<T>) r;
    }
}
