package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.client.BackgroundWorldSave;
import net.fly.adrenaline.client.WorldCreationContextWaiter;
import net.fly.adrenaline.client.WorldDeletion;
import net.fly.adrenaline.client.WorldgenBenchmark;
import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.scheduler.ChunkJobScheduler;
import net.fly.adrenaline.util.EarlyWorldEntry;
import net.fly.adrenaline.util.WorldLoadCancellation;
import net.fly.adrenaline.util.WorldgenChunkPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraft {

    @Shadow
    private IntegratedServer singleplayerServer;

    @Shadow
    private boolean isLocalServer;

    @WrapMethod(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V")
    private void adrenaline$finishPreparationBeforeDisconnect(Screen screen, Operation<Void> original) {
        WorldCreationContextWaiter.runWorldTransition((Minecraft) (Object) this, () -> {
            BackgroundWorldSave.track(this.singleplayerServer);
            original.call(screen);
        });
    }

    @Inject(method = "doWorldLoad", at = @At("HEAD"))
    private void adrenaline$resetWorldLoadCancellation(
        String levelId,
        LevelStorageSource.LevelStorageAccess storageAccess,
        PackRepository packRepository,
        WorldStem worldStem,
        boolean newWorld,
        CallbackInfo ci
    ) {
        WorldCreationContextWaiter.beforeContextLoad((Minecraft) (Object) this);
        BackgroundWorldSave.awaitCompletion();
        if (BuildConfig.DEBUG) {
            WorldgenBenchmark.beforeWorldLoad(levelId);
        }
        boolean internalWorld = BuildConfig.DEBUG && WorldgenBenchmark.isBenchmarkLevel(levelId);
        if (newWorld && !internalWorld && AdrenalineConfig.showChunkPreview()) {
            WorldgenChunkPreview.begin();
        } else {
            WorldgenChunkPreview.end();
        }
        if (AdrenalineConfig.prepareWorldCreationContext() && !internalWorld && newWorld) {
            WorldCreationContextWaiter.beginWorldLoad();
            WorldCreationContextWaiter.consume();
        }
        EarlyWorldEntry.reset();
        WorldLoadCancellation.reset(levelId, newWorld);
    }

    @Inject(method = "destroy", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;close()V"))
    private void adrenaline$finishBackgroundSaveBeforeShutdown(CallbackInfo ci) {
        BackgroundWorldSave.awaitCompletion();
        WorldDeletion.awaitCompletion();
    }

    @Inject(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/server/IntegratedServer;isReady()Z"), cancellable = true)
    private void adrenaline$cancelWhileWaitingForServer(CallbackInfo ci) {
        this.adrenaline$cancelWorldLoad(ci);
    }

    @Inject(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER), cancellable = true)
    private void adrenaline$cancelAfterLoadingFrame(CallbackInfo ci) {
        this.adrenaline$cancelWorldLoad(ci);
    }

    @Inject(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/server/IntegratedServer;getConnection()Lnet/minecraft/server/network/ServerConnectionListener;"), cancellable = true)
    private void adrenaline$cancelBeforeConnecting(CallbackInfo ci) {
        this.adrenaline$cancelWorldLoad(ci);
    }

    @Redirect(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;clearLevel()V"))
    private void adrenaline$finishPreviousWorldBeforeLoading(Minecraft minecraft) {
        if (!BuildConfig.DEBUG || !WorldgenBenchmark.isBenchmarkCall()) {
            minecraft.clearLevel();
        }
        BackgroundWorldSave.awaitCompletion();
        ChunkJobScheduler.get().resume();
    }

    @Inject(
        method = "doWorldLoad",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/concurrent/atomic/AtomicReference;get()Ljava/lang/Object;",
            ordinal = 0
        ),
        cancellable = true
    )
    private void adrenaline$detachBenchmarkServer(
        String levelId,
        LevelStorageSource.LevelStorageAccess storageAccess,
        PackRepository packRepository,
        WorldStem worldStem,
        boolean newWorld,
        CallbackInfo ci
    ) {
        if (BuildConfig.DEBUG && WorldgenBenchmark.isBenchmarkCall()) {
            WorldgenBenchmark.detachWorldLoad(this.singleplayerServer);
            this.singleplayerServer = null;
            this.isLocalServer = false;
            ci.cancel();
        }
    }

    @Inject(method = "doWorldLoad", at = @At("RETURN"))
    private void adrenaline$exitWorldLoad(
        String levelId,
        LevelStorageSource.LevelStorageAccess storageAccess,
        PackRepository packRepository,
        WorldStem worldStem,
        boolean newWorld,
        CallbackInfo ci
    ) {
        if (BuildConfig.DEBUG) {
            WorldgenBenchmark.exitWorldLoad(levelId);
        }
        if ((!BuildConfig.DEBUG || !WorldgenBenchmark.isBenchmarkLevel(levelId)) && newWorld) {
            WorldCreationContextWaiter.finishWorldLoad();
        }
    }

    private void adrenaline$cancelWorldLoad(CallbackInfo ci) {
        if (!WorldLoadCancellation.isRequested()) {
            return;
        }
        if (WorldLoadCancellation.isClientHandled()) {
            ci.cancel();
            return;
        }
        Minecraft minecraft = (Minecraft) (Object) this;
        String levelToDelete = WorldLoadCancellation.levelToDelete();
        IntegratedServer server = minecraft.getSingleplayerServer();
        this.singleplayerServer = null;
        this.isLocalServer = false;
        if (server != null) {
            BackgroundWorldSave.detach(server);
        }
        minecraft.setScreen(new TitleScreen());
        if (levelToDelete != null) {
            WorldDeletion.deleteAsync(minecraft, server, levelToDelete);
        }
        ci.cancel();
    }
}
