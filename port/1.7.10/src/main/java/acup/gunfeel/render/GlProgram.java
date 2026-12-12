package acup.gunfeel.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

/** A linked program of the mod's own shaders (OpenGL 3.3) and where its uniforms are. */
public final class GlProgram {
    private static final int LOG = 8192;

    public final int id;
    private final Map<String, Integer> uniforms = new HashMap<>();

    /** {@code vsh}, {@code fsh}: under assets/ntmgunfeel/shaders; throws with the driver's log when it does not compile */
    public GlProgram(String name, String vsh, String fsh, String define) throws IOException {
        int v = compile(name, GL20.GL_VERTEX_SHADER, ShaderSource.of(GlProgram::read, vsh, define)), f = 0;
        try {
            f = compile(name, GL20.GL_FRAGMENT_SHADER, ShaderSource.of(GlProgram::read, fsh, define));
            id = GL20.glCreateProgram();
            GL20.glAttachShader(id, v);
            GL20.glAttachShader(id, f);
            GL20.glLinkProgram(id);
        } finally {
            GL20.glDeleteShader(v);
            if (f != 0) GL20.glDeleteShader(f);
        }
        if (GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(id, LOG);
            GL20.glDeleteProgram(id);
            throw new IOException(name + " does not link: " + log);
        }
    }

    private static String read(String path) throws IOException {
        try (InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(new ResourceLocation("ntmgunfeel", "shaders/" + path))
                .getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int compile(String name, int type, String text) throws IOException {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, text);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(s, LOG);
            GL20.glDeleteShader(s);
            throw new IOException(name + " does not compile: " + log);
        }
        return s;
    }

    /** a uniform's place, -1: the program has none of that name */
    public int uniform(String name) {
        Integer at = uniforms.get(name);
        if (at == null) uniforms.put(name, at = GL20.glGetUniformLocation(id, name));
        return at;
    }

    /** the std140 block of that name read from a uniform buffer binding point */
    public void block(String name, int binding) {
        int block = GL31.glGetUniformBlockIndex(id, name);
        if (block == GL31.GL_INVALID_INDEX) throw new IllegalStateException("no uniform block " + name);
        GL31.glUniformBlockBinding(id, block, binding);
    }

    public void delete() {
        GL20.glDeleteProgram(id);
    }
}
