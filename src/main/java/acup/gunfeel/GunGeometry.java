package acup.gunfeel;

import java.util.BitSet;

import com.hbm.render.loader.HFRWavefrontObject;

// Geometry of one NTM gun model, limited to the parts NTM actually draws in first person: core's GunGeometryBase on
// NTM's OBJ model, whose groups are the parts. The model stays here as the key Arms finds a gun's geometry by.
public final class GunGeometry extends GunGeometryBase {
    public final HFRWavefrontObject model;

    public GunGeometry(HFRWavefrontObject model, BitSet parts, int variant) {
        super(new Obj(model), parts, variant);
        this.model = model;
    }

    // NTM's model read as it was: the groups' array, a group's name, bounds and quads with the model's smoothing
    // asked at each call; the arrays given as they are
    private record Obj(HFRWavefrontObject model) implements Model {
        @Override
        public int groups() {
            return model.groups.length;
        }

        @Override
        public String name(int p) {
            return model.groups[p].name;
        }

        @Override
        public float[] bounds(int p) {
            return model.groups[p].bounds();
        }

        @Override
        public float[] quads(int p) {
            return model.groups[p].quads(model.smoothing());
        }
    }
}
