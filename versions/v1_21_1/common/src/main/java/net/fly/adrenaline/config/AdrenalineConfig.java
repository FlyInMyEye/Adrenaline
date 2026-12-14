package net.fly.adrenaline.config;

import java.nio.file.Path;
import net.fly.adrenaline.config.ConfigSettings.Data;
import net.fly.adrenaline.config.ConfigSettings.FastTerrainLoadingMode;
import net.fly.adrenaline.scheduler.AdaptiveWorldgenWorkers;
import net.fly.adrenaline.util.FeatureSafety;
import net.fly.configlib.JsonConfigManager;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.LoggerFactory;

public class AdrenalineConfig extends ConfigRuntime {

    private static JsonConfigManager<Data> manager;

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

    public static boolean featureSafetyRadiusAppliesNextWorld() {
        return true;
    }

    public static int resolvedFeatureSafetyRadius() {
        int active = FeatureSafety.activeRadius();
        return active == 0 ? configuredFeatureSafetyRadius() : active;
    }

    public static int internalSpawnPreparationRadius() {
        return resolvedSpawnZoneRadius() + resolvedFeatureSafetyRadius() - 1;
    }
}
