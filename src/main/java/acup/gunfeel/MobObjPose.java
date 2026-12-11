package acup.gunfeel;

import com.hbm.render.loader.HFRWavefrontObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// Геометрия MobObjVisual читается один раз на visual; покадровые матрицы берёт сам mixin, коробки — core MobObjBoxes.
// Не импортируем MobObjVisual.Spec: его сигнатуры требуют необязательный Flywheel API.
public final class MobObjPose {
    private MobObjPose() {}

    private static Object read(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    public static List<MobObjBoxes.Part> layout(Object visual) {
        Object spec = read(visual, "spec");
        var mesh = (HFRWavefrontObject) ((Supplier<?>) read(spec, "mesh")).get();
        var parts = (List<?>) read(spec, "parts");
        List<MobObjBoxes.Part> out = new ArrayList<>(parts.size());
        for (Object part : parts) {
            String name = (String) read(part, "name");
            int id = mesh.partId(name);
            if (id < 0 || id >= mesh.groups.length) throw new IllegalStateException("Unknown MobObjVisual group " + name);
            var group = mesh.groups[id];
            float[] bounds = group.bounds().clone();
            boolean surface = MeshModelPose.hasSurface(bounds[3]-bounds[0],bounds[4]-bounds[1],bounds[5]-bounds[2]);
            out.add(new MobObjBoxes.Part(name, bounds, surface ? ModelMeshCapture.mesh(group).id() : 0));
        }
        return List.copyOf(out);
    }
}
