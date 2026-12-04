package acup.gunfeel;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * The block shapes MeshShapes makes on joining a world, kept on disk: the models' cells once each, and which model each
 * block state takes. The file holds the key it was made under (MeshShapes.cacheKey: the mod's build, its shape code,
 * the models and their textures' pixels) and a CRC of the rest; with another key, or anything wrong in it, it is not
 * used and the shapes are made as before.
 */
public final class ShapeCache {
    private static final int MAGIC = 0x4E475348; // "NGSH"
    private static final int FORMAT = 1;
    // a shape's longs: 65 cells and the faces after them (ModelSurface); a file asking for more is broken
    private static final int MAX_LONGS = 65 + 1_048_576 / 8;

    private ShapeCache() {
    }

    /** the shapes: {@code models} the cells of each model, {@code keys} the states' keys, {@code model} each one's model */
    public record Shapes(List<long[]> models, List<String> keys, int[] model) {
        /** state key to its cells (the states of one model share its array), in the states' order */
        public Map<String, long[]> byKey() {
            Map<String, long[]> out = new LinkedHashMap<>();
            for (int i = 0; i < keys.size(); i++) out.put(keys.get(i), models.get(model[i]));
            return out;
        }
    }

    /** the file's bytes for {@code shapes} under {@code key} */
    public static byte[] bytes(byte[] key, Shapes shapes) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(body)) {
            out.writeInt(shapes.models().size());
            for (long[] m : shapes.models()) {
                out.writeInt(m.length);
                for (long l : m) out.writeLong(l);
            }
            out.writeInt(shapes.keys().size());
            for (int i = 0; i < shapes.keys().size(); i++) {
                out.writeUTF(shapes.keys().get(i));
                out.writeInt(shapes.model()[i]);
            }
        }
        byte[] b = body.toByteArray();
        CRC32 crc = new CRC32();
        crc.update(b);
        ByteArrayOutputStream all = new ByteArrayOutputStream(b.length + key.length + 24);
        try (DataOutputStream out = new DataOutputStream(all)) {
            out.writeInt(MAGIC);
            out.writeInt(FORMAT);
            out.writeInt(key.length);
            out.write(key);
            out.writeLong(crc.getValue());
            out.writeInt(b.length);
            out.write(b);
        }
        return all.toByteArray();
    }

    /** the shapes in {@code data} if it was written under {@code key} and is whole; null otherwise */
    public static Shapes parse(byte[] data, byte[] key) {
        try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(data))) {
            if (in.readInt() != MAGIC || in.readInt() != FORMAT) return null;
            int kl = in.readInt();
            if (kl != key.length) return null;
            byte[] k = in.readNBytes(kl);
            if (!Arrays.equals(k, key)) return null;
            long crc = in.readLong();
            int bl = in.readInt();
            if (bl < 0 || bl != in.available()) return null;
            byte[] b = in.readNBytes(bl);
            CRC32 c = new CRC32();
            c.update(b);
            if (c.getValue() != crc) return null;
            return body(b);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Shapes body(byte[] b) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(b))) {
            int n = in.readInt();
            if (n < 0 || n > b.length / 4) return null;
            List<long[]> models = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                int len = in.readInt();
                if (len < 65 || len > MAX_LONGS || len > in.available() / 8) return null;
                long[] m = new long[len];
                for (int j = 0; j < len; j++) m[j] = in.readLong();
                models.add(m);
            }
            int s = in.readInt();
            if (s < 0 || s > b.length / 6) return null;
            List<String> keys = new ArrayList<>(s);
            int[] model = new int[s];
            for (int i = 0; i < s; i++) {
                keys.add(in.readUTF());
                model[i] = in.readInt();
                if (model[i] < 0 || model[i] >= n) return null;
            }
            if (in.available() != 0) return null;
            return new Shapes(models, keys, model);
        }
    }

    /** reads {@code file}; null if it is not there, not whole or made under another key */
    public static Shapes read(Path file, byte[] key) {
        try {
            if (!Files.isRegularFile(file)) return null;
            return parse(Files.readAllBytes(file), key);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** writes {@code file} whole or not at all (a file beside it, then moved in place) */
    public static void write(Path file, byte[] key, Shapes shapes) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (var out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
            out.write(bytes(key, shapes));
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
