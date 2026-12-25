package acup.gunfeel;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// NTM multiblocks drawn as one big model (the cargo door's leaves, the cargo elevator's posts): the cells a bullet
// meets in each of their blocks, made by the client from what it draws (MeshShapes.structures) and kept like block
// shapes, under the core's state (facing turned to north) and the block's place from the core, turned the same way:
// "hbm:cargo_door[facing=north,open=false,skin=0]@1,2,0". One capture serves every facing.
// Every NTM multiblock core (BlockMultiblockCore with a facing) and whatever "structures" in
// ntmgunfeel-bullet-shapes.properties adds. A block of one with no cells known yet, or a door on the move, keeps NTM's
// hitbox.
final class StructureCells<L,S,P,V,H,R,B,E,A,I> {
    interface Access<L,S,P,V,H,R,B,E,A,I> {
        InputStream listedFile();
        I identifier(String id);
        B resolve(I id);
        void listedFailed(Exception failure);
        boolean door(S state);
        boolean elevator(S state);
        E entity(L level, P pos);
        boolean doorEntity(E entity);
        int doorState(E entity);
        boolean elevatorEntity(E entity);
        double extension(E entity);
        P core(L level, P pos, S state);
        S state(L level, P pos);
        int x(P pos);
        int y(P pos);
        int z(P pos);
        R toNorth(S state);
        P rotate(int dx, int dy, int dz, R rotation);
        String northKey(S state);
        int ordinal(R rotation);
        R back(R rotation);
        long[] wood(L level, P pos, S state);
        boolean meshAvailable();
        H meshHit(P core, E elevator, P pos, V from, V to);
        long[] byKey(String key);
        boolean pending(String key);
        long[] rotate(long[] north, R back);
        A box(double x0, double y0, double z0, double x1, double y1, double z1);
        A move(A box, double x, double y, double z);
        double minX(A box);
        double minY(A box);
        double minZ(A box);
        double maxX(A box);
        double maxY(A box);
        double maxZ(A box);
        A intersect(A box, A other);
        H clip(List<A> boxes, V from, V to, P pos);
    }
    private final Access<L,S,P,V,H,R,B,E,A,I> a;
    StructureCells(Access<L,S,P,V,H,R,B,E,A,I> access) { a = access; }
    private Set<B> listed;
    Set<B> listed() {
        if (listed != null) return listed;
        Set<B> out = new HashSet<>();
        try (var in = a.listedFile()) {
            if (in != null) {
                Properties p = new Properties();
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                readListed(p, out);
            }
        } catch (Exception e) {
            a.listedFailed(e);
        }
        return listed = out;
    }
    void readListed(Properties p, Set<B> out) {
        for (String id : p.getProperty("structures", "").split(",")) {
            I i = a.identifier(id.trim());
            if (i != null) {
                B b = a.resolve(i);
                if (b != null) out.add(b);
            }
        }
    }

    // its model stands still: a door shut or open, not on its way (its cells are then NTM's)
    boolean atRest(L level, P core, S coreState) {
        if (a.door(coreState)) {
            E door = a.entity(level, core);
            return a.doorEntity(door) && (a.doorState(door) == 0 || a.doorState(door) == 1);
        }
        return true;
    }

    // the elevator's sections above its base are all alike: one layer stands for them
    int layer(S coreState, int dy) { return a.elevator(coreState) ? Math.min(dy, 1) : dy; }

    // the key of the block at (dx, dy, dz) from the core (in the world)
    String key(S coreState, int dx, int dy, int dz) {
        R r = a.toNorth(coreState);
        P o = a.rotate(dx, layer(coreState, dy), dz, r);
        // a door's skins are one model with other colours: skin 0 stands for all
        return a.northKey(coreState) + "@" + a.x(o) + "," + a.y(o) + "," + a.z(o);
    }

    // the cells (as in the world) of the listed multiblock's block here, or null (none known, a door on its way)
    long[] cells(L level, P pos, S state) {
        // NTM's wooden trench blocks: their boards as drawn, joined with their neighbours
        long[] wood = a.wood(level, pos, state);
        if (wood != null) return wood;
        P core = a.core(level, pos, state);
        if (core == null) return null;
        S coreState = a.state(level, core);
        if (!atRest(level, core, coreState)) return null;
        // the elevator's base layer: its cells too when the platform is known as drawn (it lies over the base at the
        // bottom; Structures.solid meets it there), else NTM's hitbox
        if (a.elevator(coreState) && a.y(pos) == a.y(core) && !a.meshAvailable()) return null;
        String key = key(coreState, a.x(pos) - a.x(core), a.y(pos) - a.y(core), a.z(pos) - a.z(core));
        R r = a.toNorth(coreState);
        String world = key + "/" + a.ordinal(r);
        // the map of now: an answer found while the shapes change goes to the one thrown away
        Map<String,long[]> known = worldCells;
        long[] got = known.get(world);
        if (got != null) return got == NONE ? null : got;
        long[] north = a.byKey(key);
        // the jar's pack has the machine but is still reading or unpacking it: asked again later, nothing kept meanwhile
        if (north == null) {
            if (a.pending(key)) return null;
            // the pack's thread may have finished between the two questions: what is not there now will not come
            north = a.byKey(key);
        }
        R back = a.back(r);
        long[] out = north == null ? NONE : a.rotate(north, back);
        known.put(world, out);
        return out == NONE ? null : out;
    }

    // replaced whole when the shapes change, never emptied: who looks meanwhile would put an old answer back
    private volatile Map<String,long[]> worldCells = new ConcurrentHashMap<>();
    private static final long[] NONE = new long[0];
    void clear() { worldCells = new ConcurrentHashMap<>(); }

    // what the bullet meets in this block besides its cells: the elevator's platform (and piston)
    H solid(L level, P pos, S state, V from, V to) {
        P core = a.core(level, pos, state);
        if (core == null) return null;
        E elevator = a.entity(level, core);
        if (!a.elevatorEntity(elevator)) return null;
        // the platform and piston as drawn: only their shown pixels
        if (a.meshAvailable()) return a.meshHit(core, elevator, pos, from, to);
        // BlockEntityCargoElevator.shape(): the platform, from the core
        A platform = a.move(a.box(-1.0, 0.75 + a.extension(elevator), -1.0, 2.0, 1.0 + a.extension(elevator), 2.0),
                a.x(core) - a.x(pos), a.y(core) - a.y(pos), a.z(core) - a.z(pos));
        // not in this block: checked before intersect(), whose new AABB swaps min and max of boxes that miss each
        // other into a box ending on this block's face
        if (a.maxX(platform) <= 0 || a.minX(platform) >= 1 || a.maxY(platform) <= 0 || a.minY(platform) >= 1 || a.maxZ(platform) <= 0 || a.minZ(platform) >= 1) return null;
        A in = a.intersect(platform, a.box(0,0,0,1,1,1));
        return a.clip(List.of(in), from, to, pos);
    }
}
