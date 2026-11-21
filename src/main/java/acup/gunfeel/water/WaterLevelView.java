package acup.gunfeel.water;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

// A level's water for the water's bits (WaterBit), and where their new bits and rings go (WaterFx's particles,
// WaterRings): one, the render thread's, pointed at the level of the particle that ticks for that tick only (with(),
// done()). The cells as BlockPos.containing and the level's fluid states, as WaterParticle read them before core. Core's
// WorldView of a level kept in a LevelMap, forgotten with the rest of the water's client state (WaterFx.clear: another
// level, or the world left).
final class WaterLevelView implements WaterView, WaterFxSink {
    private static final WaterLevelView VIEW = new WaterLevelView();
    private static final acup.gunfeel.LevelMap<acup.gunfeel.host.WorldView> WORLDS = new acup.gunfeel.LevelMap<>();

    private Level level;
    private final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();

    private WaterLevelView() {
    }

    // pointed at the level for a tick (done() lets it go)
    static WaterLevelView with(Level level) {
        VIEW.level = level;
        return VIEW;
    }

    static void done() {
        VIEW.level = null;
    }

    // core's view of the level (its height), one a level: the LevelWorld holds its level, so it is let go in forget()
    static acup.gunfeel.host.WorldView world(Level level) {
        acup.gunfeel.host.WorldView w = WORLDS.get(level);
        if (w == null) {
            w = acup.gunfeel.Wiring.world(level);
            WORLDS.put(level, w);
        }
        return w;
    }

    /** the levels' views forgotten (WaterFx.clear) */
    static void forget() {
        WORLDS.clear();
        VIEW.level = null;
    }

    private FluidState fluid(int x, int y, int z) {
        return level.getFluidState(cell.set(x, y, z));
    }

    @Override
    public boolean wet(int x, int y, int z) {
        return WaterSurface.wet(fluid(x, y, z));
    }

    @Override
    public boolean falling(int x, int y, int z) {
        return WaterSurface.falling(fluid(x, y, z));
    }

    @Override
    public float fluidHeight(int x, int y, int z) {
        cell.set(x, y, z);
        return level.getFluidState(cell).getHeight(level, cell);
    }

    @Override
    public boolean blocksMotion(int x, int y, int z) {
        return level.getBlockState(cell.set(x, y, z)).blocksMotion();
    }

    @Override
    public Surface surface(double x, double y, double z) {
        return WaterSurface.at(level, x, y, z, false);
    }

    @Override
    public boolean top(int bx, int bz, double y, int below) {
        return WaterSurface.top(level, bx, bz, y, below) != null;
    }

    @Override
    public WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha) {
        return WaterFx.spawn(level, kind, x, y, z, vx, vy, vz, life, size, alpha);
    }

    @Override
    public void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
        WaterRings.add(level, x, y, z, delay, life, s0, s1, a, adv);
    }

    @Override
    public int scaled(int n) {
        return WaterFx.scaled(n);
    }
}
