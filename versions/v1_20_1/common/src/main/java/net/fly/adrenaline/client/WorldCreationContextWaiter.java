package net.fly.adrenaline.client;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.GlobalCommon;
import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.mixin.MixinMinecraftFrameInvoker;
import net.fly.adrenaline.scheduler.ChunkJobScheduler;
import net.fly.adrenaline.util.WorldgenPreparation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldLoader;

public final class WorldCreationContextWaiter {

    private static CompletableFuture<WorldCreationContext> future;
    private static CompletableFuture<Void> preparation = CompletableFuture.completedFuture(null);
    private static final Executor APPLY_EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Adrenaline data reload");
        thread.setDaemon(true);
        return thread;
    });
    private static boolean worldTransition;
    private static boolean worldLoadActive;
    private static boolean capturingPreload;

    private WorldCreationContextWaiter() {
    }

    public static void tick(Minecraft minecraft) {
        if (!minecraft.isRunning() || worldTransition || !ClientResourceReloadState.isReady()
            || BuildConfig.DEBUG && WorldgenBenchmark.isRunning()) {
            return;
        }
        if (!AdrenalineConfig.prepareWorldCreationContext()) {
            consume();
            return;
        }
        if (minecraft.getSingleplayerServer() == null && !BackgroundWorldSave.isRunning()
            && ChunkJobScheduler.get().isDrained() && !WorldgenPreparation.isPreparing()
            && (minecraft.screen instanceof TitleScreen || minecraft.screen instanceof SelectWorldScreen) && canPreload()) {
            preload(minecraft);
        }
    }

    public static boolean isPreparing() {
        return isPreloading() || WorldgenPreparation.isPreparing();
    }

    public static void beforeContextLoad(Minecraft minecraft) {
        boolean previous = worldTransition;
        worldTransition = true;
        try {
            if (isPreparing()) {
                Screen previousScreen = minecraft.screen;
                Screen waiting = new GenericDirtMessageScreen(Component.translatable("createWorld.preparing"));
                minecraft.setScreen(waiting);
                try {
                    minecraft.managedBlock(() -> {
                        if (!isPreparing()) {
                            return true;
                        }
                        ((MixinMinecraftFrameInvoker) minecraft).adrenaline$runTick(false);
                        return false;
                    });
                } finally {
                    if (minecraft.screen == waiting) {
                        minecraft.setScreen(previousScreen);
                    }
                }
            }
            BackgroundWorldSave.awaitCompletion();
            if (minecraft.getSingleplayerServer() == null) {
                minecraft.managedBlock(() -> {
                    if (ChunkJobScheduler.get().isDrained()) {
                        return true;
                    }
                    ((MixinMinecraftFrameInvoker) minecraft).adrenaline$runTick(false);
                    return false;
                });
            }
        } finally {
            worldTransition = previous;
        }
    }

    public static void runWorldTransition(Minecraft minecraft, Runnable transition) {
        boolean previous = worldTransition;
        worldTransition = true;
        try {
            if (!previous && minecraft.isRunning()) {
                beforeContextLoad(minecraft);
            }
            transition.run();
        } finally {
            worldTransition = previous;
        }
    }

    public static WorldCreationContext get() {
        CompletableFuture<WorldCreationContext> current = future;
        return current != null && current.isDone() && !current.isCompletedExceptionally() ? current.getNow(null) : null;
    }

    public static void set(WorldCreationContext context) {
        future = CompletableFuture.completedFuture(context);
        prepare(context);
    }

    private static void prepare(WorldCreationContext context) {
        WorldgenPreparation.prepare(context.selectedDimensions().overworld(), context.worldgenLoadContext(), context.options().seed());
    }

    public static boolean isPreloading() {
        return (future != null && !future.isDone()) || !preparation.isDone();
    }

    public static boolean canPreload() {
        return !worldLoadActive && future == null;
    }

    public static boolean isCapturingPreload() {
        return capturingPreload;
    }

    public static void preload(Minecraft minecraft) {
        if (!canPreload()) {
            return;
        }
        capturingPreload = true;
        try {
            CreateWorldScreen.openFresh(minecraft, minecraft.screen);
        } finally {
            capturingPreload = false;
        }
        CompletableFuture<WorldCreationContext> current = future;
        if (current == null) {
            return;
        }
        preparation = current.handleAsync((context, failure) -> {
            if (future == current) {
                if (failure == null) {
                    prepare(context);
                } else {
                    GlobalCommon.LOGGER.warn("Failed to prepare world creation context", failure);
                }
            }
            return null;
        }, minecraft);
    }

    @SuppressWarnings("unchecked")
    public static <D, R> CompletableFuture<R> load(
        WorldLoader.InitConfig initConfig,
        WorldLoader.WorldDataSupplier<D> dataSupplier,
        WorldLoader.ResultFactory<D, R> resultFactory,
        Executor backgroundExecutor,
        Executor gameExecutor
    ) {
        if (future == null || future.isCompletedExceptionally()) {
            future = (CompletableFuture<WorldCreationContext>) (CompletableFuture<?>) CompletableFuture.supplyAsync(
                () -> WorldLoader.load(initConfig, dataSupplier, resultFactory, backgroundExecutor, APPLY_EXECUTOR),
                backgroundExecutor
            ).thenCompose(current -> current).thenApplyAsync(context -> context, gameExecutor);
        }
        return (CompletableFuture<R>) (CompletableFuture<?>) future;
    }

    public static void consume() {
        if (!isPreloading()) {
            future = null;
        }
    }

    public static void beginWorldLoad() {
        worldLoadActive = true;
    }

    public static void finishWorldLoad() {
        worldLoadActive = false;
    }
}
