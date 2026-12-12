package acup.gunfeel.hitmarker.client;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Config;
import acup.gunfeel.GunFeel;
import acup.gunfeel.TestLog;
import acup.gunfeel.hitmarker.HitMarkerPayload;
import acup.gunfeel.hitmarker.HitMarkerState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

// Client: the hit marker round the crosshair when the player's shot hurt someone (HitMarkers, the server's packet) and
// the damage indicator, an arc towards where the player's own damage came from. Both are HitMarkerLook's pixels, in
// game ticks of the client's own (paused: they stand still). Settings: hitMarker and damageIndicator (Config).
//  - The marker: the body's or the head's; a kill has the hit's mark and a bell. A shotgun's pellets come as many
//    packets in one tick: one mark (the head's if any pellet was on the head) and each sound once that tick.
//  - The indicator: the game tells the client of each damage it takes, with its source (handleDamageEvent, which
//    leaves it as the player's last damage source). From the entity that caused it, where it stood then, or else the
//    place the damage came from; damage with neither (a fall, fire, gas, a shot whose shooter the client does not
//    know) draws none, nor one from right where the player stands. The arc keeps to that place as the player turns.
// 1.21.1 only (delta's part, step D4): 26.2's copy with 1.21.1's names (javap against NeoForge 21.1.249). The layer is
// LayeredDraw.Layer(GuiGraphics, DeltaTracker), whose fill draws at once (no extractor: DE's GuiGraphicsExtractor
// defers its draws); Registry.get for getValue; Minecraft.getTimer for getDeltaTracker; options.hideGui for
// gui.hud.isHidden. The player's place at the frame is Mth.lerp(pt, xo, getX()): 1.21.1's Entity.getX(double) is
// getX() plus the width times its argument, not the place at a partial tick.
public final class HitMarkerClient {
    private HitMarkerClient() {
    }

    // sounds: the body's tick, the head's ding, the kill's bell (the page's: forUI(sound, pitch, volume))
    private static final Sound BODY = new Sound("block.note_block.hat", 1.8F, 0.3F);
    private static final Sound HEAD = new Sound("entity.arrow.hit_player", 1.5F, 0.25F);
    private static final Sound KILL = new Sound("block.note_block.bell", 1.0F, 0.35F);

    private record Sound(String id, float pitch, float volume) {
        void play() {
            SoundEvent s = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.withDefaultNamespace(id));
            if (s != null) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
        }
    }

    private static final HitMarkerState STATE = new HitMarkerState();
    private static final HitMarkerState.Clock CLOCK = HitMarkerClient::now;
    private static final Drawing DRAW = new Drawing();

    private static final class Drawing implements HitMarkerState.Fill, HitMarkerState.View {
        GuiGraphics g;
        DeltaTracker delta;
        LocalPlayer player;
        @Override public void fill(int x0, int y0, int x1, int y1, int color) { g.fill(x0, y0, x1, y1, color); }
        @Override public void direction(float dir) { lastDir = dir; }
        @Override public float partialTick() { return delta.getGameTimeDeltaPartialTick(false); }
        @Override public double yaw(float pt) { return player.getViewYRot(pt); }
        @Override public double x(float pt) { return Mth.lerp(pt, player.xo, player.getX()); }
        @Override public double z(float pt) { return Mth.lerp(pt, player.zo, player.getZ()); }
    }

    private static @Nullable DamageSource lastSource;
    // the stand: marks shown (packets), on the head, kills; indicators, where the last one came from and its direction
    // then (degrees), and the last direction drawn
    public static int marks, heads, kills, indicators;
    public static @Nullable Vec3 lastFrom;
    public static float firstDir = Float.NaN, lastDir = Float.NaN;

    public static void init(IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent.class,
                e -> e.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR,
                        ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "hit_marker"), HitMarkerClient::draw));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> {
            if (Minecraft.getInstance().isPaused()) return;
            STATE.tick();
            damage();
        });
        bus.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone.class, e -> clear());
        bus.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> clear());
    }

    public static void clear() {
        STATE.clear();
        lastSource = null;
    }

    private static double now() {
        return STATE.tick + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    // ---- the marker

    public static void receive(HitMarkerPayload p) {
        STATE.marks = marks;
        STATE.heads = heads;
        STATE.kills = kills;
        STATE.count(p.head(), p.kill());
        marks = STATE.marks;
        heads = STATE.heads;
        kills = STATE.kills;
        if (TestLog.client) GunFeel.LOGGER.info("[hitmarker] head={} kill={}", p.head(), p.kill());
        if (!Config.hitMarker) return;
        int sounds = STATE.receive(p.head(), p.kill(), CLOCK);
        if ((sounds & HitMarkerState.BODY) != 0) BODY.play();
        if ((sounds & HitMarkerState.HEAD) != 0) HEAD.play();
        if ((sounds & HitMarkerState.KILL) != 0) KILL.play();
    }

    // ---- the indicator

    private static void damage() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        DamageSource s = p.getLastDamageSource();
        if (s == null || s == lastSource) return;
        lastSource = s;
        if (!Config.damageIndicator || p.hurtTime <= 0) return;
        Vec3 from = from(s, p);
        if (from == null) return;
        double dx = from.x - p.getX(), dz = from.z - p.getZ();
        if (!STATE.distant(dx, dz)) return;
        STATE.indicators = indicators;
        STATE.damage(from.x, from.z, now());
        indicators = STATE.indicators;
        lastFrom = from;
        STATE.direction(p.getYRot(), dx, dz);
        firstDir = STATE.firstDir;
        if (TestLog.client) GunFeel.LOGGER.info("[hitmarker] damage from {} dir={}", from, firstDir);
    }

    // where the damage came from: the entity that caused it, else the place the source names, else a living thing that
    // dealt it itself. Not a bullet's place when its shooter is out of the client's sight: that is where it hit
    private static @Nullable Vec3 from(DamageSource s, LocalPlayer p) {
        if (s.getEntity() != null && s.getEntity() != p) return s.getEntity().position();
        if (s.sourcePositionRaw() != null) return s.sourcePositionRaw();
        return s.getDirectEntity() instanceof net.minecraft.world.entity.LivingEntity e && e != p ? e.position() : null;
    }

    // ---- drawing

    private static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui) return;
        double now = STATE.tick + delta.getGameTimeDeltaPartialTick(false);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        DRAW.g = g;
        if (STATE.hasHurts()) {
            DRAW.delta = delta;
            DRAW.player = p;
            STATE.lastDir = lastDir;
            STATE.indicators(now, cx, cy, DRAW, DRAW);
        }
        STATE.marker(now, cx, cy, DRAW);
        // not to keep the player and its world after the frame
        DRAW.g = null;
        DRAW.delta = null;
        DRAW.player = null;
    }
}
