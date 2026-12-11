package acup.gunfeel.fire;

import java.lang.reflect.Method;
import java.util.Arrays;

import acup.gunfeel.DebugLog;
import net.minecraft.core.BlockPos;

/**
 * The fires' lights through LambDynamicLights (4.x, its DynamicLightBehavior API): LDL looked for by reflection, with it
 * missing nothing happens; each light a FireLdlBehavior. Up to 8 lights as {@link FireLight} picks them; every change makes LDL light the blocks again and
 * rebuild the sections in the light's box (its cost is on the CPU and in the frame's worst times, the stand counts the
 * changes), so a light changes once a second at most: it moves only when its fire's middle is more than {@link #MOVE}
 * blocks off, its level only when the fire's is more than {@link #BAND} off it, by whole levels; never flickers. A light: its level minus distance times LDL's falloff, as LDL's own line lights have it. (From the fire
 * prototype of 11-18.)
 */
final class FireLdl {
    private static boolean tried, ok;
    private static Object manager;
    private static Method add, remove;
    private static Class<?> behaviour;
    private static final Light[] POOL = new Light[FireLight.MAX];
    /** The stand: light changes made (each a rebuild of LDL's sections round it). */
    static int changes;
    private static int ticks;

    private FireLdl() {
    }

    static final class Light {
        volatile double x, y, z, lum;
        volatile int bx, by, bz, reach;
        volatile boolean changed, removed;
        // LDL's box of it, made when it is set (12-03: LDL asks for it with each light it reads, for every particle and
        // mob drawn; made by reflection each time, it was the most of the particles' gathering under many fires)
        volatile Object boxed;
        int lastChange = Integer.MIN_VALUE / 2;
        // the light LDL holds (FireLdlBehavior)
        Object proxy;
    }

    /** Each light lit now (Flywheel's dynamic lights take them too, FireFlywheelLight). */
    static void each(FireFlywheelLight.Each each) throws Throwable {
        for (Light li : POOL) if (li != null && !li.removed) each.light(li.x, li.y, li.z, (int) Math.round(li.lum));
    }

    /** The stand: the lights LDL has of ours now. */
    static int live() {
        int n = 0;
        for (Light li : POOL) if (li != null && !li.removed) n++;
        return n;
    }

    /** Whether LambDynamicLights is there (looked for once). */
    static boolean available() {
        return ready();
    }

    /**
     * A light changes at most once in this many ticks (12-03: once a second, moved two blocks, its level alone each 3 s by
     * over two levels: the burning down after many streams made LDL rebuild 200 sections a second).
     */
    static final int MIN_TICKS = 20;
    /** Blocks its fire's middle moves before a light moves. */
    static final double MOVE = FireLight.LDL_MOVE;
    /** Levels its fire's level (a fraction) goes off it before a light takes the new one. */
    static final double BAND = FireLight.LDL_BAND;
    /**
     * Its level alone (not moved) changes at most once in this many ticks, and only when more than {@link #BAND_SLOW}
     * levels off: a fire burning down (the stand 12-03: after ten streams, 12 changes a second, each rebuilding about
     * 19 of LDL's sections, 220 a second).
     */
    static final int LEVEL_TICKS = 60;
    static final double BAND_SLOW = 2.0;

    private static boolean ready() {
        if (tried) return ok;
        tried = true;
        try {
            Class<?> ldl = Class.forName("dev.lambdaurora.lambdynlights.LambDynLights");
            Object inst = ldl.getField("INSTANCE").get(null);
            manager = ldl.getMethod("dynamicLightBehaviorManager").invoke(inst);
            behaviour = Class.forName("dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehavior");
            behaviour.getMethod("lightAtPos", BlockPos.class, double.class);
            behaviour.getMethod("getBoundingBox");
            Class<?> mgr = Class.forName("dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehaviorManager");
            add = mgr.getMethod("add", behaviour);
            remove = mgr.getMethod("remove", behaviour);
            behaviour.getMethod("hasChanged");
            // ours, made against LDL's API (linked here: an LDL without it is no LDL for us)
            Class.forName("acup.gunfeel.fire.FireLdlBehavior", true, FireLdl.class.getClassLoader());
            ok = true;
            DebugLog.LOGGER.info("[fire] LambDynamicLights found: NTM's fires light through it");
        } catch (Throwable t) {
            ok = false;
            DebugLog.LOGGER.info("[fire] no LambDynamicLights ({}): NTM's fires light by our own block light", t.toString());
        }
        return ok;
    }

    /** Client tick: the lights FireLight picked last frame given to LDL (moved, added, taken away). */
    static void tick(boolean on) {
        if (!on) {
            if (ok) clear();
            return;
        }
        if (!ready()) return;
        double[] l = FireLight.lights();
        int n = l.length / FireLight.STRIDE;
        ticks++;
        // each light FireLight picked kept to the slot of the LDL light nearest it (its order changes frame to
        // frame), so a fire's light changes only when the fire moves a block or grows a step; no flicker (each change
        // rebuilds LDL's sections round it)
        boolean[] taken = new boolean[POOL.length];
        int[] slotOf = new int[n];
        Arrays.fill(slotOf, -1);
        for (int i = 0; i < n; i++) {
            int o = i * FireLight.STRIDE, best = -1;
            double bd = 9;
            for (int k = 0; k < POOL.length; k++) {
                Light li = POOL[k];
                if (li == null || taken[k]) continue;
                double dx = li.x - l[o], dy = li.y - l[o + 1], dz = li.z - l[o + 2], dd = dx * dx + dy * dy + dz * dz;
                if (dd < bd) {
                    bd = dd;
                    best = k;
                }
            }
            if (best >= 0) {
                taken[best] = true;
                slotOf[i] = best;
            }
        }
        for (int k = 0; k < POOL.length; k++) if (POOL[k] != null && !taken[k]) drop(k);
        for (int i = 0; i < n; i++) {
            int o = i * FireLight.STRIDE;
            double level = l[o + 3];
            int k = slotOf[i];
            if (k < 0) {
                for (k = 0; k < POOL.length && POOL[k] != null; k++);
                if (k == POOL.length) continue;
                Light li = new Light();
                li.proxy = FireLdlBehavior.of(li);
                set(li, l, o, Math.round(level));
                li.lastChange = ticks;
                POOL[k] = li;
                try {
                    add.invoke(manager, li.proxy);
                } catch (ReflectiveOperationException e) {
                    DebugLog.LOGGER.warn("[fire] LDL refused a light", e);
                }
                changes++;
                continue;
            }
            Light li = POOL[k];
            if (ticks - li.lastChange < MIN_TICKS) continue;
            double dx = li.x - l[o], dy = li.y - l[o + 1], dz = li.z - l[o + 2];
            boolean moved = dx * dx + dy * dy + dz * dz > MOVE * MOVE;
            double off = Math.abs(level - li.lum);
            double lum = moved && off > BAND || off > BAND_SLOW && ticks - li.lastChange >= LEVEL_TICKS ? Math.round(level) : li.lum;
            if (moved || li.lum != lum) {
                set(li, l, o, lum);
                li.changed = true;
                li.lastChange = ticks;
                changes++;
            }
        }
    }

    private static void set(Light li, double[] l, int o, double lum) {
        li.x = l[o];
        li.y = l[o + 1];
        li.z = l[o + 2];
        li.bx = (int) Math.floor(l[o]);
        li.by = (int) Math.floor(l[o + 1]);
        li.bz = (int) Math.floor(l[o + 2]);
        li.reach = (int) Math.ceil(Math.min(15.0, lum));
        li.lum = lum;
        li.boxed = FireLdlBehavior.box(li.bx, li.by, li.bz, li.reach);
    }

    private static void drop(int k) {
        Light li = POOL[k];
        POOL[k] = null;
        li.removed = true;
        try {
            remove.invoke(manager, li.proxy);
        } catch (ReflectiveOperationException e) {
            DebugLog.LOGGER.debug("[fire] LDL kept a light", e);
        }
        changes++;
    }

    // LDL's falloff, as it last asked a light (the stand's field)
    static volatile double falloff = 1.0;
    private static int[] field;

    /**
     * The stand: of the blocks x0..x1, z0..z1 at height y, how many the lights given to LDL light at another whole level
     * than at the last call (-1 the first): each block the most of the lights' lightAtPos, as LDL takes it.
     */
    static int fieldChanges(int x0, int z0, int x1, int z1, int y) {
        int w = x1 - x0 + 1, h = z1 - z0 + 1;
        int[] now = new int[w * h];
        double fall = falloff;
        for (Light li : POOL) {
            if (li == null) continue;
            for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) {
                double dx = x0 + i + 0.5 - li.x, dy = y + 0.5 - li.y, dz = z0 + j + 0.5 - li.z;
                int v = (int) Math.max(0.0, li.lum - Math.sqrt(dx * dx + dy * dy + dz * dz) * fall);
                if (v > now[i * h + j]) now[i * h + j] = v;
            }
        }
        int n = -1;
        if (field != null && field.length == now.length) {
            n = 0;
            for (int i = 0; i < now.length; i++) if (now[i] != field[i]) n++;
        }
        field = now;
        return n;
    }

    static void clear() {
        field = null;
        if (!ok) return;
        for (int k = 0; k < POOL.length; k++) if (POOL[k] != null) drop(k);
    }
}
