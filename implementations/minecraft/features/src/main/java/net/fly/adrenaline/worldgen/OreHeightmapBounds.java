package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import net.fly.adrenaline.mixin.MixinHeightmapAccessor;
import net.fly.adrenaline.natives.NativeOreBounds;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

public final class OreHeightmapBounds {
    private static final boolean ORIGINAL = originalPlacement()
        && unmodified(WorldGenRegion.class, int.class, Heightmap.Types.class, int.class, int.class)
        && unmodified(WorldGenRegion.class.getDeclaredMethods(), boolean.class, int.class, int.class)
        && unmodified(ChunkAccess.class, int.class, Heightmap.Types.class, int.class, int.class)
        && unmodified(ProtoChunk.class, int.class, Heightmap.Types.class, int.class, int.class)
        && unmodified(Heightmap.class, int.class, int.class, int.class)
        && unmodified(SimpleBitStorage.class, int.class, int.class)
        && unmodified(SimpleBitStorage.class, long[].class)
        && unmodified(SimpleBitStorage.class, int.class);

    private OreHeightmapBounds() {}

    public static int test(WorldGenLevel level, int minX, int minY, int minZ, int width) {
        if (!ORIGINAL || level.getClass() != WorldGenRegion.class || width < 1 || width > 64
            || (long) minX + width > Integer.MAX_VALUE || (long) minZ + width > Integer.MAX_VALUE) return -1;
        int maxX = minX + width;
        int maxZ = minZ + width;
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) if (!level.hasChunk(cx, cz)) return -1;
        }
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                ChunkAccess chunk = level.getChunk(cx, cz);
                if (chunk.getClass() != ProtoChunk.class) return -1;
                Heightmap map = null;
                for (var entry : chunk.getHeightmaps()) {
                    if (entry.getKey() == Heightmap.Types.OCEAN_FLOOR_WG) { map = entry.getValue(); break; }
                }
                if (map == null || map.getClass() != Heightmap.class
                    || !(((MixinHeightmapAccessor) map).adrenaline$getData() instanceof SimpleBitStorage data)
                    || data.getSize() != 256) return -1;
                long threshold = (long) minY - chunk.getMinBuildHeight();
                if (threshold <= 0) return 1;
                if (threshold > Integer.MAX_VALUE) continue;
                int result = NativeOreBounds.test(data.getRaw(), data.getBits(), Math.max(0, minX - (cx << 4)),
                    Math.min(15, maxX - (cx << 4)), Math.max(0, minZ - (cz << 4)), Math.min(15, maxZ - (cz << 4)), (int) threshold);
                if (result != 0) return result;
            }
        }
        return 0;
    }

    private static boolean unmodified(Class<?> type, Class<?> result, Class<?>... parameters) {
        return unmodified(type.getMethods(), result, parameters);
    }

    private static boolean unmodified(Method[] methods, Class<?> result, Class<?>... parameters) {
        boolean found = false;
        for (var method : methods) {
            if (method.getReturnType() == result && Arrays.equals(method.getParameterTypes(), parameters)) {
                found = true;
                if (SurfaceRuleHooks.hookedWithEffects(method.getDeclaringClass(), method.getName()
                    + MethodType.methodType(result, parameters).descriptorString())) return false;
            }
        }
        return found;
    }

    private static boolean originalPlacement() {
        String place = null;
        String body = null;
        for (var method : OreFeature.class.getDeclaredMethods()) {
            if (method.getReturnType() != boolean.class) continue;
            String key = method.getName() + MethodType.methodType(boolean.class, method.getParameterTypes()).descriptorString();
            if (Arrays.equals(method.getParameterTypes(), new Class<?>[] {FeaturePlaceContext.class})) place = key;
            if (Arrays.equals(method.getParameterTypes(), new Class<?>[] {WorldGenLevel.class, RandomSource.class, OreConfiguration.class,
                double.class, double.class, double.class, double.class, double.class, double.class,
                int.class, int.class, int.class, int.class, int.class})) body = key;
        }
        return place != null && body != null && !SurfaceRuleHooks.hookedOutside(OreFeature.class, place, Set.of(body));
    }
}
