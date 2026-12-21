package com.futureold.worldgen.core.registries;

import com.futureold.worldgen.world.level.levelgen.blockpredicates.BlockPredicateType;
import com.futureold.worldgen.world.level.levelgen.feature.Feature;
import com.futureold.worldgen.world.level.levelgen.feature.featuresize.FeatureSizeType;
import com.futureold.worldgen.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import com.futureold.worldgen.world.level.levelgen.feature.rootplacers.RootPlacerType;
import com.futureold.worldgen.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import com.futureold.worldgen.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import com.futureold.worldgen.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;
import com.futureold.worldgen.world.level.levelgen.placement.PlacedFeature;
import com.futureold.worldgen.world.level.levelgen.placement.PlacementModifier;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.RuleTest;

import com.futureold.worldgen.core.Registry;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.serialization.MapCodec;
import com.futureold.worldgen.util.valueproviders.FloatProvider;
import com.futureold.worldgen.util.valueproviders.IntProvider;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.levelgen.carver.WorldCarver;
import com.futureold.worldgen.world.level.levelgen.heightproviders.HeightProviderType;
import com.futureold.worldgen.world.level.biome.BiomeSource;
import com.futureold.worldgen.world.level.biome.MultiNoiseBiomeSourceParameterList;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.material.Fluid;
import com.futureold.worldgen.world.level.levelgen.NoiseGeneratorSettings;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityFunction;
import com.futureold.worldgen.world.level.levelgen.material.condition.MaterialCondition;
import com.futureold.worldgen.world.level.levelgen.material.rule.MaterialRule;
import com.futureold.worldgen.world.level.levelgen.synth.NormalNoise;

/** Shim of 26.3's Registries: the registry keys the ported classes need. */
public final class Registries {

    public static final Identifier ROOT_REGISTRY_NAME = Identifier.withDefaultNamespace("root");
    public static final ResourceKey<Registry<Block>> BLOCK = createRegistryKey("block");
    public static final ResourceKey<Registry<Fluid>> FLUID = createRegistryKey("fluid");
    public static final ResourceKey<Registry<BlockPredicateType<?>>> BLOCK_PREDICATE_TYPE = createRegistryKey("block_predicate_type");
    public static final ResourceKey<Registry<MapCodec<? extends BlockStateProvider>>> BLOCK_STATE_PROVIDER_TYPE = createRegistryKey(
        "worldgen/block_state_provider_type"
    );
    public static final ResourceKey<Registry<FeatureSizeType<?>>> FEATURE_SIZE_TYPE = createRegistryKey("worldgen/feature_size_type");
    public static final ResourceKey<Registry<MapCodec<? extends Feature>>> FEATURE_TYPE = createRegistryKey("worldgen/feature_type");
    public static final ResourceKey<Registry<FoliagePlacerType<?>>> FOLIAGE_PLACER_TYPE = createRegistryKey("worldgen/foliage_placer_type");
    public static final ResourceKey<Registry<MapCodec<? extends PlacementModifier>>> PLACEMENT_MODIFIER_TYPE = createRegistryKey(
        "worldgen/placement_modifier_type"
    );
    public static final ResourceKey<Registry<RootPlacerType<?>>> ROOT_PLACER_TYPE = createRegistryKey("worldgen/root_placer_type");
    public static final ResourceKey<Registry<MapCodec<? extends RuleTest>>> RULE_TEST_TYPE = createRegistryKey("rule_test_type");
    public static final ResourceKey<Registry<TreeDecoratorType<?>>> TREE_DECORATOR_TYPE = createRegistryKey("worldgen/tree_decorator_type");
    public static final ResourceKey<Registry<TrunkPlacerType<?>>> TRUNK_PLACER_TYPE = createRegistryKey("worldgen/trunk_placer_type");
    public static final ResourceKey<Registry<BlockStateProvider>> BLOCK_STATE_PROVIDER = createRegistryKey("worldgen/block_state_provider");
    public static final ResourceKey<Registry<Feature>> FEATURE = createRegistryKey("worldgen/feature");
    public static final ResourceKey<Registry<PlacedFeature>> PLACED_FEATURE = createRegistryKey("worldgen/placed_feature");

    public static final ResourceKey<Registry<MapCodec<? extends DensityFunction>>> DENSITY_FUNCTION_TYPE = createRegistryKey("worldgen/density_function_type");
    public static final ResourceKey<Registry<MapCodec<? extends MaterialCondition>>> MATERIAL_CONDITION_TYPE = createRegistryKey(
        "worldgen/material_condition_type"
    );
    public static final ResourceKey<Registry<MapCodec<? extends MaterialRule>>> MATERIAL_RULE_TYPE = createRegistryKey("worldgen/material_rule_type");
    public static final ResourceKey<Registry<Biome>> BIOME = createRegistryKey("worldgen/biome");
    public static final ResourceKey<Registry<DensityFunction>> DENSITY_FUNCTION = createRegistryKey("worldgen/density_function");
    public static final ResourceKey<Registry<MaterialCondition>> MATERIAL_CONDITION = createRegistryKey("worldgen/material_condition");
    public static final ResourceKey<Registry<MaterialRule>> MATERIAL_RULE = createRegistryKey("worldgen/material_rule");
    public static final ResourceKey<Registry<NoiseGeneratorSettings>> NOISE_SETTINGS = createRegistryKey("worldgen/noise_settings");
    public static final ResourceKey<Registry<NormalNoise>> NOISE = createRegistryKey("worldgen/noise");
    public static final ResourceKey<Registry<MultiNoiseBiomeSourceParameterList>> MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST = createRegistryKey(
        "worldgen/multi_noise_biome_source_parameter_list"
    );
    public static final ResourceKey<Registry<MapCodec<? extends BiomeSource>>> BIOME_SOURCE = createRegistryKey("worldgen/biome_source");

    public static final ResourceKey<Registry<MapCodec<? extends WorldCarver>>> CARVER_TYPE = createRegistryKey("worldgen/carver_type");
    public static final ResourceKey<Registry<MapCodec<? extends FloatProvider>>> FLOAT_PROVIDER_TYPE = createRegistryKey("float_provider_type");
    public static final ResourceKey<Registry<HeightProviderType<?>>> HEIGHT_PROVIDER_TYPE = createRegistryKey("height_provider_type");
    public static final ResourceKey<Registry<MapCodec<? extends IntProvider>>> INT_PROVIDER_TYPE = createRegistryKey("int_provider_type");
    public static final ResourceKey<Registry<WorldCarver>> CARVER = createRegistryKey("worldgen/carver");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.pieces.StructurePieceType>> STRUCTURE_PIECE = createRegistryKey("worldgen/structure_piece");
    public static final ResourceKey<Registry<MapCodec<? extends com.futureold.worldgen.world.level.levelgen.structure.placement.StructurePlacement>>> STRUCTURE_PLACEMENT = createRegistryKey("worldgen/structure_placement");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.StructureType<?>>> STRUCTURE_TYPE = createRegistryKey("worldgen/structure_type");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.StructureSet>> STRUCTURE_SET = createRegistryKey("worldgen/structure_set");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.Structure>> STRUCTURE = createRegistryKey("worldgen/structure");
    public static final ResourceKey<Registry<MapCodec<? extends com.futureold.worldgen.world.level.levelgen.structure.pools.alias.PoolAliasBinding>>> POOL_ALIAS_BINDING = createRegistryKey("worldgen/pool_alias_binding");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.templatesystem.PosRuleTestType<?>>> POS_RULE_TEST = createRegistryKey("pos_rule_test");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.templatesystem.rule.blockentity.RuleBlockEntityModifierType<?>>> RULE_BLOCK_ENTITY_MODIFIER = createRegistryKey("rule_block_entity_modifier");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.pools.StructurePoolElementType<?>>> STRUCTURE_POOL_ELEMENT = createRegistryKey("worldgen/structure_pool_element");
    public static final ResourceKey<Registry<MapCodec<? extends com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureProcessor>>> STRUCTURE_PROCESSOR = createRegistryKey("worldgen/structure_processor");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureProcessorList>> PROCESSOR_LIST = createRegistryKey("worldgen/processor_list");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.levelgen.structure.pools.StructureTemplatePool>> TEMPLATE_POOL = createRegistryKey("worldgen/template_pool");
    public static final ResourceKey<Registry<com.futureold.worldgen.world.level.storage.loot.LootTable>> LOOT_TABLE = createRegistryKey("loot_table");

    private Registries() {}

    private static <T> ResourceKey<Registry<T>> createRegistryKey(final String name) {
        return ResourceKey.createRegistryKey(Identifier.withDefaultNamespace(name));
    }
}
