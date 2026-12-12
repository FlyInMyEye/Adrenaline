package net.fly.adrenaline.platform;

import java.util.Locale;

public enum ModLoader {
    FABRIC,
    FORGE,
    NEOFORGE;

    public static ModLoader parse(String loader) {
        return valueOf(loader.toUpperCase(Locale.ROOT));
    }
}
