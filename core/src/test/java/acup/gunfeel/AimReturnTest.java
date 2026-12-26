package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.Random;

import org.junit.jupiter.api.Test;

// The way from a gun to a block and back with the aim key held, packet by packet: a client that sends the slot at the
// start of its tick and the gun keys at the end, a server that may take several of its ticks at once, and NTM's gun as
// GunBaseNTItem has it (handleKeybind, onEquip, inventoryTick) with MixinHoldAim's press and release
class AimReturnTest {
    private static final int GUN = 0, BLOCK = 1, OTHER = 2;

    private static final class Gun {
        boolean equipped, key, aims;

        void key(boolean down) {
            if (down) {
                aims = !key; // off, and NTM's toggle turns it on unless the key is marked down
            } else aims = false;
            key = down;
        }

        void tick(boolean held) {
            if (held && !equipped) key = false;
            equipped = held;
            if (!held) aims = false;
        }
    }

    private static final class Game {
        final boolean fixed;
        final AimReturn aim = new AimReturn();
        final Gun[] guns = {new Gun(), null, new Gun()};
        final Queue<Runnable> packets = new ArrayDeque<>();
        int slot = GUN, sentSlot = GUN, serverSlot = GUN;
        boolean key, sentKey;

        Game(boolean fixed) {
            this.fixed = fixed;
            guns[GUN].equipped = true;
        }

        // a client's tick: the wheel has turned before it, a number key works in the middle of it
        void client(int wheel, int number) {
            if (wheel >= 0) slot = wheel;
            if (slot != sentSlot) {
                int s = sentSlot = slot;
                packets.add(() -> serverSlot = s);
            }
            if (number >= 0) slot = number;
            boolean down = key && guns[slot] != null;
            if (down == sentKey) return;
            sentKey = down;
            packets.add(() -> {
                Gun held = guns[serverSlot];
                aim.key(down, held != null && held.equipped);
                if (held != null) held.key(down);
            });
        }

        void server() {
            while (!packets.isEmpty()) packets.remove().run();
            for (int i = 0; i < guns.length; i++) if (guns[i] != null) guns[i].tick(i == serverSlot);
            if (fixed && guns[serverSlot] != null && aim.take()) guns[serverSlot].key = guns[serverSlot].aims = true;
        }

        void ticks(int n) {
            for (int i = 0; i < n; i++) {
                client(-1, -1);
                server();
            }
        }

        void go(int to, boolean number) {
            client(number ? -1 : to, number ? to : -1);
        }
    }

    private static int returns(boolean fixed, boolean awayByNumber, boolean backByNumber) {
        int n = 0;
        for (int i = 0; i < 6; i++) {
            Game g = new Game(fixed);
            g.key = true;
            g.ticks(10);
            assertTrue(g.guns[GUN].aims);
            g.go(BLOCK, awayByNumber);
            g.server();
            g.ticks(10);
            assertFalse(g.guns[GUN].aims);
            g.go(GUN, backByNumber);
            g.server();
            g.ticks(40);
            if (g.guns[GUN].aims) n++;
            g.key = false;
            g.ticks(5);
            assertFalse(g.guns[GUN].aims, "the key let go");
        }
        return n;
    }

    // what the game itself counted on NTM NEXT 1.0.3 and 1.1.0 alike (HeldKeysStand)
    @Test
    void ntmAloneAimsAgainOneWayOfFour() {
        assertEquals(0, returns(false, false, false));
        assertEquals(0, returns(false, false, true));
        assertEquals(6, returns(false, true, false));
        assertEquals(0, returns(false, true, true));
    }

    @Test
    void theGunAimsAgainEveryWay() {
        for (int way = 0; way < 4; way++) assertEquals(6, returns(true, way >= 2, way % 2 == 1), "way " + way);
    }

    // any slots at any pace, the server up to five ticks late: over a block the held key aims, from gun to gun it does
    // not, let go it never does
    @Test
    void anyWayAtAnyPace() {
        Random random = new Random(7);
        for (int run = 0; run < 20000; run++) {
            Game g = new Game(true);
            g.key = true;
            g.ticks(8);
            boolean aims = true;
            int at = GUN;
            for (int i = 1 + random.nextInt(6); i > 0; i--) {
                int to = random.nextInt(3);
                g.go(to, random.nextBoolean());
                if (to != at) aims = to != BLOCK && at == BLOCK;
                at = to;
                for (int k = random.nextInt(5); k > 0; k--) {
                    g.client(-1, -1);
                    if (random.nextInt(3) == 0) g.server();
                }
                // a gun left and taken again before the server's tick was never put away
                g.client(-1, -1);
                g.server();
            }
            g.ticks(5);
            if (at != BLOCK) assertEquals(aims, g.guns[at].aims, "run " + run);
            g.key = false;
            g.ticks(5);
            for (Gun gun : g.guns) assertFalse(gun != null && gun.aims, "run " + run + ", the key let go");
        }
    }

    @Test
    void theKeyLetGoOverTheBlockAimsNothing() {
        Game g = new Game(true);
        g.key = true;
        g.ticks(5);
        g.go(BLOCK, false);
        g.ticks(5);
        g.key = false;
        g.ticks(5);
        g.go(GUN, true);
        g.ticks(10);
        assertFalse(g.guns[GUN].aims);
    }
}
