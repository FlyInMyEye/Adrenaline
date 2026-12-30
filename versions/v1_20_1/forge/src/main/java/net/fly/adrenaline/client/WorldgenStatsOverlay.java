package net.fly.adrenaline.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.natives.NativeHardwareInfo;
import net.fly.adrenaline.natives.NativeRuntimeStats;
import net.fly.adrenaline.util.NativeGroupCommands;
import net.fly.adrenaline.util.WorldgenStageStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class WorldgenStatsOverlay {

    private static final int BACKGROUND_COLOR = -1873784752;
    private static final int TEXT_COLOR = 14737632;

    @SubscribeEvent
    public void onRegisterCommands(RegisterClientCommandsEvent event) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        event.getDispatcher().register(
            Commands.literal("adrenaline")
                .then(Commands.literal("stick"))
                .then(Commands.literal("chunk")
                    .then(Commands.argument("arguments", StringArgumentType.greedyString())))
                .then(Commands.literal("stats")
                    .executes(context -> setEnabled(context.getSource(), !WorldgenStageStats.isHudVisible()))
                    .then(Commands.literal("on").executes(context -> setEnabled(context.getSource(), true)))
                    .then(Commands.literal("off").executes(context -> setEnabled(context.getSource(), false))))
                .then(NativeGroupCommands.groups()
                    .requires(source -> Minecraft.getInstance().getSingleplayerServer() != null))
                .then(Commands.literal("natives")
                    .then(Commands.literal("stats").executes(context -> sendNativeStats(context.getSource())))
                    .then(Commands.literal("hardware").executes(context -> sendNativeHardware(context.getSource()))))
        );
    }

    @SubscribeEvent
    public void onDebugText(CustomizeGuiOverlayEvent.DebugText event) {
        if (!BuildConfig.DEBUG || !WorldgenStageStats.isHudVisible()) {
            return;
        }
        event.getLeft().addAll(lines());
        if (Minecraft.getInstance().getSingleplayerServer() != null) {
            event.getRight().add(WorldgenWorkerStats.line());
        }
    }

    @SubscribeEvent
    public void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!BuildConfig.DEBUG || !WorldgenStageStats.isHudVisible() || minecraft.options.renderDebug) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        Font font = minecraft.font;
        List<String> lines = lines();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int x = 2;
            int y = 2 + font.lineHeight * i;
            int width = font.width(line);
            graphics.fill(x - 1, y - 1, x + width + 1, y + font.lineHeight - 1, BACKGROUND_COLOR);
            graphics.drawString(font, line, x, y, TEXT_COLOR, false);
        }
        WorldgenWorkerStats.render(graphics);
    }

    private static int setEnabled(CommandSourceStack source, boolean enabled) {
        WorldgenStageStats.setHudVisible(enabled);
        source.sendSuccess(() -> Component.translatable(enabled ? "message.adrenaline.stats.enabled" : "message.adrenaline.stats.disabled"), false);
        return 1;
    }

    private static int sendNativeStats(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal(NativeRuntimeStats.summary()), false);
        return 1;
    }

    private static int sendNativeHardware(CommandSourceStack source) {
        for (String line : NativeHardwareInfo.lines()) {
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static List<String> lines() {
        return WorldgenStatsLines.lines();
    }
}
