package net.fly.adrenaline.natives;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeGroupStats {
    private static final int SAMPLERS = bit(Feature.PERLIN) | bit(Feature.BLENDED_NOISE);
    private static final int NOISE_GROUP = SAMPLERS | bit(Feature.DENSITY);

    private final String name;
    private final AtomicInteger used = new AtomicInteger();
    private final AtomicInteger grouped = new AtomicInteger();

    public NativeGroupStats(String status) {
        this.name = status.substring(status.indexOf(':') + 1).toUpperCase(Locale.ROOT);
    }

    public String name() {
        return name;
    }

    public void reset() {
        used.set(0);
        grouped.set(0);
    }

    private static int bit(Feature feature) {
        return 1 << feature.ordinal();
    }

    private static void include(AtomicInteger flags, int mask) {
        if ((flags.getOpaque() & mask) != mask) flags.getAndUpdate(value -> value | mask);
    }

    void record(Feature feature) {
        include(used, bit(feature));
    }

    void recordNoiseGroup(boolean perlin, boolean blended) {
        if (!perlin && !blended) return;
        int members = bit(Feature.DENSITY);
        if (perlin) members |= bit(Feature.PERLIN);
        if (blended) members |= bit(Feature.BLENDED_NOISE);
        include(grouped, members);
    }

    public List<String> lines() {
        int members = grouped.get();
        int active = used.get() | members;
        boolean noiseGroup = members != 0 || name.equals("NOISE") || name.equals("STRUCTURE_STARTS");
        int possible = active | switch (name) {
            case "NOISE" -> bit(Feature.AQUIFER) | bit(Feature.TERRAIN) | bit(Feature.BEARDIFIER);
            case "SURFACE" -> bit(Feature.SURFACE) | bit(Feature.PERLIN) | bit(Feature.DENSITY);
            case "FEATURES" -> bit(Feature.GEODE);
            default -> 0;
        };
        if (noiseGroup) possible |= NOISE_GROUP;

        Set<String> blockers = new TreeSet<>();
        for (Feature feature : Feature.values()) {
            if ((possible & bit(feature)) == 0) continue;
            Optimization operation = operation(feature);
            if (operation == null || !BuildConfig.supports(operation)) {
                possible &= ~bit(feature);
            } else if ((active & bit(feature)) == 0) {
                blockers.addAll(OptimizationTakeoverRegistry.controllers(operation));
                switch (feature) {
                    case GEODE, CLIMATE -> blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.NATIVE_PERLIN));
                    case AQUIFER -> blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.AQUIFER));
                    case BLENDED_NOISE -> blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.NOISE_SLICES));
                    default -> {}
                }
            }
        }
        if (possible == 0) return List.of("No native groups for " + name + ".");
        List<String> lines = new ArrayList<>();
        lines.add(line(0, Integer.bitCount(active & possible & ~members), Integer.bitCount(possible), blockers));
        if (noiseGroup && BuildConfig.supports(Optimization.NOISE_SLICES)
            && (possible & bit(Feature.DENSITY)) != 0 && (possible & SAMPLERS) != 0) {
            lines.add(line(1, members == 0 ? 0 : 1, 1, members == 0 ? noiseBlockers() : Set.of()));
        }
        return lines;
    }

    private Optimization operation(Feature feature) {
        return switch (feature) {
            case PERLIN -> name.equals("SURFACE") ? Optimization.NATIVE_SURFACE_NOISE : Optimization.NATIVE_PERLIN;
            case BLENDED_NOISE -> Optimization.NATIVE_BLENDED_NOISE;
            case DENSITY -> Optimization.NATIVE_DENSITY;
            case AQUIFER -> Optimization.NATIVE_AQUIFER;
            case TERRAIN -> Optimization.SECTION_TERRAIN;
            case BEARDIFIER -> Optimization.BEARDIFIER;
            case CLIMATE -> Optimization.BIOME_CLIMATE;
            case GEODE -> Optimization.GEODE_FILTER;
            case SURFACE -> Optimization.NATIVE_SURFACE_RULES;
            case NOISE_GROUP, NOISE_DATA -> null;
        };
    }

    private static Set<String> noiseBlockers() {
        Set<String> blockers = new TreeSet<>();
        blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.NOISE_SLICES));
        blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.NATIVE_DENSITY));
        if (OptimizationTakeoverRegistry.isControlled(Optimization.NATIVE_PERLIN)
            && OptimizationTakeoverRegistry.isControlled(Optimization.NATIVE_BLENDED_NOISE)) {
            blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.NATIVE_PERLIN));
            blockers.addAll(OptimizationTakeoverRegistry.controllers(Optimization.NATIVE_BLENDED_NOISE));
        }
        return blockers;
    }

    private static String line(int level, int count, int total, Set<String> blockers) {
        return "Group " + level + ": " + count + " (out of " + total + ")"
            + (blockers.isEmpty() ? "" : " (Blockers: " + String.join(", ", blockers) + ")");
    }
}
