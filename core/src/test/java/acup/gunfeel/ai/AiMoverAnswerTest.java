package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.concurrent.CyclicBarrier;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

// A path search's answer on its way to the mob's tick (AiMoverBase.answered, on the AI's threads): the goal changed
// while a search ran, the two may end in either order before the next tick; the answer to the goal it has now stays.
class AiMoverAnswerTest {
    private static final PathSearch.Result NONE = null;

    private static AiMoverBase mover() {
        Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            throw new AssertionError(m.getName());
        });
        return new AiMoverBase(body) {
        };
    }

    @Test
    void anOldSearchEndingLastLeavesTheNewOnesAnswer() {
        AiMoverBase m = mover();
        m.answered(2, NONE);
        m.answered(1, NONE);
        assertEquals(2, m.taken());
        assertEquals(-1, m.taken());
    }

    @Test
    void theNewerTakesTheOldersPlace() {
        AiMoverBase m = mover();
        m.answered(1, NONE);
        m.answered(2, NONE);
        assertEquals(2, m.taken());
        // asked again for the same goal (the first took too long): the later answer
        m.answered(3, NONE);
        m.answered(3, NONE);
        assertEquals(3, m.taken());
        // taken already: an old one coming in late lies there till the tick throws it away
        m.answered(1, NONE);
        assertEquals(1, m.taken());
    }

    @Test
    void twoThreadsAtOnce() throws Exception {
        AiMoverBase m = mover();
        CyclicBarrier start = new CyclicBarrier(2), end = new CyclicBarrier(2);
        int rounds = 20_000;
        Thread old = new Thread(() -> {
            try {
                for (int i = 0; i < rounds; i++) {
                    start.await();
                    m.answered(2 * i, NONE);
                    end.await();
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        old.setDaemon(true);
        old.start();
        for (int i = 0; i < rounds; i++) {
            start.await();
            m.answered(2 * i + 1, NONE);
            end.await();
            assertEquals(2 * i + 1, m.taken(), "round " + i);
        }
    }
}
