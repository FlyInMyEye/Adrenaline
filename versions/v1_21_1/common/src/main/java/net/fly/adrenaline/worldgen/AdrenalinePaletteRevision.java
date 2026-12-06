package net.fly.adrenaline.worldgen;

public interface AdrenalinePaletteRevision {
    void adrenaline$beginReads();

    void adrenaline$endReads();

    long adrenaline$revision();

    void adrenaline$invalidateReads();

    int adrenaline$lastIndex();

    Object adrenaline$lastValue();
}
