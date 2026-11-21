package acup.gunfeel.water;

import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;
import acup.gunfeel.CoreServices;
import acup.gunfeel.TestLog;
import acup.gunfeel.host.ExplosiveShots;
import acup.gunfeel.host.NtmBullets;
import acup.gunfeel.host.WaterShots;
import acup.gunfeel.water.LiquidEvents.Liquid;

/** Water impact decisions; the version owns bullets, hits and geometry. */
public class WaterImpactBase {
    protected WaterImpactBase() {}

    interface Settings {
        boolean ballistics();
        boolean fuze();
    }
    private static final class Live {
        static final Settings SETTINGS = new Settings() {
            @Override public boolean ballistics() { return WaterSettings.ballistics(); }
            @Override public boolean fuze() { return WaterSettings.fuze(); }
        };
    }
    private static final class Ports {
        static final WaterShots WATER = CoreServices.load(WaterShots.class, WaterShots.MISSING);
        static final ExplosiveShots SHOTS = CoreServices.load(ExplosiveShots.class, ExplosiveShots.MISSING);
        static final NtmBullets BULLETS = CoreServices.load(NtmBullets.class, NtmBullets.MISSING);
    }

    public static void impact(Object bullet, Object hit, Runnable original) {
        impact(bullet, hit, original, Ports.WATER, Ports.SHOTS, Ports.BULLETS, Live.SETTINGS);
    }

    static void impact(Object bullet, Object hit, Runnable original, WaterShots water,
            ExplosiveShots shots, NtmBullets bullets, Settings settings) {
        if (shots.client(bullet) || bullets.config(bullet) == null || !settings.ballistics()) {
            original.run();
            return;
        }
        Object previous = WaterBlastBase.BULLET.get();
        WaterBlastBase.BULLET.set(bullet);
        try {
            original.run();
            if (bullets.removed(bullet) && water.goneAt(bullet) == null) water.goneAt(bullet, water.location(hit));
        } finally {
            if (previous == null) WaterBlastBase.BULLET.remove();
            else WaterBlastBase.BULLET.set(previous);
        }
    }

    public static @Nullable BiConsumer<Object, Object> lambda(Object bullet, Object hit) {
        return lambda(bullet, hit, Ports.WATER, Ports.SHOTS, Ports.BULLETS, Live.SETTINGS);
    }

    static @Nullable BiConsumer<Object, Object> lambda(Object bullet, Object hit, WaterShots water,
            ExplosiveShots shots, NtmBullets bullets, Settings settings) {
        if (shots.client(bullet) || bullets.config(bullet) == null || !settings.ballistics()) return null;
        Object c = bullets.config(bullet);
        WaterClass.Fuze fuze = water.fuze(c);
        if (fuze == WaterClass.Fuze.WEAK && wetHit(bullet, hit, water, shots, bullets)) return (x, h) -> {
            if (TestLog.server) water.logWeak(bullet, hit);
            water.weakBlast(bullet, hit);
            bullets.discard(bullet);
        };
        if (fuze == WaterClass.Fuze.NONE && water.incendiaryConfig(c) && wetHit(bullet, hit, water, shots, bullets)) return (x, h) -> {
            if (TestLog.server) water.logDoused(bullet, hit);
        };
        return null;
    }

    public static boolean wetHit(Object bullet, Object hit) {
        return wetHit(bullet, hit, Ports.WATER, Ports.SHOTS, Ports.BULLETS);
    }
    static boolean wetHit(Object bullet, Object hit, WaterShots water, ExplosiveShots shots, NtmBullets bullets) {
        if (water.surfaceHit(bullet, hit)) return true;
        return wetAt(bullet, water.location(hit), water, shots, bullets);
    }
    static boolean wetAt(Object bullet, Object at, WaterShots water, ExplosiveShots shots, NtmBullets bullets) {
        return wetPlace(water.place(bullets.level(bullet), at));
    }
    public static boolean wetPlace(WaterBlastBase.@Nullable Found p) {
        return p != null && p.inWater() && p.liquid() != Liquid.LAVA;
    }

    public static boolean goesOff(Object b) { return goesOff(b, Ports.WATER, Ports.SHOTS, Ports.BULLETS); }
    static boolean goesOff(Object b, WaterShots water, ExplosiveShots shots, NtmBullets bullets) {
        WaterClass.Fuze f = water.fuze(bullets.config(b));
        return f == WaterClass.Fuze.IMPACT || f == WaterClass.Fuze.WEAK && wetAt(b, water.position(b), water, shots, bullets);
    }

    public static boolean sameShot(Object a, Object b) { return sameShot(a, b, Ports.WATER, Ports.SHOTS, Ports.BULLETS); }
    static boolean sameShot(Object a, Object b, WaterShots water, ExplosiveShots shots, NtmBullets bullets) {
        return bullets.config(a) == bullets.config(b) && water.shot(a) == water.shot(b) && shots.thrower(a) == shots.thrower(b);
    }

    // for ExplosiveCheck: the searches for other bullets, the pairs of one shot left alone and the touches that set one
    // off, since the server started
    public static int searches, sameShots, touches;

    public static void touch(Object b, Object from) {
        touch(b, from, Ports.WATER, Ports.SHOTS, Ports.BULLETS, Live.SETTINGS);
    }
    static void touch(Object b, Object from, WaterShots water, ExplosiveShots shots, NtmBullets bullets, Settings settings) {
        // a bullet gone this tick (water stopped it, it hit a block) still met what lay on its path
        if (shots.client(b) || bullets.config(b) == null || !settings.ballistics() || !settings.fuze() || !water.met(b)) return;
        // one gone at an impact: up to where it hit (NTM has moved it on past it), not up to where it is
        Object gone = water.goneAt(b);
        Object to = bullets.removed(b) && gone != null ? gone : water.position(b);
        Object area = water.touchArea(from, to);
        boolean mine = !bullets.removed(b) && goesOff(b, water, shots, bullets);
        searches++;
        for (Object o : water.candidates(bullets.level(b), b, area)) {
            boolean theirs = goesOff(o, water, shots, bullets);
            if (!mine && !theirs) continue;
            Object at = water.touchPoint(o, from, to);
            if (at == null) continue;
            if (sameShot(b, o, water, shots, bullets)) {
                sameShots++;
                continue;
            }
            touches++;
            if (TestLog.server) water.logTouch(b, o, at, mine, theirs);
            if (mine) water.touchImpact(b, o, at);
            if (theirs && !bullets.removed(o)) water.touchImpact(o, b, at);
            if (bullets.removed(b)) return;
        }
    }
}
