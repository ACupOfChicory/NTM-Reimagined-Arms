package acup.ntmarms.compat;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

class MixinRemapTest {
    // Mixin refuses to start the game over a @Shadow it may remap in a mixin with several targets, @Mixin(remap = false)
    // or not. No mixin of the mod is like that by now, so one of them is given a second target
    @Test void aRemappableShadowInAMixinWithSeveralTargetsIsFound() {
        ClassNode mixin = HbmMixinPlugin.read(getClass().getClassLoader(), "acup/ntmarms/mixin/MixinGlyphidModelHits");
        assertNotNull(mixin);
        MixinProbe probe = new MixinProbe(CompatTest.classes());
        assertTrue(probe.check(mixin, 1).isEmpty());
        String target = MixinProbe.targets(mixin).get(0).replace('/', '.');
        AnnotationNode at = MixinProbe.annotation(mixin.invisibleAnnotations, mixin.visibleAnnotations, MixinProbe.MIXIN + "Mixin;");
        at.values = List.of("targets", List.of(target, target), "remap", false);
        List<AnnotationNode> shadows = mixin.fields.stream()
                .map(f -> MixinProbe.annotation(f.invisibleAnnotations, f.visibleAnnotations, MixinProbe.MIXIN + "Shadow;")).filter(a -> a != null).toList();
        assertFalse(shadows.isEmpty());
        for (AnnotationNode s : shadows) s.values = List.of("remap", false);
        assertEquals(List.of(), probe.check(mixin, 1));
        shadows.get(0).values = null;
        List<MixinProbe.Problem> found = probe.check(mixin, 1);
        assertEquals(1, found.size(), found.toString());
        assertTrue(found.get(0).text().contains("remappable @Shadow"));
    }
}
