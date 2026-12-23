package net.fly.adrenaline.natives;

import java.util.List;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public record NativeGroup(Feature operation, List<NativeGroup> children) {

    public NativeGroup {
        children = List.copyOf(children);
        if (operation != null && !children.isEmpty() || operation == null && children.size() < 2) {
            throw new IllegalArgumentException("Native groups require an operation or at least two children");
        }
        if (operation == null) {
            int level = children.get(0).level();
            int members = 0;
            for (NativeGroup child : children) {
                if (child.level() != level || (members & child.members()) != 0) {
                    throw new IllegalArgumentException("Native groups require distinct operations at equal levels");
                }
                members |= child.members();
            }
        }
    }

    public static NativeGroup operation(Feature feature) {
        return new NativeGroup(feature, List.of());
    }

    public static NativeGroup combine(NativeGroup... children) {
        return new NativeGroup(null, List.of(children));
    }

    public int level() {
        return this.operation != null ? 0 : this.children.get(0).level() + 1;
    }

    public int members() {
        if (this.operation != null) return 1 << this.operation.ordinal();
        int members = 0;
        for (NativeGroup child : this.children) members |= child.members();
        return members;
    }

    public void count(int[] totals) {
        totals[this.level()]++;
        for (NativeGroup child : this.children) child.count(totals);
    }
}
