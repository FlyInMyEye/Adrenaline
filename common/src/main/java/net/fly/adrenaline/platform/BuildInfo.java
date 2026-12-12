package net.fly.adrenaline.platform;

import java.util.ServiceLoader;

public interface BuildInfo {

    boolean debug();

    BuildTarget target();

    static BuildInfo current() {
        return Holder.CURRENT;
    }

    final class Holder {
        private static final BuildInfo CURRENT = ServiceLoader.load(BuildInfo.class, BuildInfo.class.getClassLoader())
            .findFirst().orElseThrow(() -> new IllegalStateException("Adrenaline build metadata is missing"));

        private Holder() {
        }
    }
}
