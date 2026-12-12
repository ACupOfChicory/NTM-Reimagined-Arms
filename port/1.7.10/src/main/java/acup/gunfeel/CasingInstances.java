package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import com.hbm.main.ResourceManager;
import com.hbm.particle.ParticleSpentCasing;
import com.hbm.particle.SpentCasing;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.S_Face;
import com.hbm.render.loader.S_GroupObject;

import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.render.Instanced;
import acup.gunfeel.render.MeshVertices;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraftforge.client.model.obj.TextureCoordinate;
import net.minecraftforge.client.model.obj.Vertex;

/**
 * NTM's spent casings' bodies drawn by the GPU, one draw for each part of the casing model. NTM sets the GL matrix,
 * the light and the texture and draws each part of each casing by itself; here a frame sends only each casing's
 * matrices, colour and light. The picture is NTM's: its model and texture, lit and fogged as the fixed pipeline does
 * it, the same casings (CasingCull).
 *
 * <p>Drawn once the solid world is, just before the game's particles, where NTM draws them. Not with a shader pack (it
 * draws into its own targets: NTM's way then), and off for good, with a line in the log, should its program not
 * compile or the draw fail. The grouping, the blocks of poses and the switch off are core's (CasingBatches).
 */
public final class CasingInstances {
    /** the stand's switch */
    public static volatile boolean on = true;

    static final int MAX_PARTS = 4;
    // NTM's scale of the model (ParticleSpentCasing.dScale)
    private static final float SCALE = 0.05F;

    private static final List<String> NAMES = new ArrayList<>();
    /** a casing type's parts (its own array of names) as numbers for core: places in NAMES */
    private static final Map<String[], int[]> PARTS = new IdentityHashMap<>();
    private static final Map<Integer, Integer> MESHES = new HashMap<>();
    /** parts that made no mesh with this model */
    private static final Set<Integer> EMPTY = new HashSet<>();
    private static @Nullable Object meshesOf;
    private static boolean wired;

    private static final Matrix4f POSE = new Matrix4f();
    private static final Matrix3f NORMAL = new Matrix3f();

    private CasingInstances() {
    }

    /** once, the first world entered (the program's files are the game's resources): the casings' place in the frame */
    static void wire() {
        if (wired) return;
        wired = true;
        // first what takes the frame's casings, then core's draw of them: drawers of one place go in their order
        RenderFrame1710.PORT.drawer(Intent.AFTER_OPAQUE_SOLID, CasingCull::draw);
        RenderFrame1710.PORT.instancedSource(CasingBatches.MATERIAL.name(), new Instanced("casing_instances", () -> {
            TextureManager textures = Minecraft.getMinecraft().getTextureManager();
            textures.bindTexture(ResourceManager.casings_tex);
            return textures.getTexture(ResourceManager.casings_tex).getGlTextureId();
        }, "CasingPoses", CasingBatches.BLOCK));
        CasingBatches.init(RenderFrame1710.PORT, new CasingBatches.Host() {
            @Override
            public int mesh(int part) {
                Integer m = MESHES.get(part);
                return m == null ? RenderPort.NONE : m;
            }

            @Override
            public boolean ready() {
                return true;
            }

            @Override
            public void off(String why) {
                GunFeel.LOGGER.info("[casings] instanced draw off, NTM draws them: {}", why);
            }
        });
        // NTM reads its models anew into the same objects
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager resources)
            resources.registerReloadListener(manager -> clear());
    }

    /** this frame's casings begin */
    static void begin() {
        CasingBatches.begin();
    }

    /** Takes a casing's body for the instanced draw: false when it is to be drawn NTM's way (off, a casing of more parts than kept). */
    static boolean take(ParticleSpentCasing casing, SpentCasing config) {
        try {
            return takeChecked(casing, config);
        } catch (RuntimeException | LinkageError e) {
            CasingBatches.off(e.toString());
            return false;
        }
    }

    private static boolean takeChecked(ParticleSpentCasing casing, SpentCasing config) {
        if (!on || !Config.casingInstances || CasingBatches.failed()) return false;
        int[] parts = parts(config.getType().partNames), cs = config.getColors();
        if (parts.length > MAX_PARTS || cs == null || cs.length < parts.length) return false;
        // each part's mesh made now: a part with none (the model not loaded) is drawn NTM's way
        Object model = ResourceManager.casings;
        if (model == null) return false;
        if (meshesOf != model) {
            clear();
            meshesOf = model;
        }
        for (int part : parts) if (mesh(part) == null) return false;
        pose(casing, config);
        float[] poses = CasingBatches.poses();
        int k = CasingBatches.count() * 25;
        POSE.get(poses, k);
        NORMAL.get(poses, k + 16);
        CasingBatches.add(CasingCull.light(casing), parts, cs);
        return true;
    }

    // NTM's GL calls (ParticleSpentCasing.renderParticle) as a matrix from the mod's camera
    private static void pose(ParticleSpentCasing c, SpentCasing config) {
        float t = CasingCull.partial();
        pose(POSE, CasingCull.x(c), CasingCull.y(c), CasingCull.z(c), c.prevRotationYaw + (c.rotationYaw - c.prevRotationYaw) * t,
                c.prevRotationPitch + (c.rotationPitch - c.prevRotationPitch) * t, config.getScaleX(), config.getScaleY(), config.getScaleZ());
        POSE.normal(NORMAL);
    }

    static Matrix4f pose(Matrix4f to, float x, float y, float z, float yaw, float pitch, float sx, float sy, float sz) {
        return to.translation(x, y, z).scale(SCALE).rotateY((float) Math.toRadians(180F - yaw)).rotateX((float) Math.toRadians(-pitch))
                .scale(sx, sy, sz);
    }

    private static int[] parts(String[] names) {
        int[] known = PARTS.get(names);
        if (known != null) return known;
        int[] parts = new int[names.length];
        for (int i = 0; i < parts.length; i++) {
            int at = NAMES.indexOf(names[i]);
            if (at < 0) {
                at = NAMES.size();
                NAMES.add(names[i]);
            }
            parts[i] = at;
        }
        PARTS.put(names, parts);
        return parts;
    }

    // a part of NTM's casing model as NTM draws it, unmoved, white, unlit: the program moves, colours and lights it
    private static @Nullable Integer mesh(int part) {
        Integer cached = MESHES.get(part);
        if (cached != null || EMPTY.contains(part)) return cached;
        HFRWavefrontObject model = Arms.source(ResourceManager.casings);
        MeshVertices out = new MeshVertices();
        if (model != null) for (S_GroupObject g : model.groupObjects)
            if (g.name.equalsIgnoreCase(NAMES.get(part))) for (S_Face f : g.faces) face(out, f);
        // a part with no mesh stays NTM's for this model (not built again each casing, each frame)
        if (out.count() == 0) {
            EMPTY.add(part);
            return null;
        }
        int mesh = out.keep(RenderFrame1710.PORT);
        MESHES.put(part, mesh);
        return mesh;
    }

    private static void face(MeshVertices out, S_Face f) {
        for (int i = 1; i + 1 < f.vertices.length; i++) {
            corner(out, f, 0);
            corner(out, f, i);
            corner(out, f, i + 1);
        }
    }

    private static void corner(MeshVertices out, S_Face f, int i) {
        Vertex v = f.vertices[i], n = f.vertexNormals[i];
        TextureCoordinate t = f.textureCoordinates != null && f.textureCoordinates.length > 0 ? f.textureCoordinates[i] : null;
        out.add(v.x, v.y, v.z, t == null ? 0F : t.u, t == null ? 0F : t.v, n.x, n.y, n.z);
    }

    /** the meshes (another model, the resources read anew, the world left) */
    static void clear() {
        for (int m : MESHES.values()) RenderFrame1710.PORT.free(m);
        MESHES.clear();
        EMPTY.clear();
        meshesOf = null;
    }

    static void leave() {
        if (!wired) return;
        clear();
        CasingBatches.leave();
    }
}
