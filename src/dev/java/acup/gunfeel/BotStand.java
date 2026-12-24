package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.joml.Quaternionf;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.ai.client.BotAnimation;
import acup.gunfeel.ai.client.BotAnimator;
import acup.gunfeel.ai.client.BotClips;
import acup.gunfeel.ai.client.BotMoves;
import acup.gunfeel.ai.client.BotPoser;
import acup.gunfeel.ai.client.LayerSeams;
import acup.gunfeel.ai.client.LayerSeamsBase;
import acup.gunfeel.ai.client.SuitBend;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The AI mob animation stand (-PbotStand, runBenchBots), in numbers:
 * <ol>
 * <li>the hitbox takes the pose: an NTM FBI agent posed standing, leaning either way, crouching, crouching and
 * leaning, firing blind and lying with its gun, at three turns; the server's model boxes (what a bullet is tested
 * against) are read back. A leaned head must sit where AiLeanBase puts the eye (the server's own formula, the
 * one NTM's shot leaves from), a crouch must lower the head as vanilla's does, a blind hold must put the hands over
 * it, lying must keep it low;</li>
 * <li>no jumps on the game's own frames: one agent through a script of changes, its parts' largest turn from one
 * frame to the next;</li>
 * <li>the clips: one agent moved by the stand ahead at a walk, a jog and a sprint, crouched as it stops from a run and
 * up into a run again (the moves from people down into the crouch and up out of it: the head no further from where the
 * crouch has it than 3 cm), back, to each side, crawling, sliding and rolling, then still as it reloads, hit, hit by a
 * blast, killed: the clip each plays (its weight), no jumps on the way; and an agent the game moves at the speeds the
 * mob AI asks for (AiSoldier.WALK, RUN), the speeds the gait's clips are set to;</li>
 * <li>the cost: 100 agents, each always changing pose, the frame time and the server's tick with the player on and
 * off (on, off, off, on).</li>
 * </ol>
 * With the first part, in each pose: a grid of rays over the model the client draws, against what the server takes
 * for a hit (BotStandHits: hits on the model, past it, the zone; the plain box's for the model hitboxes off), and how
 * long the server is left with no pose it can use while the pose changes. After it, before the jumps: a carbine's
 * shots to kill the agent by the part hit, in each of its loadouts, the part's multiplier before the armour and after;
 * in each loadout first the grid over the agent as drawn, its armour too (a shot on a helmet is in the head), and two
 * shots through the helmet alone, half a pixel past the head, as the server and the shooter's client take them.
 * <ol>
 * </ol>
 * In the first part the server sets each pose as the mob AI does (AiPose's attachment, synced to the client, and the
 * game's crouching pose with it); the jumps and the cost give theirs in the stand (BotAnimation.standPose), changing
 * them more often than a sync could.
 */
final class BotStand {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.botStand");
    private static final Identifier FBI = Identifier.fromNamespaceAndPath("hbm", "entity_fbi");
    private static final BlockPos O = new BlockPos(0, 100, 0);
    private static final float[] YAWS = { 0F, 90F, -135F };
    private static final List<String> ROWS = new ArrayList<>();
    private static final long[] TIMES = new long[200_000];

    private record Case(String name, byte stance, int lean, byte arms, boolean lying) {
    }

    private static final Case[] CASES = { new Case("stand", AiPose.STAND, 0, AiPose.HOLD, false),
            new Case("lean_right", AiPose.STAND, 100, AiPose.AIM, false),
            new Case("lean_left", AiPose.STAND, -100, AiPose.AIM, false),
            new Case("crouch", AiPose.CROUCH, 0, AiPose.HOLD, false),
            new Case("crouch_lean_right", AiPose.CROUCH, 100, AiPose.AIM, false),
            new Case("blind", AiPose.CROUCH, 0, AiPose.BLIND, false),
            // down on a knee aiming, and the gun close beside a doorway, standing and crouched
            new Case("kneel_aim", AiPose.CROUCH, 0, AiPose.AIM, false),
            new Case("stack", AiPose.STAND, 0, AiPose.STACK, false),
            new Case("crouch_stack", AiPose.CROUCH, 0, AiPose.STACK, false),
            new Case("prone_gun", AiPose.PRONE, 0, AiPose.HOLD, true) };
    /**
     * the grid's: the hitbox stand's and a forward roll held at a share of its way, percent (AiPose.ROLL over ROLL_HELD
     * ticks, begun that share of them before): the body drawn off the mob's place (the roll recorded from a person goes
     * up to 0.7 blocks behind it) is the one the server's model hits take
     */
    private static final int[] ROLL_HELD_AT = { 25, 50, 75 };
    private static final short ROLL_HELD = 20000;
    private static final Case[] GRID_CASES = gridCases();

    private static Case[] gridCases() {
        Case[] out = Arrays.copyOf(CASES, CASES.length + ROLL_HELD_AT.length);
        for (int i = 0; i < ROLL_HELD_AT.length; i++)
            out[CASES.length + i] = new Case("roll_" + ROLL_HELD_AT[i], AiPose.CROUCH, 0, AiPose.HOLD, false);
        return out;
    }

    /** a held roll's share of its way, percent (ROLL_HELD_AT), or -1 */
    private static int rollHeld(Case c) {
        return c.name().startsWith("roll_") ? Integer.parseInt(c.name().substring(5)) : -1;
    }

    private static int step, caseIndex, yawIndex, phase;
    private static long until, measuring, last;
    private static int samples, frameNo;
    private static volatile Mob one;
    /** the husk of the armour's part (a mob of vanilla's model beside the agent), null out of it */
    private static volatile Mob husk;
    private static final List<Mob> crowd = new ArrayList<>();
    /** the case's pose, from this game tick */
    private static volatile AiPose posed = AiPose.IDLE;
    private static final Map<String, double[]> BASE = new HashMap<>();
    // the jump watch: the parts' turns on the last frame seen, and the largest move between two frames
    private static final float[] seen = new float[30], prev = new float[30];
    private static int seenFrame = -1, prevFrame = -1;
    private static float maxMove, maxMoveAt, maxSpeed, seenTime, t0Age;
    private static int moveFrames;
    private static final double[] MEANS = new double[2];

    private BotStand() {
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static long now() {
        return mc().level.getGameTime();
    }

    static void start() {
        Minecraft mc = mc();
        mc.options.framerateLimit().set(Integer.getInteger("ntmgunfeel.benchFps", 260));
        mc.options.enableVsync().set(false);
        mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
        mc.options.pauseOnLostFocus = false;
        mc.options.fov().set(70);
        ROWS.add("часть\tслучай\tповорот\tголова_вбок_см\tголова_вверх_см\tголова_вперёд_см\tголова_ошибка_см\tверх_бл"
                + "\tвправо_бл\tвлево_бл\tвперёд_бл\tкадров\tFPS\tсредний_мс\tp95_мс\tp99_мс\tтик_сервера_мс\tверх_часть");
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
            level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, server);
            level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, server);
            for (int x = -12; x <= 12; x++) for (int z = -6; z <= 30; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 6; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            var p = server.getPlayerList().getPlayers().getFirst();
            MobStageCleanup.clear(level, p);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(level, 0.5, O.getY() + 0.6, -0.5, Set.of(), 0F, 12F, false);
            one = spawn(level, 0.5, 4.5, 180F);
        }).join();
        BotAnimation.standPose = null;
        BotAnimation.standStill = true;
        step = 0;
        caseIndex = yawIndex = 0;
        until = now() + 40;
        changed();
        if (SUITS) startSuits();
        if (SUIT_HITS) startSuitHits();
        if (BotHandStand.ENABLED) {
            step = 7;
            BotHandStand.start(one);
        }
        if (BotFeelStand.ENABLED) {
            step = 8;
            BotFeelStand.start(one);
        }
        if (BotStrafeStand.ENABLED) {
            step = 10;
            BotStrafeStand.start(one);
        }
    }

    private static Mob spawn(ServerLevel level, double x, double z, float yaw) {
        var created = BuiltInRegistries.ENTITY_TYPE.getValue(FBI).create(level, EntitySpawnReason.COMMAND);
        if (!(created instanceof Mob mob)) throw new IllegalStateException("no FBI agent");
        mob.snapTo(x, O.getY(), z, yaw, 0F);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setNoAi(true);
        mob.setInvulnerable(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        return mob;
    }

    static void frame() {
        frameNo++;
        try {
            switch (step) {
                case 0 -> poses();
                case 1 -> jumps();
                case 2 -> cost();
                case 3 -> damage();
                case 4 -> clips();
                case 5 -> armourPoses();
                case 6 -> suits();
                case 7 -> BotHandStand.frame();
                case 8 -> BotFeelStand.frame();
                case 9 -> suitHits();
                case 10 -> BotStrafeStand.frame();
                default -> {
                }
            }
        } catch (Throwable t) {
            ClientSmoke.check(false, "стенд ботов: " + t);
            write();
            ClientSmoke.finish();
        }
    }

    // ---------------------------------------------------------------- the wait over a change

    /**
     * Server ticks from a change (a stance, a turn, a set worn) to the pose the server should have of it. The wait was
     * 30 ticks of the client's clock, and under load that clock jumps ahead (two loadouts done in one second): the grid
     * found the model not drawn yet, and the server took a pose drawn in the last set as the new one's (it marks a
     * pose with what the mob wears when the pose comes, not when it was drawn), a shot past the helmet then on the head.
     * Now a change waits for the fact: the client has a pose of the mob as it is now (ModelHits checks its gear and
     * size), and the server has one it caught SETTLE of its own ticks after the change or later; and at least
     * SETTLE_FRAMES frames and SETTLE_MIN_NS have gone by.
     */
    static final int SETTLE = 30, SETTLE_FRAMES = 20;
    static final long SETTLE_MIN_NS = 500_000_000L, SETTLE_MAX_NS = 30_000_000_000L;
    private static long changedAt, changedNs, waitedMostNs;
    private static int changedFrames, waits;
    /** a wait ran out (no poses at all, ModelHits off): the rest wait their frames only, not 30 s each */
    private static boolean noPoses;

    /** a change made (the server's side done): its wait from here */
    static void changed() {
        changedAt = mc().getSingleplayerServer().overworld().getGameTime();
        changedNs = System.nanoTime();
        changedFrames = 0;
    }

    /** once a frame while a change waits: true when its pose has come (or after SETTLE_MAX_NS, a FAIL said) */
    static boolean settled() {
        changedFrames++;
        long ns = System.nanoTime() - changedNs;
        if (ns < SETTLE_MIN_NS || changedFrames < SETTLE_FRAMES) return false;
        Mob h = husk;
        String agent = drawn(one), corpse = h == null ? null : drawn(h);
        boolean ready = agent == null && corpse == null;
        if (!ready && !noPoses && ns < SETTLE_MAX_NS) return false;
        if (!ready && !noPoses) {
            noPoses = true;
            ClientSmoke.check(false, String.format(Locale.ROOT, "стенд: поза не пришла за %d с после смены (тик сервера %d): агент %s, кадавр %s;"
                    + " дальше смены ждут только своих кадров", SETTLE_MAX_NS / 1_000_000_000L, changedAt, agent == null ? "есть" : agent,
                    h == null ? "нет" : corpse == null ? "есть" : corpse));
        }
        waits++;
        waitedMostNs = Math.max(waitedMostNs, ns);
        return true;
    }

    /**
     * null: the mob's pose has come on both sides; else what is missing. {@code server}: the server's mob itself (as
     * watchPose has it: the server's entity table is not read from this thread). The stand's mobs have no AI, so no
     * AiLean puts a pose of the server's own for them: what the server holds came from the client.
     */
    private static String drawn(Mob server) {
        var level = mc().getSingleplayerServer().overworld();
        var client = mc().level.getEntity(server.getId());
        if (client == null) return "клиент не видит моба";
        if (!ModelHits.hasPose(client)) return "у клиента нет позы";
        if (!ModelHits.hasPose(server)) return "у сервера нет позы";
        long caught = ModelHits.caught(level, server);
        return caught >= changedAt + SETTLE ? null : "поза сервера с тика " + caught + ", нужна с " + (changedAt + SETTLE);
    }

    // ---------------------------------------------------------------- 1. the hitbox takes the pose

    private static void poses() {
        if (!settled()) {
            if (phase == 1) watchPose();
            return;
        }
        Case c = GRID_CASES[caseIndex];
        float yaw = YAWS[yawIndex];
        if (until > 0 && phase == 1) {
            measure(c, yaw);
            phase = 0;
            if (++caseIndex == GRID_CASES.length) {
                caseIndex = 0;
                if (++yawIndex == YAWS.length) {
                    write();
                    startDamage();
                    return;
                }
            }
            c = GRID_CASES[caseIndex];
            yaw = YAWS[yawIndex];
        }
        // set the case: the mob turned, lying or not, the pose from now (a lean takes 4 ticks, a crouch 4, the arms 4)
        float y = yaw;
        boolean lying = c.lying();
        Case cc = c;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            m.setYRot(y);
            m.setYBodyRot(y);
            m.setYHeadRot(y);
            // as AiSoldier.body: the pose first, then the game's, so the crouching size finds it
            int at = (int) server.overworld().getGameTime(), held = rollHeld(cc);
            m.setData(AiPose.Sync.TYPE, held < 0 ? new AiPose(cc.stance(), (byte) cc.lean(), (byte) 0, at, cc.arms(), AiPose.NONE, 0, (short) 0, AiPose.FIGHT)
                    : new AiPose(cc.stance(), (byte) 0, (byte) 0, at, cc.arms(), AiPose.ROLL, at - ROLL_HELD * held / 100, ROLL_HELD, AiPose.FIGHT));
            m.setPose(lying ? Pose.SWIMMING : cc.stance() == AiPose.CROUCH ? Pose.CROUCHING : Pose.STANDING);
        }).join();
        long t = now();
        until = t + 30;
        changed();
        phase = 1;
        watchFrames = watchGaps = 0;
        watchAge = 0;
        watchFrom = t;
    }

    // H3: from the change on, on each frame, the pose the server keeps for the agent: none it can use (a bullet then
    // takes the plain box), and how old the one it has is
    private static int watchFrames, watchGaps;
    private static long watchAge, watchFrom, watchLastGap;

    private static void watchPose() {
        var level = mc().getSingleplayerServer().overworld();
        watchFrames++;
        if (!ModelHits.hasPose(one)) {
            watchGaps++;
            watchLastGap = now() - watchFrom;
        }
        long caught = ModelHits.caught(level, one);
        if (caught != Long.MIN_VALUE) watchAge = Math.max(watchAge, level.getGameTime() - caught);
    }

    private static void measure(Case c, float yaw) {
        var server = mc().getSingleplayerServer();
        double[][] got = new double[1][];
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            got[0] = numbers(m, ModelHits.worldBoxes(m), yaw);
        }).join();
        double[] n = got[0];
        grid(c, yaw);
        // the pose came to the client by the attachment's sync, and a crouch took a crouching player's size
        var seenBy = mc().level.getEntity(one.getId());
        AiPose synced = seenBy instanceof Mob sm ? AiPose.of(sm) : null;
        ClientSmoke.check(synced != null && synced.stance() == c.stance() && synced.lean() == c.lean()
                && synced.arms() == c.arms(), c.name() + " поворот " + yaw + ": клиент получил позу " + synced);
        if (c.stance() == AiPose.CROUCH && seenBy != null)
            ClientSmoke.check(Math.abs(seenBy.getBbHeight() - AiPose.CROUCH_SIZE.height()) < 1e-4,
                    c.name() + ": рост присевшего " + seenBy.getBbHeight());
        String key = yaw + "/" + c.stance();
        if (n == null) {
            ClientSmoke.check(false, c.name() + " поворот " + yaw + ": у сервера нет позы модели");
            return;
        }
        double err = Double.NaN;
        if (c.lean() == 0 && !c.lying() && c.arms() == AiPose.HOLD && rollHeld(c) < 0) BASE.put(key, n);
        double[] base = BASE.get(key);
        if (c.lean() != 0 && base != null) {
            // where the server's formula puts the upright head's centre with this lean
            Vec3 want = acup.gunfeel.ai.AiLeanBase.leanPoint(base[0], base[1], base[2], c.stance(), c.lean() / 100F, yaw, Vec3::new);
            double r = -want.x * Math.cos(Math.toRadians(yaw)) - want.z * Math.sin(Math.toRadians(yaw));
            double f = -want.x * Math.sin(Math.toRadians(yaw)) + want.z * Math.cos(Math.toRadians(yaw));
            err = Math.sqrt(sq(n[0] - r) + sq(n[1] - want.y) + sq(n[2] - f)) * 100;
            ClientSmoke.check(err < 3, String.format(Locale.ROOT, "%s поворот %.0f: голова там, где глаз сервера: ошибка %.1f см (сдвиг вбок %.0f см)",
                    c.name(), yaw, err, (n[0] - base[0]) * 100));
        }
        if (c.lean() == 0 && !c.lying() && c.arms() != AiPose.HOLD && c.arms() != AiPose.BLIND && base != null) {
            // other arms over the same stance (down on a knee aiming, the gun close beside a doorway): the head where
            // the stance has it
            err = Math.sqrt(sq(n[0] - base[0]) + sq(n[1] - base[1]) + sq(n[2] - base[2])) * 100;
            ClientSmoke.check(err < 3, String.format(Locale.ROOT, "%s поворот %.0f: голова там же, где в стойке с оружием у груди: ошибка %.1f см",
                    c.name(), yaw, err));
        }
        double[] stand = BASE.get(yaw + "/" + AiPose.STAND);
        if (c.name().equals("crouch") && stand != null) {
            double drop = stand[3] - n[3];
            ClientSmoke.check(drop > 0.2 && drop < 0.32, String.format(Locale.ROOT, "присед поворот %.0f: верх ниже на %.3f бл (ванильный присед: голова на 4,2 px)", yaw, drop));
        }
        if (c.name().equals("blind") && base != null)
            // a Minecraft arm reaches 10 px past its shoulder: held straight up from a crouch the hands clear the head
            // by about a pixel (the gun, drawn above them, is no part of the hitbox)
            ClientSmoke.check(n[3] - base[3] > 0.04 && n[1] <= base[1] + 0.01, String.format(Locale.ROOT,
                    "вслепую поворот %.0f: руки выше головы на %.2f бл, голова не выше приседа (%.1f см против %.1f)", yaw, n[3] - base[3], n[1] * 100, base[1] * 100));
        if (c.lying())
            // the arms out along the ground; the height is vanilla's crawl (and the prone render), only written down
            ClientSmoke.check(n[6] > 1.0, String.format(Locale.ROOT, "лёжа поворот %.0f: руки вперёд на %.2f бл; верх %.2f бл (%s)", yaw, n[6], n[3], topPart));
        ROWS.add(String.format(Locale.ROOT, "поза\t%s\t%.0f\t%.1f\t%.1f\t%.1f\t%s\t%.3f\t%.3f\t%.3f\t%.3f\t\t\t\t\t\t\t%s", c.name(), yaw, n[0] * 100,
                n[1] * 100, n[2] * 100, Double.isNaN(err) ? "" : String.format(Locale.ROOT, "%.2f", err), n[3], n[4], n[5], n[6], topPart));
    }

    private static String topPart = "";

    /** the grid of shots over the drawn model, and the server's pose while it changed */
    private static void grid(Case c, float yaw) {
        grid(c.name(), yaw, true);
    }

    /** the grid over the agent as the client draws it (its armour too); {@code watched}: with the H3 line */
    static void grid(String name, float yaw, boolean watched) {
        grid(name, yaw, watched, one, true);
    }

    /**
     * the same over {@code who}; {@code strict}: every zone as drawn (the agent), or the suit's rays alone (the husk:
     * a mob of vanilla's model, as a player's, its zones grown under the armour)
     */
    /** the sets of BotStandHits.LOADOUTS NTM draws by a suit's own model (CMB, Euphemium and Schrabidium are layers) */
    private static final java.util.Set<String> OWN_MODEL = java.util.Set.of("T51", "HEV", "AJR", "NCRPA", "BJ", "RPA", "DNS", "FAU",
            "TRENCH", "STEAM", "ENV", "BISMUTH", "TAURUN", "DIESEL");

    private static void grid(String name, float yaw, boolean watched, Mob who, boolean strict) {
        var seenBy = mc().level.getEntity(who.getId());
        var drawn = seenBy == null ? List.<ModelBox>of() : ModelHits.worldBoxes(seenBy);
        if (drawn.isEmpty()) {
            ClientSmoke.check(false, name + " поворот " + yaw + ": клиент не нарисовал модель");
            return;
        }
        var rays = BotStandHits.grid(drawn, who.getBoundingBox(), yaw);
        var server = mc().getSingleplayerServer();
        BotStandHits.Grid[] got = new BotStandHits.Grid[1];
        server.submit(() -> got[0] = BotStandHits.server((Mob) server.overworld().getEntity(who.getId()), rays)).join();
        var g = got[0];
        // a suit of its own model: every ray on its helmet the head, and the rays on it in the part its piece covers
        // (a mob that is not the bot: its server pose is a step off the drawn one, a ray in 200 on the helmet's edge may miss it)
        if (g.helmets() > 0) ClientSmoke.check(g.helmetsWrong() <= (strict ? 0 : g.helmets() / 200), String.format(Locale.ROOT, "сетка %s поворот %.0f: шлем — голова у сервера, %d лучей из %d",
                name, yaw, g.helmets() - g.helmetsWrong(), g.helmets()));
        // a set NTM draws by its own model must show it (a renamed group or a model not loaded leaves no rays on it)
        if (OWN_MODEL.contains(name.substring(name.lastIndexOf(' ') + 1)))
            ClientSmoke.check(g.suit() > 0, String.format(Locale.ROOT, "сетка %s поворот %.0f: лучи по костюму есть (%d)", name, yaw, g.suit()));
        if (g.suit() > 0) ClientSmoke.check(g.suitWrong() <= g.suit() / 100, String.format(Locale.ROOT, "сетка %s поворот %.0f: костюм, лучей по нему %d, не в той зоне %d (%.2f%%)",
                name, yaw, g.suit(), g.suitWrong(), 100.0 * g.suitWrong() / g.suit()));
        if (g.suit() > 0) ROWS.add(String.format(Locale.ROOT, "костюм\t%s\t%.0f\tлучей %d\tне в той зоне %d\t%.2f%%", name, yaw, g.suit(), g.suitWrong(),
                g.suit() == 0 ? 0 : 100.0 * g.suitWrong() / g.suit()));
        ClientSmoke.check(g.inHit() >= 0.99 && g.outHit() <= 0.01 && (!strict || g.zoneSame() >= 0.99), String.format(Locale.ROOT,
                "сетка %s поворот %.0f: по модели попаданий %.2f%% из %d, мимо модели %.2f%% из %d, та же зона %.2f%% %s;"
                        + " без точных хитбоксов (коробка): %.1f%% и %.1f%%",
                name, yaw, g.inHit() * 100, g.in(), g.outHit() * 100, g.out(), g.zoneSame() * 100, g.wrong(), g.boxIn() * 100, g.boxOut() * 100));
        // H3, written down: after a change of stance the server has no pose it can use until the client's next one
        // comes (a bullet then takes the plain box), and how old the one it has gets
        if (watched) ClientSmoke.check(true, String.format(Locale.ROOT, "%s поворот %.0f (сведения): поза сервера после смены — без годной позы %d кадров из %d"
                + " (последний на тике %d), самая старая %d тиков", name, yaw, watchGaps, watchFrames, watchLastGap, watchAge));
        ROWS.add(String.format(Locale.ROOT, "сетка\t%s\t%.0f\tпо модели %.2f%%\tмимо %.2f%%\tзона %.2f%%\tкоробка %.1f%%/%.1f%%\tбез позы %d/%d\tвозраст %d\t%s",
                name, yaw, g.inHit() * 100, g.outHit() * 100, g.zoneSame() * 100, g.boxIn() * 100, g.boxOut() * 100, watchGaps, watchFrames,
                watchAge, g.wrong()));
    }

    private static double sq(double x) {
        return x * x;
    }

    /**
     * The head box's centre in the mob's frame (right, up, forward; blocks from its feet), then the highest point,
     * the farthest right, the farthest left (as a distance) and the farthest forward of all boxes; null with no pose.
     */
    private static double[] numbers(Mob m, List<ModelBox> boxes, float yaw) {
        if (boxes.isEmpty()) return null;
        double a = Math.toRadians(yaw), cos = Math.cos(a), sin = Math.sin(a);
        Vec3 o = m.position();
        double[] head = null;
        double top = -9, right = -9, left = -9, fwd = -9;
        for (ModelBox b : boxes) {
            for (int i = 0; i < 8; i++) {
                double u = (i & 1), v = (i >> 1) & 1, w = (i >> 2) & 1;
                double x = b.x() + u * b.ux() + v * b.vx() + w * b.wx() - o.x, y = b.y() + u * b.uy() + v * b.vy() + w * b.wy() - o.y,
                        z = b.z() + u * b.uz() + v * b.vz() + w * b.wz() - o.z;
                double r = -x * cos - z * sin, f = -x * sin + z * cos;
                if (y > top) topPart = b.part();
                top = Math.max(top, y);
                right = Math.max(right, r);
                left = Math.max(left, -r);
                fwd = Math.max(fwd, f);
            }
            String part = b.part();
            if (head == null && (part.equals("head") || part.endsWith("/head") || part.endsWith(".head"))) {
                double x = b.x() + (b.ux() + b.vx() + b.wx()) / 2 - o.x, y = b.y() + (b.uy() + b.vy() + b.wy()) / 2 - o.y,
                        z = b.z() + (b.uz() + b.vz() + b.wz()) / 2 - o.z;
                head = new double[] { -x * cos - z * sin, y, -x * sin + z * cos };
            }
        }
        if (head == null) {
            StringBuilder names = new StringBuilder();
            for (ModelBox b : boxes) names.append(b.part()).append(' ');
            throw new IllegalStateException("нет коробки головы: " + names);
        }
        return new double[] { head[0], head[1], head[2], top, right, left, fwd };
    }

    // ---------------------------------------------------------------- the carbine's shots to kill

    private static int loadout;
    private static double agentHealth;

    private static void startDamage() {
        step = 3;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            m.setYRot(180F);
            m.setYBodyRot(180F);
            m.setYHeadRot(180F);
            m.setData(AiPose.Sync.TYPE, AiPose.IDLE);
            m.setPose(Pose.STANDING);
            agentHealth = BotStandHits.maxHealth(m);
            m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
            m.setInvulnerable(false);
            BotStandHits.wear(m, BotStandHits.LOADOUTS[0]);
            // a husk beside it in the same loadout: a mob of vanilla's model (a player's), the suit's zones off the bots' path
            var h = net.minecraft.world.entity.EntityTypes.HUSK.create(server.overworld(), EntitySpawnReason.COMMAND);
            h.snapTo(3.5, O.getY(), 4.5, 180F, 0F);
            h.setYBodyRot(180F);
            h.setYHeadRot(180F);
            h.setNoAi(true);
            h.setInvulnerable(true);
            h.setSilent(true);
            h.setPersistenceRequired();
            server.overworld().addFreshEntity(h);
            BotStandHits.wear(h, BotStandHits.LOADOUTS[0]);
            husk = h;
        }).join();
        loadout = 0;
        changed();
        ROWS.add("урон\tнабор\tпорядок\tчасть\tзона\tурон_выстрела\tвыстрелов_до_смерти\tDT/DR\tброня\tкарабин");
    }

    private static void damage() {
        if (!settled()) return;
        var server = mc().getSingleplayerServer();
        var l = BotStandHits.LOADOUTS[loadout];
        armour(l);
        // the agent in this loadout as the player sees it: the armour drawn (compared by its pixels after the stand)
        int shotIndex = loadout;
        net.minecraft.client.Screenshot.takeScreenshot(mc().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path f = Path.of(System.getProperty("ntmgunfeel.botStandFile"));
                image.writeToFile(f.resolveSibling(f.getFileName().toString().replace(".tsv", "") + "-armour-" + shotIndex + ".png"));
            } catch (java.io.IOException e) {
                ClientSmoke.check(false, "снимок брони: " + e);
            }
        });
        server.submit(() -> {
            ServerLevel level = server.overworld();
            Mob m = (Mob) level.getEntity(one.getId());
            var round = BotStandHits.carbine();
            var boxes = ModelHits.worldBoxes(m);
            String dtdr = BotStandHits.dtdr(m, round);
            String carbine = String.format(Locale.ROOT, "%.1f (DT-%.1f, DR-%.0f%%)", round.damage(), round.config().armorThresholdNegation,
                    round.config().armorPiercingPercent * 100);
            String armor = m.getArmorValue() + "/" + String.format(Locale.ROOT, "%.1f",
                    m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS));
            for (boolean before : new boolean[] { true, false }) {
                HeadDamage.standBeforeArmor = before;
                float body = 0F;
                try {
                    for (String[] part : BotStandHits.PARTS) {
                        Vec3 at = BotStandHits.centre(boxes, part[1]);
                        if (at == null) {
                            ClientSmoke.check(false, "урон: у сервера нет части " + part[1]);
                            continue;
                        }
                        String zone = ModelHits.head(m, at).head() ? "голова" : ModelHits.limb(m, at) ? "конечность" : "тело";
                        float hit = (BotStandHits.shot(level, m, round, at) + BotStandHits.shot(level, m, round, at)) / 2;
                        if (part[1].equals("root/body")) body = hit;
                        int kill = hit <= 0 ? -1 : (int) Math.ceil(agentHealth / hit - 1e-4);
                        String order = before ? "до брони" : "после брони";
                        ROWS.add(String.format(Locale.ROOT, "урон\t%s\t%s\t%s\t%s\t%.2f\t%s\t%s\t%s\t%s", l.name(), order, part[0], zone, hit,
                                kill < 0 ? "∞" : String.valueOf(kill), dtdr, armor, carbine));
                        ClientSmoke.check(true, String.format(Locale.ROOT, "урон %s, %s, %s (%s): %.2f за выстрел, до смерти %s (здоровье %.0f)", l.name(),
                                order, part[0], zone, hit, kill < 0 ? "∞" : String.valueOf(kill), agentHealth));
                        if (!before && !part[1].equals("root/body")) {
                            double want = body * (zone.equals("голова") ? 1.75 : zone.equals("конечность") ? 0.5 : 1);
                            ClientSmoke.check(Math.abs(hit - want) < 0.02, String.format(Locale.ROOT,
                                    "урон %s после брони: %s = тело × множитель: %.2f против %.2f", l.name(), part[0], hit, want));
                        }
                    }
                } finally {
                    HeadDamage.standBeforeArmor = false;
                }
            }
            ClientSmoke.check(true, "урон " + l.name() + ": DT/DR " + dtdr + ", ванильная броня/прочность " + armor + ", карабин " + carbine);
            m.setHealth(1000);
            if (loadout + 1 < BotStandHits.LOADOUTS.length) {
                BotStandHits.wear(m, BotStandHits.LOADOUTS[loadout + 1]);
                if (husk != null) BotStandHits.wear(husk, BotStandHits.LOADOUTS[loadout + 1]);
            } else {
                if (husk != null) husk.discard();
                husk = null;
                BotStandHits.wear(m, BotStandHits.LOADOUTS[0]);
                m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(agentHealth);
                m.setHealth((float) agentHealth);
                m.setInvulnerable(true);
            }
        }).join();
        write();
        if (++loadout < BotStandHits.LOADOUTS.length) {
            changed();
            return;
        }
        ClientSmoke.check(true, String.format(Locale.ROOT, "ожидание позы после смены, позы и урон (сведения): смен %d, дольше всех %.1f с",
                waits, waitedMostNs / 1e9));
        startArmourPoses();
    }

    // ---------------------------------------------------------------- the armour in every pose

    /**
     * The sets worn through every pose: layers (vanilla's model cut as the body: NTM's steel, titanium and CMB, vanilla's
     * iron and diamond) and HEV (a suit's own model)
     */
    private static final BotStandHits.Loadout[] POSED = { BotStandHits.STEEL, BotStandHits.TITANIUM, BotStandHits.CMB_LAYER,
            BotStandHits.IRON, BotStandHits.DIAMOND, BotStandHits.LOADOUTS[4] };
    /** the poses worn through: the hitbox stand's, and a reload and a throw (their clips, measured on every frame) */
    private static final Case[] POSED_CASES = posedCases();
    private static int posedSet, posedCase;
    /** the case's layer measure: the most loose and corner texels on a frame (LayerSeams) */
    private static int posedLoose, posedCorner;
    /** the set's most corner texels over its poses: none at all, the measure saw no bent layer */
    private static int setCorner;

    private static Case[] posedCases() {
        Case[] out = Arrays.copyOf(CASES, CASES.length + 2);
        out[CASES.length] = new Case("reload", AiPose.STAND, 0, AiPose.HOLD, false);
        out[CASES.length + 1] = new Case("throw", AiPose.STAND, 0, AiPose.HOLD, false);
        return out;
    }

    /** the case's action and how long it plays, ticks: a reload's and a throw's clips over the case's wait */
    private static byte posedAction(Case c) {
        return c.name().equals("reload") ? AiPose.RELOAD : c.name().equals("throw") ? AiPose.THROW : AiPose.NONE;
    }

    // ---------------------------------------------------------------- a layer on the bent limbs

    /** the bots' armour models (the FBI agent's renderer's layer), as last posed */
    private static net.minecraft.client.renderer.entity.ArmorModelSet<?> botArmour;
    private static final Map<Identifier, LayerSeamsBase.Alpha> ALPHAS = new HashMap<>();

    private static net.minecraft.client.renderer.entity.ArmorModelSet<?> botArmour(net.minecraft.world.entity.Entity agent) throws ReflectiveOperationException {
        if (botArmour != null) return botArmour;
        var renderer = mc().getEntityRenderDispatcher().getRenderer(agent);
        for (var layer : ((acup.gunfeel.mixin.mc.LivingEntityRendererAccess) renderer).gunfeel$layers())
            if (layer instanceof net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<?, ?, ?> armour) {
                var f = net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer.class.getDeclaredField("modelSet");
                f.setAccessible(true);
                return botArmour = (net.minecraft.client.renderer.entity.ArmorModelSet<?>) f.get(armour);
            }
        throw new IllegalStateException("у агента нет слоя брони");
    }

    /** a layer texture's opacity, read once */
    private static LayerSeamsBase.Alpha alpha(Identifier texture) {
        return ALPHAS.computeIfAbsent(texture, t -> {
            try (var in = mc().getResourceManager().open(t); var image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
                int w = image.getWidth(), h = image.getHeight();
                boolean[] opaque = new boolean[w * h];
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) opaque[y * w + x] = image.getPixel(x, y) >>> 24 != 0;
                return (x, y) -> x >= 0 && y >= 0 && x < w && y < h && opaque[y * w + x];
            } catch (java.io.IOException e) {
                throw new IllegalStateException("нет текстуры " + t, e);
            }
        });
    }

    /**
     * The layer's loose and corner texels on the agent's bent limbs as its armour models are posed now (LayerSeams):
     * the chest piece and the boots with the set's outer texture, the leggings with its inner one
     */
    private static LayerSeamsBase.Count layerSeams(net.minecraft.world.entity.Entity agent, Identifier asset) throws ReflectiveOperationException {
        var set = botArmour(agent);
        String ns = asset.getNamespace(), path = asset.getPath();
        var outer = alpha(Identifier.fromNamespaceAndPath(ns, "textures/entity/equipment/humanoid/" + path + ".png"));
        var inner = alpha(Identifier.fromNamespaceAndPath(ns, "textures/entity/equipment/humanoid_leggings/" + path + ".png"));
        int loose = 0, corner = 0;
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[] { net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.LEGS }) {
            var model = (net.minecraft.client.model.Model<?>) set.get(slot);
            var c = LayerSeams.measure(model.root(), ModelPoseCapture.ACCESS, slot == net.minecraft.world.entity.EquipmentSlot.LEGS ? inner : outer);
            loose += c.loose();
            corner += c.corner();
        }
        return new LayerSeamsBase.Count(loose, corner);
    }

    private static void startArmourPoses() {
        step = 5;
        posedSet = posedCase = 0;
        setArmourPose();
    }

    /** the agent in the set and the case's pose, turned 180 */
    private static void setArmourPose() {
        var l = POSED[posedSet];
        Case cc = POSED_CASES[posedCase];
        byte action = posedAction(cc);
        posedLoose = posedCorner = 0;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            if (posedCase == 0) BotStandHits.wear(m, l);
            m.setYRot(180F);
            m.setYBodyRot(180F);
            m.setYHeadRot(180F);
            int at = (int) server.overworld().getGameTime();
            m.setData(AiPose.Sync.TYPE, new AiPose(cc.stance(), (byte) cc.lean(), (byte) 0, at, cc.arms(), action, action == AiPose.NONE ? 0 : at + 2,
                    (short) (action == AiPose.NONE ? 0 : 26), AiPose.FIGHT));
            m.setPose(cc.lying() ? Pose.SWIMMING : cc.stance() == AiPose.CROUCH ? Pose.CROUCHING : Pose.STANDING);
        }).join();
        changed();
    }

    /**
     * Each piece of armour as the client draws it against the part under it, in every pose: a layer's piece over its
     * part (posed as it, its centre within a pixel), none drawn over no part; a suit's boots on the feet.
     */
    private static void armourPoses() {
        var l = POSED[posedSet];
        Case c = POSED_CASES[posedCase];
        var seenBy = mc().level.getEntity(one.getId());
        Identifier asset = BotStandHits.layerAsset(l);
        // a layer on the bent limbs, on every frame once the pose has come (an action's clip plays over the wait): the
        // client has drawn the mob as it is now, its armour models posed by it (not by the last case or set)
        if (asset != null && seenBy != null && changedFrames >= SETTLE_FRAMES && ModelHits.hasPose(seenBy)) {
            try {
                var seams = layerSeams(seenBy, asset);
                posedLoose = Math.max(posedLoose, seams.loose());
                posedCorner = Math.max(posedCorner, seams.corner());
            } catch (ReflectiveOperationException e) {
                ClientSmoke.check(false, "слой брони в позе: " + e);
            }
        }
        if (!settled()) return;
        if (seenBy == null) ClientSmoke.check(false, "броня в позе " + l.name() + " " + c.name() + ": клиент не видит агента");
        else {
            if (asset != null) {
                ROWS.add(String.format(Locale.ROOT, "слой на сгибе\t%s\t%s\tоторванных %d\tв углу %d", l.name(), c.name(), posedLoose, posedCorner));
                ClientSmoke.check(posedLoose == 0, String.format(Locale.ROOT,
                        "слой %s в позе %s: оторванных кусков верха на предплечье и голени %d текселей (в углу сгиба %d)", l.name(), c.name(),
                        posedLoose, posedCorner));
            }
            var boxes = ModelHits.worldBoxes(seenBy);
            var fit = BotStandHits.layerFit(boxes);
            ROWS.add(String.format(Locale.ROOT, "броня в позе\t%s\t%s\tкусков %d\tбез части %d\tцентр %.2f px\tугол %.2f°\t%s", l.name(), c.name(),
                    fit.pieces(), fit.orphans().size(), fit.worstPx(), fit.worstDeg(), fit.worst()));
            if (asset != null) {
                ClientSmoke.check(fit.pieces() > 0 && fit.orphans().isEmpty() && fit.worstPx() <= 1.0 && fit.worstDeg() <= 1.0,
                        String.format(Locale.ROOT, "броня %s в позе %s: кусков слоя %d, без части под ним %s, дальше всех %.2f px, %.2f° (%s)",
                                l.name(), c.name(), fit.pieces(), fit.orphans(), fit.worstPx(), fit.worstDeg(), fit.worst()));
            } else {
                var spans = BotStandHits.spans(boxes, seenBy.getY());
                double lift = BotStandHits.bootLift(spans);
                ROWS.add("высоты в позе\t" + l.name() + "\t" + c.name() + "\t" + spans);
                // lying, the feet are not the lowest of the leg: the stand pose only
                ClientSmoke.check(!c.name().equals("stand") || Math.abs(lift) <= 1.5, String.format(Locale.ROOT,
                        "броня %s в позе %s: ботинки ниже голени на %.2f px", l.name(), c.name(), -lift));
            }
        }
        if (asset != null) setCorner = Math.max(setCorner, posedCorner);
        if (++posedCase == POSED_CASES.length) {
            if (asset != null) ClientSmoke.check(setCorner > 0, "слой " + l.name() + ": мера видит согнутый слой (угол сгиба закрыт штаниной в какой-то позе: "
                    + setCorner + " текселей)");
            setCorner = 0;
            posedCase = 0;
            if (++posedSet == POSED.length) {
                var server = mc().getSingleplayerServer();
                server.submit(() -> BotStandHits.wear((Mob) server.overworld().getEntity(one.getId()), BotStandHits.LOADOUTS[0])).join();
                write();
                startJumps();
                return;
            }
        }
        setArmourPose();
    }

    /**
     * The agent in this loadout: the grid over it as the client draws it, the armour too (a shot on a piece of armour
     * is in the part under it); the sizes of the parts and of what is drawn over them; two shots through the helmet
     * alone, half a pixel past the head, as the server and the shooter's client take them.
     */
    private static void armour(BotStandHits.Loadout l) {
        grid("броня " + l.name(), 180F, false);
        if (husk != null) grid("кадавр " + l.name(), 180F, false, husk, false);
        var server = mc().getSingleplayerServer();
        List<BotStandHits.Edge> edges = new ArrayList<>();
        String[][] zones = new String[2][];
        boolean[] suitHelmet = {false};
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            var boxes = ModelHits.worldBoxes(m);
            for (var b : boxes) if (ModelHitZones.suitSlot(b.part()) == 0) suitHelmet[0] = true;
            var sizes = BotStandHits.sizes(boxes, 180F);
            ClientSmoke.check(true, "броня " + l.name() + " (сведения), px поперёк×вверх×вдоль: " + sizes);
            ROWS.add("размеры\t" + l.name() + "\t" + sizes);
            var fit = BotStandHits.fit(boxes);
            if (!fit.isEmpty()) {
                ClientSmoke.check(true, "броня " + l.name() + " (сведения), броня против части: " + fit);
                ROWS.add("посадка\t" + l.name() + "\t" + fit);
            }
            edges.addAll(BotStandHits.helmetEdges(boxes, 180F));
            for (int i = 0; i < edges.size(); i++) zones[i] = edgeZone(m, edges.get(i));
            serverBoxes.set(boxes);
        }).join();
        var seenBy = mc().level.getEntity(one.getId());
        // the client's pose against the server's at the helmet's shots: whether it has one, the part furthest apart
        if (seenBy != null) {
            String apart = BotStandHits.apart(ModelHits.worldBoxes(seenBy), serverBoxes.get());
            ClientSmoke.check(true, "шлем " + l.name() + " (сведения): поза клиента " + (ModelHits.hasPose(seenBy) ? "есть" : "нет") + ", против сервера " + apart);
            ROWS.add("поза шлема\t" + l.name() + "\t" + (ModelHits.hasPose(seenBy) ? "есть" : "нет") + "\t" + apart);
            // a suit of its own model sits on the body as drawn: its boots on the feet, not on the knees
            var spans = BotStandHits.spans(ModelHits.worldBoxes(seenBy), seenBy.getY());
            ROWS.add("высоты\t" + l.name() + "\t" + spans);
            double lift = BotStandHits.bootLift(spans);
            if (OWN_MODEL.contains(l.name()) && !Double.isNaN(lift))
                ClientSmoke.check(Math.abs(lift) <= 1.5, String.format(Locale.ROOT, "броня %s: ботинки костюма над стопой %.2f px; высоты, px над ногами: %s", l.name(), lift, spans));
            else ClientSmoke.check(true, "броня " + l.name() + " (сведения): высоты, px над ногами: " + spans);
        }
        for (int i = 0; i < edges.size(); i++) {
            var e = edges.get(i);
            String[] client = seenBy == null ? new String[] { "нет моба", "" } : edgeZone(seenBy, e), at = zones[i];
            // a helmet: the head; nothing worn: past the head; a glass block: written down
            // a layer's helmet: half a pixel past the head is on it; a suit's own (T-51's stands lower) may pass it by:
            // the server as the client there
            boolean helmet = l.head() != null && !l.head().getPath().equals("glass") && !suitHelmet[0];
            boolean ok = client[0].equals(at[0]) && (helmet ? at[0].equals("head") : l.head() == null ? at[0].equals("мимо") : true);
            ClientSmoke.check(ok, String.format(Locale.ROOT, "шлем %s, выстрел %s: сервер %s%s, клиент %s%s", l.name(), e.name(), at[0], at[1],
                    client[0], client[1]));
            ROWS.add(String.format(Locale.ROOT, "шлем\t%s\t%s\tсервер %s%s\tклиент %s%s", l.name(), e.name(), at[0], at[1], client[0], client[1]));
        }
    }

    private static final java.util.concurrent.atomic.AtomicReference<List<ModelBox>> serverBoxes = new java.util.concurrent.atomic.AtomicReference<>(List.of());

    /** where a shot along {@code e} hits the mob, and the part it takes: head, limb, body or past ("мимо") */
    private static String[] edgeZone(net.minecraft.world.entity.Entity m, BotStandHits.Edge e) {
        AABB model = m.getBoundingBox(), box = new AABB(model.minX, model.minY, model.minZ, model.maxX, model.maxY, model.maxZ);
        var hit = ModelHits.clip(m, e.from(), e.to(), box);
        if (hit.isEmpty()) return new String[] { "мимо", "" };
        Vec3 p = hit.get();
        return new String[] { ModelHits.head(m, p).head() ? "head" : ModelHits.limb(m, p) ? "limb" : "body",
                String.format(Locale.ROOT, " (%.3f %.3f %.3f)", p.x, p.y, p.z) };
    }

    // ---------------------------------------------------------------- 2. no jumps on the game's frames

    private static long t0;

    private static void startJumps() {
        step = 1;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            m.setYRot(180F);
            m.setYBodyRot(180F);
            m.setYHeadRot(180F);
            m.setData(AiPose.Sync.TYPE, AiPose.IDLE);
            m.setPose(Pose.STANDING);
        }).join();
        t0 = now() + 10;
        posed = AiPose.IDLE;
        BotAnimation.standPose = m -> m == one || one != null && m.getId() == one.getId() ? posed : AiPose.IDLE;
        int id = one.getId();
        BotAnimation.standStill = false;
        // setupAnim runs more than once a frame (the render, the hit capture, the armour), not always on the newest
        // state: each pose is kept by its own time, and the move counted against the time between two poses
        BotAnimation.standWatch = (f, parts) -> {
            if (f.entity() != id || now() < t0) return;
            float time = f.idleSec() * 20F;
            if (seenFrame >= 0 && time <= seenTime + 1e-4F) return;
            store(parts);
            if (seenFrame >= 0) {
                float m = move(prev, seen), speed = m / (time - seenTime);
                moveFrames++;
                maxMove = Math.max(maxMove, m);
                if (speed > maxSpeed) {
                    maxSpeed = speed;
                    maxMoveAt = time - t0Age;
                    maxWhat = what(f);
                }
            } else t0Age = time;
            System.arraycopy(seen, 0, prev, 0, seen.length);
            seenFrame = 1;
            seenTime = time;
        };
        measuring = 0;
        until = 0;
    }

    private static void store(BotPoser.Parts p) {
        ModelPart[] all = { p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg(), p.rightForearm(),
                p.leftForearm(), p.rightShin(), p.leftShin() };
        for (int i = 0; i < all.length; i++) {
            if (all[i] == null) throw new IllegalStateException("the bot's model has no forearm or shin");
            seen[i * 3] = all[i].xRot;
            seen[i * 3 + 1] = all[i].yRot;
            seen[i * 3 + 2] = all[i].zRot;
        }
    }

    private static final String[] PART_NAMES = { "голова", "тело", "правая рука", "левая рука", "правая нога", "левая нога",
            "правое предплечье", "левое предплечье", "правая голень", "левая голень" };
    /** the part move() last found turning the most */
    private static int movePart;
    /** the part, and the frame, of the fastest change so far */
    private static String maxWhat = "";

    private static float move(float[] a, float[] b) {
        float m = 0F;
        Quaternionf qa = new Quaternionf(), qb = new Quaternionf();
        for (int i = 0; i < a.length / 3; i++) {
            qa.rotationZYX(a[i * 3 + 2], a[i * 3 + 1], a[i * 3]);
            qb.rotationZYX(b[i * 3 + 2], b[i * 3 + 1], b[i * 3]);
            float d = 2F * (float) Math.acos(Math.min(1F, Math.abs(qa.dot(qb))));
            if (d > m) {
                m = d;
                movePart = i;
            }
        }
        return m;
    }

    private static String what(acup.gunfeel.ai.client.BotAnimator.Frame f) {
        StringBuilder sb = new StringBuilder(PART_NAMES[movePart]);
        int i = movePart * 3;
        sb.append(String.format(Locale.ROOT, " (%.2f %.2f %.2f → %.2f %.2f %.2f)", prev[i], prev[i + 1], prev[i + 2], seen[i], seen[i + 1], seen[i + 2]));
        sb.append(String.format(Locale.ROOT, "; присед %.2f, скорость %.3f, смерть %.3f с", f.crouch(), f.speed(), f.deathSec()));
        if (f.act() != null) sb.append(String.format(Locale.ROOT, ", действие %d u %.2f w %.2f", f.act().kind(), f.act().u(), f.act().w()));
        for (var a : f.fading()) sb.append(String.format(Locale.ROOT, ", гаснет %d w %.2f", a.kind(), a.w()));
        for (var h : f.hits()) sb.append(String.format(Locale.ROOT, ", удар %s %.2f с w %.2f", h.clip(), h.sec(), h.w()));
        sb.append(", руки");
        for (float a : f.arms()) sb.append(String.format(Locale.ROOT, " %.2f", a));
        return sb.toString();
    }

    private static void jumps() {
        long t = now() - t0;
        if (t < 0) return;
        if (measuring == 0) measuring = System.nanoTime();
        // the same script as BotPoserTest, on the game's own frames: changes halfway through others
        int base = (int) t0;
        AiPose p;
        if (t < 10) p = pose(AiPose.STAND, 0, 0, 0, AiPose.HOLD, AiPose.NONE, 0, 0);
        else if (t < 11) p = pose(AiPose.CROUCH, 0, 0, 0, AiPose.AIM, AiPose.NONE, 0, 0);
        else if (t < 20) p = pose(AiPose.STAND, 100, 0, base + 11, AiPose.BLIND, AiPose.NONE, 0, 0);
        else if (t < 21) p = pose(AiPose.STAND, -100, 100, base + 20, AiPose.AIM, AiPose.RELOAD, base + 20, 30);
        else if (t < 40) p = pose(AiPose.CROUCH, -100, 100, base + 20, AiPose.HOLD, AiPose.RELOAD, base + 20, 30);
        else if (t < 50) p = pose(AiPose.CROUCH, 0, -100, base + 40, AiPose.HOLD, AiPose.SIGNAL_POINT, base + 40, 20);
        else if (t < 70) p = pose(AiPose.STAND, 0, 0, base + 40, AiPose.AIM, AiPose.SHOT, base + 50, 0);
        else p = pose(AiPose.STAND, 0, 0, base + 40, AiPose.NO_GUN, AiPose.SIGNAL_HALT, base + 70, 20);
        posed = p;
        if (t < 95) return;
        BotAnimation.standWatch = null;
        double seconds = (System.nanoTime() - measuring) / 1e9;
        // the fastest change of the script, the arms from over the head to the hip in 4 ticks eased in, is about
        // 1 rad a tick; a jump is a turn in no time
        ClientSmoke.check(moveFrames > 60 && maxSpeed < 2F, String.format(Locale.ROOT,
                "переходы на кадрах игры: самая быстрая часть %.2f рад/тик (тик %.1f сценария: %s), самый большой шаг %.3f рад, поз %d, %.0f в секунду",
                maxSpeed, maxMoveAt, maxWhat, maxMove, moveFrames, moveFrames / seconds));
        ROWS.add(String.format(Locale.ROOT, "переходы\tсценарий\t\t\t\t\t%.4f рад/тик\t\t\t\t\t%d\t%.1f", maxSpeed, moveFrames, moveFrames / seconds));
        write();
        startClips();
    }

    private static AiPose pose(byte stance, int lean, int prevLean, int leanTick, byte arms, byte action, int actionTick,
            int actionTicks) {
        return new AiPose(stance, (byte) lean, (byte) prevLean, leanTick, arms, action, actionTick, (short) actionTicks, AiPose.FIGHT);
    }

    // ---------------------------------------------------------------- 2b. the clips on the move, a hit, death

    /** one stretch of the clips' script: from this tick on, moving so far a tick (forward, to the right) */
    private record Leg(String name, int from, double ahead, double right, String want) {
        /** lying, at the AI's crawl (AiProne.CRAWL_SPEED of its walk): the crawl (BotPoser.crawl), not a clip */
        static final String CRAWL = "ползок";
        /** a run, crouched as it stops (LOW_STEPS): a down (BotMoves.downs) */
        static final String DOWN = "спуск";
        /** crouched still, up and off into a run: an up (BotMoves.up) */
        static final String UP = "подъём";
    }

    /** facing -X: ahead is -X, its right -Z */
    /** the walk and the run at the speeds the stand's agent goes at as the mob AI tells it (0.194, 0.327 blocks a tick) */
    private static final Leg[] LEGS = { new Leg("стоит", 0, 0, 0, null), new Leg("шаг", 20, 0.19, 0, BotClips.WALK),
            new Leg("трусца", 45, 0.27, 0, BotClips.JOG), new Leg("бег", 70, 0.33, 0, BotClips.SPRINT),
            new Leg("присед с бега", 95, 0, 0, Leg.DOWN), new Leg("из приседа в бег", 120, 0, 0, Leg.UP),
            new Leg("назад", 145, -0.10, 0, BotClips.BACK), new Leg("влево", 175, 0, -0.10, BotClips.STRAFE_LEFT),
            new Leg("вправо", 205, 0, 0.10, BotClips.STRAFE_RIGHT), new Leg("ползком", 235, 0.057, 0, Leg.CRAWL),
            new Leg("подкат", 265, 0.2, 0, BotClips.SLIDE), new Leg("кувырок", 290, 0.16, 0, BotClips.ROLL_PERSON),
            new Leg("стоит, перезарядка", 315, 0, 0, null) };
    private static final int CLIPS_CRAWL = 235, CLIPS_UP = 265, CLIPS_SLIDE = 267, CLIPS_ROLL = 292;
    private static final int CLIPS_RELOAD = 335, CLIPS_HIT = 380, CLIPS_KNOCK = 405, CLIPS_DEATH = 430, CLIPS_END = 470;
    /**
     * from the run into the crouch and up again (the down's and the up's stretches, from 95): as the mob AI goes into
     * cover (AiMover: crouched as it comes within its reach, on a few ticks at the run and stopped at once, vanilla's
     * move control), crouched still, then up and off (AiSoldier leaving the cover): blocks a tick, by tick from 95
     */
    static final double[] LOW_STEPS = { 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.12, 0.03, 0.005, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.03, 0.06, 0.1, 0.15, 0.2, 0.24, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27, 0.27,
            0.27, 0.27 };
    /** crouched (the server's pose) from the tick of LOW_STEPS it comes within reach to the tick it gets up */
    static final int CLIPS_DOWN = 95, CLIPS_LOW = 105, CLIPS_LOW_UP = 125;
    /** frames a down and an up played (weight over a half), and the most each moved the head (cm) from where the crouch has it */
    private static final int[] LOW_SEEN = new int[2];
    private static final float[] LOW_HEAD = new float[2];
    /** the agent with its own AI on another line, told to walk then run as the mob AI tells it (AiSoldier.WALK, RUN) */
    private static final double[] CAL = { 1.0, 1.3 };
    private static final int CAL_EACH = 70;
    private static volatile Mob cal;
    private static long clipsT0, lastServerTick;
    // per stretch: frames in its last 10 ticks, the wanted clip's weight summed, the speed summed
    private static final double[][] LEG_SUMS = new double[LEGS.length][3];
    private static final double[][] CAL_SUMS = new double[CAL.length][2];
    private static boolean reloadSeen, hitSeen, knockSeen, knockWrong, deathSeen;
    private static String hitClip = "-";
    private static double knockPush, knockSpeed;
    private static final java.util.Set<String> knockClips = new java.util.TreeSet<>();

    private static void startClips() {
        step = 4;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            Mob m = (Mob) level.getEntity(one.getId());
            m.snapTo(10.5, O.getY(), 8.5, 90F, 0F);
            m.setYBodyRot(90F);
            m.setYHeadRot(90F);
            m.setData(AiPose.Sync.TYPE, AiPose.IDLE);
            m.setPose(Pose.STANDING);
            m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
            m.setHealth(1000);
            m.setInvulnerable(false);
            // in steel: the layer on the bent limbs at a walk, a run, crawling, sliding, rolling and reloading
            BotStandHits.wear(m, BotStandHits.STEEL);
            // an agent with its own legs: the game moves it at the speed the mob AI asks for
            var created = BuiltInRegistries.ENTITY_TYPE.getValue(FBI).create(level, EntitySpawnReason.COMMAND);
            if (!(created instanceof Mob c)) throw new IllegalStateException("no FBI agent");
            c.snapTo(8.5, O.getY(), 16.5, 90F, 0F);
            c.setInvulnerable(true);
            c.setPersistenceRequired();
            level.addFreshEntity(c);
            c.goalSelector.removeAllGoals(g -> true);
            c.targetSelector.removeAllGoals(g -> true);
            cal = c;
            var p = server.getPlayerList().getPlayers().getFirst();
            p.teleportTo(level, 0.5, O.getY() + 18, 11.5, Set.of(), 0F, 90F, false);
        }).join();
        int id = one.getId(), calId = cal.getId();
        Arrays.fill(LOW_SEEN, 0);
        Arrays.fill(LOW_HEAD, 0F);
        clipsT0 = now() + 20;
        lastServerTick = Long.MIN_VALUE;
        posed = AiPose.IDLE;
        BotAnimation.standPose = m -> m.getId() == id ? posed : AiPose.IDLE;
        BotAnimation.standStill = false;
        seenFrame = -1;
        maxMove = maxSpeed = maxMoveAt = 0F;
        moveFrames = 0;
        maxWhat = "";
        BotAnimation.standWatch = (f, parts) -> {
            long t = now() - clipsT0;
            if (t < 0) return;
            if (f.entity() == calId) {
                int k = (int) (t / CAL_EACH);
                if (k < CAL.length && t % CAL_EACH >= CAL_EACH - 25) {
                    CAL_SUMS[k][0]++;
                    CAL_SUMS[k][1] += f.speed();
                }
                return;
            }
            if (f.entity() != id) return;
            float time = f.idleSec() * 20F;
            if (seenFrame >= 0 && time <= seenTime + 1e-4F) return;
            int leg = LEGS.length - 1;
            while (leg > 0 && t < LEGS[leg].from) leg--;
            if (LEGS[leg].want == Leg.DOWN || LEGS[leg].want == Leg.UP) lowHead(f, parts, LEGS[leg].want == Leg.DOWN);
            int end = leg + 1 < LEGS.length ? LEGS[leg + 1].from : CLIPS_HIT;
            // a slide or a roll is measured in its middle (it starts 2 ticks into its stretch: 3 to 10 ticks in)
            boolean dash = LEGS[leg].want == BotClips.SLIDE || LEGS[leg].want == BotClips.ROLL_PERSON;
            int from = dash ? LEGS[leg].from + 5 : end - 10, to = dash ? LEGS[leg].from + 12 : end;
            if (t >= from && t < to) {
                LEG_SUMS[leg][0]++;
                LEG_SUMS[leg][2] += f.speed();
                if (LEGS[leg].want == Leg.CRAWL) {
                    if (mc().level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity e)
                        LEG_SUMS[leg][1] += BotPoser.crawlWeight(e.getSwimAmount(1F), f.speed());
                } else if (LEGS[leg].want == BotClips.SLIDE || LEGS[leg].want == BotClips.ROLL_PERSON) {
                    // the action's weight at its middle (3 to 10 ticks in)
                    byte kind = LEGS[leg].want == BotClips.SLIDE ? AiPose.SLIDE : AiPose.ROLL;
                    if (f.act() != null && f.act().kind() == kind) LEG_SUMS[leg][1] += f.act().w();
                } else if (LEGS[leg].want == Leg.DOWN || LEGS[leg].want == Leg.UP) {
                    // (lowHead)
                } else if (LEGS[leg].want != null) {
                    String[] names = BotPoser.gaitClips(f.heading());
                    float[] ws = BotPoser.gaitWeights(f.speed(), f.heading());
                    for (int i = 0; i < names.length; i++) if (names[i].equals(LEGS[leg].want)) LEG_SUMS[leg][1] += ws[i];
                }
            }
            if (f.act() != null && f.act().kind() == AiPose.RELOAD) reloadSeen = true;
            for (var h : f.hits()) {
                if (t >= CLIPS_HIT && t < CLIPS_KNOCK) {
                    hitSeen = true;
                    hitClip = h.clip();
                    knockWrong |= h.clip().equals(BotClips.HIT_KNOCK);
                } else if (t >= CLIPS_KNOCK && t < CLIPS_DEATH && h.sec() < 0.3F) knockSeen |= h.clip().equals(BotClips.HIT_KNOCK);
            }
            if (f.deathSec() >= 0F) deathSeen = true;
            if (t >= CLIPS_KNOCK && t < CLIPS_KNOCK + 5) {
                var e = mc().level.getEntity(id);
                if (e != null) knockPush = Math.max(knockPush, e.getDeltaMovement().horizontalDistance());
                knockSpeed = Math.max(knockSpeed, f.speed());
                for (var h : f.hits()) knockClips.add(h.clip());
            }
            store(parts);
            if (seenFrame >= 0) {
                float m = move(prev, seen), speed = m / (time - seenTime);
                moveFrames++;
                maxMove = Math.max(maxMove, m);
                if (speed > maxSpeed) {
                    maxSpeed = speed;
                    maxMoveAt = t;
                    maxWhat = what(f);
                }
            }
            System.arraycopy(seen, 0, prev, 0, seen.length);
            seenFrame = 1;
            seenTime = time;
        };
        measuring = 0;
    }

    /**
     * A down (or an up) under way: the frames it plays (weight over a half), and the eye (the face's middle) it draws
     * against the same frame's with the downs and the ups taken out, the crouch's own: posed both on parts of the
     * model's own pivots, cm apart. Its legs are made for the trunk crouched as far as its own share, the hips no
     * lower than a start's or a stop's: the head stays where the crouch has it.
     */
    private static void lowHead(BotAnimator.Frame f, BotPoser.Parts like, boolean down) {
        float w = 0F;
        boolean kind = false;
        List<BotAnimator.Moving> rest = new ArrayList<>();
        for (BotAnimator.Moving mv : f.moves()) {
            if (!mv.low()) {
                rest.add(mv);
                continue;
            }
            w = Math.max(w, mv.w());
            kind |= BotMoves.downs().stream().anyMatch(d -> d.clip() == mv.clip()) == down;
        }
        if (w <= 0F) return;
        int k = down ? 0 : 1;
        if (w > 0.5F && kind) LOW_SEEN[k]++;
        org.joml.Vector3f with = eye(like, f.probe(f.moves())), without = eye(like, f.probe(rest.toArray(new BotAnimator.Moving[0])));
        LOW_HEAD[k] = Math.max(LOW_HEAD[k], with.distance(without) * 100F / 16F);
    }

    /** the eye (the face's middle, model px) a frame puts on the head, posed on parts of these' pivots (a probe: Frame.probe) */
    private static org.joml.Vector3f eye(BotPoser.Parts like, BotAnimator.Frame f) {
        BotPoser.Parts p = new BotPoser.Parts(fresh(like.head()), fresh(like.body()), fresh(like.rightArm()), fresh(like.leftArm()),
                fresh(like.rightLeg()), fresh(like.leftLeg()), fresh(like.rightForearm()), fresh(like.leftForearm()), fresh(like.rightShin()),
                fresh(like.leftShin()));
        BotPoser.apply(p, f, 0F, f.walk(), f.walkPos());
        ModelPart h = p.head();
        return new org.joml.Matrix4f().translate(h.x, h.y, h.z).rotateZYX(h.zRot, h.yRot, h.xRot).transformPosition(new org.joml.Vector3f(0F, -4F, -4F));
    }

    /** a part with no boxes at that one's first pivot */
    private static ModelPart fresh(ModelPart of) {
        if (of == null) return null;
        ModelPart p = new ModelPart(List.of(), Map.of());
        p.setInitialPose(of.getInitialPose());
        p.resetPose();
        return p;
    }

    /** the steel layer on the bent limbs by the clips' stretch: the most loose and corner texels on a tick */
    private static final Map<String, int[]> CLIP_SEAMS = new java.util.LinkedHashMap<>();

    private static void clipSeams(long t) {
        var agent = mc().level.getEntity(one.getId());
        if (agent == null) return;
        int leg = LEGS.length - 1;
        while (leg > 0 && t < LEGS[leg].from) leg--;
        String stretch = t >= CLIPS_RELOAD ? "перезарядка" : LEGS[leg].name;
        try {
            var c = layerSeams(agent, BotStandHits.layerAsset(BotStandHits.STEEL));
            int[] most = CLIP_SEAMS.computeIfAbsent(stretch, k -> new int[2]);
            most[0] = Math.max(most[0], c.loose());
            most[1] = Math.max(most[1], c.corner());
        } catch (ReflectiveOperationException e) {
            ClientSmoke.check(false, "слой брони в клипах: " + e);
        }
    }

    /**
     * The grid over the roll on the move, as drawn now, against the pose the server has (caught a tick or more before,
     * the mob a step on): noted, not passed or failed (a mob drawn between its ticks is a step behind the server's on
     * any move); the held roll's grid (GRID_CASES) is the check
     */
    private static void rollOnTheMove(int into) {
        var seenBy = mc().level.getEntity(one.getId());
        var drawn = seenBy == null ? List.<ModelBox>of() : ModelHits.worldBoxes(seenBy);
        if (drawn.isEmpty()) {
            ClientSmoke.check(true, "кувырок на ходу, тик " + into + " (сведения): клиент не нарисовал модель");
            return;
        }
        var rays = BotStandHits.grid(drawn, one.getBoundingBox(), seenBy.getYRot());
        var server = mc().getSingleplayerServer();
        BotStandHits.Grid[] got = new BotStandHits.Grid[1];
        server.submit(() -> got[0] = BotStandHits.server((Mob) server.overworld().getEntity(one.getId()), rays)).join();
        var g = got[0];
        ClientSmoke.check(true, String.format(Locale.ROOT, "кувырок на ходу, тик %d (сведения): по модели попаданий %.2f%% из %d, мимо модели %.2f%% из %d,"
                + " та же зона %.2f%%; коробка %.1f%% и %.1f%%", into, g.inHit() * 100, g.in(), g.outHit() * 100, g.out(), g.zoneSame() * 100,
                g.boxIn() * 100, g.boxOut() * 100));
        ROWS.add(String.format(Locale.ROOT, "кувырок на ходу	%d	по модели %.2f%%	мимо %.2f%%	зона %.2f%%", into, g.inHit() * 100, g.outHit() * 100,
                g.zoneSame() * 100));
    }

    private static void clips() {
        long t = now() - clipsT0;
        if (t < 0 || now() == lastServerTick) return;
        lastServerTick = now();
        if (measuring == 0) measuring = System.nanoTime();
        if (t < CLIPS_HIT) clipSeams(t);
        var server = mc().getSingleplayerServer();
        posed = t >= CLIPS_RELOAD && t < CLIPS_HIT ? new AiPose(AiPose.STAND, (byte) 0, (byte) 0, 0, AiPose.HOLD, AiPose.RELOAD,
                (int) (clipsT0 + CLIPS_RELOAD), (short) 30, AiPose.FIGHT)
                : t >= CLIPS_CRAWL && t < CLIPS_UP ? new AiPose(AiPose.PRONE, (byte) 0, (byte) 0, 0, AiPose.HOLD, AiPose.NONE, 0, (short) 0, AiPose.FIGHT)
                // a slide, a roll: crouched as the server keeps it (pose-contract §4), from a run
                : t >= CLIPS_SLIDE && t < CLIPS_ROLL ? new AiPose(AiPose.CROUCH, (byte) 0, (byte) 0, 0, AiPose.HOLD, AiPose.SLIDE,
                        (int) (clipsT0 + CLIPS_SLIDE), (short) acup.gunfeel.ai.AiDash.TICKS, AiPose.FIGHT)
                : t >= CLIPS_ROLL && t < CLIPS_ROLL + acup.gunfeel.ai.AiDash.TICKS + 2 ? new AiPose(AiPose.CROUCH, (byte) 0, (byte) 0, 0,
                        AiPose.HOLD, AiPose.ROLL, (int) (clipsT0 + CLIPS_ROLL), (short) acup.gunfeel.ai.AiDash.TICKS, AiPose.FIGHT)
                // crouched as it comes into cover from the run (LOW_STEPS), up as it leaves
                : t >= CLIPS_LOW && t < CLIPS_LOW_UP ? new AiPose(AiPose.CROUCH, (byte) 0, (byte) 0, 0, AiPose.HOLD, AiPose.NONE, 0, (short) 0, AiPose.FIGHT)
                : AiPose.IDLE;
        if (t >= CLIPS_ROLL && t < CLIPS_ROLL + acup.gunfeel.ai.AiDash.TICKS && (t - CLIPS_ROLL) % 4 == 3) rollOnTheMove((int) (t - CLIPS_ROLL));
        int leg = LEGS.length - 1;
        while (leg > 0 && t < LEGS[leg].from) leg--;
        Leg l = LEGS[leg];
        long tt = t;
        server.submit(() -> {
            ServerLevel level = server.overworld();
            Mob m = (Mob) level.getEntity(one.getId());
            double ahead = tt >= CLIPS_DOWN && tt < CLIPS_DOWN + LOW_STEPS.length ? LOW_STEPS[(int) (tt - CLIPS_DOWN)] : l.ahead;
            if (m != null && m.isAlive() && tt < CLIPS_RELOAD && (ahead != 0 || l.right != 0))
                m.setPos(m.getX() - ahead, m.getY(), m.getZ() - l.right);
            // the crawl: lying as the mob AI lays it (AiProne), up again after
            if (m != null && tt == CLIPS_CRAWL) m.setPose(Pose.SWIMMING);
            if (m != null && tt == CLIPS_UP) m.setPose(Pose.STANDING);
            if (m != null && tt == CLIPS_HIT) m.hurtServer(level, level.damageSources().generic(), 1F);
            if (m != null && tt == CLIPS_KNOCK) {
                // a blast: hit, then thrown back as vanilla's explosion does it (hurt, then pushed)
                m.hurtServer(level, level.damageSources().generic(), 1F);
                m.setDeltaMovement(1.0, 0.4, 0);
                m.hurtMarked = true;
            }
            if (m != null && tt == CLIPS_DEATH) m.kill(level);
            Mob c = cal;
            int k = (int) (tt / CAL_EACH);
            if (c != null && k < CAL.length) {
                // to and fro along its line, at the AI's speed for this stretch
                double goal = (tt / 35) % 2 == 0 ? -8.5 : 8.5;
                c.getMoveControl().setWantedPosition(goal, c.getY(), 16.5, CAL[k]);
            }
        });
        if (t < CLIPS_END) return;
        BotAnimation.standWatch = null;
        server.submit(() -> {
            if (cal != null) cal.discard();
        }).join();
        double seconds = (System.nanoTime() - measuring) / 1e9;
        for (int i = 0; i < LEGS.length; i++) {
            double[] sm = LEG_SUMS[i];
            double n = Math.max(1, sm[0]), w = sm[1] / n, v = sm[2] / n;
            Leg g = LEGS[i];
            if (g.want == Leg.DOWN || g.want == Leg.UP) {
                int k = g.want == Leg.DOWN ? 0 : 1;
                ROWS.add(String.format(Locale.ROOT, "клипы\t%s\t%s\tкадров %d\tголова от хода %.2f см\t\t\t\t\t\t\t%d", g.name, g.want, LOW_SEEN[k],
                        LOW_HEAD[k], (long) sm[0]));
                // a down plays as the client draws the steps slow before the crouch is whole: the place sent every
                // third tick (a mob's tracker, the AI's going on straight), in two of the three ticks it may fall on
                // as the run stops; with the third it goes into the crouch as the mod's. An up plays each time
                // (BotAnimator.UP_WITHIN). The head, whenever one plays, within 3 cm of the crouch's own
                boolean must = k == 1;
                ClientSmoke.check((!must || LOW_SEEN[k] >= 6) && LOW_HEAD[k] < 3F, String.format(Locale.ROOT,
                        "клипы: %s — %s из записи людей (%d кадров с весом больше половины%s), голова от него не дальше 3 см от приседа мода: %.2f см", g.name,
                        g.want, LOW_SEEN[k], must ? "" : "; играет, как ляжет место с сервера: раз в третий тик", LOW_HEAD[k]));
                continue;
            }
            ROWS.add(String.format(Locale.ROOT, "клипы	%s	%s	вес %.2f	скорость %.3f бл/тик							%d", g.name, g.want == null ? "-" : g.want, w, v,
                    (long) sm[0]));
            if (g.want == null) ClientSmoke.check(sm[0] > 0 && v < 0.01, String.format(Locale.ROOT, "клипы: %s, ноги не идут (скорость %.3f, кадров %d)", g.name, v, (long) sm[0]));
            else ClientSmoke.check(sm[0] > 0 && w >= 0.7, String.format(Locale.ROOT, "клипы: %s играет %s (вес %.2f, скорость %.3f, кадров %d)", g.name, g.want, w, v,
                    (long) sm[0]));
        }
        for (int i = 0; i < CAL.length; i++) {
            double n = Math.max(1, CAL_SUMS[i][0]);
            float v = (float) (CAL_SUMS[i][1] / n);
            float[] ws = BotPoser.gaitWeights(v, 0F);
            ROWS.add(String.format(Locale.ROOT, "клипы	агент ×%.1f		скорость %.3f бл/тик	шаг %.2f трусца %.2f бег %.2f							%d", CAL[i], v, ws[0], ws[1], ws[2],
                    (long) CAL_SUMS[i][0]));
            // the AI's walk is a walk, its run a run (a jog or a sprint)
            boolean right = i == 0 ? ws[0] >= 0.9F : ws[1] + ws[2] >= 0.9F;
            ClientSmoke.check(CAL_SUMS[i][0] > 0 && right, String.format(Locale.ROOT, "клипы: агент на скорости ИИ ×%.1f идёт %.3f бл/тик: шаг %.2f, трусца %.2f, бег %.2f",
                    CAL[i], v, ws[0], ws[1], ws[2]));
        }
        for (var e : CLIP_SEAMS.entrySet()) {
            int[] c = e.getValue();
            ROWS.add(String.format(Locale.ROOT, "слой на сгибе\tSTEEL\tклипы: %s\tоторванных %d\tв углу %d", e.getKey(), c[0], c[1]));
        }
        int clipLoose = CLIP_SEAMS.values().stream().mapToInt(c -> c[0]).max().orElse(-1);
        int clipCorner = CLIP_SEAMS.values().stream().mapToInt(c -> c[1]).max().orElse(0);
        ClientSmoke.check(clipCorner > 0, "слой STEEL в клипах: мера видит согнутый слой (угол сгиба у штанины " + clipCorner + " текселей)");
        ClientSmoke.check(clipLoose == 0, "слой STEEL в клипах: оторванных кусков верха на предплечье и голени " + clipLoose
                + " текселей (по участкам: " + CLIP_SEAMS.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()[0] + "/" + e.getValue()[1]).toList() + ")");
        ClientSmoke.check(reloadSeen && BotClips.get(BotClips.RELOAD) != null, "клипы: перезарядка идёт клипом");
        ClientSmoke.check(hitSeen && !knockWrong, "клипы: попадание на месте — вздрагивание (" + hitClip + "), не отброс");
        ClientSmoke.check(knockSeen, String.format(Locale.ROOT, "клипы: попадание с отбросом — клип отброса (в первые 5 тиков: скорость в пакете до %.3f,"
                + " по ходу до %.3f бл/тик, клипы %s)", knockPush, knockSpeed, knockClips));
        ClientSmoke.check(deathSeen && BotClips.get(BotClips.DEATH) != null, "клипы: смерть идёт клипом");
        // the clips move faster than the script's changes: the sprint's shin swings 2.5 radians a tick at full speed
        // (BotMoveClipsTest); a jump in a frame (a thousandth of a second) is 7 and more
        ClientSmoke.check(moveFrames > 200 && maxSpeed < 4F, String.format(Locale.ROOT,
                "клипы без рывков (меньше 4 рад/тик): самая быстрая часть %.2f рад/тик (тик %.0f сценария: %s), самый большой шаг %.3f рад, поз %d, %.0f в секунду",
                maxSpeed, maxMoveAt, maxWhat, maxMove, moveFrames, moveFrames / seconds));
        ROWS.add(String.format(Locale.ROOT, "переходы	клипы					%.4f рад/тик					%d	%.1f", maxSpeed, moveFrames, moveFrames / seconds));
        write();
        startCost();
    }

    // ---------------------------------------------------------------- the suits bent at the knee and the elbow

    /** -PsuitBendStand: the suits of their own model in every pose, bent (SuitBend) and rigid, then 100 in a suit's cost */
    static final boolean SUITS = !System.getProperty("ntmgunfeel.suitBendStand", "").isEmpty();
    /** -PsuitBendStand=cost: the cost alone */
    private static final boolean SUIT_COST = System.getProperty("ntmgunfeel.suitBendStand", "").equals("cost");
    private static final List<BotStandHits.Loadout> SUIT_SETS = Arrays.stream(BotStandHits.LOADOUTS).filter(l -> OWN_MODEL.contains(l.name())).toList();
    /** the suit 100 agents wear for the cost: Steamsuit, NTM's most faces on the limbs (-PsuitCostSuit=T51: another) */
    private static final String COST_SUIT = System.getProperty("ntmgunfeel.suitCostSuit", "STEAM");
    private static int suitSet, suitCase, suitFrame;
    /** per suit: the worst of the bent and of the rigid mesh, poke px and gap rays */
    private static final double[] SUIT_WORST = new double[4];
    /** the suit's gap rays standing, by NTM's bone */
    private static final Map<String, Integer> STAND_HOLES = new HashMap<>();

    private static void startSuits() {
        if (SUIT_COST) {
            startCost();
            return;
        }
        step = 6;
        suitSet = suitCase = 0;
        setSuitPose();
    }

    private static void setSuitPose() {
        var l = SUIT_SETS.get(suitSet);
        Case cc = CASES[suitCase];
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            if (suitCase == 0) BotStandHits.wear(m, l);
            m.setYRot(180F);
            m.setYBodyRot(180F);
            m.setYHeadRot(180F);
            int at = (int) server.overworld().getGameTime();
            m.setData(AiPose.Sync.TYPE, new AiPose(cc.stance(), (byte) cc.lean(), (byte) 0, at, cc.arms(), AiPose.NONE, 0, (short) 0, AiPose.FIGHT));
            m.setPose(cc.lying() ? Pose.SWIMMING : cc.stance() == AiPose.CROUCH ? Pose.CROUCHING : Pose.STANDING);
        }).join();
        if (suitCase == 0) {
            Arrays.fill(SUIT_WORST, 0);
            STAND_HOLES.clear();
        }
        changed();
        suitFrame = 0;
    }

    /**
     * Each suit in each pose: its arms and legs as drawn, bent and as NTM draws them rigid, against the skin under them
     * (SuitBendStand): bent, the skin stands out no more and no gap opens where the rigid mesh has none
     */
    private static void suits() {
        if (suitFrame == 0 && !settled()) return;
        if (suitFrame == 0) {
            SuitBend.capture = new java.util.concurrent.ConcurrentHashMap<>();
            suitFrame = 1;
            return;
        }
        var drawn = SuitBend.capture;
        SuitBend.capture = null;
        var l = SUIT_SETS.get(suitSet);
        Case c = CASES[suitCase];
        var seenBy = mc().level.getEntity(one.getId());
        if (seenBy == null || drawn == null || drawn.isEmpty()) ClientSmoke.check(false, "костюм " + l.name() + " в позе " + c.name() + ": не нарисован (" + drawn + ")");
        else {
            var boxes = ModelHits.worldBoxes(seenBy);
            for (var e : new java.util.TreeMap<>(drawn).entrySet()) {
                var skin = SuitBendStand.skin(boxes, e.getKey());
                var bent = SuitBendStand.measure(e.getValue(), e.getValue().bent(), skin);
                var rigid = SuitBendStand.measure(e.getValue(), e.getValue().rigid(), skin);
                ROWS.add(String.format(Locale.ROOT, "костюм в позе\t%s\t%s\t%s\tсгиб %.0f°\tсо сгибом %s\tжёсткий %s\tкожи %d", l.name(), c.name(), e.getKey(), bent.bend(),
                        bent, rigid, skin.size()));
                SUIT_WORST[0] = Math.max(SUIT_WORST[0], bent.poke());
                SUIT_WORST[1] = Math.max(SUIT_WORST[1], bent.holes());
                SUIT_WORST[2] = Math.max(SUIT_WORST[2], rigid.poke());
                SUIT_WORST[3] = Math.max(SUIT_WORST[3], rigid.holes());
                // the bent limb's two halves with nothing between them (the owner's, 12-11): the gap at the joint and the
                // skin out of it are written down, not checked; drawn it must be. A suit not round the limb (Bismuth's
                // crystals, Diesel's leg a strip behind it) is marked so.
                if (suitCase == 0) STAND_HOLES.put(e.getKey(), bent.holes());
                boolean covered = STAND_HOLES.getOrDefault(e.getKey(), 1) == 0;
                String line = String.format(Locale.ROOT, "костюм %s в позе %s, %s (сгиб %.0f°): со сгибом %s, жёсткий %s (сведения)", l.name(), c.name(), e.getKey(),
                        bent.bend(), bent, rigid);
                ClientSmoke.check(!skin.isEmpty(), covered ? line : line + " (не вокруг конечности)");
            }
        }
        if (++suitCase == CASES.length) {
            ROWS.add(String.format(Locale.ROOT, "костюм итог\t%s\tсо сгибом %.2f px, щелей до %.0f\tжёсткий %.2f px, щелей до %.0f", l.name(), SUIT_WORST[0], SUIT_WORST[1],
                    SUIT_WORST[2], SUIT_WORST[3]));
            ClientSmoke.check(true, String.format(Locale.ROOT, "костюм %s (сведения), хуже всех поз: со сгибом %.2f px, щелей до %.0f; жёсткий %.2f px, щелей до %.0f",
                    l.name(), SUIT_WORST[0], SUIT_WORST[1], SUIT_WORST[2], SUIT_WORST[3]));
            suitCase = 0;
            if (++suitSet == SUIT_SETS.size()) {
                write();
                startCost();
                return;
            }
        }
        setSuitPose();
    }

    // ---------------------------------------------------------------- the suits' hits on the bent limbs (T51)

    /** -PsuitHitsStand: each suit of its own model in each pose at four turns, shot through (SuitHitsStand) into a file */
    static final boolean SUIT_HITS = Boolean.getBoolean("ntmgunfeel.suitHitsStand");
    private static int hitsYaw, hitsFrame, hitsScenes, hitsMoved;
    private static List<ModelBox> hitsBoxes;
    private static SuitHitsStand.Shot hitsShot;
    private static java.io.DataOutputStream hitsOut;

    /** the same boxes but for their meshes' numbers (a mesh taken again is numbered anew) */
    private static boolean sameBoxes(List<ModelBox> a, List<ModelBox> b) {
        if (b == null || a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            ModelBox x = a.get(i), y = b.get(i);
            if (!x.part().equals(y.part()) || x.x() != y.x() || x.y() != y.y() || x.z() != y.z() || x.ux() != y.ux() || x.uy() != y.uy() || x.uz() != y.uz()
                    || x.vx() != y.vx() || x.vy() != y.vy() || x.vz() != y.vz() || x.wx() != y.wx() || x.wy() != y.wy() || x.wz() != y.wz()
                    || (x.mesh() == 0) != (y.mesh() == 0))
                return false;
        }
        return true;
    }

    private static void startSuitHits() {
        step = 9;
        suitSet = suitCase = hitsYaw = 0;
        try {
            Path f = Path.of(System.getProperty("ntmgunfeel.botStandFile").replace(".tsv", "-hits.bin.gz"));
            Files.createDirectories(f.getParent());
            hitsOut = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(f))));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        setHitsPose();
    }

    private static void setHitsPose() {
        var l = SUIT_SETS.get(suitSet);
        Case cc = CASES[suitCase];
        float yaw = 90F * hitsYaw;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob m = (Mob) server.overworld().getEntity(one.getId());
            if (suitCase == 0 && hitsYaw == 0) BotStandHits.wear(m, l);
            m.setYRot(yaw);
            m.setYBodyRot(yaw);
            m.setYHeadRot(yaw);
            m.yRotO = m.yBodyRotO = m.yHeadRotO = yaw;
            int at = (int) server.overworld().getGameTime();
            m.setData(AiPose.Sync.TYPE, new AiPose(cc.stance(), (byte) cc.lean(), (byte) 0, at, cc.arms(), AiPose.NONE, 0, (short) 0, AiPose.FIGHT));
            m.setPose(cc.lying() ? Pose.SWIMMING : cc.stance() == AiPose.CROUCH ? Pose.CROUCHING : Pose.STANDING);
        }).join();
        changed();
        hitsFrame = 0;
    }

    /**
     * Each scene settled, a few frames on: the client's boxes of the drawn model shot through, the same boxes four frames
     * later (or the scene marked as moving), and the server's zone of every other ray met; into the file
     */
    private static void suitHits() {
        if (hitsFrame == 0 && !settled()) return;
        hitsFrame++;
        var seen = mc().level.getEntity(one.getId());
        if (seen == null) throw new IllegalStateException("клиент не видит бота");
        if (hitsFrame == 6) {
            hitsBoxes = ModelHits.worldBoxes(seen);
            return;
        }
        if (hitsFrame < 10) return;
        var l = SUIT_SETS.get(suitSet);
        Case c = CASES[suitCase];
        float yaw = 90F * hitsYaw;
        var boxes = ModelHits.worldBoxes(seen);
        boolean still = sameBoxes(boxes, hitsBoxes);
        if (!still) hitsMoved++;
        // the bot's middle: where it stands, 0.9 up, the same in every pose
        Mob m = one;
        double cx = m.getX(), cy = m.getY() + 0.9, cz = m.getZ();
        var shot = SuitHitsStand.shoot(boxes, cx, cy, cz, yaw);
        if (shot.parts().stream().noneMatch(p -> ModelHitZones.suitZone(p) != null))
            ClientSmoke.check(false, "попадания костюма " + l.name() + " в позе " + c.name() + ": в коробках нет частей костюма " + shot.parts());
        int[] asked = SuitHitsStand.serverRays(shot);
        byte[] zones = new byte[asked.length];
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            Mob sm = (Mob) server.overworld().getEntity(one.getId());
            AABB model = sm.getBoundingBox(), box = new AABB(model.minX, model.minY, model.minZ, model.maxX, model.maxY, model.maxZ);
            double[] from = new double[3], dir = new double[3];
            for (int i = 0; i < asked.length; i++) {
                SuitHitsStand.ray(asked[i], cx, cy, cz, yaw, from, dir);
                Vec3 a = new Vec3(from[0], from[1], from[2]), b = a.add(dir[0], dir[1], dir[2]);
                var hit = ModelHits.clip(sm, a, b, box);
                zones[i] = (byte) (hit.isEmpty() ? 0 : ModelHits.head(sm, hit.get()).head() ? 1 : ModelHits.limb(sm, hit.get()) ? 2 : 3);
            }
        }).join();
        String scene = l.name() + "\t" + c.name() + "\t" + (int) yaw;
        try {
            SuitHitsStand.write(hitsOut, scene, still, shot, asked, zones);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        // the boxes by part: how many and their bounds together, px from the bot's middle
        Map<String, double[]> parts = new java.util.TreeMap<>();
        for (ModelBox b : boxes) {
            double[] r = parts.computeIfAbsent(b.part(), k -> new double[] { 0, 1e9, 1e9, 1e9, -1e9, -1e9, -1e9 });
            r[0]++;
            for (int k = 0; k < 8; k++) {
                double x = b.x() + (k & 1) * b.ux() + ((k >> 1) & 1) * b.vx() + ((k >> 2) & 1) * b.wx() - cx;
                double y = b.y() + (k & 1) * b.uy() + ((k >> 1) & 1) * b.vy() + ((k >> 2) & 1) * b.wy() - cy;
                double z = b.z() + (k & 1) * b.uz() + ((k >> 1) & 1) * b.vz() + ((k >> 2) & 1) * b.wz() - cz;
                r[1] = Math.min(r[1], x * 16);
                r[2] = Math.min(r[2], y * 16);
                r[3] = Math.min(r[3], z * 16);
                r[4] = Math.max(r[4], x * 16);
                r[5] = Math.max(r[5], y * 16);
                r[6] = Math.max(r[6], z * 16);
            }
        }
        for (var e : parts.entrySet()) {
            double[] r = e.getValue();
            ROWS.add(String.format(Locale.ROOT, "коробки\t%s\t%s\t%.0f\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f", scene, e.getKey(), r[0], r[1], r[2], r[3], r[4], r[5], r[6]));
        }
        hitsScenes++;
        if (++hitsYaw == 4) {
            hitsYaw = 0;
            if (++suitCase == CASES.length) {
                suitCase = 0;
                if (++suitSet == SUIT_SETS.size()) {
                    try {
                        hitsOut.close();
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    write();
                    ClientSmoke.check(hitsScenes == SUIT_SETS.size() * CASES.length * 4,
                            "попадания костюмов: " + hitsScenes + " сцен, коробки двигались между кадрами в " + hitsMoved);
                    ClientSmoke.check(true, "стенд ботов завершён");
                    ClientSmoke.finish();
                    step = -1;
                    return;
                }
            }
        }
        setHitsPose();
    }

    // ---------------------------------------------------------------- 3. the cost of 100

    private static final boolean[] PLAN = { true, false, false, true };
    private static int planIndex;

    private static void startCost() {
        step = 2;
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            for (int i = 0; i < 100; i++) crowd.add(spawn(level, -6.75 + (i % 10) * 1.5, 4.5 + (i / 10) * 1.5, 180F));
            if (SUITS) {
                var suit = SUIT_SETS.stream().filter(l -> l.name().equals(COST_SUIT)).findFirst().orElseThrow();
                for (Mob m : crowd) BotStandHits.wear(m, suit);
            }
            var p = server.getPlayerList().getPlayers().getFirst();
            p.teleportTo(level, 0.5, O.getY() + 2.5, -3, Set.of(), 0F, 20F, false);
        }).join();
        // every agent always on the move: a lean back and forth, a crouch, a reload, each in its own time
        Function<Mob, AiPose> busy = m -> {
            long t = m.level().getGameTime();
            int k = m.getId() * 7, c = (int) ((t + k) / 40);
            int leanTick = (int) (t - (t + k) % 40);
            byte lean = (byte) ((c & 1) == 0 ? 100 : -100), prevLean = (byte) -lean;
            byte stance = (c & 2) == 0 ? AiPose.STAND : AiPose.CROUCH;
            byte arms = (c % 3) == 0 ? AiPose.AIM : AiPose.HOLD;
            int actTick = (int) (t - (t + k) % 60);
            return new AiPose(stance, lean, prevLean, leanTick, arms, AiPose.RELOAD, actTick, (short) 30, AiPose.FIGHT);
        };
        BotAnimation.standPose = busy;
        planIndex = -1;
        nextCost();
    }

    private static void nextCost() {
        if (++planIndex == PLAN.length) {
            double on = MEANS[1] / 2, off = MEANS[0] / 2;
            ClientSmoke.check(true, String.format(Locale.ROOT, SUITS ? "100 ботов в костюме " + COST_SUIT + ": кадр %.3f мс со сгибом, %.3f мс без (%+.3f мс)"
                    : "100 ботов: кадр %.3f мс с проигрывателем, %.3f мс без (%+.3f мс)", on, off, on - off));
            SuitBend.on = true;
            write();
            ClientSmoke.check(true, "стенд ботов завершён");
            ClientSmoke.finish();
            return;
        }
        // the suit stand weighs the bend, the rest the clips' player
        if (SUITS) SuitBend.on = PLAN[planIndex];
        else BotAnimation.standOff = !PLAN[planIndex];
        until = System.nanoTime() + 3_000_000_000L;
        measuring = 0;
        samples = 0;
    }

    private static void cost() {
        long t = System.nanoTime();
        if (measuring == 0) {
            if (t < until) return;
            int seen = 0;
            for (var e : mc().level.entitiesForRendering()) if (e instanceof Mob) seen++;
            if (seen < 100) {
                until = t + 1_000_000_000L;
                return;
            }
            measuring = last = t;
            return;
        }
        if (samples < TIMES.length) TIMES[samples++] = t - last;
        last = t;
        if ((t - measuring) / 1e9 < 6) return;
        double seconds = (t - measuring) / 1e9;
        long[] s = Arrays.copyOf(TIMES, samples);
        Arrays.sort(s);
        double mean = seconds * 1000 / samples;
        boolean on = PLAN[planIndex];
        MEANS[on ? 1 : 0] += mean;
        double mspt = mc().getSingleplayerServer().getAverageTickTimeNanos() / 1e6;
        ROWS.add(String.format(Locale.ROOT, "100 ботов\t%s\t\t\t\t\t\t\t\t\t\t%d\t%.1f\t%.3f\t%.3f\t%.3f\t%.3f", on ? "вкл" : "выкл", samples,
                samples / seconds, mean, s[(int) ((samples - 1) * .95)] / 1e6, s[(int) ((samples - 1) * .99)] / 1e6, mspt));
        write();
        nextCost();
    }

    static void write() {
        try {
            Path f = Path.of(System.getProperty("ntmgunfeel.botStandFile"));
            Files.createDirectories(f.getParent());
            Files.write(f, ROWS);
        } catch (Exception e) {
            ClientSmoke.check(false, "запись: " + e);
        }
    }
}
