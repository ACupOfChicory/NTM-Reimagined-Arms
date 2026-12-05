package acup.gunfeel.ai;

/** Те же сцены с самостоятельными дословными копиями c6ab042 из src/test. */
final class TerrainMapPortTest extends TerrainMapContract {
    @Override protected void resetOldClasses() {
        acup.gunfeel.ai.OldBlockClasses.values=new int[0];
        acup.gunfeel.ai.OldBlockClasses.rulesGeneration=Integer.MIN_VALUE;
    }
    @Override protected int oldClassLive(BlockState s) { return acup.gunfeel.ai.OldBlockClasses.live(s); }
    @Override protected byte oldClassify(BlockState s) { return acup.gunfeel.ai.OldBlockClasses.classify(s); }
    @Override protected String oldDescribe(int v) { return acup.gunfeel.ai.OldBlockClasses.describe(v); }
    @Override protected boolean oldFinite(Class<?> c) { return acup.gunfeel.ai.OldBlockClasses.finiteFluid(c); }
    @Override protected Copied oldCopy(ServerLevel level,long key,int sx,int sy,int sz,int version) {
        var copy=new acup.gunfeel.ai.OldTacticalCopy(level);
        SectionSnapshot snap=copy.copy(key,sx,sy,sz,version);
        return new Copied(snap,copy.snapshots);
    }
    @Override protected boolean oldRead(ServerLevel level,int cx,int cz,short[] ground,byte[] canopy,byte[] under,byte[] water) {
        return new acup.gunfeel.ai.OldTerrainRead(level).read(cx,cz,ground,canopy,under,water);
    }
    @Override protected VoxelRay.Source oldLiveSource(ServerLevel level) { return new acup.gunfeel.ai.OldLiveVoxels(level); }
}
