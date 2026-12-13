package net.fly.adrenaline.util;

public final class NoiseProfile {

    private static final int SUBSTAGE_COUNT = Substage.values().length;
    private final long epoch;
    private final long[] elapsedNanos = new long[SUBSTAGE_COUNT];

    public NoiseProfile(long epoch) {
        this.epoch = epoch;
    }

    public long epoch() {
        return this.epoch;
    }

    public long elapsedNanos(int index) {
        return this.elapsedNanos[index];
    }

    public void add(Substage substage, long elapsedNanos) {
        this.elapsedNanos[substage.ordinal()] += elapsedNanos;
    }

    public enum Substage {
        SETUP("SETUP"),
        SLICE_SAMPLING("SLICE SAMPLING"),
        CELL_CACHE("CELL CACHE"),
        ORE_CACHE("ORE CACHE"),
        INTERPOLATION("INTERPOLATION"),
        BLOCK_STATE("BLOCK STATE"),
        BLOCK_WRITE("BLOCK WRITE"),
        FINALIZE("FINALIZE");

        private final String displayName;

        Substage(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return this.displayName;
        }
    }
}
