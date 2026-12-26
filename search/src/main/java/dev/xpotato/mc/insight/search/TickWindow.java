package dev.xpotato.mc.insight.search;

/** One server-thread sample per completed interval, independent of configured tick rate. */
public final class TickWindow {
    private long start;
    private int intervals = -1;

    public void reset() { intervals = -1; }

    public float tick(long now) {
        if (intervals < 0) {
            start = now;
            intervals = 0;
            return -1;
        }
        intervals++;
        long elapsed = now - start;
        if (elapsed < 1_000_000_000L) return -1;
        float result = (float)(intervals * 1e9 / elapsed);
        start = now;
        intervals = 0;
        return result;
    }
}
