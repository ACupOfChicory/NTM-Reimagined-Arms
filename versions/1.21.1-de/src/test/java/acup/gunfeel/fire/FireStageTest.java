package acup.gunfeel.fire;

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

import acup.gunfeel.ClientClasses;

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

    // the cubes that wait (FireDraw.late): in both ways after the translucent terrain, before the particles
    @Test
    void theCubesThatWaitComeBeforeTheParticles() throws IOException {
        List<String> steps = steps();
        List<String> order = steps.stream().filter(s -> List.of("translucent", "string", "particles", "clouds", "weather").contains(s)).toList();
        assertEquals(List.of("translucent", "string", "particles", "translucent", "string", "particles", "clouds", "weather", "weather"), order);
        List<String> mixin = new ArrayList<>(ClientClasses.calls("acup/gunfeel/mixin/mc/MixinFireStage"));
        for (String call : List.of("VoxelFire.late(", "NtmClouds.afterWater(")) assertTrue(mixin.stream().anyMatch(c -> c.startsWith(call)), call);
    }

    // a cube behind the ice in the part the ice lets through, one before it whole
    @Test
    void theirProgramGoesByCoresRule() throws IOException {
        try (InputStream in = FireStageTest.class.getClassLoader().getResourceAsStream("assets/ntmgunfeel/shaders/core/fire_cubes_over.fsh")) {
            String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains(acup.gunfeel.CoverOrder.SHARE_GLSL), "CoverOrder.SHARE_GLSL word for word");
            assertTrue(text.contains("vertexColor * vec4(vec3(mix(1.0, seen, Times)), seen)"));
            assertTrue(!text.contains("discard;") && !text.contains("gl_FragDepth"), "the early depth test");
        }
    }

    // not a third draw of the cubes: those that wait are not drawn at once too
    @Test
    void drawnAtOnceOrLateNotBoth() throws IOException {
        List<String> calls = new ArrayList<>();
        try (InputStream in = FireStageTest.class.getClassLoader().getResourceAsStream("acup/gunfeel/fire/VoxelFire.class")) {
            var node = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(in).accept(node, 0);
            for (var m : node.methods) if (m.name.equals("afterFeatures")) for (var i : m.instructions) {
                if (i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.endsWith("/FireDraw")) {
                    calls.add(c.name);
                    if (c.name.equals("defer")) assertEquals(Opcodes.IFNE, i.getNext().getOpcode(), "drawn at once only when they do not wait");
                }
            }
        }
        assertEquals(List.of("defer", "draw"), calls);
    }

    @Test
    void onlyTheMixinDrawsThem() throws IOException {
        assertTrue(ClientClasses.calls("acup/gunfeel/mixin/mc/MixinFireStage").stream().anyMatch(c -> c.startsWith("VoxelFire.afterFeatures(")));
        Set<String> own = ClientClasses.calls("acup/gunfeel/fire/VoxelFire");
        assertTrue(own.stream().noneMatch(c -> c.startsWith("VoxelFire.afterFeatures(")), "drawn a second time by a stage event");
    }
}
