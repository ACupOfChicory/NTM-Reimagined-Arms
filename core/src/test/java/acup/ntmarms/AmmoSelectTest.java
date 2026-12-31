package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class AmmoSelectTest {
    private static final Object PLAYER = new Object(), STACK = new Object(), GUN = new Object(), MAG = new Object();
    private static final Object[] ROUNDS = {new Object(), new Object(), new Object()};

    static final class Shelf implements AmmoLockBase.Selection {
        final List<Object> log = new ArrayList<>();
        boolean gun, mag, accepted, idle, fromBag;
        int configs, busyAt, kind, reserve, rounds, capacity, next, beltType;
        Object current;
        Object read(String name, Object value) { log.add(name); return value; }
        int read(String name, int value) { log.add(name); return value; }
        boolean read(String name, boolean value) { log.add(name); return value; }
        @Override public Object mainHand(Object player) { assertEquals(PLAYER, player); return read("hand", STACK); }
        @Override public Object gun(Object stack) { assertEquals(STACK, stack); return read("gun", gun ? GUN : null); }
        @Override public int roundCount() { return read("roundCount", ROUNDS.length); }
        @Override public int configCount(Object gun) { assertEquals(GUN, gun); return read("configs", configs); }
        @Override public boolean idle(Object stack, int config) { return read("idle " + config, idle || config != busyAt); }
        @Override public Object primary(Object stack) { return read("primary", mag ? MAG : null); }
        @Override public Object round(int id) { return read("round " + id, ROUNDS[id]); }
        @Override public List<?> accepted(Object mag) { log.add("accepted"); return accepted ? List.of(ROUNDS) : List.of(); }
        @Override public int count(Object target, Object player) { log.add(target); return read("count", reserve); }
        @Override public void next(Object stack, int id) { log.add("next " + id); next = id; }
        @Override public boolean grenades(Object mag) { return kind == 0; }
        @Override public boolean belt(Object mag) { return kind == 1; }
        @Override public void beltType(Object stack, int id) { log.add("beltType " + id); beltType = id; }
        @Override public Object single(Object mag) { return kind == 2 ? MAG : null; }
        @Override public Object type(Object single, Object stack) { return read("type", current); }
        @Override public int amount(Object single, Object stack) { return read("amount", rounds); }
        @Override public int capacity(Object single, Object stack) { return read("capacity", capacity); }
        @Override public boolean fromBag(Object stack, Object single) { return read("fromBag", fromBag); }
        @Override public void unload(Object player, Object current, int rounds, boolean fromBag) {
            log.add("unload"); log.add(current); log.add(rounds); log.add(fromBag);
        }
        @Override public void amount(Object single, Object stack, int rounds) { log.add("amount " + rounds); this.rounds = rounds; }
        @Override public void type(Object single, Object stack, Object target) { log.add("setType"); log.add(target); current = target; }
        @Override public void reload(Object gun, Object player, Object stack, boolean down) { log.add("reload " + down); }
    }

    @Test
    @Timeout(10)
    void selectionSequencesMatchHeadReadAndWriteOrder() {
        Random random = new Random(987314);
        int[] edges = {Integer.MIN_VALUE, -1, 0, 1, 2, 3, 50, Integer.MAX_VALUE};
        Shelf a = new Shelf(), b = new Shelf();
        for (int i = 0; i < 12000; i++) {
            a.gun = b.gun = random.nextInt(8) != 0;
            a.mag = b.mag = random.nextInt(8) != 0;
            a.accepted = b.accepted = random.nextInt(5) != 0;
            a.idle = b.idle = random.nextInt(5) != 0;
            a.configs = b.configs = random.nextInt(5);
            a.busyAt = b.busyAt = random.nextInt(5);
            a.kind = b.kind = random.nextInt(4);
            a.reserve = b.reserve = edges[random.nextInt(edges.length)];
            a.capacity = b.capacity = edges[random.nextInt(edges.length)];
            a.fromBag = b.fromBag = random.nextBoolean();
            if (i % 5 == 0) {
                a.current = b.current = random.nextBoolean() ? null : ROUNDS[random.nextInt(3)];
                a.rounds = b.rounds = edges[random.nextInt(edges.length)];
            }
            int id = edges[random.nextInt(edges.length)];
            AmmoSelectOld.select(PLAYER, id, a);
            AmmoLockBase.select(PLAYER, id, b);
            assertEquals(a.log, b.log, "selection " + i);
            assertEquals(a.next, b.next);
            assertEquals(a.beltType, b.beltType);
            assertEquals(a.current, b.current);
            assertEquals(a.rounds, b.rounds);
            a.log.clear();
            b.log.clear();
        }
    }

    // the number comes from a client, which may send any
    @Test
    void aNumberTheGunDoesNotTakeChangesNothing() {
        for (int id : new int[] {Integer.MIN_VALUE, -1, 0, 1, 2, 3, Integer.MAX_VALUE}) for (int kind = 0; kind < 4; kind++) {
            Shelf p = new Shelf();
            p.gun = p.mag = p.idle = true; // it takes no round of the list
            p.configs = 1;
            p.kind = kind;
            p.reserve = 64;
            p.rounds = 5;
            p.capacity = 10;
            p.current = ROUNDS[1];
            AmmoLockBase.select(PLAYER, id, p);
            for (Object l : p.log) assertEquals(false, String.valueOf(l).matches("(next|beltType|amount|reload) .*|unload|setType|count"), id + ": " + p.log);
            assertEquals(5, p.rounds);
            assertEquals(ROUNDS[1], p.current);
        }
    }
}
