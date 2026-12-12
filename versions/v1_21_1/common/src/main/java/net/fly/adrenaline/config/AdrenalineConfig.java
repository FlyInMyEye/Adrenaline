package net.fly.adrenaline.config;

import java.nio.file.Path;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry;
import net.fly.adrenaline.config.ConfigSettings.AdaptiveWorkerMode;
import net.fly.adrenaline.config.ConfigSettings.Data;
import net.fly.adrenaline.config.ConfigSettings.FastTerrainLoadingMode;
import net.fly.adrenaline.config.ConfigSettings.StagePriority;
import net.fly.adrenaline.config.ConfigSettings.StartBeforehandMode;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.fly.adrenaline.natives.AdrenalineNatives;
import net.fly.adrenaline.optimization.CompiledOptimizations;
import net.fly.adrenaline.optimization.OptimizationRegistry;
import net.fly.adrenaline.platform.BuildTarget;
import net.fly.adrenaline.scheduler.AdaptiveWorldgenWorkers;
import net.fly.adrenaline.util.FeatureSafety;
import net.fly.configlib.JsonConfigManager;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.LoggerFactory;

public class AdrenalineConfig {

    public static final int DEFAULT_SPAWN_ZONE_RADIUS = ConfigSettings.DEFAULT_SPAWN_ZONE_RADIUS;
    public static final int MIN_SPAWN_ZONE_RADIUS = ConfigSettings.MIN_SPAWN_ZONE_RADIUS;
    public static final int MAX_SPAWN_ZONE_RADIUS = ConfigSettings.MAX_SPAWN_ZONE_RADIUS;
    public static final int DEFAULT_FEATURE_SAFETY_RADIUS = ConfigSettings.DEFAULT_FEATURE_SAFETY_RADIUS;
    public static final int MIN_FEATURE_SAFETY_RADIUS = ConfigSettings.MIN_FEATURE_SAFETY_RADIUS;
    public static final int MAX_FEATURE_SAFETY_RADIUS = ConfigSettings.MAX_FEATURE_SAFETY_RADIUS;

    private static final CompiledOptimizations OPTIMIZATIONS = OptimizationRegistry.WORLDGEN.compile(
        BuildTarget.of(BuildConfig.MINECRAFT_VERSION, BuildConfig.LOADER));
    private static JsonConfigManager<Data> manager;
    private static volatile Data data = new Data();
    private static volatile Data runtimeOverride;
    private static final ThreadLocal<Data> THREAD_OVERRIDE = new ThreadLocal<>();

    public static synchronized void init(Path configDirectory) {
        manager = new JsonConfigManager<>(
            configDirectory.resolve("adrenaline.json"),
            Data.class,
            Data::new,
            LoggerFactory.getLogger("adrenaline")
        );
        manager.init();
        Data loaded = manager.get();
        boolean changed = false;
        if (loaded == null) {
            loaded = new Data();
            changed = true;
        }
        if (loaded.stagePriority == null) {
            loaded.stagePriority = loaded.stagePriority();
            changed = true;
        }
        if (loaded.fastTerrainLoadingMode == null) {
            loaded.fastTerrainLoadingMode = loaded.fastTerrainLoading ? FastTerrainLoadingMode.ON : FastTerrainLoadingMode.OFF;
            changed = true;
        }
        if (ConfigSettings.normalize(loaded)) {
            changed = true;
        }
        data = loaded;
        if (changed) {
            manager.save(loaded);
        }
    }

    public static Data get() {
        if (!BuildConfig.DEBUG) {
            return data;
        }
        Data override = THREAD_OVERRIDE.get();
        if (override == null) {
            override = runtimeOverride;
        }
        return override == null ? data : override;
    }

    public static Data setThreadOverride(Data value) {
        Data previous = THREAD_OVERRIDE.get();
        if (value == null) {
            THREAD_OVERRIDE.remove();
        } else {
            ConfigSettings.resetWorkInProgress(value);
            THREAD_OVERRIDE.set(value);
        }
        return previous;
    }

    public static Data copy() {
        return new Data(get());
    }

    public static synchronized void save(Data value) {
        ConfigSettings.normalize(value);
        data = value;
        if (manager != null) {
            manager.save(value);
        }
        AdaptiveWorldgenWorkers.refreshSettings();
    }

    public static synchronized void reload() {
        if (manager == null || !manager.reloadIfChanged()) {
            return;
        }
        Data loaded = manager.get();
        if (loaded != null) {
            if (ConfigSettings.normalize(loaded)) {
                manager.save(loaded);
            }
            data = loaded;
        }
    }

    public static void setRuntimeOverride(Data value) {
        if (BuildConfig.DEBUG) {
            if (value != null) ConfigSettings.resetWorkInProgress(value);
            runtimeOverride = value;
        }
    }

    public static void clearRuntimeOverride() {
        if (BuildConfig.DEBUG) {
            runtimeOverride = null;
        }
    }

    public static boolean hasGenerationOverride() {
        return BuildConfig.DEBUG && (runtimeOverride != null || THREAD_OVERRIDE.get() != null);
    }

    public static int resolvedGenerationWorkerThreads() {
        int v = get().generationWorkerThreads;
        return v == 0 ? recommendedWorkerThreads() : Math.max(1, v);
    }

    public static int resolvedSerializationWorkerThreads() {
        int v = get().serializationWorkerThreads;
        return v == 0 ? recommendedWorkerThreads() : Math.max(1, v);
    }

    public static int recommendedWorkerThreads() {
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors());
        return Math.max(1, threads - (threads + 6) / 6);
    }

    public static boolean saveChunksAfterWorldCreation() {
        return get().saveChunksAfterWorldCreation;
    }

    public static int incrementalSaveInterval() {
        int interval = get().incrementalSaveInterval;
        return interval == 0 || interval == 32 || interval == 64 || interval == 128 || interval == 256 || interval == 512 ? interval : 128;
    }

    public static boolean skipSavingScreenAfterExit() {
        return get().skipSavingScreenAfterExit && optimizationEnabled(Optimization.BACKGROUND_SAVE);
    }

    public static int resolvedSpawnZoneRadius() {
        return Math.max(MIN_SPAWN_ZONE_RADIUS, Math.min(MAX_SPAWN_ZONE_RADIUS, get().spawnZoneRadius));
    }

    public static boolean isOptimizationAvailable(Optimization optimization) {
        return OPTIMIZATIONS.supports(optimization);
    }

    private static boolean optimizationEnabled(Optimization optimization) {
        return isOptimizationAvailable(optimization) && !OptimizationTakeoverRegistry.isControlled(optimization);
    }

    public static boolean parallelWorldgenEnabled() {
        return get().parallelWorldgen && optimizationEnabled(Optimization.GENERATION_DISPATCH);
    }

    public static StagePriority stagePriority() {
        return get().stagePriority();
    }

    public static boolean parallelChunkStatusEnabled(ChunkStatus status) {
        if (status == null) {
            return true;
        }

        Data config = get();
        if (status == ChunkStatus.STRUCTURE_STARTS) {
            return config.parallelizeStructureStarts;
        }
        if (status == ChunkStatus.STRUCTURE_REFERENCES) {
            return config.parallelizeStructureReferences;
        }
        if (status == ChunkStatus.BIOMES) {
            return config.parallelizeBiomes;
        }
        if (status == ChunkStatus.NOISE) {
            return config.parallelizeNoise;
        }
        if (status == ChunkStatus.SURFACE) {
            return config.parallelizeSurface;
        }
        if (status == ChunkStatus.CARVERS) {
            return config.parallelizeCarvers;
        }
        if (status == ChunkStatus.FEATURES) {
            return config.parallelizeFeatures;
        }
        if (status == ChunkStatus.INITIALIZE_LIGHT) {
            return config.parallelizeInitializeLight;
        }
        if (status == ChunkStatus.LIGHT) {
            return config.parallelizeLight;
        }
        if (status == ChunkStatus.SPAWN) {
            return config.parallelizeSpawn;
        }
        if (status == ChunkStatus.FULL) {
            return config.parallelizeFull;
        }
        return true;
    }

    public static int resolvedFeatureSafetyRadius() {
        int active = FeatureSafety.activeRadius();
        return active == 0 ? configuredFeatureSafetyRadius() : active;
    }

    public static int configuredFeatureSafetyRadius() {
        if (!parallelWorldgenEnabled()) {
            return DEFAULT_FEATURE_SAFETY_RADIUS;
        }
        int radius = get().featureSafetyRadius;
        if (radius != 0) {
            return Math.max(MIN_FEATURE_SAFETY_RADIUS, Math.min(MAX_FEATURE_SAFETY_RADIUS, radius));
        }
        return switch (get().featureCompatibility) {
            case "increased" -> 3;
            case "max" -> 7;
            default -> DEFAULT_FEATURE_SAFETY_RADIUS;
        };
    }

    public static int internalSpawnPreparationRadius() {
        return resolvedSpawnZoneRadius() + resolvedFeatureSafetyRadius() - 1;
    }

    public static boolean sectionTerrainOptimizationsEnabled() {
        return get().sectionTerrainOptimizations && optimizationEnabled(Optimization.SECTION_TERRAIN);
    }

    public static boolean noiseSliceOptimizationsEnabled() {
        return get().noiseSliceOptimizations && optimizationEnabled(Optimization.NOISE_SLICES);
    }

    public static boolean cellCacheOptimizationsEnabled() {
        return get().cellCacheOptimizations && optimizationEnabled(Optimization.CELL_CACHE);
    }

    public static boolean cellInterpolationOptimizationsEnabled() {
        return get().cellInterpolationOptimizations && optimizationEnabled(Optimization.CELL_INTERPOLATION);
    }

    public static boolean preliminarySurfaceOptimizationsEnabled() {
        return get().preliminarySurfaceOptimizations && optimizationEnabled(Optimization.PRELIMINARY_SURFACE);
    }

    public static boolean densityWrapperOptimizationsEnabled() {
        return get().densityWrapperOptimizations && optimizationEnabled(Optimization.DENSITY_WRAPPERS);
    }

    public static boolean densitySplineOptimizationsEnabled() {
        return get().densitySplineOptimizations && optimizationEnabled(Optimization.DENSITY_SPLINES);
    }

    public static boolean surfaceContextOptimizationsEnabled() {
        return get().surfaceContextOptimizations && optimizationEnabled(Optimization.SURFACE_CONTEXT);
    }

    public static boolean surfaceSpanOptimizationsEnabled() {
        return get().surfaceSpanOptimizations && optimizationEnabled(Optimization.SURFACE_SPANS);
    }

    public static boolean surfaceBiomeOptimizationsEnabled() {
        return get().surfaceBiomeOptimizations && optimizationEnabled(Optimization.SURFACE_BIOMES);
    }

    public static boolean surfaceBandNoiseOptimizationsEnabled() {
        return get().surfaceBandNoiseOptimizations && optimizationEnabled(Optimization.SURFACE_BAND_NOISE);
    }

    public static boolean aquiferStatusCacheOptimizationsEnabled() {
        return get().aquiferStatusCacheOptimizations && optimizationEnabled(Optimization.AQUIFER_STATUS_CACHE);
    }

    public static boolean nativeBlendedNoiseEnabled() {
        return noiseSliceOptimizationsEnabled() && AdrenalineNatives.isAvailable(Feature.BLENDED_NOISE) && get().nativeBlendedNoise && optimizationEnabled(Optimization.NATIVE_BLENDED_NOISE);
    }

    public static boolean nativeSurfaceNoiseEnabled() {
        return AdrenalineNatives.isAvailable(Feature.PERLIN) && get().nativeSurfaceNoise && optimizationEnabled(Optimization.NATIVE_SURFACE_NOISE);
    }

    public static boolean inlineGenerationTasksEnabled() {
        return get().inlineGenerationTasks && optimizationEnabled(Optimization.INLINE_GENERATION_TASKS);
    }

    public static boolean flatCacheOptimizationsEnabled() {
        return get().flatCacheOptimizations && optimizationEnabled(Optimization.FLAT_CACHE);
    }

    public static boolean regionScanOptimizationsEnabled() {
        return get().regionScanOptimizations && optimizationEnabled(Optimization.REGION_SCANS);
    }

    public static boolean surfaceColumnOptimizationsEnabled() {
        return get().surfaceColumnOptimizations && optimizationEnabled(Optimization.SURFACE_COLUMN);
    }

    public static boolean biomeCodecCacheEnabled() {
        return get().biomeCodecCache && optimizationEnabled(Optimization.BIOME_CODEC);
    }

    public static boolean initialSpawnOptimizationEnabled() {
        return get().initialSpawnOptimization && optimizationEnabled(Optimization.INITIAL_SPAWN)
            && optimizationEnabled(Optimization.SPAWN_WAIT);
    }

    public static boolean terrainFillOptimizationsEnabled() {
        return get().terrainFillOptimizations && optimizationEnabled(Optimization.TERRAIN_FILL);
    }

    public static boolean inlineTerrainFillTasks() {
        return inlineGenerationTasksEnabled();
    }

    public static boolean surfaceOptimizationsEnabled() {
        return get().surfaceOptimizations && optimizationEnabled(Optimization.SURFACE_RULES);
    }

    public static boolean surfaceNoiseOptimizationsEnabled() {
        Data data = get();
        return data.surfaceNoiseOptimizations && !approximateNativePerlinEnabled()
            && optimizationEnabled(Optimization.SURFACE_DEPTH_NOISE);
    }

    public static boolean noiseChunkOptimizationsEnabled() {
        return get().noiseChunkOptimizations && optimizationEnabled(Optimization.INTERPOLATION);
    }

    public static boolean biomeFiddleOptimizationsEnabled() {
        Data data = get();
        return data.biomeFiddleOptimizations && optimizationEnabled(Optimization.BIOME_FIDDLE);
    }

    public static boolean materialRuleOptimizationsEnabled() {
        return get().materialRuleOptimizations && optimizationEnabled(Optimization.MATERIAL_RULE);
    }

    public static boolean aquiferOptimizationsEnabled() {
        return get().aquiferOptimizations && optimizationEnabled(Optimization.AQUIFER);
    }

    public static boolean beardifierOptimizationsEnabled() {
        return get().beardifierOptimizations && optimizationEnabled(Optimization.BEARDIFIER);
    }

    public static boolean oreVeinOptimizationsEnabled() {
        return get().oreVeinOptimizations && optimizationEnabled(Optimization.ORE_VEIN);
    }

    public static boolean nativePerlinBatchingEnabled() {
        return AdrenalineNatives.isAvailable(Feature.PERLIN) && get().nativePerlinBatching && optimizationEnabled(Optimization.NATIVE_PERLIN);
    }

    public static boolean approximateNativePerlinEnabled() {
        return nativePerlinBatchingEnabled() && get().approximateNativePerlin;
    }

    public static boolean nativeGeodeFilteringEnabled() {
        return AdrenalineNatives.isAvailable(Feature.GEODE) && get().nativeGeodeFiltering
            && optimizationEnabled(Optimization.GEODE_FILTER)
            && optimizationEnabled(Optimization.NATIVE_PERLIN);
    }

    public static boolean nativeDensityEvaluationEnabled() {
        return AdrenalineNatives.isAvailable(Feature.DENSITY) && get().nativeDensityEvaluation && optimizationEnabled(Optimization.NATIVE_DENSITY);
    }

    public static boolean nativeAquiferBatchingEnabled() {
        return aquiferOptimizationsEnabled() && AdrenalineNatives.isAvailable(Feature.AQUIFER) && get().nativeAquiferBatching && optimizationEnabled(Optimization.NATIVE_AQUIFER);
    }

    public static boolean parallelChunkSerializationEnabled() {
        return get().parallelChunkSerialization && optimizationEnabled(Optimization.CHUNK_SERIALIZATION);
    }

    public static boolean biomeSearchOptimizationsEnabled() {
        return get().biomeSearchOptimizations && optimizationEnabled(Optimization.BIOME_SEARCH);
    }

    public static boolean biomeClimateOptimizationsEnabled() {
        return get().biomeClimateOptimizations && optimizationEnabled(Optimization.BIOME_CLIMATE);
    }

    public static boolean densityMappingOptimizationsEnabled() {
        return get().densityMappingOptimizations && optimizationEnabled(Optimization.DENSITY_MAPPING);
    }

    public static boolean blendingOptimizationsEnabled() {
        return get().blendingOptimizations && optimizationEnabled(Optimization.BLENDING);
    }

    public static boolean paletteResizeOptimizationsEnabled() {
        return get().paletteResizeOptimizations && optimizationEnabled(Optimization.PALETTE_RESIZE);
    }

    public static boolean featurePlacementOptimizationsEnabled() {
        return get().featurePlacementOptimizations && optimizationEnabled(Optimization.FEATURE_PLACEMENT);
    }

    public static boolean leafDistanceOptimizationsEnabled() {
        return get().leafDistanceOptimizations && optimizationEnabled(Optimization.LEAF_DISTANCE);
    }

    public static boolean oreTargetOptimizationsEnabled() {
        return get().oreTargetOptimizations && optimizationEnabled(Optimization.ORE_TARGETS);
    }

    public static boolean heightmapOptimizationsEnabled() {
        return get().heightmapOptimizations && optimizationEnabled(Optimization.HEIGHTMAP);
    }

    public static boolean palettePackingOptimizationsEnabled() {
        return get().palettePackingOptimizations && optimizationEnabled(Optimization.PALETTE_PACKING);
    }

    public static boolean shapeCacheOptimizationsEnabled() {
        return get().shapeCacheOptimizations && optimizationEnabled(Optimization.SHAPE_CACHE);
    }

    public static boolean nativeSurfaceRulesEnabled() {
        return AdrenalineNatives.isAvailable(Feature.SURFACE) && get().nativeSurfaceRules && optimizationEnabled(Optimization.NATIVE_SURFACE_RULES);
    }

    public static boolean fastLegacyRandomEnabled() {
        return get().fastLegacyRandom && optimizationEnabled(Optimization.FAST_LEGACY_RANDOM);
    }

    public static boolean showCancelButton() {
        return get().showCancelButton;
    }

    public static boolean showChunkPreview() {
        return get().showChunkPreview;
    }

    public static boolean showThreadVisualizer() {
        return BuildConfig.DEBUG && get().showThreadVisualizer;
    }

    public static boolean prepareWorldCreationContext() {
        return get().prepareWorldCreationContext;
    }

    public static FastTerrainLoadingMode fastTerrainLoadingMode() {
        return !optimizationEnabled(Optimization.SPAWN_WAIT) || !optimizationEnabled(Optimization.TERRAIN_LOADING)
            ? FastTerrainLoadingMode.OFF : get().fastTerrainLoadingMode();
    }

    public static StartBeforehandMode startBeforehandMode() {
        return !optimizationEnabled(Optimization.SPAWN_WAIT) ? StartBeforehandMode.OFF : get().startBeforehand;
    }

    public static boolean debugLoggingEnabled() {
        return BuildConfig.DEBUG && get().debugLogging;
    }

    public static boolean forceEasterEgg() {
        return BuildConfig.DEBUG && get().forceEasterEgg;
    }

    public static boolean isWorkInProgress(String setting) {
        return ConfigSettings.isWorkInProgress(setting);
    }
}
