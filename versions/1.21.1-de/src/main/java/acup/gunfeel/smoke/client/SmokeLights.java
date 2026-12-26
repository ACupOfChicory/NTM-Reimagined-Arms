package acup.gunfeel.smoke.client;

import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.backport.client.rendertype.RenderPipeline;
import com.hbm.backport.client.rendertype.RenderTypeInfo;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.gunfeel.GunFeel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 1.21.1's copy of the root's SmokeLights: NTM's lights are drawn once more right after the smoke is laid and add what
 * the smoke behind them took. The same lights and the root's shader, on plain OpenGL. What differs:
 * <ul>
 * <li>The shader's imports of 26.2's own files, which 1.21.1 does not have or has otherwise, are put in from here
 * ({@link #IMPORTS}): the fog, the lightmap and the light by the side as NTM DE's shaders have them.</li>
 * <li>NTM DE draws a thing as it is submitted (MixinBackportGeometryHits); there the light's vertices are kept too.</li>
 * </ul>
 */
public final class SmokeLights {
    // what NTM's shaders do to the light, each a define of ours
    static final int TEXTURED = 1, LIGHTMAP = 2, FOG = 4, SIDED = 8, CULL = 16;
    // over a shader pack's picture; of those the hand's lights and the ribbons
    static final int PACK = 32, HELD = 64, SOLID = 128;
    /** NTM's pipelines of light by their location, and how each is drawn again */
    static final Map<String, Integer> AGAIN = Map.of(
            "minecraft:pipeline/ntm_beam_additive", FOG,
            "minecraft:pipeline/ntm_beam_additive_cull", FOG | CULL,
            "minecraft:pipeline/ntm_beam_additive_no_fog", 0,
            "minecraft:pipeline/ntm_weapon_flash", TEXTURED | FOG,
            "minecraft:pipeline/ntm_particle_flash_no_fog", TEXTURED | LIGHTMAP,
            "minecraft:pipeline/ntm_particle_flash_no_fog_cull", TEXTURED | LIGHTMAP | CULL,
            "minecraft:pipeline/ntm_weapon_flash_lit", TEXTURED | LIGHTMAP | FOG | SIDED);

    /** 26.2's shader files the light's shader asks for, as 1.21.1 and NTM DE (backport_fog, backport_light) have them */
    static final Map<String, String> IMPORTS = Map.of(
            "minecraft:dynamictransforms.glsl", """
                    uniform mat4 ModelViewMat;
                    uniform vec4 ColorModulator;
                    """,
            "minecraft:fog.glsl", """
                    uniform float FogStart;
                    uniform float FogEnd;
                    uniform int FogShape;
                    #define FogEnvironmentalStart FogStart
                    #define FogEnvironmentalEnd FogEnd
                    #define FogRenderDistanceStart FogStart
                    #define FogRenderDistanceEnd FogEnd
                    float fog_spherical_distance(vec3 pos) {
                        return FogShape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
                    }
                    float fog_cylindrical_distance(vec3 pos) {
                        return fog_spherical_distance(pos);
                    }
                    float total_fog_value(float spherical, float cylindrical, float start, float end, float farStart, float farEnd) {
                        if (spherical <= start) return 0.0;
                        return spherical < end ? smoothstep(start, end, spherical) : 1.0;
                    }
                    """,
            "minecraft:light.glsl", """
                    uniform vec3 Light0_Direction;
                    uniform vec3 Light1_Direction;
                    vec4 minecraft_mix_light(vec3 one, vec3 two, vec3 normal, vec4 color) {
                        float lit = max(0.0, dot(normalize(one), normal)) + max(0.0, dot(normalize(two), normal));
                        return vec4(color.rgb * min(1.0, lit * 0.6 + 0.4), color.a);
                    }
                    """,
            "minecraft:sample_lightmap.glsl", """
                    vec4 sample_lightmap(sampler2D map, ivec2 uv) {
                        return texelFetch(map, uv / 16, 0);
                    }
                    """);

    // a linked program and the places of its uniforms
    private static final class Lit {
        final int id;
        private final Map<String, Integer> places = new HashMap<>();

        Lit(int id) {
            this.id = id;
        }

        int at(String name) {
            return places.computeIfAbsent(name, n -> GlStateManager._glGetUniformLocation(id, n));
        }
    }

    // the lights of one render type: this frame's vertices (null: none), and what holds them
    static final class Kept {
        final RenderType type;
        final int how;
        final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 13);
        BufferBuilder written;
        VertexBuffer mesh;
        // the hand's: what it was drawn by
        Matrix4f projection, view;

        Kept(RenderType type, int how) {
            this.type = type;
            this.how = how;
        }

        BufferBuilder written() {
            if (written == null) written = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, format(how));
            return written;
        }

        void drop() {
            written = null;
            // discard() lets go only what was built: vertices of a frame never laid, or of a pack's shadow map, would
            // stay and be drawn in the place of the next ones
            bytes.build();
            bytes.discard();
        }
    }

    private static final Map<RenderType, Kept> KEPT = new LinkedHashMap<>(), KEPT_HAND = new LinkedHashMap<>();
    // a pipeline's answer from AGAIN, asked for each thing submitted; -1: not a light
    private static final Map<RenderPipeline, Integer> KNOWN = new IdentityHashMap<>();
    private static final Map<Integer, Lit> PROGRAMS = new HashMap<>();
    private static boolean keeping, broken;
    // the fog the lights were drawn with
    private static float fogStart, fogEnd;
    private static int fogShape;

    private SmokeLights() {
    }

    public static void register() {
        // the entities and the particles come after this stage, the hand and the screens after the smoke is laid
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
            drop();
            keeping = !broken && SmokeRender.mayWait();
        });
    }

    static VertexFormat format(int how) {
        return (how & TEXTURED) != 0 ? DefaultVertexFormat.NEW_ENTITY : DefaultVertexFormat.POSITION_COLOR;
    }

    static String defines(int how) {
        StringBuilder out = new StringBuilder();
        // (culled or not is the state's)
        String[] names = {"TEXTURED", "LIGHTMAP", "FOG", "SIDED", null, "PACK", "HELD", "SOLID"};
        for (int i = 0; i < names.length; i++) if (names[i] != null && (how & 1 << i) != 0) out.append(out.isEmpty() ? "" : " ").append(names[i]);
        return out.isEmpty() ? null : out.toString();
    }

    private static int how(RenderType type) {
        RenderPipeline p = RenderTypeInfo.pipeline(type);
        return p == null ? -1 : KNOWN.computeIfAbsent(p, k -> AGAIN.getOrDefault(k.getLocation().toString(), -1));
    }

    /**
     * A thing NTM DE is about to draw: if it is a light, its vertices are kept too when smoke may be laid over it. They
     * are written by the thing itself, not by what is drawn for it (NtmMeshHits), which would count them twice.
     */
    public static SubmitNodeCollector.CustomGeometryRenderer wrap(SubmitNodeCollector.CustomGeometryRenderer drawn,
            SubmitNodeCollector.CustomGeometryRenderer thing, RenderType type) {
        if (!keeping) return drawn;
        int how = how(type);
        if (how < 0) return drawn;
        return (pose, vc) -> {
            drawn.render(pose, vc);
            try {
                boolean hand = SmokeRender.irisHand();
                fogStart = RenderSystem.getShaderFogStart();
                fogEnd = RenderSystem.getShaderFogEnd();
                fogShape = RenderSystem.getShaderFogShape().getIndex();
                if (hand) {
                    Kept k = KEPT_HAND.computeIfAbsent(type, t -> new Kept(t, how | HELD));
                    k.projection = new Matrix4f(SmokeRender.FLIP).mul(RenderSystem.getProjectionMatrix());
                    k.view = new Matrix4f(RenderSystem.getModelViewMatrix());
                    thing.render(pose, k.written());
                } else thing.render(pose, KEPT.computeIfAbsent(type, t -> new Kept(t, how)).written());
            } catch (RuntimeException x) {
                fail(x);
            }
        };
    }

    /** Where a ribbon drawn now is written too, by the level's own places; null: it is not to be drawn again. Only with a shader pack. */
    public static VertexConsumer ribbons() {
        if (!keeping || !SmokeRender.irisPack() || SmokeRender.irisHand()) return null;
        return KEPT.computeIfAbsent(RenderType.debugQuads(), t -> new Kept(t, SOLID)).written();
    }

    /** The smoke is laid: the lights over it. SmokeRender's GL state is saved by it, and its smoke info still bound. */
    static void lay(Matrix4fc view, RenderTarget main, boolean overPack) {
        try {
            for (Kept k : KEPT.values()) draw(k, overPack ? k.how | PACK : k.how, view, SmokeRender.projection(), main);
            if (overPack) for (Kept k : KEPT_HAND.values()) draw(k, k.how | PACK, k.view, k.projection, main);
        } catch (IOException | RuntimeException x) {
            fail(x);
        } finally {
            drop();
        }
    }

    private static void draw(Kept k, int how, Matrix4fc view, Matrix4fc projection, RenderTarget main) throws IOException {
        if (k.written == null) return;
        MeshData data = k.written.build();
        k.written = null;
        if (data == null) return;
        Lit p;
        try {
            p = program(how);
            if (k.mesh == null) k.mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            k.mesh.bind();
        } catch (IOException | RuntimeException x) {
            data.close();
            throw x;
        }
        k.mesh.upload(data);

        // the type's own textures and the level's light, as its own draw takes them
        k.type.setupRenderState();
        int texture = RenderSystem.getShaderTexture(0), lightmap = RenderSystem.getShaderTexture(2);
        ShaderInstance theirs = RenderSystem.getShader();
        GlStateManager._glUseProgram(p.id);
        if ((how & SIDED) != 0 && theirs != null) {
            RenderSystem.setupShaderLights(theirs);
            direction(p.at("Light0_Direction"), theirs.LIGHT0_DIRECTION);
            direction(p.at("Light1_Direction"), theirs.LIGHT1_DIRECTION);
        }
        k.type.clearRenderState();

        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._viewport(0, 0, main.width, main.height);
        SmokeRender.scissor();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._enableBlend();
        int under = (how & SOLID) != 0 ? GL11.GL_ONE_MINUS_SRC_ALPHA : GL11.GL_ONE;
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, under, GL11.GL_SRC_ALPHA, under);
        GlStateManager._colorMask(true, true, true, false);
        if ((how & CULL) != 0) GlStateManager._enableCull();
        else GlStateManager._disableCull();

        SmokeRender.matrix(p.at("ProjMat"), projection);
        SmokeRender.matrix(p.at("ModelViewMat"), view);
        GL20.glUniform4f(p.at("ColorModulator"), 1F, 1F, 1F, 1F);
        if ((how & FOG) != 0) {
            GL20.glUniform1f(p.at("FogStart"), fogStart);
            GL20.glUniform1f(p.at("FogEnd"), fogEnd);
            GlStateManager._glUniform1i(p.at("FogShape"), fogShape);
        }
        SmokeRender.bindLaid(p::at);
        if ((how & TEXTURED) != 0) texture(p.at("Sampler0"), 0, texture);
        if ((how & LIGHTMAP) != 0) texture(p.at("Sampler2"), 6, lightmap);
        k.mesh.bind();
        k.mesh.draw();
        VertexBuffer.unbind();
        // SmokeRender puts back the units up to 5
        if ((how & LIGHTMAP) != 0) texture(-1, 6, 0);
    }

    private static void direction(int at, Uniform from) {
        if (from == null) return;
        var v = from.getFloatBuffer();
        GL20.glUniform3f(at, v.get(0), v.get(1), v.get(2));
    }

    private static void texture(int at, int unit, int texture) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(texture);
        if (at >= 0) GlStateManager._glUniform1i(at, unit);
    }

    private static Lit program(int how) throws IOException {
        // culled or not is no part of the program
        int key = how & ~CULL;
        Lit p = PROGRAMS.get(key);
        if (p == null) PROGRAMS.put(key, p = new Lit(SmokeRender.program("light_over_smoke", defines(how), format(how))));
        return p;
    }

    // a frame over, laid or not
    static void drop() {
        keeping = false;
        for (Kept k : KEPT.values()) k.drop();
        for (Kept k : KEPT_HAND.values()) k.drop();
    }

    /** what they are drawn from, with the smoke's own; made again when a light needs it */
    static void release() {
        for (var kept : java.util.List.of(KEPT, KEPT_HAND)) {
            for (Kept k : kept.values()) {
                k.written = null;
                k.bytes.close();
                if (k.mesh != null) k.mesh.close();
            }
            kept.clear();
        }
        for (Lit p : PROGRAMS.values()) GL20.glDeleteProgram(p.id);
        PROGRAMS.clear();
        keeping = false;
    }

    private static void fail(Exception x) {
        broken = true;
        drop();
        GunFeel.LOGGER.warn("[smoke] NTM's lights could not be drawn over the smoke, from now on the smoke lies over them", x);
    }
}
