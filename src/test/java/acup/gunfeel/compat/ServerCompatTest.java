package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

// The check of an untested NTM on a dedicated server, which has NTM's client classes but none of Minecraft's: the same
// systems go off there as in single player with the same NTM, neither more (the server's balance and AI went off for
// Minecraft's missing client classes) nor less (its players' clients would have a system off that the server runs).
class ServerCompatTest {
    static MixinProbe.Classes client, mixins;
    static List<String> api;

    @BeforeAll
    static void read() throws IOException {
        client = CompatTest.classes();
        Map<String, ClassNode> cache = new HashMap<>();
        mixins = m -> cache.computeIfAbsent(m, CompatTest.mixins()::get);
        api = CompatTest.api();
    }

    // in the client's package on 1.21.1, but Minecraft's MenuProvider extends it, so a server has it
    private static final String MENU = "net/neoforged/neoforge/client/extensions/IMenuProviderExtension";

    // the classes a dedicated server does not have
    static MixinProbe.Classes server(MixinProbe.Classes all) {
        return n -> n.startsWith("net/minecraft/client/") || n.startsWith("com/mojang/blaze3d/")
                || n.startsWith("net/neoforged/neoforge/client/") && !n.equals(MENU) ? null : all.get(n);
    }

    @Test
    void anNtmThatFitsTurnsNothingOffOnAServer() {
        assertNotNull(client.get("net/minecraft/client/multiplayer/ClientLevel"), "the client's classes are on the test's classpath");
        assertNull(server(client).get("net/minecraft/client/multiplayer/ClientLevel"));
        Compat.Result r = HbmMixinPlugin.evaluate(mixins, server(client), api);
        assertNotNull(r);
        assertEquals(Map.of(), r.off());
        assertEquals(Map.of(), r.skipped());
    }

    // NTM renames, one at a time, each method the mod's mixins go into, the server's and the client's
    @Test
    void anNtmThatDoesNotFitTurnsTheSameOffOnBothSides() throws IOException {
        Set<String> broken = new LinkedHashSet<>();
        for (String m : CompatTest.intoNtm()) {
            ClassNode mixin = mixins.get(m);
            for (String t : MixinProbe.targets(mixin)) for (String s : selectors(mixin)) {
                MixinProbe.Classes doctored = renamed(t, s, client);
                if (doctored == null || !broken.add(t + "." + s)) continue;
                Compat.Result single = HbmMixinPlugin.evaluate(mixins, doctored, api);
                Compat.Result server = HbmMixinPlugin.evaluate(mixins, server(doctored), api);
                assertFalse(single.off().isEmpty(), t + "." + s + " renamed and nothing goes off");
                assertEquals(single.off().keySet(), server.off().keySet(), "single player and the server, " + t + "." + s + " renamed");
            }
        }
        assertTrue(broken.size() > 100, "methods renamed: " + broken.size());
    }

    // the same for each method and field of NTM's that the mod's own code calls
    @Test
    void aCallThatIsGoneIsGoneOnBothSides() {
        int gone = 0;
        for (String line : new LinkedHashSet<>(api)) {
            String[] p = line.split(" ");
            String declares = p.length < 5 ? null : declares(p);
            if (declares == null) continue;
            ClassNode c = HbmMixinPlugin.read(ServerCompatTest.class.getClassLoader(), declares);
            for (MethodNode m : c.methods) if (p[1].equals("method") && m.name.equals(p[3]) && m.desc.equals(p[4])) m.name = "renamed";
            for (FieldNode f : c.fields) if (p[1].equals("field") && f.name.equals(p[3])) f.name = "renamed";
            MixinProbe.Classes doctored = n -> n.equals(declares) ? c : client.get(n);
            Set<Feature> single = ApiProbe.missing(List.of(line), doctored).keySet();
            assertEquals(single, ApiProbe.missing(List.of(line), server(doctored)).keySet(), "single player and the server, without " + line);
            gone += single.size();
        }
        assertTrue(gone > 500, "calls gone: " + gone);
    }

    // the class of NTM's that has the line's member, the owner or one it extends
    private static String declares(String[] p) {
        for (String n = p[2]; n != null && n.startsWith("com/hbm/"); ) {
            ClassNode c = client.get(n);
            if (c == null) return null;
            if (c.methods.stream().anyMatch(m -> p[1].equals("method") && m.name.equals(p[3]) && m.desc.equals(p[4]))
                    || c.fields.stream().anyMatch(f -> p[1].equals("field") && f.name.equals(p[3]))) return n;
            n = c.superName;
        }
        return null;
    }

    static Set<String> selectors(ClassNode mixin) {
        Set<String> out = new LinkedHashSet<>();
        for (MethodNode h : mixin.methods) for (String kind : MixinProbe.INJECTORS) {
            AnnotationNode a = MixinProbe.methodAnn(h, "injection/" + kind + ";");
            if (a != null) for (Object s : MixinProbe.list(MixinProbe.value(a, "method"))) out.add((String) s);
        }
        return out;
    }

    // NTM with the methods the selector names renamed in that class; null when it names none (or a constructor)
    static MixinProbe.Classes renamed(String owner, String selector, MixinProbe.Classes ntm) {
        ClassNode c = HbmMixinPlugin.read(ServerCompatTest.class.getClassLoader(), owner);
        if (c == null) return null;
        List<MethodNode> found = MixinProbe.select(c, selector);
        if (found.isEmpty() || found.get(0).name.startsWith("<")) return null;
        for (MethodNode m : found) m.name += "Renamed";
        Map<String, ClassNode> one = new HashMap<>(Map.of(owner, c));
        return n -> one.getOrDefault(n, ntm.get(n));
    }
}
