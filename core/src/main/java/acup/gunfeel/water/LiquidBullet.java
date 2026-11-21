package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

/**
 * What a bullet keeps of water between ticks, in core's terms: its speed fraction f (1 in the air), its skips, whether
 * water stopped it, whether it has met water, this tick's path, its class, how it expands and how far it has opened.
 * 26.2: mixed into NTM's bullet (MixinWaterBullet, through WaterBullet, which extends this).
 */
public interface LiquidBullet {
    double gunfeel$waterF();

    void gunfeel$waterF(double f);

    int gunfeel$waterSkips();

    void gunfeel$waterSkips(int skips);

    // water stopped it (f under waterStopFraction): a bullet is gone, an explosive sinks (the explosives part)
    boolean gunfeel$waterStopped();

    void gunfeel$waterStopped(boolean stopped);

    // its path has gone through liquid this flight (WaterTick.end): only such a bullet touches another (WaterImpact)
    boolean gunfeel$waterMet();

    void gunfeel$waterMet(boolean met);

    // this tick's path through liquid (null: it met none), from the path test to the end of the tick
    LiquidPath.@Nullable Result gunfeel$waterTick();

    void gunfeel$waterTick(LiquidPath.@Nullable Result tick);

    WaterClass gunfeel$waterClass();

    // how it expands in water (hollow or soft point), null: it does not
    WaterClass.@Nullable Expansion gunfeel$waterExpansion();

    // its path in water so far × the density: how far an expanding bullet has opened (LiquidPath.Result.opened)
    double gunfeel$waterOpened();

    void gunfeel$waterOpened(double opened);
}
