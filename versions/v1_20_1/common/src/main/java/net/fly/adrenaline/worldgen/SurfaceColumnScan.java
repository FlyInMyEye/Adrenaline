package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

final class SurfaceColumnScan {

    private static final boolean ORIGINAL_READS = originalRead(LevelChunkSection.class, BlockState.class, int.class, int.class, int.class)
        && originalRead(PalettedContainer.class, Object.class, int.class, int.class, int.class)
        && originalRead(PalettedContainer.class, Object.class, int.class);

    private final LevelChunkSection[] sections;
    private final AdrenalinePaletteRevision[] palettes;
    private final long[] revisions;
    private final int[][] masks;
    private final BlockState[][] decoded;
    private final int minY;
    private final int[] ids;
    private final ArrayList<BlockState> states;
    private boolean closed;

    static final class Scratch {
        private final int[] ids = new int[4096];
        private final ArrayList<BlockState> states = new ArrayList<>();
        private int[][] masks = new int[0][];
        private BlockState[][] decoded = new BlockState[0][];
        private long[] revisions = new long[0];

        private void prepare(int count) {
            if (this.masks.length < count) {
                this.masks = Arrays.copyOf(this.masks, count);
                this.decoded = Arrays.copyOf(this.decoded, count);
                this.revisions = new long[count];
            }
            Arrays.fill(this.revisions, Long.MIN_VALUE);
            this.states.clear();
        }
    }

    private SurfaceColumnScan(LevelChunkSection[] sections, int minY, Scratch scratch) {
        this.sections = sections;
        this.minY = minY;
        this.palettes = new AdrenalinePaletteRevision[sections.length];
        scratch.prepare(sections.length);
        this.revisions = scratch.revisions;
        this.masks = scratch.masks;
        this.decoded = scratch.decoded;
        this.ids = scratch.ids;
        this.states = scratch.states;
        for (int i = 0; i < sections.length; i++) {
            this.palettes[i] = (AdrenalinePaletteRevision) sections[i].getStates();
            this.palettes[i].adrenaline$beginReads();
        }
    }

    static SurfaceColumnScan create(LevelChunkSection[] sections, int minY, Scratch scratch) {
        if (!SectionPaletteBuilder.available() || (minY & 15) != 0 || !ORIGINAL_READS) return null;
        for (LevelChunkSection section : sections) {
            if (section.getClass() != LevelChunkSection.class || section.getStates().getClass() != PalettedContainer.class
                || !(section.getStates() instanceof AdrenalinePaletteRevision)) return null;
        }
        return new SurfaceColumnScan(sections, minY, scratch);
    }

    private static boolean originalRead(Class<?> owner, Class<?> result, Class<?>... arguments) {
        for (var method : owner.getDeclaredMethods()) {
            if (method.getReturnType() == result && Arrays.equals(method.getParameterTypes(), arguments)) {
                return !SurfaceRuleHooks.hooked(owner, method.getName() + MethodType.methodType(result, arguments).descriptorString());
            }
        }
        return false;
    }

    private int[] masks(int section) {
        if (this.sections[section].getStates() != this.palettes[section]) return null;
        long revision = this.palettes[section].adrenaline$revision();
        if (this.revisions[section] != revision) {
            this.states.clear();
            SectionPaletteBuilder.unpack(this.sections[section].getStates(), this.ids, this.states);
            boolean[] nonStone = new boolean[this.states.size()];
            for (int id = 0; id < nonStone.length; id++) {
                BlockState state = this.states.get(id);
                nonStone[id] = state.isAir() || !state.getFluidState().isEmpty();
            }
            int[] masks = this.masks[section];
            if (masks == null) this.masks[section] = masks = new int[256];
            else Arrays.fill(masks, 0);
            BlockState[] decoded = this.decoded[section];
            if (decoded == null) this.decoded[section] = decoded = new BlockState[4096];
            for (int index = 0; index < 4096; index++) {
                int id = this.ids[index];
                decoded[index] = this.states.get(id);
                if (nonStone[id]) masks[index & 255] |= 1 << (index >> 8);
            }
            this.revisions[section] = revision;
        }
        return this.masks[section];
    }

    BlockState get(int x, int y, int z) {
        int section = (y - this.minY) >> 4;
        if (this.sections[section].hasOnlyAir()) return Blocks.AIR.defaultBlockState();
        if (this.masks(section) == null) return this.sections[section].getBlockState(x & 15, y & 15, z & 15);
        return this.decoded[section][(y & 15) * 256 + (z & 15) * 16 + (x & 15)];
    }

    int nonStoneBelow(int x, int y, int z, int floor) {
        int original = y;
        if (floor != this.minY || y >= this.minY + this.sections.length * 16) return original;
        int column = (z & 15) * 16 + (x & 15);
        while (y >= this.minY) {
            int section = (y - this.minY) >> 4;
            if (this.sections[section].hasOnlyAir()) return y;
            int[] masks = this.masks(section);
            if (masks == null) return original;
            int candidates = masks[column] & ((1 << ((y & 15) + 1)) - 1);
            if (candidates != 0) return this.minY + section * 16 + 31 - Integer.numberOfLeadingZeros(candidates);
            y = this.minY + section * 16 - 1;
        }
        return y;
    }

    int defaultBottom(int x, int y, int z, int limit, BlockState state) {
        int bottom = y;
        int column = (z & 15) * 16 + (x & 15);
        while (bottom > limit) {
            int section = (bottom - 1 - this.minY) >> 4;
            if (section < 0 || section >= this.sections.length || this.masks(section) == null) return bottom;
            int floor = Math.max(limit, this.minY + section * 16);
            BlockState[] states = this.decoded[section];
            while (bottom > floor && states[((bottom - 1) & 15) * 256 + column] == state) bottom--;
            if (bottom > floor) return bottom;
        }
        return bottom;
    }

    long beforeWrite(int y) {
        int section = (y - this.minY) >> 4;
        return section < 0 || section >= this.sections.length ? Long.MIN_VALUE : this.palettes[section].adrenaline$revision();
    }

    void afterWrite(int x, int y, int z, long before) {
        int section = (y - this.minY) >> 4;
        if (section < 0 || section >= this.sections.length || this.masks[section] == null) return;
        long revision = this.palettes[section].adrenaline$revision();
        int target = (y & 15) * 256 + (z & 15) * 16 + (x & 15);
        if (this.revisions[section] == before && revision == before + 1
            && this.palettes[section].adrenaline$lastIndex() == target
            && this.palettes[section].adrenaline$lastValue() instanceof BlockState actual) {
            int column = (z & 15) * 16 + (x & 15);
            int mask = 1 << (y & 15);
            if (actual.isAir() || !actual.getFluidState().isEmpty()) this.masks[section][column] |= mask;
            else this.masks[section][column] &= ~mask;
            this.decoded[section][(y & 15) * 256 + column] = actual;
            this.revisions[section] = revision;
        }
    }

    void close() {
        if (this.closed) return;
        this.closed = true;
        for (AdrenalinePaletteRevision palette : this.palettes) palette.adrenaline$endReads();
        this.states.clear();
    }
}
