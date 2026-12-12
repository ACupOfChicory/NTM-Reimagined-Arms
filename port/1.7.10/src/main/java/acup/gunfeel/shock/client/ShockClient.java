package acup.gunfeel.shock.client;

import org.lwjgl.opengl.GL11;

import acup.gunfeel.Config;
import acup.gunfeel.GunFeel;
import acup.gunfeel.TestLog;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.shock.ShockPayloads;
import acup.gunfeel.shock.ShockServer;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Client: what a shock does to the player shocked (the server tells: ShockServer); the shooter has the hit marker of
 * any shot (HitMarkerClient). For the shock's length: the whole HUD glitches and shakes (ShockHud; its strength the
 * server's shockGlitch times the player's own shockGlitch, never under shockGlitchMin of the server's), the view
 * shakes a little (shockShake) and turns about on its own (shockCamera degrees a second at most: two slow waves each
 * way, so it wanders off and back, and the player's aim with it). All of it at full for shockSeconds, then wearing off
 * smoothly over the server's fade (ShockServer.envelope, the same as the slowing's: the view narrows with that by the
 * game's own rule for slowness). As strong as the glitch: discharges and a light vignette at the screen's edges
 * (ShockArcs).
 */
public final class ShockClient {
    private ShockClient() {
    }

    // the view's waves and shake (ShockView); the shake's turn this frame
    private static final ShockView VIEW = new ShockView();
    private static final float[] SHAKE = new float[3];

    // the shock now: its start and its time at full in game ticks (the client's own count), the waves of the view's turn
    private static long tick;
    private static long start = Long.MIN_VALUE;
    private static int length;
    private static long lastFrame;
    // the stand: shocks seen, the view's turn so far (degrees)
    public static int shocks;
    public static float turned;
    // this frame's partial tick
    private static float partial;

    public static void init() {
        FMLCommonHandler.instance().bus().register(new Events());
    }

    public static final class Events {
        private EntityPlayer player;

        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getMinecraft();
            // a respawn is a new player: the server's shock went with the old one
            if (mc.thePlayer != player) {
                player = mc.thePlayer;
                clear();
            }
            if (mc.theWorld == null) ShockHud.release();
            else if (!mc.isGamePaused()) tick++;
        }

        // before the world is drawn
        @SubscribeEvent
        public void frame(TickEvent.RenderTickEvent e) {
            if (e.phase != TickEvent.Phase.START) return;
            partial = e.renderTickTime;
            turn();
        }
    }

    public static void clear() {
        start = Long.MIN_VALUE;
        length = 0;
    }

    // ---- the packets

    public static void shock(ShockPayloads.Shock p) {
        start(p.ticks());
    }

    /** a shock of {@code ticks} at full (then its fade) starts now (the server's packet, or the stand) */
    public static void start(int ticks) {
        start = tick;
        length = Math.max(1, ticks);
        VIEW.start();
        lastFrame = System.nanoTime();
        shocks++;
        turned = 0F;
        if (TestLog.client) GunFeel.LOGGER.info("[shock] start ticks={}", ticks);
    }

    /** the client's game ticks (ShockArcs' pictures) */
    static long ticks() {
        return tick;
    }

    /** the tick the shock started at (a new shock, new discharges) */
    static long started() {
        return start;
    }

    // ---- how strong it is now

    /** seconds into the shock (partial ticks counted), or -1 when there is none (or it has faded out) */
    private static float age(float partial) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (start == Long.MIN_VALUE || player == null || !player.isEntityAlive()) return -1F;
        float t = tick - start + partial;
        return t >= length + ShockServer.FADE_TICKS ? -1F : t / 20F;
    }

    /** the shock's share now, 0 to 1: full, then wearing off (ShockServer.envelope) */
    public static float envelope(float partial) {
        float t = age(partial);
        return t < 0F ? 0F : ShockServer.envelope(t * 20F, length);
    }

    private static boolean on() {
        return Config.enabled && Feature.SHOCK.on() && ShockServer.on();
    }

    /** the HUD's glitch now, 0 to 1 (ShockHud) */
    public static float glitch() {
        if (!on()) return 0F;
        float e = envelope(partial);
        if (e <= 0F) return 0F;
        float own = Math.max(Config.shockGlitch, ShockServer.glitchMin());
        return e * ShockServer.glitch() * own;
    }

    // ---- the view

    // the view turned about on its own, a bit each frame (the player's own turn, so the aim and the shots go with it)
    private static void turn() {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.thePlayer;
        if (p == null || mc.isGamePaused() || !on()) return;
        float t = age(partial);
        if (t < 0F) return;
        float rate = ShockServer.cameraDeg() * envelope(partial);
        if (rate <= 0F) return;
        float yaw = VIEW.yaw(rate, t, dt), pitch = VIEW.pitch(rate, t, dt);
        p.rotationYaw += yaw;
        p.prevRotationYaw += yaw;
        float x = Math.clamp(p.rotationPitch + pitch, -90F, 90F);
        p.prevRotationPitch += x - p.rotationPitch;
        p.rotationPitch = x;
        turned += Math.abs(yaw) + Math.abs(pitch);
    }

    // the view's small shake: a jitter of the camera alone (not the aim), new about 25 times a second
    /** before orientCamera turns the view (MixinShockShake): the roll, and the two others as if in its own turns */
    public static void shake(float pt) {
        if (!on()) return;
        float a = ShockServer.shakeDeg() * envelope(pt);
        EntityLivingBase e = Minecraft.getMinecraft().renderViewEntity;
        if (a <= 0F || e == null) return;
        float[] s = SHAKE;
        ShockView.shake((tick + pt) / 20.0, a, s);
        float pitch = e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * pt;
        GL11.glRotatef(s[2], 0F, 0F, 1F);
        GL11.glRotatef(pitch + s[1], 1F, 0F, 0F);
        GL11.glRotatef(s[0], 0F, 1F, 0F);
        GL11.glRotatef(-pitch, 1F, 0F, 0F);
    }
}
