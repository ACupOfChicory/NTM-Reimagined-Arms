package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.host.Body;

/** The blows between players as the game asks them, counted by core, are what 26.2's MeleeHits counted: its code is kept here as it was. */
class MeleeHitsSameTest {
    /** somebody of the game: its state, and all that was done to it */
    private static final class One {
        final String name;
        final boolean player;
        final UUID id;
        final Body body;
        final List<String> done = new ArrayList<>();
        boolean alive = true, removed, slows = true, charged = true;

        One(String name, boolean player, int id) {
            this.name = name;
            this.player = player;
            this.id = new UUID(7, id);
            body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
                case "equals" -> p == a[0];
                case "hashCode" -> System.identityHashCode(p);
                case "toString" -> name;
                case "player" -> player;
                case "living" -> true;
                case "alive" -> alive;
                case "removed" -> removed;
                case "uuid" -> this.id;
                default -> throw new AssertionError(m.getName());
            });
        }
    }

    private long now;

    /** 26.2's MeleeHits before the move */
    private final class Old {
        final MeleeRule rule = new MeleeRule(HurtNumbers::get);
        final Map<One, Long> stunned = new HashMap<>();
        MeleeRule.@Nullable Shell shellNow;

        void lands(MeleeRule.Shell shell, Runnable impact) {
            MeleeRule.Shell was = shellNow;
            shellNow = shell;
            try {
                if (HurtDoorBase.on()) HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.blade(MeleeRule.GAUNTLET), true), impact);
                else impact.run();
            } finally {
                shellNow = was;
            }
        }

        /** the amount that goes to the door, the cooldown */
        float[] incoming(One by, String item, float amount, double swing, double speed, double haste) {
            if (shellNow != null) return new float[] {shellNow.takes(amount), 0};
            double own = 20 / Math.max(0.1, speed), delay = own * haste;
            double pace = rule.pace(by.id, item, now, swing, own, delay / own);
            float[] out = {amount, 0};
            if (pace < 1) out[0] = rule.paced(item, amount, swing, pace);
            double rest = rule.rest(item, own);
            if (rest > 0) out[1] = (int) Math.round(rest);
            return out;
        }

        void lost(HurtDoorBase.Loss loss, @Nullable One by, One target, List<String> told) {
            if (loss.by() != HurtDoorBase.By.PLAYER || loss.what() == null || loss.what().of() != HurtWhat.Of.BLADE) return;
            if (by == null || !by.player) return;
            String item = loss.what().name();
            boolean stuns = rule.stuns(item);
            float drinks = rule.drinks(item, loss.health() + loss.yellow() + loss.shield());
            if (!stuns && drinks <= 0F || !rule.first(by.id, now) || !by.charged) return;
            if (drinks > 0F) told.add(by.name + " drinks " + drinks);
            if (stuns && target.alive && rule.stun(target.id, now)) stun(target, now + rule.stunTicks(), rule.stunSpeed(), told);
        }

        void stun(One target, long until, double times, List<String> told) {
            if (!target.slows) return;
            told.add(target.name + " slowed " + times);
            stunned.put(target, until);
        }

        void tick(boolean sweeps, List<String> told) {
            if (!stunned.isEmpty()) {
                boolean on = HurtDoorBase.on();
                for (Iterator<Map.Entry<One, Long>> it = stunned.entrySet().iterator(); it.hasNext();) {
                    var one = it.next();
                    if (on && !one.getKey().removed && now < one.getValue()) continue;
                    told.add(one.getKey().name + " freed");
                    it.remove();
                }
            }
            if (sweeps && HurtDoorBase.on()) rule.sweep(now);
        }
    }

    private final Old old = new Old();
    private final List<String> was = new ArrayList<>(), is = new ArrayList<>();
    private final Map<Body, One> all = new HashMap<>();
    private final MeleeHitsBase.Slowed game = new MeleeHitsBase.Slowed() {
        @Override public boolean slow(Body who, double times) {
            if (!all.get(who).slows) return false;
            is.add(all.get(who).name + " slowed " + times);
            return true;
        }

        @Override public void free(Body who) { is.add(all.get(who).name + " freed"); }

        @Override public long now(Body who) { return now; }
    };
    private boolean on = true;

    @BeforeEach
    void open() {
        HurtDoorBase.open(() -> on);
        assertTrue(HurtDoorBase.on());
        MeleeHitsBase.clear(game);
    }

    @AfterEach
    void shut() {
        on = true;
        MeleeHitsBase.clear(game);
        HurtDoorBase.open(null);
    }

    @Test
    void aLongFight() {
        Random r = new Random(1710);
        List<One> who = new ArrayList<>();
        for (int i = 0; i < 5; i++) who.add(new One("one" + i, i != 4, i));
        who.get(3).slows = false;
        for (One one : who) all.put(one.body, one);
        List<String> items = new ArrayList<>(List.of("air", "stick", MeleeRule.GAUNTLET, "ullapool_caber"));
        HurtNumbers n = HurtNumbers.get();
        for (String item : List.of("schrabidium_sword", "steel_sword", "diamond_sword", "netherite_axe", "shimmer_sledge", "cobalt_sword", "smashing_hammer",
                "starmetal_sword", "bismuth_axe", "volcanic_axe", "cmb_sword", "mace", "elec_sword", "schrabidium_hammer")) {
            assertTrue(n.bladeLine(item) != null, item);
            items.add(item);
        }
        var bys = HurtDoorBase.By.values();
        int slowed = 0, shells = 0;
        for (now = 0; now < 40_000; now++) {
            on = now % 5000 < 4600;
            String at = "tick " + now;
            One by = who.get(r.nextInt(5)), target = who.get(r.nextInt(5));
            by.charged = r.nextInt(8) != 0;
            target.alive = r.nextInt(8) != 0;
            target.removed = r.nextInt(300) == 0;
            String item = items.get(r.nextInt(items.size()));
            float amount = r.nextFloat() * 30F;
            double swing = r.nextDouble(), speed = 0.05 + r.nextDouble() * 4, haste = 0.5 + r.nextDouble();
            switch (r.nextInt(4)) {
                case 0 -> {
                    double own = MeleeHitsBase.delay(speed);
                    float[] a = old.incoming(by, item, amount, swing, speed, haste);
                    var b = MeleeHitsBase.blow(by.id, item, now, amount, swing, own, own * haste);
                    assertEquals(a[0], b.damage(), at);
                    assertEquals((int) a[1], b.rest(), at);
                }
                case 1 -> {
                    var loss = new HurtDoorBase.Loss(target.body, r.nextInt(3) == 0 ? bys[r.nextInt(bys.length)] : HurtDoorBase.By.PLAYER, r.nextInt(9) == 0 ? null : by.body,
                            r.nextInt(9) == 0 ? HurtWhat.once("mine_ap") : r.nextInt(9) == 0 ? null : HurtWhat.blade(item), true, r.nextFloat() * 3F, r.nextInt(2), 0F);
                    old.lost(loss, loss.striker() == null ? null : by, target, was);
                    var after = MeleeHitsBase.after(loss, game, b -> all.get(b).charged);
                    if (after != null) {
                        if (after.drinks() > 0F) is.add(all.get(after.by()).name + " drinks " + after.drinks());
                        if (after.stuns()) MeleeHitsBase.stun(after.target(), game);
                    }
                }
                case 2 -> {
                    var a = old.rule.shell(by.id, now);
                    var b = MeleeHitsBase.rule().shell(by.id, now);
                    old.lands(a, () -> MeleeHitsBase.lands(b, () -> {
                        assertEquals(HurtDoorBase.on(), HurtDoorBase.strikeNow() != null, at);
                        for (int i = 0; i < 4; i++) assertEquals(old.shellNow.takes(amount), MeleeHitsBase.ofShell(amount), at);
                    }));
                    assertTrue(Float.isNaN(MeleeHitsBase.ofShell(amount)));
                    shells++;
                }
                default -> {
                    if (r.nextInt(50) == 0) {
                        if (HurtDoorBase.on()) old.rule.forget(target.id);
                        MeleeHitsBase.back(target.id);
                    }
                }
            }
            old.tick(now % 200 == 0, was);
            MeleeHitsBase.tick(game, now, now % 200 == 0);
            // several freed in one tick come in the order of their hashes
            was.sort(null);
            is.sort(null);
            assertEquals(was, is, at);
            for (String s : is) if (s.contains("slowed")) slowed++;
            was.clear();
            is.clear();
        }
        assertTrue(shells > 1000 && slowed > 20, shells + " shells, " + slowed + " slowed");
    }

    @Test
    void theRest() {
        for (double up = -2; up < 2; up += 0.1) assertEquals(Math.min(up, MeleeRule.UP), MeleeHitsBase.thrown(up));
        for (boolean open : new boolean[] {true, false}) {
            on = open;
            MeleeHitsBase.blast("memespoon", () -> assertEquals(open ? HurtWhat.blade("memespoon") : null, HurtDoorBase.strikeNow() == null ? null : HurtDoorBase.strikeNow().what()));
        }
        on = true;
        for (boolean hurt : new boolean[] {true, false}) assertEquals(hurt, MeleeHitsBase.struck("fist", () -> {
            assertEquals(new HurtDoorBase.Strike(HurtWhat.blade("fist"), true), HurtDoorBase.strikeNow());
            return hurt;
        }));
    }

    /** 1.7.10's iron sword swings for 7, its axe for 6, its hammer for more than 26.2's most: whole ones are the table's */
    @Test
    void anotherEditionsSwings() {
        assertEquals(6, MeleeHitsBase.asTable("iron_sword", 7, 7), 1e-6);
        assertEquals(9, MeleeHitsBase.asTable("iron_axe", 6, 6), 1e-6);
        assertEquals(2048, MeleeHitsBase.asTable("schrabidium_hammer", 9000, 9000), 1e-3);
        // a critical, a weak one
        assertEquals(9, MeleeHitsBase.asTable("iron_sword", 10.5F, 7), 1e-6);
        assertEquals(7, MeleeHitsBase.asTable("steel_sword", 7, 7));
        // no plain swing, no line, no number
        assertEquals(7, MeleeHitsBase.asTable("ullapool_caber", 7, 7));
        assertEquals(5, MeleeHitsBase.asTable("a_stick", 5, 3));
        assertEquals(5, MeleeHitsBase.asTable("iron_sword", 5, 0));
        assertEquals(99, MeleeHitsBase.blastAsTable(113, 8), 1e-5);
        assertEquals(1, MeleeHitsBase.blastAsTable(1, 8));
    }
}
