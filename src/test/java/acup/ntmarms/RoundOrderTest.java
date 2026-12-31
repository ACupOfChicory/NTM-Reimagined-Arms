package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;

/**
 * Who reads the number of NTM's round (BulletConfig.id) or its place in NTM's list (BulletConfig.configs). Both change
 * with NTM: on 1.1.0 the grenades' rounds come first, and "the first fitting one" became a grenade's fragment. A class
 * new here: a round is told by its field, its item or the gun's own list; a number only within one running game (NTM
 * sends its own the same way) or checked against what the gun takes.
 */
class RoundOrderTest {
    private static final String CONFIG = "com/hbm/items/weapon/sedna/BulletConfig";

    private static final Map<String, String> KNOWN = new TreeMap<>(Map.ofEntries(
            // a gun's saved choice and the menu's packet: only a round the gun takes (StaleRoundTest)
            Map.entry("AmmoLock", "configs"),
            Map.entry("AmmoLock$Selection", "configs"),
            Map.entry("AmmoLock$Shelf", "configs"),
            Map.entry("AmmoLockKey", "id"),
            Map.entry("ai/AiGunner$Guns", "configs"),
            // packets of one running game
            Map.entry("Tracers", "configs"),
            // what a belt has just fed, by the number NTM itself wrote on the gun; only a round the belt takes
            Map.entry("BalanceFinal$Reads", "configs"),
            // only the names of all there are
            Map.entry("HurtNamesCheck$Game", "configs"),
            Map.entry("mixin/MixinBulletServer", "id"),
            Map.entry("ExplosiveDamage$Reads", "id"),
            Map.entry("LegacyBullets", "id"),
            // a name for a round without an item, which no table has; a warning's text
            Map.entry("BalanceGuns$Reads", "id"),
            // a line in the log; the GL-54's wheel entry takes itself out of the list
            Map.entry("RadialMenu", "id"),
            Map.entry("ammo/Duplex", "id"),
            Map.entry("ammo/NuclearBmg", "id"),
            Map.entry("ammo/RubberSlug", "id"),
            Map.entry("shock/ShockAmmo", "id"),
            Map.entry("gl54/GrenadeType", "configs")));

    @Test
    void nobodyElseGoesByTheOrderOfNtmsRounds() throws Exception {
        Path root = Path.of(AmmoLock.class.getProtectionDomain().getCodeSource().getLocation().toURI()).resolve("acup/ntmarms");
        TreeMap<String, String> found = new TreeMap<>();
        try (var files = Files.walk(root)) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".class"))::iterator) {
                String reads = reads(f);
                if (!reads.isEmpty()) found.put(root.relativize(f).toString().replace('\\', '/').replace(".class", ""), reads);
            }
        }
        assertEquals(lines(KNOWN), lines(found));
    }

    private static String lines(Map<String, String> m) {
        StringBuilder s = new StringBuilder();
        m.forEach((k, v) -> s.append(k).append(' ').append(v).append('\n'));
        return s.toString();
    }

    private static String reads(Path file) throws IOException {
        ClassNode c = new ClassNode();
        new ClassReader(Files.readAllBytes(file)).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        TreeSet<String> out = new TreeSet<>();
        for (var m : c.methods) for (var i : m.instructions)
            if (i instanceof FieldInsnNode f && (f.owner.equals(CONFIG) || f.owner.equals("acup/ntmarms/gl54/GrenadeType"))
                    && (f.name.equals("id") || f.name.equals("configs"))) out.add(f.name);
        return String.join(" ", out);
    }
}
