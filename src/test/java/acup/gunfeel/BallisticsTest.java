package acup.gunfeel;

/** Runs the shared K4 contract in this module. */
public final class BallisticsTest extends BallisticsContract {
    protected BeamWaterBase beam(java.util.List<double[]> spans,boolean on,double length,double fade){
        return BeamWater.of(spans,new BeamWater.Settings(on,length,fade));
    }
    protected BeamWaterBase noWater(){return BeamWater.NONE;}
    protected boolean oldHead(EntityBulletBaseMK4 b,Entity e,Vec3 p){return OldBulletServer.head(b,e,p);}
    protected String oldWear(Entity e){return OldBulletServer.wearText(e);}
    protected void oldHit(ClientLevel l,BlockHitResult h,Vec3 d,boolean explosive){OldBulletFx.blockHit(l,h,d,explosive);}
    protected Object oldDust(ClientLevel l,BlockState s,double x,double y,double z,double vx,double vy,double vz){
        return OldBulletFx.missingTextureCrumb(l,s,x,y,z,vx,vy,vz);
    }
    protected double[] oldBeam(java.util.List<double[]> spans,boolean on,double length,double fade,double t){
        OldBeamWater old=OldBeamWater.of(spans,new OldBeamWater.Settings(on,length,fade));
        return new double[]{old.k(t),old.gone()};
    }
}
