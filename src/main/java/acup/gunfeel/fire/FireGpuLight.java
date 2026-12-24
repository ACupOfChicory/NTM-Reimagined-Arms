package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;

//? if >=26 {
import com.mojang.blaze3d.shaders.ShaderType;
//?}
import com.mojang.blaze3d.systems.RenderSystem;

import acup.gunfeel.DebugLog;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * The fires' light on the GPU (12-03, the owner's choice: a light of our own, faster than LambDynamicLights): the lights
 * {@link FireLight} picks, each frame in a uniform buffer of ours, and the world's vertex shaders (Sodium's sections and
 * the game's own: terrain, entities, particles, items, block entities) taking a vertex's block light as the more of its
 * own and the fires' at its place, before their lightmap. Nothing is built again, no light steps by blocks.
 * <p>
 * Put into the shaders' text as they are loaded ({@link #patch}, from ShaderManager.getShader; on 1.21.1 from
 * Program.compileShaderInternal and Sodium's own loader): a vertex shader is taken when it reads its lightmap in one of
 * the known ways and gives its fog the place from the eye as a plain name;
 * any other shader is left as it is. Only on OpenGL with GLSL 4.20's binding layout (or its extension): otherwise, and
 * with an Iris shader pack (no cubes of ours then), the light goes the old way (LDL or our block light).
 */
public final class FireGpuLight {
    /** The uniform buffer's binding: high, past those the game gives its own blocks. */
    static final int BINDING = 31;
    /** Lights in the buffer. */
    static final int MAX = 32;
    /**
     * Levels a light loses a block: as far as LambDynamicLights' lights reach (a level 15 one 7.75 blocks), so the fire
     * lights as far either way (12-03: at one a block every fire lit twice as far, the whole ground round the eye).
     */
    static final float FALLOFF = 15F / 7.75F;
    // (without GLSL 4.20's binding layout: the shader reads no light of ours, it compiles as it was)
    private static final String BLOCK = """
            #ifdef GL_ARB_shading_language_420pack
            layout(std140, binding = 31) uniform NtmFireLights {
                vec4 ntmFire[32]; // its place from the eye, its level
                vec4 ntmFireCount; // x: the lights, y: levels lost a block
            };
            // a place's block light from the fires: the most of each's level less its distance
            float ntmFireLevel(vec3 p) {
                float l = 0.0;
                int n = int(ntmFireCount.x);
                for (int i = 0; i < n; i++) l = max(l, ntmFire[i].w - distance(p, ntmFire[i].xyz) * ntmFireCount.y);
                return min(l, 15.0);
            }
            ivec2 ntmFireUv(ivec2 uv, vec3 p) {
                return ivec2(max(uv.x, int(ntmFireLevel(p) * 16.0)), uv.y);
            }
            vec2 ntmFireSt(vec2 st, vec3 p) {
                float l = ntmFireLevel(p);
                return l > 0.0 ? vec2(max(st.x, (l * 16.0 + 8.0) / 256.0), st.y) : st;
            }
            #else
            ivec2 ntmFireUv(ivec2 uv, vec3 p) {
                return uv;
            }
            vec2 ntmFireSt(vec2 st, vec3 p) {
                return st;
            }
            #endif
            """;
    // 1.21.1's entities, particles and items take one whole level of the lightmap (texelFetch). Where a fire gives more
    // than their own the map is read between its levels, so their light does not step as the fire or they move; where it
    // does not, the very texel they read before
    private static final String FETCH = """
            vec4 ntmFireFetch(sampler2D map, ivec2 uv, vec3 p) {
            #ifdef GL_ARB_shading_language_420pack
                float l = ntmFireLevel(p) * 16.0;
                if (l > float(uv.x)) return texture(map, vec2(l + 8.0, float(uv.y / 16 * 16) + 8.0) / 256.0);
            #endif
                return texelFetch(map, uv / 16, 0);
            }
            """;
    // the game's lightmap read and the place it gives its fog (1.21.1: with the fog's shape; its entities' texel);
    // Sodium's
    private static final Pattern MC_LIGHT = Pattern.compile("sample_lightmap\\(\\s*Sampler2\\s*,\\s*UV2\\s*\\)"),
            MC_TEXEL = Pattern.compile("texelFetch\\(\\s*Sampler2\\s*,\\s*([A-Za-z_][\\w.]*)\\s*/\\s*16\\s*,\\s*0\\s*\\)"),
            MC_PLACE = Pattern.compile("(?:fog_spherical_distance\\(\\s*([A-Za-z_]\\w*)|fog_distance\\(\\s*([A-Za-z_]\\w*)\\s*,\\s*FogShape)\\s*\\)"),
            SODIUM_LIGHT = Pattern.compile("texture\\(\\s*u_LightTex\\s*,\\s*_vert_tex_light_coord\\s*\\)"),
            SODIUM_PLACE = Pattern.compile("getFragDistance\\(\\s*(?:u_FogShape\\s*,\\s*)?([A-Za-z_]\\w*)\\s*\\)"),
            VERSION = Pattern.compile("#version\\s+(\\d+)[^\\n]*\\n"), MAIN = Pattern.compile("void\\s+main\\s*\\(");

    private static final boolean ENABLED = "true".equals(System.getProperty("ntmgunfeel.fireGpuLight", "true"));
    private static Boolean supported;
    /** Shaders taken; of them the world's blocks (Sodium's or the game's terrain): only with those is it the light. */
    static volatile int patched;
    static volatile boolean terrain;
    private static int buffer;
    private static final ByteBuffer DATA = MemoryUtil.memCalloc((MAX + 1) * 16);

    private FireGpuLight() {
    }

    /** Whether the GL can take it (looked at once, on the render thread; elsewhere: not yet known, no). */
    static boolean supported() {
        if (supported != null) return supported;
        if (!RenderSystem.isOnRenderThread()) return false;
        boolean ok;
        try {
            GLCapabilities c = GL.getCapabilities();
            ok = c.OpenGL42 || c.GL_ARB_shading_language_420pack;
        } catch (Throwable t) {
            ok = false; // no GL context: another backend
        }
        if (!ENABLED) ok = false;
        supported = ok;
        DebugLog.LOGGER.info("[fire] the fires' light on the GPU: {}", ok ? "can" : "cannot (no GL 4.2), the old way");
        return ok;
    }

    /** Whether the fires light through it: the world's blocks' shader was taken and the GL takes it. */
    public static boolean on() {
        return terrain && supported();
    }

    /**
     * A shader's text as the game hands it to be compiled (its static pipelines at a resource reload, the rest when first
     * drawn; Sodium's too), with the fires' light put in (or as it was). Not by the GL's version: the text itself takes
     * the light only where GLSL 4.20's layout is there, so it is the same text whenever it is asked for.
     */
    // 1.21.1: Program's type
    //? if >=26 {
    public static String patch(Identifier id, ShaderType type, String src) {
        if (type != ShaderType.VERTEX || src == null || !ENABLED) return src;
    //?} else {
    /*public static String patch(Identifier id, com.mojang.blaze3d.shaders.Program.Type type, String src) {
        if (type != com.mojang.blaze3d.shaders.Program.Type.VERTEX || src == null || !ENABLED) return src;
    *///?}
        return put(id, src);
    }

    /** A vertex shader's text with the fires' light put in, or the same text when it has not the places for it. */
    static String put(Identifier id, String src) {
        try {
            Matcher light = MC_LIGHT.matcher(src), place = MC_PLACE.matcher(src);
            boolean sodium = false, texel = false;
            if (!light.find()) {
                light = MC_TEXEL.matcher(src);
                texel = light.find();
            }
            if (!light.hasMatch() || !place.find()) {
                light = SODIUM_LIGHT.matcher(src);
                place = SODIUM_PLACE.matcher(src);
                if (!light.find() || !place.find()) return src;
                sodium = true;
                texel = false;
            }
            String at = place.group(1);
            if (at == null) at = place.group(2);
            Matcher version = VERSION.matcher(src), main = MAIN.matcher(src);
            if (!version.find() || !main.find() || main.start() < version.end()) return src;
            // our block and functions just before main (after the shader's own declarations), the reads replaced
            String body = src.substring(version.end(), main.start()) + BLOCK + (texel ? FETCH : "") + src.substring(main.start());
            String read = sodium ? "texture(u_LightTex, ntmFireSt(_vert_tex_light_coord, " + at + "))"
                    : texel ? "ntmFireFetch(Sampler2, " + light.group(1) + ", " + at + ")" : "sample_lightmap(Sampler2, ntmFireUv(UV2, " + at + "))";
            body = light.pattern().matcher(body).replaceAll(Matcher.quoteReplacement(read));
            String ext = Integer.parseInt(version.group(1)) < 420 ? "#extension GL_ARB_shading_language_420pack : enable\n" : "";
            String out = src.substring(0, version.end()) + ext + body;
            patched++;
            if (sodium || blocks(id.getPath())) terrain = true;
            DebugLog.LOGGER.debug("[fire] the fires' light put into {}", id);
            return out;
        } catch (RuntimeException e) {
            DebugLog.LOGGER.warn("[fire] the fires' light not put into " + id, e);
            return src;
        }
    }

    // the game's own shader of the world's blocks: with Sodium on 1.21.1 it draws none of them, and Sodium's must be taken
    //? if >=26 {
    private static boolean blocks(String path) {
        return path.contains("terrain");
    }
    //?} else {
    /*static boolean blocks(String path) {
        return !SODIUM && path.endsWith("rendertype_solid");
    }

    private static final boolean SODIUM = sodium();

    private static boolean sodium() {
        try {
            Class.forName("net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", false, FireGpuLight.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
    *///?}

    /**
     * Each frame before the world is drawn: the lights (FireLight's, from the last frame) from this frame's eye, or none
     * when the fires light another way.
     */
    static void frame(Vec3 cam, boolean lit) {
        if (!on()) return;
        try {
            upload(cam, lit);
        } catch (RuntimeException e) {
            // the old way from now on (the shaders read no lights: their count left at none)
            supported = false;
            DebugLog.LOGGER.warn("[fire] the fires' light on the GPU failed, the old way from now on", e);
        }
    }

    private static void upload(Vec3 cam, boolean lit) {
        DATA.clear();
        int n = 0;
        if (lit) {
            double[] l = FireLight.lights();
            n = Math.min(MAX, l.length / FireLight.STRIDE);
            for (int i = 0; i < n; i++) {
                int o = i * FireLight.STRIDE;
                DATA.putFloat(i * 16, (float) (l[o] - cam.x));
                DATA.putFloat(i * 16 + 4, (float) (l[o + 1] - cam.y));
                DATA.putFloat(i * 16 + 8, (float) (l[o + 2] - cam.z));
                DATA.putFloat(i * 16 + 12, (float) l[o + 3]);
            }
        }
        DATA.putFloat(MAX * 16, n);
        DATA.putFloat(MAX * 16 + 4, FALLOFF);
        // the game's own binding of the generic target kept (its state cache knows nothing of ours)
        int was = GL15.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        if (buffer == 0) {
            buffer = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, DATA.capacity(), GL15.GL_DYNAMIC_DRAW);
        }
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
        GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0, DATA);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, buffer);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, was);
    }
}
