package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

// NTM's blast puffs at no more than MAX of its blocks, spread evenly over all of them.
class BlastParticlesTest {
    @Test
    void capEvenly() {
        List<Integer> few = List.of(1, 2, 3);
        assertSame(few, BlastParticles.cap(few));
        List<Integer> many = new ArrayList<>();
        for (int i = 0; i < 26_000; i++) many.add(i);
        List<Integer> capped = BlastParticles.cap(many);
        assertEquals(BlastParticles.MAX, capped.size());
        assertEquals(0, capped.get(0));
        assertEquals((int) (1499L * 26_000 / BlastParticles.MAX), capped.get(1499));
    }

    // the same blocks where NTM's loop reads them by their place in the packet
    @Test
    void takenByPlace() {
        for (int i = 0; i < BlastParticles.MAX; i++) assertEquals(i, BlastParticles.taken(i, BlastParticles.MAX));
        int last = -1;
        for (int i = 0; i < BlastParticles.MAX; i++) {
            int at = BlastParticles.taken(i, 131_069);
            assertTrue(at > last && at < 131_069, "step " + i + " takes " + at);
            last = at;
        }
        assertTrue(last > 131_069 - 131_069 / BlastParticles.MAX - 2, "to the end of the blast: " + last);
    }
}
