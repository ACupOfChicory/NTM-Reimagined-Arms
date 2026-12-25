#version 330

#moj_import <minecraft:projection.glsl>
#moj_import <ntmgunfeel:smoke_info.glsl>
#moj_import <ntmgunfeel:smoke_ray.glsl>

uniform sampler2D SmokeAtlas;
uniform sampler2D SceneDepth;
// only the march in front of glass reads it (and only its layout has it: see smoke_composite.fsh)
#ifdef FRONT
uniform sampler2D OpaqueDepth;
#endif

in vec3 vPos;
flat in int vGroup;

out vec4 fragColor;

#moj_import <ntmgunfeel:smoke_density.glsl>

void main() {
    vec4 glo = Groups[vGroup * 2];
    vec4 ghi = Groups[vGroup * 2 + 1];
    int first = int(glo.w + 0.5);
    int count = int(ghi.w + 0.5);
    vec3 dir = normalize(vPos);
    // the direction with no component nearer zero than 1e-6, the sign kept (a zero counts as positive); mix with a
    // float weight, as #version 330 has it (the bvec3 form is GLSL 4.50)
    vec3 safe = max(abs(dir), vec3(1e-6)) * mix(vec3(1.0), vec3(-1.0), vec3(lessThan(dir, vec3(0.0))));
    vec3 inv = 1.0 / safe;
    vec3 ta = glo.xyz * inv;
    vec3 tb = ghi.xyz * inv;
    vec3 tNear = min(ta, tb);
    vec3 tFar = max(ta, tb);
    float t0 = max(max(tNear.x, tNear.y), tNear.z);
    float t1 = min(min(tFar.x, tFar.y), tFar.z);
    // only the box's far side marches: a near side's fragment would count the same ray twice
    if (length(vPos) < t1 - 0.02 - t1 * 1e-4) discard;
    t0 = max(t0, 0.05);
    // where the world is along this ray: the copied depth (reversed: 0 = nothing, the sky) through the projection
    ivec2 dpx = ivec2(gl_FragCoord.xy * vec2(Screen.x, Extra.z));
    float raw = texelFetch(SceneDepth, dpx, 0).r;
#ifdef FRONT
    // the part in front of the nearest translucent surface (SceneDepth is the depth with them): only where one is
    float raw0 = texelFetch(OpaqueDepth, dpx, 0).r;
    if (raw <= raw0 + max(1e-7, raw0 * 2e-4)) discard;
    // all the smoke ends before that surface: the march to the world is the same, the composite takes that one (its
    // test has a smaller margin, so whatever is left out here it takes from there)
    mat4 pvr = ProjMat * View;
    if (smokeEndsBefore(gl_FragCoord.xy * vec2(Screen.x, Extra.z), vec2(textureSize(SceneDepth, 0)), raw, 0.3, pvr)) discard;
#endif
    if (raw > 0.0) {
        float s = Screen.y > 0.5 ? raw : raw * 2.0 - 1.0;
        mat4 pv = ProjMat * View;
        vec4 c0 = pv[3];
        vec4 c1 = pv * vec4(dir, 0.0);
        float den = c1.z - s * c1.w;
        if (abs(den) > 1e-9) {
            float tScene = (s * c0.w - c0.z) / den;
            if (tScene > 0.0) t1 = min(t1, tScene);
        }
    }
    if (t1 <= t0) discard;
    float len = t1 - t0;
    int steps = int(clamp(ceil(len / Atlas.w), 2.0, Screen.w));
    float dt = len / float(steps);
    // the step only grows from dt, so the ray's end comes within these; it stops there
    // interleaved gradient noise: the first step's offset, so the steps leave no bands
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    // t is where a step starts and the point is the jitter into it, so the last step, cut at the ray's end, still
    // covers the whole ray
    float t = t0;
    float through = 1.0;
    vec3 light = vec3(0.0);
    for (int i = 0; i < 128; i++) {
        if (i >= steps || through < Anchor.w || t >= t1 - 1e-3) break;
        // the step grows beyond 8 blocks, twice as long from 16: far off a step's worth of detail is under a pixel
        float dti = min(dt * clamp(1.0 + max(0.0, t - 8.0) / 8.0, 1.0, 2.0), max(t1 - t, 0.0));
        vec3 p = dir * (t + dti * jitter);
        // every cloud of the group at this point: their smoke is one smoke, its extinctions add up and its colour is
        // theirs by how much each puts in
        float sigma = 0.0;
        vec3 tint = vec3(0.0);
        float noise = -1.0;
        for (int k = 0; k < 16; k++) {
            if (k >= count) break;
            int at = (first + k) * 5;
            vec4 origin = Clouds[at];
            vec4 lo = Clouds[at + 1];
            vec3 g = p - origin.xyz;
            if (any(lessThan(g, lo.xyz)) || any(greaterThan(g, Clouds[at + 2].xyz))) continue;
            // no smoke near: the same as a density of 0 below, without the atlas read
            if (!bricked(g, Clouds[at + 4])) continue;
            vec2 dl = smokeAt(g, origin.w);
            if (dl.x <= 0.004) continue;
            if (noise < 0.0) {
                vec3 q = (p - Anchor.xyz) * 0.9 + vec3(0.0, Screen.z * 0.12, -Screen.z * 0.05);
                // one octave: a second (twice as fine) was not to be seen in the game, at a sixth of the march's cost
                noise = valueNoise(q);
            }
            float d = max(0.0, dl.x * (0.45 + 1.1 * noise) - 0.04);
            float e = lo.w * d;
            sigma += e;
            tint += e * Clouds[at + 3].rgb * (0.10 + 0.90 * dl.y);
        }
        if (sigma > 0.0) {
            float a = 1.0 - exp(-sigma * dti);
            light += through * a * (tint / sigma) * (0.88 + 0.24 * noise);
            through *= 1.0 - a;
        }
        t += dti;
    }
    if (through > 0.999) discard;
    fragColor = vec4(light, 1.0 - through);
}
