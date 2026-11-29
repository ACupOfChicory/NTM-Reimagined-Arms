package acup.gunfeel;

import static acup.gunfeel.ModelHitZones.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

// H1: 26.2's ModelHits' surface, armourZone and partAt before (Old, word for word) on the game's own Vec3, against core's
// ModelHitZones.surface (three doubles) and ModelHits' armourZone and partAt now (the Vec3 handed on as its x, y, z):
// bit for bit, on boxes straight, turned, skewed, flat and tiny, and points on, in, off and a hair off their faces.
// The rest of the zones: core's ModelHitZonesSameTest.
@SuppressWarnings({"unused", "all"})
class ModelHitZonesVec3Test {
    static final class Old {
    /** how far a point lies off a box's surface, blocks: out of it, or in from its nearest face */
    static double surface(ModelBox b,Vec3 p) {
        Vec3 u=new Vec3(b.ux(),b.uy(),b.uz()),v=new Vec3(b.vx(),b.vy(),b.vz()),w=new Vec3(b.wx(),b.wy(),b.wz());
        double det=u.dot(v.cross(w));if(!Double.isFinite(det) || Math.abs(det)<1e-12) return Double.POSITIVE_INFINITY;
        var d=p.subtract(b.x(),b.y(),b.z());
        double[] f={d.dot(v.cross(w))/det,u.dot(d.cross(w))/det,u.dot(v.cross(d))/det},len={u.length(),v.length(),w.length()};
        double out=0,in=Double.POSITIVE_INFINITY;
        for(int i=0;i<3;i++) {
            double o=Math.max(0,Math.max(-f[i],f[i]-1))*len[i];out+=o*o;
            in=Math.min(in,Math.min(f[i],1-f[i])*len[i]);
        }
        return out>0?Math.sqrt(out):in;
    }

    /** a shot lies on the face of the box it hit: further off any face than this, it lies on none (blocks, 1/50 px) */
    static final double ON_FACE=1.0/16/50;

    /**
     * The bots: the part of the piece of armour a shot (in the model's frame) lies on, or null when the box whose face
     * it lies on is no armour (the bare model: its own zones) or it lies on none. The nearest face of all the boxes is
     * the one hit: a shot through a helmet's open face onto the head lies on the head's face, within the helmet.
     */
    static Zone armourZone(List<ModelBox> boxes,Vec3 local) {
        ModelBox best=null;double least=ON_FACE;
        for(var b:boxes) { double d=surface(b,local);if(d<least) { least=d;best=b; } }
        return best==null || !armourPiece(best.part())?null:armourPartZone(best.part());
    }

    /** how far off a part's drawn surface a shot may lie and still be on it, blocks (1/8 px) */
    static final double ON_PART=1.0/16/8;

    /**
     * The part whose drawn surface (a cube's faces, a mesh's triangles) a shot (in the model's frame) lies on, the
     * nearest within {@link #ON_PART}, or null. A short probe across the point along each axis, both ways: the part the
     * shot met crosses it about its middle (the face it went in by or the one it would leave by), a part the point is
     * merely inside of at its start. Parts further off the point than that are not probed.
     */
    static ModelBox partAt(List<ModelBox> boxes,Vec3 local) {
        ModelBox best=null;double least=ON_PART;
        for(var b:boxes) {
            if(!b.containsPoint(local.x,local.y,local.z) && surface(b,local)>ON_PART) continue;
            for(int axis=0;axis<3;axis++) for(int sign=-1;sign<=1;sign+=2) {
                double dx=axis==0?sign*ON_PART:0,dy=axis==1?sign*ON_PART:0,dz=axis==2?sign*ON_PART:0;
                double t=b.clip(local.x-dx,local.y-dy,local.z-dz,local.x+dx,local.y+dy,local.z+dz);
                if(t<0) continue;
                double d=Math.abs(t-.5)*2*ON_PART;
                if(d<least) { least=d;best=b; }
            }
        }
        return best;
    }
    }

    static final String[] NAMES = {"root/head", "root/body", "root/right_arm", "root/head/armor/draws/0", "root/body/armor/draws/0",
            "root/left_leg/armor/draws/0", "x/armor/slots/0/draws/0/tree/root/head", "mesh/Helmet"};

    static ModelBox box(Random r) {
        String name = NAMES[r.nextInt(NAMES.length)];
        double x = r.nextGaussian(), y = r.nextGaussian(), z = r.nextGaussian();
        double a = 0.05 + r.nextDouble(), b = 0.05 + r.nextDouble(), c = 0.05 + r.nextDouble();
        return switch (r.nextInt(6)) {
            case 0, 1 -> new ModelBox(name, x, y, z, a, 0, 0, 0, b, 0, 0, 0, c);
            case 2, 3 -> {
                double yaw = r.nextDouble() * 2 * Math.PI, pitch = (r.nextDouble() - .5) * Math.PI;
                double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
                yield new ModelBox(name, x, y, z, cy * a, 0, -sy * a, sy * sp * b, cp * b, cy * sp * b, sy * cp * c, -sp * c, cy * cp * c);
            }
            case 4 -> new ModelBox(name, x, y, z, r.nextGaussian(), r.nextGaussian(), r.nextGaussian(), r.nextGaussian(),
                    r.nextGaussian(), r.nextGaussian(), r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
            default -> r.nextBoolean() ? new ModelBox(name, x, y, z, a, 0, 0, 0, b, 0, 0, 0, 0)
                    : new ModelBox(name, x, y, z, 1e-5, 0, 0, 0, 1e-5, 0, 0, 0, 1e-5);
        };
    }

    static double frame(Random r) {
        return switch (r.nextInt(6)) {
            case 0 -> 0;
            case 1 -> 1;
            case 2 -> -0.2 + r.nextDouble() * 1.4;
            case 3 -> (r.nextDouble() - .5) * 2e-3;
            case 4 -> 1 + (r.nextDouble() - .5) * 2e-3;
            default -> r.nextDouble();
        };
    }

    @Test
    void pointsOnTheGamesVec3AsBefore() {
        Random r = new Random(31);
        int inf = 0, face = 0, zoned = 0, part = 0;
        for (int k = 0; k < 200000; k++) {
            int n = 1 + r.nextInt(4);
            List<ModelBox> boxes = new ArrayList<>(n);
            for (int i = 0; i < n; i++) boxes.add(box(r));
            ModelBox at = boxes.get(r.nextInt(n));
            double f = frame(r), g = frame(r), h = frame(r);
            Vec3 p = new Vec3(at.x() + f * at.ux() + g * at.vx() + h * at.wx(), at.y() + f * at.uy() + g * at.vy() + h * at.wy(),
                    at.z() + f * at.uz() + g * at.vz() + h * at.wz());
            for (ModelBox b : boxes) {
                double old = Old.surface(b, p), now = ModelHitZones.surface(b, p.x, p.y, p.z);
                assertEquals(Double.doubleToRawLongBits(old), Double.doubleToRawLongBits(now), () -> b + " " + p);
                if (old == Double.POSITIVE_INFINITY) inf++;
                else if (old < 1.0 / 16 / 50) face++;
            }
            ModelHitZones.Zone zo = Old.armourZone(boxes, p);
            assertSame(zo, ModelHits.armourZone(boxes, p), () -> boxes + " " + p);
            if (zo != null) zoned++;
            ModelBox po = Old.partAt(boxes, p);
            assertSame(po, ModelHits.partAt(boxes, p), () -> boxes + " " + p);
            if (po != null) part++;
        }
        System.out.println("ModelHitZonesVec3Test: flat or tiny " + inf + ", on a face " + face + ", in armour's zone " + zoned + ", on a part " + part);
        assertTrue(inf >= 1000 && face >= 10000 && zoned >= 1000 && part >= 10000, inf + " " + face + " " + zoned + " " + part);
    }
}
