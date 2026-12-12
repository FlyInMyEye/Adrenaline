package net.fly.adrenaline.optimization;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.platform.BuildTarget;

public final class OptimizationRegistry {

    public static final OptimizationRegistry WORLDGEN = create();
    private final Map<Optimization, Definition> definitions;

    public OptimizationRegistry(Collection<Definition> definitions) {
        EnumMap<Optimization, Definition> entries = new EnumMap<>(Optimization.class);
        for (Definition definition : definitions) {
            if (entries.putIfAbsent(definition.optimization(), definition) != null) {
                throw new IllegalArgumentException("Duplicate optimization: " + definition.optimization());
            }
        }
        this.definitions = Collections.unmodifiableMap(entries);
    }

    public Collection<Definition> definitions() {
        return this.definitions.values();
    }

    public CompiledOptimizations compile(BuildTarget target) {
        return new CompiledOptimizations(target, this.definitions.values());
    }

    private static OptimizationRegistry create() {
        TargetSelector existing = TargetSelector.targets(
            BuildTarget.of("1.20.1", "fabric"), BuildTarget.of("1.20.1", "forge"),
            BuildTarget.of("1.21.1", "fabric"), BuildTarget.of("1.21.1", "forge"), BuildTarget.of("1.21.1", "neoforge")
        );
        TargetSelector legacy120 = existing.and(TargetSelector.versions("1.20.1"));
        TargetSelector legacy121 = existing.and(TargetSelector.versions("1.21.1"));
        OptimizationRegistry registry = new OptimizationRegistry(List.of(
            new Definition(Optimization.TERRAIN_FILL, implementation(existing, "MixinNoiseBasedChunkGenerator")),
            new Definition(Optimization.SECTION_TERRAIN, implementation(existing, "MixinNoiseBasedChunkGenerator")),
            new Definition(Optimization.NOISE_SLICES,
                implementation(legacy120, "MixinNoiseChunk"),
                implementation(legacy121, "MixinNoiseChunkCells")),
            new Definition(Optimization.CELL_CACHE,
                implementation(legacy120, "MixinNoiseChunk"),
                implementation(legacy121, "MixinNoiseChunkCells")),
            new Definition(Optimization.INTERPOLATION,
                implementation(legacy120, "MixinNoiseChunk"),
                implementation(legacy121, "MixinNoiseChunkCells")),
            new Definition(Optimization.CELL_INTERPOLATION, implementation(existing, "MixinNoiseInterpolator")),
            new Definition(Optimization.PRELIMINARY_SURFACE,
                implementation(legacy120, "MixinNoiseChunk"),
                implementation(legacy121, "MixinNoiseChunkPreliminarySurface")),
            new Definition(Optimization.DENSITY_MAPPING,
                implementation(legacy120, "MixinNoiseChunk", "MixinRandomStateMapping", "MixinRandomStateVisitor"),
                implementation(legacy121, "MixinNoiseChunkMapping", "MixinRandomStateMapping", "MixinRandomStateVisitor")),
            new Definition(Optimization.DENSITY_WRAPPERS,
                implementation(legacy120, "MixinNoiseChunk"),
                implementation(legacy121, "MixinNoiseChunkMapping")),
            new Definition(Optimization.DENSITY_SPLINES, implementation(existing, "MixinCubicSplineMultipoint", "MixinDensityFunctionsSpline", "MixinDensityFunctionsSplineCoordinate")),
            new Definition(Optimization.BIOME_CLIMATE,
                implementation(legacy120, "MixinNoiseChunk"),
                implementation(legacy121, "MixinNoiseChunkMapping")),
            new Definition(Optimization.BIOME_FIDDLE, implementation(existing, "MixinBiomeManager")),
            new Definition(Optimization.SURFACE_RULES, implementation(existing, "MixinSurfaceSystem")),
            new Definition(Optimization.SURFACE_CONTEXT, implementation(existing, "MixinSurfaceSystem")),
            new Definition(Optimization.SURFACE_COLUMN, implementation(existing, "MixinSurfaceSystem")),
            new Definition(Optimization.SURFACE_SPANS, implementation(existing, "MixinSurfaceSystem")),
            new Definition(Optimization.SURFACE_BIOMES, implementation(existing, "MixinSurfaceSystem", "levelgen.AdrenalineMixinSurfaceRulesContext")),
            new Definition(Optimization.SURFACE_DEPTH_NOISE, implementation(existing, "MixinSurfaceSystem")),
            new Definition(Optimization.SURFACE_BAND_NOISE, implementation(existing, "MixinSurfaceBandNoise")),
            new Definition(Optimization.NATIVE_PERLIN, implementation(existing, "MixinDensityFunctionsNoise", "MixinNoiseInterpolator", "MixinNormalNoise")),
            new Definition(Optimization.NATIVE_BLENDED_NOISE, implementation(existing, "MixinBlendedNoise")),
            new Definition(Optimization.NATIVE_SURFACE_RULES, implementation(existing, "MixinSurfaceSystem")),
            new Definition(Optimization.AQUIFER, implementation(existing, "MixinNoiseBasedAquifer")),
            new Definition(Optimization.BEARDIFIER, implementation(existing, "MixinBeardifier")),
            new Definition(Optimization.ORE_VEIN, implementation(existing, "MixinNoiseChunkOreVeinifier")),
            new Definition(Optimization.MATERIAL_RULE, implementation(existing, "MixinNoiseChunkOreVeinifier")),
            new Definition(Optimization.INITIAL_SPAWN, implementation(existing, "MixinMinecraftServer", "MixinServerOptimizationTakeoverDetector")),
            new Definition(Optimization.SPAWN_RADIUS,
                implementation(legacy120, "MixinMinecraftServer", "MixinMinecraftServerSpawnTicket"),
                implementation(legacy121, "MixinMinecraftServer")),
            new Definition(Optimization.SPAWN_WAIT, implementation(existing, "MixinMinecraftServer", "MixinServerOptimizationTakeoverDetector")),
            new Definition(Optimization.TERRAIN_LOADING,
                implementation(legacy120, "MixinReceivingLevelScreen"),
                implementation(legacy121, "MixinLevelLoadStatusManager", "MixinReceivingLevelScreen")),
            new Definition(Optimization.BACKGROUND_SAVE, implementation(existing, "MixinBackgroundWorldSave", "MixinClientOptimizationTakeoverDetector")),
            new Definition(Optimization.GENERATION_DISPATCH, implementation(existing, "MixinChunkMap", "MixinChunkTaskPriorityQueueSorter")),
            new Definition(Optimization.INLINE_GENERATION_TASKS, implementation(existing, "MixinNoiseBasedChunkGenerator")),
            new Definition(Optimization.REGION_SCANS, implementation(existing, "MixinIOWorker")),
            new Definition(Optimization.BIOME_CODEC, implementation(existing, "MixinChunkSerializer")),
            new Definition(Optimization.CHUNK_SERIALIZATION, implementation(existing, "MixinChunkSerializer")),
            new Definition(Optimization.PALETTE_PACKING, implementation(existing, "MixinPalettedContainerPacking")),
            new Definition(Optimization.HEIGHTMAP, implementation(existing, "MixinProtoChunkHeightmaps")),
            new Definition(Optimization.SHAPE_CACHE, implementation(existing, "MixinBlock")),
            new Definition(Optimization.FLAT_CACHE, implementation(existing, "MixinNoiseChunkFlatCacheAllocation")),
            new Definition(Optimization.BLENDING, implementation(existing, "MixinBlender")),
            new Definition(Optimization.FAST_LEGACY_RANDOM, implementation(existing, "MixinNoiseBasedChunkGeneratorRandom")),
            new Definition(Optimization.GEODE_FILTER, implementation(existing, "MixinGeodeFeature")),
            new Definition(Optimization.PALETTE_RESIZE, implementation(existing, "MixinPalettedContainerData")),
            new Definition(Optimization.ORE_TARGETS, implementation(existing, "MixinOreFeature")),
            new Definition(Optimization.FEATURE_PLACEMENT, implementation(existing, "MixinPlacedFeature")),
            new Definition(Optimization.LEAF_DISTANCE, implementation(existing, "MixinTreeFeature")),
            new Definition(Optimization.BIOME_SEARCH, implementation(existing, "MixinClimateParameterList", "MixinClimatePositionalSearch")),
            new Definition(Optimization.NATIVE_DENSITY,
                implementation(legacy120, "MixinNoiseChunk", "MixinNoiseChunkCacheAllInCell"),
                implementation(legacy121, "MixinNoiseChunkCells", "MixinNoiseChunkPreliminarySurface", "MixinNoiseChunkCacheAllInCell")),
            new Definition(Optimization.NATIVE_AQUIFER, implementation(existing, "MixinNoiseBasedAquifer")),
            new Definition(Optimization.NATIVE_SURFACE_NOISE, implementation(existing, "MixinSurfaceSystem", "MixinSurfaceBandNoise")),
            new Definition(Optimization.AQUIFER_STATUS_CACHE, implementation(existing, "MixinNoiseBasedAquifer"))
        ));
        EnumSet<Optimization> missing = EnumSet.allOf(Optimization.class);
        missing.removeAll(registry.definitions.keySet());
        if (!missing.isEmpty()) throw new IllegalStateException("Missing optimization definitions: " + missing);
        return registry;
    }

    private static Implementation implementation(TargetSelector targets, String... mixins) {
        return new Implementation(targets, Set.of(mixins));
    }

    public record Definition(Optimization optimization, List<Implementation> implementations) {
        public Definition {
            Objects.requireNonNull(optimization);
            implementations = List.copyOf(implementations);
        }

        public Definition(Optimization optimization, TargetSelector targets) {
            this(optimization, implementation(targets));
        }

        public Definition(Optimization optimization, Implementation... implementations) {
            this(optimization, List.of(implementations));
        }
    }

    public record Implementation(TargetSelector targets, Set<String> mixins) {
        public Implementation {
            Objects.requireNonNull(targets);
            mixins = Set.copyOf(mixins);
        }
    }
}
