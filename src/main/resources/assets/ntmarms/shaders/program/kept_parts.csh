#version 430
// KeptCard: a kept part's vertices moved by its draw, written as the game's (PACK: Iris') entity buffer holds them.
layout(local_size_x = 64) in;

// a vertex as PartMesh has it: place 3, texture 2, normal 3, the quad's normal 3, its tangent 4, its middle 2
const int FLOATS = 17;
layout(std430) readonly buffer Kept {
    float kept[];
};
layout(std430) writeonly buffer Moved {
    uint moved[];
};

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
// which of the parts, its first vertex, how many, and the word of the buffer they are written from
uniform int at, first, count, to;

vec3 unit(vec3 v) {
    float l = dot(v, v);
    return l > 0.0 ? v * inversesqrt(l) : vec3(0.0);
}

uint bytes(vec4 v) {
    uvec4 b = uvec4(ivec4(clamp(v, -1.0, 1.0) * 127.0)) & 255u;
    return b.x | b.y << 8 | b.z << 16 | b.w << 24;
}

vec3 three(int k) {
    return vec3(kept[k], kept[k + 1], kept[k + 2]);
}

void main() {
    int vertex = int(gl_GlobalInvocationID.x);
    if (vertex >= count) return;
    Part p = parts[at];
    int k = (first + vertex) * FLOATS;
    vec4 v = vec4(three(k), 1.0);
    vec2 texture0 = vec2(kept[k + 3], kept[k + 4]) * p.uv.xy + p.uv.zw;
#ifdef PACK
    int o = to + vertex * 14;
#else
    int o = to + vertex * 9;
#endif
    moved[o] = floatBitsToUint(dot(p.x, v));
    moved[o + 1] = floatBitsToUint(dot(p.y, v));
    moved[o + 2] = floatBitsToUint(dot(p.z, v));
    moved[o + 3] = p.paint.x;
    moved[o + 4] = floatBitsToUint(texture0.x);
    moved[o + 5] = floatBitsToUint(texture0.y);
    moved[o + 6] = p.paint.y;
    moved[o + 7] = p.paint.z;
#ifdef PACK
    vec3 facing = three(k + 8), tangent = three(k + 11);
    vec2 middle = vec2(kept[k + 15], kept[k + 16]) * p.uv.xy + p.uv.zw;
    moved[o + 8] = bytes(vec4(unit(vec3(dot(p.nx.xyz, facing), dot(p.ny.xyz, facing), dot(p.nz.xyz, facing))), 0.0));
    moved[o + 9] = p.ids.x;
    moved[o + 10] = p.ids.y;
    moved[o + 11] = floatBitsToUint(middle.x);
    moved[o + 12] = floatBitsToUint(middle.y);
    moved[o + 13] = bytes(vec4(unit(vec3(dot(p.x.xyz, tangent), dot(p.y.xyz, tangent), dot(p.z.xyz, tangent))), kept[k + 14]));
#else
    vec3 normal = three(k + 5), n = vec3(dot(p.nx.xyz, normal), dot(p.ny.xyz, normal), dot(p.nz.xyz, normal));
    moved[o + 8] = bytes(vec4(p.paint.w == 0u ? unit(n) : n, 0.0));
#endif
}
