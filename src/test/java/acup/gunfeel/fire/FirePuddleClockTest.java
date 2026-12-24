package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

// A lingering fire's life goes by the client's own ticks: the world's time is set by the server (a tick back, five on),
// and by it every fire was taken for gone and lit anew at once. Read from the compiled class.
class FirePuddleClockTest {
    private static final Set<String> LIFE = Set.of("puddle", "puddles", "walls", "changed");

    @Test
    void theLingeringFiresDoNotReadTheWorldsTime() throws IOException {
        ClassNode n = new ClassNode();
        try (InputStream in = FirePuddleClockTest.class.getClassLoader().getResourceAsStream("acup/gunfeel/fire/VoxelFire.class")) {
            new ClassReader(in).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        Set<String> world = new TreeSet<>(), own = new TreeSet<>();
        int counted = 0;
        for (var m : n.methods) for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c && c.name.equals("getGameTime") && LIFE.contains(m.name)) world.add(m.name);
            if (i instanceof FieldInsnNode f && f.name.equals("ticks") && f.owner.endsWith("/VoxelFire")) {
                if (f.getOpcode() == Opcodes.GETSTATIC && LIFE.contains(m.name)) own.add(m.name);
                if (f.getOpcode() == Opcodes.PUTSTATIC && !m.name.equals("<clinit>")) counted++;
            }
        }
        assertEquals(Set.of(), world, "these read the world's time");
        assertEquals(new TreeSet<>(LIFE), own, "these read the client's ticks");
        assertEquals(1, counted, "the ticks are counted in one place");
    }
}
