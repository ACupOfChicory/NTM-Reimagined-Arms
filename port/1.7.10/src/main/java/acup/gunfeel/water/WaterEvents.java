package acup.gunfeel.water;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GunFeel;
import acup.gunfeel.Vec3d;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

// What a bullet does at a liquid, as core's LiquidPath finds it (LiquidEvents.Hit): the same on the server and the
// client. The client hands each event to its listeners (splashes, bubbles, sounds); the server hands them to no one.
// NTM 1.7.10's bullets do not move by themselves on the client, so there the events come from the tracers
// (WaterFx.tracerEvent).
public final class WaterEvents extends LiquidEvents {
    private WaterEvents() {
    }

    public interface Listener {
        void on(World level, Hit event);
    }

    // every tick of a bullet whose path went through liquid, on the client: the whole path, for bubbles along it;
    // after the tick's events
    public interface TickListener {
        void tick(World level, Entity bullet, LiquidPath.Result path);
    }

    // an NTM explosion whose centre is in a liquid or within a block over its surface, on the client (the server sends
    // WaterBlastPayload to the players near; in single player the integrated server sends it to this client too).
    // at = the centre; size = NTM's ExplosionVNT size (the blast's range in blocks is about twice that); incendiary =
    // the charge sets alight in air (phosphorus, napalm, b75_inc): under water it gives a flash and no fire; inWater =
    // the centre is in the liquid (else it is just above the surface); surface = the point of the surface over the
    // centre (null when no surface is within 8 blocks over it); liquid = the liquid at the centre or under it
    public record Blast(Vec3d at, float size, boolean incendiary, boolean inWater, @Nullable Vec3d surface, Liquid liquid) {
    }

    public interface BlastListener {
        void blast(World level, Blast blast);
    }

    private static final List<BlastListener> BLASTS = new CopyOnWriteArrayList<>();

    public static void listenBlasts(BlastListener l) {
        BLASTS.add(l);
    }

    public static void blast(World level, Blast b) {
        if (!level.isRemote) return;
        for (BlastListener l : BLASTS) {
            try {
                l.blast(level, b);
            } catch (RuntimeException e) {
                GunFeel.LOGGER.warn("water blast listener failed", e);
            }
        }
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<TickListener> TICKS = new CopyOnWriteArrayList<>();

    // NTM's own bubbles (4 of the game's a tick while the bullet is in water): the effects turn them off to draw their
    // own trail instead
    public static volatile boolean ntmBubbles = true;

    public static void listenTicks(TickListener l) {
        TICKS.add(l);
    }

    public static void tick(World level, Entity bullet, LiquidPath.Result path) {
        if (!level.isRemote) return;
        for (TickListener l : TICKS) {
            try {
                l.tick(level, bullet, path);
            } catch (RuntimeException e) {
                GunFeel.LOGGER.warn("water tick listener failed", e);
            }
        }
    }

    // client listeners (effects, sounds); added once at start-up
    public static void listen(Listener l) {
        LISTENERS.add(l);
    }

    public static void fire(World level, List<Hit> events) {
        if (!level.isRemote || LISTENERS.isEmpty()) return;
        for (Hit h : events) for (Listener l : LISTENERS) {
            try {
                l.on(level, h);
            } catch (RuntimeException e) {
                GunFeel.LOGGER.warn("water event listener failed on {}", h.type(), e);
            }
        }
    }
}
