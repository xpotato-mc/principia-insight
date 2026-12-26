package dev.xpotato.mc.insight.search;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.function.Predicate;

/** A query owns its iterator. Keep matching references only, stop at one lookahead result. */
public final class PageScan<T> {
    private final Iterator<T> source;
    private final Predicate<T> filter;
    private final ArrayList<T> matches = new ArrayList<>();
    private final int size;
    private int offset;

    public PageScan(Iterator<T> source, Predicate<T> filter, int pageSize) {
        if (pageSize <= 0) throw new IllegalArgumentException();
        this.source = source;
        this.filter = filter;
        this.size = pageSize;
    }

    public boolean pending() { return !hasNext() && source.hasNext(); }
    public boolean hasNext() { return matches.size() > offset + size; }
    public int page() { return offset / size; }
    public int count() { return Math.min(size, matches.size() - offset); }
    public T at(int row) {
        if (row < 0 || row >= count()) throw new IndexOutOfBoundsException(row);
        return matches.get(offset + row);
    }

    public void next() { if (hasNext()) offset += size; }
    public void previous() { if (offset >= size) offset -= size; }

    /** Soft time limit: never interrupt a predicate (e.g. another mod's ingredient test). */
    public int step(int limit, long nanos) {
        if (limit <= 0 || nanos <= 0 || !pending()) return 0;
        long start = System.nanoTime();
        int checked = 0;
        do {
            T entry = source.next();
            if (filter.test(entry)) matches.add(entry);
            checked++;
        } while (checked < limit && pending() && System.nanoTime() - start < nanos);
        return checked;
    }
}
