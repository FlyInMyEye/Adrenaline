package net.fly.adrenaline.natives;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeGroupStats {

    private final String name;
    private final AtomicInteger used = new AtomicInteger();
    private final AtomicReference<NativeGroup> grouped = new AtomicReference<>();

    public NativeGroupStats(String status) {
        this.name = status.substring(status.indexOf(':') + 1).toUpperCase(Locale.ROOT);
    }

    public String name() {
        return name;
    }

    public void reset() {
        used.set(0);
        grouped.set(null);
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
        if (perlin || blended) recordGroup(perlin && blended ? NativeGroups.NOISE : perlin ? NativeGroups.PERLIN_DENSITY : NativeGroups.BLENDED_DENSITY);
    }

    void recordGroup(NativeGroup next) {
        include(used, next.members());
        NativeGroup current = grouped.get();
        while (current == null || Integer.bitCount(current.members()) < Integer.bitCount(next.members())) {
            if (grouped.compareAndSet(current, next)) return;
            current = grouped.get();
        }
    }

    public List<String> lines() {
        NativeGroup current = grouped.get();
        int members = current == null ? 0 : current.members();
        int active = used.get() | members;
        NativeGroup available = switch (name) {
            case "NOISE", "STRUCTURE_STARTS" -> NativeGroups.NOISE;
            case "FEATURES" -> NativeGroups.GEODE;
            default -> current;
        };
        int possible = active | switch (name) {
            case "NOISE" -> bit(Feature.AQUIFER) | bit(Feature.TERRAIN) | bit(Feature.BEARDIFIER);
            case "SURFACE" -> bit(Feature.SURFACE) | bit(Feature.PERLIN) | bit(Feature.DENSITY);
            case "FEATURES" -> bit(Feature.GEODE) | bit(Feature.ORE_BOUNDS) | bit(Feature.ORE_CANDIDATES) | bit(Feature.FEATURE_PROGRAM);
            default -> 0;
        };
        if (available != null) possible |= available.members();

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
        if (available != null && Integer.bitCount(available.members() & possible) >= 2) {
            int[] totals = new int[available.level() + 1];
            available.count(totals);
            for (int level = 1; level < totals.length; level++) {
                lines.add(line(level, current != null && current.level() == level ? 1 : 0, totals[level],
                    current == null ? blockers : Set.of()));
            }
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
            case ORE_BOUNDS -> Optimization.ORE_BOUNDS;
            case ORE_CANDIDATES -> Optimization.ORE_CANDIDATES;
            case FEATURE_PROGRAM -> Optimization.NATIVE_FEATURE_PROGRAMS;
            case SURFACE -> Optimization.NATIVE_SURFACE_RULES;
            case NOISE_GROUP, NOISE_BATCH, NOISE_DATA -> null;
        };
    }

    private static String line(int level, int count, int total, Set<String> blockers) {
        return "Group " + level + ": " + count + " (out of " + total + ")"
            + (blockers.isEmpty() ? "" : " (Blockers: " + String.join(", ", blockers) + ")");
    }
}
