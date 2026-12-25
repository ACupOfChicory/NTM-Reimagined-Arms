package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import acup.gunfeel.gl54.Gl54Hud;
import acup.gunfeel.gl54.LowAmmoPlace;
import acup.gunfeel.host.NtmGunHud;

class HudPainterTest {
    private record Icon(boolean empty) {
    }

    static final class Drawing implements HudPainterOld.Draw {
        final List<Object> calls = new ArrayList<>();
        int skip, glyph;
        float heat;
        Object silhouette;
        long clock;
        void call(String name, Object... args) { calls.add(name); calls.addAll(Arrays.asList(args)); }
        @Override public int skip() { call("skip"); return skip; }
        @Override public int width(String text) { call("width", text); return text.length() * glyph; }
        @Override public boolean empty(Object item) { call("empty", item); return ((Icon) item).empty; }
        @Override public void text(String text, int x, int y, int color, boolean shadow) { call("text", text, x, y, color, shadow); }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) { call("fill", x0, y0, x1, y1, color); }
        @Override public void item(Object item, int x, int y) { call("item", item, x, y); }
        @Override public void push2x(int x, int y) {
            call("push"); call("translate", Float.floatToIntBits(x), Float.floatToIntBits(y));
            call("scale", Float.floatToIntBits(2F), Float.floatToIntBits(2F));
        }
        @Override public void pop() { call("pop"); }
        @Override public float heat() { call("heat"); return heat; }
        @Override public Object silhouette() { call("silhouette"); return silhouette; }
        @Override public void blit(Object silhouette, int x, int y, float u, float v, int w, int h, int tw, int th, int sw, int sh) {
            call("blit", silhouette, x, y, Float.floatToIntBits(u), Float.floatToIntBits(v), w, h, tw, th, sw, sh);
        }
        @Override public void nextStratum() { call("stratum"); }
        @Override public long lowClock() { call("clock"); return clock; }
        @Override public String translate(String key) { call("translate", key); return "LOW AMMO"; }
        LowAmmoPlace.Bars bars;
        @Override public LowAmmoPlace.Bars bars() { call("bars"); return bars; }
    }

    private static HudBase.Block block(int kind, Random random) {
        HudBase.Block b = new HudBase.Block();
        b.big = kind == NtmGunHud.HUD_BELT_INFINITE ? "∞" : kind == NtmGunHud.HUD_OTHER ? "12 / 30" : "009";
        b.small = kind == NtmGunHud.HUD_SINGLE ? (random.nextBoolean() ? "∞" : "0015") : kind == NtmGunHud.HUD_GL54 ? "0021" : null;
        b.lead = b.small == null ? 0 : 2;
        b.icon = random.nextInt(3) == 0 ? null : new Icon(random.nextBoolean());
        b.color = random.nextInt(); b.dim = random.nextInt();
        return b;
    }

    @Test
    @Timeout(10)
    void completeCallStreamMatchesHeadForAllBlockKindsAndLazyReads() {
        Random random = new Random(741294);
        float[] heats = {0F, 0.02F, 1F, Math.nextUp(0.02F), Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] healths = {-1F, 0F, 0.5F, 1F, Float.NaN, Float.intBitsToFloat(0x7fa12345), Float.POSITIVE_INFINITY};
        float[] bars = {-1F, 0F, 0.5F, 1F, Float.NaN};
        Object gun = new Object(), silhouette = new Object();
        for (int kind = 0; kind < 4; kind++) for (int skip = 0; skip < 3; skip++)
            for (float heat : heats) for (int flags = 0; flags < 32; flags++) {
                HudBase.Block b = block(kind, random);
                b.locked = (flags & 1) != 0;
                b.drawGun = (flags & 2) != 0;
                b.health = healths[random.nextInt(healths.length)];
                if (kind == NtmGunHud.HUD_GL54) b.gl = new Gl54Hud.Model(b.big, b.small, b.color, false,
                        bars[random.nextInt(bars.length)], (flags & 4) != 0 ? new int[] {0xFF123456, 0xFFABCDEF, 0} : new int[0], (flags & 8) != 0);
                Drawing a = new Drawing(), n = new Drawing();
                a.skip = n.skip = skip;
                a.heat = n.heat = heat;
                a.silhouette = n.silhouette = (flags & 16) != 0 ? silhouette : null;
                a.clock = n.clock = random.nextBoolean() ? 399L : 400L;
                a.glyph = n.glyph = random.nextInt(10);
                int right = random.nextInt(1000), bottom = random.nextInt(1000);
                HudPainterOld.block(a, gun, b, right, bottom);
                HudPainter.block(n, gun, b, right, bottom);
                assertEquals(a.calls, n.calls, "kind " + kind + " skip " + skip + " flags " + flags + " heat " + heat);
            }
    }

    @Test
    void stackedBlocksKeepTheirSpacingAndOrder() {
        NtmGunHud port = (NtmGunHud) Proxy.newProxyInstance(NtmGunHud.class.getClassLoader(), new Class<?>[] {NtmGunHud.class}, (p, m, a) -> {
            if (!m.getName().equals("hudBlocks")) throw new UnsupportedOperationException();
            int[] ints = (int[]) a[2]; float[] floats = (float[]) a[3]; String[] texts = (String[]) a[5];
            for (int i = 0; i < 5; i++) {
                ints[i * NtmGunHud.H_INTS + NtmGunHud.H_KIND] = NtmGunHud.HUD_OTHER;
                floats[i * NtmGunHud.H_FLOATS + NtmGunHud.H_DURABILITY] = 100;
                texts[i] = "block " + i;
            }
            return 5;
        });
        int count = HudBase.read(port, null, 0);
        Drawing a = new Drawing(), b = new Drawing();
        a.glyph = b.glyph = 6;
        Object gun = new Object();
        HudPainterOld.render(a, gun, count, 900, 500);
        HudPainter.render(b, gun, count, 900, 500);
        assertEquals(a.calls, b.calls);
    }

    // a GL-54 with {@code count} rounds as the only block, drawn at 427 x 240: what LOW AMMO's own call draws
    private static List<Object> low(int count, int skip, long clock, boolean block) {
        NtmGunHud port = (NtmGunHud) Proxy.newProxyInstance(NtmGunHud.class.getClassLoader(), new Class<?>[] {NtmGunHud.class}, (p, m, a) -> {
            ((int[]) a[2])[NtmGunHud.H_KIND] = NtmGunHud.HUD_GL54;
            ((Object[]) a[4])[NtmGunHud.H_GL54] = new Gl54Hud.Model("00" + count, "0021", -1, false, -1F, new int[0], count <= 2);
            return 1;
        });
        Drawing d = new Drawing();
        d.glyph = 6;
        d.skip = skip;
        d.clock = clock;
        d.bars = new LowAmmoPlace.Bars(427, 240, LowAmmoPlace.HOTBAR, 49, 49, 30, 59);
        // whatever was left of the frame before
        HudPainter.lowAmmo(d, 419, 232);
        int n = HudBase.read(port, null, 0);
        if (block) HudPainter.render(d, new Object(), n, 419, 232);
        d.calls.clear();
        HudPainter.lowAmmo(d, 419, 232);
        List<Object> first = new ArrayList<>(d.calls);
        d.calls.clear();
        HudPainter.lowAmmo(d, 419, 232);
        assertEquals(List.of(), d.calls, "once a frame");
        return first;
    }

    @Test
    void lowAmmoIsDrawnApartAndOnlyWhenItIsToShow() {
        List<Object> shown = low(2, 0, 0L, true);
        // centred on the silhouette, over the food's row (y 201), the block itself where it was
        int at = shown.indexOf("text");
        assertEquals(List.of("text", "LOW AMMO", 427 - 120 - 24, 240 - 48, Gl54Hud.LOW_COLOR, true), shown.subList(at, at + 6));
        for (List<Object> none : List.of(low(3, 0, 0L, true), low(2, 2, 0L, true), low(2, 0, 400L, true), low(2, 0, 0L, false)))
            assertEquals(-1, none.indexOf("text"));
    }
}
