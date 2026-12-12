package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GunFeel;
import acup.gunfeel.WaterRingGeometry;
import acup.gunfeel.WaterRingRenderer;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/** The water and texture adapter; the ring arithmetic and geometry belong to core. */
public final class WaterRings {
    private WaterRings() {
    }

    static final int MAX = WaterRingGeometry.MAX;
    private static final WaterRingGeometry RINGS = new WaterRingGeometry();
    private static final SurfaceHost UPDATE = new SurfaceHost();
    private static long lastNanos;

    public static void add(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
        if (WaterFx.on()) RINGS.add(x, y, z, delay, life, s0, s1, a, adv);
    }

    public static int alive() {
        return RINGS.alive();
    }

    public static void clear() {
        RINGS.clear();
    }

    /** once, the first world entered: the rings' place in the frame, and core's name for their texture */
    static void wire() {
        // 26.2's is a sprite of the particle atlas, which is no file here: the sprite's own file under the atlas' name
        Minecraft.getMinecraft().getTextureManager().loadTexture(new ResourceLocation("textures/atlas/particles.png"),
                new SimpleTexture(new ResourceLocation("ntmgunfeel", "textures/particle/water_ring.png")));
        RenderFrame1710.PORT.drawer(Intent.AFTER_TERRAIN, WaterRings::draw);
    }

    @Hook(HookPoint.WATER_DRAW)
    private static void draw(RenderSink sink) {
        World level = Minecraft.getMinecraft().theWorld;
        if (level == null || !WaterFx.drawn()) return;
        // Only older frames return slots; another view in this frame keeps its queued Parts alive.
        long frame = RenderFrame1710.PORT.frameNumber();
        if (drawingUsed) Drawing.RENDERER.beginFrame(frame);
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : Math.max(0, Math.min((now - lastNanos) / 1e9, 0.1));
        lastNanos = now;
        if (Minecraft.getMinecraft().isGamePaused()) dt = 0;
        if (alive() == 0) return;
        UPDATE.level = level;
        try {
            RINGS.update(UPDATE, dt, WaterParticle.FLOW_SPEED);
        } finally {
            UPDATE.level = null;
        }
        if (!drawingUsed) Drawing.RENDERER.beginFrame(frame);
        drawingUsed = true;
        var batch = Drawing.RENDERER.begin();
        if (batch == null) return;
        SurfaceHost host = Drawing.HOSTS[batch.slot()];
        host.level = level;
        batch.bind(host, sink.frame().camX(), sink.frame().camY(), sink.frame().camZ(), 0F, 1F, 0F, 1F);
        batch.draw(sink);
    }

    /** Set once the renderer exists, so a frame without rings does not make its 256 Parts. */
    private static boolean drawingUsed;

    // Allocated once, never a new host, Part or callback for a frame.
    private static final class Drawing {
        static final SurfaceHost[] HOSTS = new SurfaceHost[WaterRingRenderer.SLOTS];
        static final WaterRingRenderer RENDERER;
        static {
            for (int i = 0; i < HOSTS.length; i++) HOSTS[i] = new SurfaceHost();
            RENDERER = new WaterRingRenderer(RenderFrame1710.PORT, RINGS, slot -> HOSTS[slot].level = null,
                    () -> GunFeel.LOGGER.warn("All 256 water ring submission slots of this frame are busy; skipping water ring submission"));
        }
    }

    private static final class SurfaceHost implements WaterRingGeometry.Host {
        @Nullable World level;

        @Override
        public WaterSurfaceBase.Info surface(double x, double y, double z) {
            return WaterSurface.at(level, x, y, z, false);
        }

        @Override
        public void connected(int cx, int cz, double y, double[][] allow, int span) {
            WaterSurface.connected(level, cx, cz, y, allow, span);
        }

        @Override
        public int light(int x, int y, int z) {
            return level.getLightBrightnessForSkyBlocks(x, y, z, 0);
        }
    }
}
