package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

// What a bullet's client effects decide, without the world: where a hit's bits fly and how fast, which family of a
// sound a hit plays, how loud and how high, where a far sound is set and how many copies of it, a bullet passing the
// eyes, the whizz and the crack, a drawn crumb's colour. The version (26.2: BulletFx) reads the world, the sound and
// particle registries and makes the particles and sounds. The vector arithmetic is the version's Vec3's, in its order
// (26.2's javap: dot x·x' + y·y' + z·z', subtract as add of the negations, normalize with its float threshold to zero);
// the dice are the version's generator, drawn in the order it drew them.
public final class BulletFxBase {
    private BulletFxBase() {
    }

    // Vec3.normalize's threshold, a float literal in the game: below it, the zero vector
    static final double NORMAL_MIN = 1.0E-5F;

    // the bullet's direction bounced off the face (normal n), so the bits fly back towards the shooter:
    // dir.subtract(n.scale(2 * dir.dot(n))).normalize() into o
    public static void out(double dx, double dy, double dz, double nx, double ny, double nz, double[] o) {
        double k = 2 * (dx * nx + dy * ny + dz * nz);
        normalize(dx + -(nx * k), dy + -(ny * k), dz + -(nz * k), o);
    }

    // Vec3.normalize into o
    public static void normalize(double x, double y, double z, double[] o) {
        double d = Math.sqrt(x * x + y * y + z * z);
        if (d < NORMAL_MIN) {
            o[0] = 0.0;
            o[1] = 0.0;
            o[2] = 0.0;
            return;
        }
        o[0] = x / d;
        o[1] = y / d;
        o[2] = z / d;
    }

    // one bit's velocity along o, scattered: its speed first, then x's, y's and z's spread (a little up)
    public static void scatter(double[] o, GameRandom r, double[] v) {
        double sp = 0.05 + r.nextDouble() * 0.15;
        v[0] = (o[0] + r.nextGaussian() * 0.35) * sp;
        v[1] = (o[1] + r.nextGaussian() * 0.35) * sp + 0.03;
        v[2] = (o[2] + r.nextGaussian() * 0.35) * sp;
    }

    // sound families: an event `x` may come with `x.f1`, `x.f2`… (groups of similar-sounding tracks, sounds.json).
    // Hits of the same event within FAMILY_MS share one family, so one shot's pellets sound alike; the next shot rolls again
    private static final long FAMILY_MS = 80L;
    private static final Map<String, long[]> FAMILY = new HashMap<>();

    // n: how many families the version's sounds have for id (0: none, id itself)
    public static String family(String id, int n, GameRandom r) {
        if (n == 0) return id;
        long now = GunClock.millis();
        long[] last = FAMILY.get(id);
        if (last == null || now - last[0] > FAMILY_MS || last[1] >= n) {
            last = new long[] {now, r.nextInt(n)};
            FAMILY.put(id, last);
        }
        return id + ".f" + (last[1] + 1);
    }

    // explosive: a round that blows up there; its own blast is loud enough, the hit sound stays at the rule's volume
    public static float hitVolume(float volume, boolean explosive) {
        return volume * (explosive ? Math.min(1F, Config.hitVolume) : Config.hitVolume);
    }

    // a hit's (and the crack's) pitch, a little apart each time
    public static float pitch(float pitch, GameRandom r) {
        return pitch * (0.9F + r.nextFloat() * 0.2F);
    }

    // Minecraft plays no louder than volume 1: louder, the same track at the same pitch several times at once
    // (each copy at most 1)
    public static int copies(float volume) {
        return Math.min(4, Math.max(1, (int) Math.ceil(volume - 1e-3F)));
    }

    // a sound at `at` heard over `range` blocks, its track fading out over `fade`: with range > fade, set nearer the
    // ear on the same line, so it comes from the same side but fades as if over `range`; false when the ear is
    // `range` or more away (not played). p: where to play it
    public static boolean placed(double ax, double ay, double az, double ex, double ey, double ez, float range, float fade, double[] p) {
        if (range > fade) {
            double dx = ex - ax, dy = ey - ay, dz = ez - az;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d >= range) return false;
            double s = fade / range;
            p[0] = ex + (ax + -ex) * s;
            p[1] = ey + (ay + -ey) * s;
            p[2] = ez + (az + -ez) * s;
            return true;
        }
        p[0] = ax;
        p[1] = ay;
        p[2] = az;
        return true;
    }

    // a stretch a bullet flew this frame, a..b, as it passes the eyes e: the nearest point is along the stretch, not
    // its end (else it is still coming or already gone); false when it is not. out: the nearest point and how far
    public static boolean pass(double ax, double ay, double az, double bx, double by, double bz, double ex, double ey, double ez, double[] out) {
        double abx = bx + -ax, aby = by + -ay, abz = bz + -az;
        double l2 = abx * abx + aby * aby + abz * abz;
        double k = l2 < 1e-9 ? 0.0 : Math.clamp(((ex + -ax) * abx + (ey + -ay) * aby + (ez + -az) * abz) / l2, 0.0, 1.0);
        if (l2 >= 1e-9 && (k <= 0.0 || k >= 1.0)) return false;
        double nx = ax + abx * k, ny = ay + aby * k, nz = az + abz * k;
        double dx = ex - nx, dy = ey - ny, dz = ez - nz;
        out[0] = nx;
        out[1] = ny;
        out[2] = nz;
        out[3] = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return true;
    }

    // the whizz of a bullet d from the eyes within the rule's radius: closer, louder and a little higher
    public static float close(double d, float radius) {
        return (float) (1.0 - d / radius);
    }

    public static float whizzVolume(float volume, float close) {
        return volume * (0.4F + 0.6F * close);
    }

    // faster bullets (NTM's usual is 10 blocks a tick) higher too
    public static float whizzPitch(float pitch, double speed, float close, GameRandom r) {
        float fast = (float) Math.clamp(Math.pow(speed / 10.0, 0.25), 0.9, 1.15);
        return pitch * fast * (0.9F + 0.15F * close) * (0.88F + r.nextFloat() * 0.24F);
    }

    // passing right by the head: the snap of the bullet's shock wave, louder the nearer
    public static float crackVolume(float volume, double d, float crackRadius) {
        return volume * (float) (0.6 + 0.4 * (1.0 - d / Math.max(0.01, crackRadius)));
    }

    // a drawn crumb's colour: a pixel near the hit (up to 2 pixels off, four tries for one not all but clear), else
    // the hit's own
    public static int crumbColor(MeshTex tex, float u, float v, double du, double dv, GameRandom r) {
        int c = 0;
        for (int i = 0; i < 4 && (c >>> 24) < 26; i++)
            c = tex.color(u + (float) ((r.nextInt(5) - 2) * du), v + (float) ((r.nextInt(5) - 2) * dv));
        if ((c >>> 24) < 26) c = tex.color(u, v);
        return c;
    }

    // a colour channel (shift 16 red, 8 green, 0 blue) shaded as block crumbs are
    public static float shade(int c, int shift) {
        return 0.6F * ((c >> shift) & 255) / 255F;
    }
}
