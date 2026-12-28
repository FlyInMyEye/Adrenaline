package net.fly.adrenaline.natives;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

public final class NativeFeatureProgram {
    public static final int VERSION = 1;
    public static final int HEADER_BYTES = 16;
    public static final int INSTRUCTION_BYTES = 16;
    public static final int MAX_INSTRUCTIONS = 8192;
    public static final int MAX_POINTS = 32;
    public static final int PACKET_BYTES = 48 + MAX_POINTS * Integer.BYTES;

    private final ByteBuffer bytecode;
    private final int points;
    private final List<Instruction> instructions;

    public NativeFeatureProgram(int points, List<Instruction> instructions) {
        if (points < 1 || points > MAX_POINTS || instructions.isEmpty() || instructions.size() > MAX_INSTRUCTIONS) {
            throw new IllegalArgumentException("Invalid feature program size");
        }
        this.points = points;
        this.instructions = List.copyOf(instructions);
        ByteBuffer data = ByteBuffer.allocateDirect(HEADER_BYTES + instructions.size() * INSTRUCTION_BYTES).order(ByteOrder.nativeOrder());
        data.putInt(VERSION).putInt(instructions.size()).putInt(points).putInt(0);
        for (Instruction instruction : instructions) {
            data.putInt(instruction.operation().ordinal()).putInt(instruction.a()).putInt(instruction.b()).putInt(instruction.c());
        }
        this.bytecode = data.asReadOnlyBuffer().order(ByteOrder.nativeOrder());
    }

    public ByteBuffer bytecode() {
        return this.bytecode;
    }

    public int points() {
        return this.points;
    }

    public List<Instruction> instructions() {
        return this.instructions;
    }

    public enum Operation {
        PAIR,
        ANY,
        NONE,
        NOT_ALL,
        SUPPORT,
        STURDY,
        COMPOSE,
        WRITE,
        JAVA
    }

    public record Instruction(Operation operation, int a, int b, int c) {}

    public static final class Builder {
        private final List<Instruction> instructions = new ArrayList<>();

        public int position() {
            return this.instructions.size();
        }

        public int emit(Operation operation, int a, int b, int c) {
            int position = this.position();
            this.instructions.add(new Instruction(operation, a, b, c));
            return position;
        }

        public void target(int position, int target) {
            Instruction instruction = this.instructions.get(position);
            this.instructions.set(position, new Instruction(instruction.operation(), instruction.a(), instruction.b(), target));
        }

        public NativeFeatureProgram build(int points) {
            return new NativeFeatureProgram(points, this.instructions);
        }
    }
}
