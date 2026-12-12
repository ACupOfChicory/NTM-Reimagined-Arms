package acup.gunfeel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;

/** The head zones in F3+B: a zone's outline is kept in its box's own frame, a pose only moves it (26.2's HeadDebug). */
final class HeadDebug {
    private static final int KEPT = 128;
    // by the box's mesh and the zone's planes in its frame, four numbers each
    private static final LinkedHashMap<List<Object>, List<Vec3d[]>> CACHE = new LinkedHashMap<>(32, .75F, true);

    private HeadDebug() {
    }

    static void add(List<ModelDebugRender.Shape> shapes, int owner, Entity entity) {
        for (var zone : ModelHits.headZones(entity)) for (var box : zone.pieces().isEmpty() ? List.of(zone.box()) : zone.pieces()) {
            var local = new ArrayList<HeadZone.Plane>();
            for (var plane : zone.planes()) {
                var p = HeadZone.localPlane(box, plane);
                double length = Math.sqrt(p.x() * p.x() + p.y() * p.y() + p.z() * p.z());
                local.add(new HeadZone.Plane(round(p.x() / length), round(p.y() / length), round(p.z() / length), round(p.d() / length)));
            }
            List<Object> key = new ArrayList<>(1 + local.size() * 4);
            key.add(box.mesh());
            for (var p : local) {
                key.add(p.x());
                key.add(p.y());
                key.add(p.z());
                key.add(p.d());
            }
            var edges = CACHE.get(key);
            if (edges == null) {
                var unit = new ModelBox("head", 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, box.mesh());
                var cuts = local.stream().map(p -> new HeadLabelCuts.Plane(p.x(), p.y(), p.z(), p.d())).toList();
                edges = HeadLabelCuts.edges(List.of(unit), List.of("0:-1"), Map.of("0:-1", cuts));
                CACHE.put(key, edges);
                while (CACHE.size() > KEPT) CACHE.remove(CACHE.keySet().iterator().next());
            }
            var frame = new ModelContours.Frame(new Vec3d(box.x(), box.y(), box.z()), new Vec3d(box.ux(), box.uy(), box.uz()),
                    new Vec3d(box.vx(), box.vy(), box.vz()), new Vec3d(box.wx(), box.wy(), box.wz()));
            shapes.add(new ModelDebugRender.Shape(owner, List.of(box), new ModelContours.Outline(frame, edges), ModelDebugRender.HEAD));
        }
    }

    private static double round(double value) {
        return Math.round(value * 1e6) / 1e6;
    }

    static void clear() {
        CACHE.clear();
    }
}
