package net.fly.adrenaline.worldgen;

import static org.objectweb.asm.Opcodes.*;

import java.lang.invoke.MethodHandles;
import java.util.List;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;

public final class PlacementProgramCompiler {
    public enum Operation {
        REPEAT, FILTER, SQUARE, HEIGHT_RANGE, HEIGHTMAP, OFFSET, STREAM
    }

    private PlacementProgramCompiler() {
    }

    public static <T> T compile(MethodHandles.Lookup lookup, Class<T> executor, Class<?> invocation,
                                Class<?> position, List<Operation> operations) throws ReflectiveOperationException {
        String host = Type.getInternalName(lookup.lookupClass());
        String name = host + "$CompiledPlacement";
        Type invocationType = Type.getType(invocation);
        Type positionType = Type.getType(position);
        String step = Type.getMethodDescriptor(Type.VOID_TYPE, invocationType, positionType);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(V17, ACC_FINAL | ACC_SUPER, name, null, "java/lang/Object", new String[]{Type.getInternalName(executor)});
        MethodVisitor constructor = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(ALOAD, 0);
        constructor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        end(constructor);
        MethodVisitor apply = writer.visitMethod(ACC_PUBLIC, "apply", step, null, null);
        apply.visitCode();
        apply.visitVarInsn(ALOAD, 1);
        apply.visitVarInsn(ALOAD, 2);
        apply.visitMethodInsn(INVOKESTATIC, name, "step0", step, false);
        end(apply);
        MethodVisitor resume = writer.visitMethod(ACC_PUBLIC, "resume",
            Type.getMethodDescriptor(Type.VOID_TYPE, invocationType, Type.INT_TYPE, positionType), null, null);
        resume.visitCode();
        Label invalid = new Label();
        Label[] entries = new Label[operations.size() + 1];
        for (int i = 0; i < entries.length; i++) entries[i] = new Label();
        resume.visitVarInsn(ILOAD, 2);
        resume.visitTableSwitchInsn(0, operations.size(), invalid, entries);
        for (int i = 0; i < entries.length; i++) {
            resume.visitLabel(entries[i]);
            resume.visitVarInsn(ALOAD, 1);
            resume.visitVarInsn(ALOAD, 3);
            resume.visitMethodInsn(INVOKESTATIC, name, "step" + i, step, false);
            resume.visitInsn(RETURN);
        }
        resume.visitLabel(invalid);
        end(resume);
        for (int i = 0; i <= operations.size(); i++) {
            MethodVisitor method = writer.visitMethod(ACC_PRIVATE | ACC_STATIC, "step" + i, step, null, null);
            method.visitCode();
            method.visitVarInsn(ALOAD, 0);
            method.visitVarInsn(ALOAD, 1);
            if (i == operations.size()) {
                method.visitMethodInsn(INVOKESTATIC, host, "finish", step, false);
            } else {
                Operation operation = operations.get(i);
                method.visitLdcInsn(i);
                if (operation == Operation.REPEAT) {
                    method.visitMethodInsn(INVOKESTATIC, host, "count",
                        Type.getMethodDescriptor(Type.INT_TYPE, invocationType, positionType, Type.INT_TYPE), false);
                    method.visitVarInsn(ISTORE, 2);
                    method.visitInsn(ICONST_0);
                    method.visitVarInsn(ISTORE, 3);
                    Label loop = new Label();
                    Label done = new Label();
                    method.visitLabel(loop);
                    method.visitVarInsn(ILOAD, 3);
                    method.visitVarInsn(ILOAD, 2);
                    method.visitJumpInsn(IF_ICMPGE, done);
                    next(method, name, step, i);
                    method.visitIincInsn(3, 1);
                    method.visitJumpInsn(GOTO, loop);
                    method.visitLabel(done);
                } else if (operation == Operation.FILTER) {
                    Label rejected = new Label();
                    method.visitMethodInsn(INVOKESTATIC, host, "allow",
                        Type.getMethodDescriptor(Type.BOOLEAN_TYPE, invocationType, positionType, Type.INT_TYPE), false);
                    method.visitJumpInsn(IFEQ, rejected);
                    next(method, name, step, i);
                    method.visitLabel(rejected);
                } else if (operation == Operation.STREAM) {
                    method.visitMethodInsn(INVOKESTATIC, host, "stream",
                        Type.getMethodDescriptor(Type.VOID_TYPE, invocationType, positionType, Type.INT_TYPE), false);
                } else {
                    String helper = switch (operation) {
                        case SQUARE -> "square";
                        case HEIGHT_RANGE -> "heightRange";
                        case HEIGHTMAP -> "heightmap";
                        case OFFSET -> "offset";
                        default -> throw new IllegalStateException(operation.name());
                    };
                    method.visitMethodInsn(INVOKESTATIC, host, helper,
                        Type.getMethodDescriptor(positionType, invocationType, positionType, Type.INT_TYPE), false);
                    method.visitVarInsn(ASTORE, 1);
                    Label rejected = new Label();
                    if (operation == Operation.HEIGHTMAP) {
                        method.visitVarInsn(ALOAD, 1);
                        method.visitJumpInsn(IFNULL, rejected);
                    }
                    next(method, name, step, i);
                    method.visitLabel(rejected);
                }
            }
            end(method);
        }
        writer.visitEnd();
        Class<?> generated = lookup.defineHiddenClass(writer.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE).lookupClass();
        return executor.cast(generated.getDeclaredConstructor().newInstance());
    }

    private static void next(MethodVisitor method, String name, String descriptor, int index) {
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKESTATIC, name, "step" + (index + 1), descriptor, false);
    }

    private static void end(MethodVisitor method) {
        method.visitInsn(RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }
}
