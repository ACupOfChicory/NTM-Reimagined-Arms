package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** NTM's base damages come with the world's data: after the balance first looked at them, and others in the next world. */
class BalanceGunsDataTest {
    /** its receivers keep the balance's numbers beside their own, as MixinReceiver's do */
    static final class Fake extends BalanceGunsShotTest.Fake {
        final ReceiverChange change = new ReceiverChange();
        float data = 20F;

        @Override public float damage(Object rec) { return change.damage(data); }
        @Override public void damage(Object rec, float v) { change.damage(data, v); }
        @Override public boolean own(Object rec) { change.clear(); return true; }
        @Override float baseDamage(Object rec, Object stack) { call("baseDamage", rec, stack); return change.damage(data); }
    }

    private static final String LINE = "test\t*\t-\t0\t0\t2\tdmg=40";
    private final Fake f = new Fake();
    private final Map<String, Object> saved = new HashMap<>();
    private ServerSettings.Snapshot remote;

    private static Field field(String name) throws ReflectiveOperationException {
        Field f = BalanceGunsBase.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void clear() throws ReflectiveOperationException {
        for (String name : List.of("SHOTS", "FROM", "BEFORE", "MAGS")) ((Map<?, ?>) field(name).get(null)).clear();
    }

    @BeforeEach
    void prepare() throws ReflectiveOperationException {
        remote = ServerSettings.remote();
        for (String name : List.of("table", "tableStamp", "lastPoll", "tableRemote", "tableGeneration", "shotsOf", "applied", "appliedTable")) saved.put(name, field(name).get(null));
        clear();
        field("applied").set(null, false);
        field("appliedTable").set(null, null);
    }

    @AfterEach
    void cleanup() throws ReflectiveOperationException {
        clear();
        for (var e : saved.entrySet()) field(e.getKey()).set(null, e.getValue());
        ServerSettings.useRemote(remote);
    }

    private static void settings(boolean on, String table) {
        ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of(BalanceKeys.KEY, on ? "arms" : "ntm"), Map.of(), table));
    }

    @Test
    void theBalanceTurnedOffGivesBackTheDamageOfNow() {
        settings(true, LINE);
        BalanceGunsBase.sync(f);
        assertEquals(40F, f.damage(f.r0));
        f.data = 30F;
        BalanceGunsBase.ntmChanged();
        BalanceGunsBase.sync(f);
        assertEquals(40F, f.damage(f.r0));
        settings(false, LINE);
        BalanceGunsBase.sync(f);
        assertEquals(30F, f.damage(f.r0));
    }

    // the balance's number was NTM's own then, and nothing had to be changed
    @Test
    void aDamageThatWasTheSameIsReplacedOnceItIsNot() {
        f.data = 40F;
        settings(true, LINE);
        BalanceGunsBase.sync(f);
        f.data = 30F;
        BalanceGunsBase.ntmChanged();
        BalanceGunsBase.sync(f);
        assertEquals(40F, f.damage(f.r0));
    }

    @Test
    void thePairsAreWorkedOutOfTheNewDamage() {
        settings(true, "test\ta\t2\t0\t0");
        BalanceGunsBase.pair(f.gun, f.a, f);
        f.calls.clear();
        BalanceGunsBase.pair(f.gun, f.a, f);
        assertFalse(f.calls.stream().anyMatch(c -> c.startsWith("baseDamage")), "kept");
        BalanceGunsBase.ntmChanged();
        BalanceGunsBase.pair(f.gun, f.a, f);
        assertTrue(f.calls.stream().anyMatch(c -> c.startsWith("baseDamage")), "worked out anew");
    }

    @Test
    void theServerIsToldWhatBecomesOfItsNumbers() {
        settings(true, LINE);
        assertNull(BalanceGunsBase.changedByData(List.of()));
        String line = BalanceGunsBase.changedByData(List.of("test", "other", "third"));
        assertTrue(line.contains("of 3 NTM guns; 1 of them"), line);
        settings(false, LINE);
        line = BalanceGunsBase.changedByData(List.of("test", "other"));
        assertTrue(line.contains("of 2 NTM guns; 0 of them"), line);
        assertFalse(line.contains("multipliers"), line);
    }
}
