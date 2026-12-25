package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * The lasers that go through glass are looked up by name, and a name NTM has not is passed over in silence: a round NTM
 * adds or renames would only show as a beam stopped by a window.
 */
class BeamLasersTest {
    private static final String TWELVE_GAUGE = "com.hbm.items.weapon.sedna.factory.XFactory12ga";

    // the rounds of NTM's class, by its fields
    private static TreeSet<String> rounds(String owner) throws Exception {
        ClassNode c = new ClassNode();
        try (InputStream in = BeamLasersTest.class.getResourceAsStream("/" + owner.replace('.', '/') + ".class")) {
            assertNotNull(in, owner);
            new ClassReader(in).accept(c, ClassReader.SKIP_CODE);
        }
        TreeSet<String> out = new TreeSet<>();
        for (var f : c.fields) if (f.desc.equals("Lcom/hbm/items/weapon/sedna/BulletConfig;")) out.add(f.name);
        return out;
    }

    private static List<String> listed(String owner) {
        return Arrays.stream(BeamLasers.FIELDS).filter(r -> r[0].equals(owner)).flatMap(r -> Arrays.stream(r).skip(1)).toList();
    }

    @Test
    void everyListedRoundIsInTheTestedNtm() throws Exception {
        for (String[] row : BeamLasers.FIELDS) {
            TreeSet<String> gone = new TreeSet<>(Arrays.asList(row).subList(1, row.length));
            gone.removeAll(rounds(row[0]));
            assertEquals(new TreeSet<String>(), gone, row[0]);
        }
    }

    @Test
    void everyBeamOfTheShredderIsListed() throws Exception {
        TreeSet<String> beams = rounds(TWELVE_GAUGE);
        beams.removeIf(f -> !f.startsWith("g12_shredder"));
        assertEquals(beams, new TreeSet<>(listed(TWELVE_GAUGE)));
    }

    /** It goes off where it hits, a window too: not a beam of light. */
    @Test
    void theLaserGunMeetsGlass() {
        assertFalse(listed("com.hbm.items.weapon.sedna.factory.XFactoryRocket").contains("laser"));
    }
}
