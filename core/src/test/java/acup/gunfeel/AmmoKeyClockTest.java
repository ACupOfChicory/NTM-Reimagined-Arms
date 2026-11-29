package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class AmmoKeyClockTest {
    static final class Menu implements AmmoKeyClock.Menu {
        final List<String> log = new ArrayList<>();
        boolean open, same = true, screen, opens = true;
        @Override public boolean isOpen() { log.add("isOpen"); return open; }
        @Override public boolean sameGun() { log.add("sameGun"); return same; }
        @Override public boolean screenOpen() { log.add("screen"); return screen; }
        void open() { log.add("open"); open = opens; }
        void close() { log.add("close"); open = false; }
        void lock() { log.add("lock"); }
    }

    @Test
    @Timeout(10)
    void sequencesMatchHeadIncludingFailedOpenAndGunChanges() {
        Random random = new Random(921874);
        long[] jumps = {0, 1, 249, 250, 251, -1, 500, Long.MAX_VALUE, Long.MIN_VALUE};
        for (int run = 0; run < 40; run++) {
            AmmoKeyClock clock = new AmmoKeyClock();
            AmmoKeyClockOld old = new AmmoKeyClockOld();
            Menu a = new Menu(), b = new Menu();
            long now = 0;
            for (int i = 0; i < 500; i++) {
                boolean down = random.nextBoolean(), gun = random.nextInt(5) != 0;
                a.same = b.same = random.nextInt(5) != 0;
                a.screen = b.screen = random.nextInt(5) == 0;
                a.opens = b.opens = random.nextBoolean();
                if (random.nextInt(6) == 0) a.open = b.open = random.nextBoolean();
                now += jumps[random.nextInt(jumps.length)];
                old.tick(down, gun, now, a);
                if (clock.close(gun, b) == AmmoKeyClock.CLOSE) b.close();
                if (clock.press(down, gun, now) == AmmoKeyClock.OPEN) b.open();
                int action = clock.release(down, gun, b);
                if (action == AmmoKeyClock.CLOSE) b.close();
                else if (action == AmmoKeyClock.LOCK) b.lock();
                clock.finish(down);
                assertEquals(a.log, b.log, "run " + run + " tick " + i);
                assertEquals(a.open, b.open);
                a.log.clear();
                b.log.clear();
            }
        }
    }
}
