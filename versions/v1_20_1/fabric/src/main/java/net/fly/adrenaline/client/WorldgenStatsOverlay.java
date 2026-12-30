package net.fly.adrenaline.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fly.adrenaline.natives.NativeHardwareInfo;
import net.fly.adrenaline.natives.NativeRuntimeStats;
import net.fly.adrenaline.util.NativeGroupCommands;
import net.fly.adrenaline.util.WorldgenStageStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class WorldgenStatsOverlay {

    private static final int BACKGROUND_COLOR = -1873784752;
    private static final int TEXT_COLOR = 14737632;

    private WorldgenStatsOverlay() {
    }

    public static void initialize() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
            ClientCommandManager.literal("adrenaline")
                .then(ClientCommandManager.literal("stick"))
                .then(ClientCommandManager.literal("chunk")
                    .then(ClientCommandManager.argument("arguments", StringArgumentType.greedyString())))
                .then(ClientCommandManager.literal("stats")
                    .executes(context -> setEnabled(context.getSource(), !WorldgenStageStats.isHudVisible()))
                    .then(ClientCommandManager.literal("on").executes(context -> setEnabled(context.getSource(), true)))
                    .then(ClientCommandManager.literal("off").executes(context -> setEnabled(context.getSource(), false))))
                .then(NativeGroupCommands.<FabricClientCommandSource>groups(source -> source::sendFeedback)
                    .requires(source -> Minecraft.getInstance().getSingleplayerServer() != null))
                .then(ClientCommandManager.literal("natives")
                    .then(ClientCommandManager.literal("stats").executes(context -> sendNativeStats(context.getSource())))
                    .then(ClientCommandManager.literal("hardware").executes(context -> sendNativeHardware(context.getSource()))))
        ));
        HudRenderCallback.EVENT.register(WorldgenStatsOverlay::render);
    }

    private static void render(GuiGraphics graphics, float tickDelta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!WorldgenStageStats.isHudVisible() || minecraft.options.renderDebug) {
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

    private static int setEnabled(FabricClientCommandSource source, boolean enabled) {
        WorldgenStageStats.setHudVisible(enabled);
        source.sendFeedback(Component.translatable(enabled ? "message.adrenaline.stats.enabled" : "message.adrenaline.stats.disabled"));
        return 1;
    }

    private static int sendNativeStats(FabricClientCommandSource source) {
        source.sendFeedback(Component.literal(NativeRuntimeStats.summary()));
        return 1;
    }

    private static int sendNativeHardware(FabricClientCommandSource source) {
        for (String line : NativeHardwareInfo.lines()) {
            source.sendFeedback(Component.literal(line));
        }
        return 1;
    }

    public static List<String> lines() {
        return WorldgenStatsLines.lines();
    }
}
