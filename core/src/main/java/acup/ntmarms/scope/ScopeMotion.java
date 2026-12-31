package acup.ntmarms.scope;

import acup.ntmarms.tacz.ScopeZoom;
import acup.ntmarms.tacz.SecondOrderDynamics;

/**
 * The camera as a scope is raised to the eye and lowered, TaCZ's: the gun comes up, the world is enlarged and shrinks back
 * through its filters, not by the game's ticks, and the mouse turns the slower the more is enlarged. {@code lens}: of the
 * gun in the hand, null if one does not look through it; {@code raw}: how far NTM has raised it.
 */
public final class ScopeMotion {
    /** what comes after what it is given, in its own time */
    interface Filter {
        float update(float to);
    }

    /** a filter that begins at a value */
    interface Maker {
        Filter at(float first);
    }

    // the numbers of TaCZ's AIMING_DYNAMICS and WORLD_FOV_DYNAMICS; each begins where it is first asked
    private final Maker aims, worlds;
    private Filter aiming, world;
    /** the world is still coming back from a scope that is in the hand no more */
    private boolean leaving;

    public ScopeMotion() {
        this(first -> new SecondOrderDynamics(1.2F, 1.2F, 0.5F, first)::update, first -> new SecondOrderDynamics(0.5F, 1.2F, 0.5F, first)::update);
    }

    ScopeMotion(Maker aims, Maker worlds) {
        this.aims = aims;
        this.worlds = worlds;
    }

    /** how far the gun is raised */
    public float raised(Lens lens, float raw) {
        float to = lens != null ? raw : 0F;
        if (aiming == null) aiming = aims.at(to);
        float now = aiming.update(to);
        if (lens == null) return raw;
        // the filter only comes near its ends
        return now > 0.999F ? 1F : now < 0.001F ? 0F : now;
    }

    /** the world's field of view in this frame, by what it would be */
    public float fov(Lens lens, float raw, float plain) {
        float to = lens != null ? (float) ScopeZoom.zoomed(lens.zoom(), raw, plain) : plain;
        if (world == null) world = worlds.at(to);
        float now = world.update(to);
        if (lens != null) {
            leaving = true;
            return now;
        }
        leaving &= Math.abs(now - plain) > 0.2F;
        return leaving ? now : plain;
    }

    /** what is left of the mouse's turn; {@code fov}: the player's setting */
    public static double mouse(Lens lens, float raw, double fov) {
        return lens != null ? ScopeZoom.sensitivity(lens.zoom(), raw, fov) : 1D;
    }
}
