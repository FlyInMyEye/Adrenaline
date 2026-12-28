package net.fly.adrenaline.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fly.adrenaline.natives.NativeFeatureProgram.Builder;
import net.fly.adrenaline.natives.NativeFeatureProgram.Operation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.SculkVeinBlock;

public final class NativeFeatureRegistry {
    private static final Map<Class<?>, Replacement> REPLACEMENTS = new ConcurrentHashMap<>();
    private static final Class<?> SCULK = ((FeatureSpreaderAccess) ((SculkVeinBlock) Blocks.SCULK_VEIN).getSpreader()).adrenaline$featureConfig().getClass();

    static {
        register(MultifaceSpreader.DefaultSpreaderConfig.class, (builder, candidate) -> {
            candidate.fail(builder.emit(Operation.ANY, candidate.point(), FeatureBlockTraits.AIR | FeatureBlockTraits.WATER | FeatureBlockTraits.TARGET, 0));
        });
        register(SCULK, (builder, candidate) -> {
            candidate.fail(builder.emit(Operation.NONE, candidate.support(), FeatureBlockTraits.FORBIDDEN, 0));
            if (candidate.wrap()) candidate.fail(builder.emit(Operation.STURDY, candidate.obstacle(), candidate.face(), 0));
            candidate.fail(builder.emit(Operation.ANY, candidate.point(), FeatureBlockTraits.FLUID_ALLOWED, 0));
            candidate.fail(builder.emit(Operation.NONE, candidate.point(), FeatureBlockTraits.FIRE, 0));
            candidate.fail(builder.emit(Operation.ANY, candidate.point(), FeatureBlockTraits.REPLACEABLE | FeatureBlockTraits.AIR
                | FeatureBlockTraits.WATER | FeatureBlockTraits.TARGET, 0));
        });
    }

    private NativeFeatureRegistry() {}

    public static void register(Class<?> implementation, Replacement replacement) {
        if (REPLACEMENTS.putIfAbsent(implementation, replacement) != null) throw new IllegalArgumentException("Feature part already registered");
    }

    public static Replacement replacement(Class<?> implementation) {
        return REPLACEMENTS.get(implementation);
    }

    public static boolean source(Class<?> implementation) {
        return implementation == MultifaceSpreader.SpreadConfig.class || implementation == SCULK;
    }

    @FunctionalInterface
    public interface Replacement {
        void emit(Builder builder, FeatureProgramCompiler.Candidate candidate);
    }
}
