package acup.ntmarms.scope;

import acup.ntmarms.GameMath;
import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * The glass at the eye's end of a scope, in the units of the gun's model, whose barrel is its z but for {@code turn}
 * degrees about y: the model and the part it is of, its middle, its radius; {@code size}: a unit of the model in blocks,
 * {@code ahead}: where NTM begins to place the gun; {@code far}: from the eye to the glass once aimed, in blocks; {@code zoom}:
 * how many times nearer all is; {@code reticle}: textures/scope/; {@code cold}: how grey the picture is. {@code model} is
 * NTM's name of it, or one of the mod's own guns
 */
public record Lens(String model, String part, float turn, float x, float y, float z, float radius, float size, float ahead, float far, float zoom, String reticle, float cold) {
    /** the glass on the screen: its middle and radii from -1 to 1 as OpenGL has them; how far it is open; its reticle;
     * {@code swell}: how much larger than at rest a shot makes all in it; {@code cold}: how much of the colour is left out */
    public record Glass(float x, float y, float width, float height, float open, String reticle, float sight, float swell, float cold) {
    }

    /** the glass's radius by its distance: all scopes are as large before the eye; the reticle's half by the screen's half height */
    private static final float WIDE = 0.294F, SIGHT = 0.4F;
    /** the most a shot brings a scope nearer, by its distance: TaCZ's scopes grow by a sixth */
    private static final float PUSH = 0.115F;
    /** from what part of the aiming on the glass opens */
    private static final float OPENS = 0.55F;
    /** the corners of the glass's edge */
    static final int POINTS = 40;

    private static final Map<String, Lens> GUNS = new HashMap<>();

    static {
        // NTM's shares of the field of view as TaCZ counts nearness: 0.66 of 70 degrees is 3.3 times, 0.75 4.55, 0.8 5.7
        Lens g3 = of("g3", "Scope", 0F, 1.84F, -5.76F, 0.34F, 0.375F, 3.3F, "g3"), amat = of("amat", "Scope", 0F, 1.625F, -7.01F, 0.328F, 0.375F, 5.7F, "amat"),
                revolver = new Lens("lilmac", "Scope", -90F, 0F, 4.875F, -5.135F, 0.68F, 0.125F, 1F, 0.68F * 0.125F / WIDE, 3.3F, "revolver", 0F);
        GUNS.put("gun_g3", g3);
        GUNS.put("gun_g3_zebra", g3);
        GUNS.put("gun_amat", amat);
        GUNS.put("gun_amat_subtlety", amat);
        GUNS.put("gun_amat_penance", new Lens(amat.model, amat.part, 0F, amat.x, amat.y, amat.z, amat.radius, amat.size, amat.ahead, amat.far, amat.zoom, "penance", 0.8F));
        GUNS.put("gun_lasrifle", of("lasrifle", "Scope", 0F, 2.9375F, -4.76F, 0.45F, 0.3125F, 4.55F, "lasrifle"));
        GUNS.put("gun_stg77", of("stg77", "Gun", 0F, 1.4375F, -2.76F, 0.283F, 0.5F, 3.3F, "stg77"));
        GUNS.put("gun_carbine", of("carbine", "Scope", 0F, 2F, -1.885F, 0.34F, 0.5F, 3.3F, "carbine"));
        GUNS.put("gun_mas36", of("mas36", "Scope", 0.5625F, 1.969F, -4.948F, 0.4535F, 0.375F, 3.3F, "mas36"));
        GUNS.put("gun_charge_thrower", of("charge_thrower", "Scope", 0.3125F, 1.625F, -5.01F, 0.17F, 0.5F, 3.3F, "thrower"));
        GUNS.put("gun_heavy_revolver", revolver);
        GUNS.put("gun_heavy_revolver_lilmac", revolver);
        // two of the mod's own
        GUNS.put("gun_mandrake", of("gun_mandrake", "Scope", 0F, 2.167F, -0.52F, 0.365F, 0.5F, 2.2F, "mandrake"));
        GUNS.put("gun_selfcharger", of("gun_selfcharger", "Scope", 0.168F, 2.562F, -1.03F, 0.158F, 0.5F, 4.55F, "selfcharger"));
    }

    private static Lens of(String model, String part, float x, float y, float z, float radius, float size, float zoom, String reticle) {
        return new Lens(model, part, 0F, x, y, z, radius, size, 0.875F, radius * size / WIDE, zoom, reticle, 0F);
    }

    /** the glass of the gun of this name (gun_g3), null if it has none */
    public static Lens of(String gun) {
        return gun == null ? null : GUNS.get(gun);
    }

    /** the glass's middle straight before the eye, {@code far} from it */
    public void place(Vector3f aimed) {
        aimed.set(-x * size, -y * size, far - ahead - z * size);
    }

    /** the most a shot brings it nearer, in blocks */
    public float push() {
        return far * PUSH;
    }

    /** a share of the way from the glass to the eye, in the model's units */
    float near(float share) {
        return far * share / size;
    }

    /** how far the glass is open, by how far the gun is raised */
    public static float open(float aimed) {
        float t = GameMath.clamp((aimed - OPENS) / (1F - OPENS), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    /**
     * the cone of what is seen through it, null if it is not all before the eye. {@code place}: the pose its part is drawn
     * with, {@code view}: what the game's own matrix adds to it
     */
    public LensCut cut(Matrix4fc view, Matrix4fc place, float open) {
        Vector3f eye = view.invert(new Matrix4f()).transformPosition(new Vector3f());
        float[][] rim = new float[POINTS][];
        for (int i = 0; i < POINTS; i++) {
            Vector3f v = place.transformPosition(edge(i, open));
            if (view.transformPosition(v, new Vector3f()).z > -0.02F) return null;
            rim[i] = new float[] {v.x, v.y, v.z};
        }
        return new LensCut(new float[] {eye.x, eye.y, eye.z}, rim);
    }

    /** the corners round what is open of it, in its model's space, in order: a flat convex polygon */
    public Vector3f[] edge(float open) {
        Vector3f[] out = new Vector3f[POINTS];
        for (int i = 0; i < POINTS; i++) out[i] = edge(i, open);
        return out;
    }

    private Vector3f edge(int point, float open) {
        float a = GameMath.TWO_PI * point / POINTS;
        return new Vector3f(x + GameMath.cos(a) * radius * open, y + GameMath.sin(a) * radius * open, z);
    }

    /** where it is on the screen, null if nowhere; {@code screen}: from its model to the screen, {@code nearer}: than at rest, in blocks */
    public Glass seen(Matrix4fc screen, float nearer, float open) {
        float r = radius * open;
        Vector4f middle = screen.transform(new Vector4f(x, y, z, 1F)), side = screen.transform(new Vector4f(x - r, y, z, 1F)), top = screen.transform(new Vector4f(x, y + r, z, 1F));
        if (middle.w <= 0F || side.w <= 0F || top.w <= 0F) return null;
        float atX = middle.x / middle.w, atY = middle.y / middle.w;
        return new Glass(atX, atY, (float) Math.hypot(side.x / side.w - atX, side.y / side.w - atY), (float) Math.hypot(top.x / top.w - atX, top.y / top.w - atY),
                open, reticle, SIGHT, swell(middle.w, nearer, open), cold);
    }

    // whatever brings the scope nearer, a shot or the hand at the bolt, brings its picture nearer too
    private float swell(float distance, float nearer, float open) {
        float shot = (distance + nearer) / distance;
        return Math.max(1F, GameMath.lerp(open, shot, far / distance));
    }
}
