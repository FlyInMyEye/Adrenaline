package net.fly.adrenaline.util;

import net.fly.adrenaline.BuildConfig;
import net.minecraft.server.MinecraftServer;

public final class WorldgenBenchmarkState {

    private static volatile boolean active;
    private static volatile MinecraftServer server;
    private static volatile int spawnZoneRadius;

    private WorldgenBenchmarkState() {
    }

    public static void begin(int radius) {
        server = null;
        spawnZoneRadius = radius;
        active = true;
    }

    public static void attach(MinecraftServer detachedServer) {
        server = detachedServer;
    }

    public static boolean isServer(MinecraftServer candidate) {
        if (BuildConfig.DEBUG && active && server == null) {
            server = candidate;
        }
        return BuildConfig.DEBUG && active && server == candidate;
    }

    public static int spawnZoneRadius() {
        return spawnZoneRadius;
    }

    public static void end() {
        active = false;
        server = null;
        spawnZoneRadius = 0;
    }
}
