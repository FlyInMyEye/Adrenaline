package net.fly.adrenaline.client;

import net.fly.adrenaline.client.WorldgenBenchmark.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

final class ClientVersionAccess {

    private ClientVersionAccess() {
    }

    static Screen messageScreen(Component message) {
        return new GenericMessageScreen(message);
    }

    static ResourceLocation resourceLocation(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    static float partialTick(Minecraft minecraft) {
        return minecraft.getTimer().getGameTimeDeltaPartialTick(true);
    }

    static void createDebugWorld(Minecraft minecraft, String id, LevelSettings settings, long seed) {
        minecraft.createWorldOpenFlows().createFreshLevel(id, settings, new WorldOptions(seed, true, false),
            WorldPresets::createNormalWorldDimensions, minecraft.screen);
    }

    static ChunkStatus comparisonStatus(Phase phase) {
        return phase == Phase.COMPARING_NOISE ? ChunkStatus.NOISE : ChunkStatus.FULL;
    }

    static ChunkAccess requireChunk(ChunkResult<ChunkAccess> result) {
        return result.orElseThrow(() -> new IllegalStateException("Chunk generation failed"));
    }
}
