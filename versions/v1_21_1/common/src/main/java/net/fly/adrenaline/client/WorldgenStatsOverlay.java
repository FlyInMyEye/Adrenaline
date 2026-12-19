package net.fly.adrenaline.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.List;
import net.fly.adrenaline.GlobalCommon;
import net.fly.adrenaline.natives.NativeHardwareInfo;
import net.fly.adrenaline.natives.NativeRuntimeStats;
import net.fly.adrenaline.util.NativeGroupCommands;
import net.fly.adrenaline.util.WorldgenStageStats;
import net.fly.adrenaline.util.WorldgenStageStats.StageTiming;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class WorldgenStatsOverlay {

    private static final int BACKGROUND_COLOR = -1873784752;
    private static final int TEXT_COLOR = 14737632;
    private static final int MAX_BARS = 50;
    private static boolean paused;

    private WorldgenStatsOverlay() {
    }

    public static <S> void registerCommands(CommandDispatcher<S> dispatcher,
            Function<S, Consumer<Component>> feedback) {
        dispatcher.register(LiteralArgumentBuilder.<S>literal("adrenaline")
            .then(LiteralArgumentBuilder.<S>literal("stick"))
            .then(LiteralArgumentBuilder.<S>literal("chunk")
                .then(RequiredArgumentBuilder.<S, String>argument("arguments", StringArgumentType.greedyString())))
            .then(LiteralArgumentBuilder.<S>literal("stats")
                .executes(context -> setEnabled(feedback.apply(context.getSource()), !WorldgenStageStats.isHudVisible()))
                .then(LiteralArgumentBuilder.<S>literal("on").executes(context -> setEnabled(feedback.apply(context.getSource()), true)))
                .then(LiteralArgumentBuilder.<S>literal("off").executes(context -> setEnabled(feedback.apply(context.getSource()), false))))
            .then(NativeGroupCommands.groups(feedback)
                .requires(source -> Minecraft.getInstance().getSingleplayerServer() != null))
            .then(LiteralArgumentBuilder.<S>literal("natives")
                .then(LiteralArgumentBuilder.<S>literal("stats").executes(context -> sendNativeStats(feedback.apply(context.getSource()))))
                .then(LiteralArgumentBuilder.<S>literal("hardware").executes(context -> sendNativeHardware(feedback.apply(context.getSource())))))
        );
    }

    public static void tick(Minecraft client) {
        boolean nowPaused = client.isPaused() && client.getSingleplayerServer() != null;
        if (nowPaused && !paused) {
            GlobalCommon.LOGGER.info("Worldgen stats: {}", String.join(" ", WorldgenStageStats.snapshot().stream()
                .map(timing -> timing.name().trim() + "=" + timing.formatDuration()).toList()));
        }
        paused = nowPaused;
    }

    public static void render(GuiGraphics graphics, DeltaTracker tickDelta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!WorldgenStageStats.isHudVisible() || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }

        Font font = minecraft.font;
        List<String> lines = lines();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            int x = 2;
            int y = 2 + font.lineHeight * index;
            int width = font.width(line);
            graphics.fill(x - 1, y - 1, x + width + 1, y + font.lineHeight - 1, BACKGROUND_COLOR);
            graphics.drawString(font, line, x, y, TEXT_COLOR, false);
        }
        WorldgenWorkerStats.render(graphics);
    }

    private static int setEnabled(Consumer<Component> source, boolean enabled) {
        WorldgenStageStats.setHudVisible(enabled);
        source.accept(Component.translatable(enabled ? "message.adrenaline.stats.enabled" : "message.adrenaline.stats.disabled"));
        return 1;
    }

    private static int sendNativeStats(Consumer<Component> source) {
        source.accept(Component.literal(NativeRuntimeStats.summary()));
        return 1;
    }

    private static int sendNativeHardware(Consumer<Component> source) {
        for (String line : NativeHardwareInfo.lines()) {
            source.accept(Component.literal(line));
        }
        return 1;
    }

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
