package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import acup.ntmarms.ClientClasses;

// Where the fire's cubes are drawn (MixinFireStage): in both of the game's ways after all that is not translucent, whose
// depth the cubes would cut out, and before the translucent terrain.
class FireStageTest {
    // the profiler's sections, the flushed sheets and the stages of LevelRenderer.renderLevel, in the code's order
    private static List<String> steps() throws IOException {
        List<String> out = new ArrayList<>();
        try (InputStream in = FireStageTest.class.getClassLoader().getResourceAsStream("net/minecraft/client/renderer/LevelRenderer.class")) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor, String signature, String[] exceptions) {
                    if (!method.equals("renderLevel")) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        private Object last;

                        @Override
                        public void visitLdcInsn(Object value) {
                            last = value;
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String name, String of) {
                            if (owner.endsWith("RenderLevelStageEvent$Stage")) out.add(name);
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String of, boolean itf) {
                            if (name.equals("popPush")) out.add("" + last);
                            if (name.equals("bannerSheet") || name.equals("shieldSheet") || name.equals("entityGlint")) out.add(name);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return out;
    }

    @Test
    void theCubesAreDrawnAfterAllThatIsNotTranslucent() throws IOException {
        List<String> steps = steps();
        assertEquals(2, steps.stream().filter("translucent"::equals).count(), steps.toString());
        int first = steps.indexOf("translucent");
        for (String before : List.of("AFTER_BLOCK_ENTITIES", "bannerSheet", "shieldSheet", "entityGlint")) {
            assertTrue(steps.contains(before) && steps.lastIndexOf(before) < first, before + " in " + steps);
        }
        int solid = steps.indexOf("solid_particles");
        assertTrue(solid > first && solid < steps.lastIndexOf("translucent"), "the solid particles before the second: " + steps);
    }

    @Test
    void onlyTheMixinDrawsThem() throws IOException {
        assertTrue(ClientClasses.calls("acup/ntmarms/mixin/mc/MixinFireStage").stream().anyMatch(c -> c.startsWith("VoxelFire.afterFeatures(")));
        Set<String> own = ClientClasses.calls("acup/ntmarms/fire/VoxelFire");
        assertTrue(own.stream().noneMatch(c -> c.startsWith("VoxelFire.afterFeatures(")), "drawn a second time by a stage event");
    }
}
