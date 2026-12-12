package net.fly.adrenaline.optimization;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
        OptimizationRegistry registry = new OptimizationRegistry(List.of(
            new Definition(Optimization.TERRAIN_FILL, existing),
            new Definition(Optimization.SECTION_TERRAIN, existing),
            new Definition(Optimization.NOISE_SLICES, existing),
            new Definition(Optimization.CELL_CACHE, existing),
            new Definition(Optimization.INTERPOLATION, existing),
            new Definition(Optimization.CELL_INTERPOLATION, existing),
            new Definition(Optimization.PRELIMINARY_SURFACE, existing),
            new Definition(Optimization.DENSITY_MAPPING, existing),
            new Definition(Optimization.DENSITY_WRAPPERS, existing),
            new Definition(Optimization.DENSITY_SPLINES, existing),
            new Definition(Optimization.BIOME_CLIMATE, existing),
            new Definition(Optimization.BIOME_FIDDLE, existing),
            new Definition(Optimization.SURFACE_RULES, existing),
            new Definition(Optimization.SURFACE_CONTEXT, existing),
            new Definition(Optimization.SURFACE_COLUMN, existing),
            new Definition(Optimization.SURFACE_SPANS, existing),
            new Definition(Optimization.SURFACE_BIOMES, existing),
            new Definition(Optimization.SURFACE_DEPTH_NOISE, existing),
            new Definition(Optimization.SURFACE_BAND_NOISE, existing),
            new Definition(Optimization.NATIVE_PERLIN, existing),
            new Definition(Optimization.NATIVE_BLENDED_NOISE, existing),
            new Definition(Optimization.NATIVE_SURFACE_RULES, existing),
            new Definition(Optimization.AQUIFER, existing),
            new Definition(Optimization.BEARDIFIER, existing),
            new Definition(Optimization.ORE_VEIN, existing),
            new Definition(Optimization.MATERIAL_RULE, existing),
            new Definition(Optimization.INITIAL_SPAWN, existing),
            new Definition(Optimization.SPAWN_RADIUS, existing),
            new Definition(Optimization.SPAWN_WAIT, existing),
            new Definition(Optimization.TERRAIN_LOADING, existing),
            new Definition(Optimization.BACKGROUND_SAVE, existing),
            new Definition(Optimization.GENERATION_DISPATCH, existing),
            new Definition(Optimization.INLINE_GENERATION_TASKS, existing),
            new Definition(Optimization.REGION_SCANS, existing),
            new Definition(Optimization.BIOME_CODEC, existing),
            new Definition(Optimization.CHUNK_SERIALIZATION, existing),
            new Definition(Optimization.PALETTE_PACKING, existing),
            new Definition(Optimization.HEIGHTMAP, existing),
            new Definition(Optimization.SHAPE_CACHE, existing),
            new Definition(Optimization.FLAT_CACHE, existing),
            new Definition(Optimization.BLENDING, existing),
            new Definition(Optimization.FAST_LEGACY_RANDOM, existing),
            new Definition(Optimization.GEODE_FILTER, existing),
            new Definition(Optimization.PALETTE_RESIZE, existing),
            new Definition(Optimization.ORE_TARGETS, existing),
            new Definition(Optimization.FEATURE_PLACEMENT, existing),
            new Definition(Optimization.LEAF_DISTANCE, existing),
            new Definition(Optimization.BIOME_SEARCH, existing),
            new Definition(Optimization.NATIVE_DENSITY, existing),
            new Definition(Optimization.NATIVE_AQUIFER, existing),
            new Definition(Optimization.NATIVE_SURFACE_NOISE, existing),
            new Definition(Optimization.AQUIFER_STATUS_CACHE, existing)
        ));
        EnumSet<Optimization> missing = EnumSet.allOf(Optimization.class);
        missing.removeAll(registry.definitions.keySet());
        if (!missing.isEmpty()) throw new IllegalStateException("Missing optimization definitions: " + missing);
        return registry;
    }

    public record Definition(Optimization optimization, TargetSelector targets) {
        public Definition {
            Objects.requireNonNull(optimization);
            Objects.requireNonNull(targets);
        }
    }
}
