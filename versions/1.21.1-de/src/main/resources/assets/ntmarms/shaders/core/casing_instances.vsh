#version 150

// 1.21.1's copy of 26.2's casing_instances.vsh: NTM's spent casings, all of one part in one draw (CasingInstances).
// Vanilla 1.21.1's rendertype_entity_cutout.vsh with the instance's matrices, colour and light from its slot instead
// of baked into each vertex; the fragment shader is vanilla's rendertype_entity_cutout (the json).

#moj_import <light.glsl>
#moj_import <fog.glsl>

struct Casing {
    mat4 pose;
    mat4 normal;
    vec4 color;
    ivec4 light;
};
layout(std140) uniform CasingPoses {
    Casing casings[64];
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;

void main() {
    Casing c = casings[gl_InstanceID];
    vec3 pos = (c.pose * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_distance(pos, FogShape);
    vec3 normal = normalize(mat3(c.normal) * Normal);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, Color * c.color);
    lightMapColor = texelFetch(Sampler2, c.light.xy / 16, 0);
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;
}
