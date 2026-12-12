package acup.gunfeel;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import acup.gunfeel.mixins.early.ActiveRenderInfoAccess;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.RenderSheep;
import net.minecraft.client.renderer.entity.RenderSlime;
import net.minecraft.entity.EntityLivingBase;

/**
 * The pose a mob is drawn in, taken while the game draws it (26.2's ModelPoseCapture and the rendered half of its
 * NtmMeshHits). 1.7.10 has no submits: RendererLivingEntity draws the model and then its passes (armour, wool, eyes) at
 * once, with GL's matrix. The mixins say when a mob, its model and a pass begin and end, and hand over each part drawn;
 * a part's matrix is GL's, less the world's view, times the part's own turn; its children's are worked out from it.
 * Nothing is posed or drawn a second time. Only the world's own pass counts, not a shader pack's shadow map, nor a
 * mob's picture in a menu, nor the one in a spawner's cage.
 */
public final class ModelPoseCapture {
    static final int MAX_NODES = 2048;

    /** a mob's model or a pass of it is being drawn; read at each part the game draws */
    public static boolean taking;

    // ---- the frame's pass of entities
    private static boolean world;
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final FloatBuffer READ = BufferUtils.createFloatBuffer(16);

    // ---- the mob: how many are being drawn within one another (only the first is taken)
    private static int depth;
    private static @Nullable EntityLivingBase entity;
    private static @Nullable ModelBase main;
    private static String passes = "";
    private static double atX, atY, atZ, originX, originY, originZ;
    private static float yaw, partial;
    private static boolean incomplete;
    private static int nodes;
    private static long spent;
    private static final List<ModelBox> BOXES = new ArrayList<>();

    // ---- the pass: 0 the model itself
    private static int pass;
    private static String suffix = "";
    private static @Nullable ModelBase model;
    private static @Nullable Map<ModelRenderer, String> names;
    private static ModelTextureMask.@Nullable Mask mask;
    private static @Nullable Object maskOf;
    // blended: a glow or a shell, whose cubes are taken whole
    private static boolean blended;
    // one GL matrix for the whole pass: the model makes no GL call between its parts
    private static boolean still, read;
    private static final Matrix4f GL = new Matrix4f();
    // the parts inside a part being drawn: they were taken with it
    private static int inside;

    // ---- what the mob drew: the part (a ModelRenderer or an OBJ's group), its matrix, its mask, its pass
    private static Object[] drawnParts = new Object[64];
    private static Matrix4f[] drawnAt = new Matrix4f[64];
    private static Object[] drawnMasks = new Object[64];
    private static int[] drawnPass = new int[64];
    private static int drawn;
    // a matrix for each step down the children
    private static final List<Matrix4f> STEPS = new ArrayList<>();
    private static final Matrix4f SCALED = new Matrix4f();

    // a part's finished name, by the pass's suffix
    private static final Map<String, Map<ModelRenderer, String>> LABELS = new HashMap<>();

    /**
     * The game's models that draw all their parts under one matrix, unless they are a child's (GL11 in their render):
     * GL is asked once a pass for these, once a part for any other.
     */
    private static final Set<Class<?>> STILL = Set.of(ModelBiped.class, ModelZombie.class, ModelZombieVillager.class, ModelSkeleton.class,
            ModelEnderman.class, ModelCreeper.class, ModelSpider.class, ModelQuadruped.class, ModelCow.class, ModelPig.class, ModelSheep1.class,
            ModelSheep2.class, ModelVillager.class, ModelWitch.class, ModelIronGolem.class, ModelBlaze.class, ModelSquid.class,
            ModelSnowMan.class, ModelSilverfish.class, ModelWither.class, ModelChicken.class, ModelWolf.class, ModelSlime.class,
            ModelMagmaCube.class, ModelOcelot.class, ModelBat.class);

    private static final ClassValue<String> PASSES = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> renderer) {
            boolean wool = RenderSheep.class.isAssignableFrom(renderer);
            // Random Things' spirit: a slime's two cubes
            boolean shell = RenderSlime.class.isAssignableFrom(renderer) || renderer.getName().equals("lumien.randomthings.Client.Renderer.RenderSpirit");
            boolean armor = RenderBiped.class.isAssignableFrom(renderer) || RenderPlayer.class.isAssignableFrom(renderer);
            return LayerParts.suffix(wool, shell, armor);
        }
    };

    // the model of a renderer that is no RendererLivingEntity (NTM's chopper, its worms): the first field with one
    private static final ClassValue<Optional<Field>> MODELS = new ClassValue<>() {
        @Override
        protected Optional<Field> computeValue(Class<?> renderer) {
            for (Class<?> c = renderer; c != null && c != Render.class; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !ModelBase.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    return Optional.of(f);
                } catch (RuntimeException ignored) {
                }
            }
            return Optional.empty();
        }
    };

    private ModelPoseCapture() {
    }

    // ---------------------------------------------------------------- the frame

    /** RenderGlobal begins to draw the entities; {@code shadow}: for a pack's shadow map */
    public static void entities(boolean shadow) {
        depth = 0;
        stop();
        world = !shadow && ModelHitClient.enabled();
        if (world) INVERSE.set(0, ActiveRenderInfoAccess.gunfeel$modelview()).invertAffine();
    }

    public static void entitiesDone() {
        world = false;
        depth = 0;
        stop();
    }

    // ---------------------------------------------------------------- a mob

    /** a mob's renderer begins, the mob at x, y, z off the viewer: where the feet are drawn */
    public static void begin(EntityLivingBase mob, @Nullable ModelBase of, Class<?> renderer, double x, double y, double z, float partialTick) {
        if (!world || depth++ > 0) return;
        if (!ModelHitClient.eligible(mob) || mob.worldObj.getEntityByID(mob.getEntityId()) != mob) return;
        spent = 0;
        entity = mob;
        main = of;
        passes = PASSES.get(renderer);
        atX = x;
        atY = y;
        atZ = z;
        originX = RenderManager.renderPosX + x;
        originY = RenderManager.renderPosY + y;
        originZ = RenderManager.renderPosZ + z;
        partial = partialTick;
        yaw = mob.prevRenderYawOffset + wrap(mob.renderYawOffset - mob.prevRenderYawOffset) * partialTick;
        incomplete = false;
        nodes = drawn = pass = 0;
        BOXES.clear();
    }

    // a renderer that is no RendererLivingEntity: all it draws is the mob
    public static void beginPlain(EntityLivingBase mob, Render renderer, double x, double y, double z, float partialTick) {
        if (!world) return;
        ModelBase of = null;
        Optional<Field> field = MODELS.get(renderer.getClass());
        if (field.isPresent()) try {
            of = (ModelBase) field.get().get(renderer);
        } catch (IllegalAccessException ignored) {
        }
        begin(mob, of, renderer.getClass(), x, y, z, partialTick);
        if (depth == 1) model();
    }

    /** the body's turn as the renderer turns it (rotateCorpse) */
    public static void turned(float bodyYaw) {
        if (depth == 1) yaw = bodyYaw;
    }

    /** the mob is drawn: its pose goes to the hits */
    public static void end() {
        if (depth == 0 || --depth > 0) return;
        EntityLivingBase mob = entity;
        boolean whole = !incomplete;
        stop();
        if (mob == null) return;
        long from = System.nanoTime();
        if (!whole) {
            ModelHitLog.event("client", "prepared_geometry_incomplete", mob, () -> "nodes=" + nodes + " boxes=" + BOXES.size());
        } else if (!BOXES.isEmpty()) {
            ModelHitClient.publishAt(mob, ModelHits.takenYaw(mob, yaw, partial), BOXES, "drawn", originX, originY, originZ);
        }
        ModelHitClient.captureCost(spent + System.nanoTime() - from);
    }

    private static void stop() {
        taking = false;
        entity = null;
        main = model = null;
        names = null;
        mask = null;
        maskOf = null;
        inside = 0;
    }

    // ---------------------------------------------------------------- the model and its passes

    /** the mob's own model is about to be drawn */
    public static void model() {
        if (depth == 1 && entity != null) begin(main, "");
    }

    /** a pass over it: the armour, the wool, the eyes */
    public static void pass(ModelBase of) {
        if (depth != 1 || entity == null) return;
        pass++;
        begin(of, passes);
    }

    private static void begin(@Nullable ModelBase of, String called) {
        model = of;
        names = of == null ? null : ModelNames.of(of);
        suffix = called;
        still = of != null && !of.isChild && STILL.contains(of.getClass());
        read = false;
        mask = null;
        maskOf = null;
        // an armour's and the wool's own holes count; a glow's do not
        blended = pass > 0 && !called.equals(LayerParts.ARMOR) && !called.equals(HitFilters.WOOL) && GL11.glIsEnabled(GL11.GL_BLEND);
        inside = 0;
        taking = true;
    }

    /** the model, or the pass, is drawn */
    public static void done() {
        if (depth != 1) return;
        taking = false;
        inside = 0;
    }

    /** the world's own mobs are being drawn now, not a menu's picture of one */
    static boolean world() {
        return world;
    }

    static void failed(RuntimeException ex) {
        incomplete = true;
        taking = false;
        EntityLivingBase mob = entity;
        ModelHitLog.event("client", "prepared_capture_failed", mob, ex::toString);
    }

    // ---------------------------------------------------------------- a part

    /** a part begins to be drawn, with its children; {@code rotated}: renderWithRotation, which draws none */
    public static void part(ModelRenderer part, float scale, boolean rotated) {
        // a plain child was taken with its parent; one of a mod's own class may turn itself its own way
        if (inside++ > 0 && part.getClass() == ModelRenderer.class) return;
        if (depth != 1 || part.isHidden || !part.showModel) return;
        long from = System.nanoTime();
        try {
            take(part, scale, rotated);
        } catch (RuntimeException ex) {
            failed(ex);
        }
        spent += System.nanoTime() - from;
    }

    public static void partDone() {
        if (inside > 0) inside--;
    }

    private static void take(ModelRenderer part, float scale, boolean rotated) {
        Matrix4f at = slot();
        // drawn by its parent, which has moved GL's matrix
        if (inside > 1) read = false;
        matrix(at);
        if (inside > 1) read = false;
        ModelCubes.local(at, part, scale, rotated);
        var texture = mask();
        String path = path(part);
        int ordinal = 0;
        for (int i = 0; i < drawn; i++) {
            if (drawnParts[i] == part) {
                if (drawnAt[i].equals(at, 1e-5F)) {
                    if (suffix.isEmpty() || drawnMasks[i] == texture) return;
                } else if (drawnPass[i] == pass) ordinal++;
            } else if (pass > 0 && suffix.isEmpty() && drawnPass[i] == 0 && drawnParts[i] instanceof ModelRenderer of && drawnAt[i].equals(at, 1e-5F)
                    && sameCubes(of, part)) return; // the spider's eyes: a second model the very shape of the first
        }
        keep(part, texture);
        node(part, at, scale, path, ordinal, texture, 0, rotated);
    }

    /** an OBJ model is about to draw groups: GL's matrix is theirs */
    static void mesh() {
        read = false;
        matrix(SCALED);
        read = false;
    }

    /** a group of it ({@link #mesh}) */
    static void group(Object group, String name) {
        if (depth != 1) return;
        var texture = mask();
        for (int i = 0; i < drawn; i++) if (drawnParts[i] == group && drawnMasks[i] == texture && drawnAt[i].equals(GL, 1e-5F)) return;
        Matrix4f at = slot().set(GL);
        keep(group, texture);
        ModelMeshCapture.geometry(group, texture).append(BOXES, name, at, -atX, -atY, -atZ);
        if (BOXES.size() > ModelPosePayload.MAX_BOXES) incomplete = true;
    }

    static void spent(long from) {
        spent += System.nanoTime() - from;
    }

    // ---------------------------------------------------------------- inside

    private static Matrix4f slot() {
        if (drawn == drawnParts.length) {
            int n = drawn * 2;
            drawnParts = java.util.Arrays.copyOf(drawnParts, n);
            drawnAt = java.util.Arrays.copyOf(drawnAt, n);
            drawnMasks = java.util.Arrays.copyOf(drawnMasks, n);
            drawnPass = java.util.Arrays.copyOf(drawnPass, n);
        }
        Matrix4f m = drawnAt[drawn];
        return m != null ? m : (drawnAt[drawn] = new Matrix4f());
    }

    private static void keep(Object part, Object texture) {
        drawnParts[drawn] = part;
        drawnMasks[drawn] = texture;
        drawnPass[drawn++] = pass;
    }

    // GL's matrix less the world's view: from the model's own frame to the viewer's
    private static void matrix(Matrix4f out) {
        if (!read || !still) {
            READ.clear();
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, READ);
            INVERSE.mul(GL.set(0, READ), GL);
            read = true;
        }
        out.set(GL);
    }

    private static void node(ModelRenderer part, Matrix4f at, float scale, String path, int ordinal, ModelTextureMask.Mask texture, int step,
            boolean alone) {
        if (++nodes > MAX_NODES) {
            incomplete = true;
            return;
        }
        List<net.minecraft.client.model.ModelBox> cubes = part.cubeList;
        if (cubes != null && !cubes.isEmpty()) {
            String name = name(part, path, ordinal);
            // core's cubes are in sixteenths; a part is drawn at `scale` a pixel
            Matrix4f cube = scale == 0.0625F ? at : SCALED.set(at).scale(scale * 16F);
            for (int i = 0; i < cubes.size(); i++) {
                cube(cubes.get(i), texture).append(BOXES, name, cube, -atX, -atY, -atZ);
                if (BOXES.size() > ModelPosePayload.MAX_BOXES) {
                    incomplete = true;
                    return;
                }
            }
        }
        if (alone || part.childModels == null) return;
        for (int i = 0; i < part.childModels.size(); i++) {
            ModelRenderer child = part.childModels.get(i);
            if (child == null || child.isHidden || !child.showModel || child.getClass() != ModelRenderer.class) continue;
            while (STEPS.size() <= step) STEPS.add(new Matrix4f());
            Matrix4f m = STEPS.get(step).set(at);
            ModelCubes.local(m, child, scale, false);
            String called = names == null ? null : names.get(child);
            node(child, m, scale, called == null ? path + "/" + i : called, ordinal, texture, step + 1, false);
        }
    }

    private static ModelCubeGeometry cube(net.minecraft.client.model.ModelBox box, ModelTextureMask.Mask texture) {
        if (blended) {
            ModelCubeGeometry raw = ModelTextureMask.whole().cube(box);
            float[] b = raw.bounds();
            if (b[3] > b[0] && b[4] > b[1] && b[5] > b[2]) return raw;
        }
        return texture.cube(box);
    }

    private static boolean sameCubes(ModelRenderer a, ModelRenderer b) {
        if (a.cubeList == null || b.cubeList == null || a.cubeList.size() != b.cubeList.size()) return false;
        for (int i = 0; i < a.cubeList.size(); i++)
            if (!java.util.Arrays.equals(ModelTextureMask.whole().cube(a.cubeList.get(i)).bounds(), ModelTextureMask.whole().cube(b.cubeList.get(i)).bounds()))
                return false;
        return true;
    }

    // the texture may be bound between the parts too
    private static ModelTextureMask.Mask mask() {
        var m = mask;
        if (m == null || maskOf != ModelTextureMask.bound) {
            maskOf = ModelTextureMask.bound;
            mask = m = ModelTextureMask.current();
        }
        return m;
    }

    private static String path(ModelRenderer part) {
        if (names == null) return "root/part";
        String path = names.get(part);
        if (path == null) names.put(part, path = "root/part" + names.size());
        return path;
    }

    private static String name(ModelRenderer part, String path, int ordinal) {
        if (ordinal > 0 || model instanceof ModelDragon) return ModelNames.draw(model, path, ordinal) + suffix;
        Map<ModelRenderer, String> done = LABELS.computeIfAbsent(suffix, k -> new IdentityHashMap<>());
        String name = done.get(part);
        if (name == null) done.put(part, name = LayerParts.label(path) + suffix);
        return name;
    }

    private static float wrap(float degrees) {
        return net.minecraft.util.MathHelper.wrapAngleTo180_float(degrees);
    }

    static void clear() {
        LABELS.clear();
        java.util.Arrays.fill(drawnParts, null);
        java.util.Arrays.fill(drawnMasks, null);
        drawn = 0;
    }
}
