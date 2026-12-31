package acup.ntmarms.scope;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.ntmarms.GameMath;
import acup.ntmarms.tacz.ScopeZoom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** The scopes as 26.2 and 1.21.1 counted them for themselves (Old, word for word) and as core does: the same to the last bit. */
class ScopeSameTest {
    private record OldLens(String model, String part, float turn, float x, float y, float z, float radius, float size, float ahead, float far, float zoom, String reticle, float cold) {
        static OldLens of(String model, String part, float x, float y, float z, float radius, float size, float zoom, String reticle) {
            return new OldLens(model, part, 0F, x, y, z, radius, size, 0.875F, radius * size / 0.294F, zoom, reticle, 0F);
        }

        float near(float share) {
            return far * share / size;
        }
    }

    private static final Map<String, OldLens> OLD = new LinkedHashMap<>();

    static {
        OldLens g3 = OldLens.of("g3", "Scope", 0F, 1.84F, -5.76F, 0.34F, 0.375F, 3.3F, "g3"), amat = OldLens.of("amat", "Scope", 0F, 1.625F, -7.01F, 0.328F, 0.375F, 5.7F, "amat"),
                revolver = new OldLens("lilmac", "Scope", -90F, 0F, 4.875F, -5.135F, 0.68F, 0.125F, 1F, 0.68F * 0.125F / 0.294F, 3.3F, "revolver", 0F);
        OLD.put("gun_g3_zebra", g3);
        OLD.put("gun_g3", g3);
        OLD.put("gun_amat", amat);
        OLD.put("gun_amat_subtlety", amat);
        OLD.put("gun_amat_penance", new OldLens(amat.model, amat.part, 0F, amat.x, amat.y, amat.z, amat.radius, amat.size, amat.ahead, amat.far, amat.zoom, "penance", 0.8F));
        OLD.put("gun_lasrifle", OldLens.of("lasrifle", "Scope", 0F, 2.9375F, -4.76F, 0.45F, 0.3125F, 4.55F, "lasrifle"));
        OLD.put("gun_stg77", OldLens.of("stg77", "Gun", 0F, 1.4375F, -2.76F, 0.283F, 0.5F, 3.3F, "stg77"));
        OLD.put("gun_carbine", OldLens.of("carbine", "Scope", 0F, 2F, -1.885F, 0.34F, 0.5F, 3.3F, "carbine"));
        OLD.put("gun_mas36", OldLens.of("mas36", "Scope", 0.5625F, 1.969F, -4.948F, 0.4535F, 0.375F, 3.3F, "mas36"));
        OLD.put("gun_charge_thrower", OldLens.of("charge_thrower", "Scope", 0.3125F, 1.625F, -5.01F, 0.17F, 0.5F, 3.3F, "thrower"));
        OLD.put("gun_heavy_revolver", revolver);
        OLD.put("gun_heavy_revolver_lilmac", revolver);
        OLD.put("gun_mandrake", OldLens.of("gun_mandrake", "Scope", 0F, 2.167F, -0.52F, 0.365F, 0.5F, 2.2F, "mandrake"));
        OLD.put("gun_selfcharger", OldLens.of("gun_selfcharger", "Scope", 0.168F, 2.562F, -1.03F, 0.158F, 0.5F, 4.55F, "selfcharger"));
    }

    private static float oldOpen(float aimed) {
        float t = GameMath.clamp((aimed - 0.55F) / (1F - 0.55F), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static float oldSwell(OldLens glass, float distance, float nearer, float open) {
        float shot = (distance + nearer) / distance;
        return Math.max(1F, GameMath.lerp(open, shot, glass.far / distance));
    }

    private static float[][] oldRim(OldLens glass, Matrix4f view, Matrix4f place, float open) {
        float[][] rim = new float[40][];
        for (int i = 0; i < 40; i++) {
            float a = GameMath.TWO_PI * i / 40;
            Vector3f v = place.transformPosition(glass.x + GameMath.cos(a) * glass.radius * open, glass.y + GameMath.sin(a) * glass.radius * open, glass.z, new Vector3f());
            if (view.transformPosition(v, new Vector3f()).z > -0.02F) return null;
            rim[i] = new float[] {v.x, v.y, v.z};
        }
        return rim;
    }

    private static void oldRing(List<float[]> to, OldLens glass, float inner, float outer, float near) {
        inner = Math.max(0F, inner);
        for (int i = 0; i < 40; i++) {
            float a = GameMath.TWO_PI * i / 40, b = GameMath.TWO_PI * (i + 1) / 40;
            oldPoint(to, glass, a, inner, near);
            oldPoint(to, glass, b, inner, near);
            oldPoint(to, glass, b, outer, near);
            oldPoint(to, glass, a, outer, near);
        }
    }

    private static void oldPoint(List<float[]> to, OldLens glass, float angle, float r, float near) {
        float x = GameMath.cos(angle) * r, y = GameMath.sin(angle) * r;
        to.add(new float[] {glass.x + x, glass.y + y, glass.z - near, 255, 255, 255, 0.5F - x / glass.radius / 2F, 0.5F - y / glass.radius / 2F});
    }

    private static void oldMetalRim(List<float[]> to, OldLens glass) {
        float[] steps = {1.02F, 1.045F, 1.06F, 1.105F, 1.12F, 1.165F};
        int[] light = {26, 62, 78, 40, 58}, lighter = {-8, 26, 40, 14, 26};
        for (int step = 0; step < light.length; step++) for (int i = 0; i < 96; i++) {
            float a = GameMath.TWO_PI * i / 96, b = GameMath.TWO_PI * (i + 1) / 96, inner = steps[step] * glass.radius, outer = steps[step + 1] * glass.radius;
            int cut = step == light.length - 1 && i % 3 == 0 ? 30 : 0;
            int from = light[step] - cut + Math.round(lighter[step] * GameMath.sin(a)), till = light[step] - cut + Math.round(lighter[step] * GameMath.sin(b));
            oldMetal(to, glass, a, inner, from);
            oldMetal(to, glass, b, inner, till);
            oldMetal(to, glass, b, outer, till);
            oldMetal(to, glass, a, outer, from);
        }
    }

    private static void oldMetal(List<float[]> to, OldLens glass, float angle, float r, int shade) {
        float x = GameMath.cos(angle) * r, y = GameMath.sin(angle) * r;
        to.add(new float[] {glass.x + x, glass.y + y, glass.z - glass.near(0.013F), shade, shade, shade + 3, 0.5F - x * 1.2F, 0.5F - y * 1.2F});
    }

    private static void same(List<float[]> old, List<float[]> now) {
        assertEquals(old.size(), now.size());
        for (int i = 0; i < old.size(); i++) assertArrayEquals(old.get(i), now.get(i), 0F);
    }

    @Test
    void theTable() {
        OLD.forEach((gun, o) -> {
            Lens l = Lens.of(gun);
            assertNotNull(l, gun);
            assertEquals(o.toString().replace("OldLens", "Lens"), l.toString());
            Vector3f at = new Vector3f();
            l.place(at);
            assertEquals(new Vector3f(-o.x * o.size, -o.y * o.size, o.far - o.ahead - o.z * o.size), at);
            assertEquals(o.far * 0.115F, l.push());
        });
        assertNull(Lens.of("gun_greasegun"));
        assertNull(Lens.of(null));
    }

    @Test
    void whatIsDrawnRoundIt() {
        OLD.forEach((gun, o) -> {
            Lens l = Lens.of(gun);
            for (float open : new float[] {0.011F, 0.3F, 0.77F, 1F}) {
                List<float[]> old = new ArrayList<>(), now = new ArrayList<>();
                float r = o.radius * open;
                oldRing(old, o, r * 0.98F, r + o.radius * 0.02F, o.near(0.017F));
                Eyepiece.ring(l, open, (x, y, z, red, green, blue, u, v) -> now.add(new float[] {x, y, z, red, green, blue, u, v}));
                same(old, now);
            }
            List<float[]> old = new ArrayList<>(), now = new ArrayList<>();
            oldMetalRim(old, o);
            Eyepiece.rim(l, (x, y, z, red, green, blue, u, v) -> now.add(new float[] {x, y, z, red, green, blue, u, v}));
            same(old, now);
        });
    }

    @Test
    void onTheScreenAndTheConeThroughIt() {
        Random random = new Random(7);
        int seen = 0, hidden = 0;
        for (int k = 0; k < 400; k++) for (Map.Entry<String, OldLens> e : OLD.entrySet()) {
            OldLens o = e.getValue();
            Lens l = Lens.of(e.getKey());
            float aimed = random.nextFloat() * 1.1F, open = oldOpen(aimed), nearer = random.nextFloat() * 0.05F;
            assertEquals(open, Lens.open(aimed));
            Matrix4f view = new Matrix4f().rotateX(random.nextFloat() - 0.5F).rotateY(random.nextFloat() * 6F);
            // its middle some way before the eye, now and then behind it
            Matrix4f place = view.invert(new Matrix4f()).translate(random.nextFloat() * 0.4F - 0.2F, random.nextFloat() * 0.4F - 0.2F, 0.1F - random.nextFloat())
                    .rotateY((float) Math.PI + random.nextFloat() * 0.2F).scale(o.size).translate(-o.x, -o.y, -o.z);
            Matrix4f screen = new Matrix4f().setPerspective(1.2F, 1.7F, 0.05F, 100F).mul(view).mul(place);
            float r = o.radius * open;
            Vector4f middle = screen.transform(new Vector4f(o.x, o.y, o.z, 1F)), side = screen.transform(new Vector4f(o.x - r, o.y, o.z, 1F)), top = screen.transform(new Vector4f(o.x, o.y + r, o.z, 1F));
            Lens.Glass now = l.seen(screen, nearer, open);
            if (middle.w <= 0F || side.w <= 0F || top.w <= 0F) assertNull(now);
            else {
                float x = middle.x / middle.w, y = middle.y / middle.w;
                assertEquals(new Lens.Glass(x, y, (float) Math.hypot(side.x / side.w - x, side.y / side.w - y), (float) Math.hypot(top.x / top.w - x, top.y / top.w - y), open, o.reticle, 0.4F,
                        oldSwell(o, middle.w, nearer, open), o.cold), now);
            }
            float[][] rim = oldRim(o, view, place, open);
            LensCut cut = l.cut(view, place, open);
            if (rim == null) {
                hidden++;
                assertNull(cut);
                continue;
            }
            seen++;
            Vector3f eye = view.invert(new Matrix4f()).transformPosition(new Vector3f());
            LensCut old = new LensCut(new float[] {eye.x, eye.y, eye.z}, rim);
            float[][] polygon = new float[4][];
            for (int i = 0; i < 4; i++) {
                Vector3f v = place.transformPosition(new Vector3f(o.x + (random.nextFloat() - 0.5F) * 3F, o.y + (random.nextFloat() - 0.5F) * 3F, o.z + 0.1F));
                polygon[i] = new float[] {v.x, v.y, v.z, i};
            }
            List<float[]> a = new ArrayList<>(), b = new ArrayList<>();
            old.cut(polygon, p -> a.addAll(List.of(p)));
            cut.cut(polygon, p -> b.addAll(List.of(p)));
            same(a, b);
        }
        assertTrue(seen > 1000 && hidden > 200, seen + " seen, " + hidden + " not");
    }

    /** a filter of the test's own: goes part of the way at each asking (TaCZ's goes by the clock) */
    private static final class Part implements ScopeMotion.Filter {
        private final float share;
        private float at;

        Part(float share, float at) {
            this.share = share;
            this.at = at;
        }

        @Override
        public float update(float to) {
            return at += (to - at) * share;
        }
    }

    private static final class OldCamera {
        Part aiming, world;
        boolean leaving;

        float eased(boolean scope, float raw) {
            if (aiming == null) aiming = new Part(0.3F, scope ? raw : 0F);
            float now = aiming.update(scope ? raw : 0F);
            if (!scope) return raw;
            return now > 0.999F ? 1F : now < 0.001F ? 0F : now;
        }

        float fov(OldLens l, float raw, float plain) {
            boolean scope = l != null;
            float to = scope ? (float) ScopeZoom.zoomed(l.zoom, raw, plain) : plain;
            if (world == null) world = new Part(0.2F, to);
            float now = world.update(to);
            if (scope) {
                leaving = true;
                return now;
            }
            leaving &= Math.abs(now - plain) > 0.2F;
            return leaving ? now : plain;
        }
    }

    @Test
    void theCamera() {
        Random random = new Random(11);
        List<String> guns = new ArrayList<>(OLD.keySet());
        for (int k = 0; k < 200; k++) {
            OldCamera old = new OldCamera();
            ScopeMotion now = new ScopeMotion(at -> new Part(0.3F, at), at -> new Part(0.2F, at));
            String gun = null;
            float raw = 0F;
            boolean up = false;
            for (int frame = 0; frame < 300; frame++) {
                if (random.nextInt(40) == 0) gun = random.nextInt(3) == 0 ? null : guns.get(random.nextInt(guns.size()));
                if (random.nextInt(30) == 0) up = !up;
                raw = GameMath.clamp(raw + (up ? 0.1F : -0.1F), 0F, 1F);
                OldLens o = gun == null ? null : OLD.get(gun);
                Lens l = Lens.of(gun);
                float plain = 70F + (frame % 100 == 0 ? 7F : 0F);
                assertEquals(old.eased(o != null, raw), now.raised(l, raw));
                assertEquals(old.fov(o, raw, plain), now.fov(l, raw, plain));
                assertEquals(o != null ? ScopeZoom.sensitivity(o.zoom, raw, 70) : 1D, ScopeMotion.mouse(l, raw, 70));
            }
        }
    }
}
