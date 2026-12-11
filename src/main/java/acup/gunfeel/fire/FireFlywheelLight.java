package acup.gunfeel.fire;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Proxy;

import acup.gunfeel.DebugLog;

/**
 * The fires' lights on what Flywheel draws (Crankshaft's Vanillate: items lying, item frames, the mobs it takes; the
 * owner 11-23: «от света вокруг очагов огня предметы не подсвечиваются, а мобы подсвечиваются»). What it draws takes
 * its light from the world's light engine and from its own dynamic lights, and those take from LambDynamicLights only
 * its entities and its line, beacon and gateway lights, not a light of another kind (FireLdl's), and know nothing of
 * FireBlockLight. So the same lights are given to Flywheel as one of its dynamic lights' sources (its
 * DynamicLights.register), by reflection: nothing happens without it.
 */
final class FireFlywheelLight {
    private static boolean tried, broken;
    /** The stand: lights given to Flywheel at its last asking. */
    static int given;

    private FireFlywheelLight() {
    }

    /** One light given to Flywheel (core's FireHeldLights.Each: FireBlockLight hands its lights through it). */
    interface Each extends FireHeldLights.Each {
    }

    /** Once, on the client tick: our lights as a source of Flywheel's (looked for once). */
    static void register() {
        if (tried) return;
        tried = true;
        try {
            String at = "dev.engine_room.flywheel.backend.engine.DynamicLights";
            Class<?> lights = Class.forName(at), source = Class.forName(at + "$Source"), sink = Class.forName(at + "$Sink");
            source.getMethod("collect", sink);
            MethodHandle accept = MethodHandles.publicLookup().findVirtual(sink, "accept",
                    MethodType.methodType(void.class, double.class, double.class, double.class, int.class));
            Object proxy = Proxy.newProxyInstance(source.getClassLoader(), new Class<?>[] {source}, (p, m, a) -> switch (m.getName()) {
                case "collect" -> {
                    collect(accept, a[0]);
                    yield null;
                }
                case "hashCode" -> System.identityHashCode(p);
                case "equals" -> p == a[0];
                case "toString" -> "NTM fire lights";
                default -> null;
            });
            lights.getMethod("register", source).invoke(null, proxy);
            DebugLog.LOGGER.info("[fire] Flywheel found: NTM's fires light what it draws too");
        } catch (Throwable t) {
            DebugLog.LOGGER.info("[fire] no Flywheel dynamic lights ({})", t.toString());
        }
    }

    // the lights as they are now: LDL's (as it lights the world) or our own block light's; a failure (Flywheel's
    // asking each frame) said once and the lights given no more, not thrown into its frame
    private static void collect(MethodHandle accept, Object sink) {
        if (broken) return;
        try {
            int[] n = {0};
            Each each = (x, y, z, level) -> {
                if (level <= 0) return;
                accept.invoke(sink, x, y, z, level);
                n[0]++;
            };
            if (VoxelFire.ldlLight()) FireLdl.each(each);
            else if (VoxelFire.ownLight()) FireBlockLight.each(each);
            else if (VoxelFire.gpuLight()) {
                double[] l = FireLight.lights();
                for (int o = 0; o < l.length; o += FireLight.STRIDE) each.light(l[o], l[o + 1], l[o + 2], (int) Math.round(l[o + 3]));
            }
            given = n[0];
        } catch (Throwable t) {
            broken = true;
            given = 0;
            DebugLog.LOGGER.warn("[fire] Flywheel's dynamic lights failed, NTM's fires give it no more lights", t);
        }
    }
}
