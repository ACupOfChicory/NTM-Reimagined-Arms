package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The camera's recoil and a shock turn the view before 26.2 takes the camera for the frame, not in RenderFrameEvent.Pre, which comes after. */
class CameraFrame26Test {
    private static final String GAME = "net/minecraft/client/Minecraft", RENDERER = "net/minecraft/client/renderer/GameRenderer",
            MOD = "acup/gunfeel/GunFeel", RECOIL = "acup/gunfeel/CameraRecoil", SHOCK = "acup/gunfeel/shock/client/ShockClient",
            MIXIN = "acup/gunfeel/mixin/mc/MixinCameraFrame";

    private static ClassNode code(String name) throws IOException {
        try (var in = CameraFrame26Test.class.getResourceAsStream("/" + name + ".class")) {
            var node = new ClassNode();
            new ClassReader(Objects.requireNonNull(in, name)).accept(node, ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static List<String> calls(MethodNode method) {
        List<String> out = new ArrayList<>();
        for (var i : method.instructions) if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name);
        return out;
    }

    private static MethodNode method(String owner, String name) throws IOException {
        return code(owner).methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    @Test
    void theGameTakesTheCameraBeforeTheFrameEvent() throws IOException {
        List<String> frame = calls(method(GAME, "renderFrame"));
        int camera = frame.indexOf(RENDERER + ".update"), event = frame.indexOf("net/neoforged/neoforge/client/ClientHooks.fireRenderFramePre");
        assertTrue(camera >= 0 && event > camera, camera + " " + event);
        assertTrue(calls(method(RENDERER, "update")).contains("net/minecraft/client/Camera.update"));
    }

    @Test
    void theRecoilTurnsTheViewBeforeTheCamera() throws IOException {
        assertTrue(calls(method(MOD, "beforeCamera")).contains(RECOIL + ".frame"));
        // once a frame: from nowhere else in the mod's client
        for (MethodNode m : code(MOD).methods)
            if (!m.name.equals("beforeCamera")) assertFalse(calls(m).contains(RECOIL + ".frame"), m.name);
        MethodNode hook = method(MIXIN, "gunfeel$beforeCamera");
        assertTrue(calls(hook).contains(MOD + ".beforeCamera"));
        AnnotationNode inject = hook.visibleAnnotations.stream().filter(a -> a.desc.endsWith("/Inject;")).findFirst().orElseThrow();
        assertEquals(List.of("renderFrame"), value(inject, "method"));
        AnnotationNode at = (AnnotationNode) ((List<?>) value(inject, "at")).getFirst();
        assertEquals("INVOKE", value(at, "value"));
        assertEquals("L" + RENDERER + ";update(Lnet/minecraft/client/DeltaTracker;)V", value(at, "target"));
        // before the call, not after it
        assertNull(value(at, "shift"));
    }

    @Test
    void theShockTurnsTheViewBeforeTheCamera() throws IOException {
        assertTrue(calls(method(MOD, "beforeCamera")).contains(SHOCK + ".turn"));
        // once a frame: not from an event of its own as well
        for (MethodNode m : code(SHOCK).methods) assertFalse(calls(m).contains(SHOCK + ".turn"), m.name);
    }

    @Test
    void theHookIsInTheClientsList() throws IOException {
        try (var in = Objects.requireNonNull(CameraFrame26Test.class.getResourceAsStream("/ntmgunfeel.mixins.json"))) {
            var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(json.getAsJsonArray("client").contains(new com.google.gson.JsonPrimitive("MixinCameraFrame")));
        }
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }
}
