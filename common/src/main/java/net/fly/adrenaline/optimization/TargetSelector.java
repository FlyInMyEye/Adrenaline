package net.fly.adrenaline.optimization;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fly.adrenaline.platform.BuildTarget;
import net.fly.adrenaline.platform.MinecraftVersion;
import net.fly.adrenaline.platform.ModLoader;

@FunctionalInterface
public interface TargetSelector extends Predicate<BuildTarget> {

    static TargetSelector targets(BuildTarget... targets) {
        Set<BuildTarget> allowed = Set.of(targets);
        return allowed::contains;
    }

    static TargetSelector versions(String... versions) {
        Set<MinecraftVersion> allowed = Arrays.stream(versions).map(MinecraftVersion::parse).collect(Collectors.toUnmodifiableSet());
        return target -> allowed.contains(target.minecraft());
    }

    static TargetSelector loaders(ModLoader... loaders) {
        Set<ModLoader> allowed = Set.of(loaders);
        return target -> allowed.contains(target.loader());
    }

    static TargetSelector between(String minimum, String maximum) {
        MinecraftVersion first = MinecraftVersion.parse(minimum);
        MinecraftVersion last = MinecraftVersion.parse(maximum);
        if (first.compareTo(last) >= 0) throw new IllegalArgumentException("Empty Minecraft version range");
        return target -> target.minecraft().compareTo(first) >= 0 && target.minecraft().compareTo(last) < 0;
    }

    @Override
    default TargetSelector and(Predicate<? super BuildTarget> other) {
        Objects.requireNonNull(other);
        return target -> this.test(target) && other.test(target);
    }

    @Override
    default TargetSelector or(Predicate<? super BuildTarget> other) {
        Objects.requireNonNull(other);
        return target -> this.test(target) || other.test(target);
    }

    @Override
    default TargetSelector negate() {
        return target -> !this.test(target);
    }
}
