package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;

/**
 * The jar's tables of block shapes are what the code makes of the models now. A server without a client goes by the
 * table and a client by what it makes: when only the code changed, bullets met the same grate in two ways.
 */
class ShapesAreFreshTest {
    private static final Path ROOT = Files.isDirectory(Path.of("src/main/resources/assets")) ? Path.of("") : Path.of("..");
    private static final String TABLE = "src/main/resources/ntmgunfeel-bullet-shapes.properties";

    private static String anew(String version) {
        return "the table of " + version + " is old: start its client without config/" + ShapeTable.FILE + ", join a world and run"
                + " tools/block_shapes.py " + version + " <the file it wrote there>";
    }

    private record Sprite(String name, float u0, float u1, float v0, float v1, String[] rows) implements FaceMasks.Sprite {
        @Override public Object key() { return this; }
        @Override public int width() { return rows[0].length(); }
        @Override public int height() { return rows.length; }
        @Override public String texture() { return name; }
        @Override public boolean isTransparent(int x, int y) { return rows[y].charAt(x) == '.'; }
        @Override public boolean equals(Object o) { return this == o; }
        @Override public int hashCode() { return System.identityHashCode(this); }
    }

    // MeshShapes.opaque and surface, over the file's sprites
    private static final ShapeFill.Pixels PIXELS = new ShapeFill.Pixels() {
        @Override
        public boolean opaque(Object sprite, float u, float v) {
            Sprite s = (Sprite) sprite;
            float du = s.u1 - s.u0, dv = s.v1 - s.v0;
            int x = Math.clamp((int) ((u - s.u0) / du * s.width()), 0, s.width() - 1), y = Math.clamp((int) ((v - s.v0) / dv * s.height()), 0, s.height() - 1);
            return !s.isTransparent(x, y);
        }

        @Override
        public ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) {
            return FaceMasks.surface(p, u, v, (Sprite) sprite, glass);
        }
    };

    private static final class Model {
        final List<double[]> boxes = new ArrayList<>();
        final List<ShapeFill.Quad> quads = new ArrayList<>();
    }

    private static Map<String, Model> models(String version) throws IOException {
        Map<String, Model> out = new HashMap<>();
        Map<String, Sprite> sprites = new HashMap<>();
        Model now = null;
        for (String line : Files.readAllLines(ROOT.resolve("src/test/blockmodels/" + version + ".tsv"))) {
            String[] f = line.split("\t");
            switch (f[0]) {
                case "sprite" -> {
                    String[] at = f[3].split(" ");
                    sprites.put(f[1], new Sprite(f[2], Float.parseFloat(at[0]), Float.parseFloat(at[1]), Float.parseFloat(at[2]), Float.parseFloat(at[3]), f[4].split("/")));
                }
                case "state" -> out.put(f[1], now = new Model());
                case "box" -> now.boxes.add(Arrays.stream(f[1].split(" ")).mapToDouble(Double::parseDouble).toArray());
                case "quad" -> {
                    String[] n = f[2].split(" ");
                    float[] p = new float[12], u = new float[4], v = new float[4];
                    for (int k = 0; k < 4; k++) {
                        for (int a = 0; a < 3; a++) p[3 * k + a] = Float.parseFloat(n[5 * k + a]);
                        u[k] = Float.parseFloat(n[5 * k + 3]);
                        v[k] = Float.parseFloat(n[5 * k + 4]);
                    }
                    now.quads.add(new ShapeFill.Quad(p, u, v, sprites.get(f[1])));
                }
                default -> assertTrue(line.startsWith("#"), line);
            }
        }
        return out;
    }

    // what differs, or null. Texture coordinates go through the atlas, whose layout is each start's own: near is the same
    private static String differs(long[] table, long[] made) {
        if (!Arrays.equals(Arrays.copyOf(table, 65), Arrays.copyOf(made, 65))) return "cells";
        var a = ModelSurfaceBase.faces(table);
        var b = ModelSurfaceBase.faces(made);
        if (a.size() != b.size()) return "faces: " + a.size() + ", made now " + b.size();
        for (int i = 0; i < a.size(); i++) {
            var f = a.get(i);
            var g = b.get(i);
            if (f.width() != g.width() || f.height() != g.height() || f.glass() != g.glass() || !Arrays.equals(f.alpha(), g.alpha())) return "the pixels of face " + i;
            for (int k = 0; k < 9; k++) if (Math.abs(f.p()[k] - g.p()[k]) > 1e-5) return "the place of face " + i;
            for (int k = 0; k < 6; k++) if (Math.abs(f.uv()[k] - g.uv()[k]) > 1e-2) return "the texture of face " + i;
        }
        return null;
    }

    private static Path table(String version) {
        return ROOT.resolve(version.equals("26.2") ? TABLE : "versions/1.21.1-de/" + TABLE);
    }

    private static void fresh(String version) throws IOException {
        Map<String, long[]> table = new HashMap<>();
        try (Reader r = Files.newBufferedReader(table(version), StandardCharsets.UTF_8)) {
            ShapeTable.read(r, table);
        }
        Map<String, Model> models = models(version);
        assertTrue(models.size() >= 20, "models: " + models.size());
        List<String> old = new ArrayList<>();
        for (var e : models.entrySet()) {
            assertNotNull(table.get(e.getKey()), e.getKey() + ": " + anew(version));
            String d = differs(table.get(e.getKey()), ShapeFill.cells(e.getValue().quads, e.getValue().boxes, PIXELS));
            if (d != null) old.add(e.getKey() + " (" + d + ")");
        }
        assertTrue(old.isEmpty(), () -> anew(version) + "\n" + String.join("\n", old));
    }

    @Test
    void theTableOf262IsWhatTheCodeMakes() throws IOException {
        fresh("26.2");
    }

    @Test
    void theTableOf1211IsWhatTheCodeMakes() throws IOException {
        fresh("1.21.1");
    }

    /** the client's own part, which reads the game's models and is not run here: its text is the one the table was made with */
    @Test
    void theClientReadsTheModelsAsWhenTheTablesWereMade() throws Exception {
        StringBuilder code = new StringBuilder();
        for (String line : Files.readAllLines(ROOT.resolve("src/main/java/acup/gunfeel/MeshShapes.java")))
            if (!line.strip().startsWith("//") || line.strip().startsWith("//?")) code.append(line.replaceAll("\\s", ""));
        String text = code.substring(code.indexOf("privaterecordSpriteView("), code.indexOf("interfacePixelShown"))
                + code.substring(code.indexOf("publicstaticbooleanopaque("));
        String now = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
        for (String version : new String[] {"26.2", "1.21.1"}) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(table(version), StandardCharsets.UTF_8)) {
                p.load(r);
            }
            assertEquals(now, p.getProperty("capture"), "MeshShapes reads the models in another way; " + anew(version));
        }
    }
}
