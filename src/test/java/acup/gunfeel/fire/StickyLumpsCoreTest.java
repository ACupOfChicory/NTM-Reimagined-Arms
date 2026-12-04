package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import net.minecraft.world.phys.Vec3;

/**
 * StickyLumps in core keeps burning fuel's lumps on bodies as StickyFuel did on 26.2 (StickyFuelOld): bodies of many
 * sizes and turns hit all over, on their tops, from inside and far off, with both fuels; hits a quarter block apart made
 * new again, full bodies losing their oldest, lumps burning down, napalm's out in the wet, the newest passed on, the
 * clients told; every lump, every byte the same.
 */
class StickyLumpsCoreTest {
    private static final String[] PARTS = {null, "head", "body", "left_arm", "right_leg", "a_part_name_far_too_long_for_the_packet_to_carry_it_at_all"};

    private static void same(List<StickyFuelOld.Lump> a, List<StickyLumps.Lump> b, String at) {
        assertEquals(a.size(), b.size(), at + " lumps");
        for (int i = 0; i < a.size(); i++) {
            var x = a.get(i);
            var y = b.get(i);
            String w = at + " lump " + i;
            assertEquals(Float.floatToRawIntBits(x.x), Float.floatToRawIntBits(y.x), w + " x");
            assertEquals(Float.floatToRawIntBits(x.y), Float.floatToRawIntBits(y.y), w + " y");
            assertEquals(Float.floatToRawIntBits(x.z), Float.floatToRawIntBits(y.z), w + " z");
            assertEquals(x.kind, y.kind, w + " kind");
            assertEquals(x.left, y.left, w + " left");
            assertSame(x.part, y.part, w + " part");
            assertEquals(x.nth, y.nth, w);
            assertEquals(x.a, y.a, 0F, w);
            assertEquals(x.b, y.b, 0F, w);
            assertEquals(x.c, y.c, 0F, w);
        }
    }

    @Test
    void lumpsAsOn262() {
        Random r = new Random(31);
        int merged = 0, evicted = 0, burnt = 0, tops = 0;
        for (int body = 0; body < 300; body++) {
            float w = r.nextInt(8) == 0 ? 0.02F : 0.3F + r.nextFloat() * 2.5F, h = r.nextInt(8) == 0 ? 0.03F : 0.4F + r.nextFloat() * 3F;
            double ex = r.nextGaussian() * 1000, ey = 60 + r.nextDouble() * 20, ez = r.nextGaussian() * 1000;
            float yaw = r.nextFloat() * 1440 - 720;
            assertEquals(StickyFuelOld.most(w, h), StickyLumps.most(w, h), "most");
            List<StickyFuelOld.Lump> a = new ArrayList<>();
            List<StickyLumps.Lump> b = new ArrayList<>();
            for (int k = 0; k < 120; k++) {
                String at = "body " + body + " step " + k;
                int op = r.nextInt(10);
                if (op < 6) {
                    // a hit: on its sides, its top, inside it, off it; now and then where one was (made new again)
                    double hx, hy, hz;
                    if (!a.isEmpty() && r.nextInt(4) == 0) {
                        var l = a.get(r.nextInt(a.size()));
                        Vec3 p = StickyFuelOld.world(l.x, l.y, l.z, ex, ey, ez, yaw, w, h);
                        hx = p.x + r.nextGaussian() * 0.05;
                        hy = p.y + r.nextGaussian() * 0.05;
                        hz = p.z + r.nextGaussian() * 0.05;
                    } else {
                        double t = r.nextDouble() * 6.3, far = r.nextInt(5) == 0 ? r.nextDouble() * 3 : w * 0.5 * r.nextDouble() * 1.2;
                        hx = ex + Math.cos(t) * far;
                        hz = ez + Math.sin(t) * far;
                        hy = r.nextInt(4) == 0 ? ey + h + r.nextDouble() * 0.05 : ey + (r.nextDouble() * 1.4 - 0.2) * h;
                    }
                    int kind = r.nextInt(2);
                    var na = StickyFuelOld.local(new Vec3(hx, hy, hz), ex, ey, ez, yaw, w, h);
                    var nb = StickyLumps.local(hx, hy, hz, ex, ey, ez, yaw, w, h);
                    if (na.y == 1F) tops++;
                    // (attach: the model's part, when its pose is known)
                    if (r.nextBoolean()) {
                        na.part = nb.part = PARTS[r.nextInt(PARTS.length)];
                        na.nth = nb.nth = r.nextInt(200);
                        na.a = nb.a = r.nextFloat();
                        na.b = nb.b = r.nextFloat();
                        na.c = nb.c = r.nextFloat();
                    }
                    int n = a.size(), sent = StickyFuelOld.sent;
                    boolean full = n >= StickyFuelOld.most(w, h);
                    StickyFuelOld.stick(a, na, kind, w, h);
                    boolean added = StickyLumps.stick(b, nb, kind, w, h, StickyLumps.most(w, h));
                    assertEquals(StickyFuelOld.sent > sent, added, at + " told");
                    if (!added) merged++;
                    else if (full) evicted++;
                } else if (op < 9) {
                    boolean wet = r.nextInt(4) == 0;
                    // (some ticks passed)
                    int ticks = 1 + r.nextInt(r.nextBoolean() ? 3 : 120);
                    for (int t = 0; t < ticks; t++) {
                        int before = a.size();
                        assertEquals(StickyFuelOld.tick(a, wet), StickyLumps.burn(b, wet), at + " burnt");
                        burnt += before - a.size();
                    }
                } else if (!a.isEmpty()) {
                    // melee: the newest passed on (off this body)
                    var x = StickyFuelOld.best(a);
                    var y = StickyLumps.newest(b);
                    assertEquals(a.indexOf(x), b.indexOf(y), at + " newest");
                    a.remove(x);
                    b.remove(y);
                }
                same(a, b, at);
                StickyFuelOld.keep(a);
                int burning = StickyLumps.burning(b);
                assertEquals(StickyFuelOld.keptNapalm, (burning & 1) != 0, at + " napalm kept");
                assertEquals(StickyFuelOld.keptBale, (burning & 2) != 0, at + " balefire kept");
                List<String> pa = new ArrayList<>(), pb = new ArrayList<>();
                assertArrayEquals(StickyFuelOld.payload(a, pa), StickyLumps.encode(b, StickyFuelPayload.BYTES, StickyFuelPayload.PART_NAME, pb), at + " told");
                assertEquals(pa, pb, at + " parts");
                for (int i = 0; i < a.size(); i++) {
                    var l = a.get(i);
                    double px = ex + r.nextGaussian(), py = ey, pz = ez + r.nextGaussian();
                    float turn = r.nextFloat() * 720 - 360;
                    Vec3 o = StickyFuelOld.world(l.x, l.y, l.z, px, py, pz, turn, w, h);
                    Vec3d c = StickyLumps.world(l.x, l.y, l.z, px, py, pz, turn, w, h);
                    assertEquals(o.x, c.x(), 0, at + " world x");
                    assertEquals(o.y, c.y(), 0, at + " world y");
                    assertEquals(o.z, c.z(), 0, at + " world z");
                }
            }
        }
        assertTrue(merged > 200 && evicted > 200 && burnt > 1000 && tops > 100, merged + " " + evicted + " " + burnt + " " + tops);
    }
}
