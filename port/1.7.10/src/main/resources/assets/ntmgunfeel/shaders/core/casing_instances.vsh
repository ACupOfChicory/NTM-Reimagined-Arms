#version 330

// 1.7.10's copy of 26.2's casing_instances.vsh: NTM's spent casings, all of one part in one draw
#moj_import <ntmgunfeel:light.glsl>
#moj_import <ntmgunfeel:fog.glsl>

struct Casing {
    mat4 pose;
    mat4 normal;
    vec4 color;
    ivec4 light;
};
layout(std140) uniform CasingPoses {
    Casing casings[64];
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
layout(location = 3) in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    Casing c = casings[gl_InstanceID];
    vec4 eye = ModelViewMat * (c.pose * vec4(Position, 1.0));
    gl_Position = ProjMat * eye;
    vertexDistance = fog_distance(eye.xyz);
    vec4 color = Color * c.color;
    color.rgb *= world_light(normalize(mat3(c.normal) * Normal));
    vertexColor = color * vec4(texelFetch(Sampler2, c.light.xy / 16, 0).rgb, 1.0);
    texCoord0 = UV0;
}
