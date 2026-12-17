package net.fly.adrenaline.client;

import com.mojang.datafixers.util.Either;
import net.fly.adrenaline.client.WorldgenBenchmark.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

final class ClientVersionAccess {

    private ClientVersionAccess() {
    }

    static Screen messageScreen(Component message) {
        return new GenericDirtMessageScreen(message);
    }

    static ResourceLocation resourceLocation(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    static float partialTick(Minecraft minecraft) {
        return minecraft.getFrameTime();
    }

    static void createDebugWorld(Minecraft minecraft, String id, LevelSettings settings, long seed) {
        minecraft.createWorldOpenFlows().createFreshLevel(id, settings, new WorldOptions(seed, true, false),
            WorldPresets::createNormalWorldDimensions);
    }

    static ChunkStatus comparisonStatus(Phase phase) {
        return phase == Phase.COMPARING_NOISE ? ChunkStatus.NOISE : ChunkStatus.FULL;
    }

    static ChunkAccess requireChunk(Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure> result) {
        return result.left().orElseThrow(() -> new IllegalStateException("Chunk generation failed"));
    }
}
