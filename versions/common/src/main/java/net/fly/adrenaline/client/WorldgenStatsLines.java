package net.fly.adrenaline.client;

import java.util.ArrayList;
import java.util.List;
import net.fly.adrenaline.util.WorldgenStageStats;
import net.fly.adrenaline.util.WorldgenStageStats.StageTiming;
import net.minecraft.network.chat.Component;

public final class WorldgenStatsLines {
    private static final int MAX_BARS = 50;

    private WorldgenStatsLines() {}

    public static List<String> lines() {
        List<StageTiming> timings = WorldgenStageStats.snapshot();
        long maxNanos = 0L;
        for (StageTiming timing : timings) {
            if (!isWaitingTiming(timing.name())) {
                maxNanos = Math.max(maxNanos, timing.averageNanos());
            }
        }

        List<String> lines = new ArrayList<>(timings.size());
        for (StageTiming timing : timings) {
            String name = displayName(timing.name());
            String label = name + " ".repeat(Math.max(1, 21 - name.length()));
            String duration = timing.formatDuration();
            if (isWaitingTiming(timing.name())) {
                lines.add(label + duration);
                continue;
            }
            int bars = timing.averageNanos() == 0L || maxNanos == 0L
                ? 0
                : Math.max(1, (int) Math.round((double) timing.averageNanos() * MAX_BARS / maxNanos));
            lines.add(label + "|".repeat(bars) + " " + duration);
        }
        return lines;
    }

    private static boolean isWaitingTiming(String name) {
        return switch (name.trim()) {
            case "WAITING", "DEPENDENCY", "CAPACITY", "FOOTPRINT CONFLICT", "EXECUTOR QUEUE", "UNCLASSIFIED" -> true;
            default -> false;
        };
    }

    private static String displayName(String name) {
        String trimmedName = name.trim();
        String key = switch (trimmedName) {
            case "OTHER" -> "gui.adrenaline.worldgen_stats.other";
            case "REFERENCE" -> "gui.adrenaline.worldgen_stats.reference";
            case "BLENDING" -> "gui.adrenaline.worldgen_stats.blending";
            case "SCHEDULING" -> "gui.adrenaline.worldgen_stats.scheduling";
            case "WAITING" -> "gui.adrenaline.worldgen_stats.waiting";
            case "SETUP" -> "gui.adrenaline.worldgen_stats.setup";
            case "SLICE SAMPLING" -> "gui.adrenaline.worldgen_stats.slice_sampling";
            case "CELL CACHE" -> "gui.adrenaline.worldgen_stats.cell_cache";
            case "ORE CACHE" -> "gui.adrenaline.worldgen_stats.ore_cache";
            case "INTERPOLATION" -> "gui.adrenaline.worldgen_stats.interpolation";
            case "BLOCK STATE" -> "gui.adrenaline.worldgen_stats.block_state";
            case "BLOCK WRITE" -> "gui.adrenaline.worldgen_stats.block_write";
            case "FINALIZE" -> "gui.adrenaline.worldgen_stats.finalize";
            case "DEPENDENCY" -> "gui.adrenaline.worldgen_stats.dependency";
            case "CAPACITY" -> "gui.adrenaline.worldgen_stats.capacity";
            case "FOOTPRINT CONFLICT" -> "gui.adrenaline.worldgen_stats.footprint_conflict";
            case "EXECUTOR QUEUE" -> "gui.adrenaline.worldgen_stats.executor_queue";
            case "UNCLASSIFIED" -> "gui.adrenaline.worldgen_stats.unclassified";
            case "STRUCTURE_STARTS" -> "gui.adrenaline.chunk_status.structure_starts";
            case "STRUCTURE_REFERENCES" -> "gui.adrenaline.chunk_status.structure_references";
            case "BIOMES" -> "gui.adrenaline.chunk_status.biomes";
            case "NOISE" -> "gui.adrenaline.chunk_status.noise";
            case "SURFACE" -> "gui.adrenaline.chunk_status.surface";
            case "CARVERS" -> "gui.adrenaline.chunk_status.carvers";
            case "FEATURES" -> "gui.adrenaline.chunk_status.features";
            case "INITIALIZE_LIGHT" -> "gui.adrenaline.chunk_status.initialize_light";
            case "LIGHT" -> "gui.adrenaline.chunk_status.light";
            case "SPAWN" -> "gui.adrenaline.chunk_status.spawn";
            case "FULL" -> "gui.adrenaline.chunk_status.full";
            default -> null;
        };
        if (key == null) {
            return name;
        }
        int indentation = name.length() - name.stripLeading().length();
        return " ".repeat(indentation) + Component.translatable(key).getString();
    }
}
