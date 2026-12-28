package net.fly.adrenaline.natives;

import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeGroups {
    private static final NativeGroup PERLIN = NativeGroup.operation(Feature.PERLIN);
    private static final NativeGroup BLENDED = NativeGroup.operation(Feature.BLENDED_NOISE);
    private static final NativeGroup DENSITY = NativeGroup.operation(Feature.DENSITY);
    public static final NativeGroup PERLIN_DENSITY = NativeGroup.combine(PERLIN, DENSITY);
    public static final NativeGroup BLENDED_DENSITY = NativeGroup.combine(BLENDED, DENSITY);
    public static final NativeGroup NOISE = NativeGroup.combine(PERLIN, BLENDED, DENSITY);
    public static final NativeGroup GEODE = NativeGroup.combine(PERLIN, NativeGroup.operation(Feature.GEODE));

    private NativeGroups() {}
}
