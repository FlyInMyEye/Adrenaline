package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Set;
import java.util.function.Function;
import net.fly.adrenaline.natives.NativeOreCandidates;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BulkSectionAccess;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration.TargetBlockState;

public final class OreCandidates {
    private static final boolean ORIGINAL = originalGeometry() && originalHeight();
    private static final ThreadLocal<ArrayDeque<int[]>> BUFFERS = ThreadLocal.withInitial(ArrayDeque::new);

    private OreCandidates() {}

    public static boolean available(WorldGenLevel level, int size, long volume) {
        return ORIGINAL && level.getClass() == WorldGenRegion.class && size >= 64 && size <= 128 && volume > 0 && volume <= 262144;
    }

    public static Boolean place(WorldGenLevel level, RandomSource random, OreConfiguration config, double[] spheres,
                                int minX, int minY, int minZ, int width, int height, BlockPos.MutableBlockPos position, OreTargets targets) {
        long volume = (long) width * width * height;
        if (!available(level, config.size, volume) || width < 1 || height < 1 || width > 128 || height > 128) return null;
        ArrayDeque<int[]> buffers = BUFFERS.get();
        int[] points = buffers.pollFirst();
        if (points == null || points.length < volume) points = new int[(int) volume];
        try {
            int count = NativeOreCandidates.generate(spheres, minX, minY, minZ, width, height,
                level.getMinBuildHeight(), level.getMaxBuildHeight(), points);
            if (count < 0) return null;
            int placed = 0;
            try (BulkSectionAccess sections = new BulkSectionAccess(level)) {
                Function<BlockPos, BlockState> states = sections::getBlockState;
                for (int i = 0; i < count; i++) {
                    int index = points[i];
                    int x = minX + (index & 127);
                    int y = minY + ((index >>> 7) & 127);
                    int z = minZ + (index >>> 14);
                    position.set(x, y, z);
                    if (!level.ensureCanWrite(position)) continue;
                    var section = sections.getSection(position);
                    if (section == null) continue;
                    BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                    var matching = targets == null || !targets.matching(config.targetStates)
                        ? config.targetStates.iterator() : targets.iterator(state);
                    while (matching.hasNext()) {
                        TargetBlockState target = matching.next();
                        if (OreFeature.canPlaceOre(state, states, random, config, target, position)) {
                            section.setBlockState(x & 15, y & 15, z & 15, target.state, false);
                            placed++;
                            break;
                        }
                    }
                }
            }
            return placed > 0;
        } finally {
            buffers.addFirst(points);
        }
    }

    private static boolean originalGeometry() {
        String body = null;
        String check = null;
        for (var method : OreFeature.class.getDeclaredMethods()) {
            if (method.getReturnType() != boolean.class || method.getName().contains("$")) continue;
            Class<?>[] parameters = method.getParameterTypes();
            String key = method.getName() + MethodType.methodType(boolean.class, parameters).descriptorString();
            if (Arrays.equals(parameters, new Class<?>[] {WorldGenLevel.class, RandomSource.class, OreConfiguration.class,
                double.class, double.class, double.class, double.class, double.class, double.class,
                int.class, int.class, int.class, int.class, int.class})) body = key;
            if (Arrays.equals(parameters, new Class<?>[] {BlockState.class, Function.class, RandomSource.class,
                OreConfiguration.class, TargetBlockState.class, BlockPos.MutableBlockPos.class})) check = key;
        }
        return body != null && check != null && !SurfaceRuleHooks.hookedOutside(OreFeature.class, body, Set.of(check));
    }

    private static boolean originalHeight() {
        try {
            for (var contract : LevelHeightAccessor.class.getDeclaredMethods()) {
                Class<?>[] parameters = contract.getParameterTypes();
                if (contract.getReturnType() == boolean.class && Arrays.equals(parameters, new Class<?>[] {int.class})
                    || contract.getReturnType() == int.class && parameters.length == 0) {
                    var method = WorldGenRegion.class.getMethod(contract.getName(), parameters);
                    String key = method.getName() + MethodType.methodType(method.getReturnType(), parameters).descriptorString();
                    if (SurfaceRuleHooks.hookedWithEffects(method.getDeclaringClass(), key)) return false;
                }
            }
        } catch (ReflectiveOperationException exception) {
            return false;
        }
        return true;
    }
}
