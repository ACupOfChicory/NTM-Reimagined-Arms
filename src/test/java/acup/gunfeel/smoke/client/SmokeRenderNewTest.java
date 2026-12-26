package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

// What SmokeRender makes in a frame with the volume: nothing of its own but an AABB a cloud (Frustum takes only that) and
// what an error throws. Lambdas without captures are made once (LambdaMetafactory hands the same one back each time);
// a capturing one or a string put together would be made each frame.
class SmokeRenderNewTest {
    // the frame's methods: afterOpaque, afterWeather and what they call of SmokeRender
    static final Set<String> FRAME = Set.of("afterOpaque", "afterWeather", "afterLevel", "lay", "marchAndLay", "inView", "projView", "copyPart", "scissor",
            "foldLayers", "layer", "fold", "bindLayers", "alphaPass", "chainTarget", "bindMarch", "timerBegin", "mark", "wanted",
            "slicesWanted", "quality", "divisor", "frame", "release");
    // what each may make: its own new, by type
    static final Map<String, Set<String>> ALLOWED = Map.of(
            "inView", Set.of("net/minecraft/world/phys/AABB"),
            "marchAndLay", Set.of("java/lang/IllegalStateException"));

    // calls that make what they return: Optional.of, and the forms of core's march without an array given (each a new
    // array; the frame's are the forms that fill one)
    static final Set<String> MAKING = Set.of(
            "java/util/Optional.of(Ljava/lang/Object;)Ljava/util/Optional;",
            "acup/gunfeel/smoke/client/SmokeMarch.copyCorner([III)[I",
            "acup/gunfeel/smoke/client/SmokeRender.copyCorner([III)[I",
            "acup/gunfeel/smoke/client/SmokeMarch.screenRect(Ljava/util/List;Lorg/joml/Matrix4f;DDDIII)[I",
            "acup/gunfeel/smoke/client/SmokeMarch.worldBox(Lacup/gunfeel/smoke/SmokeCloud;)[D",
            "acup/gunfeel/smoke/client/SmokeMarch.cells(Lacup/gunfeel/smoke/SmokeCloud;)[I",
            "acup/gunfeel/smoke/client/SmokeMarch.union([[D[I)[D",
            "acup/gunfeel/smoke/client/SmokeMarch.groups([[DDDD)[[I",
            "acup/gunfeel/smoke/SmokeGrid.box()[I");

    @Test void aFrameMakesNoArraysNorObjects() throws Exception {
        ClassNode c = new ClassNode();
        try (var in = SmokeRender.class.getResourceAsStream("SmokeRender.class")) {
            new ClassReader(in).accept(c, 0);
        }
        List<String> found = new ArrayList<>(), seen = new ArrayList<>();
        for (MethodNode m : c.methods) {
            if (!FRAME.contains(m.name)) continue;
            seen.add(m.name);
            for (AbstractInsnNode i : m.instructions) {
                switch (i.getOpcode()) {
                    case Opcodes.NEW -> {
                        String type = ((TypeInsnNode) i).desc;
                        if (!ALLOWED.getOrDefault(m.name, Set.of()).contains(type)) found.add(m.name + ": new " + type);
                    }
                    case Opcodes.NEWARRAY, Opcodes.ANEWARRAY, Opcodes.MULTIANEWARRAY -> found.add(m.name + ": an array");
                    case Opcodes.INVOKESTATIC, Opcodes.INVOKEVIRTUAL, Opcodes.INVOKEINTERFACE -> {
                        var call = (org.objectweb.asm.tree.MethodInsnNode) i;
                        String sig = call.owner + "." + call.name + call.desc;
                        if (MAKING.contains(sig)) found.add(m.name + ": " + sig);
                    }
                    case Opcodes.INVOKEDYNAMIC -> {
                        InvokeDynamicInsnNode d = (InvokeDynamicInsnNode) i;
                        Handle bsm = d.bsm;
                        boolean lambda = bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory");
                        // a lambda capturing nothing takes no arguments; a string concat in a throw is an error's
                        boolean captures = org.objectweb.asm.Type.getArgumentTypes(d.desc).length > 0;
                        if (lambda && captures) found.add(m.name + ": a capturing lambda " + d.name);
                        else if (!lambda && !throwingAhead(i)) found.add(m.name + ": " + d.name);
                    }
                    default -> {
                    }
                }
            }
        }
        assertTrue(seen.containsAll(List.of("afterOpaque", "afterWeather", "afterLevel", "lay", "marchAndLay", "inView", "projView", "copyPart", "foldLayers",
                "fold", "bindLayers")), seen.toString());
        assertEquals(List.of(), found);
        // the calls named are there to be found: the old forms are called by the wrappers kept for the tests
        for (String sig : MAKING) {
            if (sig.startsWith("java/")) continue;
            String owner = sig.substring(0, sig.indexOf('.')), rest = sig.substring(sig.indexOf('.') + 1);
            String name = rest.substring(0, rest.indexOf('(')), desc = rest.substring(rest.indexOf('('));
            ClassNode o = new ClassNode();
            try (var in = SmokeRender.class.getResourceAsStream("/" + owner + ".class")) {
                new ClassReader(in).accept(o, 0);
            }
            assertTrue(o.methods.stream().anyMatch(x -> x.name.equals(name) && x.desc.equals(desc)), sig);
        }
    }

    // a string put together for an exception: an ATHROW follows before any return
    private static boolean throwingAhead(AbstractInsnNode i) {
        for (AbstractInsnNode n = i.getNext(); n != null; n = n.getNext()) {
            int op = n.getOpcode();
            if (op == Opcodes.ATHROW) return true;
            if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN) return false;
        }
        return false;
    }
}
