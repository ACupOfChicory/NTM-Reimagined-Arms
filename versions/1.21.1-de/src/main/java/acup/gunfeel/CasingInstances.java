package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.gunfeel.mixin.CasingInstanceAccess;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * 1.21.1-de's copy of the shared CasingInstances (26.2's): NTM's spent casings' bodies drawn by the GPU, one draw for
 * each part of the casing model (MixinCasingDraw), the grouping, the blocks of poses and the switch off core's
 * (CasingBatches) as there. 1.21.1's own: the program is a ShaderInstance (casing_instances.json under the node's
 * resources: its vertex shader, vanilla's rendertype_entity_cutout fragment), registered with the game's shaders; a
 * part's mesh is kept by RenderPort1211.keep; the frame's casings are drawn at the end of the submit
 * of their bodies (MixinCasingDraw's TAIL; NtmCasings: before the water), with the view NTM's draw takes. A shader that did not load leaves them
 * NTM's, with a line in the log.
 */
public final class CasingInstances {
    /** the stand's switch (FireStand alt=inst-/inst+) */
    public static volatile boolean on = true;

    static final int MAX_PARTS = 4;

    private static final Map<Integer, Integer> MESHES = new HashMap<>();
    private static ShaderInstance shader;
    private static Object meshesOf;
    private static RenderType type;
    private static boolean wired;

    private CasingInstances() {
    }

    // core's batches on the port, once: this program is the material core asks for
    private static void wire() {
        if (wired) return;
        wired = true;
        RenderPort1211.INSTANCE.instancedSource(CasingBatches.MATERIAL.name(),
                new RenderPort1211.Instanced(() -> shader, () -> type, "CasingPoses", CasingBatches.BLOCK));
        CasingBatches.init(acup.gunfeel.CoreServices.load(acup.gunfeel.host.render.RenderPort.class, acup.gunfeel.host.render.RenderPort.MISSING),
                new CasingBatches.Host() {
                    @Override
                    public int mesh(int part) {
                        Integer m = MESHES.get(part);
                        return m == null ? acup.gunfeel.host.render.RenderPort.NONE : m;
                    }

                    @Override
                    public boolean ready() {
                        return type != null;
                    }

                    @Override
                    public void off(String why) {
                        GunFeel.LOGGER.info("[casings] instanced draw off, NTM draws them: {}", why);
                    }
                });
    }

    /** the program loaded with the game's shaders; one that does not load leaves the casings NTM's (not the game down) */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "casing_instances"),
                        DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
            } catch (Exception x) {
                shader = null;
                GunFeel.LOGGER.warn("[casings] casing_instances did not load, NTM draws them: {}", x.toString());
            }
        });
    }

    /** the program, null until it loads or when it did not (ArmorInstances draws with it too) */
    static ShaderInstance shader() {
        return shader;
    }

    /** before NTM's casings go to the renderer this frame: core's frame of casings begins */
    public static void begin() {
        wire();
        CasingBatches.begin();
        type = null;
    }

    /**
     * Takes a casing's body for the instanced draw: false when it is to be drawn NTM's way (off, a shader pack, another
     * render type than the frame's first, a casing of more parts than kept).
     */
    public static boolean take(PoseStack stack, RenderType renderType, Object instance) {
        try {
            return takeChecked(stack, renderType, instance);
        } catch (RuntimeException | LinkageError e) {
            off(e.toString());
            return false;
        }
    }

    private static boolean takeChecked(PoseStack stack, RenderType renderType, Object instance) {
        if (!on || !Config.casingInstances || CasingBatches.failed() || !(instance instanceof CasingInstanceAccess casing)
                || acup.gunfeel.smoke.client.SmokeRender.irisPack()) return false;
        if (type == null) {
            // the shader loaded (else the draw would be skipped and the casings gone)
            if (shader == null) {
                off("its shader did not load");
                return false;
            }
            type = renderType;
        } else if (type != renderType) return false;
        var config = casing.gunfeel$config();
        int[] parts = config.getType().partIds(), cs = config.getColors();
        if (parts.length > MAX_PARTS || cs.length < parts.length) return false;
        // each part's mesh made now: a part with none (the model not loaded, mid-reload) is drawn NTM's way
        try {
            var model = com.hbm.main.ResourceManager.casings;
            if (model == null) return false;
            if (meshesOf != model) {
                clear();
                meshesOf = model;
            }
            for (int part : parts) if (mesh(part) == null) return false;
        } catch (RuntimeException e) {
            return false;
        }
        if (CasingBatches.failed()) return false;
        float[] poses = CasingBatches.poses();
        var pose = stack.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int k = CasingBatches.count() * 25;
        m.get(poses, k);
        n.get(poses, k + 16);
        CasingBatches.add(casing.gunfeel$light(), parts, cs);
        return true;
    }

    /** the frame's casings, at the end of DE's casing submit (MixinCasingDraw) */
    public static void draw(org.joml.Matrix4fc modelView) {
        RenderPort1211.afterOpaqueSolid(modelView);
    }

    // a part of NTM's casing model as NTM emits it, unmoved, white, unlit: the shader moves, colours and lights it
    /** parts that made no mesh with this model */
    private static final java.util.Set<Integer> EMPTY = new java.util.HashSet<>();

    private static Integer mesh(int part) {
        Integer cached = MESHES.get(part);
        if (cached != null || EMPTY.contains(part)) return cached;
        Integer mesh = null;
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(16384)) {
            var builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            com.hbm.main.ResourceManager.casings.renderPart(new PoseStack().last(), builder, 0, -1, part);
            MeshData data = builder.build();
            // keep closes the mesh
            if (data != null) mesh = RenderPort1211.INSTANCE.keep(data);
        }
        // a part with no mesh stays NTM's for this model (not built again each casing, each frame)
        if (mesh != null) MESHES.put(part, mesh);
        else EMPTY.add(part);
        return mesh;
    }

    private static void off(String why) {
        wire();
        CasingBatches.off(why);
    }

    /** the meshes (another model, or the level left: then the poses' buffers too) */
    public static void clear() {
        for (int m : MESHES.values()) RenderPort1211.INSTANCE.free(m);
        MESHES.clear();
        EMPTY.clear();
        meshesOf = null;
    }

    public static void leave() {
        clear();
        CasingBatches.leave();
        type = null;
    }
}
