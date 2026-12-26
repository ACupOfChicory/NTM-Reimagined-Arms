package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

/**
 * With the one balance a hit goes by the line of the round that was shot: each line of the table, from the shot to the
 * name its hurt asks the table by. That the game loads, shoots and tells of the same round is runCheckHurts' (NameCheck).
 */
class OwnLineTest {
    private static final class Reads extends BalanceFinalStep2Test.Reads {
        Reads(String gun, String round) {
            this.gun = gun;
            loaded = round;
        }

        @Override public String ammoName(Object config) { return (String) config; }
        @Override public boolean logOn() { return false; }
    }

    @BeforeEach
    void open() {
        HurtDoorBase.open(() -> true);
        assertTrue(HurtDoorBase.on());
    }

    @AfterEach
    void shut() {
        HurtDoorBase.open(null);
    }

    private static List<String[]> lines() throws java.io.IOException {
        List<String[]> out = new ArrayList<>();
        for (String s : Files.readAllLines(Path.of("src/main/resources/ntmgunfeel-one-balance.tsv"))) if (s.startsWith("shot\t")) out.add(s.split("\t"));
        assertTrue(out.size() > 300, out.size() + " lines");
        return out;
    }

    private static List<String> strangers(BiFunction<Reads, String, Object> shot) throws java.io.IOException {
        List<String> out = new ArrayList<>();
        for (String[] c : lines()) {
            Object bullet = shot.apply(new Reads(c[1], c[2]), c[2]);
            String pair = BalanceFinalBase.pairOf(bullet);
            HurtWhat what = pair == null ? null : HurtWhat.shot(pair, false, false);
            if (what == null || !what.name().equals(c[1]) || !what.ammo().equals(c[2])) out.add(c[1] + "." + c[2] + " as " + pair);
        }
        return out;
    }

    private static Object fired(Reads reads, String round) {
        Object bullet = new Object();
        BalanceFinalBase.fired(bullet, reads.shooter, BalanceFinalStep2Test.GUN, round, reads, reads::enabled);
        return bullet;
    }

    @Test
    void aShot() throws java.io.IOException {
        assertEquals(List.of(), strangers(OwnLineTest::fired));
    }

    /** a Duplex bullet weighs a share of another round and is still its own */
    @Test
    void aShareOfAnotherRound() throws java.io.IOException {
        assertEquals(List.of(), strangers((reads, round) -> {
            Object bullet = fired(reads, round);
            Body by = reads.shooter;
            BalanceFinalBase.shareOf(bullet, by, round, "another", 0.7F, reads, reads::enabled);
            return bullet;
        }));
    }

    /** the round loaded may be the other barrel's: the shot goes by its own, whatever the magazine says */
    @Test
    void theMagazineIsNotAsked() throws java.io.IOException {
        assertEquals(List.of(), strangers((reads, round) -> {
            reads.loaded = "g12";
            return fired(reads, round);
        }));
    }

    /** the check itself: a shot told by another round is seen */
    @Test
    void anotherRoundShows() throws java.io.IOException {
        List<String> wrong = strangers((reads, round) -> fired(reads, "g12"));
        assertTrue(wrong.contains("autoshotgun_shredder.g12_anthrax as autoshotgun_shredder.g12"), wrong.toString());
    }
}
