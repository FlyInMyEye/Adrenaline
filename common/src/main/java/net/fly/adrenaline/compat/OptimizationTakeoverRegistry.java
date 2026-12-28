package net.fly.adrenaline.compat;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fly.adrenaline.GlobalCommon;

public final class OptimizationTakeoverRegistry {
    private static final Map<Optimization, Set<String>> CONTROLLERS = new EnumMap<>(Optimization.class);
    private static volatile boolean[] controlledOptimizations = new boolean[Optimization.values().length];

    private OptimizationTakeoverRegistry() {
    }

    public static synchronized void record(Optimization optimization, String controller) {
        if (CONTROLLERS.computeIfAbsent(optimization, ignored -> new LinkedHashSet<>()).add(controller)) {
            boolean[] controlled = controlledOptimizations.clone();
            controlled[optimization.ordinal()] = true;
            controlledOptimizations = controlled;
            GlobalCommon.LOGGER.info("{} took control of the {} optimization", controller, optimization.name().toLowerCase());
        }
    }

    public static boolean isControlled(Optimization optimization) {
        return controlledOptimizations[optimization.ordinal()];
    }

    public static synchronized Optional<String> controller(Optimization optimization) {
        return CONTROLLERS.getOrDefault(optimization, Set.of()).stream().findFirst();
    }

    public static synchronized Set<String> controllers(Optimization optimization) {
        return Set.copyOf(CONTROLLERS.getOrDefault(optimization, Set.of()));
    }

    public enum Optimization {
        TERRAIN_FILL, SECTION_TERRAIN, NOISE_SLICES, CELL_CACHE, INTERPOLATION, CELL_INTERPOLATION,
        PRELIMINARY_SURFACE, DENSITY_MAPPING, DENSITY_WRAPPERS, DENSITY_SPLINES,
        BIOME_CLIMATE, BIOME_FIDDLE,
        SURFACE_RULES, SURFACE_CONTEXT, SURFACE_COLUMN, SURFACE_SPANS, SURFACE_BIOMES,
        SURFACE_DEPTH_NOISE, SURFACE_BAND_NOISE,
        NATIVE_PERLIN, NATIVE_BLENDED_NOISE, NATIVE_SURFACE_RULES,
        AQUIFER, BEARDIFIER, ORE_VEIN, MATERIAL_RULE,
        INITIAL_SPAWN, SPAWN_RADIUS, SPAWN_WAIT, TERRAIN_LOADING,
        BACKGROUND_SAVE, GENERATION_DISPATCH, INLINE_GENERATION_TASKS,
        REGION_SCANS, BIOME_CODEC, CHUNK_SERIALIZATION, PALETTE_PACKING,
        HEIGHTMAP, SHAPE_CACHE, FLAT_CACHE, BLENDING, FAST_LEGACY_RANDOM, GEODE_FILTER, PALETTE_RESIZE, ORE_TARGETS, ORE_BOUNDS, ORE_CANDIDATES, FEATURE_PLACEMENT, FEATURE_SPREAD, NATIVE_FEATURE_PROGRAMS, LEAF_DISTANCE,
        BIOME_SEARCH, NATIVE_DENSITY, NATIVE_AQUIFER, NATIVE_SURFACE_NOISE, AQUIFER_STATUS_CACHE
    }
}
