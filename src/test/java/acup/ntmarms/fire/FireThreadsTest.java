package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// What the fire does on which thread, read from the compiled classes: the stream's world runs on the cubes' thread and
// must not add to the game's particles, whose list has no lock; the frame gives them its smoke with that thread done.
class FireThreadsTest {
    private static ClassNode read(String name) throws IOException {
        try (InputStream in = FireThreadsTest.class.getClassLoader().getResourceAsStream("acup/ntmarms/fire/" + name + ".class")) {
            if (in == null) return null;
            ClassNode n = new ClassNode();
            new ClassReader(in).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return n;
        }
    }

    // the calls of a method, in the code's order
    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        return out;
    }

    @Test
    void theStreamsWorldAddsNoParticles() throws IOException {
        int worlds = 0;
        for (int i = 1; read("FireStreamClient$" + i) != null; i++) {
            ClassNode n = read("FireStreamClient$" + i);
            if (n.interfaces.stream().anyMatch(s -> s.endsWith("FireStreamDrops$World"))) worlds++;
            for (MethodNode m : n.methods)
                assertTrue(calls(m).stream().noneMatch(c -> c.endsWith(".addParticle")), n.name + "." + m.name + " adds to the game's particles");
        }
        assertEquals(1, worlds, "the stream's world");
    }

    @Test
    void theFrameGivesTheSmokeWithTheCubesThreadDone() throws IOException {
        List<String> frame = read("VoxelFire").methods.stream().filter(m -> m.name.equals("afterFeatures")).map(FireThreadsTest::calls).findFirst().orElseThrow();
        int sync = frame.indexOf("FireCubeSim.sync"), stream = frame.indexOf("FireStream.frame"), smoke = frame.indexOf("FireStreamClient.smoke");
        assertTrue(sync >= 0 && sync < stream && stream < smoke, frame.toString());
    }
}
