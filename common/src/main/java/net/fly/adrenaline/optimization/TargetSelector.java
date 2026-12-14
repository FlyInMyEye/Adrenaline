package net.fly.adrenaline.optimization;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import net.fly.adrenaline.platform.BuildTarget;
import net.fly.adrenaline.platform.MinecraftVersion;
import net.fly.adrenaline.platform.ModLoader;

public final class TargetSelector implements Predicate<BuildTarget> {

    private final Set<BuildTarget> allowed;

    private TargetSelector(Set<BuildTarget> allowed) {
        this.allowed = Set.copyOf(allowed);
    }

    public static TargetSelector targets(BuildTarget... targets) {
        return new TargetSelector(Set.of(targets));
    }

    public static TargetSelector parse(String... specifications) {
        Set<BuildTarget> allowed = new HashSet<>();
        for (String specification : specifications) {
            String[] parts = specification.split("/", -1);
            if (parts.length != 2) throw new IllegalArgumentException("Invalid build target: " + specification);
            MinecraftVersion minecraft = MinecraftVersion.parse(parts[0]);
            if (!parts[0].equals(minecraft.toString())) throw new IllegalArgumentException("Noncanonical Minecraft version: " + parts[0]);
            ModLoader[] loaders = parts[1].equals("all") ? ModLoader.values() : new ModLoader[] {ModLoader.parse(parts[1])};
            for (ModLoader loader : loaders) {
                if (!parts[1].equals("all") && !parts[1].equals(loader.name().toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Noncanonical loader identifier: " + parts[1]);
                }
                allowed.add(new BuildTarget(minecraft, loader));
            }
        }
        return new TargetSelector(allowed);
    }

    @Override
    public boolean test(BuildTarget target) {
        return this.allowed.contains(target);
    }
}
