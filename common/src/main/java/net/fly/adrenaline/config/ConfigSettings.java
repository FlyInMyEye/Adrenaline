package net.fly.adrenaline.config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class ConfigSettings {

    public static final int DEFAULT_SPAWN_ZONE_RADIUS = 11;
    public static final int MIN_SPAWN_ZONE_RADIUS = 1;
    public static final int MAX_SPAWN_ZONE_RADIUS = 30;
    public static final int DEFAULT_FEATURE_SAFETY_RADIUS = 1;
    public static final int MIN_FEATURE_SAFETY_RADIUS = 1;
    public static final int MAX_FEATURE_SAFETY_RADIUS = 8;

    private static final Data DEFAULTS = new Data();
    private static final List<Field> WORK_IN_PROGRESS = Arrays.stream(Data.class.getFields())
        .filter(field -> field.isAnnotationPresent(WorkInProgress.class)).toList();

    private ConfigSettings() {
    }

    public static boolean isWorkInProgress(String setting) {
        return WORK_IN_PROGRESS.stream().anyMatch(field -> field.getName().equals(setting));
    }

    public static boolean resetWorkInProgress(Data value) {
        boolean changed = false;
        try {
            for (Field field : WORK_IN_PROGRESS) {
                Object fallback = field.get(DEFAULTS);
                if (!Objects.equals(field.get(value), fallback)) {
                    field.set(value, fallback);
                    changed = true;
                }
            }
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot reset work-in-progress setting", exception);
        }
        return changed;
    }

    public static boolean normalize(Data value) {
        boolean changed = false;
        if (value.adaptiveGenerationWorkers != null) {
            value.setAdaptiveWorkerMode(value.adaptiveGenerationWorkers ? AdaptiveWorkerMode.HALF : AdaptiveWorkerMode.OFF);
            changed = true;
        } else if (value.adaptiveWorkerMode == null) {
            value.adaptiveWorkerMode = AdaptiveWorkerMode.QUARTER;
            changed = true;
        }
        if (value.dismissedBlacklistedMods == null) {
            value.dismissedBlacklistedMods = List.of();
            changed = true;
        } else if (value.dismissedBlacklistedMods.stream().anyMatch(Objects::isNull)) {
            value.dismissedBlacklistedMods = value.dismissedBlacklistedMods.stream().filter(Objects::nonNull).toList();
            changed = true;
        }
        if (value.settingsVersion == 0) {
            value.surfaceNoiseOptimizations = value.surfaceOptimizations;
            value.biomeSearchOptimizations = value.noiseChunkOptimizations;
            value.biomeFiddleOptimizations = value.noiseChunkOptimizations;
            value.biomeClimateOptimizations = value.noiseChunkOptimizations;
            value.densityMappingOptimizations = value.noiseChunkOptimizations;
            value.settingsVersion = 1;
            changed = true;
        }
        if (value.worldgenOptimizations != null) {
            if (!value.worldgenOptimizations) {
                value.terrainFillOptimizations = false;
                value.surfaceOptimizations = false;
                value.noiseChunkOptimizations = false;
                value.materialRuleOptimizations = false;
                value.aquiferOptimizations = false;
                value.beardifierOptimizations = false;
                value.oreVeinOptimizations = false;
                value.initialSpawnOptimization = false;
                value.parallelChunkSerialization = false;
                value.blendingOptimizations = false;
                value.heightmapOptimizations = false;
                value.surfaceNoiseOptimizations = false;
                value.biomeSearchOptimizations = false;
                value.biomeFiddleOptimizations = false;
                value.biomeClimateOptimizations = false;
                value.densityMappingOptimizations = false;
            }
            value.worldgenOptimizations = null;
            changed = true;
        }
        if (value.nativeSettingsVersion == 0) {
            value.nativePerlinBatching = true;
            value.approximateNativePerlin = false;
            value.nativeDensityEvaluation = true;
            value.nativeAquiferBatching = true;
            value.nativeSettingsVersion = 1;
            changed = true;
        }
        if (value.settingsVersion < 2) {
            value.noiseSliceOptimizations = value.noiseChunkOptimizations;
            value.cellCacheOptimizations = value.noiseChunkOptimizations;
            value.cellInterpolationOptimizations = value.noiseChunkOptimizations;
            value.preliminarySurfaceOptimizations = value.noiseChunkOptimizations;
            value.densityWrapperOptimizations = value.densityMappingOptimizations;
            value.densitySplineOptimizations = value.densityMappingOptimizations;
            value.surfaceContextOptimizations = value.surfaceOptimizations;
            value.surfaceSpanOptimizations = value.surfaceOptimizations;
            value.surfaceBiomeOptimizations = value.biomeFiddleOptimizations;
            value.surfaceBandNoiseOptimizations = value.surfaceNoiseOptimizations;
            value.aquiferStatusCacheOptimizations = value.nativeAquiferBatching;
            value.nativeBlendedNoise = value.nativePerlinBatching;
            value.nativeSurfaceNoise = value.nativePerlinBatching;
            value.inlineGenerationTasks = value.terrainFillOptimizations;
            value.settingsVersion = 2;
            changed = true;
        }
        return resetWorkInProgress(value) || changed;
    }

    public static class Data {
        public Boolean worldgenOptimizations;
        public boolean noiseSliceOptimizations = true;
        public boolean cellCacheOptimizations = true;
        public boolean cellInterpolationOptimizations = true;
        public boolean preliminarySurfaceOptimizations = true;
        public boolean densityWrapperOptimizations = true;
        public boolean densitySplineOptimizations = true;
        public boolean surfaceContextOptimizations = true;
        public boolean surfaceSpanOptimizations = true;
        public boolean surfaceBiomeOptimizations = true;
        public boolean surfaceBandNoiseOptimizations = true;
        public boolean aquiferStatusCacheOptimizations = true;
        public boolean nativeBlendedNoise = true;
        public boolean nativeSurfaceNoise = true;
        public boolean inlineGenerationTasks = true;

        public boolean flatCacheOptimizations = true;
        public boolean regionScanOptimizations = true;
        public boolean biomeCodecCache = true;
        public boolean sectionTerrainOptimizations = true;
        public boolean surfaceNoiseOptimizations = true;
        public boolean biomeSearchOptimizations = true;
        public boolean biomeFiddleOptimizations = true;
        public boolean biomeClimateOptimizations = true;
        public boolean densityMappingOptimizations = true;
        public boolean blendingOptimizations = true;
        public boolean heightmapOptimizations = true;
        public boolean parallelChunkSerialization = true;
        public boolean palettePackingOptimizations = true;
        public boolean shapeCacheOptimizations = true;
        public boolean nativeSurfaceRules = true;
        public boolean surfaceColumnOptimizations = true;
        public boolean terrainFillOptimizations = true;
        public boolean surfaceOptimizations = true;
        public boolean noiseChunkOptimizations = true;
        public boolean materialRuleOptimizations = true;
        public boolean aquiferOptimizations = true;
        public boolean beardifierOptimizations = true;
        public boolean oreVeinOptimizations = true;
        public boolean initialSpawnOptimization = true;
        public int generationWorkerThreads = 0;
        public Boolean adaptiveGenerationWorkers;
        public AdaptiveWorkerMode adaptiveWorkerMode = AdaptiveWorkerMode.QUARTER;
        public int serializationWorkerThreads = 0;
        public boolean saveChunksAfterWorldCreation = true;
        public int incrementalSaveInterval = 128;
        public boolean skipSavingScreenAfterExit = true;
        // TODO: Add a separate slider for the ticking spawn radius.
        public int spawnZoneRadius = DEFAULT_SPAWN_ZONE_RADIUS;
        public boolean parallelWorldgen = true;
        public Boolean prioritizeHigherStages;
        public StagePriority stagePriority;
        public String featureCompatibility = "classic";
        public int featureSafetyRadius;
        public boolean parallelizeStructureStarts = true;
        public boolean parallelizeStructureReferences = true;
        public boolean parallelizeBiomes = true;
        public boolean parallelizeNoise = true;
        public boolean parallelizeSurface = true;
        public boolean parallelizeCarvers = true;
        public boolean parallelizeFeatures = true;
        public boolean parallelizeInitializeLight = true;
        public boolean parallelizeLight = true;
        public boolean parallelizeSpawn = true;
        @WorkInProgress
        public boolean parallelizeFull = true;
        public boolean fastLegacyRandom = true;
        public boolean nativePerlinBatching = true;
        @WorkInProgress
        public boolean approximateNativePerlin = false;
        public boolean nativeDensityEvaluation = true;
        public boolean nativeGeodeFiltering = true;
        public boolean nativeOreBounds = true;
        public boolean nativeOreCandidates = true;
        public boolean nativeFeaturePrograms = true;
        public boolean paletteResizeOptimizations = true;
        public boolean oreTargetOptimizations = true;
        public boolean featurePlacementOptimizations = true;
        public boolean featureSpreadOptimizations = true;
        public boolean leafDistanceOptimizations = true;
        public boolean nativeAquiferBatching = true;
        public int nativeSettingsVersion = 1;
        public int settingsVersion;
        public boolean showCancelButton = true;
        public boolean showChunkPreview = true;
        public boolean showThreadVisualizer;
        public boolean prepareWorldCreationContext = true;
        public boolean fastTerrainLoading = true;
        public FastTerrainLoadingMode fastTerrainLoadingMode;
        public StartBeforehandMode startBeforehand = StartBeforehandMode.OFF;
        public boolean debugLogging = false;
        public boolean forceEasterEgg = false;
        public List<String> dismissedBlacklistedMods = List.of();

        public Data() {
        }

        public Data(Data other) {
            this.worldgenOptimizations = other.worldgenOptimizations;
            this.noiseSliceOptimizations = other.noiseSliceOptimizations;
            this.cellCacheOptimizations = other.cellCacheOptimizations;
            this.cellInterpolationOptimizations = other.cellInterpolationOptimizations;
            this.preliminarySurfaceOptimizations = other.preliminarySurfaceOptimizations;
            this.densityWrapperOptimizations = other.densityWrapperOptimizations;
            this.densitySplineOptimizations = other.densitySplineOptimizations;
            this.surfaceContextOptimizations = other.surfaceContextOptimizations;
            this.surfaceSpanOptimizations = other.surfaceSpanOptimizations;
            this.surfaceBiomeOptimizations = other.surfaceBiomeOptimizations;
            this.surfaceBandNoiseOptimizations = other.surfaceBandNoiseOptimizations;
            this.aquiferStatusCacheOptimizations = other.aquiferStatusCacheOptimizations;
            this.nativeBlendedNoise = other.nativeBlendedNoise;
            this.nativeSurfaceNoise = other.nativeSurfaceNoise;
            this.inlineGenerationTasks = other.inlineGenerationTasks;

            this.flatCacheOptimizations = other.flatCacheOptimizations;
            this.regionScanOptimizations = other.regionScanOptimizations;
            this.biomeCodecCache = other.biomeCodecCache;
            this.sectionTerrainOptimizations = other.sectionTerrainOptimizations;
            this.surfaceNoiseOptimizations = other.surfaceNoiseOptimizations;
            this.biomeSearchOptimizations = other.biomeSearchOptimizations;
            this.biomeFiddleOptimizations = other.biomeFiddleOptimizations;
            this.biomeClimateOptimizations = other.biomeClimateOptimizations;
            this.densityMappingOptimizations = other.densityMappingOptimizations;
            this.blendingOptimizations = other.blendingOptimizations;
            this.heightmapOptimizations = other.heightmapOptimizations;
            this.parallelChunkSerialization = other.parallelChunkSerialization;
            this.palettePackingOptimizations = other.palettePackingOptimizations;
            this.shapeCacheOptimizations = other.shapeCacheOptimizations;
            this.nativeSurfaceRules = other.nativeSurfaceRules;
            this.surfaceColumnOptimizations = other.surfaceColumnOptimizations;
            this.terrainFillOptimizations = other.terrainFillOptimizations;
            this.surfaceOptimizations = other.surfaceOptimizations;
            this.noiseChunkOptimizations = other.noiseChunkOptimizations;
            this.materialRuleOptimizations = other.materialRuleOptimizations;
            this.aquiferOptimizations = other.aquiferOptimizations;
            this.beardifierOptimizations = other.beardifierOptimizations;
            this.oreVeinOptimizations = other.oreVeinOptimizations;
            this.initialSpawnOptimization = other.initialSpawnOptimization;
            this.generationWorkerThreads = other.generationWorkerThreads;
            this.adaptiveGenerationWorkers = other.adaptiveGenerationWorkers;
            this.adaptiveWorkerMode = other.adaptiveWorkerMode;
            this.serializationWorkerThreads = other.serializationWorkerThreads;
            this.saveChunksAfterWorldCreation = other.saveChunksAfterWorldCreation;
            this.incrementalSaveInterval = other.incrementalSaveInterval;
            this.skipSavingScreenAfterExit = other.skipSavingScreenAfterExit;
            this.spawnZoneRadius = other.spawnZoneRadius;
            this.parallelWorldgen = other.parallelWorldgen;
            this.prioritizeHigherStages = other.prioritizeHigherStages;
            this.stagePriority = other.stagePriority;
            this.featureCompatibility = other.featureCompatibility;
            this.featureSafetyRadius = other.featureSafetyRadius;
            this.parallelizeStructureStarts = other.parallelizeStructureStarts;
            this.parallelizeStructureReferences = other.parallelizeStructureReferences;
            this.parallelizeBiomes = other.parallelizeBiomes;
            this.parallelizeNoise = other.parallelizeNoise;
            this.parallelizeSurface = other.parallelizeSurface;
            this.parallelizeCarvers = other.parallelizeCarvers;
            this.parallelizeFeatures = other.parallelizeFeatures;
            this.parallelizeInitializeLight = other.parallelizeInitializeLight;
            this.parallelizeLight = other.parallelizeLight;
            this.parallelizeSpawn = other.parallelizeSpawn;
            this.parallelizeFull = other.parallelizeFull;
            this.fastLegacyRandom = other.fastLegacyRandom;
            this.nativePerlinBatching = other.nativePerlinBatching;
            this.approximateNativePerlin = other.approximateNativePerlin;
            this.nativeDensityEvaluation = other.nativeDensityEvaluation;
            this.nativeGeodeFiltering = other.nativeGeodeFiltering;
            this.nativeOreBounds = other.nativeOreBounds;
            this.nativeOreCandidates = other.nativeOreCandidates;
            this.nativeFeaturePrograms = other.nativeFeaturePrograms;
            this.paletteResizeOptimizations = other.paletteResizeOptimizations;
            this.oreTargetOptimizations = other.oreTargetOptimizations;
            this.featurePlacementOptimizations = other.featurePlacementOptimizations;
            this.featureSpreadOptimizations = other.featureSpreadOptimizations;
            this.leafDistanceOptimizations = other.leafDistanceOptimizations;
            this.nativeAquiferBatching = other.nativeAquiferBatching;
            this.nativeSettingsVersion = other.nativeSettingsVersion;
            this.settingsVersion = other.settingsVersion;
            this.showCancelButton = other.showCancelButton;
            this.showChunkPreview = other.showChunkPreview;
            this.showThreadVisualizer = other.showThreadVisualizer;
            this.prepareWorldCreationContext = other.prepareWorldCreationContext;
            this.fastTerrainLoading = other.fastTerrainLoading;
            this.fastTerrainLoadingMode = other.fastTerrainLoadingMode;
            this.startBeforehand = other.startBeforehand;
            this.debugLogging = other.debugLogging;
            this.forceEasterEgg = other.forceEasterEgg;
            this.dismissedBlacklistedMods = new ArrayList<>(other.dismissedBlacklistedMods);
        }

        public void disableWorldgenOptimizations() {
            this.noiseSliceOptimizations = false;
            this.cellCacheOptimizations = false;
            this.cellInterpolationOptimizations = false;
            this.preliminarySurfaceOptimizations = false;
            this.densityWrapperOptimizations = false;
            this.densitySplineOptimizations = false;
            this.surfaceContextOptimizations = false;
            this.surfaceSpanOptimizations = false;
            this.surfaceBiomeOptimizations = false;
            this.surfaceBandNoiseOptimizations = false;
            this.aquiferStatusCacheOptimizations = false;
            this.nativeBlendedNoise = false;
            this.nativeSurfaceNoise = false;
            this.inlineGenerationTasks = false;

            this.biomeCodecCache = false;
            this.regionScanOptimizations = false;
            this.flatCacheOptimizations = false;
            this.sectionTerrainOptimizations = false;
            this.terrainFillOptimizations = false;
            this.surfaceOptimizations = false;
            this.noiseChunkOptimizations = false;
            this.materialRuleOptimizations = false;
            this.aquiferOptimizations = false;
            this.beardifierOptimizations = false;
            this.oreVeinOptimizations = false;
            this.initialSpawnOptimization = false;
            this.parallelChunkSerialization = false;
            this.blendingOptimizations = false;
            this.heightmapOptimizations = false;
            this.surfaceNoiseOptimizations = false;
            this.biomeSearchOptimizations = false;
            this.biomeFiddleOptimizations = false;
            this.biomeClimateOptimizations = false;
            this.densityMappingOptimizations = false;
            this.palettePackingOptimizations = false;
            this.shapeCacheOptimizations = false;
            this.nativeSurfaceRules = false;
            this.surfaceColumnOptimizations = false;
            this.nativePerlinBatching = false;
            this.nativeDensityEvaluation = false;
            this.nativeGeodeFiltering = false;
            this.nativeOreBounds = false;
            this.nativeOreCandidates = false;
            this.nativeFeaturePrograms = false;
            this.paletteResizeOptimizations = false;
            this.oreTargetOptimizations = false;
            this.featurePlacementOptimizations = false;
            this.featureSpreadOptimizations = false;
            this.leafDistanceOptimizations = false;
            this.nativeAquiferBatching = false;
            this.fastLegacyRandom = false;
        }

        public AdaptiveWorkerMode adaptiveWorkerMode() {
            if (this.adaptiveGenerationWorkers != null) {
                return this.adaptiveGenerationWorkers ? AdaptiveWorkerMode.HALF : AdaptiveWorkerMode.OFF;
            }
            return this.adaptiveWorkerMode == null ? AdaptiveWorkerMode.QUARTER : this.adaptiveWorkerMode;
        }

        public void setAdaptiveWorkerMode(AdaptiveWorkerMode mode) {
            this.adaptiveWorkerMode = mode;
            this.adaptiveGenerationWorkers = null;
        }

        public FastTerrainLoadingMode fastTerrainLoadingMode() {
            return this.fastTerrainLoadingMode == null ? (this.fastTerrainLoading ? FastTerrainLoadingMode.ON : FastTerrainLoadingMode.OFF) : this.fastTerrainLoadingMode;
        }

        public void setFastTerrainLoadingMode(FastTerrainLoadingMode mode) {
            this.fastTerrainLoadingMode = mode;
            this.fastTerrainLoading = mode != FastTerrainLoadingMode.OFF;
        }

        public StagePriority stagePriority() {
            if (this.stagePriority != null) {
                return this.stagePriority;
            }
            return this.prioritizeHigherStages == null ? StagePriority.NEAREST
                : this.prioritizeHigherStages ? StagePriority.HIGHEST : StagePriority.FIFO;
        }

        public void setStagePriority(StagePriority priority) {
            this.stagePriority = priority;
            this.prioritizeHigherStages = priority != StagePriority.FIFO;
        }
    }

    public enum AdaptiveWorkerMode {
        ONE(0),
        QUARTER(25),
        HALF(50),
        THREE_QUARTERS(75),
        OFF(100);

        private final int minimumPercent;

        AdaptiveWorkerMode(int minimumPercent) {
            this.minimumPercent = minimumPercent;
        }

        public int minimumWorkers(int configuredWorkers) {
            return Math.max(1, (int) ((configuredWorkers * (long) this.minimumPercent + 99L) / 100L));
        }
    }

    public enum FastTerrainLoadingMode {
        OFF,
        ON,
        EXTREME
    }

    public enum StartBeforehandMode {
        ON,
        OFF,
        BORING
    }

    public enum StagePriority {
        FIFO,
        HIGHEST,
        NEAREST
    }
}
