package net.fly.adrenaline.platform;

import java.util.Objects;

public record BuildTarget(MinecraftVersion minecraft, ModLoader loader) {

    public BuildTarget {
        Objects.requireNonNull(minecraft);
        Objects.requireNonNull(loader);
    }

    public static BuildTarget of(String minecraft, String loader) {
        return new BuildTarget(MinecraftVersion.parse(minecraft), ModLoader.parse(loader));
    }
}
