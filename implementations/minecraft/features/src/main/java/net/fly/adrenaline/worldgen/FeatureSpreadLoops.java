package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.state.BlockState;

public final class FeatureSpreadLoops {
    private static final Class<?>[] ALL = {BlockState.class, LevelAccessor.class, BlockPos.class, boolean.class};
    private static final Class<?>[] FACE = {BlockState.class, LevelAccessor.class, BlockPos.class, Direction.class, boolean.class};
    private static final Class<?>[] PLACE = {BlockState.class, LevelAccessor.class, BlockPos.class, Direction.class, Direction.class, boolean.class};
    private static final Class<?>[] CHOOSE = {BlockState.class, BlockGetter.class, BlockPos.class, Direction.class, Direction.class, MultifaceSpreader.SpreadPredicate.class};
    private static final Class<?>[] WRITE = {LevelAccessor.class, MultifaceSpreader.SpreadPos.class, boolean.class};
    public static final boolean ALL_DIRECTIONS = original(long.class, ALL, FACE);
    public static final boolean FACE_DIRECTIONS = original(long.class, FACE, PLACE);
    public static final boolean SINGLE_DIRECTION = original(Optional.class, PLACE, CHOOSE, WRITE);
    public static final boolean STABLE_CONFIG = Arrays.stream(MultifaceSpreader.class.getDeclaredFields())
        .anyMatch(field -> field.getType() == MultifaceSpreader.SpreadConfig.class && Modifier.isFinal(field.getModifiers()));

    private FeatureSpreadLoops() {}

    private static boolean original(Class<?> result, Class<?>[] parameters, Class<?>[]... preserved) {
        String body = null;
        var children = new HashSet<String>();
        for (var method : MultifaceSpreader.class.getDeclaredMethods()) {
            if (method.getName().contains("$")) continue;
            String key = method.getName() + MethodType.methodType(method.getReturnType(), method.getParameterTypes()).descriptorString();
            if (method.getReturnType() == result && Arrays.equals(method.getParameterTypes(), parameters)) body = key;
            for (Class<?>[] child : preserved) {
                if (Arrays.equals(method.getParameterTypes(), child)) children.add(key);
            }
        }
        return body != null && children.size() == preserved.length && !SurfaceRuleHooks.hookedOutside(MultifaceSpreader.class, body, children);
    }

    public record SpreadRule(MultifaceSpreader.SpreadConfig config, MultifaceSpreader.SpreadPredicate predicate) {}
}
