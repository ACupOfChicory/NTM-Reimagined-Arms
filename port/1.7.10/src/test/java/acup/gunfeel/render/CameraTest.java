package acup.gunfeel.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The camera taken out of the game's matrix, and the shaders' texts. */
class CameraTest {
    @Test
    void theCameraOutOfTheMatrix() {
        // third person behind the viewer, the view bobbed and stretched as by nausea
        Matrix4f game = new Matrix4f().translate(0.1F, -0.2F, 0).scale(0.8F, 1, 1).translate(0, 0, -4).rotateX(0.5F).rotateY(2F).translate(0, -1.62F, 0);
        Vector3f at = new Vector3f(3, 5, -7), was = game.transformPosition(at, new Vector3f());
        Matrix4f view = new Matrix4f(game);
        Vector3f eye = new Vector3f();
        RenderPort1710.camera(view, eye, new Matrix4f());
        assertEquals(0F, game.transformPosition(eye, new Vector3f()).length(), 1e-5F);
        Vector3f now = view.transformPosition(at.sub(eye, new Vector3f()));
        assertEquals(0F, now.distance(was), 1e-5F, "the same point of the picture");
        assertEquals(0F, view.getTranslation(new Vector3f()).length(), 1e-5F);
    }

    @Test
    void theShadersImportsAreThere() throws IOException {
        Path root = Path.of("port/1.7.10/src/main/resources/assets/ntmgunfeel/shaders");
        List<Path> files;
        try (Stream<Path> s = Files.walk(root.resolve("core"))) {
            files = s.filter(Files::isRegularFile).toList();
        }
        for (Path f : files) {
            String text = ShaderSource.of(p -> Files.readString(root.resolve(p)), root.relativize(f).toString(), "FRONT");
            assertEquals("#version 330 core", text.split("\n")[0], f.toString());
            assertEquals("#define FRONT", text.split("\n")[1], f.toString());
            assertEquals(0, text.split("moj_import", -1).length - 1, f.toString());
            assertEquals(1, text.split("#version", -1).length - 1, f.toString());
        }
    }
}
