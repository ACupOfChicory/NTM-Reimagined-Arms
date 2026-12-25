package acup.gunfeel.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The root's smoke shaders as 1.7.10's SmokeRender gives them to the driver, and that the jar takes them. */
class SmokeShadersTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/ntmgunfeel/shaders");

    @Test
    void theImportsAreThere() throws IOException {
        for (String f : List.of("core/smoke_march.vsh", "core/smoke_march.fsh", "core/smoke_composite.fsh")) {
            String text = ShaderSource.of(p -> Files.readString(ROOT.resolve(p)), f, null);
            assertEquals("#version 330 core", text.split("\n")[0], f);
            assertEquals(0, text.split("#moj_import", -1).length - 1, f);
            assertEquals(1, text.lines().filter(l -> l.trim().startsWith("#version")).count(), f);
            assertTrue(text.contains("uniform SmokeInfo"), f);
        }
    }

    @Test
    void theJarTakesThem() throws IOException {
        List<String> shared = Files.readAllLines(Path.of("port/1.7.10/shared-resources.txt"));
        for (String f : List.of("core/smoke_march.vsh", "core/smoke_march.fsh", "core/smoke_composite.fsh", "include/smoke_info.glsl", "include/smoke_ray.glsl",
                "include/smoke_density.glsl", "include/smoke_laid.glsl"))
            assertTrue(shared.contains("assets/ntmgunfeel/shaders/" + f), f);
    }
}
