#version 330
// KeptParts: a kept part's vertices moved by its draw, written as the game's (PACK: Iris') entity buffer holds them.
layout(location = 0) in vec3 position;
layout(location = 1) in vec2 texture0;
layout(location = 2) in vec3 normal;
layout(location = 3) in vec3 facing;
layout(location = 4) in vec4 tangent;
layout(location = 5) in vec2 middle;

struct Part {
    vec4 x, y, z;
    vec4 nx, ny, nz;
    vec4 uv;
    uvec4 paint; // colour, overlay, light, 1: the normal has its length
    uvec4 ids;
};
layout(std140) uniform Parts {
    Part parts[96];
};
uniform int at;

out vec3 outPosition;
flat out uint outColor;
out vec2 outTexture;
flat out uint outOverlay;
flat out uint outLight;
flat out uint outNormal;
#ifdef PACK
flat out uvec2 outIds;
out vec2 outMiddle;
flat out uint outTangent;
#endif

vec3 unit(vec3 v) {
    float l = dot(v, v);
    return l > 0.0 ? v * inversesqrt(l) : vec3(0.0);
}

uint bytes(vec4 v) {
    uvec4 b = uvec4(ivec4(clamp(v, -1.0, 1.0) * 127.0)) & 255u;
    return b.x | b.y << 8 | b.z << 16 | b.w << 24;
}

void main() {
    Part p = parts[at];
    vec4 v = vec4(position, 1.0);
    outPosition = vec3(dot(p.x, v), dot(p.y, v), dot(p.z, v));
    outColor = p.paint.x;
    outTexture = texture0 * p.uv.xy + p.uv.zw;
    outOverlay = p.paint.y;
    outLight = p.paint.z;
#ifdef PACK
    outNormal = bytes(vec4(unit(vec3(dot(p.nx.xyz, facing), dot(p.ny.xyz, facing), dot(p.nz.xyz, facing))), 0.0));
    outIds = p.ids.xy;
    outMiddle = middle * p.uv.xy + p.uv.zw;
    outTangent = bytes(vec4(unit(vec3(dot(p.x.xyz, tangent.xyz), dot(p.y.xyz, tangent.xyz), dot(p.z.xyz, tangent.xyz))), tangent.w));
#else
    vec3 n = vec3(dot(p.nx.xyz, normal), dot(p.ny.xyz, normal), dot(p.nz.xyz, normal));
    outNormal = bytes(vec4(p.paint.w == 0u ? unit(n) : n, 0.0));
#endif
}
