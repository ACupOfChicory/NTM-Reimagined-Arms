package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What the mod does to a bullet's heading as it is fired (no spread for a flamethrower's stream, a trace's seed) sits on
 * the method the bullet really runs. NTM 1.0.5 gave its bullet a setThrowableHeading of its own that never calls the
 * parent's: a mixin into the parent's alone is found, applied and never run.
 */
class BulletHeadingHooksTest {
    private static final String METHOD = "setThrowableHeading";

    private static ClassNode read(String name) throws Exception {
        ClassNode c = new ClassNode();
        try (InputStream in = BulletHeadingHooksTest.class.getResourceAsStream("/" + name + ".class")) {
            assertNotNull(in, name);
            new ClassReader(in).accept(c, 0);
        }
        return c;
    }

    // the handlers of `mixin` on METHOD
    private static List<String> hooks(String mixin) throws Exception {
        List<String> out = new ArrayList<>();
        for (MethodNode m : read("acup/ntmarms/mixin/" + mixin).methods) {
            List<AnnotationNode> all = new ArrayList<>();
            if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
            if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
            for (AnnotationNode a : all) {
                if (a.values == null) continue;
                int at = a.values.indexOf("method");
                if (at >= 0 && a.values.get(at + 1) instanceof List<?> names && names.contains(METHOD)) out.add(m.name);
            }
        }
        return out;
    }

    @Test
    void theHooksAreOnTheMethodTheBulletRuns() throws Exception {
        MethodNode own = read("com/hbm/entity/projectile/BulletBaseMK4Entity").methods.stream()
                .filter(m -> m.name.equals(METHOD)).findFirst().orElse(null);
        boolean parents = own == null;
        if (own != null) for (var i : own.instructions)
            if (i instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESPECIAL && c.name.equals(METHOD)) parents = true;
        List<String> hooks = hooks(parents ? "MixinThrowableHit" : "MixinBulletServer");
        assertTrue(hooks.contains("ntmarms$streamSpread"), "a flamethrower's stream would spread: " + hooks);
        assertTrue(hooks.contains("ntmarms$traceSpread"), "a trace's shots would differ from run to run: " + hooks);
    }
}
