package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class GuardedFieldReads {
    private static final Map<String, Metadata> CLASSES = new ConcurrentHashMap<>();

    private GuardedFieldReads() {}

    public static void capture(ClassNode type, Set<String> foreign) {
        Map<String, MethodNode> methods = new HashMap<>();
        Map<String, Set<String>> calls = new HashMap<>();
        Map<String, Set<String>> writes = new HashMap<>();
        Map<String, Integer> access = new HashMap<>();
        Set<String> escaped = new HashSet<>();
        Map<String, List<Invocation>> readOnly = new HashMap<>();
        for (MethodNode method : type.methods) {
            String key = method.name + method.desc;
            methods.put(key, method);
            access.put(key, method.access);
            Set<String> targets = new HashSet<>();
            List<Invocation> invoked = new ArrayList<>();
            boolean pure = (method.access & (Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_NATIVE | Opcodes.ACC_ABSTRACT)) == 0;
            for (var instruction : method.instructions) {
                int opcode = instruction.getOpcode();
                if (opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC || opcode >= Opcodes.IASTORE && opcode <= Opcodes.SASTORE
                    || opcode == Opcodes.NEW || opcode == Opcodes.NEWARRAY || opcode == Opcodes.ANEWARRAY || opcode == Opcodes.MULTIANEWARRAY
                    || opcode == Opcodes.ATHROW || opcode == Opcodes.MONITORENTER || opcode == Opcodes.MONITOREXIT
                    || instruction instanceof InvokeDynamicInsnNode) pure = false;
                if (instruction instanceof MethodInsnNode call) invoked.add(new Invocation(call.getOpcode(), call.owner, call.name, call.desc));
                if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD) {
                    writes.computeIfAbsent(field.owner + "." + field.name, ignored -> new HashSet<>()).add(key);
                }
                if (instruction instanceof MethodInsnNode call && call.owner.equals(type.name)) targets.add(call.name + call.desc);
                if (instruction instanceof InvokeDynamicInsnNode call) {
                    for (Object argument : call.bsmArgs) if (argument instanceof Handle handle && handle.getOwner().equals(type.name)) {
                        targets.add(handle.getName() + handle.getDesc());
                        escaped.add(handle.getName() + handle.getDesc());
                    }
                }
            }
            calls.put(key, Set.copyOf(targets));
            if (pure) readOnly.put(key, List.copyOf(invoked));
        }
        Map<String, Read> reads = new HashMap<>();
        for (String method : foreign) infer(type.name, method, methods, reads, new HashSet<>());
        for (var entry : methods.entrySet()) {
            if (entry.getValue().instructions.size() <= 32) infer(type.name, entry.getKey(), methods, reads, new HashSet<>());
        }
        writes.replaceAll((field, methodsWriting) -> Set.copyOf(methodsWriting));
        CLASSES.put(type.name.replace('/', '.'), new Metadata(Set.copyOf(foreign), Map.copyOf(calls), Map.copyOf(reads),
            Map.copyOf(writes), Map.copyOf(access), Set.copyOf(escaped),
            Map.copyOf(readOnly), type.nestHostClass != null || type.nestMembers != null && !type.nestMembers.isEmpty()));
    }

    public static boolean readOnly(Class<?> type, String method) {
        Metadata metadata = CLASSES.get(type.getName());
        if (metadata == null) return false;
        return readOnly(type, method, metadata, new HashSet<>());
    }

    private static boolean readOnly(Class<?> type, String method, Metadata metadata, Set<String> visited) {
        List<Invocation> calls = metadata.readOnly.get(method);
        if (calls == null || !visited.add(method)) return false;
        for (var call : calls) {
            if (call.owner.equals(type.getName().replace('.', '/'))) {
                if (call.opcode != Opcodes.INVOKESTATIC && call.opcode != Opcodes.INVOKESPECIAL
                    && (metadata.access.getOrDefault(call.name + call.desc, 0) & (Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)) == 0
                    && !Modifier.isFinal(type.getModifiers())) return false;
                if (!readOnly(type, call.name + call.desc, metadata, new HashSet<>(visited))) return false;
            } else {
                if (!call.name.equals("ordinal") || !call.desc.equals("()I")) return false;
                try {
                    if (!Enum.class.isAssignableFrom(Class.forName(call.owner.replace('/', '.'), false, type.getClassLoader()))) return false;
                } catch (ClassNotFoundException | LinkageError exception) {
                    return false;
                }
            }
        }
        return true;
    }

    public static Policy policy(Class<?> type, String method) {
        Metadata metadata = CLASSES.get(type.getName());
        if (metadata == null) return null;
        Map<String, Watch> watches = new LinkedHashMap<>();
        if (!collect(method, metadata, watches, new HashSet<>())) return null;
        return resolve(type, List.copyOf(watches.values()));
    }

    public static Policy projection(Class<?> type, String method) {
        Metadata metadata = CLASSES.get(type.getName());
        Read read = metadata == null ? null : metadata.reads.get(method);
        return read == null ? null : resolve(type, read.watches);
    }

    public static boolean captured(Class<?> type) {
        return CLASSES.containsKey(type.getName());
    }

    private static Policy resolve(Class<?> type, List<Watch> watches) {
        List<Access> fields = new ArrayList<>();
        try {
            for (Watch watch : watches) {
                Class<?> owner = Class.forName(watch.owner.replace('/', '.'), false, type.getClassLoader());
                Field field = owner.getDeclaredField(watch.name);
                field.setAccessible(true);
                fields.add(new Access(field, watch.expected, watch.guarded));
            }
            return new Policy(List.copyOf(fields));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return null;
        }
    }

    private static boolean collect(String method, Metadata metadata, Map<String, Watch> watches, Set<String> visited) {
        if (!visited.add(method)) return true;
        if (metadata.foreign.contains(method)) {
            Read read = metadata.reads.get(method);
            if (read == null) return false;
            for (Watch watch : read.watches) {
                String key = watch.owner + "." + watch.name;
                Watch existing = watches.get(key);
                if (existing != null && existing.guarded && watch.guarded && !Objects.equals(existing.expected, watch.expected)) return false;
                if (existing == null || watch.guarded) watches.put(key, watch);
            }
            return true;
        }
        for (String target : metadata.calls.getOrDefault(method, Set.of())) if (!collect(target, metadata, watches, visited)) return false;
        return true;
    }

    private static Read infer(String owner, String key, Map<String, MethodNode> methods, Map<String, Read> known, Set<String> visiting) {
        Read cached = known.get(key);
        if (cached != null) return cached;
        MethodNode method = methods.get(key);
        if (method == null || (method.access & (Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_STATIC)) != 0 || !visiting.add(key)) return null;
        List<AbstractInsnNode> code = new ArrayList<>();
        for (var instruction : method.instructions) if (instruction.getOpcode() >= 0) code.add(instruction);
        List<Watch> watches = new ArrayList<>();
        int at = 0;
        if (code.size() >= 4 && receiver(code.get(0)) && code.get(1) instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETFIELD
            && field.desc.equals("Z") && code.get(2) instanceof JumpInsnNode jump
            && (jump.getOpcode() == Opcodes.IFEQ || jump.getOpcode() == Opcodes.IFNE)) {
            var tail = jump.label.getNext();
            while (tail != null && tail.getOpcode() < 0) tail = tail.getNext();
            at = code.indexOf(tail);
            if (at < 0) return null;
            watches.add(new Watch(field.owner, field.name, jump.getOpcode() == Opcodes.IFNE, true));
        }
        while (at + 1 < code.size() && receiver(code.get(at)) && code.get(at + 1) instanceof MethodInsnNode call
            && call.owner.equals(owner) && call.desc.equals("()V") && call.getOpcode() != Opcodes.INVOKESTATIC) {
            MethodNode target = methods.get(call.name + call.desc);
            if (target == null || (target.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)) == 0) return null;
            Read nested = infer(owner, call.name + call.desc, methods, known, visiting);
            if (nested == null) return null;
            watches.addAll(nested.watches);
            at += 2;
        }
        boolean simple = at + 1 == code.size() && code.get(at).getOpcode() == Opcodes.RETURN;
        if (at + 2 == code.size() && (code.get(at).getOpcode() == Opcodes.ICONST_0 || code.get(at).getOpcode() == Opcodes.ICONST_1)
            && code.get(at + 1).getOpcode() == Opcodes.IRETURN) simple = true;
        if (at + 2 == code.size() && code.get(at) instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
            && code.get(at + 1).getOpcode() >= Opcodes.IRETURN && code.get(at + 1).getOpcode() <= Opcodes.ARETURN) {
            watches.add(new Watch(field.owner, field.name, null, false));
            simple = true;
        }
        if (at + 3 == code.size() && receiver(code.get(at)) && code.get(at + 1) instanceof FieldInsnNode field
            && field.getOpcode() == Opcodes.GETFIELD && code.get(at + 2).getOpcode() >= Opcodes.IRETURN && code.get(at + 2).getOpcode() <= Opcodes.ARETURN) {
            watches.add(new Watch(field.owner, field.name, null, false));
            simple = true;
        }
        if (!simple && at + 3 <= code.size() && receiver(code.get(at))
            && code.get(code.size() - 2) instanceof MethodInsnNode call && call.owner.equals(owner)
            && call.getOpcode() != Opcodes.INVOKESTATIC
            && code.get(code.size() - 1).getOpcode() >= Opcodes.IRETURN && code.get(code.size() - 1).getOpcode() <= Opcodes.ARETURN) {
            MethodNode target = methods.get(call.name + call.desc);
            boolean forwarding = target != null && (target.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)) != 0;
            for (int i = at + 1; i < code.size() - 2; i++) {
                if (!(code.get(i) instanceof VarInsnNode variable) || variable.getOpcode() < Opcodes.ILOAD
                    || variable.getOpcode() > Opcodes.ALOAD) forwarding = false;
            }
            if (forwarding) {
                Read nested = infer(owner, call.name + call.desc, methods, known, visiting);
                if (nested != null) {
                    watches.addAll(nested.watches);
                    simple = true;
                }
            }
        }
        if (!simple) return null;
        Read result = new Read(List.copyOf(watches));
        known.put(key, result);
        visiting.remove(key);
        return result;
    }

    private static boolean receiver(AbstractInsnNode instruction) {
        return instruction instanceof VarInsnNode variable && variable.getOpcode() == Opcodes.ALOAD && variable.var == 0;
    }

    public record Policy(List<Access> fields) {
        public boolean immutable() {
            for (Access access : this.fields) {
                Field field = access.field;
                if (Modifier.isFinal(field.getModifiers())) continue;
                if (Modifier.isStatic(field.getModifiers())) return false;
                Metadata metadata = CLASSES.get(field.getDeclaringClass().getName());
                if (!Modifier.isPrivate(field.getModifiers()) || metadata == null || metadata.nested) return false;
                for (String writer : metadata.writes.getOrDefault(field.getDeclaringClass().getName().replace('.', '/') + "." + field.getName(), Set.of())) {
                    if (!constructorOnly(writer, metadata, new HashSet<>())) return false;
                }
            }
            return true;
        }

        public Policy {
            Map<Field, Access> unique = new LinkedHashMap<>();
            for (Access access : fields) {
                Access previous = unique.get(access.field);
                if (previous != null && previous.guarded && access.guarded && !Objects.equals(previous.expected, access.expected)) {
                    throw new IllegalArgumentException("Incompatible field guards");
                }
                if (previous == null || access.guarded) unique.put(access.field, access);
            }
            fields = List.copyOf(unique.values());
        }

        public Snapshot snapshot(Object instance) {
            Object[] values = new Object[this.fields.size()];
            try {
                for (int i = 0; i < values.length; i++) {
                    Access access = this.fields.get(i);
                    Object value = access.read(instance);
                    if (access.guarded && !Objects.equals(access.expected, value)) return null;
                    values[i] = access.field.getType().isPrimitive() || value == null ? value : new WeakReference<>(value);
                }
                return new Snapshot(this, instance, values);
            } catch (RuntimeException exception) {
                return null;
            }
        }
    }

    private static boolean constructorOnly(String method, Metadata metadata, Set<String> visited) {
        if (method.startsWith("<init>(")) return true;
        if ((metadata.access.getOrDefault(method, 0) & Opcodes.ACC_PRIVATE) == 0 || metadata.escaped.contains(method)
            || !visited.add(method)) return false;
        boolean called = false;
        for (var entry : metadata.calls.entrySet()) {
            if (!entry.getValue().contains(method)) continue;
            called = true;
            if (!constructorOnly(entry.getKey(), metadata, new HashSet<>(visited))) return false;
        }
        return called;
    }

    public record Snapshot(Policy policy, Object instance, Object[] values) {
        public boolean valid() {
            try {
                for (int i = 0; i < this.values.length; i++) {
                    Access access = this.policy.fields.get(i);
                    Object current = access.read(this.instance);
                    Object expected = this.values[i];
                    if (access.field.getType().isPrimitive()) {
                        if (!Objects.equals(current, expected)) return false;
                    } else if (expected instanceof WeakReference<?> reference) {
                        Object value = reference.get();
                        if (value == null || current != value) return false;
                    } else if (current != null) return false;
                }
                return true;
            } catch (RuntimeException exception) {
                return false;
            }
        }
    }

    public record Access(Field field, Object expected, boolean guarded, VarHandle handle, boolean volatileField, boolean staticField) {
        public Access(Field field, Object expected, boolean guarded) {
            this(field, expected, guarded, access(field), Modifier.isVolatile(field.getModifiers()), Modifier.isStatic(field.getModifiers()));
        }

        private Object read(Object instance) {
            if (this.staticField) return this.volatileField ? this.handle.getVolatile() : this.handle.get();
            return this.volatileField ? this.handle.getVolatile(instance) : this.handle.get(instance);
        }

        private static VarHandle access(Field field) {
            try {
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(field.getDeclaringClass(), MethodHandles.lookup());
                return Modifier.isStatic(field.getModifiers()) ? lookup.findStaticVarHandle(field.getDeclaringClass(), field.getName(), field.getType())
                    : lookup.findVarHandle(field.getDeclaringClass(), field.getName(), field.getType());
            } catch (ReflectiveOperationException | RuntimeException exception) {
                throw new IllegalArgumentException(exception);
            }
        }
    }
    private record Watch(String owner, String name, Object expected, boolean guarded) {}
    private record Read(List<Watch> watches) {}
    private record Invocation(int opcode, String owner, String name, String desc) {}
    private record Metadata(Set<String> foreign, Map<String, Set<String>> calls, Map<String, Read> reads,
                            Map<String, Set<String>> writes, Map<String, Integer> access, Set<String> escaped,
                            Map<String, List<Invocation>> readOnly, boolean nested) {}
}
