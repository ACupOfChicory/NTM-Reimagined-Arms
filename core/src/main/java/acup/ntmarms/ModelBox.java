package acup.ntmarms;

// Countered's ModelOBB approach (MIT, see third-party/accurate-hitboxes.txt): a model cube, transformed with its
// animated part. Coordinates are relative to the entity, not world floats. The three edges need not be orthogonal
// (parent nonuniform scale + child rotation can shear them). Intersect in the cube's own affine frame instead.
public record ModelBox(String part, double x, double y, double z,
        double ux, double uy, double uz, double vx, double vy, double vz, double wx, double wy, double wz, long mesh) {
    public ModelBox(String part, double x, double y, double z, double ux, double uy, double uz,
            double vx, double vy, double vz, double wx, double wy, double wz) {
        this(part, x, y, z, ux, uy, uz, vx, vy, vz, wx, wy, wz, 0);
    }
    public ModelBox withMesh(long id) { return new ModelBox(part, x, y, z, ux, uy, uz, vx, vy, vz, wx, wy, wz, id); }
    public static final int MAX_PART_NAME = 64;

    /**
     * The box as ModelPosePayload carries it, its numbers in floats: the client keeps for its own hits the pose it sends,
     * so the server's test is the client's to the bit. A shot along a face (a suit helmet's top, half a pixel over the
     * head) went in by the doubles and past by the floats' last digit.
     */
    public ModelBox sent() {
        return new ModelBox(part, (float) x, (float) y, (float) z, (float) ux, (float) uy, (float) uz, (float) vx, (float) vy, (float) vz,
                (float) wx, (float) wy, (float) wz, mesh);
    }
    // the point at (a, b, c) of the box's own frame (0..1 along each edge): ModelContours.point's arithmetic in its
    // order, on core's vector. Two copies of one sum: ModelBoxPointTest (26.2) holds them to the same bits.
    public Vec3d point(double a,double b,double c) {
        return new Vec3d(x()+a*ux()+b*vx()+c*wx(),y()+a*uy()+b*vy()+c*wy(),z()+a*uz()+b*vz()+c*wz());
    }
    public double[] numbers() {
        return new double[] {x, y, z, ux, uy, uz, vx, vy, vz, wx, wy, wz};
    }

    public boolean valid(double radius) {
        if (part == null || part.isEmpty() || part.length() > MAX_PART_NAME) return false;
        ModelMesh shape = mesh == 0 ? null : ModelMesh.get(mesh);
        if (mesh != 0 && shape == null) return false;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Double.isFinite(ux) || !Double.isFinite(uy)
                || !Double.isFinite(uz) || !Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)
                || !Double.isFinite(wx) || !Double.isFinite(wy) || !Double.isFinite(wz)) return false;
        if (Math.abs(determinant()) < 1e-12) return false;
        double[] bounds=shape==null?null:shape.boundsData();
        for (int i = 0; i < 8; i++) {
            double a = bounds==null?((i&1)==0?0:1):bounds[(i&1)==0?0:3];
            double b = bounds==null?((i&2)==0?0:1):bounds[(i&2)==0?1:4];
            double c = bounds==null?((i&4)==0?0:1):bounds[(i&4)==0?2:5];
            if (Math.abs(x + a * ux + b * vx + c * wx) > radius
                    || Math.abs(y + a * uy + b * vy + c * wy) > radius
                    || Math.abs(z + a * uz + b * vz + c * wz) > radius) return false;
        }
        return true;
    }

    /** every corner of what is drawn here within the box from (minX, minY, minZ) to (maxX, maxY, maxZ), in the entity's frame; the box valid */
    public boolean inside(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        ModelMesh shape = mesh == 0 ? null : ModelMesh.get(mesh);
        double[] bounds = shape == null ? null : shape.boundsData();
        for (int i = 0; i < 8; i++) {
            double a = bounds == null ? i & 1 : bounds[(i & 1) * 3], b = bounds == null ? i >> 1 & 1 : bounds[(i >> 1 & 1) * 3 + 1],
                    c = bounds == null ? i >> 2 : bounds[(i >> 2) * 3 + 2];
            double px = x + a * ux + b * vx + c * wx, py = y + a * uy + b * vy + c * wy, pz = z + a * uz + b * vz + c * wz;
            if (!(px >= minX && px <= maxX && py >= minY && py <= maxY && pz >= minZ && pz <= maxZ)) return false;
        }
        return true;
    }

    private double determinant() {
        return ux * (vy * wz - vz * wy) + uy * (vz * wx - vx * wz) + uz * (vx * wy - vy * wx);
    }
    // the point (px, py, pz), in the entity's frame as the box
    /** the point of this box nearest to (px, py, pz), along its own sides; null: a flat box */
    Vec3d nearest(double px,double py,double pz) {
        double det=determinant();if(!Double.isFinite(det) || Math.abs(det)<1e-12) return null;
        var p=local(px-x,py-y,pz-z,det);
        return point(Math.clamp(p[0],0,1),Math.clamp(p[1],0,1),Math.clamp(p[2],0,1));
    }
    boolean containsPoint(double px,double py,double pz) {
        double det=determinant();if(!Double.isFinite(det) || Math.abs(det)<1e-12) return false;
        var p=local(px-x,py-y,pz-z,det);
        for(double value:p) if(!Double.isFinite(value) || value< -1e-7 || value>1+1e-7) return false;
        if(mesh==0) return true;
        var shape=ModelMesh.get(mesh);return shape!=null && shape.clip(p,p)>=0;
    }

    // the segment from (fx, fy, fz) to (tx, ty, tz)
    double[] carrierSpan(double fx,double fy,double fz,double tx,double ty,double tz) {
        return span(fx,fy,fz,tx,ty,tz,0,1);
    }

    private double[] span(double fx,double fy,double fz,double tx,double ty,double tz,double min,double max) {
        double det=determinant(); if(Math.abs(det)<1e-12) return null;
        double[] a=local(fx-x,fy-y,fz-z,det),b=local(tx-x,ty-y,tz-z,det);
        double lo=0,hi=1;
        for(int i=0;i<3;i++) {
            double d=b[i]-a[i];
            if(Math.abs(d)<1e-12) { if(a[i]<min || a[i]>max) return null; }
            else {
                double p=(min-a[i])/d,q=(max-a[i])/d;
                lo=Math.max(lo,Math.min(p,q)); hi=Math.min(hi,Math.max(p,q));
                if(lo>=hi) return null;
            }
        }
        return new double[]{lo,hi};
    }

    boolean encloses(ModelBox other) {
        double det=determinant(); if(Math.abs(det)<1e-12) return false;
        for(int i=0;i<8;i++) {
            // the corner of `other` as ModelContours.point counts it, operation for operation
            double ka=(i&1)==0?0:1,kb=(i&2)==0?0:1,kc=(i&4)==0?0:1;
            double px=other.x()+ka*other.ux()+kb*other.vx()+kc*other.wx(),py=other.y()+ka*other.uy()+kb*other.vy()+kc*other.wy(),
                    pz=other.z()+ka*other.uz()+kb*other.vz()+kc*other.wz();
            var c=local(px-x,py-y,pz-z,det);
            for(double value:c) if(value<=1e-6 || value>=1-1e-6) return false;
        }
        return true;
    }

    // Fraction of the segment at its first intersection, including a start inside. -1 means no hit.
    public double clip(double ax, double ay, double az, double bx, double by, double bz) {
        double det = determinant();
        if (!Double.isFinite(det) || Math.abs(det) < 1e-12) return -1;
        double[] start = local(ax - x, ay - y, az - z, det);
        double[] end = local(bx - x, by - y, bz - z, det);
        double lo = 0, hi = 1;
        for (int i = 0; i < 3; i++) {
            double delta = end[i] - start[i];
            if (!Double.isFinite(start[i]) || !Double.isFinite(delta)) return -1;
            if (Math.abs(delta) < 1e-12) {
                if (start[i] < (mesh==0?0:-1e-9) || start[i] > (mesh==0?1:1+1e-9)) return -1;
            } else {
                double a = -start[i] / delta, b = (1 - start[i]) / delta;
                lo = Math.max(lo, Math.min(a, b));
                hi = Math.min(hi, Math.max(a, b));
                if (hi < lo) return -1;
            }
        }
        if (mesh == 0) return lo;
        ModelMesh shape = ModelMesh.get(mesh);
        return shape == null ? -1 : shape.clip(start, end);
    }

    private double[] local(double a, double b, double c, double det) {
        return new double[] {
                (a * (vy * wz - vz * wy) + b * (vz * wx - vx * wz) + c * (vx * wy - vy * wx)) / det,
                (a * (wy * uz - wz * uy) + b * (wz * ux - wx * uz) + c * (wx * uy - wy * ux)) / det,
                (a * (uy * vz - uz * vy) + b * (uz * vx - ux * vz) + c * (ux * vy - uy * vx)) / det};
    }
}
