package acup.gunfeel.water;

import java.util.List;

import acup.gunfeel.Vec3d;

/** For tests outside this package: a liquid path's result with only {@code opened} set. */
public final class LiquidResults {
    private LiquidResults() {
    }

    public static LiquidPath.Result opened(double opened) {
        Vec3d o = new Vec3d(0, 0, 0);
        return new LiquidPath.Result(o, o, 0, 1, opened, null, null, List.of(), 1, 0, null, 0, new double[0], 0, null, null, null);
    }
}
