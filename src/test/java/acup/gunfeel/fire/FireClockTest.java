package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

// The client's fire goes by the client's own ticks: the world's time is set by the server (a tick back, five on), and by
// it every lingering fire was taken for gone and lit anew at once, a burning body's went out, a Daybreaker's shot jumped.
// Read from the compiled classes.
class FireClockTest {
    // the stand's own times are the world's: its hits are compared with the server's
    private static final Set<String> STANDS = Set.of("FireStream.gone");

    private final Set<String> world = new TreeSet<>(), own = new TreeSet<>(), counted = new TreeSet<>();

    private void read(String name) throws IOException {
        ClassNode n = new ClassNode();
        try (InputStream in = FireClockTest.class.getClassLoader().getResourceAsStream("acup/gunfeel/fire/" + name + ".class")) {
            new ClassReader(in).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        for (var m : n.methods) for (var i : m.instructions) {
            String at = name + "." + m.name;
            if (i instanceof MethodInsnNode c && c.name.equals("getGameTime") && !STANDS.contains(at)) world.add(at);
            if (i instanceof FieldInsnNode f && f.name.equals("ticks") && f.owner.endsWith("/VoxelFire")) {
                if (f.getOpcode() == Opcodes.GETSTATIC) own.add(at);
                else if (!m.name.equals("<clinit>")) counted.add(at);
            }
        }
    }

    @Test
    void theClientsFireDoesNotReadTheWorldsTime() throws IOException {
        for (String c : new String[] {"VoxelFire", "FireStream", "FireStream$Shot", "FireStream$Flights", "FireStreamClient"}) read(c);
        assertEquals(Set.of(), world, "these read the world's time");
        for (String m : new String[] {"VoxelFire.puddle", "VoxelFire.puddles", "VoxelFire.serverFlame", "VoxelFire.vanillaBurning", "VoxelFire.mobs",
                "FireStream.aim", "FireStream.aims", "FireStream.tick", "FireStream.burst", "FireStream.frame", "FireStream$Flights.time"})
            assertTrue(own.contains(m), m + " reads the client's ticks: " + own);
        assertEquals(1, counted.size(), "the ticks are counted in one place: " + counted);
    }
}
