package acup.ntmarms.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// The nuclear creeper's blast on 26.2: the whole of NTM's detonate goes through MiniNukeCloud.mobBlast with the
// griefing's answer for the creeper, the one NTM's own detonate asks for (MiniNukeGriefTest: what comes of it)
class MiniNukeCreeper26Test {
    private static final String DETONATE = "detonate(Lnet/minecraft/server/level/ServerLevel;)V", GRIEF = "net/neoforged/neoforge/event/EventHooks.canEntityGrief";

    private static ClassNode node(String type) throws IOException {
        try (var in = MiniNukeCreeper26Test.class.getResourceAsStream("/" + type + ".class")) {
            assertNotNull(in, type);
            ClassNode n = new ClassNode();
            new ClassReader(in).accept(n, 0);
            return n;
        }
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode x) out.add(x.owner + "." + x.name);
        return out;
    }

    @Test
    void theWholeBlastIsAskedAbout() throws IOException {
        ClassNode ntm = node("com/hbm/entity/mob/CreeperNuclearEntity"), mixin = node("acup/ntmarms/mixin/MixinMiniNukeCreeper");
        MethodNode detonate = ntm.methods.stream().filter(m -> (m.name + m.desc).equals(DETONATE)).findFirst().orElseThrow();
        assertTrue(calls(detonate).contains(GRIEF), "NTM's own blast asks the griefing");
        List<MethodNode> wraps = mixin.methods.stream().filter(m -> wrapped(m).equals(DETONATE)).toList();
        assertEquals(1, wraps.size(), "detonate is wrapped whole");
        List<String> ours = calls(wraps.getFirst());
        assertTrue(ours.contains(GRIEF), ours::toString);
        assertTrue(ours.indexOf(GRIEF) < ours.indexOf("acup/ntmarms/nuke/MiniNukeCloud.mobBlast"), ours::toString);
    }

    // the method a @WrapMethod names, "" for none
    private static String wrapped(MethodNode m) {
        List<AnnotationNode> all = new ArrayList<>();
        if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
        if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
        for (AnnotationNode a : all)
            if (a.desc.endsWith("/WrapMethod;")) return String.valueOf(((List<?>) a.values.get(a.values.indexOf("method") + 1)).getFirst());
        return "";
    }
}
