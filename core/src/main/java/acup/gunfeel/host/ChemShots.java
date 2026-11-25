package acup.gunfeel.host;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.gas.NtmGas;
import acup.gunfeel.smoke.SmokeKind;

/**
 * NTM's gas weapons as {@code ChemCloudsBase} asks for them: the clouds let out (the version's smoke clouds), and what
 * NTM's mist of a fluid does to one in it. Each method is one thing the 26.2 {@code ChemClouds} did in the game itself,
 * in the same order and number of reads; the decisions (when a stream goes out, how much, whom it spares, how often
 * the mist's rule is taken) are core's. The living are found through {@link GasBodies#near}, the clouds through
 * {@link GasGround#clouds}. A level is the version's object; a living one its {@link Body}.
 */
public interface ChemShots {
    /** NTM's gas on and this mod's smoke on (26.2: Feature.NTM_GAS.on() && SmokeClouds.enabled()). */
    boolean on();

    /**
     * A cloud of that kind let out at x, y, z going dx, dy, dz, its id or -1 when it could not be (26.2:
     * SmokeClouds.spawn(level, new Vec3(..), new Vec3(..), kind, scale)).
     */
    int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale);

    /** More gas into cloud {@code id}, false when it takes no more there (26.2: SmokeClouds.feed). */
    boolean feed(Object level, int id, double x, double y, double z, double dx, double dy, double dz, float scale);

    /**
     * The gas's fluid properties, its mist made for the level the first time (26.2: the fluid from the registry,
     * NTMFluidProperties.get, then the level's EntityMist of it; null when the fluid or its properties are not there,
     * as the old property() and mist() were, in that order). Opaque: given back to {@link #radPerMB} and
     * {@link #mistAffect}.
     */
    @Nullable Object ready(Object level, NtmGas gas);

    /** The radiation a mB of it vents, NaN when it vents none (26.2: hasTrait / getTrait(FT_VentRadiation).getRadPerMB). */
    float radPerMB(Object props);

    /** The ground at that block contaminated by so much (26.2: RadiationSystemNT.incrementRad(level, new BlockPos, amount, 5120)). */
    void contaminate(Object level, int x, int y, int z, float amount);

    /** One tick of NTM's mist of the gas done to one in it at that intensity (26.2: mist.setPos at it, MistAccess.gunfeel$affect). */
    void mistAffect(Object level, NtmGas gas, Object props, Body b, float intensity);

    /** A level's mists dropped (26.2: MISTS.remove; it unloads). */
    void forget(Object level);

    ChemShots MISSING = new ChemShots() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no ChemShots here");
        }

        @Override public boolean on() { throw none(); }
        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) { throw none(); }
        @Override public boolean feed(Object level, int id, double x, double y, double z, double dx, double dy, double dz, float scale) { throw none(); }
        @Override public @Nullable Object ready(Object level, NtmGas gas) { throw none(); }
        @Override public float radPerMB(Object props) { throw none(); }
        @Override public void contaminate(Object level, int x, int y, int z, float amount) { throw none(); }
        @Override public void mistAffect(Object level, NtmGas gas, Object props, Body b, float intensity) { throw none(); }
        @Override public void forget(Object level) { throw none(); }
    };
}
