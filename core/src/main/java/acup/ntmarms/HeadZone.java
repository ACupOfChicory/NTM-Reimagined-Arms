package acup.ntmarms;

import java.util.List;

/** Область головы — настоящая геометрия части, ограниченная плоскостями. Часть, которую без Flywheel сопоставили
 * коробкой вокруг её кубов (HeadProfiles.unite), — ещё и сами кубы (pieces): точка лежит хотя бы в одном из них, как
 * с Flywheel она лежит в сетке части. Пустой список — вся коробка. */
public record HeadZone(ModelBox box,List<Plane> planes,List<ModelBox> pieces) {
    public HeadZone { planes=List.copyOf(planes);pieces=List.copyOf(pieces); }
    public HeadZone(ModelBox box,List<Plane> planes) { this(box,planes,List.of()); }
    public record Plane(double x,double y,double z,double d) {
        public Plane {
            if(!Double.isFinite(x+y+z+d) || x*x+y*y+z*z<1e-16) throw new IllegalArgumentException("Неверная плоскость головы");
        }
        public boolean accepts(double px,double py,double pz) { return x*px+y*py+z*pz+d>=-1e-8; }
    }
    // the point (px, py, pz), in the frame of the zone's box
    public boolean contains(double px,double py,double pz) {
        if(planes.stream().anyMatch(plane->!plane.accepts(px,py,pz)) || !box.containsPoint(px,py,pz)) return false;
        if(pieces.isEmpty()) return true;
        for(var piece:pieces) if(piece.containsPoint(px,py,pz)) return true;
        return false;
    }
    /** Коэффициенты плоскости заданы в аффинной системе самой части. */
    public static HeadZone local(ModelBox box,List<Plane> local) { return local(box,local,List.of()); }
    public static HeadZone local(ModelBox box,List<Plane> local,List<ModelBox> pieces) {
        var u=new Vec3d(box.ux(),box.uy(),box.uz());var v=new Vec3d(box.vx(),box.vy(),box.vz());var w=new Vec3d(box.wx(),box.wy(),box.wz());
        double determinant=u.dot(v.cross(w));
        if(Math.abs(determinant)<1e-12) throw new IllegalArgumentException("Вырожденная часть головы");
        var origin=new Vec3d(box.x(),box.y(),box.z());
        var world=local.stream().map(p->{
            var normal=v.cross(w).scale(p.x()).add(w.cross(u).scale(p.y())).add(u.cross(v).scale(p.z())).scale(1/determinant);
            return new Plane(normal.x(),normal.y(),normal.z(),p.d()-normal.dot(origin));
        }).toList();
        return new HeadZone(box,world,pieces);
    }
    public static Plane localPlane(ModelBox box,Plane world) {
        return new Plane(world.x()*box.ux()+world.y()*box.uy()+world.z()*box.uz(),
                world.x()*box.vx()+world.y()*box.vy()+world.z()*box.vz(),
                world.x()*box.wx()+world.y()*box.wy()+world.z()*box.wz(),
                world.x()*box.x()+world.y()*box.y()+world.z()*box.z()+world.d());
    }
    /** how far the point is from the zone, 0 in it: never less than it is, and a little more by a corner the planes cut */
    public double off(Vec3d p) {
        if(contains(p.x(),p.y(),p.z())) return 0;
        double least=Double.POSITIVE_INFINITY;
        for(var part:pieces.isEmpty()?List.of(box):pieces) {
            var at=p;
            // in turn into the box and behind each plane, until it is in all of them
            for(int i=0;i<16;i++) {
                at=part.nearest(at.x(),at.y(),at.z());
                if(at==null) break;
                boolean cut=false;
                for(var plane:planes) {
                    double past=plane.x()*at.x()+plane.y()*at.y()+plane.z()*at.z()+plane.d();
                    if(past>=-1e-6) continue;
                    double k=-past/(plane.x()*plane.x()+plane.y()*plane.y()+plane.z()*plane.z());
                    at=at.add(plane.x()*k,plane.y()*k,plane.z()*k);cut=true;
                }
                if(!cut) { least=Math.min(least,at.distanceTo(p));break; }
            }
        }
        return least;
    }
    public static boolean contains(List<HeadZone> zones,double px,double py,double pz) {
        for(var zone:zones) if(zone.contains(px,py,pz)) return true;
        return false;
    }
    public static boolean visible(List<ModelBox> body,Vec3d point,Vec3d normal,double reach) {
        for(int sign:new int[]{-1,1}) {
            var from=point.add(normal.scale(sign*reach));boolean blocked=false;
            for(var box:body) {
                double t=box.clip(from.x(),from.y(),from.z(),point.x(),point.y(),point.z());
                if(t>=0 && t<1-1e-6) { blocked=true;break; }
            }
            if(!blocked) return true;
        }
        return false;
    }
}
