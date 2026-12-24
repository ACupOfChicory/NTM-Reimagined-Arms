package acup.gunfeel.fire;

import java.util.Iterator;
import java.util.List;

import acup.gunfeel.Vec3d;

/**
 * Burning fuel's lumps on a body (StickyFuel's, the server's): where one sits on the body, where that is in the world,
 * how many a body holds, a hit making one new again or a new one (the oldest going for it on a full body), their
 * burning down, the newest passed on in melee, and how they are told to the clients. The bodies, their burning (NTM's)
 * and the packets are the version's.
 */
final class StickyLumps {
    static final int NAPALM = 0, BALEFIRE = 1;
    /** Ticks a lump burns after the last hit on it: napalm 10 s, balefire 15 s (the owner 11-19). */
    static final int[] LIFE = {200, 300};
    /** NTM's burning kept at least this many ticks while a lump is on (NTM's own then goes on a second after the last). */
    static final int KEEP = 20;
    /** A hit this close to a lump of its kind makes that one new again. */
    static final double SAME = 0.25;

    /**
     * A lump on a body: where (from the body's centre at its feet, in the body's turn: x and z in half widths, y in
     * heights); on the part of its model it hit when the body's pose is known (the model hitboxes' capture: the owner
     * 11-19, the fire goes with the arm or the leg it is on): the part's name, which of the parts so named, the place
     * along its edges (0..1). Whose fuel it is: the flamer's pair (null: of none) and who lit it (an id, -1 for none),
     * wherever it goes from there.
     */
    static final class Lump {
        float x, y, z;
        byte kind;
        int left;
        String part;
        int nth;
        float a, b, c;
        String pair;
        int shooter = -1;
    }

    private StickyLumps() {
    }

    /** Lumps a body holds at most: its box's sides and top in square blocks, 3 to 16 (a zombie or a player 5). */
    static int most(float w, float h) {
        return Math.max(3, Math.min(16, Math.round(4F * w * h + w * w)));
    }

    /**
     * A point on a body to a lump: turned into the body's frame; one on its sides put on the round of it (the box does
     * not turn with the body, the lump does). The body at {@code ex, ey, ez} (its feet), turned {@code bodyYaw}
     * degrees, its box {@code w} by {@code h}.
     */
    static Lump local(double atX, double atY, double atZ, double ex, double ey, double ez, float bodyYaw, float w, float h) {
        float hw = Math.max(0.05F, w * 0.5F);
        h = Math.max(0.05F, h);
        double dx = atX - ex, dz = atZ - ez;
        double yaw = Math.toRadians(bodyYaw), c = Math.cos(yaw), s = Math.sin(yaw);
        double lx = dx * c + dz * s, lz = -dx * s + dz * c;
        Lump l = new Lump();
        l.y = (float) Math.max(0.0, Math.min(1.0, (atY - ey) / h));
        double r = Math.sqrt(lx * lx + lz * lz);
        boolean top = l.y > 0.97F && r < hw * 0.95;
        if (!top && r > 1e-4) {
            lx *= hw / r;
            lz *= hw / r;
        }
        l.x = (float) (lx / hw);
        l.z = (float) (lz / hw);
        if (top) l.y = 1F;
        return l;
    }

    /** A lump's place in the world: from a body at {@code px, py, pz} turned {@code bodyYaw} degrees, its box w x h. */
    static Vec3d world(float lx, float ly, float lz, double px, double py, double pz, float bodyYaw, float w, float h) {
        double yaw = Math.toRadians(bodyYaw), c = Math.cos(yaw), s = Math.sin(yaw);
        double x = lx * w * 0.5, z = lz * w * 0.5;
        return new Vec3d(px + x * c - z * s, py + ly * h, pz + x * s + z * c);
    }

    /**
     * A hit of {@code kind} at the new lump {@code n} on a body w x h holding {@code lumps}: one of its kind a quarter
     * block off it is new again (false), else {@code n} is put on, the oldest gone for it on a full body (true: the
     * clients to be told).
     */
    static boolean stick(List<Lump> lumps, Lump n, int kind, float w, float h, int most) {
        n.kind = (byte) kind;
        n.left = LIFE[kind];
        float hw = w * 0.5F;
        for (Lump l : lumps) {
            if (l.kind != kind) continue;
            double dx = (l.x - n.x) * hw, dy = (l.y - n.y) * h, dz = (l.z - n.z) * hw;
            if (dx * dx + dy * dy + dz * dz < SAME * SAME) {
                l.left = LIFE[kind];
                l.pair = n.pair;
                l.shooter = n.shooter;
                return false;
            }
        }
        if (lumps.size() >= most) {
            Lump oldest = lumps.getFirst();
            for (Lump l : lumps) if (l.left < oldest.left) oldest = l;
            lumps.remove(oldest);
        }
        lumps.add(n);
        return true;
    }

    /** A tick of a body's lumps: each burns down, napalm's go out when it is wet; true when any went. */
    static boolean burn(List<Lump> lumps, boolean wet) {
        boolean changed = false;
        for (Iterator<Lump> li = lumps.iterator(); li.hasNext();) {
            Lump l = li.next();
            if (--l.left <= 0 || wet && l.kind == NAPALM) {
                li.remove();
                changed = true;
            }
        }
        return changed;
    }

    /** Which burnings the lumps keep going: 1 NTM's fire (napalm's), 2 its balefire, both or none. */
    static int burning(List<Lump> lumps) {
        int b = 0;
        for (Lump l : lumps) {
            if (l.kind == NAPALM) b |= 1;
            if (l.kind == BALEFIRE) b |= 2;
        }
        return b;
    }

    /** The lump passed on in melee: the newest (most left), the first of those. */
    static Lump newest(List<Lump> lumps) {
        Lump best = lumps.getFirst();
        for (Lump l : lumps) if (l.left > best.left) best = l;
        return best;
    }

    /**
     * The lumps as the clients are told them: {@code width} bytes each into the array returned (place, kind, its part
     * as an index into {@code parts}, filled here, -1 for none or a name longer than {@code partName}, which of them,
     * the place on it).
     */
    static byte[] encode(List<Lump> lumps, int width, int partName, List<String> parts) {
        byte[] b = new byte[lumps.size() * width];
        for (int i = 0; i < lumps.size(); i++) {
            Lump l = lumps.get(i);
            int o = i * width;
            b[o] = (byte) Math.round(l.x * 127F);
            b[o + 1] = (byte) Math.round(l.y * 255F - 128F);
            b[o + 2] = (byte) Math.round(l.z * 127F);
            b[o + 3] = l.kind;
            int pi = -1;
            if (l.part != null && l.part.length() <= partName) {
                pi = parts.indexOf(l.part);
                if (pi < 0) {
                    pi = parts.size();
                    parts.add(l.part);
                }
            }
            b[o + 4] = (byte) pi;
            b[o + 5] = (byte) Math.min(127, l.nth);
            b[o + 6] = (byte) Math.round(l.a * 255F);
            b[o + 7] = (byte) Math.round(l.b * 255F);
            b[o + 8] = (byte) Math.round(l.c * 255F);
        }
        return b;
    }
}
