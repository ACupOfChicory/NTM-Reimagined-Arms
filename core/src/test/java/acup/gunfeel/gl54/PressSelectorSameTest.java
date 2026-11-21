package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ShapeMesh;
import acup.gunfeel.gl54.OldPressScreens.Grenade;
import acup.gunfeel.gl54.OldPressScreens.Mag;
import acup.gunfeel.gl54.OldPressScreens.Press;
import acup.gunfeel.gl54.OldPressScreens.Rec;
import acup.gunfeel.host.render.ScreenCanvas;

// PressSelector and MagScreenLayout against the 26.2 code they came from (OldPressScreens): the same calls to the screen,
// with the same arguments in the same order, frame after frame; the same clicks and the same packets.
class PressSelectorSameTest {
    // the new code's canvas, writing what it is asked as the old code's record does
    static class Canvas implements ScreenCanvas {
        final Rec rec = new Rec();

        @Override public void blit(Object texture, int x, int y, float u, float v, int w, int h, int texW, int texH, int argb) {
            rec.add("blit", texture, x, y, u, v, w, h, texW, texH, argb);
        }

        @Override public void item(Object stack, int x, int y) {
            rec.add("item", stack, x, y);
        }

        @Override public void count(Object stack, float x, float y, float scale, String text) {
            rec.add("count", stack, x, y, scale, text);
        }

        @Override public void tooltip(Object lines, int mx, int my) {
            rec.add("tooltip", lines, mx, my);
        }

        @Override public void fill(int x0, int y0, int x1, int y1, int argb) {
            rec.add("fill", x0, y0, x1, y1, argb);
        }

        @Override public ShapeMesh mesh() { throw new UnsupportedOperationException(); }
        @Override public void shapes(ShapeMesh mesh) { throw new UnsupportedOperationException(); }
        @Override public void begin(float cx, float cy, float scale, boolean blur) { throw new UnsupportedOperationException(); }
        @Override public void end() { throw new UnsupportedOperationException(); }
        @Override public void icon(int choice, float x, float y, float scale) { throw new UnsupportedOperationException(); }
        @Override public void text(String s, float x, float y, int argb, float scale, int left) { throw new UnsupportedOperationException(); }
        @Override public int width(String s) { throw new UnsupportedOperationException(); }
        @Override public String tr(String key) { throw new UnsupportedOperationException(); }
    }

    // the new code's host on the same made-up press; counts what it is asked to make
    static final class Host implements PressSelector.Host {
        final Press press;
        int mags, grenades, tips;

        Host(Press press) {
            this.press = press;
        }

        @Override public Object magazine(List<String> layout) {
            mags++;
            return new Mag(layout);
        }

        @Override public String name(Object magazine) {
            return OldPressScreens.name((Mag) magazine);
        }

        @Override public Object grenade(String kind) {
            grenades++;
            return press.kinds.contains(kind) ? new Grenade(kind) : null;
        }

        @Override public boolean slotEmpty(int i) {
            return press.empty[i];
        }

        @Override public Object tooltip(Object magazine, String[] keys, int[] runs, int n) {
            tips++;
            List<String> lines = new ArrayList<>();
            lines.add(OldPressScreens.name((Mag) magazine));
            lines.add("order");
            for (int r = 0; r < n; r++) lines.add((runs[r] > 1 ? runs[r] + "× " : "") + keys[r]);
            lines.add("forget");
            return lines;
        }
    }

    static final String[] KINDS = {"he", "ap", "inc", "smoke", "acid", "zzz"};

    static List<List<String>> layouts(SplittableRandom r) {
        List<List<String>> out = new ArrayList<>();
        int n = r.nextInt(8);
        for (int i = 0; i < n; i++) {
            List<String> l = new ArrayList<>();
            int len = 1 + r.nextInt(r.nextInt(10) == 0 ? 12 : 8);
            // runs of the same kind, now and then
            for (int k = 0; k < len; k++) l.add(k > 0 && r.nextInt(3) == 0 ? l.get(k - 1) : KINDS[r.nextInt(KINDS.length)]);
            out.add(List.copyOf(l));
        }
        return List.copyOf(out);
    }

    static void press(SplittableRandom r, Press p) {
        for (int i = 0; i < p.empty.length; i++) p.empty[i] = r.nextInt(4) != 0;
        p.pressRecipes = r.nextInt(30);
        p.kinds = java.util.Set.of("he", "ap", "inc", "smoke", "acid");
    }

    @Test void sameScreenCallsAndClicks() {
        int frames = 0, drawn = 0, tips = 0, clicks = 0;
        for (long seed = 0; seed < 3_000; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            Press p = new Press();
            press(r, p);
            p.layouts = layouts(r);
            var old = new OldPressScreens.Extras();
            var now = new PressSelector();
            Host host = new Host(p);
            Rec oldRec = new Rec();
            Canvas canvas = new Canvas();
            int recipes = r.nextInt(16), left = r.nextInt(400), top = r.nextInt(300);
            String term = "";
            int selection = -1;
            for (int f = 0; f < 30; f++) {
                String at = "seed " + seed + " frame " + f;
                // now and then: the server sends the list again (a new list, the same or other layouts), a search, a press
                // change, a language change
                int event = r.nextInt(12);
                if (event == 0) p.layouts = r.nextBoolean() ? new ArrayList<>(p.layouts) : layouts(r);
                if (event == 1) term = new String[] {"", "he", "SMOKE", "zz", "magazine", "(ap"}[r.nextInt(6)];
                if (event == 2) press(r, p);
                if (event == 3) now.reset();
                if (old.changed(p) || event == 1) {
                    assertTrue(now.changed(p.layouts) || event == 1, at);
                    old.search(p, term, recipes);
                    now.search(p.layouts, term, host);
                }
                assertEquals(old.shown(), now.shown(), at + " shown");
                int pages = Math.max(0, (int) Math.ceil((recipes + old.shown() - 12) / 3.0));
                int index = r.nextInt(pages + 1);
                int choice = r.nextInt(4);
                selection = choice == 0 ? -1 : choice == 1 ? p.pressRecipes + r.nextInt(Math.max(1, p.layouts.size() + 1)) : choice == 2 ? selection : r.nextInt(40);
                old.draw(oldRec, p, index, recipes, selection);
                now.draw(canvas, host, OldPressScreens.Extras.TEXTURE, p.layouts, index, recipes, selection, p.pressRecipes,
                        OldPressScreens.Extras.stored(selection, p.pressRecipes, p.layouts.size()), 8);
                // the mouse: on a cell's edges or anywhere near the selector
                int cellX = 16 + 18 * r.nextInt(4), cellY = 17 + 18 * r.nextInt(3);
                int mx = left + (r.nextBoolean() ? cellX + new int[] {-1, 0, 1, 9, 17, 18, 19}[r.nextInt(7)] : r.nextInt(-5, 100));
                int my = top + (r.nextBoolean() ? cellY + new int[] {-1, 0, 1, 9, 17, 18, 19}[r.nextInt(7)] : r.nextInt(-5, 80));
                old.tooltip(oldRec, left, top, mx, my, index, recipes);
                now.tooltip(canvas, host, left, top, mx, my, index, recipes);
                if (r.nextInt(5) == 0) {
                    boolean shift = r.nextBoolean();
                    int a = old.click(oldRec, p, left, top, mx, my, index, recipes, shift, selection);
                    int b = now.click(left, top, mx, my, index, recipes, shift, selection, p.pressRecipes);
                    assertEquals(a, b, at + " click");
                    if (b != PressSelector.NOT_HIT) {
                        canvas.rec.add("send", now.forget() >= 0 ? "gunfeelForget=" + now.forget() : "selection=" + b);
                        canvas.rec.add("sound");
                        selection = b;
                        clicks++;
                    }
                }
                assertEquals(oldRec.ops, canvas.rec.ops, at);
                for (var op : oldRec.ops) {
                    if (op.get(0).equals("item")) drawn++;
                    if (op.get(0).equals("tooltip")) tips++;
                }
                oldRec.ops.clear();
                canvas.rec.ops.clear();
                frames++;
            }
        }
        // the frames do draw entries, ghosts and tooltips, and clicks land
        assertTrue(drawn > 200_000 && tips > 8_000 && clicks > 1_500, drawn + " " + tips + " " + clicks);
        assertEquals(90_000, frames);
    }

    // The tokens are made once: per layout of a list, per grenade kind, per hovered entry; again for a new list or a reset.
    @Test void tokensMadeOncePerListAndLanguage() {
        Press p = new Press();
        p.empty = new boolean[] {true, true, true, true, true, true, true, true, true, true};
        p.pressRecipes = 0;
        p.kinds = java.util.Set.of("he", "ap");
        p.layouts = List.of(List.of("he", "ap"), List.of("ap", "ap", "zzz"));
        var now = new PressSelector();
        Host host = new Host(p);
        Canvas canvas = new Canvas();
        now.search(p.layouts, "", host);
        for (int f = 0; f < 10; f++) {
            now.draw(canvas, host, "t", p.layouts, 0, 0, 1, 0, 1, 8);
            now.tooltip(canvas, host, 0, 0, 16 + 9, 17 + 18 + 9, 0, 0);
        }
        assertEquals(2, host.mags, "a magazine per layout");
        assertEquals(2, host.grenades, "a grenade per kind, an unknown kind asked once");
        assertEquals(1, host.tips, "one tooltip for the entry under the mouse");
        now.tooltip(canvas, host, 0, 0, 16 + 9, 17 + 9, 0, 0);
        assertEquals(2, host.tips, "another entry: its own tooltip");
        // the server sends the list again: new magazines
        p.layouts = new ArrayList<>(p.layouts);
        now.search(p.layouts, "", host);
        now.draw(canvas, host, "t", p.layouts, 0, 0, 1, 0, 1, 8);
        assertEquals(4, host.mags);
        // another language: all made again
        now.reset();
        now.draw(canvas, host, "t", p.layouts, 0, 0, 1, 0, 1, 8);
        now.tooltip(canvas, host, 0, 0, 16 + 9, 17 + 9, 0, 0);
        assertEquals(6, host.mags);
        assertEquals(4, host.grenades);
        assertEquals(3, host.tips);
    }

    @Test void sameMagazineWindow() {
        for (int left = -3; left < 400; left += 37)
            for (int top = -2; top < 300; top += 41) {
                Rec old = new Rec();
                Canvas now = new Canvas();
                OldPressScreens.magBackground(old, left, top);
                MagScreenLayout.draw(now, OldPressScreens.CRATE, left, top);
                assertEquals(old.ops, now.rec.ops, left + "," + top);
                assertEquals(3 + 22 + 9, old.ops.size());
            }
    }

    // a frame of the selector with its tooltip allocates nothing once its tokens are made
    @Test void aFrameAllocatesNothing() {
        Press p = new Press();
        java.util.Arrays.fill(p.empty, true);
        p.kinds = java.util.Set.of("he", "ap", "inc", "smoke", "acid");
        p.layouts = List.of(List.of("he", "ap", "inc"), List.of("smoke", "he"), List.of("acid", "ap", "ap", "he"), List.of("he"),
                List.of("inc", "inc", "smoke", "he", "he", "ap", "acid", "zzz"));
        var now = new PressSelector();
        Host host = new Host(p);
        ScreenCanvas quiet = new Canvas() {
            int n;

            @Override public void blit(Object texture, int x, int y, float u, float v, int w, int h, int texW, int texH, int argb) { n += x; }
            @Override public void item(Object stack, int x, int y) { n += y; }
            @Override public void count(Object stack, float x, float y, float scale, String text) { n++; }
            @Override public void tooltip(Object lines, int mx, int my) { n += mx; }
        };
        now.search(p.layouts, "", host);
        Runnable frame = () -> {
            now.draw(quiet, host, "t", p.layouts, 0, 0, 1, 0, 1, 8);
            now.tooltip(quiet, host, 0, 0, 16 + 18 + 9, 17 + 9, 0, 0);
            now.click(0, 0, 400, 400, 0, 0, false, 1, 0);
        };
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().threadId();
        for (int i = 0; i < 50_000; i++) frame.run();
        long least = Long.MAX_VALUE;
        for (int w = 0; w < 5; w++) {
            long a = threads.getThreadAllocatedBytes(tid);
            for (int i = 0; i < 10_000; i++) frame.run();
            least = Math.min(least, threads.getThreadAllocatedBytes(tid) - a);
        }
        assertEquals(0, least, "bytes in 10 000 frames");
    }
}
