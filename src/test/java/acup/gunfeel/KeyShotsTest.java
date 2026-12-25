package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.JarURLConnection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarFile;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

// A gun fires by NTM's common click or held burst, where the crawl and the sprint are asked about, or by an action of
// its own key: every such action in NTM's jar has to be one KeyShots knows, or the gun fires past both rules
class KeyShotsTest {
    private static final String GUNS = "com/hbm/items/weapon/sedna/";
    private static final Set<String> COMMON = Set.of(GUNS + "factory/Lego.clickReceiver", GUNS + "factory/GunStateDecider.deciderAutoRefire");

    // "XFactory10ga.LAMBDA_DOUBLE_SECONDARY": the field whose lambda fires a receiver; a method that is no field's lambda by its own name
    private static Set<String> firing() throws Exception {
        var at = (JarURLConnection) KeyShotsTest.class.getClassLoader().getResource(GUNS + "Receiver.class").openConnection();
        Set<String> out = new TreeSet<>();
        try (JarFile jar = new JarFile(at.getJarFileURL().getPath())) {
            for (var e : (Iterable<java.util.jar.JarEntry>) jar.stream()::iterator) {
                if (!e.getName().startsWith("com/hbm/") || !e.getName().endsWith(".class")) continue;
                byte[] b = jar.getInputStream(e).readAllBytes();
                if (!new String(b, java.nio.charset.StandardCharsets.ISO_8859_1).contains("getOnFire")) continue;
                ClassNode n = new ClassNode();
                new ClassReader(b).accept(n, ClassReader.SKIP_DEBUG);
                Map<String, String> fields = new TreeMap<>();
                for (var m : n.methods) if (m.name.equals("<clinit>")) for (var i : m.instructions)
                    if (i instanceof FieldInsnNode f && f.getPrevious() instanceof InvokeDynamicInsnNode d) fields.put(((Handle) d.bsmArgs[1]).getName(), f.name);
                for (var m : n.methods) for (var i : m.instructions)
                    if (i instanceof MethodInsnNode c && c.owner.equals(GUNS + "Receiver") && c.name.equals("getOnFire") && !COMMON.contains(n.name + "." + m.name))
                        out.add(n.name.substring(n.name.lastIndexOf('/') + 1) + "." + fields.getOrDefault(m.name, m.name));
            }
        }
        return out;
    }

    // NTM's fields a class of the mod reads, as firing() names them
    private static Set<String> reads(String type) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = KeyShotsTest.class.getResourceAsStream("/acup/gunfeel/" + type + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        Set<String> out = new TreeSet<>();
        for (var m : n.methods) for (var i : m.instructions)
            if (i instanceof FieldInsnNode f && f.owner.startsWith(GUNS)) out.add(f.owner.substring(f.owner.lastIndexOf('/') + 1) + "." + f.name);
        return out;
    }

    @Test
    void everyActionThatFiresIsKnown() throws Exception {
        Set<String> firing = firing();
        assertFalse(firing.isEmpty());
        firing.removeAll(reads("KeyShots"));
        assertEquals(Set.of(), firing, "these fire past the crawl and the sprint");
    }
}
