package acup.gunfeel.hitmarker.client;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Config;
import acup.gunfeel.GuiDraw;
import acup.gunfeel.GunFeel;
import acup.gunfeel.GunSound;
import acup.gunfeel.TestLog;
import acup.gunfeel.hitmarker.DamageFrom;
import acup.gunfeel.hitmarker.HitMarkerPayload;
import acup.gunfeel.hitmarker.HitMarkerState;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

// Client: the hit marker round the crosshair when the player's shot hurt someone (HitMarkers, the server's packet) and
// the damage indicator, an arc towards where the player's own damage came from. Both are HitMarkerLook's pixels, in
// game ticks of the client's own (paused: they stand still). Settings: hitMarker and damageIndicator (Config).
//  - The marker: the body's or the head's; a kill has the hit's mark and a bell. A shotgun's pellets come as many
//    packets in one tick: one mark (the head's if any pellet was on the head) and each sound once that tick.
//  - The indicator: the server tells of the entity behind each damage (DamageFrom: 1.7.10's game does not). From where it
//    stood then; damage with none (a fall, fire, gas, a shot whose shooter the client does not know) draws none, nor one
//    from right where the player stands. The arc keeps to that place as the player turns.
public final class HitMarkerClient {
    private HitMarkerClient() {
    }

    // sounds: the body's tick, the head's ding, the kill's bell (the page's: forUI(sound, pitch, volume)). 1.7.10 has no
    // bell of the note block's: its pling an octave up is the nearest
    private static final Sound BODY = new Sound(new ResourceLocation("note.hat"), 1.8F, 0.3F);
    private static final Sound HEAD = new Sound(new ResourceLocation("random.successful_hit"), 1.5F, 0.25F);
    private static final Sound KILL = new Sound(new ResourceLocation("note.pling"), 2.0F, 0.35F);

    private static final class Sound {
        private final ResourceLocation id;
        private final float pitch, volume;

        Sound(ResourceLocation id, float pitch, float volume) {
            this.id = id;
            this.pitch = pitch;
            this.volume = volume;
        }

        void play() {
            GunSound.ui(id, pitch, volume);
        }
    }

    private static final HitMarkerState STATE = new HitMarkerState();
    private static final HitMarkerState.Clock CLOCK = HitMarkerClient::now;
    private static final Drawing DRAW = new Drawing();
    // how long a word of the damage waits for the player's hurt, client ticks
    private static final int WAIT = 2;

    private static final class Drawing implements HitMarkerState.Fill, HitMarkerState.View {
        EntityPlayer player;
        @Override public void fill(int x0, int y0, int x1, int y1, int color) { GuiDraw.fill(x0, y0, x1, y1, color); }
        @Override public void direction(float dir) { lastDir = dir; }
        @Override public float partialTick() { return partial; }
        @Override public double yaw(float pt) { return player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * pt; }
        @Override public double x(float pt) { return player.prevPosX + (player.posX - player.prevPosX) * pt; }
        @Override public double z(float pt) { return player.prevPosZ + (player.posZ - player.prevPosZ) * pt; }
    }

    // the frame's partial tick
    private static float partial;
    // the last word of the damage, until it is used or too old
    private static @Nullable DamageFrom hurt;
    private static int waits;
    // the stand: marks shown (packets), on the head, kills; indicators, where the last one came from and its direction
    // then (degrees), and the last direction drawn
    public static int marks, heads, kills, indicators;
    public static @Nullable Vec3 lastFrom;
    public static float firstDir = Float.NaN, lastDir = Float.NaN;

    public static void init() {
        FMLCommonHandler.instance().bus().register(new Events());
    }

    public static final class Events {
        private EntityPlayer player;

        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getMinecraft();
            // a respawn, another world, logged out: a new player or none
            if (mc.thePlayer != player) {
                player = mc.thePlayer;
                clear();
            }
            if (mc.isGamePaused()) return;
            STATE.tick();
            damage();
        }

        @SubscribeEvent
        public void frame(TickEvent.RenderTickEvent e) {
            if (e.phase == TickEvent.Phase.START) partial = e.renderTickTime;
        }
    }

    public static void clear() {
        STATE.clear();
        hurt = null;
    }

    private static double now() {
        return STATE.tick + partial;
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

    public static void hurtBy(DamageFrom p) {
        hurt = p;
        waits = WAIT;
    }

    // the word comes before the game's own of the same hurt, so it is looked at from the tick's end on; armour that took
    // all of it leaves the player unhurt
    private static void damage() {
        if (hurt == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.thePlayer;
        if (p == null || mc.theWorld == null) return;
        if (p.hurtTime <= 0) {
            if (--waits < 0) hurt = null;
            return;
        }
        Entity by = mc.theWorld.getEntityByID(hurt.entity());
        hurt = null;
        if (!Config.damageIndicator || by == null) return;
        double dx = by.posX - p.posX, dz = by.posZ - p.posZ;
        if (!STATE.distant(dx, dz)) return;
        STATE.indicators = indicators;
        STATE.damage(by.posX, by.posZ, now());
        indicators = STATE.indicators;
        lastFrom = Vec3.createVectorHelper(by.posX, by.posY, by.posZ);
        STATE.direction(p.rotationYaw, dx, dz);
        firstDir = STATE.firstDir;
        if (TestLog.client) GunFeel.LOGGER.info("[hitmarker] damage from {} dir={}", lastFrom, firstDir);
    }

    // ---- drawing

    /** right after the crosshair (MixinGuiIngameForge); the screen's size in GUI pixels */
    public static void draw(int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.thePlayer;
        if (p == null || mc.gameSettings.hideGUI) return;
        double now = now();
        int cx = width / 2, cy = height / 2;
        GuiDraw.begin();
        try {
            if (STATE.hasHurts()) {
                DRAW.player = p;
                STATE.lastDir = lastDir;
                STATE.indicators(now, cx, cy, DRAW, DRAW);
            }
            STATE.marker(now, cx, cy, DRAW);
        } finally {
            GuiDraw.end();
            // not to keep the player and its world after the frame
            DRAW.player = null;
        }
    }
}
