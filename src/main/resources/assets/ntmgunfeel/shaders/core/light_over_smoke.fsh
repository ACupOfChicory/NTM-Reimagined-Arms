#version 330

// A light NTM adds to the frame (a beam, a flare) writes no depth, so the smoke laid over the frame afterwards takes it
// for a part of what is behind the smoke and dims it by all the smoke on the ray. This adds back what the smoke behind
// the light took from it: the light is dimmed by the smoke before it alone. The smoke's own picture is not touched.
// PACK: the smoke is laid over a shader pack's finished picture, all of it up to the opaque world, glass or not.
// SOLID (with PACK): a ribbon, blended over the frame and not added to it. It may have its own depth in the frame.
// HELD (with PACK): the light of the gun in the hand, by the hand's projection: all the smoke is behind it.
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#ifdef FOG
#moj_import <minecraft:fog.glsl>
#endif
#moj_import <ntmgunfeel:smoke_info.glsl>
#moj_import <ntmgunfeel:smoke_ray.glsl>

#ifdef TEXTURED
uniform sampler2D Sampler0;
#endif
#ifndef HELD
uniform sampler2D SmokeAtlas;
#endif
#ifndef PACK
uniform sampler2D SmokeFront;
#endif
uniform sampler2D SmokeFull;
uniform sampler2D Depth0;
uniform sampler2D Depth1;

in vec3 vPos;
in vec4 vColor;
#ifdef TURNED
in vec4 vBack;
#endif
#ifdef TEXTURED
in vec2 vUv;
#endif
#ifdef FOG
in float vSpherical;
in float vCylindrical;
#endif

out vec4 fragColor;

#moj_import <ntmgunfeel:smoke_laid.glsl>

#ifdef HELD
// smoke_composite.fsh's: no smoke is laid from here on
const float HAND = 0.43;
#else
#moj_import <ntmgunfeel:smoke_density.glsl>

// the most steps through one group of clouds: a flare may fill the screen, and the share is a soft thing
const int STEPS = 32;

// how far along the ray the surface at this depth is; the sky: past everything
float surfaceAt(vec3 dir, float raw) {
    if (raw <= 0.0) return 3.0e38;
    float s = Screen.y > 0.5 ? raw : raw * 2.0 - 1.0;
    mat4 pv = ProjMat * View;
    vec4 c0 = pv[3];
    vec4 c1 = pv * vec4(dir, 0.0);
    float den = c1.z - s * c1.w;
    if (abs(den) <= 1e-9) return 3.0e38;
    float t = (s * c0.w - c0.z) / den;
    return t > 0.0 ? t : 3.0e38;
}

// where the ray is in a group's box, not past the end
vec2 within(int g, vec3 inv, float end) {
    vec3 ta = Groups[g * 2].xyz * inv;
    vec3 tb = Groups[g * 2 + 1].xyz * inv;
    vec3 lo = min(ta, tb);
    vec3 hi = max(ta, tb);
    return vec2(max(max(max(lo.x, lo.y), lo.z), 0.05), min(min(min(hi.x, hi.y), hi.z), end));
}

// the group's extinction at a point from the camera: smoke_march.fsh's, without its colour
float extinction(int first, int count, vec3 p) {
    float sigma = 0.0;
    float noise = -1.0;
    for (int k = 0; k < 16; k++) {
        if (k >= count) break;
        int at = (first + k) * 5;
        vec4 origin = Clouds[at];
        vec4 lo = Clouds[at + 1];
        vec3 g = p - origin.xyz;
        if (any(lessThan(g, lo.xyz)) || any(greaterThan(g, Clouds[at + 2].xyz))) continue;
        if (!bricked(g, Clouds[at + 4])) continue;
        float d = smokeAt(g, origin.w).x;
        if (d <= 0.004) continue;
        if (noise < 0.0) noise = valueNoise((p - Anchor.xyz) * 0.9 + vec3(0.0, Screen.z * 0.12, -Screen.z * 0.05));
        sigma += lo.w * max(0.0, d * (0.45 + 1.1 * noise) - 0.04);
    }
    return sigma;
}

// Of what all the smoke on the ray up to end takes from a light behind it, the part the smoke behind this light takes:
// 1 with the light before all the smoke, 0 behind it, and even in between. A share, so that it goes with the smoke as it
// was laid (at a part of the screen's resolution) and no rim is left at the smoke's edge.
float behind(float at, vec3 dir, float end) {
    vec3 inv = 1.0 / (max(abs(dir), vec3(1e-6)) * mix(vec3(1.0), vec3(-1.0), vec3(lessThan(dir, vec3(0.0)))));
    int n = int(Extra.x + 0.5);
    bool ahead = false;
    bool beyond = false;
    for (int g = 0; g < 16; g++) {
        if (g >= n) break;
        vec2 t = within(g, inv, end);
        if (t.y <= t.x) continue;
        ahead = ahead || t.x < at;
        beyond = beyond || t.y > at;
    }
    if (!beyond) return 0.0;
    if (!ahead) return 1.0;
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float before = 0.0;
    float after = 0.0;
    for (int g = 0; g < 16; g++) {
        if (g >= n) break;
        vec2 t = within(g, inv, end);
        float len = t.y - t.x;
        if (len <= 0.0) continue;
        int first = int(Groups[g * 2].w + 0.5);
        int count = int(Groups[g * 2 + 1].w + 0.5);
        int steps = int(clamp(ceil(len / Atlas.w), 2.0, min(Screen.w, float(STEPS))));
        float dt = len / float(steps);
        for (int i = 0; i < STEPS; i++) {
            if (i >= steps) break;
            float from = t.x + dt * float(i);
            float tau = extinction(first, count, dir * (from + dt * jitter)) * dt;
            // the step the light is in counts on both sides of it
            float share = clamp((at - from) / dt, 0.0, 1.0);
            before += tau * share;
            after += tau * (1.0 - share);
        }
    }
    float all = 1.0 - exp(-before - after);
    // the smoke's blurred edge, where this ray meets none
    if (all < 1e-4) return 0.5;
    return exp(-before) * (1.0 - exp(-after)) / all;
}
#endif

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    float d1 = texelFetch(Depth1, px, 0).r;
    // behind what is seen now: reversed depth
#ifdef SOLID
    if (gl_FragCoord.z < d1 * 0.9998 - 2e-7) discard;
#else
    if (gl_FragCoord.z < d1) discard;
#endif
#ifdef HELD
    if (d1 > HAND) discard;
#endif
#ifdef TURNED
    vec4 light = (gl_FrontFacing ? vColor : vBack) * ColorModulator;
#else
    vec4 light = vColor * ColorModulator;
#endif
#ifdef TEXTURED
    light *= texture(Sampler0, vUv);
#endif
#ifdef FOG
    light *= 1.0 - total_fog_value(vSpherical, vCylindrical, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
#endif
#ifdef SOLID
    if (light.a < 0.001) discard;
#else
    if (light.a * max(max(light.r, light.g), light.b) < 0.001) discard;
#endif
    float d0 = texelFetch(Depth0, px, 0).r;
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Depth0, 0));
    // what smoke_composite.fsh dimmed this pixel by
    float laid = Extra.y > 0.5 ? fullByDepth(uv, d0).a : texture(SmokeFull, uv).a;
    float end = d0;
#ifndef PACK
    if (nearer(d1, d0)) laid = frontAt(uv).a;
    end = d1;
#endif
    if (laid < 0.002) discard;
#ifdef HELD
    fragColor = vec4(light.rgb, light.a * laid);
#else
    float at = length(vPos);
    vec3 dir = vPos / at;
    float share = behind(at, dir, surfaceAt(dir, end));
#ifdef SOLID
    // The ribbon is in the frame under the smoke already. Blended over it by this much, an opaque one is left with the
    // smoke before it alone, and a faint one is not laid twice (exact where the smoke is as bright as what is behind).
    // In the thinnest smoke not at all: the pack's own colours of the ribbon stay, without a seam at the smoke's edge.
    float over = light.a * laid * share / ((1.0 - laid) * (1.0 - light.a) + laid);
    fragColor = vec4(light.rgb, over * smoothstep(0.0, 0.1, laid));
#else
    fragColor = vec4(light.rgb, light.a * laid * share);
#endif
#endif
}
