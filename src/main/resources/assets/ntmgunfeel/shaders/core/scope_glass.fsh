#version 330

// The glass of a scope (acup.gunfeel.scope.ScopeLens). FrameSampler: the finished frame; ReticleSampler: black and glowing
// lines on nothing.
uniform sampler2D FrameSampler;
uniform sampler2D ReticleSampler;

layout(std140) uniform ScopeInfo {
    vec4 Glass;  // xy: its middle, zw: its radii, in shares of the screen
    vec4 Screen; // xy: the screen in pixels, z: the reticle's half by the screen's height, w: how far the glass is open
    vec4 Shot;   // x: a shot brings the scope nearer: picture and reticle grow with it, about the point the bullet goes to; y: how grey
};

#define GlassAt Glass.xy
#define GlassSize Glass.zw
#define ScreenSize Screen.xy
#define Sight Screen.z
#define Open Screen.w
#define Swell Shot.x
#define Cold Shot.y

in vec2 texCoord;

out vec4 fragColor;

vec2 bent(vec2 p, float by) {
    float r2 = dot(p, p);
    return 0.5 + (GlassAt + p * GlassSize * (1.0 - by * r2 * r2) - 0.5) / Swell;
}

vec4 reticle(vec2 pixel) {
    // sixteen looks within the pixel: thin lines stay whole at any size of the screen
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 16; i++) {
        vec2 at = pixel + (vec2(float(i % 4), float(i / 4)) - 1.5) * 0.25;
        vec2 q = (at - ScreenSize * 0.5) / (Sight * Swell * ScreenSize.y);
        if (max(abs(q.x), abs(q.y)) < 0.998) {
            vec4 c = texture(ReticleSampler, vec2(0.5 + q.x * 0.5, 0.5 - q.y * 0.5));
            sum += vec4(c.rgb * c.a, c.a);
        }
    }
    return sum / 16.0;
}

void main() {
    vec2 uv = texCoord;
    vec2 p = (uv - GlassAt) / GlassSize;
    float r = length(p);
    if (r >= 1.0) discard;

    vec3 color = vec3(texture(FrameSampler, bent(p, 0.085)).r, texture(FrameSampler, bent(p, 0.075)).g, texture(FrameSampler, bent(p, 0.063)).b);
    color = mix(color, vec3(0.86, 0.95, 1.08) * dot(color, vec3(0.30, 0.59, 0.11)), Cold);
    // the coating: a little green, and a violet gleam along the upper edge
    color *= vec3(0.95, 1.0, 0.97);
    float gleam = smoothstep(0.60, 0.88, r) * smoothstep(0.98, 0.88, r) * smoothstep(0.45, 1.0, dot(p, normalize(vec2(-0.55, 0.83))) / max(r, 0.001));
    color += vec3(0.20, 0.16, 0.34) * gleam * 0.55;

    vec4 lines = reticle(texCoord * ScreenSize) * Open;
    color = color * (1.0 - lines.a) + lines.rgb;

    // the tube's shadow, which comes in from a side while the glass is not straight before the eye
    float side = length(p + (GlassAt - 0.5) / GlassSize * 1.4);
    float shadow = smoothstep(0.70, 1.0, r) * 0.75 + smoothstep(0.93, 1.0, r) * 0.25;
    shadow = max(shadow, smoothstep(0.88, 1.35, side) * 0.96);
    color *= 1.0 - shadow;
    fragColor = vec4(color, 1.0);
}
