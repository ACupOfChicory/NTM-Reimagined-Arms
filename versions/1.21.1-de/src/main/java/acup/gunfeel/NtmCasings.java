package acup.gunfeel;

import java.util.function.Supplier;

import com.hbm.backport.client.core.CameraRenderState;
import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.backport.client.particle.ParticleBridge;
import com.hbm.particle.ParticleSpentCasing;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * NTM's spent casings on 1.21.1 (Config.ntmRenderFixes). DE draws them with the translucent particles, after the water:
 * the water has written its depth by then, so a casing under it is not seen, and neither the smoke nor the fire knows of
 * it. On 26.2 their bodies are among the solid things. So the bodies are drawn here, with the last of those and before
 * the smoke copies the depth; the casings' smoke, translucent, stays where DE has it. Both come from one state of the
 * frame (MixinCasingState): DE moves the smoke each time it takes one.
 *
 * With a shader pack this is what makes them seen at all: a pack lights the solid things before the water, and a casing
 * drawn as one of them after that is in no picture.
 *
 * As DE has it: under Fabulous, whose particles have a target of their own that the game sorts by depth, and with a DE
 * whose particle bridge is another (a line in the log).
 */
@EventBusSubscriber(modid = "ntmgunfeel", value = Dist.CLIENT)
public final class NtmCasings {
    // MixinCasingState was heard from: the frame's state can be handed to DE's own draw
    private static boolean hooked;
    private static boolean broken, told;
    // the frame's casings and their state, until DE asks for it; the state whose bodies are drawn
    private static Object group, kept, drawn;
    // the bodies are being drawn; inside of it: one body is being written
    private static boolean early, body;
    private static MultiBufferSource.BufferSource buffers;

    private NtmCasings() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void stage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        forget();
        if (!hooked || broken || !Config.ntmRenderFixes || Minecraft.useShaderTransparency()) return;
        try {
            draw(event);
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            GunFeel.LOGGER.error("[casings] could not be drawn before the water, from now on they are drawn where NTM draws them", e);
        }
    }

    private static void draw(RenderLevelStageEvent event) {
        Camera camera = event.getCamera();
        var casings = ParticleBridge.group(Minecraft.getInstance().particleEngine, ParticleSpentCasing.CASING_GROUP);
        if (casings == null || casings.isEmpty()) return;
        var state = casings.extractRenderState(event.getFrustum(), camera, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (buffers == null) buffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));
        bodies(casings, state, () -> {
            try {
                state.submit(SubmitNodeCollector.immediate(type -> body ? buffers.getBuffer(type) : Nothing.INSTANCE), CameraRenderState.of(camera));
            } finally {
                buffers.endBatch();
            }
        });
    }

    // the state is kept for DE's draw whatever happens to the bodies: taken again, the smoke would move twice
    static void bodies(Object of, Object state, Runnable submit) {
        group = of;
        drawn = null;
        kept = state;
        early = true;
        try {
            submit.run();
            drawn = state;
        } finally {
            early = body = false;
        }
    }

    static void forget() {
        group = drawn = kept = null;
    }

    /** DE takes a particle group's state to draw it (MixinCasingState): the frame's, if it has been taken already */
    @SuppressWarnings("unchecked")
    public static <S> S state(Object of, Supplier<S> theirs) {
        hooked = true;
        if (of != group || kept == null) return theirs.get();
        S state = (S) kept;
        group = kept = null;
        return state;
    }

    /** the casings' state is submitted (MixinCasingDraw): its bodies are drawn already, only the smoke is left */
    public static boolean smokeOnly(Object state) {
        if (!hooked && !told) {
            told = true;
            GunFeel.LOGGER.warn("[casings] NTM's particle bridge is not what the mod knows: the casings are drawn where NTM draws them and are not seen under water");
        }
        return !early && drawn == state;
    }

    /** a casing's body is being written NTM's way: all else of the state is left out while the bodies are drawn */
    public static void body(boolean on) {
        body = on;
    }

    // where the smoke goes while the bodies are drawn
    private enum Nothing implements VertexConsumer {
        INSTANCE;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
