package net.fly.adrenaline.compat;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.SourceInterpreter;

public final class CapturedLambdaReturns {

    private static final Map<String, Map<String, String>> RETURNS = new ConcurrentHashMap<>();

    private CapturedLambdaReturns() {
    }

    public static void capture(ClassNode owner) {
        Map<String, String> returns = new HashMap<>();
        for (MethodNode method : owner.methods) {
            for (var instruction : method.instructions) {
                if (!(instruction instanceof InvokeDynamicInsnNode factory)
                    || !factory.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")) continue;
                String result = Type.getReturnType(factory.desc).getDescriptor();
                String selected = "";
                for (Object argument : factory.bsmArgs) {
                    if (argument instanceof Handle implementation && implementation.getOwner().equals(owner.name)
                        && implementation.getTag() == Opcodes.H_INVOKESTATIC) {
                        for (MethodNode body : owner.methods) {
                            if (body.name.equals(implementation.getName()) && body.desc.equals(implementation.getDesc())
                                && returnsCapturedArgument(owner.name, body, Type.getArgumentTypes(factory.desc).length)) {
                                selected = Type.getReturnType(body.desc).getDescriptor();
                            }
                        }
                    }
                }
                returns.merge(result, selected, (first, second) -> first.equals(second) ? first : "");
            }
        }
        returns.replaceAll((contract, selected) -> selected.isEmpty() || !closedFactories(owner, contract) ? "" : selected);
        if (returns.isEmpty()) RETURNS.remove(owner.name.replace('/', '.'));
        else RETURNS.put(owner.name.replace('/', '.'), Map.copyOf(returns));
    }

    private static boolean closedFactories(ClassNode owner, String contract) {
        var safe = new HashSet<String>();
        boolean changed;
        do {
            changed = false;
            for (MethodNode method : owner.methods) {
                if (!Type.getReturnType(method.desc).getDescriptor().equals(contract) || safe.contains(method.name + method.desc)) continue;
                if (returnsFactory(owner.name, method, contract, safe)) changed |= safe.add(method.name + method.desc);
            }
        } while (changed);
        for (MethodNode method : owner.methods) {
            if (Type.getReturnType(method.desc).getDescriptor().equals(contract) && !safe.contains(method.name + method.desc)) return false;
        }
        return true;
    }

    private static boolean returnsFactory(String owner, MethodNode method, String contract, Set<String> safe) {
        try {
            var frames = new Analyzer<>(new SourceInterpreter()).analyze(owner, method);
            boolean found = false;
            for (int i = 0; i < method.instructions.size(); i++) {
                if (method.instructions.get(i).getOpcode() != Opcodes.ARETURN || frames[i] == null) continue;
                var value = frames[i].getStack(frames[i].getStackSize() - 1);
                if (value.insns.isEmpty()) return false;
                for (var source : value.insns) {
                    if (source instanceof InvokeDynamicInsnNode factory && factory.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                        && Type.getReturnType(factory.desc).getDescriptor().equals(contract)) continue;
                    if (source instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals(owner)
                        && safe.contains(call.name + call.desc)) continue;
                    return false;
                }
                found = true;
            }
            return found;
        } catch (AnalyzerException | RuntimeException ignored) {
            return false;
        }
    }

    private static boolean returnsCapturedArgument(String owner, MethodNode method, int captures) {
        Type result = Type.getReturnType(method.desc);
        if (result.getSort() != Type.OBJECT || captures == 0 || (method.access & Opcodes.ACC_STATIC) == 0) return false;
        Type[] arguments = Type.getArgumentTypes(method.desc);
        if (captures > arguments.length) return false;
        boolean[] allowed = new boolean[method.maxLocals];
        int local = 0;
        for (int i = 0; i < captures; i++) {
            if (local >= allowed.length) return false;
            allowed[local] = arguments[i].equals(result);
            local += arguments[i].getSize();
        }
        for (var instruction : method.instructions) {
            int opcode = instruction.getOpcode();
            if (opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC || opcode == Opcodes.ATHROW
                || opcode == Opcodes.MONITORENTER || opcode == Opcodes.MONITOREXIT
                || opcode >= Opcodes.IASTORE && opcode <= Opcodes.SASTORE
                || instruction instanceof InvokeDynamicInsnNode) return false;
            if (instruction instanceof MethodInsnNode call && (opcode != Opcodes.INVOKESTATIC
                || !call.owner.equals("java/lang/Math") || !call.name.equals("min") && !call.name.equals("max"))) return false;
            if (instruction instanceof VarInsnNode variable && variable.getOpcode() == Opcodes.ASTORE) {
                if (variable.var >= allowed.length) return false;
                allowed[variable.var] = false;
            }
        }
        try {
            var frames = new Analyzer<>(new SourceInterpreter()).analyze(owner, method);
            boolean found = false;
            for (int i = 0; i < method.instructions.size(); i++) {
                if (method.instructions.get(i).getOpcode() != Opcodes.ARETURN || frames[i] == null) continue;
                var value = frames[i].getStack(frames[i].getStackSize() - 1);
                if (value.insns.isEmpty()) return false;
                for (var source : value.insns) {
                    if (!(source instanceof VarInsnNode variable) || variable.getOpcode() != Opcodes.ALOAD
                        || variable.var >= allowed.length || !allowed[variable.var]) return false;
                }
                found = true;
            }
            return found;
        } catch (AnalyzerException | RuntimeException ignored) {
            return false;
        }
    }

    public static <T> List<T> values(Object lambda, Class<?> contract, Class<T> result) {
        try {
            Class<?> type = lambda.getClass();
            if (!type.isHidden() || !type.isSynthetic() || !contract.isInstance(lambda) || type.getNestHost().getNestMembers().length != 1) return List.of();
            Map<String, String> returns = RETURNS.get(type.getNestHost().getName());
            if (returns == null || !Type.getDescriptor(result).equals(returns.get(Type.getDescriptor(contract)))) return List.of();
            List<T> values = new ArrayList<>();
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType() != result) continue;
                if (!field.trySetAccessible()) return List.of();
                T value = result.cast(field.get(lambda));
                if (value == null) return List.of();
                values.add(value);
            }
            return values;
        } catch (IllegalAccessException | LinkageError | RuntimeException ignored) {
            return List.of();
        }
    }
}
