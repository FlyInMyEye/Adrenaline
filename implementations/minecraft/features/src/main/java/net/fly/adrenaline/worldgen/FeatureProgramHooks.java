package net.fly.adrenaline.worldgen;

import java.io.IOException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

public final class FeatureProgramHooks {
    private FeatureProgramHooks() {}

    public static Method method(Class<?> owner, Class<?> result, Class<?>... arguments) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!method.getName().contains("$") && method.getReturnType() == result
                    && Arrays.equals(method.getParameterTypes(), arguments)) return method;
            }
        }
        for (Method method : owner.getMethods()) {
            if (!method.getName().contains("$") && method.getReturnType() == result
                && Arrays.equals(method.getParameterTypes(), arguments)) return method;
        }
        return null;
    }

    public static boolean original(Method method) {
        return method != null && !SurfaceRuleHooks.hookedWithEffects(method.getDeclaringClass(), key(method));
    }

    public static String key(Method method) {
        return method.getName() + MethodType.methodType(method.getReturnType(), method.getParameterTypes()).descriptorString();
    }

    public static boolean originalCalls(Class<?> owner, String helper) {
        List<MethodInsnNode> calls = calls(owner, helper);
        if (calls == null || calls.isEmpty()) return false;
        try {
            for (MethodInsnNode call : calls) {
                Class<?> target = Class.forName(call.owner.replace('/', '.'), false, owner.getClassLoader());
                Class<?>[] arguments = Arrays.stream(Type.getArgumentTypes(call.desc)).map(type -> type(type, owner.getClassLoader())).toArray(Class<?>[]::new);
                Method method = named(target, call.name, arguments);
                if (!original(method)) return false;
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return false;
        }
    }

    public static GuardedFieldReads.Policy watchedCalls(Class<?> owner, String helper, Class<?> receiver, Class<?>... others) {
        List<MethodInsnNode> calls = calls(owner, helper);
        if (calls == null || calls.isEmpty()) return null;
        List<GuardedFieldReads.Access> watches = new ArrayList<>();
        try {
            for (MethodInsnNode call : calls) {
                Class<?> target = Class.forName(call.owner.replace('/', '.'), false, owner.getClassLoader());
                Class<?>[] arguments = Arrays.stream(Type.getArgumentTypes(call.desc)).map(type -> type(type, owner.getClassLoader())).toArray(Class<?>[]::new);
                Method method = named(target, call.name, arguments);
                if (original(method)) continue;
                if (!method.getDeclaringClass().isAssignableFrom(receiver)) {
                    boolean covered = false;
                    for (Class<?> other : others) covered |= method.getDeclaringClass().isAssignableFrom(other);
                    if (covered) continue;
                    return null;
                }
                var policy = GuardedFieldReads.policy(method.getDeclaringClass(), key(method));
                if (policy == null) return null;
                watches.addAll(policy.fields());
            }
            return new GuardedFieldReads.Policy(List.copyOf(watches));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return null;
        }
    }

    public static GuardedFieldReads.Policy uniform(Method method) {
        if (method == null) return null;
        Class<?> owner = method.getDeclaringClass();
        if (!GuardedFieldReads.captured(owner)) {
            if (!original(method)) return null;
            try (var input = owner.getResourceAsStream("/" + owner.getName().replace('.', '/') + ".class")) {
                if (input == null) return null;
                ClassNode type = new ClassNode();
                new ClassReader(input).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                GuardedFieldReads.capture(type, Set.of());
            } catch (IOException | LinkageError | RuntimeException exception) {
                return null;
            }
        }
        var policy = GuardedFieldReads.projection(owner, key(method));
        return policy != null && policy.immutable() ? policy : null;
    }

    public static Method named(Class<?> owner, String name, Class<?>... arguments) throws NoSuchMethodException {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                return type.getDeclaredMethod(name, arguments);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return owner.getMethod(name, arguments);
    }

    public static List<MethodInsnNode> calls(Class<?> owner, String name) {
        try (var input = owner.getResourceAsStream("/" + owner.getName().replace('.', '/') + ".class")) {
            if (input == null) return null;
            ClassNode type = new ClassNode();
            new ClassReader(input).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (var method : type.methods) {
                if (!method.name.equals(name)) continue;
                List<MethodInsnNode> calls = new ArrayList<>();
                for (var instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call && call.owner.startsWith("net/minecraft/")) calls.add(call);
                }
                return calls;
            }
        } catch (IOException | RuntimeException exception) {
            return null;
        }
        return null;
    }

    private static Class<?> type(Type type, ClassLoader loader) {
        return switch (type.getSort()) {
            case Type.BOOLEAN -> boolean.class;
            case Type.BYTE -> byte.class;
            case Type.CHAR -> char.class;
            case Type.SHORT -> short.class;
            case Type.INT -> int.class;
            case Type.LONG -> long.class;
            case Type.FLOAT -> float.class;
            case Type.DOUBLE -> double.class;
            case Type.VOID -> void.class;
            default -> {
                try {
                    yield Class.forName(type.getSort() == Type.ARRAY ? type.getDescriptor().replace('/', '.') : type.getClassName(), false, loader);
                } catch (ClassNotFoundException exception) {
                    throw new IllegalArgumentException(exception);
                }
            }
        };
    }
}
