#version 330

#moj_import <minecraft:projection.glsl>
#moj_import <ntmgunfeel:fire_light_info.glsl>

// NTM's fire's own light (FireLight, from the fire prototype of 11-18): one fire's light on the opaque world, from
// the depth alone (no G-buffer in vanilla), over its own square only (fire_light.vsh). Each pixel's point and its
// normal (from the point's derivatives, snapped to the nearest axis: the world is blocks); the point is taken to its
// sixteenth-of-a-block pixel, so the light lies on the blocks in their own pixels. Blended (source times the frame,
// plus the frame): the frame becomes colour * (1 + light * gain), a lit wall its own colour brighter, with no copy of
// the frame. No shadows: a light reaches through a wall onto what faces it (the lights' radius is kept short). The
// depth is the frame's own, read in place (not attached to this pass).
uniform sampler2D SceneDepth;

in vec3 vRay;
flat in int vLight;

out vec4 fragColor;

void main() {
    vec3 dir = normalize(vRay);
    float dist = rayDepth(SceneDepth, dir, ivec2(gl_FragCoord.xy));
    vec3 p = dir * dist;
    // the normal from the point's change to the next pixels (worked out before any pixel of the 2x2 is discarded)
    vec3 n = normalize(cross(dFdx(p), dFdy(p)));
    if (dist > 1e8) discard;
    if (dot(n, dir) > 0.0) n = -n;
    vec3 an = abs(n);
    vec3 snapped = an.x > an.y && an.x > an.z ? vec3(sign(n.x), 0.0, 0.0) : (an.y > an.z ? vec3(0.0, sign(n.y), 0.0) : vec3(0.0, 0.0, sign(n.z)));
    n = max(an.x, max(an.y, an.z)) > 0.9 ? snapped : n;
    // the point on its block's pixel (a hair inside the surface, so it stays on its block)
    vec3 w = p + Cam.xyz - n * 0.01;
    vec3 pq = (floor(w * 16.0) + 0.5) / 16.0 - Cam.xyz;
    // one light, or (vLight -1) every light near the camera
    int first = vLight < 0 ? 0 : vLight, last = vLight < 0 ? int(Look.x + 0.5) : vLight + 1;
    vec3 sum = vec3(0.0);
    float t = Screen.x;
    for (int k = first; k < last; k++) {
        vec4 a = Lights[k * 2], b = Lights[k * 2 + 1];
        vec3 l = a.xyz - pq;
        float dl = length(l);
        if (dl >= a.w) continue;
        // as a block light of that many levels lights it (LambDynamicLights' look): a level a block, vanilla's curve
        float q = 1.0 - dl / a.w;
        float bright = q / (4.0 - 3.0 * q);
        float flicker = 0.9 + 0.06 * sin(t * 13.1 + b.w) + 0.04 * sin(t * 23.7 + b.w * 1.7);
        float ndl = max(0.0, dot(n, l / max(dl, 1e-3)));
        // block light's warm white, a little of the fire's own colour in it
        float s = max(b.r, max(b.g, b.b));
        vec3 colour = mix(vec3(1.0, 0.9, 0.74), b.rgb / max(s, 1e-3), 0.3) * min(1.0, s);
        sum += colour * bright * (0.35 + 0.65 * ndl) * flicker;
    }
    // as strong as a block light over the dark (the frame times up to 1 + Look.z; each light's colour already as strong
    // as the dark at its place: FireLight); in sixteenths
    sum = floor(sum * 16.0 * Look.z + 0.5) / 16.0;
    if (max(sum.r, max(sum.g, sum.b)) < 1e-3) discard;
    fragColor = vec4(sum, 1.0);
}
