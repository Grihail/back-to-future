package com.futureold.worldgen.core.registries;

import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.levelgen.blockpredicates.BlockPredicateType;
import com.futureold.worldgen.world.level.levelgen.feature.Feature;
import com.futureold.worldgen.world.level.levelgen.feature.FeatureTypes;
import com.futureold.worldgen.world.level.levelgen.feature.featuresize.FeatureSizeType;
import com.futureold.worldgen.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import com.futureold.worldgen.world.level.levelgen.feature.rootplacers.RootPlacerType;
import com.futureold.worldgen.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import com.futureold.worldgen.world.level.levelgen.feature.stateproviders.BlockStateProviderTypes;
import com.futureold.worldgen.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import com.futureold.worldgen.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;
import com.futureold.worldgen.world.level.levelgen.placement.PlacementModifier;
import com.futureold.worldgen.world.level.levelgen.placement.PlacementModifierTypes;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.RuleTest;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.RuleTestTypes;

import java.util.ArrayList;
import java.util.List;

import com.futureold.worldgen.core.Registry;
import com.futureold.worldgen.core.WritableRegistry;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.serialization.MapCodec;
import com.futureold.worldgen.util.valueproviders.FloatProvider;
import com.futureold.worldgen.util.valueproviders.FloatProviders;
import com.futureold.worldgen.util.valueproviders.IntProvider;
import com.futureold.worldgen.util.valueproviders.IntProviders;
import com.futureold.worldgen.world.level.biome.BiomeSource;
import com.futureold.worldgen.world.level.levelgen.carver.WorldCarver;
import com.futureold.worldgen.world.level.levelgen.carver.WorldCarverTypes;
import com.futureold.worldgen.world.level.levelgen.heightproviders.HeightProviderType;
import com.futureold.worldgen.world.level.biome.BiomeSources;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.material.Fluid;
import com.futureold.worldgen.world.level.material.Fluids;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityFunction;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityFunctions;
import com.futureold.worldgen.world.level.levelgen.material.MaterialRules;
import com.futureold.worldgen.world.level.levelgen.material.condition.MaterialCondition;
import com.futureold.worldgen.world.level.levelgen.material.rule.MaterialRule;

/** Shim of 26.3's BuiltInRegistries, filled by the same bootstrap code; unknown ids fall back with a warning. */
public final class BuiltInRegistries {

    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("futureold");
    private static final List<Runnable> LOADERS = new ArrayList<>();
    /** 26.3's registerDefaultedWithIntrusiveHolders: filled by Fluids and Blocks; an id not among them is the default. */
    public static final Registry<Fluid> FLUID = registerDefaulted(Registries.FLUID, staticFieldBootstrap(() -> Fluids.EMPTY), () -> Fluids.EMPTY);
    public static final Registry<Block> BLOCK = registerDefaulted(Registries.BLOCK, staticFieldBootstrap(() -> Blocks.AIR), () -> Blocks.AIR);
    public static final Registry<MapCodec<? extends MaterialCondition>> MATERIAL_CONDITION_TYPE = registerSimple(
        Registries.MATERIAL_CONDITION_TYPE, MaterialRules::bootstrapConditions
    );
    public static final Registry<MapCodec<? extends MaterialRule>> MATERIAL_RULE_TYPE = registerSimple(
        Registries.MATERIAL_RULE_TYPE, MaterialRules::bootstrapRules
    );
    public static final Registry<MapCodec<? extends DensityFunction>> DENSITY_FUNCTION_TYPE = registerSimple(
        Registries.DENSITY_FUNCTION_TYPE, DensityFunctions::bootstrap
    );

    public static final Registry<MapCodec<? extends BiomeSource>> BIOME_SOURCE = registerSimple(Registries.BIOME_SOURCE, BiomeSources::bootstrap);

    public static final Registry<MapCodec<? extends FloatProvider>> FLOAT_PROVIDER_TYPE = registerSimple(
        Registries.FLOAT_PROVIDER_TYPE, FloatProviders::bootstrap
    );
    public static final Registry<MapCodec<? extends IntProvider>> INT_PROVIDER_TYPE = registerSimple(Registries.INT_PROVIDER_TYPE, IntProviders::bootstrap);
    public static final Registry<HeightProviderType<?>> HEIGHT_PROVIDER_TYPE = registerSimple(
        Registries.HEIGHT_PROVIDER_TYPE, staticFieldBootstrap(() -> HeightProviderType.CONSTANT)
    );
    public static final Registry<MapCodec<? extends RuleTest>> RULE_TEST_TYPE = registerSimple(Registries.RULE_TEST_TYPE, RuleTestTypes::bootstrap);
    public static final Registry<BlockPredicateType<?>> BLOCK_PREDICATE_TYPE = registerSimple(Registries.BLOCK_PREDICATE_TYPE, staticFieldBootstrap(() -> BlockPredicateType.NOT));
    public static final Registry<MapCodec<? extends WorldCarver>> CARVER_TYPE = registerSimple(Registries.CARVER_TYPE, WorldCarverTypes::bootstrap);
    public static final Registry<MapCodec<? extends Feature>> FEATURE_TYPE = registerSimple(Registries.FEATURE_TYPE, FeatureTypes::bootstrap);
    public static final Registry<MapCodec<? extends PlacementModifier>> PLACEMENT_MODIFIER_TYPE = registerSimple(
        Registries.PLACEMENT_MODIFIER_TYPE, PlacementModifierTypes::bootstrap
    );
    public static final Registry<MapCodec<? extends BlockStateProvider>> BLOCK_STATE_PROVIDER_TYPE = registerSimple(
        Registries.BLOCK_STATE_PROVIDER_TYPE, BlockStateProviderTypes::bootstrap
    );
    public static final Registry<FoliagePlacerType<?>> FOLIAGE_PLACER_TYPE = registerSimple(
        Registries.FOLIAGE_PLACER_TYPE, staticFieldBootstrap(() -> FoliagePlacerType.BLOB_FOLIAGE_PLACER)
    );
    public static final Registry<TrunkPlacerType<?>> TRUNK_PLACER_TYPE = registerSimple(
        Registries.TRUNK_PLACER_TYPE, staticFieldBootstrap(() -> TrunkPlacerType.STRAIGHT_TRUNK_PLACER)
    );
    public static final Registry<RootPlacerType<?>> ROOT_PLACER_TYPE = registerSimple(Registries.ROOT_PLACER_TYPE, staticFieldBootstrap(() -> RootPlacerType.MANGROVE_ROOT_PLACER));
    public static final Registry<TreeDecoratorType<?>> TREE_DECORATOR_TYPE = registerSimple(Registries.TREE_DECORATOR_TYPE, staticFieldBootstrap(() -> TreeDecoratorType.LEAVE_VINE));
    public static final Registry<FeatureSizeType<?>> FEATURE_SIZE_TYPE = registerSimple(
        Registries.FEATURE_SIZE_TYPE, staticFieldBootstrap(() -> FeatureSizeType.TWO_LAYERS_FEATURE_SIZE)
    );
    public static final Registry<MapCodec<? extends com.futureold.worldgen.world.level.levelgen.structure.placement.StructurePlacement>> STRUCTURE_PLACEMENT = registerSimple(
        Registries.STRUCTURE_PLACEMENT, com.futureold.worldgen.world.level.levelgen.structure.placement.StructurePlacements::bootstrap
    );
    public static final Registry<com.futureold.worldgen.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPE = registerSimple(
        Registries.STRUCTURE_TYPE, staticFieldBootstrap(() -> com.futureold.worldgen.world.level.levelgen.structure.StructureType.JIGSAW)
    );
    public static final Registry<com.futureold.worldgen.world.level.levelgen.structure.templatesystem.rule.blockentity.RuleBlockEntityModifierType<?>> RULE_BLOCK_ENTITY_MODIFIER = registerSimple(
        Registries.RULE_BLOCK_ENTITY_MODIFIER, staticFieldBootstrap(() -> com.futureold.worldgen.world.level.levelgen.structure.templatesystem.rule.blockentity.RuleBlockEntityModifierType.PASSTHROUGH)
    );
    public static final Registry<com.futureold.worldgen.world.level.levelgen.structure.templatesystem.PosRuleTestType<?>> POS_RULE_TEST = registerSimple(
        Registries.POS_RULE_TEST, staticFieldBootstrap(() -> com.futureold.worldgen.world.level.levelgen.structure.templatesystem.PosRuleTestType.ALWAYS_TRUE_TEST)
    );
    public static final Registry<MapCodec<? extends com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureProcessor>> STRUCTURE_PROCESSOR = registerSimple(
        Registries.STRUCTURE_PROCESSOR, com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureProcessorTypes::bootstrap
    );
    public static final Registry<com.futureold.worldgen.world.level.levelgen.structure.pools.StructurePoolElementType<?>> STRUCTURE_POOL_ELEMENT = registerSimple(
        Registries.STRUCTURE_POOL_ELEMENT, staticFieldBootstrap(() -> com.futureold.worldgen.world.level.levelgen.structure.pools.StructurePoolElementType.EMPTY)
    );
    public static final Registry<MapCodec<? extends com.futureold.worldgen.world.level.levelgen.structure.pools.alias.PoolAliasBinding>> POOL_ALIAS_BINDING_TYPE = registerSimple(
        Registries.POOL_ALIAS_BINDING, com.futureold.worldgen.world.level.levelgen.structure.pools.alias.PoolAliasBindings::bootstrap
    );

    static {
        // as 26.3's Bootstrap: the registries are filled once all of them exist (their entries' classes name them)
        LOADERS.forEach(Runnable::run);
    }

    private BuiltInRegistries() {}

    /** As 26.3's Bootstrap.bootStrap: the built-in registries first, before any class whose codec names them. */
    public static void bootstrap() {}

    private static <T> Registry<T> registerDefaulted(
        final ResourceKey<? extends Registry<T>> name, final RegistryBootstrap<T> loader, final java.util.function.Supplier<T> defaultValue
    ) {
        WritableRegistry<T> registry = new WritableRegistry<>(name, id -> {
            LOGGER.warn("No {} {} in the port: {} instead", name.identifier().getPath(), id, defaultValue.get());
            return defaultValue.get();
        });
        LOADERS.add(() -> loader.run(registry));
        return registry;
    }

    private static <T> Registry<T> registerSimple(final ResourceKey<? extends Registry<T>> name, final RegistryBootstrap<T> loader) {
        WritableRegistry<T> registry = new WritableRegistry<>(name, null);
        LOADERS.add(() -> loader.run(registry));
        return registry;
    }

    /** As 26.4's BuiltinRegistryBuilder.staticFieldBootstrap: the class of the field is loaded, which registers. */
    private static <T> RegistryBootstrap<T> staticFieldBootstrap(final java.util.function.Supplier<?> field) {
        return registry -> field.get();
    }

    @FunctionalInterface
    interface RegistryBootstrap<T> {

        void run(WritableRegistry<T> registry);
    }
}
