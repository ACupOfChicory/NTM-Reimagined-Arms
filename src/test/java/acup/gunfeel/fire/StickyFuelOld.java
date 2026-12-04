package acup.gunfeel.fire;

import java.util.Iterator;
import java.util.List;

import net.minecraft.world.phys.Vec3;

/**
 * StickyFuel's lumps as they were on 26.2 (StickyLumpsCoreTest's reference): the same code, the body's numbers given in
 * place of the LivingEntity, NTM's burning and the packets counted in place of being done.
 */
final class StickyFuelOld {
    static final int NAPALM = 0, BALEFIRE = 1;
    static final int[] LIFE = {200, 300};
    static final int KEEP = 20;
    static final double SAME = 0.25;
    static int sent;
    static boolean keptNapalm, keptBale;

    static final class Lump {
        float x, y, z;
        byte kind;
        int left;
        String part;
        int nth;
        float a, b, c;
    }

    static int most(float w, float h) {
        return Math.max(3, Math.min(16, Math.round(4F * w * h + w * w)));
    }

    static void stick(List<Lump> lumps, Lump n, int kind, float bbW, float bbH) {
        n.kind = (byte) kind;
        n.left = LIFE[kind];
        float hw = bbW * 0.5F, h = bbH;
        for (Lump l : lumps) {
            if (l.kind != kind) continue;
            double dx = (l.x - n.x) * hw, dy = (l.y - n.y) * h, dz = (l.z - n.z) * hw;
            if (dx * dx + dy * dy + dz * dz < SAME * SAME) {
                l.left = LIFE[kind];
                keep(lumps);
                return;
            }
        }
        if (lumps.size() >= most(bbW, bbH)) {
            Lump oldest = lumps.getFirst();
            for (Lump l : lumps) if (l.left < oldest.left) oldest = l;
            lumps.remove(oldest);
        }
        lumps.add(n);
        keep(lumps);
        sent++;
    }

    static Lump local(Vec3 at, double ex, double ey, double ez, float yBodyRot, float bbW, float bbH) {
        float hw = Math.max(0.05F, bbW * 0.5F), h = Math.max(0.05F, bbH);
        double dx = at.x - ex, dz = at.z - ez;
        double yaw = Math.toRadians(yBodyRot), c = Math.cos(yaw), s = Math.sin(yaw);
        double lx = dx * c + dz * s, lz = -dx * s + dz * c;
        Lump l = new Lump();
        l.y = (float) Math.max(0.0, Math.min(1.0, (at.y - ey) / h));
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

    static Vec3 world(float lx, float ly, float lz, double px, double py, double pz, float bodyYaw, float w, float h) {
        double yaw = Math.toRadians(bodyYaw), c = Math.cos(yaw), s = Math.sin(yaw);
        double x = lx * w * 0.5, z = lz * w * 0.5;
        return new Vec3(px + x * c - z * s, py + ly * h, pz + x * s + z * c);
    }

    static void keep(List<Lump> lumps) {
        boolean napalm = false, bale = false;
        for (Lump l : lumps) {
            napalm |= l.kind == NAPALM;
            bale |= l.kind == BALEFIRE;
        }
        keptNapalm = napalm;
        keptBale = bale;
    }

    static boolean tick(List<Lump> lumps, boolean wet) {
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

    static Lump best(List<Lump> from) {
        Lump best = from.getFirst();
        for (Lump l : from) if (l.left > best.left) best = l;
        return best;
    }

    static byte[] payload(List<Lump> lumps, List<String> parts) {
        int w = StickyFuelPayload.BYTES;
        byte[] b = new byte[lumps.size() * w];
        for (int i = 0; i < lumps.size(); i++) {
            Lump l = lumps.get(i);
            int o = i * w;
            b[o] = (byte) Math.round(l.x * 127F);
            b[o + 1] = (byte) Math.round(l.y * 255F - 128F);
            b[o + 2] = (byte) Math.round(l.z * 127F);
            b[o + 3] = l.kind;
            int pi = -1;
            if (l.part != null && l.part.length() <= StickyFuelPayload.PART_NAME) {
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
