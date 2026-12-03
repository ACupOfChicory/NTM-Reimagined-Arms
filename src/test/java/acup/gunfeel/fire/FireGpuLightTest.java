package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.Identifier;

/** FireGpuLight's patch of a shader's text: its block before main, the lightmap read at the place the fog is given. */
class FireGpuLightTest {
    private static final String GAME = """
            #version 330

            float fog_spherical_distance(vec3 pos) {
                return length(pos);
            }
            vec4 sample_lightmap(sampler2D lightMap, ivec2 uv) {
                return texture(lightMap, uv / 256.0);
            }
            in vec3 Position;
            in ivec2 UV2;
            uniform sampler2D Sampler2;
            out vec4 c;
            out float d;

            void main() {
                vec3 pos = Position + vec3(1.0);
                d = fog_spherical_distance(pos);
                c = sample_lightmap(Sampler2, UV2);
            }
            """;

    private static final String SODIUM = """
            #version 330 core
            uniform sampler2D u_LightTex;
            vec2 _vert_tex_light_coord;
            float getFragDistance(vec3 position) {
                return length(position);
            }
            void main() {
                vec3 position = vec3(0.0);
                float d = getFragDistance(position);
                vec4 c = texture(u_LightTex, _vert_tex_light_coord);
            }
            """;

    @Test
    void theGamesShaderReadsItsLightmapAtTheFogsPlace() {
        String out = FireGpuLight.put(Identifier.parse("minecraft:core/terrain"), GAME);
        assertTrue(out.startsWith("#version 330\n#extension GL_ARB_shading_language_420pack : enable\n"), out);
        assertTrue(out.contains("c = sample_lightmap(Sampler2, ntmFireUv(UV2, pos));"), out);
        // its block after the shader's own declarations, before main; the include's own function left as it was
        assertTrue(out.indexOf("uniform NtmFireLights") > out.indexOf("out float d;"), out);
        assertTrue(out.indexOf("uniform NtmFireLights") < out.indexOf("void main()"), out);
        assertTrue(out.contains("vec4 sample_lightmap(sampler2D lightMap, ivec2 uv)"), out);
    }

    @Test
    void sodiumsShaderReadsItsLightTextureAtItsPlace() {
        String out = FireGpuLight.put(Identifier.parse("sodium:blocks/block_layer_opaque"), SODIUM);
        assertTrue(out.contains("vec4 c = texture(u_LightTex, ntmFireSt(_vert_tex_light_coord, position));"), out);
        assertTrue(out.startsWith("#version 330 core\n#extension GL_ARB_shading_language_420pack : enable\n"), out);
    }

    @Test
    void aShaderWithoutThePlacesIsLeftAsItIs() {
        String plain = "#version 330\nin vec3 Position;\nvoid main() {\n    gl_Position = vec4(Position, 1.0);\n}\n";
        assertSame(plain, FireGpuLight.put(Identifier.parse("minecraft:core/position"), plain));
        String noFog = GAME.replace("d = fog_spherical_distance(pos);", "d = 0.0;");
        assertEquals(noFog, FireGpuLight.put(Identifier.parse("minecraft:core/x"), noFog));
    }

    @Test
    void theInstancedEntitiesShaderTakesTheLightToo() throws java.io.IOException {
        // NTM's casings and suits drawn by the GPU (casing_instances.vsh): lit by the fires as the game's entities are
        String src;
        try (var in = FireGpuLightTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/core/casing_instances.vsh")) {
            src = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        String out = FireGpuLight.put(Identifier.parse("ntmgunfeel:core/casing_instances"), src);
        assertTrue(out.contains("lightMapColor = sample_lightmap(Sampler2, ntmFireUv(UV2, pos));"), out);
        assertTrue(out.indexOf("uniform NtmFireLights") < out.indexOf("void main()"), out);
    }
}
