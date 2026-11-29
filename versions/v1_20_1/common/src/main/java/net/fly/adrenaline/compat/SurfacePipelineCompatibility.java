package net.fly.adrenaline.compat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import net.fly.adrenaline.worldgen.SurfaceRuleHooks;
import net.fly.adrenaline.worldgen.SurfaceRulesContextFactory;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.material.FluidState;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

public final class SurfacePipelineCompatibility {

    public static final int MIXIN_PRIORITY = 1100;
    private static final ClassValue<Hooks> FOREIGN_HOOKS = new ClassValue<>() {
        @Override
        protected Hooks computeValue(Class<?> type) {
            boolean foreign = false;
            boolean capturesContext = false;
            int priority = Integer.MIN_VALUE;
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    MixinMerged merged = method.getAnnotation(MixinMerged.class);
                    if (merged != null && !merged.mixin().startsWith("net.fly.adrenaline.mixin.")
                        && !(method.isAnnotationPresent(Accessor.class) && method.getParameterCount() == 0 && method.getReturnType() != void.class)) {
                        foreign = true;
                        priority = Math.max(priority, merged.priority());
                        Class<?> result = method.getReturnType();
                        capturesContext |= result.isAssignableFrom(SurfaceRulesContextFactory.contextType());
                        for (Class<?> parameter : method.getParameterTypes()) {
                            capturesContext |= parameter.isAssignableFrom(SurfaceRulesContextFactory.contextType());
                        }
                    }
                }
            }
            return new Hooks(foreign, capturesContext, priority);
        }
    };

    private static final ClassValue<StorageHooks> STORAGE_HOOKS = new ClassValue<>() {
        @Override
        protected StorageHooks computeValue(Class<?> type) {
            boolean reads = false;
            boolean writes = false;
            for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    if (Modifier.isStatic(method.getModifiers()) || method.getName().contains("$")) {
                        continue;
                    }
                    Class<?> result = method.getReturnType();
                    Class<?>[] parameters = method.getParameterTypes();
                    boolean scalar = Arrays.stream(parameters).allMatch(parameter -> parameter == int.class);
                    boolean read = result == BlockState.class && Arrays.stream(parameters).noneMatch(parameter -> parameter == BlockState.class)
                        || result == LevelChunkSection.class || result == LevelChunkSection[].class || result == PalettedContainer.class
                        || result == FluidState.class || result == Heightmap.class
                        || scalar && (result == int.class || result == Object.class
                            || result == boolean.class && LevelChunkSection.class.isAssignableFrom(current));
                    boolean write = Arrays.asList(parameters).contains(BlockState.class)
                        || Arrays.asList(parameters).contains(Heightmap.Types.class)
                        || result == void.class && parameters.length == 0
                        || Arrays.asList(parameters).contains(Object.class) && Arrays.asList(parameters).contains(int.class)
                            && Arrays.stream(parameters).allMatch(parameter -> parameter == int.class || parameter == boolean.class || parameter == Object.class);
                    if ((read || write) && SurfaceRuleHooks.hooked(current, method.getName() + Type.getMethodDescriptor(method))) {
                        reads |= read;
                        writes |= write;
                    }
                }
            }
            return new StorageHooks(reads, writes);
        }
    };

    private SurfacePipelineCompatibility() {
    }

    public static boolean hasForeignHooks(Class<?> type) {
        return FOREIGN_HOOKS.get(type).foreign;
    }

    public static boolean hasBlockStorageHooks(Class<?> type) {
        StorageHooks hooks = STORAGE_HOOKS.get(type);
        return hooks.reads || hooks.writes;
    }

    public static boolean hasBlockReadHooks(Class<?> type) {
        return STORAGE_HOOKS.get(type).reads;
    }

    public static boolean canReuseContext(SurfaceSystem system) {
        Hooks hooks = FOREIGN_HOOKS.get(system.getClass());
        return !hooks.capturesContext && hooks.priority < MIXIN_PRIORITY;
    }

    private record Hooks(boolean foreign, boolean capturesContext, int priority) { }

    private record StorageHooks(boolean reads, boolean writes) { }
}
