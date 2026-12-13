package net.fly.adrenaline.worldgen;

import java.util.Set;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

final class SurfaceVersionAccess {

    private SurfaceVersionAccess() {
    }

    static Object status(ChunkAccess chunk) {
        return chunk.getPersistedStatus();
    }

    static boolean lightingStarted(ChunkAccess chunk) {
        return chunk.getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT);
    }

    static Set<Heightmap.Types> heightmaps(ChunkAccess chunk) {
        return chunk.getPersistedStatus().heightmapsAfter();
    }

    static <T> T weightedValue(WeightedEntry.Wrapper<T> entry) {
        return entry.data();
    }
}
