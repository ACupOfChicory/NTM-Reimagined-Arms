package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.GameRandom;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;

// The AI's hearing (AiBotsBase.sound, hear): who made a sound (a watching or creative player by it: no one hears; an
// AI mob by it: its foes; a player by it: not its team; a shot landing: its shooter; a creature nobody fights: no one),
// who hears it (range times hearing, strictly within), with what (distance, tick, loud, the ear's error), the draws and
// the echo; the buffers let go after each sound.
class AiBotsHearTest {
    private final Object level = new Object();
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();
    private final List<Body> players = new ArrayList<>(), projectiles = new ArrayList<>(), living = new ArrayList<>();
    private final List<String> heard = new ArrayList<>(), seen = new ArrayList<>();
    private final List<Body[]> outs = new ArrayList<>();
    private int asks;
    private double gauss = 1;
    private int draws;
    // the game's time: each sound a while after the last (a mob gets used to a sound from one block, TargetMemory)
    private long now = 77;

    private static final class Bot extends AiBotBase {
        Bot(Body body, AiProfile p) {
            super(body, p);
        }

        @Override public @Nullable Object serverLevel() { return body.level(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiRole role() { throw new AssertionError(); }
        @Override public boolean soldier() { throw new AssertionError(); }
        @Override public boolean onTheMove() { throw new AssertionError(); }
        @Override public boolean inCover() { throw new AssertionError(); }
        @Override public boolean searching() { throw new AssertionError(); }
        @Override public boolean fightsFallen(int target) { throw new AssertionError(); }
        @Override public boolean fallingBack() { throw new AssertionError(); }
        @Override public boolean marksman() { throw new AssertionError(); }
        @Override public boolean perched() { throw new AssertionError(); }
        @Override public boolean atPerch() { throw new AssertionError(); }
        @Override public boolean grenadier() { throw new AssertionError(); }
        @Override public acup.gunfeel.host.WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }


    private final EntityView view = new EntityView() {
        @Override public @Nullable Body byId(int id) { throw new AssertionError(); }
        @Override public int tagged(String tag, Body[] out) { throw new AssertionError(); }

        @Override public int players(Body[] out) {
            asks++;
            outs.add(out);
            if (out.length < players.size()) return -players.size();
            for (int i = 0; i < players.size(); i++) out[i] = players.get(i);
            return players.size();
        }

        @Override public int near(int kind, double x0, double y0, double z0, double x1, double y1, double z1, Body[] out) {
            asks++;
            outs.add(out);
            List<Body> in = new ArrayList<>();
            for (Body b : kind == PROJECTILE ? projectiles : kind == LIVING ? living : List.<Body>of())
                if (b.x() >= x0 && b.x() <= x1 && b.y() >= y0 && b.y() <= y1 && b.z() >= z0 && b.z() <= z1) in.add(b);
            if (out.length < in.size()) return -in.size();
            for (int i = 0; i < in.size(); i++) out[i] = in.get(i);
            return in.size();
        }
    };

    private Body body(int id, Map<String, Object> a) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "id" -> id;
            case "level" -> level;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == args[0];
            case "toString" -> "body " + id;
            case "random" -> new GameRandom() {
                @Override public long nextLong() { throw new AssertionError(); }
                @Override public int nextInt(int bound) { throw new AssertionError(); }
                @Override public double nextDouble() { throw new AssertionError(); }
                @Override public boolean nextBoolean() { throw new AssertionError(); }
                @Override public float nextFloat() { throw new AssertionError(); }
                @Override public double nextGaussian() { draws++; return gauss; }
            };
            case "tagged" -> a.getOrDefault("tagged", false);
            default -> {
                if (!a.containsKey(m.getName())) throw new AssertionError(m.getName() + " of " + id);
                yield a.get(m.getName());
            }
        });
    }

    private static Map<String, Object> at(double x, double y, double z) {
        Map<String, Object> a = new HashMap<>();
        a.put("x", x);
        a.put("y", y);
        a.put("z", z);
        a.put("player", false);
        a.put("team", null);
        a.put("alive", true);
        return a;
    }

    private Bot bot(int id, @Nullable String team, double x, double y, double z) {
        return bot(id, team, x, y, z, SensesTest.P);
    }

    private Bot bot(int id, @Nullable String team, double x, double y, double z, AiProfile p) {
        Map<String, Object> a = at(x, y, z);
        a.put("team", team);
        Bot b = new Bot(body(id, a), p);
        l.bots.put(id, b);
        return b;
    }

    private Body player(int id, @Nullable String team, double x, double y, double z, String mode) {
        Map<String, Object> a = at(x, y, z);
        a.put("player", true);
        a.put("team", team);
        a.put("creative", mode.equals("creative"));
        a.put("spectator", mode.equals("spectator"));
        a.put("alive", !mode.equals("dead"));
        Body b = body(id, a);
        players.add(b);
        return b;
    }

    private Body shot(double x, double y, double z, @Nullable Body owner) {
        Map<String, Object> a = at(x, y, z);
        a.put("owner", owner);
        Body b = body(900 + projectiles.size(), a);
        projectiles.add(b);
        return b;
    }

    private Body creature(int id, double x, double y, double z, boolean tagged) {
        Map<String, Object> a = at(x, y, z);
        a.put("tagged", tagged);
        Body b = body(id, a);
        living.add(b);
        return b;
    }

    private void sound(double x, double y, double z, double range, boolean creature) {
        sound(x, y, z, range, creature, null);
    }

    /** a sound; who heard it in heard: the mob, where it seems from (the ear's error once each way: the draws 1), loud */
    private void sound(double x, double y, double z, double range, boolean creature, @Nullable String name) {
        now += 1000;
        AiBotsBase.sound(l, view, lv -> {
            assertSame(level, lv);
            return now;
        }, level, x, y, z, 1F, range, creature, name);
        for (AiBotBase b : l.bots.values()) {
            var n = b.memory.noise();
            if (n != null && n.tick == now)
                heard.add(b.body.id() + String.format(java.util.Locale.ROOT, " %.4f %.4f %.4f", n.x, n.y, n.z) + (n.loud ? " loud" : "") + (n.hurt ? " hurt" : ""));
        }
    }

    @BeforeEach
    void on() {
        AiBotsBase.LEVELS.put(level, l);
        AiBotsBase.soundTrace = (lv, name, x, y, z, volume, range, loud, ofMob, ofPlayer) -> seen.add(name + " " + loud + " " + ofMob + " " + ofPlayer);
    }

    @AfterEach
    void off() {
        AiBotsBase.LEVELS.remove(level);
        AiBotsBase.soundTrace = null;
        AiBotsBase.heardKeeps = true;
        // every slot asked into let go
        for (Body[] o : outs) for (Body b : o) assertNull(b, "a slot kept");
    }

    private List<Integer> who() {
        List<Integer> r = new ArrayList<>();
        for (String h : heard) r.add(Integer.parseInt(h.substring(0, h.indexOf(' '))));
        // which, not in what order (the registry's)
        r.sort(null);
        return r;
    }

    @Test
    void heardWithinRangeTimesHearingWithWhat() {
        bot(1, null, 10, 64, 0);
        bot(2, null, 16, 64, 0);
        bot(3, null, 0, 64, 20, new AiProfile(96, 140, 2, 8, 4, 100, 200, 1000, 4, 4));
        sound(0, 64, 0, 16, false);
        // 1 at 10, 2 at exactly 16 (within), 3 at 20 with twice the hearing; the ear's error 0.08 of the distance (a
        // block at least): 1, 1.28, 1.6 (up 2 at most); at the tick of the sound (each mob's own, in heard)
        // no name: the watcher not told
        assertEquals(List.of(), seen);
        heard.sort(null);
        assertEquals(List.of("1 1.0000 65.0000 1.0000", "2 1.2800 65.2800 1.2800", "3 1.6000 65.6000 1.6000"), heard);
        heard.clear();
        sound(0, 64, 0, 15.99, false);
        assertEquals(List.of(1, 3), who());
        heard.clear();
        // loud from 24 on
        sound(0, 64, 0, 24, false);
        assertTrue(heard.get(0).endsWith(" loud"), heard.get(0));
        heard.clear();
        sound(0, 64, 0, 23.99, false);
        assertFalse(heard.get(0).contains("loud"));
    }

    @Test
    void noRegistryOrNoMobNothingAsked() {
        AiBotsBase.sound(new Object(), 0, 0, 0, 1F, 16, false, null);
        AiBotsBase.sound(level, 0, 0, 0, 1F, 16, false, null);
        assertEquals(0, asks);
    }

    @Test
    void byAWatchingOrCreativePlayerNoOneHears() {
        bot(1, null, 10, 64, 0);
        player(50, null, 0, 63, 0, "creative");
        // chest at 64: the sound 1.99 off
        sound(0, 64, 1.99, 16, false);
        assertEquals(List.of(), heard);
        sound(0, 64, 2, 16, false);
        assertEquals(List.of(1), who());
        players.clear();
        heard.clear();
        player(51, null, 0, 63, 0, "spectator");
        sound(0, 64, 1.5, 16, false);
        assertEquals(List.of(), heard);
    }

    @Test
    void aWatcherByAPlayerInTheFightHushesNothingOfIt() {
        bot(1, "red", 10, 64, 0);
        bot(2, "blue", 0, 64, 10);
        for (String mode : new String[] {"creative", "spectator"}) {
            players.clear();
            heard.clear();
            // the watcher first in the list, in the very place (a spectator looking through the player's eyes stands there)
            player(50, "blue", 0, 63, 0, mode);
            player(51, "red", 0, 63, 0, "survival");
            sound(0, 64, 1.5, 16, false);
            // the player's own sound, as with no watcher: news to its foes, not to its team
            assertEquals(List.of(2), who(), mode);
            // the player dead or farther off than its own sounds reach: the watcher's
            players.remove(1);
            heard.clear();
            player(52, "red", 0, 63, 0, "dead");
            player(53, "red", 0, 63, 5, "survival");
            sound(0, 64, 1.5, 16, false);
            assertEquals(List.of(), heard, mode);
        }
    }

    @Test
    void anAiMobsOwnHeardByItsFoesOnly() {
        bot(1, "red", 0, 64, 0);
        bot(2, "red", 10, 64, 0);
        bot(3, "blue", 0, 64, 10);
        bot(4, null, 10, 64, 10);
        sound(0, 64, 1.49, 16, false, "step");
        // 1 made it; 2 its side, 4 of none: no foe of red (no team: none fights it)
        assertEquals(List.of(3), who());
        assertEquals(List.of("step false true false"), seen);
        heard.clear();
        sound(0, 64, 1.5, 16, false);
        assertEquals(List.of(1, 2, 3, 4), who());
        // an AI mob's by a player too: the mob's (the player's team not asked of): blue's 3 hears it
        heard.clear();
        player(50, "blue", 0, 63, 1, "survival");
        sound(0, 64, 1.0, 16, false);
        assertEquals(List.of(3), who());
    }

    @Test
    void aPlayersOwnNoNewsToItsTeam() {
        bot(1, "red", 10, 64, 0);
        bot(2, "blue", 0, 64, 10);
        player(50, "red", 0, 63, 0, "survival");
        sound(0, 64, 1.99, 16, false, "step");
        assertEquals(List.of(2), who());
        assertEquals(List.of("step false false true"), seen);
        // the dead make no sound of their own: by a cow it is the cow's
        players.clear();
        heard.clear();
        player(51, "red", 0, 63, 0, "dead");
        creature(60, 0, 64, 1, false);
        sound(0, 64, 1.0, 16, true);
        assertEquals(List.of(), heard);
        sound(0, 64, 1.0, 16, false);
        assertEquals(List.of(1, 2), who());
        // a dead player by a creature's sound is no creature that made it
        living.clear();
        heard.clear();
        living.add(players.get(0));
        sound(0, 64, 1.0, 16, true);
        assertEquals(List.of(1, 2), who());
    }

    @Test
    void aShotLandingIsItsNearestOwnedShootersNoOwnerNoOne() {
        bot(1, "red", 10, 64, 0);
        bot(2, "blue", 0, 64, 10);
        Body red = player(50, "red", 50, 63, 50, "survival");
        Body blue = player(51, "blue", 60, 63, 60, "survival");
        Body watcher = player(52, null, 70, 63, 70, "creative");
        // the nearest with an owner: red's at 1 (blue's at 2, one with none at 0.5)
        shot(0, 64, 1, red);
        shot(0, 64, 2, blue);
        shot(0, 64, 0.5, null);
        sound(0, 64, 0, 16, false, "land");
        assertEquals(List.of(2), who());
        assertEquals(List.of("land false false true"), seen);
        // farther than SHOT_SOUND (a box SHOT_SOUND each way, then within it): none
        projectiles.clear();
        heard.clear();
        shot(2.9, 64, 0, blue);
        shot(2.5, 66.5, 0, red);
        sound(0, 64, 0, 16, false);
        assertEquals(List.of(1), who());
        // a creative player's: no one hears
        projectiles.clear();
        heard.clear();
        shot(0, 64, 1, watcher);
        sound(0, 64, 0, 16, false);
        assertEquals(List.of(), heard);
        // an AI mob's: its foes; a mob's not of the AI: everyone
        projectiles.clear();
        Bot b1 = (Bot) l.bots.get(1);
        shot(0, 64, 1, b1.body);
        sound(0, 64, 0, 16, false);
        assertEquals(List.of(2), who());
        projectiles.clear();
        heard.clear();
        shot(0, 64, 1, body(70, at(40, 64, 40)));
        sound(0, 64, 0, 16, false);
        assertEquals(List.of(1, 2), who());
    }

    @Test
    void aCreatureNobodyFightsMadeItNoNews() {
        bot(1, null, 10, 64, 0);
        creature(60, 0, 64, 1.49, false);
        sound(0, 64, 0, 16, true);
        assertEquals(List.of(), heard);
        // not a creature's sound (a block's, a blast's): heard
        sound(0, 64, 0, 16, false);
        assertEquals(List.of(1), who());
        // the cow 1.5 off, a stand's target, an AI mob or a player by it: heard
        living.clear();
        heard.clear();
        creature(61, 0, 64, 1.5, false);
        creature(62, 0, 64, 0.5, true);
        living.add(l.bots.get(1).body);
        sound(0, 64, 0, 16, true);
        assertEquals(List.of(1), who());
    }

    @Test
    void theBuffersGrowAndAreLetGo() {
        bot(1, null, 10, 64, 0);
        for (int i = 0; i < 20; i++) player(100 + i, null, 30 + i, 63, 30, "survival");
        for (int i = 0; i < 40; i++) creature(200 + i, 0.01 * i, 64, 0, false);
        for (int i = 0; i < 40; i++) shot(0.01 * i, 64, 2, null);
        sound(0, 64, 0, 16, true);
        // 20 players, 40 shots, 40 creatures past the first arrays: asked again into bigger ones (twice the count; the
        // creatures fit the one the shots grew), all let go (off())
        assertEquals(List.of(), heard);
        assertTrue(outs.stream().anyMatch(o -> o.length == 40), "players into 40");
        assertTrue(outs.stream().anyMatch(o -> o.length == 80), "shots into 80");
        assertTrue(asks <= 5, "asks " + asks);
    }

    @Test
    void threeDrawsTheEarsErrorAndTheEcho() {
        Bot b = bot(1, null, 0, 64, 0);
        // a target lost at 20 64 0: a sound from there keeps it known
        var c = b.memory.seen(7, 20, 64, 0, 1, 0);
        c.state = TargetMemory.State.LOST;
        c.lostX = 20;
        c.lostY = 64;
        c.lostZ = 0;
        int echoes = TargetMemory.echoes;
        gauss = 1;
        // 40 off: sigma 3.2, up 2 at most
        AiBotsBase.hear(b, 40, 64, 0, 40, 500, false, false, 0.08, 1);
        assertEquals(3, draws);
        var n = b.memory.noise();
        assertEquals(43.2, n.x, 1e-12);
        assertEquals(66, n.y, 1e-12);
        assertEquals(3.2, n.z, 1e-12);
        assertEquals(echoes, TargetMemory.echoes);
        // near: sigma the least, 1; echo within 2 sigma (ECHO_NEAR 3 at least)
        gauss = 0;
        AiBotsBase.hear(b, 22.9, 64, 0, 1, 800, true, true, 0.08, 1);
        assertEquals(echoes + 1, TargetMemory.echoes);
        assertTrue(b.memory.noise().loud && b.memory.noise().hurt);
        // keeps off: no echo
        AiBotsBase.heardKeeps = false;
        AiBotsBase.hear(b, 20, 64, 0, 1, 1000, false, true, 0.08, 1);
        assertEquals(echoes + 1, TargetMemory.echoes);
        // near: the error the least, a block
        gauss = 1;
        AiBotsBase.hear(b, 5, 64, 0, 1, 2000, false, false, 0.08, 1);
        assertEquals(6, b.memory.noise().x, 1e-12);
        assertEquals(1, b.memory.noise().z, 1e-12);
    }

    @Test
    void theEchoWithinTwoOfTheEarsErrors() {
        Bot b = bot(1, null, 0, 64, 0);
        var c = b.memory.seen(7, 20, 64, 0, 1, 0);
        c.state = TargetMemory.State.LOST;
        c.lostX = 20;
        c.lostY = 64;
        c.lostZ = 0;
        int echoes = TargetMemory.echoes;
        gauss = 1;
        // 40 off: sigma 3.2; it seems from 18.2 66 3.2, 3.67 from where it was lost: within 6.4, not 3.2
        AiBotsBase.hear(b, 15, 64, 0, 40, 500, false, false, 0.08, 1);
        assertEquals(echoes + 1, TargetMemory.echoes);
    }
}
