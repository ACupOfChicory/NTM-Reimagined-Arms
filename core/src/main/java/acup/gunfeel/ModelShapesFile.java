package acup.gunfeel;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.jspecify.annotations.Nullable;

/**
 * The shapes a client makes from its block models (ModelShapes), of every block in the game, for a dedicated server, which
 * has no models: written once by /gunfeel shapes, put into the server's config folder. A shape is kept packed (ShapeCells)
 * and unpacked when a bullet first meets it: a big modpack's are tens of thousands.
 */
public final class ModelShapesFile {
    public static final String FILE = "ntm-gunfeel-model-shapes.gz";
    private static final int MAGIC = 0x4E474D53, MOST = 4_000_000, LONGEST = 2_000_000; // "NGMS"

    private final byte[][] shapes;
    private final Map<String, Integer> states;
    /** the mod's and NTM's versions it was made with */
    public final String madeWith;

    private ModelShapesFile(String madeWith, byte[][] shapes, Map<String, Integer> states) {
        this.madeWith = madeWith;
        this.shapes = shapes;
        this.states = states;
    }

    public int states() {
        return states.size();
    }

    /** the shape of a block state by its key (PassableClip.key), or null: that one goes by its hitbox */
    public long @Nullable [] shape(String key) {
        Integer n = states.get(key);
        return n == null ? null : ShapeCells.unpack(new String(shapes[n], StandardCharsets.US_ASCII));
    }

    /** Shapes put together for the file: states that share one keep it once. */
    public static final class Maker {
        private final Map<String, Integer> shapes = new LinkedHashMap<>();
        private final Map<String, Integer> states = new LinkedHashMap<>();

        public void add(String key, long[] shape) {
            String packed = ShapeCells.pack(shape);
            Integer n = shapes.get(packed);
            if (n == null) shapes.put(packed, n = shapes.size());
            states.put(key, n);
        }

        public int states() {
            return states.size();
        }

        /** the file whole or not at all (one beside it, then moved into its place) */
        public void write(Path file, String madeWith) throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp), 1 << 16))) {
                out.writeInt(MAGIC);
                out.writeUTF(madeWith);
                out.writeInt(shapes.size());
                for (String s : shapes.keySet()) {
                    out.writeInt(s.length());
                    out.write(s.getBytes(StandardCharsets.US_ASCII));
                }
                out.writeInt(states.size());
                for (var e : states.entrySet()) {
                    out.writeUTF(e.getKey());
                    out.writeInt(e.getValue());
                }
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** the file read, or null when there is none; a broken one is an exception */
    public static @Nullable ModelShapesFile read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        try (var in = new DataInputStream(new java.io.BufferedInputStream(new GZIPInputStream(Files.newInputStream(file), 1 << 16)))) {
            if (in.readInt() != MAGIC) throw new IOException("not a file of block shapes");
            String madeWith = in.readUTF();
            byte[][] shapes = new byte[count(in, MOST)][];
            for (int i = 0; i < shapes.length; i++) shapes[i] = in.readNBytes(count(in, LONGEST));
            int n = count(in, MOST);
            Map<String, Integer> states = new HashMap<>(n * 2);
            for (int i = 0; i < n; i++) {
                String key = in.readUTF();
                int of = in.readInt();
                if (of < 0 || of >= shapes.length) throw new IOException("a state of no shape");
                states.put(key, of);
            }
            return new ModelShapesFile(madeWith, shapes, states);
        }
    }

    private static int count(DataInputStream in, int most) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > most) throw new IOException("a count of " + n);
        return n;
    }
}
