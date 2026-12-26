package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.PoseCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 26.2's honest client over a slow connection (-PhonestStand=<file>, runCheckClient), the short of it: its player shoots
 * at sixty FBI agents who stand or run across, with the guard on, and what the server refuses of its hits is a false
 * refusal. Last the same client with every hit said to be on another agent: were none of those refused, the guard would
 * not be on here at all, and the phases before would have proved nothing. A phase in which the computer itself did not
 * keep up is played again; one that never was fit fails the run, as not measured.
 */
final class HonestStand {
    static final String FILE = System.getProperty("ntmgunfeel.honestStand", "");
    static final boolean ON = !FILE.isEmpty();
    static final long TIMEOUT = 1_500_000_000_000L;

    private static final int Y = 100, CROWD = 60;
    private static final Vec3 A = new Vec3(0.5, Y, 4.5);
    /** the ticks of a phase: they move, shoot unlogged, move, shoot, and the last reports come */
    private static final int WARM = 30, QUIET = 45, LOG = 65, SHOTS = 200, END = LOG + SHOTS + 60;
    /** a frame this long, a tick this much over its own, ms: the computer did not keep up; a phase's tries */
    private static final int PAUSE = 250, TRIES = 6;
    /** refused of the hits, heads not taken for heads: 26.2's limits of these phases */
    private static final double REFUSED = .001, HEADS = .01;

    private record Phase(int ping, int swing, boolean runs, boolean lies) {
        String name() {
            return (ping == 0 ? "0 мс" : ping + " ±" + swing + " мс") + "\t" + (lies ? "обман: мимо пути" : runs ? "бежит поперёк" : "стоит");
        }
    }

    private static final List<Phase> PLAN = List.of(new Phase(0, 0, false, false), new Phase(0, 0, true, false),
            new Phase(150, 50, false, false), new Phase(150, 50, true, false), new Phase(0, 0, true, true));

    private static final SlowWire WIRE = new SlowWire();
    private static final List<Mob> crowd = new ArrayList<>();
    private static final Map<Mob, Integer> INDEX = new IdentityHashMap<>();
    private static final Set<Integer> FIRED = new HashSet<>();
    private static final List<String> LINES = new ArrayList<>(List.of("связь\tдвижение\tпуль\tпопаданий клиента\tпопаданий сервера\tсовпало\tпринято\tотказов\tпочему"
            + "\tбез отчёта\tголов прислано\tиз них сняты\tпоз прислано\tпоз поправлено\tпауза клиента, мс\tпауза сервера, мс\tгодна"));
    private static BulletConfig round;
    private static float damage;
    private static int at = -1, t, turn, tried;
    private static volatile long frameWas, longestFrame;
    private static long tickBegan, tickWas, longestTick, taken, refused, timedOut;
    private static int posesBefore;
    /** hits the liar told true: on a mob not of the crowd; its phase then says nothing of the guard */
    private static final java.util.concurrent.atomic.AtomicInteger UNTOUCHED = new java.util.concurrent.atomic.AtomicInteger();
    private static volatile boolean comparing, again, done;
    private static volatile Throwable broken;

    private HonestStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        // hundreds of shots a second: the sound engine runs out of sounds and logs each it could not play
        mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
        SlowWire.put(mc.getConnection().getConnection().channel().pipeline(), WIRE);
        MinecraftServer server = mc.getSingleplayerServer();
        server.submit(() -> {
            try {
                build(server.overworld());
            } catch (Throwable x) {
                broken = x;
                done = true;
                return;
            }
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> tickBegan = System.nanoTime());
            NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post e) -> {
                Integer i = e.getEntity().level().isClientSide() || at < 0 || at >= PLAN.size() ? null : INDEX.get(e.getEntity());
                if (i != null) place(PLAN.get(at), i, crowd.get(i));
            });
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
                if (done) return;
                try {
                    tick(server.overworld());
                } catch (Throwable x) {
                    broken = x;
                    done = true;
                }
            });
        });
    }

    /** the client's frames only wait for the end */
    static void frame() throws Exception {
        long now = System.nanoTime();
        longestFrame = Math.max(longestFrame, now - frameWas);
        frameWas = now;
        if (!done) return;
        WIRE.ping = WIRE.swing = 0;
        if (broken != null) {
            GunFeel.LOGGER.error("[honest] the stand broke", broken);
            ClientSmoke.check(false, "честный клиент: " + broken);
        }
        Files.write(Path.of(FILE), LINES);
        ClientSmoke.finish();
    }

    // ---------------------------------------------------------------- the server's ticks

    private static void tick(ServerLevel level) throws Exception {
        if (comparing) return;
        if (at < 0 || t > END) {
            if (!again && ++at >= PLAN.size()) {
                done = true;
                return;
            }
            again = false;
            t = 0;
            begin(level, PLAN.get(at));
        }
        Phase f = PLAN.get(at);
        if (t > LOG) longestTick = Math.max(longestTick, tickBegan - tickWas);
        tickWas = tickBegan;
        if (t == QUIET) strangers(level);
        if (t == LOG) log();
        if (t >= WARM && t < QUIET || t >= LOG && t < LOG + SHOTS) fire(level, f);
        // a second and more after the last: every report is in
        if (t == END) {
            comparing = true;
            Minecraft.getInstance().execute(() -> {
                try {
                    compare(f);
                } catch (Throwable x) {
                    broken = x;
                    done = true;
                }
                comparing = false;
            });
        }
        t++;
    }

    // the world is saved with its crowd: the next run finds that among its own, and the liar has no false hit for it.
    // Not when the world opens, its mobs come some ticks later
    private static void strangers(ServerLevel level) {
        var old = new ArrayList<net.minecraft.world.entity.Entity>();
        level.getAllEntities().forEach(e -> {
            if (!(e instanceof net.minecraft.world.entity.player.Player) && !(e instanceof EntityBulletBaseMK4) && !(e instanceof Mob m && INDEX.containsKey(m))) old.add(e);
        });
        if (!old.isEmpty()) GunFeel.LOGGER.info("[honest] {} left of the runs before, gone", old.size());
        old.forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static void begin(ServerLevel level, Phase f) throws Exception {
        WIRE.ping = f.ping;
        WIRE.swing = f.swing;
        WIRE.lie = f.lies ? HonestStand::lied : null;
        GuardSettings.fix(GuardSettings.DEFAULTS);
        var p = level.getServer().getPlayerList().getPlayers().get(0);
        // the game learns a ping in a minute: this player's has long been so
        var latency = ServerCommonPacketListenerImpl.class.getDeclaredField("latency");
        latency.setAccessible(true);
        latency.setInt(p.connection, f.ping);
        p.teleportTo(level, A.x, Y + 1.62 - p.getEyeHeight(), A.z - 10, 0F, 0F);
        int now = (int) level.getGameTime();
        for (Mob m : crowd) {
            m.setData(AiPose.Sync.TYPE, new AiPose(AiPose.STAND, (byte) 0, (byte) 0, now - 40, AiPose.HOLD, AiPose.NONE, 0, (short) 0, AiPose.FIGHT));
            m.setPose(Pose.STANDING);
        }
    }

    private static void build(ServerLevel level) {
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        for (int x = -20; x <= 20; x++) for (int z = -12; z <= 34; z++) {
            boolean wall = z == 34 || x == -20 || x == 20 || z == -12;
            for (int y = -1; y <= 12; y++) level.setBlock(new BlockPos(x, Y + y, z), (y < 0 ? Blocks.COBBLESTONE : wall && y < 7 ? Blocks.STONE : Blocks.AIR).defaultBlockState(),
                    Block.UPDATE_CLIENTS);
        }
        var p = server.getPlayerList().getPlayers().get(0);
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        var gun = new ItemStack(BuiltInRegistries.ITEM.get(hbm("gun_carbine")));
        var receiver = NtmApi.receivers(((ItemGunBaseNT) gun.getItem()).getConfig(gun, 0), gun)[0];
        round = (BulletConfig) receiver.getMagazine(gun).getType(gun, null);
        damage = receiver.getBaseDamage(gun) * round.damageMult;
        for (int i = 0; i < CROWD; i++) {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(hbm("entity_fbi")).orElseThrow();
            if (!(type.create(level) instanceof Mob m)) throw new IllegalStateException("no agent");
            Vec3 h = home(i);
            m.moveTo(h.x, h.y, h.z, 180F, 0F);
            m.setYBodyRot(180F);
            m.setYHeadRot(180F);
            m.setNoAi(true);
            m.setPersistenceRequired();
            m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100_000);
            m.setHealth(100_000);
            level.addFreshEntity(m);
            INDEX.put(m, i);
            crowd.add(m);
        }
    }

    private static ResourceLocation hbm(String path) {
        return ResourceLocation.fromNamespaceAndPath("hbm", path);
    }

    // ---------------------------------------------------------------- how they move

    private static Vec3 home(int i) {
        return new Vec3(A.x + (i % 10 - 4.5) * 1.5, Y, A.z + (i / 10) * 1.5);
    }

    /** how far aside the {@code i}-th is in tick {@code t}: to and fro at a sprint, 20 ticks each way, each at another moment of it */
    private static double aside(Phase f, int i, int t) {
        int k = Math.floorMod(t + i * 2, 40);
        return f.runs ? 0.28 * ((k < 20 ? k : 40 - k) - 10) : 0;
    }

    private static void place(Phase f, int i, Mob m) {
        Vec3 h = home(i);
        double x = aside(f, i, t);
        m.setPos(h.x + x, h.y, h.z);
        m.setYRot(180F);
        m.setYBodyRot(180F);
        m.setOnGround(true);
        m.setDeltaMovement(x - aside(f, i, t - 1), 0, 0);
        // the crowd never dies of the shots (a dead mob's hits the server refuses)
        m.setHealth(m.getMaxHealth());
    }

    // ---------------------------------------------------------------- the shots

    private static final String[] PARTS = { "/head", "/body", "/right_arm", "/left_leg" };

    private static Vec3 centre(List<ModelBox> boxes, String part) {
        for (ModelBox b : boxes)
            if (b.part().endsWith(part) && !b.part().contains("/draws/")) return new Vec3(b.x() + (b.ux() + b.vx() + b.wx()) / 2,
                    b.y() + (b.uy() + b.vy() + b.wy()) / 2, b.z() + (b.uz() + b.vz() + b.wz()) / 2);
        return null;
    }

    /** three of the crowd a tick, each at its head, body, arm and leg, and past its side, where the shooter will see them */
    private static void fire(ServerLevel level, Phase f) {
        var p = level.getServer().getPlayerList().getPlayers().get(0);
        Vec3 eye = p.getEyePosition();
        for (int k = 0; k < 3; k++) {
            int i = turn++ % CROWD;
            var boxes = ModelHits.worldBoxes(crowd.get(i));
            if (boxes.isEmpty()) continue;
            // a client draws them some two ticks behind what it is told
            double shift = aside(f, i, t - 2) - aside(f, i, t);
            for (int j = 0; j <= PARTS.length; j++) {
                Vec3 aim = centre(boxes, PARTS[j == PARTS.length ? 1 : j]);
                if (aim == null) continue;
                Vec3 d = aim.add(shift + (j == PARTS.length ? 0.75 : 0), 0, 0).subtract(eye).normalize();
                var b = new EntityBulletBaseMK4(level, p, round, damage, -round.spread, eye.x, eye.y, eye.z, d.x, d.y, d.z);
                level.addFreshEntity(b);
                if (t < LOG) continue;
                FIRED.add(b.getId());
                WIRE.fired.put(b.getId(), System.nanoTime());
                WIRE.from = Math.min(WIRE.from, b.getId());
            }
        }
    }

    // the one five places along in the same row is said to be hit, in its middle
    private static List<HitReport.Claim> lied(HitReport.Claim c) {
        for (int i = 0; i < CROWD; i++) if (crowd.get(i).getId() == c.entity()) {
            Mob other = crowd.get(i / 10 * 10 + (i + 5) % 10);
            Vec3 middle = other.getBoundingBox().getCenter();
            return List.of(new HitReport.Claim(other.getId(), c.age(), new Vec3d(middle.x, middle.y, middle.z), c.zone()));
        }
        UNTOUCHED.incrementAndGet();
        return List.of(c);
    }

    private static void log() {
        FIRED.clear();
        ClientHitsBase.STAND_LOG.clear();
        ClientHitsBase.STAND_LEFT.clear();
        ClientHitsBase.STAND_WAITED.clear();
        ClientHitsBase.STAND_SELF.clear();
        ClientHitsBase.STAND_OFF.clear();
        ClientHitsBase.WHY.clear();
        PoseCheck.WHY.clear();
        ClientHitsBase.standLog = true;
        UNTOUCHED.set(0);
        taken = ClientHitsBase.taken;
        refused = ClientHitsBase.refused;
        timedOut = ClientHitsBase.timedOut;
        posesBefore = WIRE.poses;
        WIRE.count();
        longestTick = longestFrame = 0;
        Minecraft.getInstance().execute(() -> {
            HitReportsBase.STAND_LOG.clear();
            HitReportsBase.standLog = true;
        });
    }

    /** on the client's thread, all the bullets done: its hits against the server's */
    private static void compare(Phase f) {
        Map<List<Integer>, Integer> client = new java.util.HashMap<>();
        for (int[] h : HitReportsBase.STAND_LOG) if (FIRED.contains(h[0])) client.put(List.of(h[0], h[1]), h[2]);
        int server = 0, both = 0, heads = 0, off = 0;
        synchronized (ClientHitsBase.STAND_LOG) {
            for (int[] h : ClientHitsBase.STAND_LOG) {
                if (!FIRED.contains(h[0])) continue;
                server++;
                Integer zone = client.get(List.of(h[0], h[1]));
                if (zone == null) continue;
                both++;
                // h[2] below nothing: the server's own hit, not one taken by the client's word
                if (h[2] < 0 || zone != ClientHitRules.HEAD) continue;
                heads++;
                if (h[3] != ClientHitRules.HEAD) off++;
            }
        }
        ClientHitsBase.standLog = HitReportsBase.standLog = false;
        long yes = ClientHitsBase.taken - taken, no = ClientHitsBase.refused - refused;
        long pause = longestFrame / 1_000_000L, tickPause = longestTick / 1_000_000L;
        boolean kept = pause <= PAUSE && tickPause <= 50 + PAUSE;
        int posesWrong = PoseCheck.WHY.values().stream().mapToInt(Integer::intValue).sum();
        String row = String.format(Locale.ROOT, "%s\t%d\t%d\t%d\t%d\t%d\t%d\t%s\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%s", f.name(), FIRED.size(), client.size(), server, both, yes, no,
                new TreeMap<>(ClientHitsBase.WHY), ClientHitsBase.timedOut - timedOut, heads, off, WIRE.poses - posesBefore, posesWrong, pause, tickPause, kept ? "да" : "нет");
        LINES.add(row);
        String said = row.replace('\t', ' ');
        if (!kept && ++tried < TRIES) {
            again = true;
            return;
        }
        tried = 0;
        if (!kept) ClientSmoke.check(false, "не измерено, машина не успевала " + TRIES + " раз: " + said);
        else if (f.lies && UNTOUCHED.get() > 0) ClientSmoke.check(false, "стенд: обманщик не испортил " + UNTOUCHED.get() + " попаданий: " + said);
        else if (f.lies) ClientSmoke.check(WIRE.hitsCame >= 100 && yes == 0 && no >= 100, "нечестный клиент: " + said);
        // a wire that saw no report, a client that hit nobody and a head never hit measured nothing
        else ClientSmoke.check(WIRE.hitsCame >= 100 && yes >= 100 && no <= REFUSED * (yes + no) && heads >= 50 && off <= HEADS * heads, "честный клиент: " + said);
    }
}
