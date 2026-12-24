package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

// The fires' light put into the shaders 1.21.1 really has: the game's, NTM: Decentralized Edition's and ours, read from
// their jars. A shader of a new version that reads its lightmap another way would be left unlit without a word.
class FireGpuLightTest {
    private static String text(String path) throws IOException {
        try (InputStream in = FireGpuLightTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, "no " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String put(String name) throws IOException {
        ResourceLocation id = ResourceLocation.parse(name);
        return FireGpuLight.put(id, text("assets/" + id.getNamespace() + "/shaders/core/" + id.getPath() + ".vsh"));
    }

    @Test
    void theBlocksTakeItAtTheirPlaceWithTheChunks() throws IOException {
        for (String s : List.of("rendertype_solid", "rendertype_cutout_mipped", "rendertype_cutout", "rendertype_translucent", "rendertype_tripwire")) {
            String out = put(s);
            assertTrue(out.contains("minecraft_sample_lightmap(Sampler2, ntmFireUv(UV2, pos))"), s + "\n" + out);
            assertTrue(out.startsWith("#version 150\n#extension GL_ARB_shading_language_420pack : enable\n"), out);
            assertTrue(out.indexOf("uniform NtmFireLights") < out.indexOf("void main()"), out);
        }
        assertTrue(FireGpuLight.blocks("rendertype_solid"), "the world's blocks known by their shader");
    }

    @Test
    void entitiesItemsParticlesAndNtmsOwnTakeIt() throws IOException, ReflectiveOperationException {
        List<String> left = new ArrayList<>();
        for (String s : List.of("particle", "rendertype_entity_solid", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull",
                "rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_translucent", "rendertype_entity_translucent_cull",
                "rendertype_entity_smooth_cutout", "rendertype_entity_no_outline", "rendertype_entity_decal", "rendertype_item_entity_translucent_cull",
                "rendertype_armor_cutout_no_cull", "rendertype_text", "rendertype_leash", "ntmgunfeel:bullet_hole")) {
            if (!put(s).contains("ntmFireFetch(Sampler2, UV2, ")) left.add(s);
        }
        if (!put("ntmgunfeel:casing_instances").contains("lightMapColor = ntmFireFetch(Sampler2, c.light.xy, pos);")) left.add("casing_instances");
        try (ZipFile de = new ZipFile(System.getProperty("ntmgunfeel.de"))) {
            for (String s : List.of("entity", "particle", "text")) {
                String src = new String(de.getInputStream(de.getEntry("assets/hbm/shaders/core/" + s + ".vsh")).readAllBytes(), StandardCharsets.UTF_8);
                if (!FireGpuLight.put(ResourceLocation.parse("hbm:" + s), src).contains("ntmFireFetch(Sampler2, UV2, Position)")) left.add("hbm:" + s);
            }
        }
        assertEquals(List.of(), left);
    }

    @Test
    void theReadIsReplacedAndItsFunctionStandsBeforeMain() throws IOException {
        String out = put("particle");
        assertTrue(out.contains("vertexColor = Color * ntmFireFetch(Sampler2, UV2, Position);"), out);
        assertTrue(out.indexOf("vec4 ntmFireFetch(") > out.indexOf("float ntmFireLevel("), out);
        assertTrue(out.indexOf("vec4 ntmFireFetch(") < out.indexOf("void main()"), out);
    }

    @Test
    void sodiumsSectionsTakeIt() {
        String src = """
                #version 330 core
                #import <sodium:include/fog.glsl>
                uniform int u_FogShape;
                uniform sampler2D u_LightTex;
                void main() {
                    vec3 position = _vert_position + translation;
                    v_FragDistance = getFragDistance(u_FogShape, position);
                    v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);
                }
                """;
        String out = FireGpuLight.put(ResourceLocation.parse("sodium:blocks/block_layer_opaque.vsh"), src);
        assertTrue(out.contains("texture(u_LightTex, ntmFireSt(_vert_tex_light_coord, position))"), out);
        assertTrue(!out.contains("ntmFireFetch"), out);
    }

    @Test
    void aShaderWithoutALightmapIsLeftAsItIs() throws IOException {
        String plain = text("assets/minecraft/shaders/core/position.vsh");
        assertSame(plain, FireGpuLight.put(ResourceLocation.parse("position"), plain));
    }
}
