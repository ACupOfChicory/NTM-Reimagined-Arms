package acup.gunfeel.port;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import com.hbm.backport.client.rendertype.PrimitiveTopology;
import com.hbm.backport.client.rendertype.RenderTypeInfo;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

// 1.21.1 only (delta's part; the old port's Mc and VanillaRenderTypes). What 26.2's RenderType tells of itself and
// 1.21.1's keeps in its state: whether it culls, blends, and what primitives it draws. DE's own types know their
// pipeline (RenderTypeInfo); a vanilla type's CompositeState is read by reflection (NeoForge 1.21.1 runs with
// Mojang's names).
public final class DrawTypes {
    private static final Method STATE;
    private static final Field CULL, ENABLED, TRANSPARENCY;

    static {
        Method state = null;
        Field cull = null, enabled = null, transparency = null;
        try {
            state = Class.forName("net.minecraft.client.renderer.RenderType$CompositeRenderType").getDeclaredMethod("state");
            state.setAccessible(true);
            cull = RenderType.CompositeState.class.getDeclaredField("cullState");
            cull.setAccessible(true);
            enabled = RenderStateShard.BooleanStateShard.class.getDeclaredField("enabled");
            enabled.setAccessible(true);
            transparency = RenderType.CompositeState.class.getDeclaredField("transparencyState");
            transparency.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(DrawTypes.class).warn("The state of 1.21.1 RenderTypes cannot be read: every type is taken as culled and opaque", e);
        }
        STATE = state;
        CULL = cull;
        ENABLED = enabled;
        TRANSPARENCY = transparency;
    }

    private DrawTypes() {}

    // 26.2 RenderType.pipeline().isCull(); true where a vanilla type's state cannot be read
    public static boolean cull(RenderType type) {
        var pipeline = RenderTypeInfo.pipeline(type);
        if (pipeline != null) return pipeline.isCull();
        if (STATE == null || CULL == null || ENABLED == null || !STATE.getDeclaringClass().isInstance(type)) return true;
        try {
            return ENABLED.getBoolean(CULL.get(STATE.invoke(type)));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    // 26.2 RenderType.hasBlending(): a DE type by its pipeline's blend function, a vanilla one by its transparency
    public static boolean blending(RenderType type) {
        var pipeline = RenderTypeInfo.pipeline(type);
        if (pipeline != null) return pipeline.getColorTargetState().blendFunction().isPresent();
        if (STATE == null || TRANSPARENCY == null || !STATE.getDeclaringClass().isInstance(type)) return false;
        try {
            return TRANSPARENCY.get(STATE.invoke(type)) != RenderStateShard.NO_TRANSPARENCY;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    // 26.2 RenderType.primitiveTopology(): what 1.21.1 calls the type's mode
    public static PrimitiveTopology topology(RenderType type) {
        var pipeline = RenderTypeInfo.pipeline(type);
        if (pipeline != null) return pipeline.getPrimitiveTopology();
        return PrimitiveTopology.of(type.mode());
    }
}
