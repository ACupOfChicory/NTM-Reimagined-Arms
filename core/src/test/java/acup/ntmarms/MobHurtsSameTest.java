package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtNumbers.Guard;
import acup.ntmarms.HurtDoorRule.Piece;
import acup.ntmarms.HurtDoorRule.Worn;
import acup.ntmarms.host.Body;

/** A mob's hurt as the game asks it, counted by core, is what 26.2's MobHurts and MobHealth counted: their code is kept here as it was. */
class MobHurtsSameTest {
    /** 26.2's MobHurts and MobHealth before the move */
    private static final class Old {
        /** the hurt's amount, and what is remembered of it: NaN for one with no least share */
        static float[] incoming(HurtDoorRule.Reads reads, Object source, HurtWhat what, String type, float amount) {
            var owner = reads.owner(source);
            if (owner != null) {
                double times = MobHurtRule.boost(HurtNumbers.get(), what, reads.worn(owner), reads.shocked(owner));
                if (times != 1) amount = (float) (amount * times);
            }
            return new float[] {amount, MobHurtRule.floored(type, what, owner != null) ? amount : Float.NaN};
        }

        static float damage(float came, float blocked, float invulnerable, float now) {
            float fresh = came - blocked - invulnerable;
            if (!(fresh > 0F)) return now;
            float left = (float) HurtRule.mob(HurtNumbers.get(), fresh, now);
            return left > now ? left : now;
        }

        static double more(String type, int near) {
            return (HurtDoorBase.on() ? MobHurtRule.health(HurtNumbers.get(), type, near) : 1) - 1;
        }

        static boolean same(@Nullable Double had, double more) {
            return had == null ? more == 0 : had == more;
        }

        static double reach(boolean nobody, boolean sees) {
            return nobody || sees ? 1 : MobHurtRule.WALL;
        }
    }

    private static final HurtWhat[] WHAT = {HurtWhat.shot("amat_subtlety.bmg50_sm", false, false), HurtWhat.shot("henry.m44_sp", false, true), HurtWhat.blade("desh_sword"),
            HurtWhat.once("grenade_he"), HurtWhat.turret("sentry.p9_fmj", false), HurtWhat.mob("zombie"), HurtWhat.burn("fire")};
    private static final String[] MOBS = {"zombie", "warden", "wither", "ender_dragon", "entity_glyphid_behemoth", "entity_mob_hunter_chopper", "entity_ufo", "entity_radiation_blaze", "cow"};

    private boolean on = true;

    @BeforeEach
    void open() {
        HurtDoorBase.open(() -> on);
        assertTrue(HurtDoorBase.on());
    }

    @AfterEach
    void shut() {
        HurtDoorBase.open(null);
    }

    private static Worn worn(String set, boolean whole, boolean charged) {
        Guard none = new Guard(0, 0, 0, 0);
        return new Worn(new Piece(set + "_helmet", none), new Piece(set + "_plate", none), new Piece(set + "_legs", none), new Piece(set + "_boots", none), whole, charged, false,
                0, 0, 0, 0, List.of());
    }

    private static HurtDoorRule.Reads reads(@Nullable Worn owner, boolean shocked) {
        Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            throw new AssertionError(m.getName());
        });
        return (HurtDoorRule.Reads) Proxy.newProxyInstance(HurtDoorRule.Reads.class.getClassLoader(), new Class<?>[] {HurtDoorRule.Reads.class}, (p, m, a) -> switch (m.getName()) {
            case "owner" -> owner == null ? null : body;
            case "worn" -> owner;
            case "shocked" -> shocked;
            default -> throw new AssertionError(m.getName());
        });
    }

    @Test
    void whatComesAndWhatIsLeft() {
        int boosted = 0, floored = 0, raised = 0;
        Worn[] sets = {null, Worn.NOTHING, worn("dnt", true, true), worn("dnt", true, false), worn("dnt", false, true), worn("fau", true, true), worn("bismuth", true, true), worn("steel", true, true)};
        for (Worn set : sets) for (boolean shocked : new boolean[] {false, true}) for (HurtWhat what : WHAT) for (String mob : MOBS) for (float damage : new float[] {0.4F, 7F, 133F}) {
            var reads = reads(set, shocked);
            float[] was = Old.incoming(reads, "a hurt", what, mob, damage);
            var is = MobHurtsBase.comes(reads, "a hurt", what, mob, damage);
            String at = what + " on " + mob + " by " + set;
            assertEquals(was[0], is.damage(), at);
            assertEquals(!Float.isNaN(was[1]), is.least(), at);
            if (is.damage() != damage) boosted++;
            if (!is.least()) continue;
            floored++;
            for (float blocked : new float[] {0F, 2F}) for (float spent : new float[] {0F, 6F}) for (float now : new float[] {0F, 0.1F, 3F, 200F}) {
                assertEquals(Old.damage(was[1], blocked, spent, now), MobHurtsBase.left(is.damage(), blocked, spent, now), at);
                if (MobHurtsBase.left(is.damage(), blocked, spent, now) > now) raised++;
            }
        }
        assertTrue(boosted > 10 && floored > 100 && raised > 100, boosted + " boosted, " + floored + " floored, " + raised + " raised");
    }

    @Test
    void theHealth() {
        int kept = 0;
        for (boolean open : new boolean[] {true, false}) {
            on = open;
            for (String mob : MOBS) {
                assertEquals(MobHurtRule.keeps(HurtNumbers.get(), mob), MobHurtsBase.keeps(mob), mob);
                if (MobHurtsBase.keeps(mob)) kept++;
                for (int near = 0; near < 5; near++) {
                    int players = near;
                    double more = Old.more(mob, near);
                    assertEquals(more, MobHurtsBase.more(mob, () -> players), mob);
                    for (Double had : new Double[] {null, 0.0, 0.5, more}) assertEquals(!Old.same(had, more), MobHurtsBase.changes(had, more), mob + ", " + had);
                }
            }
        }
        assertTrue(kept > 4, kept + " kept");
        // nobody counts the players with the door shut
        assertEquals(0, MobHurtsBase.more("wither", () -> {
            throw new AssertionError();
        }));
        MobHurtsBase.retuned();
        assertFalse(MobHurtsBase.retuned(), "the same numbers");
    }

    @Test
    void whoseTheNamelessAre() {
        for (boolean open : new boolean[] {true, false}) {
            on = open;
            MobHurtsBase.ufoRocket(() -> assertEquals(open ? new HurtDoorBase.Strike(HurtWhat.mob("entity_ufo"), true) : null, HurtDoorBase.strikeNow()));
            assertEquals(open, MobHurtsBase.pulses());
        }
        MobHurtsBase.pulse(() -> assertEquals(new HurtDoorBase.Strike(HurtWhat.mob("entity_radiation_blaze"), true), HurtDoorBase.strikeNow()));
        for (boolean nobody : new boolean[] {true, false}) for (boolean sees : new boolean[] {true, false}) assertEquals(Old.reach(nobody, sees), MobHurtsBase.reach(nobody || sees));
        assertEquals(MobHurtRule.MOST_RAD / 3, MobHurtsBase.mostRad(1 / 3.0), 1e-9);
    }
}
