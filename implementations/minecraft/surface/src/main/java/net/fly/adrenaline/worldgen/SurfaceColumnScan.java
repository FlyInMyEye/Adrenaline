package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos.MutableBlockPos;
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
    private final BlockState defaultBlock;
    private final int[] flags;
    private final int minY;
    private final int[] ids;
    private final ArrayList<BlockState> states;
    private boolean closed;

    static final class Scratch {
        private final int[] ids = new int[4096];
        private final ArrayList<BlockState> states = new ArrayList<>();
        private int[][] masks = new int[0][];
        private final int[] flags = new int[256];
        private long[] revisions = new long[0];

        private void prepare(int count) {
            if (this.masks.length < count) {
                this.masks = Arrays.copyOf(this.masks, count);
                this.revisions = new long[count];
            }
            Arrays.fill(this.revisions, Long.MIN_VALUE);
            this.states.clear();
        }
    }

    private SurfaceColumnScan(LevelChunkSection[] sections, int minY, Scratch scratch, BlockState defaultBlock) {
        this.sections = sections;
        this.minY = minY;
        this.palettes = new AdrenalinePaletteRevision[sections.length];
        scratch.prepare(sections.length);
        this.revisions = scratch.revisions;
        this.masks = scratch.masks;
        this.defaultBlock = defaultBlock;
        this.flags = scratch.flags;
        this.ids = scratch.ids;
        this.states = scratch.states;
        for (int i = 0; i < sections.length; i++) {
            this.palettes[i] = (AdrenalinePaletteRevision) sections[i].getStates();
            this.palettes[i].adrenaline$beginReads();
        }
    }

    static SurfaceColumnScan create(LevelChunkSection[] sections, int minY, Scratch scratch, BlockState defaultBlock) {
        if (!SectionPaletteBuilder.available() || (minY & 15) != 0 || !ORIGINAL_READS) return null;
        for (LevelChunkSection section : sections) {
            if (section.getClass() != LevelChunkSection.class || section.getStates().getClass() != PalettedContainer.class
                || !(section.getStates() instanceof AdrenalinePaletteRevision)) return null;
        }
        return new SurfaceColumnScan(sections, minY, scratch, defaultBlock);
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
        if (this.revisions[section] != revision) this.decode(section, revision);
        return this.masks[section];
    }

    private void decode(int section, long revision) {
        int[] masks = this.masks[section];
        if (masks == null) this.masks[section] = masks = new int[256];
        if (!SectionPaletteBuilder.scan(this.sections[section].getStates(), this.defaultBlock, this.flags, masks)) {
            this.states.clear();
            SectionPaletteBuilder.unpack(this.sections[section].getStates(), this.ids, this.states);
            int[] flags = this.states.size() <= this.flags.length ? this.flags : new int[this.states.size()];
            for (int id = 0; id < this.states.size(); id++) {
                flags[id] = SectionPaletteBuilder.surfaceFlags(this.states.get(id), this.defaultBlock);
            }
            Arrays.fill(masks, 0);
            for (int index = 0; index < 4096; index++) {
                masks[index & 255] |= flags[this.ids[index]] << (index >> 8);
            }
        }
        this.revisions[section] = revision;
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
            int candidates = masks[column] & ((2 << (y & 15)) - 1);
            if (candidates != 0) return this.minY + section * 16 + 31 - Integer.numberOfLeadingZeros(candidates);
            y = this.minY + section * 16 - 1;
        }
        return y;
    }

    int defaultBottom(int x, int y, int z, int limit, BlockState state) {
        if (state != this.defaultBlock) return y;
        int column = (z & 15) * 16 + (x & 15);
        while (y > limit) {
            int next = y - 1;
            int section = (next - this.minY) >> 4;
            if (section < 0 || section >= this.sections.length) return y;
            int[] masks = this.masks(section);
            if (masks == null) return y;
            int candidates = (masks[column] >>> 16) & ((2 << (next & 15)) - 1);
            y = this.minY + section * 16;
            if (candidates != 0) return Math.max(limit, y + 32 - Integer.numberOfLeadingZeros(candidates));
        }
        return limit;
    }

    void afterWrite(int x, int y, int z) {
        int section = (y - this.minY) >> 4;
        if (section < 0 || section >= this.sections.length || this.masks[section] == null) return;
        AdrenalinePaletteRevision palette = this.palettes[section];
        long revision = palette.adrenaline$revision();
        int column = (z & 15) * 16 + (x & 15);
        if (revision == this.revisions[section] + 1
            && palette.adrenaline$lastIndex() == (y & 15) * 256 + column
            && palette.adrenaline$lastValue() instanceof BlockState actual) {
            int flags = SectionPaletteBuilder.surfaceFlags(actual, this.defaultBlock);
            this.masks[section][column] = (this.masks[section][column] & ~(0x10001 << (y & 15))) | (flags << (y & 15));
            this.revisions[section] = revision;
        }
    }

    int fillSpan(MutableBlockPos position, int bottom, int top, BlockState state) {
        int x = position.getX() & 15;
        int z = position.getZ() & 15;
        int column = z * 16 + x;
        int y = top;
        while (y >= bottom) {
            int section = (y - this.minY) >> 4;
            LevelChunkSection target = this.sections[section];
            AdrenalinePaletteRevision palette = this.palettes[section];
            long revision = this.revisions[section];
            if (target.getStates() != palette || revision != palette.adrenaline$revision()) return y;
            int low = Math.max(bottom, this.minY + section * 16);
            int range = (2 << (y & 15)) - (1 << (low & 15));
            if (((this.masks[section][column] >>> 16) & range) != 0) return y;
            while (y >= low) {
                position.setY(y);
                target.setBlockState(x, y & 15, z, state);
                revision++;
                if (palette.adrenaline$revision() != revision || palette.adrenaline$lastIndex() != (y & 15) * 256 + column
                    || palette.adrenaline$lastValue() != state || target.getStates() != palette) return y - 1;
                y--;
            }
            if (state != this.defaultBlock) this.masks[section][column] |= range << 16;
            this.revisions[section] = revision;
        }
        return y;
    }

    void close() {
        if (this.closed) return;
        this.closed = true;
        for (AdrenalinePaletteRevision palette : this.palettes) palette.adrenaline$endReads();
        this.states.clear();
    }
}
