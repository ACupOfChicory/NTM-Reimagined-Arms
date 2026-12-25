package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.PoseCheck;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The honest client over a slow connection (-PhonestStand=<file>, runBlastStand): its player shoots at sixty FBI agents
 * on the move, and every hit of theirs the server refuses is a false refusal of the guard's. The wire is slow both ways
 * (SlowWire), the server slow by its own ticks. The server's ticks lead the stand: the client waits for nothing.
 * A phase in which the computer itself did not keep up tells nothing of the guard: it is played again.
 * Last the same client with its reports made false on the wire (Lie): none of them may be taken.
 */
final class HonestStand {
    static final String FILE = System.getProperty("ntmgunfeel.honestStand", "");
    static final boolean ON = !FILE.isEmpty();

    private static final Identifier FBI = Identifier.fromNamespaceAndPath("hbm", "entity_fbi");
    private static final int Y = 100, CROWD = 60;
    private static final double PIT = 1.2;
    private static final Vec3 A = new Vec3(0.5, Y, 4.5);
    /** the ticks of a phase: they move, shoot unlogged, move, shoot, and the last reports come */
    private static final int WARM = 30, QUIET = 45, LOG = 65, SHOTS = 200;
    /** a client standing this long, a server's tick this much over its own, ms: the computer did not keep up; a phase's tries */
    private static final int PAUSE = 250, TRIES = 3;

    /** the wire, the server's tick, and what the design lets it: refused of the hits, the hits both have */
    private record Net(String name, int ping, int swing, boolean halts, int tick, double refused, double same) {
    }

    /** -PhonestOnly=<file> with a regex: only the phases whose "guard|wire|scene|lie" it finds */
    private static final String ONLY = only();

    private static String only() {
        String file = System.getProperty("ntmgunfeel.honestOnly", "");
        try {
            return file.isEmpty() ? "" : Files.readString(Path.of(file)).strip();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static final Net FAST = new Net("0 мс", 0, 0, false, 50, .001, .99),
            USUAL = new Net("150 ±50 мс", 150, 50, false, 50, .001, .99), WORST = new Net("300 ±100 мс", 300, 100, false, 50, .005, .97);
    private static final Net[] NETS = { FAST, new Net("50 мс", 50, 0, false, 50, .001, .99), new Net("150 мс", 150, 0, false, 50, .001, .99),
            USUAL, new Net("300 мс", 300, 0, false, 50, .005, .97), WORST,
            new Net("150 мс, стоит 0,5 с из 5", 150, 0, true, 50, .005, .97), new Net("50 мс, 10 тиков", 50, 0, false, 100, .01, .97),
            new Net("150 мс, 10 тиков", 150, 0, false, 100, .01, .97) };

    private enum Scene {
        STAND("стоит"), ACROSS("бежит поперёк"), TOWARD("бежит на стрелка"), JUMP("прыгает"), LEAN("выглядывает"), CRAWL("ползёт"),
        LIFT("лифт"), CAR("машина"), TELEPORT("телепорт"), WATER("в воде"), RICOCHET("рикошет"), BUCKSHOT("дробь"), PIERCE("пробитие"), THROUGH("сквозь блоки"),
        BEASTS("мобы стоят"), HERD("мобы бегут поперёк");

        final String name;

        Scene(String name) {
            this.name = name;
        }
    }

    /** what a changed client says of each hit it had */
    private enum Lie {
        /** the point its bullet did go through, and another mob, 7 blocks aside, as the one hit there */
        TARGET("чужая цель"),
        /** that other mob hit in its middle, where the bullet never was */
        ASIDE("мимо пути"),
        /** the true hit, and two more mobs by the same bullet, which stops in the first */
        MANY("одной пулей трое"),
        /** every hit is on the head */
        HEAD("всё в голову"),
        /** that, and each point a hand higher than the bullet went: as far off its way as is let be */
        LIFTED("всё в голову, точка выше");

        final String name;

        Lie(String name) {
            this.name = name;
        }
    }

    /** @param head the guard's headMargin */
    private record Phase(Net net, Scene scene, boolean guard, @org.jspecify.annotations.Nullable Lie lie, double head) {
    }

    /** -PhonestHead=<margin>[,<margin>…]: each phase with the guard once with each, the guard's own without it */
    private static double[] headMargins() {
        String given = System.getProperty("ntmgunfeel.honestHead", "");
        return given.isEmpty() ? new double[] { GuardSettings.DEFAULTS.headMargin() }
                : java.util.Arrays.stream(given.split(",")).mapToDouble(v -> Double.parseDouble(v.strip())).toArray();
    }

    private static void plan(Net net, Scene scene, @org.jspecify.annotations.Nullable Lie lie) {
        for (double head : headMargins()) PLAN.add(new Phase(net, scene, true, lie, head));
        // the same without the guard right after, to tell what is not its doing
        PLAN.add(new Phase(net, scene, false, lie, GuardSettings.DEFAULTS.headMargin()));
    }

    private static final List<Phase> PLAN = new ArrayList<>();
    static {
        for (Net n : NETS) for (Scene s : Scene.values())
            if (s.ordinal() <= Scene.CRAWL.ordinal() || n == FAST || n == USUAL || n == WORST) plan(n, s, null);
        for (Lie l : Lie.values()) for (Net n : new Net[] { FAST, USUAL }) plan(n, Scene.ACROSS, l);
        if (!ONLY.isEmpty()) {
            var only = java.util.regex.Pattern.compile(ONLY);
            PLAN.removeIf(f -> !only.matcher((f.guard ? "есть" : "нет") + "|" + f.net.name + "|" + f.scene.name + "|" + (f.lie == null ? "" : f.lie.name)).find());
        }
    }

    private static final SlowWire WIRE = new SlowWire();
    /** who stands in for the agents in the mobs' scenes, along each row */
    private static final String[] KINDS = { "zombie", "skeleton", "creeper", "cow", "pig", "sheep", "spider", "villager", "wolf", "husk" };
    private static boolean beasts;
    private static final List<Mob> crowd = new ArrayList<>();
    private static final Map<Mob, Integer> INDEX = new java.util.IdentityHashMap<>();
    private static final List<Vec3> homes = new ArrayList<>();
    private static final Set<Integer> FIRED = new HashSet<>();
    private static final List<String> LINES = new ArrayList<>();
    private static int at = -1, t, sixth, tried;
    /** of the phase's logged ticks: the longest between two frames and two ticks, ns; the frames */
    private static volatile long frameWas, longestFrame, frames;
    private static long tickWas, longestTick, logBegan;
    /** a frame or a tick this much late, ns: a hitch; the phase's, {from, to} */
    private static final long HITCH = 75_000_000L;
    private static final List<long[]> frameHitches = java.util.Collections.synchronizedList(new ArrayList<>()), tickHitches = java.util.Collections.synchronizedList(new ArrayList<>());
    private static long tickBegan, taken, refused, late, timedOut, held;
    private static int posesBefore;
    private static volatile boolean comparing, again, done;
    private static volatile Throwable broken;

    private HonestStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.framerateLimit().set(120);
        mc.options.enableVsync().set(false);
        mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
        mc.options.pauseOnLostFocus = false;
        // hundreds of shots a second: the sound engine runs out of sounds and logs each it could not play
        mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
        LINES.add("# случаев: " + PLAN.size() + ", защита: " + GuardSettings.DEFAULTS);
        LINES.add("защита\tсвязь\tдвижение\tпуль\tпопаданий клиента\tпопаданий сервера\tсовпало\tдоля\tотказов\tдоля отказов\tпочему"
                + "\tбез отчёта\tдоля\tпоздно\tтиков ожидания\tпоз прислано\tпоз поправлено\tпочему\tзадержка отчёта, мс\tкадров/с\tпауза клиента, мс\tпауза сервера, мс\tгодна"
                + "\tпринято\tпопаданий отправлено\tдошло до сервера\tпуль с ответом\tответ через, мс: половина\tдевять из десяти\tхудший\tсрок, мс"
                + "\tпотеряно\tпотеряно почему\tклиент думал, мс: все\tопоздавшие\tпровод вверх, мс: все\tопоздавшие\tопоздавших при заминке клиента\tсервера\tбез заминки\tпотеряно, но сервер попал сам\tвсего попало\tдоля"
                + "\tпуля ждала за жизнь, тиков: половина\t99 %\t99,9 %\tхудшая\tдольше " + LIFE + "\tдоля\tиз них с отчётами в срок"
                + "\tголов прислано\tиз них сняты\tдоля\tне голова, а засчитана головой\tвсего не голов\tдо головы на сервере, по видам: " + ClientHitsBase.HEADS.bounds() + "\tдопуск головы");
        SlowWire.put(mc.getConnection().getConnection().channel().pipeline(), WIRE);
        if (PLAN.isEmpty()) throw new IllegalStateException("no phase is " + ONLY);
        MinecraftServer server = mc.getSingleplayerServer();
        server.submit(() -> {
            build(server.overworld());
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> tickBegan = System.nanoTime());
            NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post e) -> {
                Integer i = e.getEntity().level().isClientSide() || at < 0 || at >= PLAN.size() ? null : INDEX.get(e.getEntity());
                if (i != null) place(PLAN.get(at).scene, i, crowd.get(i));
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

    // after each phase: a run cut short has said what it had measured
    private static void write() {
        try {
            Files.write(Path.of(FILE), LINES);
            Files.write(Path.of(FILE + ".heads"), OFFS);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "честный клиент: " + e);
        }
    }

    /** the client's frames only wait for the end */
    static void frame() {
        long now = System.nanoTime();
        longestFrame = Math.max(longestFrame, now - frameWas);
        if (now - frameWas > HITCH) frameHitches.add(new long[] { frameWas, now });
        frameWas = now;
        frames++;
        if (!done) return;
        WIRE.ping = WIRE.swing = 0;
        WIRE.halts = false;
        if (broken != null) {
            GunFeel.LOGGER.error("[honest] the stand broke", broken);
            ClientSmoke.check(false, "честный клиент: " + broken);
        }
        write();
        if (SILENT[1] > 0 && SILENT[3] > 0) {
            double with = share(SILENT[0], SILENT[1]), without = share(SILENT[2], SILENT[3]);
            ClientSmoke.check(with <= without + LATER, String.format(Locale.ROOT, "пуль без отчёта в срок: с защитой %.4f, без неё %.4f", with, without));
        }
        ClientSmoke.finish();
    }

    // ---------------------------------------------------------------- the server's ticks

    private static void tick(ServerLevel level) throws Exception {
        if (at < 0 || t > LOG + SHOTS + 60 && !comparing) {
            if (!again && ++at >= PLAN.size()) {
                done = true;
                return;
            }
            again = false;
            t = 0;
            begin(level, PLAN.get(at));
        }
        Phase f = PLAN.get(at);
        if (t > LOG) {
            longestTick = Math.max(longestTick, tickBegan - tickWas);
            if (tickBegan - tickWas > f.net.tick * 1_000_000L + HITCH) tickHitches.add(new long[] { tickWas, tickBegan });
        }
        tickWas = tickBegan;
        if (t >= WARM && t < QUIET) fire(level, f.scene);
        if (t == LOG) log();
        if (t >= LOG && t < LOG + SHOTS) fire(level, f.scene);
        // a second and more after the last: every report is in
        if (t == LOG + SHOTS + 60) {
            comparing = true;
            ServerPlayer p = level.getServer().getPlayerList().getPlayers().getFirst();
            String delay = String.valueOf(ClientHitsBase.SIGHT.delay(p.getId(), -1));
            Minecraft.getInstance().execute(() -> {
                try {
                    compare(f, delay);
                } catch (Throwable x) {
                    broken = x;
                    done = true;
                }
                comparing = false;
            });
        }
        t++;
        long left = f.net.tick * 1_000_000L - (System.nanoTime() - tickBegan);
        // a server at ten ticks is one busy for a tenth of a second in each: its rate itself stays twenty
        if (f.net.tick > 50 && left > 0) Thread.sleep(left / 1_000_000L);
    }

    private static void begin(ServerLevel level, Phase f) throws Exception {
        WIRE.ping = f.net.ping;
        WIRE.swing = f.net.swing;
        WIRE.halts = f.net.halts;
        WIRE.lie = f.lie == null ? null : c -> lied(f.lie, c);
        var d = GuardSettings.DEFAULTS;
        GuardSettings.fix(new GuardSettings(f.guard ? GuardSettings.Mode.ON : GuardSettings.Mode.OFF, d.pathMargin(), d.targetMargin(), f.head, d.maxRewindMs()));
        ServerPlayer p = level.getServer().getPlayerList().getPlayers().getFirst();
        // the game learns a ping in a minute: this player's has long been so
        var latency = ServerCommonPacketListenerImpl.class.getDeclaredField("latency");
        latency.setAccessible(true);
        latency.setInt(p.connection, f.net.ping);
        water(level, f.scene == Scene.WATER);
        // a bullet bounces off a floor it grazes: out of a pit, its eyes by the floor
        double eye = Y + (f.scene == Scene.RICOCHET ? 1.62 - PIT : 1.62);
        p.teleportTo(level, A.x, eye - p.getEyeHeight(), A.z - 10, Set.of(), 0F, 0F, false);
        int now = (int) level.getGameTime();
        crowd(level, f.scene == Scene.BEASTS || f.scene == Scene.HERD);
        if (!beasts) for (Mob m : crowd) {
            boolean crawls = f.scene == Scene.CRAWL;
            byte lean = f.scene == Scene.LEAN ? (byte) 70 : 0;
            m.setData(AiPose.Sync.TYPE, new AiPose(crawls ? AiPose.PRONE : AiPose.STAND, lean, lean, now - 40, AiPose.HOLD, AiPose.NONE, 0, (short) 0, AiPose.FIGHT));
            m.setPose(crawls ? Pose.SWIMMING : Pose.STANDING);
        }
    }

    private static void build(ServerLevel level) {
        var server = level.getServer();
        level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
        level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, server);
        level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, server);
        for (int x = -20; x <= 20; x++) for (int z = -12; z <= 34; z++) {
            boolean wall = z == 34 || x == -20 || x == 20 || z == -12;
            for (int y = -3; y <= 12; y++) set(level, x, y, z, y < 0 ? Blocks.COBBLESTONE.defaultBlockState()
                    : wall && y < 7 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        // the shooter's pit
        for (int x = -1; x <= 1; x++) for (int z = -7; z <= -5; z++) for (int y = -2; y < 0; y++) set(level, x, y, z, Blocks.AIR.defaultBlockState());
        var p = server.getPlayerList().getPlayers().getFirst();
        MobStageCleanup.clear(level, p);
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        crowd(level, false);
    }

    private static void crowd(ServerLevel level, boolean mobs) {
        if (beasts == mobs && !crowd.isEmpty()) return;
        beasts = mobs;
        crowd.forEach(Mob::discard);
        crowd.clear();
        INDEX.clear();
        homes.clear();
        for (int i = 0; i < CROWD; i++) {
            Vec3 h = new Vec3(A.x + (i % 10 - 4.5) * 1.5, Y, A.z + (i / 10) * 1.5);
            Mob m = BlastStand.spawn(level, mobs ? Identifier.withDefaultNamespace(KINDS[i % 10]) : FBI, h, 180F);
            if (!mobs && i % 3 > 0) BotStandHits.wear(m, BotStandHits.LOADOUTS[i % 3]);
            INDEX.put(m, i);
            crowd.add(m);
            homes.add(h);
        }
    }

    private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, Y + y, z), state, Block.UPDATE_CLIENTS);
    }

    /** refused of the hits on ones who teleport: a hit in the middle of a jump is the server's to decide */
    private static final double HOPS = .035;
    /** bullets with no report in time and all, with the guard, then without; more with it by no more than this share */
    private static final long[] SILENT = new long[4];
    private static final double LATER = .01;
    /** the design's limit of a bullet's waiting over its whole life, ticks */
    private static final int LIFE = 30;

    private static boolean wet;

    // a block of water over the floor, from before the pit to the wall
    private static void water(ServerLevel level, boolean on) {
        if (wet == on) return;
        wet = on;
        for (int x = -19; x <= 19; x++) {
            set(level, x, 0, -4, on ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            for (int z = -3; z < 34; z++) set(level, x, 0, z, on ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    // ---------------------------------------------------------------- how they move

    /** where the {@code i}-th is in tick {@code t}, from its home */
    private static Vec3 way(Scene s, int i, int t) {
        // one or three of them are shot at in a tick: so each shot meets another moment of their way
        int phase = t + i * 2;
        return switch (s) {
            // to and fro over 20 ticks each way: a sprint (0.28 a tick), a crawl (0.05)
            case ACROSS, WATER, RICOCHET, BUCKSHOT, PIERCE, THROUGH, HERD -> new Vec3(0.28 * saw(phase), 0, 0);
            case TOWARD -> new Vec3(0, 0, -0.28 * saw(phase));
            case CRAWL -> new Vec3(0.05 * saw(phase), 0, 0);
            case JUMP -> new Vec3(0, BlastStand.JUMP.get(Math.floorMod(phase, BlastStand.JUMP.size()))[0], 0);
            // all together: 0.4 a tick up and down, 0.9 a tick aside
            case LIFT -> new Vec3(0, 4 - 4 * Math.cos(t * 0.1), 0);
            case CAR -> new Vec3(9 * Math.sin(t * 0.1), 0, 0);
            case TELEPORT -> new Vec3(0, 0, Math.floorMod(phase, 60) < 30 ? 0 : 12);
            default -> Vec3.ZERO;
        };
    }

    private static int saw(int phase) {
        int k = Math.floorMod(phase, 40);
        return (k < 20 ? k : 40 - k) - 10;
    }

    private static void place(Scene s, int i, Mob m) {
        Vec3 h = homes.get(i), to = way(s, i, t), step = to.subtract(way(s, i, t - 1));
        m.setPos(h.x + to.x, h.y + to.y, h.z + to.z);
        m.setYRot(180F);
        m.setYBodyRot(180F);
        m.setOnGround(to.y <= 0);
        m.setDeltaMovement(step.lengthSqr() > 9 ? Vec3.ZERO : step);
        // the crowd never dies of the shots (a dead mob's hits the server refuses)
        m.setHealth(m.getMaxHealth());
    }

    // ---------------------------------------------------------------- the shots

    // the head, the body, an arm and a leg, by the names the crowd's models have them under
    private static final String[][] PARTS = { { "head", "real_head" }, { "body", "body1" }, { "right_arm", "right_front_leg", "arms" }, { "left_leg", "left_front_leg" } };

    private static Vec3 centre(List<ModelBox> boxes, String[] names) {
        // not what is drawn over it: wool, a villager's clothes
        for (String name : names) for (ModelBox b : boxes)
            if (b.part().endsWith("/" + name) && !b.part().contains("/draws/")) return BotStandHits.centre(boxes, b.part());
        return null;
    }

    /** three of the crowd a tick (one by buckshot and piercing rounds), each at its head, body, arm and leg, and one past its side, where the shooter will see them */
    private static void fire(ServerLevel level, Scene s) {
        var p = level.getServer().getPlayerList().getPlayers().getFirst();
        Vec3 eye = p.getEyePosition();
        var round = s == Scene.BUCKSHOT ? round(XFactory12ga.g12) : s == Scene.PIERCE ? round(XFactory556mm.r556_ap)
                : s == Scene.THROUGH ? round(XFactory50.bmg50_black) : BotStandHits.carbine();
        // fifteen bullets a tick, or two shells: more than any gun fires, and in flight at once no more than a report's 64.
        // Five that pierce: each hits three or four of the crowd, and thirty had the client at one frame a second
        for (int k = 0; k < (s == Scene.BUCKSHOT || s == Scene.PIERCE || s == Scene.THROUGH ? 1 : 3); k++) {
            int i = sixth++ % CROWD;
            Mob m = crowd.get(i);
            var boxes = ModelHits.worldBoxes(m);
            if (boxes.isEmpty()) continue;
            // a client draws them some two ticks behind what it is told
            Vec3 shift = way(s, i, t - 2).subtract(way(s, i, t));
            for (int j = 0; j <= PARTS.length; j++) {
                Vec3 aim = centre(boxes, PARTS[j == PARTS.length ? 1 : j]);
                if (aim == null) continue;
                if (j == PARTS.length) aim = aim.add(0.75, 0, 0);
                Vec3 d = aim.add(shift).subtract(eye).normalize();
                if (s == Scene.RICOCHET) {
                    // at the floor, as flat as it bounces
                    double down = Math.toRadians(round.config().ricochetAngle * 0.7), flat = Math.sqrt(d.x * d.x + d.z * d.z);
                    d = new Vec3(d.x / flat * Math.cos(down), -Math.sin(down), d.z / flat * Math.cos(down));
                }
                int pellets = s == Scene.BUCKSHOT ? Math.max(1, round.config().projectilesMax) : 1;
                if (pellets > 1 && j > 1) continue;
                for (int n = 0; n < pellets; n++) {
                    var b = new BulletBaseMK4Entity(level, p, round.config(), round.damage(), pellets > 1 ? 0 : -round.config().spread, eye.x, eye.y, eye.z, d.x, d.y, d.z);
                    level.addFreshEntity(b);
                    if (t < LOG) continue;
                    FIRED.add(b.getId());
                    WIRE.fired.put(b.getId(), System.nanoTime());
                    WIRE.from = Math.min(WIRE.from, b.getId());
                }
            }
        }
    }

    // the one five places along in the same row is said to be hit
    private static List<HitReport.Claim> lied(Lie lie, HitReport.Claim c) {
        for (int i = 0; i < CROWD; i++) if (crowd.get(i).getId() == c.entity()) {
            if (lie == Lie.HEAD) return List.of(new HitReport.Claim(c.entity(), c.age(), c.point(), ClientHitRules.HEAD));
            if (lie == Lie.LIFTED) return List.of(new HitReport.Claim(c.entity(), c.age(), c.point().add(0, GuardSettings.DEFAULTS.pathMargin() - 0.01, 0), ClientHitRules.HEAD));
            if (lie == Lie.MANY) return List.of(c, middle(i, 1, c), middle(i, 2, c));
            HitReport.Claim other = middle(i, 5, c);
            return List.of(lie == Lie.TARGET ? new HitReport.Claim(other.entity(), c.age(), c.point(), c.zone()) : other);
        }
        return List.of(c);
    }

    // the one so many places along in the row, hit in its middle
    private static HitReport.Claim middle(int i, int along, HitReport.Claim c) {
        Mob other = crowd.get(i / 10 * 10 + (i + along) % 10);
        Vec3 middle = other.getBoundingBox().getCenter();
        return new HitReport.Claim(other.getId(), c.age(), new Vec3d(middle.x, middle.y, middle.z), c.zone());
    }

    private static BotStandHits.Round round(BulletConfig c) {
        return new BotStandHits.Round(c, 5);
    }

    private static void log() {
        FIRED.clear();
        ClientHitsBase.STAND_LOG.clear();
        ClientHitsBase.WHY.clear();
        ClientHitsBase.STAND_LEFT.clear();
        ClientHitsBase.STAND_WAITED.clear();
        ClientHitsBase.STAND_SELF.clear();
        frameHitches.clear();
        tickHitches.clear();
        PoseCheck.WHY.clear();
        ClientHitsBase.HEADS.clear();
        ClientHitsBase.STAND_OFF.clear();
        ClientHitsBase.standLog = true;
        taken = ClientHitsBase.taken;
        refused = ClientHitsBase.refused;
        late = ClientHitsBase.late;
        timedOut = ClientHitsBase.timedOut;
        held = ClientHitsBase.held;
        posesBefore = WIRE.poses;
        WIRE.count();
        longestTick = longestFrame = frames = 0;
        logBegan = System.nanoTime();
        Minecraft.getInstance().execute(() -> {
            HitReportsBase.STAND_LOG.clear();
            HitReportsBase.standLog = true;
        });
    }

    /** on the client's thread, all the bullets done: its hits against the server's */
    private static void compare(Phase f, String delay) {
        Set<List<Integer>> client = new HashSet<>(), server = new HashSet<>();
        for (int[] h : HitReportsBase.STAND_LOG) if (FIRED.contains(h[0])) client.add(List.of(h[0], h[1], h[2]));
        synchronized (ClientHitsBase.STAND_LOG) {
            for (int[] h : ClientHitsBase.STAND_LOG) if (FIRED.contains(h[0])) server.add(List.of(h[0], h[1], h[2]));
        }
        Set<List<Integer>> both = new HashSet<>(client);
        both.retainAll(server);
        int most = Math.max(client.size(), server.size());
        long no = ClientHitsBase.refused - refused, yes = ClientHitsBase.taken - taken, silent = ClientHitsBase.timedOut - timedOut;
        double same = share(both.size(), most), off = share(no, no + yes), mute = share(silent, FIRED.size());
        int posesWrong = PoseCheck.WHY.values().stream().mapToInt(Integer::intValue).sum();
        long pause = longestFrame / 1_000_000L, tickPause = longestTick / 1_000_000L;
        boolean kept = pause <= PAUSE && tickPause <= f.net.tick + PAUSE;
        offs(f, kept);
        // how long after its shot the server had word of a bullet, and how long the bullet waits for it
        int[] ms = WIRE.answered.values().stream().mapToInt(Integer::intValue).sorted().toArray();
        String answers = ms.length + "\t" + (ms.length == 0 ? "-\t-\t-" : ms[ms.length / 2] + "\t" + ms[ms.length * 9 / 10] + "\t" + ms[ms.length - 1])
                + "\t" + ClientHitRules.patience(f.net.ping) * f.net.tick;
        String row = String.format(Locale.ROOT, "%s\t%s\t%s\t%d\t%d\t%d\t%d\t%.4f\t%d\t%.4f\t%s\t%d\t%.4f\t%d\t%d\t%d\t%d\t%s\t%s\t%.0f\t%d\t%d\t%s\t%d\t%d\t%d\t%s", f.guard ? "есть" : "нет", f.net.name,
                f.lie == null ? f.scene.name : "обман: " + f.lie.name, FIRED.size(),
                client.size(), server.size(), both.size(), same, no, off, new TreeMap<>(ClientHitsBase.WHY), silent, mute, ClientHitsBase.late - late,
                ClientHitsBase.held - held, WIRE.poses - posesBefore, posesWrong, new TreeMap<>(PoseCheck.WHY), delay,
                frames * 1e9 / (System.nanoTime() - logBegan), pause, tickPause, kept ? "да" : "нет", yes, WIRE.hitsSent, WIRE.hitsCame, answers) + lost(client, server) + waits() + heads() + "\t" + f.head;
        LINES.add(row);
        write();
        ClientHitsBase.standLog = HitReportsBase.standLog = false;
        if (!kept && ++tried < TRIES) {
            again = true;
            return;
        }
        tried = 0;
        if (!kept) {
            // says nothing of the guard: no failure of its, the row has it as unfit for whoever counts them
            GunFeel.LOGGER.warn("[honest] unfit {} times, the computer was too slow: {}", TRIES, row.replace('\t', ' '));
            return;
        }
        if (f.lie == Lie.HEAD || f.lie == Lie.LIFTED) {
            int[] n = headCounts();
            // a third of them by the stand: the chest within the margin of the head, where the shots at the rows behind go through
            ClientSmoke.check(n[3] >= 100 && (f.guard ? share(n[2], n[3]) <= .5 : n[2] == n[3]), "нечестный клиент: " + row.replace('\t', ' '));
            return;
        }
        if (f.lie != null) {
            ClientSmoke.check(WIRE.hitsCame >= 100 && (f.guard ? yes == 0 : yes > 0), "нечестный клиент: " + row.replace('\t', ' '));
            return;
        }
        SILENT[f.guard ? 0 : 2] += silent;
        SILENT[f.guard ? 1 : 3] += FIRED.size();
        // of the hits that came in time: how late reports come is the wire's and the computer's, judged against the
        // same without the guard over the whole run (frame)
        long other = client.stream().filter(h -> !server.contains(h) && !"silent".equals(ClientHitsBase.STAND_LEFT.get(h.getFirst()))).count();
        boolean hops = f.scene == Scene.TELEPORT;
        if (f.guard && !hops) {
            int[] n = headCounts();
            double fewer = f.net.ping >= 300 || f.net.halts || f.net.tick > 50 ? .03 : .01;
            ClientSmoke.check(share(n[1], n[0]) <= fewer, "головы честного клиента: " + row.replace('\t', ' '));
        }
        double refusals = hops ? HOPS : f.net.refused, lost = hops ? HOPS : 1 - f.net.same;
        // a wire that saw no report measured nothing
        ClientSmoke.check(WIRE.hitsCame >= 100 && (!f.guard || client.size() >= 100 && off <= refusals && share(other, client.size()) <= lost), "честный клиент: " + row.replace('\t', ' '));
    }

    // the client's hits the server has not, each by what became of its bullet: a check's refusal, no report in time, or none
    // of these: the server's bullet was done before (what its mobs wore, only the server knows). And the late reports'
    // time, the client's and the wire's, against all the reports', and whether the game stood still meanwhile
    private static String lost(Set<List<Integer>> client, Set<List<Integer>> server) {
        Map<String, Integer> why = new TreeMap<>(), landed = new TreeMap<>();
        Set<List<Integer>> alone = new HashSet<>();
        synchronized (ClientHitsBase.STAND_SELF) {
            for (int[] h : ClientHitsBase.STAND_SELF) alone.add(List.of(h[0], h[1]));
        }
        int all = 0, self = 0;
        for (var h : client) if (!server.contains(h)) {
            all++;
            String reason = ClientHitsBase.STAND_LEFT.getOrDefault(h.get(0), "пуля кончилась");
            why.merge(reason, 1, Integer::sum);
            if (alone.contains(List.of(h.get(0), h.get(1)))) {
                self++;
                landed.merge(reason, 1, Integer::sum);
            }
        }
        List<Long> thought = new ArrayList<>(), up = new ArrayList<>(), lateThought = new ArrayList<>(), lateUp = new ArrayList<>();
        int atClient = 0, atServer = 0, neither = 0;
        for (int id : FIRED) {
            Long from = WIRE.fired.get(id);
            var w = WIRE.words.get(id);
            boolean silent = "silent".equals(ClientHitsBase.STAND_LEFT.get(id));
            if (from == null) continue;
            if (w != null) {
                long a = (w.sent() - from) / 1_000_000L, b = (w.came() - w.sent()) / 1_000_000L;
                thought.add(a);
                up.add(b);
                if (silent) {
                    lateThought.add(a);
                    lateUp.add(b);
                }
            }
            if (!silent) continue;
            long to = w == null ? Long.MAX_VALUE : w.came();
            boolean c = stood(frameHitches, from, to), s = stood(tickHitches, from, to);
            if (c) atClient++;
            if (s) atServer++;
            if (!c && !s) neither++;
        }
        return "\t" + all + "\t" + why + "\t" + half(thought) + "\t" + half(lateThought) + "\t" + half(up) + "\t" + half(lateUp) + "\t" + atClient + "\t" + atServer + "\t" + neither + "\t" + landed
                + "\t" + (client.size() - all + self) + "\t" + String.format(Locale.ROOT, "%.4f", share(client.size() - all + self, client.size()));
    }

    // of the hits the server took by the client's word: on the head for the client, of them not for the server; not on the
    // head for the client and counted as one, of all such
    private static int[] headCounts() {
        Map<List<Integer>, Integer> saw = new java.util.HashMap<>();
        for (int[] h : HitReportsBase.STAND_LOG) saw.put(List.of(h[0], h[1]), h[2]);
        int[] n = new int[4];
        synchronized (ClientHitsBase.STAND_LOG) {
            for (int[] h : ClientHitsBase.STAND_LOG) {
                Integer zone = h[2] < 0 || !FIRED.contains(h[0]) ? null : saw.get(List.of(h[0], h[1]));
                if (zone == null) continue;
                boolean head = zone == ClientHitRules.HEAD, counted = h[3] == ClientHitRules.HEAD;
                if (head) n[0]++;
                else n[3]++;
                if (head && !counted) n[1]++;
                if (!head && counted) n[2]++;
            }
        }
        return n;
    }

    /** each hit said to be on the head: the case, its kind, was it on the head for the client, how far from it on the server */
    private static final List<String> OFFS = new ArrayList<>(List.of("связь\tдвижение\tобман\tгодна\tкто\tголова у клиента\tмимо головы на сервере\tдопуск головы"));

    private static void offs(Phase f, boolean kept) {
        Map<List<Integer>, Integer> saw = new java.util.HashMap<>();
        for (int[] h : HitReportsBase.STAND_LOG) saw.put(List.of(h[0], h[1]), h[2]);
        synchronized (ClientHitsBase.STAND_OFF) {
            for (var h : ClientHitsBase.STAND_OFF) {
                Integer zone = FIRED.contains(h.bullet()) ? saw.get(List.of(h.bullet(), h.target())) : null;
                if (zone != null) OFFS.add(String.format(Locale.ROOT, "%s\t%s\t%s\t%s\t%s\t%d\t%.5f\t%s", f.net.name, f.scene.name, f.lie == null ? "" : f.lie.name, kept ? "да" : "нет",
                        h.kind(), zone == ClientHitRules.HEAD ? 1 : 0, h.off(), f.head));
            }
        }
    }

    private static String heads() {
        int[] n = headCounts();
        return String.format(Locale.ROOT, "\t%d\t%d\t%.4f\t%d\t%d\t%s", n[0], n[1], share(n[1], n[0]), n[2], n[3], ClientHitsBase.HEADS);
    }

    // the ticks a bullet waited in all: what a limit on them would cost an honest client
    private static String waits() {
        int[] all = FIRED.stream().mapToInt(id -> ClientHitsBase.STAND_WAITED.getOrDefault(id, 0)).sorted().toArray();
        if (all.length == 0) return "\t-\t-\t-\t-\t0\t0\t0";
        long over = java.util.Arrays.stream(all).filter(w -> w > LIFE).count();
        long inTime = FIRED.stream().filter(id -> ClientHitsBase.STAND_WAITED.getOrDefault(id, 0) > LIFE && !"silent".equals(ClientHitsBase.STAND_LEFT.get(id))).count();
        return String.format(Locale.ROOT, "\t%d\t%d\t%d\t%d\t%d\t%.5f\t%d", all[all.length / 2], all[(int) (all.length * .99)], all[(int) (all.length * .999)], all[all.length - 1],
                over, share(over, all.length), inTime);
    }

    private static boolean stood(List<long[]> hitches, long from, long to) {
        synchronized (hitches) {
            for (long[] h : hitches) if (h[0] < to && h[1] > from) return true;
        }
        return false;
    }

    private static String half(List<Long> ms) {
        java.util.Collections.sort(ms);
        return ms.isEmpty() ? "-" : String.valueOf(ms.get(ms.size() / 2));
    }

    private static double share(long part, long all) {
        return all == 0 ? 0 : part / (double) all;
    }
}
