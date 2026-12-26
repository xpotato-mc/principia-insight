package dev.xpotato.mc;

import dev.xpotato.mc.insight.search.PageScan;
import java.util.stream.IntStream;


final class PageScanTest {
    static void expect(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        var clock = new dev.xpotato.mc.insight.search.TickWindow();
        for (int i=0;i<20;i++) expect(clock.tick(i*50_000_000L)<0);
        expect(clock.tick(1_000_000_000L)==20f);
        for (int i=1;i<10;i++) expect(clock.tick(1_000_000_000L+i*100_000_000L)<0);
        expect(clock.tick(2_000_000_000L)==10f);
        clock.reset();
        expect(clock.tick(42_000_000_000L)<0);
        expect(clock.tick(44_000_000_000L)==0.5f);
        var full = new PageScan<>(IntStream.range(0, 100000).iterator(), n -> true, 5);
        expect(full.step(256, Long.MAX_VALUE) == 6 && full.hasNext() && !full.pending());
        expect(full.step(256, Long.MAX_VALUE) == 0 && full.at(4) == 4);
        full.next();
        expect(full.count() == 1 && full.at(0) == 5 && full.step(256, Long.MAX_VALUE) == 5);
        full.previous();
        expect(full.page() == 0 && full.at(0) == 0 && full.step(256, Long.MAX_VALUE) == 0);
        var sparse = new PageScan<>(IntStream.range(0, 100000).iterator(), n -> n == 99999, 5);
        int checked = 0;
        while (sparse.pending()) {
            int n = sparse.step(256, 1_500_000);
            expect(n > 0 && n <= 256);
            checked += n;
        }
        expect(checked == 100000 && sparse.count() == 1 && sparse.at(0) == 99999 && !sparse.hasNext());
        var empty = new PageScan<>(IntStream.empty().iterator(), n -> true, 5);
        expect(!empty.pending() && empty.count() == 0 && empty.step(256, Long.MAX_VALUE) == 0);
        for (boolean jis : new boolean[]{false,true}) checkLayout(jis);
    }

    static void checkLayout(boolean jis) {
        int special=0;
        var keys = new java.util.HashSet<Integer>();
        for (boolean extra : new boolean[]{false,true}) {
            var cells = new java.util.HashSet<Integer>();
            for (var cap : dev.xpotato.mc.insight.search.KeyLayout.page(extra,jis)) {
                if (cap.code()==0) special++;
                else expect(cap.code()<0 || keys.add(cap.code()));
                if (cap.code()==91) expect(cap.label().equals(jis?"@":"["));
                if (cap.code()==92) expect(cap.y()==(jis?3:2));
                if (cap.code()==257) expect(cap.h()==(jis?2:1));
                expect(cap.x()+cap.w()<=76 && cap.y()+cap.h()<=6);
                for (int x=cap.x();x<cap.x()+cap.w();x++)
                    for (int y=cap.y();y<cap.y()+cap.h();y++) expect(cells.add(100*y+x));
            }
        }
        expect(keys.size()==120 && special==(jis?5:0));
    }
}
