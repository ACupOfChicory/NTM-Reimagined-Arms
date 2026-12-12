package acup.gunfeel;

import java.util.Map;

import net.minecraft.client.particle.Particle;
//? if >=26 {
import net.minecraft.client.particle.ParticleGroup;
//?}
import net.minecraft.core.particles.ParticleOptions;

/**
 * ParticleStand's switch, apart from the stand: the particle engine's mixins read it every tick and every frame of every
 * game, and reading the stand's own field made the whole stand class (its scenes and all) in a player's game, where a
 * slip in it crashed the game (X1738). Its statics are made only when the switch is on. The stand itself is in
 * src/dev, never in the jar: what the mixins tell it goes through the client's port of checks
 * ({@link ClientChecks#particles()}).
 */
public final class ParticleStandHooks {
    /** -PparticleStand=<dir>: the stand's folder; without it the stand is off */
    public static final String DIR = System.getProperty("ntmgunfeel.particleStand", "");
    public static final boolean ON = !DIR.isBlank();

    private ParticleStandHooks() {
    }

    /** What the particle engine's mixins tell the stand (ParticleStand), only under {@link #ON}; the jar's hears nothing. */
    public interface Probe {
        /** No stand: the jar's. */
        Probe NONE = new Probe() {
        };

        /** The GPU's timers: the quad particles' draw, Flywheel's. */
        int GPU_QUADS = 0, GPU_FLYWHEEL = 1;

        /** The particles are not gathered for drawing this frame (the stand's hidden frames). */
        default boolean hidden() {
            return false;
        }

        //? if >=26 {
        default void ticked(long ns, Map<?, ? extends ParticleGroup<?>> groups) {
        }
        //?} else {
        /*// 1.21.1 has no ParticleGroup: the engine keeps its particles by render type, a queue each
        default void ticked(long ns, Map<?, ?> groups) {
        }
        *///?}

        default void groupTicked(Object group, long ns) {
        }

        default void extracted(long ns) {
        }

        default void groupExtracted(Object group, Object state, long ns) {
        }

        default void submitted(Object state, long ns) {
        }

        default void prepared(long ns) {
        }

        default void executed(long ns) {
        }

        default void flywheelFrame(long ns) {
        }

        default void flywheelRender(long ns) {
        }

        default void gpuBegin(int part) {
        }

        default void gpuEnd(int part) {
        }

        /** A particle the stand refuses to make. */
        default boolean refused(ParticleOptions options) {
            return false;
        }

        /** A particle the stand takes (counted) instead of the engine. */
        default boolean added(Particle p) {
            return false;
        }
    }
}
