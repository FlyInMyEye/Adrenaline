package net.fly.adrenaline.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class WorldgenBenchmarkScreen extends ScreenAdapter {

    private final Screen parent;
    private HeaderAndFooterLayout layout;
    private MultiLineTextWidget body;
    private Button actionButton;
    private boolean showDifferences;
    private boolean showEnterWorld;

    public WorldgenBenchmarkScreen(Screen parent) {
        super(Component.translatable("gui.adrenaline.benchmark.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.layout = new HeaderAndFooterLayout(this);
        this.layout.addToHeader(new StringWidget(this.title, this.font));
        this.body = this.layout.addToContents(new MultiLineTextWidget(Component.empty(), this.font)
            .setCentered(true).setMaxWidth(Math.max(1, this.width - 32)));
        GridLayout.RowHelper footer = this.layout.addToFooter(new GridLayout().columnSpacing(8)).createRowHelper(3);
        WorldgenBenchmark.Report report = WorldgenBenchmark.status().report();
        this.showDifferences = !WorldgenBenchmark.isRunning() && report != null
            && (!report.noiseDifferences().isEmpty() || !report.fullDifferences().isEmpty());
        this.showEnterWorld = !WorldgenBenchmark.isRunning() && report != null && !report.fullDifferences().isEmpty();
        if (this.showDifferences) {
            footer.addChild(Button.builder(Component.translatable("gui.adrenaline.benchmark.see_differences"), button ->
                this.minecraft.setScreen(new WorldgenDifferencesScreen(this, report))).width(96).build());
        }
        if (this.showEnterWorld) {
            footer.addChild(Button.builder(Component.translatable("gui.adrenaline.benchmark.enter_world"), button ->
                WorldgenBenchmark.enterDifferenceWorld()).width(96).build());
        }
        this.actionButton = footer.addChild(Button.builder(WorldgenBenchmark.isRunning() ? CommonComponents.GUI_CANCEL : CommonComponents.GUI_DONE, button -> {
            if (WorldgenBenchmark.isRunning()) {
                WorldgenBenchmark.cancel();
            } else {
                this.minecraft.setScreen(this.parent);
            }
        }).width(100).build());
        this.layout.visitWidgets(this::addRenderableWidget);
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        if (this.body != null) {
            this.body.setMaxWidth(Math.max(1, this.width - 32));
            this.layout.arrangeElements();
        }
    }

    @Override
    public void tick() {
        WorldgenBenchmark.Report report = WorldgenBenchmark.status().report();
        boolean differences = !WorldgenBenchmark.isRunning() && report != null
            && (!report.noiseDifferences().isEmpty() || !report.fullDifferences().isEmpty());
        boolean enterWorld = !WorldgenBenchmark.isRunning() && report != null && !report.fullDifferences().isEmpty();
        if (differences != this.showDifferences || enterWorld != this.showEnterWorld) {
            this.rebuildWidgets();
        } else {
            this.actionButton.setMessage(WorldgenBenchmark.isRunning() ? CommonComponents.GUI_CANCEL : CommonComponents.GUI_DONE);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        MutableComponent message = Component.empty();
        for (FormattedLine line : this.lines()) {
            if (!message.getSiblings().isEmpty()) message.append("\n");
            message.append(line.text().copy().withStyle(style -> style.withColor(line.color())));
        }
        this.body.setMessage(message);
        this.layout.arrangeElements();
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (!WorldgenBenchmark.isRunning()) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !WorldgenBenchmark.isRunning();
    }

    private List<FormattedLine> lines() {
        WorldgenBenchmark.Status status = WorldgenBenchmark.status();
        List<FormattedLine> lines = new ArrayList<>();
        if (status.phase() == WorldgenBenchmark.Phase.COMPLETE && status.report() != null) {
            WorldgenBenchmark.Report report = status.report();
            double noiseBlockMatch = report.totalBlocks() == 0 ? 0.0D : (double) report.noiseMatchingBlocks() * 100.0D / (double) report.totalBlocks();
            double noiseChunkMatch = report.chunks() == 0 ? 0.0D : (double) report.noiseExactChunks() * 100.0D / (double) report.chunks();
            double fullBlockMatch = report.totalBlocks() == 0 ? 0.0D : (double) report.fullMatchingBlocks() * 100.0D / (double) report.totalBlocks();
            double fullChunkMatch = report.chunks() == 0 ? 0.0D : (double) report.fullExactChunks() * 100.0D / (double) report.chunks();
            long vanillaPreparationNanos = Math.max(0L, report.vanillaTotalNanos() - report.vanillaGenerationNanos());
            long adrenalinePreparationNanos = Math.max(0L, report.adrenalineTotalNanos() - report.adrenalineGenerationNanos());
            double generationSpeedup = report.generationSpeedPercent() - 100.0D;
            double totalSpeedup = report.totalSpeedPercent() - 100.0D;
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.seed", report.seed()), 0xAAAAAA));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.spawn_zone", report.spawnZoneRadius()), 0xAAAAAA));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.sample", report.chunks(), report.totalBlocks()), 0xAAAAAA));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.noise_block_match", format(noiseBlockMatch)), noiseBlockMatch == 100.0D ? 0x55FF55 : 0xFFFF55));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.noise_chunk_match", format(noiseChunkMatch), report.noiseExactChunks(), report.chunks()), noiseChunkMatch == 100.0D ? 0x55FF55 : 0xFFFF55));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.full_block_match", format(fullBlockMatch)), fullBlockMatch == 100.0D ? 0x55FF55 : 0xFFFF55));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.full_chunk_match", format(fullChunkMatch), report.fullExactChunks(), report.chunks()), fullChunkMatch == 100.0D ? 0x55FF55 : 0xFFFF55));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.vanilla_times", formatMillis(vanillaPreparationNanos), formatMillis(report.vanillaGenerationNanos()), formatMillis(report.vanillaTotalNanos())), 0xE0E0E0));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.adrenaline_times", formatMillis(adrenalinePreparationNanos), formatMillis(report.adrenalineGenerationNanos()), formatMillis(report.adrenalineTotalNanos())), 0xE0E0E0));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.generation_speed", format(report.generationSpeedPercent()), format(generationSpeedup)), generationSpeedup >= 0.0D ? 0x55FF55 : 0xFF5555));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.total_speed", format(report.totalSpeedPercent()), format(totalSpeedup)), totalSpeedup >= 0.0D ? 0x55FF55 : 0xFF5555));
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.report", report.differenceReport()), 0xAAAAAA));
            return lines;
        }
        if (status.phase() == WorldgenBenchmark.Phase.FAILED) {
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.failed"), 0xFF5555));
            lines.add(new FormattedLine(Component.literal(status.error() == null ? "Unknown failure" : status.error()), 0xFFAAAA));
            return lines;
        }
        if (status.phase() == WorldgenBenchmark.Phase.CANCELLED) {
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.cancelled"), 0xFFFF55));
            return lines;
        }

        Component passName = Component.translatable(WorldgenBenchmark.isAdrenalinePass() ? "gui.adrenaline.benchmark.adrenaline" : "gui.adrenaline.benchmark.vanilla");
        String phaseKey = switch (status.phase()) {
            case STARTING_VANILLA, STARTING_ADRENALINE -> "gui.adrenaline.benchmark.starting";
            case WARMING -> "gui.adrenaline.benchmark.warming";
            case GENERATING -> "gui.adrenaline.benchmark.generating";
            case COMPARING_NOISE -> "gui.adrenaline.benchmark.comparing_noise";
            case COMPARING_FULL -> "gui.adrenaline.benchmark.comparing_full";
            case CLEANING -> "gui.adrenaline.benchmark.cleaning";
            case CANCELLING -> "gui.adrenaline.benchmark.cancelling";
            default -> "gui.adrenaline.benchmark.starting";
        };
        lines.add(new FormattedLine(Component.translatable(phaseKey, passName), 0xFFFF55));
        if (status.totalChunks() > 0) {
            lines.add(new FormattedLine(Component.translatable("gui.adrenaline.benchmark.progress", status.completedChunks(), status.totalChunks()), 0xE0E0E0));
        }
        return lines;
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static String formatMillis(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / 1_000_000.0D);
    }

    private record FormattedLine(Component text, int color) {
    }
}
