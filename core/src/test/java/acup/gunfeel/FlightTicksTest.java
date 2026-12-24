package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * The client's flight time and its poses with a server that falls behind: a client at 20 ticks and 60 frames a second,
 * the server's time taken up once in 20 of the server's ticks, as the game does. Beside each, the same on the level's
 * game time, which stands: what this count is for.
 */
class FlightTicksTest {
    private static final int FRAMES = 3; // a tick
    private static final int SECONDS = 60;

    /** the client's level time by the server's word, and its own count */
    private static final class Client {
        final FlightTicks own = new FlightTicks();
        final double serverRate;
        long tick, gameTime = 1000, synced;

        Client(double serverRate) {
            this.serverRate = serverRate;
        }

        void tick(boolean paused, boolean runs) {
            if (!paused && runs) gameTime++;
            own.tick(paused, runs);
            if (paused || !runs) return;
            tick++;
            long server = (long) (tick * serverRate / 20);
            if (server / 20 != synced) {
                synced = server / 20;
                gameTime = 1000 + server;
            }
        }
    }

    /** the longest the flight clock stands, in ticks; it never goes back */
    private static double longestStand(double serverRate, boolean own) {
        var client = new Client(serverRate);
        var clock = new BulletClock();
        double last = clock.sample(own ? client.own.now() : client.gameTime, 0), stood = 0, longest = 0;
        for (int i = 0; i < SECONDS * 20; i++) {
            client.tick(false, true);
            for (int f = 0; f < FRAMES; f++) {
                double now = clock.sample(own ? client.own.now() : client.gameTime, f / (double) FRAMES);
                assertTrue(now >= last, "never back");
                stood = now > last ? 0 : stood + 1.0 / FRAMES;
                longest = Math.max(longest, stood);
                last = now;
            }
        }
        return longest;
    }

    @Test void theFlightDoesNotStandWithASlowServer() {
        for (double rate : new double[] {20, 19, 15, 10, 5}) assertTrue(longestStand(rate, true) <= 1, "server at " + rate);
        assertTrue(longestStand(10, false) > 15, "the level's time stands most of a second at 10");
        assertTrue(longestStand(5, false) > 50, "and 3 seconds at 5");
    }

    /** poses of one mob drawn each frame that go to the server in a minute */
    private static int poses(double serverRate, boolean own) {
        var client = new Client(serverRate);
        int[] sent = {0};
        UUID id = new UUID(1, 2);
        var port = new ModelHitClientBase.Port<Object>() {
            @Override public UUID uuid(Object e) { return id; }
            @Override public boolean eligible(Object e) { return true; }
            @Override public boolean smoke() { return false; }
            @Override public void put(Object e, float yaw, List<ModelBox> rendered) { }
            @Override public void captured(Object e, List<ModelBox> rendered, String source) { }
            @Override public void rejected(Object e, String source, int cubes, List<ModelBox> filtered) { fail("a good pose refused"); }
            @Override public void sendMesh(ModelMesh mesh) { }
            @Override public void sendPose(Object e, double ox, double oy, double oz, float yaw, List<ModelBox> boxes) { sent[0]++; }
            @Override public void sent(Object e, String source, int cubes, long tick) { }
        };
        var base = new ModelHitClientBase<Object>(2, 16, 5, 128);
        var box = List.of(new ModelBox("body", 0, 1, 0, .25, 0, 0, 0, .5, 0, 0, 0, .125, 0));
        Object mob = new Object();
        for (int i = 0; i < SECONDS * 20; i++) {
            client.tick(false, true);
            for (int f = 0; f < FRAMES; f++) {
                long now = own ? client.own.now() : client.gameTime;
                base.frame();
                assertTrue(base.publish(port, mob, 0F, box, 1, "test", 0, 0, 0, 0, 0, 0, 16, now));
                base.sync(port, now);
            }
        }
        return sent[0];
    }

    @Test void posesGoOutEvenlyWithASlowServer() {
        for (double rate : new double[] {20, 10, 5}) assertEquals(SECONDS * 10, poses(rate, true), 1, "server at " + rate);
        assertTrue(poses(10, false) < SECONDS * 7, "on the level's time they stop with it");
    }

    @Test void pausedAndFrozenItStands() {
        var ticks = new FlightTicks();
        for (int i = 0; i < 5; i++) ticks.tick(false, true);
        for (int i = 0; i < 40; i++) ticks.tick(true, true);
        for (int i = 0; i < 40; i++) ticks.tick(false, false);
        assertEquals(5, ticks.now());
        ticks.tick(false, true);
        assertEquals(6, ticks.now());
    }
}
