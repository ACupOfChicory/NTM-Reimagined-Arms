package acup.gunfeel;

import net.minecraft.util.Vec3;

/** 1.7.10's points as core's (Vec3d) and back (26.2: Vecs), and 26.2's operations on them where 1.7.10's are others. */
public final class Vecs {
    private Vecs() {
    }

    public static Vec3d of(Vec3 v) {
        return new Vec3d(v.xCoord, v.yCoord, v.zCoord);
    }

    public static Vec3 mc(Vec3d v) {
        return at(v.x(), v.y(), v.z());
    }

    public static Vec3 at(double x, double y, double z) {
        return Vec3.createVectorHelper(x, y, z);
    }

    /** a new point each time: 1.7.10's can be changed */
    public static Vec3 zero() {
        return at(0, 0, 0);
    }

    public static Vec3 add(Vec3 a, Vec3 b) {
        return at(a.xCoord + b.xCoord, a.yCoord + b.yCoord, a.zCoord + b.zCoord);
    }

    /** a - b (1.7.10's subtract is b - a) */
    public static Vec3 minus(Vec3 a, Vec3 b) {
        return at(a.xCoord - b.xCoord, a.yCoord - b.yCoord, a.zCoord - b.zCoord);
    }

    public static Vec3 scale(Vec3 v, double k) {
        return at(v.xCoord * k, v.yCoord * k, v.zCoord * k);
    }

    /** 26.2's normalize: zero below 1e-5 (1.7.10's: below 1e-4) */
    public static Vec3 normalize(Vec3 v) {
        double d = Math.sqrt(v.xCoord * v.xCoord + v.yCoord * v.yCoord + v.zCoord * v.zCoord);
        return d < 1.0E-5F ? zero() : at(v.xCoord / d, v.yCoord / d, v.zCoord / d);
    }
}
