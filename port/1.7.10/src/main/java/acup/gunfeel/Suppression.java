package acup.gunfeel;

import java.util.Locale;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

// Suppression under fire, on the player's client (SuppressionScale has the numbers). What raises it: someone else's
// bullet passing close (the same pass the whizz is played on, Tracers → BulletFx.pass), someone else's bullet stopping
// near (in a block, a creature, water: where the tracer ends, once a bullet), a blast near (NTM's and the game's, told
// by the server: SuppressionBlastPayload). Not the player's own bullets and blasts, not lasers and beams, not a grenade
// in flight (only its blast). Each is counted once: the bullets only here, the blasts only by the server's packet.
// What it gives: the screen darkens, from the edges more (at most 40 % at the edges, 22 % in the middle, at a full
// scale), the other sounds go down (the world's to 40 %, the fight's own to 79 %), and, when the server turns it on,
// a jolt of the view at each event. The server sets the forces, ranges and limits; the player may take less darkening
// and muffling (suppressionDarken, suppressionMuffle).
public final class Suppression {
    private Suppression() {
    }

    private static final SuppressionScale SCALE = new SuppressionScale();
    private static long tick;
    // the muffling the playing sounds were last set to
    private static float muffled = 1F;
    // the last blast counted: the same one told twice (the game's within NTM's) counts once
    private static @Nullable Vec3 lastBlast;
    private static long lastBlastTick = Long.MIN_VALUE / 2;
    // the stand (SuppressionStand): events counted, the last flinch in degrees, the scale held still
    static int events, flinches;
    static float lastFlinch;
    static boolean frozen;

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new Overlay());
    }

    public static float level() {
        return SCALE.level();
    }

    // the stand: the scale at this level, still
    static void set(float level) {
        SCALE.clear();
        SCALE.add(level, false, tick);
        while (SCALE.level() < SCALE.target()) SCALE.tick(0F);
    }

    public static void clear() {
        SCALE.clear();
        lastBlast = null;
    }

    private static boolean on() {
        return Config.enabled && Feature.SUPPRESSION.on() && SuppressionSettings.on() && Minecraft.getMinecraft().thePlayer != null;
    }

    // not a bullet that counts: the player's own, a laser's
    private static boolean skip(int owner, @Nullable BulletConfig config) {
        EntityClientPlayerMP p = Minecraft.getMinecraft().thePlayer;
        return p == null || owner == p.getEntityId() || BeamLasers.laser(config);
    }

    // someone's bullet passed `d` blocks from the eyes (BulletFx.pass, from Tracers); true when it counted, so once
    public static boolean pass(int owner, @Nullable BulletConfig config, double d, double speed) {
        if (!on() || skip(owner, config)) return false;
        float f = SuppressionScale.pass(d, speed, SuppressionSettings.passRange()) * SuppressionSettings.passShare();
        if (f <= 0F) return false;
        event("pass", f, true, d);
        return true;
    }

    // someone's bullet stopped at `at` (Tracers: the end of its path, not where it bounced on); an explosive one counts
    // by its blast instead
    public static void impact(int owner, @Nullable BulletConfig config, Vec3 at, double speed) {
        if (!on() || skip(owner, config)) return;
        if (config != null && (config.onImpact != null || ExplosiveAmmo.heavy(config))) return;
        double d = BulletFx.eyes(Minecraft.getMinecraft().thePlayer).distanceTo(at);
        float f = SuppressionScale.impact(d, speed, SuppressionSettings.impactRange()) * SuppressionSettings.impactShare();
        if (f > 0F) event("impact", f, true, d);
    }

    // the server: a blast went off near
    public static void blast(SuppressionBlastPayload p) {
        if (!on()) return;
        Vec3 at = Vecs.at(p.x(), p.y(), p.z());
        if (lastBlast != null && tick - lastBlastTick <= 2 && lastBlast.squareDistanceTo(at) <= 1.0) return;
        lastBlast = at;
        lastBlastTick = tick;
        double d = BulletFx.eyes(Minecraft.getMinecraft().thePlayer).distanceTo(at);
        float f = SuppressionScale.blast(d, p.size(), SuppressionSettings.blastRange()) * SuppressionSettings.blastShare();
        if (f > 0F) event("blast", f, false, d);
    }

    private static void event(String what, float force, boolean burst, double d) {
        float added = SCALE.add(force, burst, tick);
        events++;
        if (TestLog.client) GunFeel.LOGGER.info("[suppression] {} d={} force={} added={} target={} level={}", what,
                String.format(Locale.ROOT, "%.2f", d), String.format(Locale.ROOT, "%.1f", force),
                String.format(Locale.ROOT, "%.1f", added), String.format(Locale.ROOT, "%.1f", SCALE.target()),
                String.format(Locale.ROOT, "%.1f", SCALE.level()));
        EntityClientPlayerMP p = Minecraft.getMinecraft().thePlayer;
        // Squad's flinch: the view turned once a little to a random side, and it stays there
        if (p != null && SuppressionSettings.flinch() && !p.isRiding()) {
            float a = SuppressionScale.flinch(added, SuppressionSettings.flinchDeg());
            double t = p.getRNG().nextDouble() * Math.PI * 2.0;
            p.rotationYaw += (float) Math.cos(t) * a;
            p.rotationPitch = Math.clamp(p.rotationPitch + (float) Math.sin(t) * a, -90F, 90F);
            flinches++;
            lastFlinch = a;
        }
    }

    /** the client's tick (GunFeelClient.tick) */
    static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            if (SCALE.level() > 0F || SCALE.target() > 0F) clear();
        } else if (!mc.isGamePaused() && !frozen) {
            tick++;
            SCALE.tick(SuppressionScale.MAX / (SuppressionSettings.recoverySeconds() * 20F));
            if (!SuppressionSettings.on() || !Config.enabled) SCALE.clear();
        }
        // the sounds already playing follow the muffling as it changes
        float m = SuppressionScale.muffle(SCALE.share(), muffleStrength(), false);
        if (Math.abs(m - muffled) > 0.01F || m == 1F && muffled != 1F) {
            muffled = m;
            // a category's volume set again works the volume of its playing sounds out again (1.7.10 has no other way,
            // and MASTER's leaves them as they are)
            for (SoundCategory c : SoundCategory.values()) if (muffles(c)) mc.getSoundHandler().setSoundLevel(c, mc.gameSettings.getSoundLevel(c));
        }
    }

    private static float darkStrength() {
        return SuppressionSettings.darken() * Config.suppressionDarken;
    }

    private static float muffleStrength() {
        return SuppressionSettings.muffle() * Config.suppressionMuffle;
    }

    // ---- the sounds (MixinSuppressionMuffle)

    // the menus' clicks play as MASTER
    private static boolean muffles(SoundCategory c) {
        return c != SoundCategory.MUSIC && c != SoundCategory.RECORDS && c != SoundCategory.MASTER;
    }

    // a sound's volume factor now
    public static float volume(ISound s, @Nullable SoundCategory category) {
        float r = SCALE.share();
        if (r <= 0F || category == null || !muffles(category)) return 1F;
        return SuppressionScale.muffle(r, muffleStrength(), fight(s.getPositionedSoundLocation()));
    }

    // a sound of the fight: a gun's, a blast's, a bullet's (NTM's weapon sounds, the mod's own, the game's blast)
    static boolean fight(@Nullable ResourceLocation id) {
        return id != null && fight(id.getResourceDomain(), id.getResourcePath());
    }

    static boolean fight(String ns, String path) {
        if (ns.equals("ntmgunfeel")) return true;
        if (ns.equals("hbm")) return path.startsWith("weapon.") || path.startsWith("turret.") || path.contains("explosion");
        return path.contains("explode") || path.contains("explosion");
    }

    // ---- the screen

    /**
     * Over the world and what is worn on the head, under the rest of the HUD (26.2: above CAMERA_OVERLAYS): before the
     * first of the HUD's own elements Forge draws, once a frame.
     */
    public static final class Overlay {
        private boolean drawn = true;

        @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
        public void before(RenderGameOverlayEvent.Pre e) {
            if (e.type == RenderGameOverlayEvent.ElementType.ALL) drawn = false;
            if (drawn || e.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS && e.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
            drawn = true;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer == null || mc.gameSettings.hideGUI) return;
            draw(e.resolution.getScaledWidth(), e.resolution.getScaledHeight(), SCALE.share(), darkStrength());
        }
    }

    static void draw(int w, int h, float r, float k) {
        if (r <= 0.01F || k <= 0F) return;
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        try {
            float fill = SuppressionScale.fill(r, k);
            if (fill > 0F) Gui.drawRect(0, 0, w, h, argb(fill));
            if (r < 0.1F) return;
            // the edges: rings from the edge in, each darker the closer to the edge
            int n = SuppressionScale.rings(r);
            float band = Math.min(w, h) * SuppressionScale.edgeWidth(r);
            for (int i = 0; i < n; i++) {
                int a = Math.round(band * i / n), b = Math.round(band * (i + 1) / n);
                if (b <= a) continue;
                float alpha = SuppressionScale.ringAlpha(i, n, r, k);
                if (alpha <= 0.002F) continue;
                int c = argb(alpha);
                Gui.drawRect(a, a, w - a, b, c); // top
                Gui.drawRect(a, h - b, w - a, h - a, c); // bottom
                Gui.drawRect(a, b, b, h - b, c); // left
                Gui.drawRect(w - b, b, w - a, h - b, c); // right
            }
        } finally {
            // drawRect leaves its colour and blending off; the HUD goes on as Forge set it
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            if (blend) GL11.glEnable(GL11.GL_BLEND);
            GL11.glColor4f(1F, 1F, 1F, 1F);
        }
    }

    private static int argb(float alpha) {
        return Math.clamp(Math.round(alpha * 255F), 0, 255) << 24;
    }
}
