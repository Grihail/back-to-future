package com.futureold.waterlog.data;

import java.util.function.IntConsumer;

/** Waterlogged cells of one chunk column by section; any height. */
public final class ChunkMask {

    private static final class Table {

        static final Table EMPTY = new Table(new SectionMask[0], 0);

        final SectionMask[] sections;
        final int min;

        Table(SectionMask[] sections, int min) {
            this.sections = sections;
            this.min = min;
        }
    }

    private volatile Table table = Table.EMPTY;

    /** The fluid key at a cell (x, z: only the low 4 bits are used), -1 if the cell is not waterlogged. */
    public int get(int x, int y, int z) {
        SectionMask section = section(y >> 4);
        return section == null ? -1 : section.get(SectionMask.index(x, y, z));
    }

    public boolean contains(int x, int y, int z) {
        return get(x, y, z) >= 0;
    }

    /** Sets (key 0..255) or clears (key -1) a cell. Returns whether anything changed. */
    public boolean set(int x, int y, int z, int key) {
        int sy = y >> 4;
        SectionMask section = section(sy);
        if (section == null) {
            if (key < 0) {
                return false;
            }
            section = new SectionMask();
            section.set(SectionMask.index(x, y, z), key);
            put(sy, section);
            return true;
        }
        boolean changed = section.set(SectionMask.index(x, y, z), key);
        if (changed && section.isEmpty()) {
            put(sy, null);
        }
        return changed;
    }

    public SectionMask section(int sectionY) {
        Table t = this.table;
        int i = sectionY - t.min;
        return i >= 0 && i < t.sections.length ? t.sections[i] : null;
    }

    /** Puts (or removes, with null) a whole section, for loading and for the client packets. */
    public void put(int sectionY, SectionMask section) {
        if (section != null && section.isEmpty()) {
            section = null;
        }
        Table t = this.table;
        int i = sectionY - t.min;
        if (i >= 0 && i < t.sections.length) {
            t.sections[i] = section;
            return;
        }
        if (section == null) {
            return;
        }
        int length = t.sections.length;
        int newMin = length == 0 ? sectionY : Math.min(t.min, sectionY);
        int newMax = length == 0 ? sectionY : Math.max(t.min + length - 1, sectionY);
        SectionMask[] grown = new SectionMask[newMax - newMin + 1];
        if (length != 0) {
            System.arraycopy(t.sections, 0, grown, t.min - newMin, length);
        }
        grown[sectionY - newMin] = section;
        this.table = new Table(grown, newMin);
    }

    public boolean isEmpty() {
        for (SectionMask section : this.table.sections) {
            if (section != null) {
                return false;
            }
        }
        return true;
    }

    /** Calls the consumer with the index of every non-empty section, from the lowest. */
    public void forEachSection(IntConsumer consumer) {
        Table t = this.table;
        for (int i = 0; i < t.sections.length; i++) {
            if (t.sections[i] != null) {
                consumer.accept(t.min + i);
            }
        }
    }

    public void clear() {
        this.table = Table.EMPTY;
    }
}
