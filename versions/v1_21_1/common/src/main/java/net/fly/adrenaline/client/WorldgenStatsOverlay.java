package net.fly.adrenaline.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.List;
import net.fly.adrenaline.GlobalCommon;
import net.fly.adrenaline.natives.NativeHardwareInfo;
import net.fly.adrenaline.natives.NativeRuntimeStats;
import net.fly.adrenaline.util.NativeGroupCommands;
import net.fly.adrenaline.util.WorldgenStageStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class WorldgenStatsOverlay {

    private static final int BACKGROUND_COLOR = -1873784752;
    private static final int TEXT_COLOR = 14737632;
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
        return WorldgenStatsLines.lines();
    }
}
