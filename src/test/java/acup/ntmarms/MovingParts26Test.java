package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.hbm.items.weapon.sedna.factory.XFactory12ga;

// What moves in NTM's guns, by the names of its animations' buses. A new one is a part that may move with no hand at it:
// only a trace of the game shows it (tools/part_check.py), so here the build stops until it is measured and written down.
class MovingParts26Test {
    private static final Path KNOWN = Path.of("src/test/pinned/moving-parts.txt");

    // animation field -> the buses in it, of every gun factory
    private static TreeMap<String, String> found() throws Exception {
        var out = new TreeMap<String, String>();
        Path at = Path.of(XFactory12ga.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (FileSystem jar = Files.isDirectory(at) ? null : FileSystems.newFileSystem(at);
             var files = Files.list((jar == null ? at : jar.getPath("/")).resolve("com/hbm/items/weapon/sedna/factory"))) {
            for (Path p : files.filter(f -> f.getFileName().toString().matches("(XFactory|Gun)\\w*\\.class")).toList()) {
                var n = new ClassNode();
                new ClassReader(Files.readAllBytes(p)).accept(n, ClassReader.SKIP_FRAMES);
                read(n, out);
            }
        }
        return out;
    }

    private static void read(ClassNode n, TreeMap<String, String> out) {
        for (MethodNode m : n.methods) if (m.name.equals("<clinit>")) for (var i : m.instructions) {
            if (!(i instanceof FieldInsnNode f) || !(f.getPrevious() instanceof InvokeDynamicInsnNode d)) continue;
            if (!f.desc.equals("Ljava/util/function/BiFunction;")) continue;
            var buses = new TreeSet<String>();
            strings(n, ((Handle) d.bsmArgs[1]).getName(), buses);
            out.put(n.name.substring(n.name.lastIndexOf('/') + 1) + "." + f.name, String.join(" ", buses));
        }
    }

    private static void strings(ClassNode n, String method, TreeSet<String> out) {
        for (MethodNode m : n.methods) if (m.name.equals(method)) for (var i : m.instructions) {
            if (i instanceof LdcInsnNode c && c.cst instanceof String s) out.add(s);
        }
    }

    @Test
    void everyMovingPartIsMeasured() throws Exception {
        List<String> now = new ArrayList<>();
        found().forEach((field, buses) -> now.add(field + ": " + buses));
        assertTrue(now.size() > 40, "NTM's animations are not found: " + now);
        if (System.getenv("PIN_UPDATE") != null) {
            Files.write(KNOWN, now);
            return;
        }
        var known = new TreeSet<>(Files.readAllLines(KNOWN));
        var fresh = new TreeSet<>(now);
        fresh.removeAll(known);
        if (!fresh.isEmpty()) fail("NTM moves parts nobody looked at: record the gun (-Ptrace -PtraceParts), run tools/part_check.py, give the part a hand"
                + " or a reason in tools/parts_alone.tsv, then PIN_UPDATE=1:\n" + String.join("\n", fresh));
        assertEquals(known, new TreeSet<>(now), "NTM has no such animation any more: PIN_UPDATE=1");
    }
}
