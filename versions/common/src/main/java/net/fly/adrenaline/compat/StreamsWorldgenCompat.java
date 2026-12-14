package net.fly.adrenaline.compat;

import dev.streamsreflowing.platform.Services;
import dev.streamsreflowing.worldgen.StreamPrefetcher;
import dev.streamsreflowing.worldgen.StreamsWorldgen;
import java.util.concurrent.CompletableFuture;
import net.fly.adrenaline.AdrenalinePlatform;
import net.fly.adrenaline.GlobalCommon;
import net.minecraft.server.level.ServerLevel;

public final class StreamsWorldgenCompat {

    private static volatile boolean available = AdrenalinePlatform.isModLoaded("streamsreflowing");

    private StreamsWorldgenCompat() {
    }

    public static CompletableFuture<?> whenReady(ServerLevel level, int blockX, int blockZ) {
        if (!available) {
            return null;
        }
        try {
            if (!Services.PLATFORM.generateRivers() || !Services.PLATFORM.fastChunkLoading()) {
                return null;
            }
            var engine = StreamsWorldgen.engine(level);
            return engine == null || StreamPrefetcher.isServerStopping() || engine.platesReadyNear(blockX, blockZ, 48.0)
                ? null : engine.whenPlatesReadyNear(blockX, blockZ, 48.0);
        } catch (LinkageError error) {
            synchronized (StreamsWorldgenCompat.class) {
                if (available) {
                    available = false;
                    GlobalCommon.LOGGER.warn("Streams Reflowing readiness API is unavailable; using its normal generation path", error);
                }
            }
            return null;
        }
    }
}
