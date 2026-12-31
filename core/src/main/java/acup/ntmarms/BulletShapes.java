package acup.ntmarms;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

// The block-state cache and masks; the host keeps its original class monitor.
final class BulletShapes<S,B,I> {
    interface Access<S,B,I> {
        int generation();
        String path(S state);
        String key(S state);
        B block(S state);
        String classFamily(B block);
        Map<String,String> properties(S state);
        InputStream masksFile();
        I identifier(String id);
        B resolve(I id);
        Map<B,long[][]> masks();
        void masksFailed(Exception failure);
        void clearStructures();
        /** the shape of a block nobody listed, from its model, where this game has models and goes by them; else null */
        default long[] drawn(S state) { return null; }
    }
    private final Access<S,B,I> access;
    BulletShapes(Access<S,B,I> access) { this.access = access; }

    // A block state's cells as bullets meet them, till the table or the bullet rules change: then the map is replaced
    // whole, never emptied, or who looks meanwhile would put an old answer back.
    private volatile Map<S,long[]> shapeOf = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long[] NONE = new long[0];
    private volatile int shapesOfRules = -1;

    long[] shape(S state) {
        ShapeTable.load();
        int g = access.generation();
        if (g != shapesOfRules) {
            // the bullet rules were read anew: their shape lines may have changed
            shapeOf = new java.util.concurrent.ConcurrentHashMap<>();
            shapesOfRules = g;
        }
        Map<S,long[]> known = shapeOf;
        long[] v = known.get(state);
        if (v == null) {
            // not in computeIfAbsent: cellsOf takes the class's lock (masks), which putShapes holds while clearing
            long[] bits = cellsOf(state);
            v = bits == null ? NONE : bits;
            known.putIfAbsent(state, v);
        }
        return v == NONE ? null : v;
    }

    // The cells a bullet meets in the block. A "path" bullet rule says how (model: its own cells; a family: that
    // family's; hitbox, pixels, through: none). Without one: its own cells when listed (doors, scaffold), else a
    // fence, gate or wall of any mod takes its family's, unless it has a mask (NTM's chain-link fence: by its pixels).
    // A block nobody listed is met as its model shows it (drawn), where there are models: any mod's bars, cages, frames;
    // so is a mod's own fence, which need not look like the game's.
    // Fences, gates and walls have a collision box that is a solid wall up to 1.5 blocks: with the family's cells
    // (tools/fence_shapes.py) the bullet goes through the gaps (пролёт).
    long[] cellsOf(S state) {
        String path = access.path(state), key = null;
        if (path == null || path.equals("model")) {
            long[] own = ShapeTable.shapes().get(key = access.key(state));
            if (own != null || path != null) return own;
        }
        String family = familyKey(state, path);
        if (path == null && (family == null || !key.startsWith("minecraft:")) && !masks().containsKey(access.block(state))) {
            long[] drawn = access.drawn(state);
            if (drawn != null) return drawn;
        }
        return family == null ? null : ShapeTable.shapes().get(family);
    }

    String familyKey(S state, String path) {
        B b = access.block(state);
        String family = FenceFamilies.family(path, access.classFamily(b), masks().containsKey(b));
        if (family == null) return null;
        return FenceFamilies.familyKey(family, access.properties(state));
    }

    // the block's pixel mask, unless a path rule says other than pixels
    long[][] maskOf(S state) {
        String path = access.path(state);
        if (path != null && !path.equals("pixels")) return null;
        return masks().get(access.block(state));
    }

    void putShapes(Map<String,long[]> shapes) {
        ShapeTable.put(shapes);
        forget();
    }
    void useRemoteShapes(Map<String,String> packed, boolean models, boolean clad) {
        ShapeTable.useRemote(packed, models, clad);
        forget();
    }
    void forget() {
        shapeOf = new java.util.concurrent.ConcurrentHashMap<>();
        access.clearStructures();
    }

    // Masks per block: [axis 0 x, 1 y, 2 z, 3 any face] -> 256 bits, rows from the top
    private Map<B,long[][]> masks;
    // All accesses, including familyKey and maskOf, use the host's original monitor.
    private Map<B,long[][]> masks() { return access.masks(); }

    Map<B,long[][]> readMasks() {
        if (masks != null) return masks;
        Map<B,long[][]> out = new HashMap<>();
        try (var in = access.masksFile()) {
            if (in != null) {
                Properties p = new Properties();
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                readMasks(p, out);
            }
        } catch (Exception e) {
            access.masksFailed(e);
        }
        return masks = out;
    }
    void readMasks(Properties p, Map<B,long[][]> out) {
        for (String key : p.stringPropertyNames()) {
            int dot = key.lastIndexOf('.');
            String axis = key.substring(dot + 1), hex = p.getProperty(key).trim();
            I id = access.identifier(key.substring(0, dot));
            if (id == null || hex.length() != 64) continue;
            B block = access.resolve(id);
            if (block == null) continue;
            long[] bits = new long[4];
            for (int j = 0; j < 4; j++) bits[j] = Long.parseUnsignedLong(hex.substring(j * 16, j * 16 + 16), 16);
            int slot = switch (axis) {
                case "x" -> 0;
                case "y" -> 1;
                case "z" -> 2;
                default -> 3;
            };
            out.computeIfAbsent(block, k -> new long[4][])[slot] = bits;
        }
    }
}
