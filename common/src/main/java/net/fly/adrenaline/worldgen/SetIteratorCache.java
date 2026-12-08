package net.fly.adrenaline.worldgen;

import java.util.Iterator;
import java.util.Set;

public final class SetIteratorCache<T> {
    private Set<T> source;
    private Iterator<T> iterator;

    public Iterator<T> get(Set<T> source) {
        return this.source == source ? this.iterator : null;
    }

    public Iterator<T> remember(Set<T> source, Iterator<T> iterator) {
        this.source = source;
        this.iterator = iterator;
        return iterator;
    }

    public void invalidate(Set<?> source) {
        if (this.source == source) this.iterator = null;
    }
}
