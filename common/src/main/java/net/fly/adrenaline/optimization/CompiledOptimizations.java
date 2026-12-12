package net.fly.adrenaline.optimization;

import java.util.Collection;
import java.util.Objects;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.platform.BuildTarget;

public final class CompiledOptimizations {

    private final BuildTarget target;
    private final boolean[] available = new boolean[Optimization.values().length];

    CompiledOptimizations(BuildTarget target, Collection<OptimizationRegistry.Definition> definitions) {
        this.target = Objects.requireNonNull(target);
        for (OptimizationRegistry.Definition definition : definitions) {
            this.available[definition.optimization().ordinal()] = definition.targets().test(target);
        }
    }

    public BuildTarget target() {
        return this.target;
    }

    public boolean supports(Optimization optimization) {
        return this.available[optimization.ordinal()];
    }
}
