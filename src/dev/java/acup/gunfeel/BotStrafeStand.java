package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.ai.client.BotAnimation;
import acup.gunfeel.ai.client.BotAnimator;
import acup.gunfeel.ai.client.BotPoser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;

/**
 * -PbotStrafeStand: an agent aiming ahead goes every way in each of Config.botStrafe's ways. First its frames, as
 * BotFeelStand's ({@code <label>-feel.tsv}, a scene {@code <way>_<case>}: tools/motion/feel.py works out the slide and
 * the jerk), and twice in each case the frame then drawn is held, the agent stopped, and the grid of shots goes over
 * it (BotStand.grid): the hits are taken where the step's legs are drawn. Then, with -PbotStrafeStand=shots, a run of
 * pictures a thirtieth of a second apart of each ({@code <label>-shots/<way>_<case>_<ms>.png}).
 */
final class BotStrafeStand {
    static final boolean ENABLED = !System.getProperty("ntmgunfeel.botStrafeStand", "").isEmpty();
    private static final boolean SHOTS = System.getProperty("ntmgunfeel.botStrafeStand", "").equals("shots");
    private static final BlockPos O = new BlockPos(0, 100, 0);
    /** the middle of its way, its facing (-Z), where it is seen from: blocks from the middle */
    private static final double X = 0.5, Z = 13.5, FAR = 9, NEAR = 3.6;
    private static final float YAW = 180F;
    /** ticks: left still, gone before anything is taken, gone while its frames are taken */
    private static final int STILL = 25, FIRST = 15, GOES = 45;
    /** a run of pictures: how many, ms apart, ticks they take */
    private static final int SHOTS_EACH = 26, SHOT_MS = 33, SHOT_TICKS = 18;

    /** @param heading degrees from ahead, + to its right */
    private record Case(String name, float heading, double speed, boolean low, boolean shot) {
    }

    // the AI's speeds: a walk, a run, a creep crouched
    private static final Case[] CASES = { new Case("ahead", 0F, 0.19, false, false), new Case("right45", 45F, 0.19, false, true),
            new Case("right", 90F, 0.19, false, true), new Case("left", -90F, 0.19, false, false), new Case("right135", 135F, 0.19, false, true),
            new Case("back", 180F, 0.19, false, true), new Case("run_right", 90F, 0.32, false, true), new Case("run_back", 180F, 0.32, false, false),
            new Case("low_ahead", 0F, 0.093, true, true), new Case("low_right", 90F, 0.093, true, true), new Case("low_left", -90F, 0.093, true, false),
            new Case("low_back", 180F, 0.093, true, true), new Case("low_right45", 45F, 0.093, true, false) };

    private static Mob agent;
    private static int way, at, phase;
    private static boolean shooting;
    private static long begun, lastTick = Long.MIN_VALUE, firstShot;
    private static int shots, heldAt;
    private static float lastAge = Float.NaN;
    private static BotAnimator.@Nullable Frame newest;
    private static final BotAnimator.@Nullable Frame[] held = new BotAnimator.Frame[2];
    private static final List<String> FRAMES = new ArrayList<>();
    private static ExecutorService writer;
    private static volatile int asked, taken, written;
    /** ticks a frame at its full pace is waited for past GOES (a stalled client draws it slow) */
    private static final int MORE = 12;

    private BotStrafeStand() {
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static String name() {
        return Config.STRAFES.get(way) + "_" + CASES[at].name;
    }

    static void start(Mob one) {
        agent = one;
        mc().options.framerateLimit().set(60);
        FRAMES.add(BotFeelStand.head());
        acup.gunfeel.ai.client.BotAnimator.initialize();
        int id = one.getId();
        BotAnimation.standStill = false;
        BotAnimation.standPose = m -> m.getId() != id ? AiPose.IDLE : new AiPose(CASES[at].low ? AiPose.CROUCH : AiPose.STAND, (byte) 0, (byte) 0, 0,
                AiPose.AIM, AiPose.NONE, 0, (short) 0, AiPose.FIGHT);
        BotAnimation.standFeel = BotStrafeStand::record;
        way = at = 0;
        begin();
    }

    private static void begin() {
        Config.botStrafe = Config.STRAFES.get(way);
        BotAnimation.standHold = null;
        phase = 0;
        shots = 0;
        held[0] = held[1] = null;
        lastTick = Long.MIN_VALUE;
        begun = mc().level.getGameTime() + STILL;
        Case c = CASES[at];
        double half = c.speed * (shooting ? FIRST + SHOT_TICKS / 2.0 : GOES / 2.0);
        double[] v = step(c);
        var server = mc().getSingleplayerServer();
        server.submit(() -> {
            var level = server.overworld();
            Mob m = (Mob) level.getEntity(agent.getId());
            m.snapTo(X - v[1] * half, O.getY(), Z - v[2] * half, YAW, 0F);
            m.setYBodyRot(YAW);
            m.setYHeadRot(YAW);
            m.setData(AiPose.Sync.TYPE, new AiPose(c.low ? AiPose.CROUCH : AiPose.STAND, (byte) 0, (byte) 0, 0, AiPose.AIM, AiPose.NONE, 0, (short) 0,
                    AiPose.FIGHT));
            m.setPose(c.low ? Pose.CROUCHING : Pose.STANDING);
            var p = server.getPlayerList().getPlayers().getFirst();
            // in pictures from ahead as it goes aside, from its side as it goes ahead or back
            double off = shooting ? NEAR : FAR;
            if (!shooting || Math.abs(v[1]) > 0.5) p.teleportTo(level, X, O.getY() + 0.1, Z - off, Set.of(), 0F, 10F, false);
            else p.teleportTo(level, X + off, O.getY() + 0.1, Z, Set.of(), 90F, 10F, false);
        }).join();
    }

    /** its step: unit, blocks along x, along z (facing -Z its right is -X) */
    private static double[] step(Case c) {
        double h = Math.toRadians(c.heading);
        return new double[] { c.speed, -Math.sin(h), -Math.cos(h) };
    }

    static void frame() {
        long now = mc().level.getGameTime();
        int t = (int) (now - begun);
        if (phase == 0 && newest == null) {
            // the agent not drawn yet: the first case begins as it is
            begun = now + STILL;
            return;
        }
        if (phase == 0) {
            if (shooting && t >= FIRST) shoot();
            if (!shooting && t >= GOES - 8 && held[0] == null && going()) {
                held[0] = newest;
                heldAt = t;
            }
            if (now == lastTick) return;
            lastTick = now;
            if (t >= (shooting ? FIRST + SHOT_TICKS : GOES + (held[0] != null && t > heldAt + 3 && going() ? 0 : MORE))) {
                if (shooting) {
                    next();
                    return;
                }
                held[1] = newest;
                hold(0);
                return;
            }
            if (t < 0) return;
            double[] v = step(CASES[at]);
            var server = mc().getSingleplayerServer();
            server.submit(() -> {
                Mob m = (Mob) server.overworld().getEntity(agent.getId());
                m.setPos(m.getX() + v[1] * v[0], m.getY(), m.getZ() + v[2] * v[0]);
            });
            return;
        }
        if (phase == 3) {
            // the last pictures come back from the graphics card some frames later
            if (taken == asked) {
                phase = 4;
                finish();
            }
            return;
        }
        if (phase == 4 || !BotStand.settled()) return;
        BotStand.grid(name() + " кадр " + phase, YAW, false);
        if (phase == 1) hold(1);
        else next();
    }

    /** the frame drawn as it went, held on it standing: its shots are taken with nothing moving */
    private static void hold(int k) {
        BotAnimator.Frame f = held[k];
        ClientSmoke.check(f != null && f.speed() > CASES[at].speed * 0.8, name() + ": кадр взят на ходу (" + (f == null ? "нет" : f.speed()) + " бл/тик)");
        int id = agent.getId();
        BotAnimation.standHold = m -> m.getId() == id ? f : null;
        phase = k + 1;
        BotStand.changed();
    }

    private static void next() {
        do {
            if (++at == CASES.length) {
                at = 0;
                way++;
            }
        } while (shooting && way < Config.STRAFES.size() && !CASES[at].shot);
        if (way == Config.STRAFES.size()) {
            if (shooting || !SHOTS) {
                way = at = 0;
                phase = 3;
                return;
            }
            shooting = true;
            writer = Executors.newSingleThreadExecutor();
            if (!mc().gui.hud.isHidden()) mc().gui.hud.toggle();
            way = 0;
            at = 0;
            while (!CASES[at].shot) at++;
        }
        begin();
    }

    /** the newest frame drawn at the pace it goes */
    private static boolean going() {
        return newest != null && newest.speed() > CASES[at].speed * 0.8;
    }

    private static void shoot() {
        long ns = System.nanoTime();
        if (shots == 0) firstShot = ns;
        if (shots >= SHOTS_EACH || ns < firstShot + shots * SHOT_MS * 1_000_000L) return;
        shots++;
        asked++;
        Path f = Path.of(base() + "-shots", String.format(Locale.ROOT, "%s_%04d.png", name(), (ns - firstShot) / 1_000_000L));
        net.minecraft.client.Screenshot.takeScreenshot(mc().gameRenderer.mainRenderTarget(), image -> {
            taken++;
            writer.execute(() -> {
                try (image) {
                    Files.createDirectories(f.getParent());
                    image.writeToFile(f);
                    written++;
                } catch (Exception e) {
                    GunFeel.LOGGER.error("{}", f, e);
                }
            });
        });
    }

    private static String base() {
        return System.getProperty("ntmgunfeel.botStandFile").replaceFirst("\\.tsv$", "");
    }

    private static void record(BotAnimator.Frame f, BotPoser.Parts p, HumanoidRenderState s) {
        if (f.entity() != agent.getId() || phase != 0) return;
        newest = f;
        float t = mc().level.getGameTime() - begun + s.partialTick - FIRST;
        if (shooting || t < 0F || t >= GOES - FIRST || s.ageInTicks == lastAge) return;
        lastAge = s.ageInTicks;
        FRAMES.add(BotFeelStand.row(name(), t, agent.getId(), f, p, s));
    }

    private static void finish() {
        BotAnimation.standFeel = null;
        BotAnimation.standPose = null;
        BotAnimation.standHold = null;
        Config.botStrafe = "old";
        try {
            Files.createDirectories(Path.of(base()).getParent());
            Files.write(Path.of(base() + "-feel.tsv"), FRAMES);
            if (writer != null) {
                writer.shutdown();
                ClientSmoke.check(writer.awaitTermination(2, TimeUnit.MINUTES) && written == asked, "снимков записано " + written + " из " + asked);
            }
        } catch (Exception e) {
            ClientSmoke.check(false, "шаги: запись " + e);
        }
        BotStand.write();
        ClientSmoke.check(FRAMES.size() > Config.STRAFES.size() * CASES.length * (GOES - FIRST), "шаги: кадров " + FRAMES.size());
        ClientSmoke.finish();
    }
}
