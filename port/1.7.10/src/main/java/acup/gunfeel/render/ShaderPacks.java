package acup.gunfeel.render;

import java.lang.reflect.Method;

import acup.gunfeel.GunFeel;

/** Whether a shader pack draws the world: Angelica has Iris's API (net.irisshaders.iris.api.v0); none without it. */
public final class ShaderPacks {
    private static final long EVERY = 1_000_000_000L;
    private static Object api;
    private static Method inUse, shadow;
    private static boolean looked, pack;
    private static long next;

    private ShaderPacks() {
    }

    /** asked once a second */
    public static boolean inUse() {
        long now = System.nanoTime();
        if (looked && (api == null || now - next < 0)) return pack;
        next = now + EVERY;
        if (!looked) {
            looked = true;
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = c.getMethod("getInstance").invoke(null);
                inUse = c.getMethod("isShaderPackInUse");
                shadow = c.getMethod("isRenderingShadowPass");
            } catch (ClassNotFoundException ex) {
                return false;
            } catch (ReflectiveOperationException | LinkageError ex) {
                gone(ex);
                return false;
            }
        }
        boolean is = ask(inUse);
        if (is != pack) GunFeel.LOGGER.info("Shader pack {}", is ? "in use" : "off");
        return pack = is;
    }

    /** a pack's shadow map is being drawn: the world from the sun, nothing of the mod's goes in */
    public static boolean shadowPass() {
        return pack && api != null && ask(shadow);
    }

    private static boolean ask(Method what) {
        try {
            return (Boolean) what.invoke(api);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            gone(ex);
            return false;
        }
    }

    private static void gone(Throwable ex) {
        api = null;
        GunFeel.LOGGER.warn("Iris's API is not as expected, shader packs are not noticed", ex);
    }
}
