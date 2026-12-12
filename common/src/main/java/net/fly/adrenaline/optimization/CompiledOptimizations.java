package net.fly.adrenaline.optimization;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.optimization.OptimizationRegistry.Implementation;
import net.fly.adrenaline.platform.BuildTarget;

public final class CompiledOptimizations {

    private static final String MIXIN_PACKAGE = "net.fly.adrenaline.mixin.";
    private final BuildTarget target;
    private final boolean[] available = new boolean[Optimization.values().length];
    private final Implementation[] implementations = new Implementation[Optimization.values().length];
    private final Set<String> knownMixins;
    private final Set<String> activeMixins;

    CompiledOptimizations(BuildTarget target, Collection<OptimizationRegistry.Definition> definitions) {
        this.target = Objects.requireNonNull(target);
        Set<String> knownMixins = new HashSet<>();
        Set<String> activeMixins = new HashSet<>();
        for (OptimizationRegistry.Definition definition : definitions) {
            Implementation selected = null;
            for (Implementation implementation : definition.implementations()) {
                addMixins(knownMixins, implementation.mixins());
                if (!implementation.targets().test(target)) continue;
                if (selected != null) {
                    throw new IllegalStateException("Overlapping implementations for " + definition.optimization() + " on " + target);
                }
                selected = implementation;
            }
            int index = definition.optimization().ordinal();
            this.available[index] = selected != null;
            this.implementations[index] = selected;
            if (selected != null) addMixins(activeMixins, selected.mixins());
        }
        this.knownMixins = Set.copyOf(knownMixins);
        this.activeMixins = Set.copyOf(activeMixins);
    }

    public BuildTarget target() {
        return this.target;
    }

    public boolean supports(Optimization optimization) {
        return this.available[optimization.ordinal()];
    }

    public Optional<Implementation> implementation(Optimization optimization) {
        return Optional.ofNullable(this.implementations[optimization.ordinal()]);
    }

    public boolean appliesMixin(String className) {
        return !this.knownMixins.contains(className) || this.activeMixins.contains(className);
    }

    private static void addMixins(Set<String> destination, Collection<String> mixins) {
        for (String mixin : mixins) {
            destination.add(mixin.startsWith(MIXIN_PACKAGE) ? mixin : MIXIN_PACKAGE + mixin);
        }
    }
}
