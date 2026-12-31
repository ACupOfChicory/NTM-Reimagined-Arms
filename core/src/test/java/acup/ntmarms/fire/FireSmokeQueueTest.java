package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

// The stream's smoke, made on the cubes' thread, reaches the game on the game's thread only, whole and in its order.
class FireSmokeQueueTest {
    private record Puff(boolean thick, double x, double y, double z, double vx, double vy, double vz) {
    }

    @Test
    void theGameGetsTheSmokeOnItsOwnThread() {
        var sim = new CpuCubesSim(64, false);
        var queue = new FireSmokeQueue();
        var made = new ArrayList<Puff>();
        var makers = new ArrayList<Thread>();
        var got = new ArrayList<Puff>();
        var takers = new ArrayList<Thread>();
        Random r = new Random(5);
        for (int frame = 0; frame < 50; frame++) {
            int puffs = r.nextInt(120);
            sim.begin(0.01F, frame * 0.01F, null, null, () -> {
                makers.add(Thread.currentThread());
                for (int i = 0; i < puffs; i++) {
                    var p = new Puff(r.nextBoolean(), r.nextDouble(), r.nextDouble(), r.nextDouble(), r.nextDouble(), r.nextDouble(), r.nextDouble());
                    made.add(p);
                    queue.smoke(p.thick, p.x, p.y, p.z, p.vx, p.vy, p.vz);
                }
            }, (cubes, level) -> { });
            sim.sync();
            queue.give((thick, x, y, z, vx, vy, vz) -> {
                takers.add(Thread.currentThread());
                got.add(new Puff(thick, x, y, z, vx, vy, vz));
            });
        }
        assertTrue(made.size() > 1000, "smoke made: " + made.size());
        assertEquals(made, got);
        assertTrue(makers.stream().noneMatch(t -> t == Thread.currentThread()), "the stream ran on this thread");
        assertTrue(takers.stream().allMatch(t -> t == Thread.currentThread()), "the game's smoke on another thread");
    }

    @Test
    void nothingIsGivenTwice() {
        var queue = new FireSmokeQueue();
        List<Double> got = new ArrayList<>();
        queue.smoke(true, 1, 0, 0, 0, 0, 0);
        queue.clear();
        queue.smoke(true, 2, 0, 0, 0, 0, 0);
        assertThrows(IllegalStateException.class, () -> queue.give((thick, x, y, z, vx, vy, vz) -> {
            throw new IllegalStateException();
        }));
        queue.smoke(true, 3, 0, 0, 0, 0, 0);
        queue.give((thick, x, y, z, vx, vy, vz) -> got.add(x));
        queue.give((thick, x, y, z, vx, vy, vz) -> got.add(x));
        assertEquals(List.of(3.0), got);
    }
}
