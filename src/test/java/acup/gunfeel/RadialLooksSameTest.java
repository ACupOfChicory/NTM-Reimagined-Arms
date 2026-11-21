package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.gl54.MagLogic;
import acup.gunfeel.host.render.GuiCanvas;
import acup.gunfeel.host.render.RadialEntries;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class RadialLooksSameTest {
    private static final List<String> STYLES = List.of("steel", "petals", "bubbles", "ntm", "glass", "arc");

    record Case(String style, int n, int hover, int cur, float ms, float[] h, float any, int ammo, int acc,
            boolean hide, int missing, AmmoStats[] stats) {
        @Override
        public String toString() {
            return style + " n=" + n + " hover=" + hover + " cur=" + cur + " ms=" + ms + " h=" + Arrays.toString(h)
                    + " any=" + any + " ammo=" + ammo + " acc=" + Integer.toHexString(acc) + " hide=" + hide + " missing=" + missing;
        }
    }

    @TestFactory
    Stream<DynamicTest> allSixLooks() {
        return STYLES.stream().map(style -> DynamicTest.dynamicTest(style, () -> {
            int cases = 0;
            for (int n : new int[] {1, 3, 16}) for (int cur : new int[] {-1, 0}) {
                for (int ammo = 0; ammo < 3; ammo++) for (int acc : new int[] {0xFF8C1A, 0x49A6E9}) {
                    sequence(new Case(style, n, 0, cur, 0, new float[n], 0, ammo, acc, false, 0, stats(n)));
                    cases++;
                }
            }
            assertEquals(36, cases);
        }));
    }

    @Test
    void hiddenCountsMissingIconsAndAbsentStats() {
        for (String style : STYLES) {
            for (int ammo = 0; ammo < 3; ammo++) {
                for (int missing = 0; missing < 3; missing++) {
                    for (AmmoStats[] stats : new AmmoStats[][] {null, new AmmoStats[0], new AmmoStats[3]}) {
                        sequence(new Case(style, 3, 0, -1, 1000, new float[] {1, .5F, 0}, .7F,
                                ammo, 0xFF8C1A, true, missing, stats));
                    }
                }
            }
        }
    }

    @Test
    void reopeningRefreshesTheSameCaptionAndTranslations() {
        Case c = new Case("steel", 3, 0, 1, 1000, new float[] {1, .5F, .5F}, .7F,
                0, 0xFF8C1A, false, 0, stats(3));
        RecordingCanvas old = new RecordingCanvas(), now = new RecordingCanvas(true);
        Entries before = new Entries(c, old), after = new Entries(c, now);
        RadialLooks.Frame f = new RadialLooks.Frame();
        for (int opening = 0; opening < 2; opening++) {
            old.translation = now.translation = opening == 0 ? "" : " new translation";
            before.items.get(0).name = after.items.get(0).name = opening == 0 ? "Shell (Slug)" : "Cartridge (Bullet)";
            f.open();
            for (int frame = 0; frame < 32; frame++) same(c, f, old, now, before, after);
        }
    }

    @Test
    void bubblesFloatCompareHandlesSignedZeroAndNaN() {
        Case c = new Case("bubbles", 7, 0, 1, 1000, new float[] {0F, -0F, Float.NaN, 1, 1, 0, Float.NaN}, .7F,
                0, 0xFF8C1A, false, 0, stats(7));
        RecordingCanvas old = new RecordingCanvas(), now = new RecordingCanvas(true);
        Entries before = new Entries(c, old), after = new Entries(c, now);
        RadialLooks.Frame f = new RadialLooks.Frame();
        f.open();
        for (int frame = 0; frame < 32; frame++) same(c, f, old, now, before, after);
    }

    @TestFactory
    Stream<DynamicTest> changingCountsWithStationarySelection() {
        return Stream.of(0, 1).map(ammo -> DynamicTest.dynamicTest(ammo == 0 ? "count" : "magazines", () -> {
            Case c = new Case("steel", 3, 1, 0, 1000, new float[] {0, 1, 0}, 1,
                    ammo, 0xFF8C1A, false, 0, stats(3));
            RecordingCanvas old = new RecordingCanvas(), now = new RecordingCanvas(true);
            Entries before = new Entries(c, old), after = new Entries(c, now);
            RadialLooks.Frame f = new RadialLooks.Frame();
            f.open();
            for (int frame = 0; frame < 32; frame++) {
                before.setCount(frame < 16 ? 125 : 43);
                after.setCount(frame < 16 ? 125 : 43);
                same(c, f, old, now, before, after);
            }
        }));
    }

    static AmmoStats[] stats(int n) {
        AmmoStats[] out = new AmmoStats[n];
        for (int i = 0; i < n; i++) {
            out[i] = new AmmoStats(12.5F + i * 2, i % 2 == 0 ? 1 : 8, i % 3 == 0 ? 2 : 1, i % 2, .15F);
        }
        return out;
    }

    private static void sequence(Case initial) {
        RecordingCanvas old = new RecordingCanvas(), now = new RecordingCanvas(true);
        Entries oldEntries = new Entries(initial, old), entries = new Entries(initial, now);
        RadialLooks.Frame f = new RadialLooks.Frame();
        for (int opening = 0; opening < 2; opening++) {
            old.translation = now.translation = opening == 0 ? "" : " other translation";
            f.open();
            for (int frame = 0; frame < 32; frame++) {
                int hover = frame % 8 == 0 ? -1 : frame / 8 % 2 == 0 ? 0 : initial.n - 1;
                float[] h = new float[initial.n];
                for (int i = 0; i < h.length; i++) h[i] = frame % 4 < 3 ? (frame % 4) / 2F : (i + 2) % 3 / 2F;
                int cur = frame < 16 ? initial.cur : initial.cur < 0 ? initial.n - 1 : -1;
                Case c = new Case(initial.style, initial.n, hover, cur, frame * 40, h, frame % 4 / 3F,
                        initial.ammo, initial.acc, initial.hide, initial.missing, initial.stats);
                int count = frame < 8 ? 0 : frame < 16 ? 125 : 43;
                oldEntries.setCount(count);
                entries.setCount(count);
                same(c, f, old, now, oldEntries, entries);
            }
        }
    }

    private static void same(Case c, RadialLooks.Frame f, RecordingCanvas old, RecordingCanvas now, Entries oldEntries, Entries entries) {
        old.clearFrame();
        now.clearFrame();
        oldEntries.clearReads();
        entries.clearReads();
        RadialMenuOld.draw(c, old, oldEntries.items);
        setup(f, c, now, entries);
        RadialLooks.draw(f, c.style, 427.5F, 240);
        int common = Math.min(old.calls.size(), now.calls.size());
        for (int i = 0; i < common; i++) {
            Call a = old.calls.get(i), b = now.calls.get(i);
            if (!a.equals(b)) fail(c + " call[" + i + "] old=" + a + " new=" + b + meshDifference(a, b));
        }
        assertEquals(old.calls.size(), now.calls.size(), () -> c + " call count");
        assertEquals(oldEntries.countCalls, entries.countCalls, () -> c + " count reads");
        assertEquals(oldEntries.magazineCalls, entries.magazineCalls, () -> c + " magazine reads");
        assertTrue(entries.nameCalls <= oldEntries.nameCalls, () -> c + " name reads");
        assertTrue(entries.stackCalls <= oldEntries.stackCalls, () -> c + " ammoStack reads");
        assertTrue(now.trCalls <= old.trCalls, () -> c + " translations");
        assertTrue(now.widthCalls <= old.widthCalls, () -> c + " widths");
        assertEquals(2, now.meshes);
        assertEquals(2, now.submitted);
        assertEquals("begin", now.calls.getFirst().kind);
        assertEquals("end", now.calls.getLast().kind);
        assertTrue(now.calls.get(now.calls.size() - 2).kind.equals("shapes"));
        if (c.hide) assertEquals(0, entries.countCalls);
    }

    static void setup(RadialLooks.Frame f, Case c, RecordingCanvas now, Entries entries) {
        f.g = now;
        f.entries = entries;
        f.stats = c.stats;
        f.n = c.n;
        f.hover = c.hover;
        f.cur = c.cur;
        f.acc = c.acc;
        f.step = RadialDial.TAU / c.n;
        f.open = RadialDial.open(c.ms);
        f.any = c.any;
        f.ms = c.ms;
        RadialDial.in(c.n, c.ms, f.in);
        f.h = c.h;
    }

    private static String meshDifference(Call a, Call b) {
        if (!a.kind.equals("shapes") || !b.kind.equals("shapes")) return "";
        MeshBits x = (MeshBits) a.args.getFirst(), y = (MeshBits) b.args.getFirst();
        int at = Arrays.mismatch(x.bits, y.bits);
        return " mesh word[" + at + "]";
    }

    record Call(String kind, List<Object> args) {
    }

    record MeshBits(int id, int[] bits) {
        @Override
        public boolean equals(Object other) {
            return other instanceof MeshBits m && id == m.id && Arrays.equals(bits, m.bits);
        }

        @Override
        public int hashCode() {
            return 31 * id + Arrays.hashCode(bits);
        }

        @Override
        public String toString() {
            return "mesh=" + id + " words=" + bits.length;
        }
    }

    static class RecordingCanvas implements GuiCanvas {
        final List<Call> calls = new ArrayList<>();
        final List<ShapeMesh> made = new ArrayList<>();
        List<Ammo> items;
        int meshes, submitted;
        int trCalls, widthCalls;
        String translation = "";
        final boolean pooled;
        final ShapeMesh[] pool = {new ShapeMesh(), new ShapeMesh()};

        RecordingCanvas() { this(false); }

        RecordingCanvas(boolean pooled) { this.pooled = pooled; }

        void clearFrame() {
            calls.clear();
            made.clear();
            meshes = submitted = trCalls = widthCalls = 0;
        }

        void call(String kind, Object... args) {
            calls.add(new Call(kind, List.of(args)));
        }

        private static int bits(float f) {
            return Float.floatToRawIntBits(f);
        }

        @Override
        public ShapeMesh mesh() {
            ShapeMesh mesh = pooled ? pool[meshes] : new ShapeMesh();
            if (pooled) mesh.reset();
            made.add(mesh);
            call("mesh", meshes++);
            return mesh;
        }

        @Override
        public void shapes(ShapeMesh mesh) {
            int[] bits = new int[5 + mesh.n * 3];
            bits[0] = bits(mesh.feather);
            bits[1] = bits(mesh.minX);
            bits[2] = bits(mesh.minY);
            bits[3] = bits(mesh.maxX);
            bits[4] = bits(mesh.maxY);
            for (int i = 0; i < mesh.n; i++) {
                bits[5 + i * 3] = bits(mesh.xy[i * 2]);
                bits[6 + i * 3] = bits(mesh.xy[i * 2 + 1]);
                bits[7 + i * 3] = mesh.col[i];
            }
            call("shapes", new MeshBits(made.indexOf(mesh), bits));
            submitted++;
        }

        @Override
        public void begin(float cx, float cy, float scale, boolean blur) {
            call("begin", bits(cx), bits(cy), bits(scale), blur);
        }

        @Override
        public void end() {
            call("end");
        }

        @Override
        public void icon(int choice, float x, float y, float scale) {
            Stack s = items.get(choice).ammoStack();
            if (s == null || s.isEmpty()) return;
            recordIcon(choice, x, y, scale);
        }

        void recordIcon(int choice, float x, float y, float scale) {
            call("icon", choice, bits(x), bits(y), bits(scale));
        }

        @Override
        public void text(String s, float x, float y, int argb, float scale, int left) {
            call("text", s, bits(x), bits(y), argb, bits(scale), left);
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int argb) {
            call("fill", x0, y0, x1, y1, argb);
        }

        @Override
        public int width(String s) {
            widthCalls++;
            return s.chars().map(c -> 3 + c % 7).sum();
        }

        @Override
        public String tr(String key) {
            trCalls++;
            return translation + switch (key) {
                case "ntmgunfeel.ammo.damage" -> "Damage";
                case "ntmgunfeel.ammo.head" -> "Head hit";
                case "ntmgunfeel.ammo.armor" -> "Armour";
                case "ntmgunfeel.gl54.order" -> "Order";
                default -> throw new AssertionError(key);
            };
        }
    }

    static class Ammo {
        final Entries owner;
        final int index;
        int reserve;
        String name;
        final Stack stack;

        Ammo(Entries owner, int index, int reserve, String name, int missing) {
            this.owner = owner;
            this.index = index;
            this.reserve = reserve;
            this.name = name;
            this.stack = missing == 1 ? null : new Stack(this, missing == 2);
        }

        Stack ammoStack() {
            owner.stackCalls++;
            return stack;
        }

        int count() {
            owner.countCalls++;
            return reserve;
        }
    }

    static final class Stack {
        final Ammo ammo;
        final boolean empty;

        Stack(Ammo ammo, boolean empty) {
            this.ammo = ammo;
            this.empty = empty;
        }

        boolean isEmpty() {
            return empty;
        }

        Stack getHoverName() {
            return this;
        }

        String getString() {
            ammo.owner.nameCalls++;
            return ammo.name;
        }
    }

    static final class GrenadeAmmo extends Ammo {
        final List<String> contents;
        final String kind;
        final MagazineCount magazines;

        GrenadeAmmo(Entries owner, int index, List<String> contents, String kind, int missing) {
            super(owner, index, 0, "Magazine (" + kind + ")", missing);
            this.contents = contents;
            this.kind = kind;
            this.magazines = new MagazineCount(owner, index + 2);
        }

        String contentsKind() {
            return contents == null ? kind : MagLogic.kind(contents);
        }

        GrenadeKind grenade() {
            return GrenadeKind.of(contentsKind());
        }
    }

    // The reference appends this field directly to a string. toString counts reads without changing the reference.
    static final class MagazineCount {
        final Entries owner;
        int value;
        String text;

        MagazineCount(Entries owner, int value) { this.owner = owner; set(value); }

        void set(int value) { this.value = value; text = Integer.toString(value); }

        int read() { owner.magazineCalls++; return value; }

        @Override public String toString() { read(); return text; }
    }

    static final class Entries implements RadialEntries {
        final Case c;
        final RecordingCanvas canvas;
        final List<Ammo> items = new ArrayList<>();
        int countCalls, magazineCalls, nameCalls, stackCalls;

        void clearReads() { countCalls = magazineCalls = nameCalls = stackCalls = 0; }

        void setCount(int value) {
            for (Ammo ammo : items) {
                if (ammo.index % 3 != 0) ammo.reserve = value;
                if (ammo instanceof GrenadeAmmo grenade) grenade.magazines.set(value);
            }
        }

        Entries(Case c, RecordingCanvas canvas) {
            this.c = c;
            this.canvas = canvas;
            canvas.items = items;
            for (int i = 0; i < c.n; i++) {
                if (c.ammo == 0) {
                    items.add(new Ammo(this, i, i % 3 == 0 ? -1 : i % 3 == 1 ? 0 : 125,
                            i % 2 == 0 ? "Shell 12 (Slug)" : "Cartridge", c.missing));
                } else {
                    String kind = i % 3 == 0 ? "he" : i % 3 == 1 ? "airburst" : "smoke";
                    List<String> contents = c.ammo == 2 ? List.of("he", "airburst", "smoke", "unknown", "inc")
                            : i % 5 == 4 ? null : i % 5 == 3 ? List.of() : List.of(kind, kind, kind);
                    items.add(new GrenadeAmmo(this, i, contents, kind, c.missing));
                }
            }
        }

        @Override
        public boolean hideCount() {
            return c.hide;
        }

        @Override
        public int count(int choice) {
            return items.get(choice).count();
        }

        @Override
        public String name(int choice) {
            Stack s = items.get(choice).ammoStack();
            return s == null || s.isEmpty() ? null : s.getHoverName().getString();
        }

        @Override
        public boolean grenades(int choice) {
            return items.get(choice) instanceof GrenadeAmmo;
        }

        @Override
        public int magazines(int choice) {
            return ((GrenadeAmmo) items.get(choice)).magazines.read();
        }

        @Override
        public List<String> contents(int choice) {
            return ((GrenadeAmmo) items.get(choice)).contents;
        }

        @Override
        public String contentsKind(int choice) {
            return ((GrenadeAmmo) items.get(choice)).contentsKind();
        }

        @Override
        public GrenadeKind grenade(int choice) {
            return ((GrenadeAmmo) items.get(choice)).grenade();
        }
    }
}
