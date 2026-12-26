package acup.gunfeel;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * 26.2: the mod's layers made known to Iris. Iris 1.11 draws with a shader pack only the layers it knows; what goes through
 * another lands beside the pack's picture and is never seen. Its API takes a mod's layer and the pack's program for it.
 */
final class PackLayers {
    private PackLayers() {
    }

    /** Iris told once; false: there is no Iris, or it does not take the layer. */
    static boolean know(RenderPipeline layer, String program) {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), programs = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            api.getMethod("assignPipeline", RenderPipeline.class, programs)
                    .invoke(api.getMethod("getInstance").invoke(null), layer, programs.getField(program).get(null));
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            DebugLog.LOGGER.warn("[iris] does not take the layer {}: a shader pack may leave out what is drawn through it", layer.getLocation(), e);
            return false;
        }
    }
}
