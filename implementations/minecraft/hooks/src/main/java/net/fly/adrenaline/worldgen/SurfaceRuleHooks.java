package net.fly.adrenaline.worldgen;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fly.adrenaline.compat.SurfacePipelineCompatibility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.BiomeManager;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

public final class SurfaceRuleHooks {

    private static final Map<String, Map<String, Set<Handle>>> BIOME_GETTERS = new ConcurrentHashMap<>();
    private static final Set<String> SCANNABLE_SURFACE_LOOPS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Set<String>> NO_OPS = new ConcurrentHashMap<>();
    private static volatile Set<String> hooks;
    private static final Map<String, Map<String, List<GuardedCalls>>> GUARDED_CALLS = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> CALL_HOOKS = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> DECLARED_HOOKS = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, Set<String>>> CALL_TARGETS = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> FORWARDERS = new ConcurrentHashMap<>();

    private static final Map<String, Set<String>> SEQUENCES = new ConcurrentHashMap<>();
    private static final ClassValue<Boolean> RULE_HOOKS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return ruleHooks(type);
        }
    };

    public static boolean hasRuleHooks(Class<?> type) {
        return RULE_HOOKS.get(type);
    }

    private SurfaceRuleHooks() {
    }

    public static void capture(ClassNode type) {
        SurfaceTemperatureTransforms.capture(type);
        Set<String> noOps = new HashSet<>();
        for (MethodNode method : type.methods) {
            if (!method.desc.endsWith(")V") || (method.access & Opcodes.ACC_SYNCHRONIZED) != 0 || !method.tryCatchBlocks.isEmpty()) continue;
            int operations = 0;
            for (var instruction : method.instructions) {
                if (instruction.getOpcode() >= 0) {
                    operations++;
                    if (instruction.getOpcode() != Opcodes.RETURN) { operations = -1; break; }
                }
            }
            if (operations == 1) noOps.add(method.name + method.desc);
        }
        NO_OPS.put(type.name.replace('/', '.'), Set.copyOf(noOps));
        Set<String> sequences = new HashSet<>();
        for (MethodNode method : type.methods) {
            if ((foreign(method.visibleAnnotations) || foreign(method.invisibleAnnotations)) && sequence(type, method)) {
                sequences.add(method.name + method.desc);
            }
        }
        SEQUENCES.put(type.name.replace('/', '.'), Set.copyOf(sequences));
        Map<String, String> forwarders = new HashMap<>();
        for (MethodNode method : type.methods) {
            if (!(foreign(method.visibleAnnotations) || foreign(method.invisibleAnnotations))
                || !method.desc.equals("()Z") || (method.access & Opcodes.ACC_PUBLIC) == 0) {
                continue;
            }
            var code = new ArrayList<AbstractInsnNode>();
            for (var instruction : method.instructions) {
                if (instruction.getOpcode() >= 0) code.add(instruction);
            }
            if (code.size() == 3 && code.get(0) instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && load.var == 0
                && code.get(1) instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEVIRTUAL
                && call.desc.equals("()Z") && (call.owner.equals(type.name) || call.owner.equals(type.superName))
                && code.get(2).getOpcode() == Opcodes.IRETURN) {
                forwarders.put(method.name, call.name);
            }
        }
        FORWARDERS.put(type.name.replace('/', '.'), Map.copyOf(forwarders));
        boolean context = type.methods.stream().anyMatch(method -> method.name.equals("adrenaline$getMinSurfaceLevel"));
        Set<String> foreign = new HashSet<>();
        Map<String, Set<String>> targets = new HashMap<>();
        for (MethodNode method : type.methods) {
            if (foreign(method.visibleAnnotations) || foreign(method.invisibleAnnotations)) {
                foreign.add(method.name + method.desc);
            }
            Set<String> calls = new HashSet<>();
            for (var instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call && call.owner.equals(type.name)) {
                    calls.add(call.name + call.desc);
                } else if (instruction instanceof InvokeDynamicInsnNode call) {
                    for (Object argument : call.bsmArgs) {
                        if (argument instanceof Handle handle && handle.getOwner().equals(type.name)) {
                            calls.add(handle.getName() + handle.getDesc());
                        }
                    }
                }
            }
            if (!calls.isEmpty()) targets.put(method.name + method.desc, Set.copyOf(calls));
        }
        Map<String, List<GuardedCalls>> guarded = new HashMap<>();
        for (MethodNode method : type.methods) {
            List<GuardedCalls> calls = guardedCalls(type.name, method);
            if (!calls.isEmpty()) guarded.put(method.name + method.desc, calls);
        }
        GUARDED_CALLS.put(type.name.replace('/', '.'), Map.copyOf(guarded));
        GuardedFieldReads.capture(type, foreign);
        DECLARED_HOOKS.put(type.name.replace('/', '.'), Set.copyOf(foreign));
        CALL_TARGETS.put(type.name.replace('/', '.'), Map.copyOf(targets));
        boolean changed;
        do {
            changed = false;
            for (MethodNode method : type.methods) {
                String key = method.name + method.desc;
                if (foreign.contains(key)) {
                    continue;
                }
                for (var instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call && call.owner.equals(type.name) && foreign.contains(call.name + call.desc)) {
                        changed |= foreign.add(key);
                        break;
                    }
                    if (instruction instanceof InvokeDynamicInsnNode call) {
                        for (Object argument : call.bsmArgs) {
                            if (argument instanceof Handle handle && handle.getOwner().equals(type.name) && foreign.contains(handle.getName() + handle.getDesc())) {
                                changed |= foreign.add(key);
                            }
                        }
                    }
                }
            }
        } while (changed);
        CALL_HOOKS.put(type.name.replace('/', '.'), Set.copyOf(foreign));
        for (MethodNode method : type.methods) {
            if (hasUnmodifiedSurfaceLookahead(type.name, method, foreign)) SCANNABLE_SURFACE_LOOPS.add(type.name.replace('/', '.'));
        }
        captureBiomeGetters(type);
        if (context) hooks = Set.copyOf(foreign);
    }

    private static void captureBiomeGetters(ClassNode type) {
        if (type.methods.stream().noneMatch(method -> method.name.contains("$adrenaline$bufferSurfaceColumn"))) return;
        Map<String, Set<Handle>> factories = new HashMap<>();
        for (MethodNode method : type.methods) {
            for (var instruction : method.instructions) {
                if (!(instruction instanceof InvokeDynamicInsnNode call)
                    || !Type.getReturnType(call.desc).equals(Type.getType(Function.class))) continue;
                Set<Handle> handles = factories.computeIfAbsent(call.desc, ignored -> new HashSet<>());
                boolean found = false;
                for (Object argument : call.bsmArgs) {
                    if (argument instanceof Handle handle) { handles.add(handle); found = true; }
                }
                if (!found) handles.add(new Handle(Opcodes.H_INVOKESTATIC, "java/lang/Object", "unknown", "()V", false));
            }
        }
        factories.replaceAll((descriptor, handles) -> Set.copyOf(handles));
        BIOME_GETTERS.put(type.name.replace('/', '.'), Map.copyOf(factories));
    }

    static boolean vanillaBiomeGetter(Class<?> system, Object getter, BiomeManager manager) {
        Class<?> type = getter.getClass();
        Map<String, Set<Handle>> factories = BIOME_GETTERS.get(system.getName());
        if (factories == null || !type.isHidden() || type.getNestHost() != system) return false;
        String factory = Type.getMethodDescriptor(Type.getType(Function.class), Type.getType(BiomeManager.class));
        String target = Type.getMethodDescriptor(Type.getType(Holder.class), Type.getType(BlockPos.class));
        Set<Handle> handles = factories.get(factory);
        if (handles == null || handles.isEmpty()) return false;
        for (Handle handle : handles) {
            if (!handle.getOwner().equals(Type.getInternalName(BiomeManager.class)) || handle.getTag() != Opcodes.H_INVOKEVIRTUAL
                || !handle.getDesc().equals(target)) return false;
        }
        try {
            int captures = 0;
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                if (field.getType() != BiomeManager.class || !field.trySetAccessible() || field.get(getter) != manager) return false;
                captures++;
            }
            return captures == 1;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return false;
        }
    }

    static boolean stableSurfaceInputs(Class<?> type) {
        Map<String, Set<String>> calls = CALL_TARGETS.get(type.getName());
        String minimum = "adrenaline$getMinSurfaceLevel()I";
        if (calls == null || !calls.containsKey(minimum) || hooked(type, minimum)) return false;
        for (Method method : type.getDeclaredMethods()) {
            if (method.getReturnType() == void.class && Arrays.equals(method.getParameterTypes(),
                new Class<?>[] {int.class, int.class, int.class, int.class, int.class, int.class})) {
                return !hooked(type, method.getName() + Type.getMethodDescriptor(method));
            }
        }
        return false;
    }

    static boolean canScanSurfaceLoop(Class<?> type) {
        return SCANNABLE_SURFACE_LOOPS.contains(type.getName());
    }

    private static boolean hasUnmodifiedSurfaceLookahead(String owner, MethodNode method, Set<String> foreign) {
        if (foreign(method.visibleAnnotations) || foreign(method.invisibleAnnotations)) return false;
        int start = -1;
        int index = 0;
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals(owner)) {
                if (call.name.contains("$adrenaline$skipStoneInLookahead")) start = index;
                else if (start >= 0 && foreign.contains(call.name + call.desc)) return false;
            }
            if (start >= 0 && instruction instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.GOTO) {
                int target = method.instructions.indexOf(jump.label);
                if (target > start && target < index) return true;
            }
            index++;
        }
        return false;
    }

    public static boolean hooked(Class<?> type, String method) {
        Set<String> current = CALL_HOOKS.get(type.getName());
        return current == null ? SurfacePipelineCompatibility.hasForeignHooks(type) : current.contains(method);
    }

    public static boolean hookedOutsideGuard(Class<?> type, String method, Class<?> guardOwner, String guardMethod) {
        Map<String, Set<String>> targets = CALL_TARGETS.get(type.getName());
        Set<String> own = DECLARED_HOOKS.get(type.getName());
        Set<String> all = CALL_HOOKS.get(type.getName());
        if (targets == null || own == null || all == null) return hooked(type, method);
        if (own.contains(method)) return true;
        String guard = guard(guardOwner, guardMethod, type);
        Set<String> skipped = new HashSet<>();
        for (GuardedCalls calls : GUARDED_CALLS.getOrDefault(type.getName(), Map.of()).getOrDefault(method, List.of())) {
            if (calls.guard.equals(guard)) skipped.addAll(calls.targets);
        }
        for (String target : targets.getOrDefault(method, Set.of())) {
            if (!skipped.contains(target) && all.contains(target)) return true;
        }
        return false;
    }

    private static String guard(Class<?> owner, String name, Class<?> chunkType) {
        try (var input = owner.getResourceAsStream("/" + owner.getName().replace('.', '/') + ".class")) {
            if (input == null || hasRuleHooks(owner)) return null;
            ClassNode type = new ClassNode();
            new ClassReader(input).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (MethodNode method : type.methods) {
                if (!method.name.equals(name)) continue;
                List<AbstractInsnNode> code = new ArrayList<>();
                for (var instruction : method.instructions) if (instruction.getOpcode() >= 0) code.add(instruction);
                if (code.size() == 5 && code.get(0) instanceof VarInsnNode argument && argument.getOpcode() == Opcodes.ALOAD && argument.var == 0
                    && code.get(1) instanceof MethodInsnNode getter && getter.desc.startsWith("()L")
                    && code.get(2) instanceof FieldInsnNode threshold && threshold.getOpcode() == Opcodes.GETSTATIC
                    && code.get(3) instanceof MethodInsnNode predicate && predicate.desc.equals("(" + threshold.desc + ")Z")
                    && code.get(4).getOpcode() == Opcodes.IRETURN) {
                    Class<?> status = chunkType.getMethod(getter.name).getReturnType();
                    if (!Type.getDescriptor(status).equals(threshold.desc) || SurfacePipelineCompatibility.hasForeignHooks(status)
                        || hooked(chunkType, getter.name + getter.desc)) return null;
                    return threshold.owner + "." + threshold.name + threshold.desc + " " + predicate.owner + "." + predicate.name + predicate.desc;
                }
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException ignored) {
        }
        return null;
    }

    private static List<GuardedCalls> guardedCalls(String owner, MethodNode method) {
        List<GuardedCalls> result = new ArrayList<>();
        for (var instruction : method.instructions) {
            if (!(instruction instanceof JumpInsnNode jump) || jump.getOpcode() != Opcodes.IFEQ) continue;
            var predicateNode = previous(jump);
            var thresholdNode = previous(predicateNode);
            var statusNode = previous(thresholdNode);
            var receiverNode = previous(statusNode);
            if (!(predicateNode instanceof MethodInsnNode predicate)
                || !(thresholdNode instanceof FieldInsnNode threshold) || threshold.getOpcode() != Opcodes.GETSTATIC
                || !(statusNode instanceof FieldInsnNode status) || status.getOpcode() != Opcodes.GETFIELD
                || !status.desc.equals(threshold.desc) || !predicate.desc.equals("(" + threshold.desc + ")Z")
                || !(receiverNode instanceof VarInsnNode receiver) || receiver.getOpcode() != Opcodes.ALOAD || receiver.var != 0) continue;
            Set<AbstractInsnNode> inside = new HashSet<>();
            for (var next = jump.getNext(); next != null && next != jump.label; next = next.getNext()) inside.add(next);
            if (inside.isEmpty() || !inside.contains(jump.label.getPrevious())) continue;
            boolean entered = false;
            Set<String> calls = new HashSet<>();
            for (var next : method.instructions) {
                if (inside.contains(next)) {
                    calls.addAll(localCalls(owner, next));
                } else {
                    if (next != jump && next instanceof JumpInsnNode branch && inside.contains(branch.label)) entered = true;
                    if (next instanceof LookupSwitchInsnNode branch && (inside.contains(branch.dflt) || branch.labels.stream().anyMatch(inside::contains))) entered = true;
                    if (next instanceof TableSwitchInsnNode branch && (inside.contains(branch.dflt) || branch.labels.stream().anyMatch(inside::contains))) entered = true;
                }
            }
            for (var handler : method.tryCatchBlocks) if (inside.contains(handler.handler)) entered = true;
            if (entered) continue;
            for (var next : method.instructions) if (!inside.contains(next)) calls.removeAll(localCalls(owner, next));
            result.add(new GuardedCalls(threshold.owner + "." + threshold.name + threshold.desc + " "
                + predicate.owner + "." + predicate.name + predicate.desc, Set.copyOf(calls)));
        }
        return List.copyOf(result);
    }

    private static AbstractInsnNode previous(AbstractInsnNode instruction) {
        if (instruction == null) return null;
        var previous = instruction.getPrevious();
        while (previous != null && previous.getOpcode() < 0) previous = previous.getPrevious();
        return previous;
    }

    private static Set<String> localCalls(String owner, AbstractInsnNode instruction) {
        if (instruction instanceof MethodInsnNode call && call.owner.equals(owner)) return Set.of(call.name + call.desc);
        if (instruction instanceof InvokeDynamicInsnNode call) {
            Set<String> targets = new HashSet<>();
            for (Object argument : call.bsmArgs) {
                if (argument instanceof Handle target && target.getOwner().equals(owner)) targets.add(target.getName() + target.getDesc());
            }
            return targets;
        }
        return Set.of();
    }

    private record GuardedCalls(String guard, Set<String> targets) {}

    public static boolean hookedWithEffects(Class<?> type, String method) {
        return hookedOutside(type, method, NO_OPS.getOrDefault(type.getName(), Set.of()));
    }

    public static boolean hookedOutside(Class<?> type, String method, Set<String> preservedCalls) {
        Map<String, Set<String>> targets = CALL_TARGETS.get(type.getName());
        Set<String> declared = DECLARED_HOOKS.get(type.getName());
        return targets == null || declared == null ? hooked(type, method)
            : hookedOutside(method, preservedCalls, targets, declared, new HashSet<>());
    }

    private static boolean hookedOutside(String method, Set<String> preservedCalls, Map<String, Set<String>> targets,
                                         Set<String> declared, Set<String> visited) {
        if (preservedCalls.contains(method) || !visited.add(method)) return false;
        if (declared.contains(method)) return true;
        for (String target : targets.getOrDefault(method, Set.of())) {
            if (hookedOutside(target, preservedCalls, targets, declared, visited)) return true;
        }
        return false;
    }

    public static boolean hasHolderValueHooks(Class<?> type) {
        for (Method method : Holder.class.getMethods()) {
            if (method.getParameterCount() == 0 && method.getReturnType() == Object.class) {
                return hooked(type, method.getName() + Type.getMethodDescriptor(method));
            }
        }
        return true;
    }

    static boolean hasWeightedSelectionHooks(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            Set<String> affected = CALL_HOOKS.get(current.getName());
            for (Method method : current.getDeclaredMethods()) {
                if (method.getReturnType() != Optional.class
                    || !Arrays.equals(method.getParameterTypes(), new Class<?>[]{RandomSource.class})) continue;
                if (affected != null) {
                    if (affected.contains(method.getName() + Type.getMethodDescriptor(method))) return true;
                } else {
                    MixinMerged merged = method.getAnnotation(MixinMerged.class);
                    if (merged != null && !merged.mixin().startsWith("net.fly.adrenaline.mixin.")) return true;
                }
            }
        }
        return false;
    }

    public static boolean hooked(String method) {
        Set<String> current = hooks;
        return current == null ? SurfacePipelineCompatibility.hasForeignHooks(SurfaceRulesContextFactory.contextType()) : current.contains(method);
    }

    public static boolean hasHolderHooks(Class<?> type) {
        Set<String> affected = CALL_HOOKS.get(type.getName());
        if (affected == null) return SurfacePipelineCompatibility.hasForeignHooks(type);
        for (Method method : type.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if ((parameters.length == 1 && parameters[0] == Predicate.class && method.getReturnType() == boolean.class
                || parameters.length == 0 && method.getReturnType() == Optional.class)
                && affected.contains(method.getName() + Type.getMethodDescriptor(method))) {
                return true;
            }
        }
        return false;
    }

    private static boolean ruleHooks(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                MixinMerged merged = method.getAnnotation(MixinMerged.class);
                if (merged != null && !merged.mixin().startsWith("net.fly.adrenaline.mixin.") && !forwarder(method)
                    && !SEQUENCES.getOrDefault(current.getName(), Set.of()).contains(method.getName() + Type.getMethodDescriptor(method))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean forwarder(Method method) {
        String target = FORWARDERS.getOrDefault(method.getDeclaringClass().getName(), Map.of()).get(method.getName());
        if (target == null || method.getParameterCount() != 0 || method.getReturnType() != boolean.class) {
            return false;
        }
        for (Class<?> parent = method.getDeclaringClass().getSuperclass(); parent != null; parent = parent.getSuperclass()) {
            for (Method candidate : parent.getDeclaredMethods()) {
                if (candidate.getName().equals(target) && candidate.getParameterCount() == 0 && candidate.getReturnType() == boolean.class
                    && Modifier.isAbstract(candidate.getModifiers())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean sequence(ClassNode type, MethodNode method) {
        if (!method.desc.startsWith("(III)L") || method.tryCatchBlocks != null && !method.tryCatchBlocks.isEmpty()) {
            return false;
        }
        var code = new ArrayList<AbstractInsnNode>();
        for (var instruction : method.instructions) {
            if (instruction.getOpcode() >= 0) code.add(instruction);
        }
        int[] opcodes = {Opcodes.ALOAD, Opcodes.GETFIELD, Opcodes.INVOKEINTERFACE, Opcodes.ISTORE,
            Opcodes.ICONST_0, Opcodes.ISTORE, Opcodes.ILOAD, Opcodes.ILOAD, Opcodes.IF_ICMPGE,
            Opcodes.ALOAD, Opcodes.GETFIELD, Opcodes.ILOAD, Opcodes.INVOKEINTERFACE, Opcodes.CHECKCAST,
            Opcodes.ILOAD, Opcodes.ILOAD, Opcodes.ILOAD, Opcodes.INVOKEINTERFACE, Opcodes.ASTORE,
            Opcodes.ALOAD, Opcodes.IFNULL, Opcodes.ALOAD, Opcodes.ARETURN, Opcodes.IINC, Opcodes.GOTO,
            Opcodes.ACONST_NULL, Opcodes.ARETURN};
        if (code.size() != opcodes.length) return false;
        for (int i = 0; i < opcodes.length; i++) {
            if (code.get(i).getOpcode() != opcodes[i]) return false;
        }
        int[] indices = {0, 3, 5, 6, 7, 9, 11, 14, 15, 16, 18, 19, 21};
        int[] variables = {0, 4, 5, 5, 4, 0, 5, 1, 2, 3, 6, 6, 6};
        for (int i = 0; i < indices.length; i++) {
            if (((VarInsnNode) code.get(indices[i])).var != variables[i]) return false;
        }
        FieldInsnNode first = (FieldInsnNode) code.get(1);
        FieldInsnNode second = (FieldInsnNode) code.get(10);
        MethodInsnNode size = (MethodInsnNode) code.get(2);
        MethodInsnNode get = (MethodInsnNode) code.get(12);
        MethodInsnNode apply = (MethodInsnNode) code.get(17);
        IincInsnNode increment = (IincInsnNode) code.get(23);
        if (!first.owner.equals(type.name) || !first.desc.equals("Ljava/util/List;")
            || !second.owner.equals(first.owner) || !second.name.equals(first.name) || !second.desc.equals(first.desc)
            || !size.owner.equals("java/util/List") || !size.name.equals("size") || !size.desc.equals("()I")
            || !get.owner.equals("java/util/List") || !get.name.equals("get") || !get.desc.equals("(I)Ljava/lang/Object;")
            || !type.interfaces.contains(apply.owner) || !apply.name.equals(method.name) || !apply.desc.equals(method.desc)
            || !((TypeInsnNode) code.get(13)).desc.equals(apply.owner) || increment.var != 5 || increment.incr != 1) {
            return false;
        }
        if (type.recordComponents == null || type.recordComponents.size() != 1
            || !type.recordComponents.get(0).name.equals(first.name) || !type.recordComponents.get(0).descriptor.equals(first.desc)) {
            return false;
        }
        return destination((JumpInsnNode) code.get(8)) == code.get(25)
            && destination((JumpInsnNode) code.get(20)) == code.get(23)
            && destination((JumpInsnNode) code.get(24)) == code.get(6);
    }

    private static org.objectweb.asm.tree.AbstractInsnNode destination(JumpInsnNode jump) {
        var instruction = (org.objectweb.asm.tree.AbstractInsnNode) jump.label;
        while (instruction != null && instruction.getOpcode() < 0) instruction = instruction.getNext();
        return instruction;
    }

    private static boolean foreign(List<AnnotationNode> annotations) {
        if (annotations != null) {
            for (AnnotationNode annotation : annotations) {
                if (annotation.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;") && annotation.values != null) {
                    for (int i = 0; i < annotation.values.size(); i += 2) {
                        if (annotation.values.get(i).equals("mixin") && annotation.values.get(i + 1) instanceof String owner
                            && !owner.startsWith("net.fly.adrenaline.mixin.")) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
