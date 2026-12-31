package acup.ntmarms.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// NTM's clouds drawn after the fire (NtmClouds), against the Flywheel DE's jar carries: the mixins fit it, and the late
// part is what Flywheel's own render does.
class NtmCloudsMixinsTest {
    private static final String ENGINE = "dev/engine_room/flywheel/backend/engine/";
    private static final Map<String, byte[]> FLYWHEEL = new HashMap<>();

    @BeforeAll
    static void flywheel() throws IOException {
        ClassLoader cl = NtmCloudsMixinsTest.class.getClassLoader();
        String jar;
        try (InputStream in = cl.getResourceAsStream("com/hbm/blocks/ModBlocks.class")) {
            assertNotNull(in, "DE is on the tests' class path");
        }
        jar = cl.getResource("com/hbm/blocks/ModBlocks.class").getPath();
        try (var zip = new java.util.zip.ZipFile(new java.io.File(java.net.URI.create(jar.substring(0, jar.indexOf('!')).replace("+", "%2B"))))) {
            for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                if (!e.getName().matches("META-INF/jarjar/flywheel-.*\\.jar")) continue;
                ZipInputStream inner = new ZipInputStream(zip.getInputStream(e));
                for (ZipEntry i; (i = inner.getNextEntry()) != null; )
                    if (i.getName().endsWith(".class")) FLYWHEEL.put(i.getName().replace(".class", ""), inner.readAllBytes());
            }
        }
        assertTrue(FLYWHEEL.containsKey(ENGINE + "indirect/OitFramebuffer"), "Flywheel in DE's jar");
    }

    private static ClassNode node(String name) {
        byte[] bytes = FLYWHEEL.get(name);
        if (bytes == null) return HbmMixinPlugin.read(NtmCloudsMixinsTest.class.getClassLoader(), name);
        ClassNode n = new ClassNode();
        new ClassReader(bytes).accept(n, 0);
        return n;
    }

    private static ClassNode mixin(String name) {
        ClassNode n = HbmMixinPlugin.read(NtmCloudsMixinsTest.class.getClassLoader(), "acup/ntmarms/mixin/mc/" + name);
        assertNotNull(n, name);
        return n;
    }

    @Test
    void theMixinsFitTheFlywheelInsideDe() {
        for (String m : List.of("MixinNtmCloudsIndirect", "MixinNtmCloudsInstancing", "MixinNtmCloudsComposite")) {
            List<String> missing = new ArrayList<>();
            assertTrue(ForeignMixinPlugin.foreign(mixin(m)), m);
            assertEquals(List.of(), ForeignMixinPlugin.problems(mixin(m), NtmCloudsMixinsTest::node, missing), m);
            assertEquals(List.of(), missing, m);
        }
    }

    // the calls into Flywheel and the draw modes, in the code's order; iterators and the like are the loops' own
    private static List<String> steps(ClassNode of, String method, String self) {
        MethodNode m = of.methods.stream().filter(x -> x.name.equals(method)).findFirst().orElseThrow();
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode c && c.owner.startsWith("dev/engine_room/") || i instanceof MethodInsnNode d && d.owner.equals(self)) {
                MethodInsnNode c = (MethodInsnNode) i;
                out.add((c.owner.equals(self) ? "" : c.owner.substring(c.owner.lastIndexOf('/') + 1) + ".") + c.name);
            } else if (i instanceof FieldInsnNode f && f.owner.endsWith("$OitMode")) out.add(f.name);
        }
        return out;
    }

    @Test
    void theLatePartIsFlywheelsOwn() {
        for (String[] backend : new String[][] {{"MixinNtmCloudsIndirect", "indirect/IndirectDrawManager"},
                {"MixinNtmCloudsInstancing", "instancing/InstancedDrawManager"}}) {
            List<String> theirs = steps(node(ENGINE + backend[1]), "render", ENGINE + backend[1]);
            List<String> ours = steps(mixin(backend[0]), "ntmarms$drawClouds", "acup/ntmarms/mixin/mc/" + backend[0]);
            String from = "OitFramebuffer.prepare", to = "TextureBinder.resetLightAndOverlay";
            assertEquals(theirs.subList(theirs.indexOf(from), theirs.lastIndexOf(to) + 1), ours.subList(ours.indexOf(from), ours.indexOf(to) + 1), backend[1]);
            // and what render binds before its first draw
            List<String> binds = theirs.subList(0, theirs.indexOf(from)).stream().filter(s -> s.contains(".bind") && !s.endsWith("bindForCull") && !s.equals("GlProgram.bind")).toList();
            for (String s : binds) assertTrue(ours.indexOf(s) >= 0 && ours.indexOf(s) < ours.indexOf(from), backend[1] + ": " + s + " in " + ours);
        }
    }
}
