package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

// NtmRenderFixes (ntmRenderFixes): DE's laminate and its pane drawn translucent. The wrapper has to answer for the item
// too: without getRenderPasses and applyTransform of its own, BakedModelWrapper hands out the original model, which
// asks for the cutout sheet, and the item is opaque again.
class NtmRenderFixesTest {
    @Test
    void theWrapperAnswersForBlockAndItem() throws IOException {
        ClassNode c = new ClassNode();
        try (InputStream in = NtmRenderFixesTest.class.getResourceAsStream("NtmRenderFixes$Translucent.class")) {
            new ClassReader(in).accept(c, ClassReader.SKIP_CODE);
        }
        Set<String> methods = new HashSet<>();
        for (MethodNode m : c.methods) methods.add(m.name + m.desc);
        String[] needed = {
            "getRenderTypes(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;)Lnet/neoforged/neoforge/client/ChunkRenderTypeSet;",
            "getQuads(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)Ljava/util/List;",
            "getRenderTypes(Lnet/minecraft/world/item/ItemStack;Z)Ljava/util/List;",
            "getRenderPasses(Lnet/minecraft/world/item/ItemStack;Z)Ljava/util/List;",
            "applyTransform(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Z)Lnet/minecraft/client/resources/model/BakedModel;"};
        for (String m : needed) assertTrue(methods.contains(m), "NtmRenderFixes.Translucent does not override " + m);
    }

    // the models are first baked before the config is read, so the key comes from the file itself
    @Test
    void theKeyIsReadFromTheFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("ntm-gunfeel.properties");
        assertEquals(Config.ntmRenderFixes, NtmRenderFixes.on(file), "no file: the default");
        for (boolean on : new boolean[] {true, false}) {
            Files.writeString(file, "ntmRenderFixes = " + on + "\n");
            assertEquals(on, NtmRenderFixes.on(file));
        }
        Files.writeString(file, "enabled = true\n");
        assertEquals(Config.ntmRenderFixes, NtmRenderFixes.on(file), "no key: the default");
    }

    @Test
    void theModRegistersThem() throws IOException {
        assertTrue(ClientClasses.calls("acup/gunfeel/GunFeelMod").contains("NtmRenderFixes.register(Lnet/neoforged/bus/api/IEventBus;)V"));
    }
}
