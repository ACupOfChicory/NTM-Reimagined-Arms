#version 330

// The smoke laid over the finished frame, glass and water in it taken into account (SmokeRender.afterWeather).
// SmokeFull: the smoke from the eye to the first opaque surface. SmokeFront: the smoke from the eye to the nearest
// translucent surface, only where there is one. Both premultiplied, at a part of the screen's resolution.
// Depth0: the opaque depth, Depth1: the depth with the translucent surfaces.
// Without the transparency chain: FramePost is the frame now, its alpha the cover of the translucent things (the alpha
//   was cleared before they were drawn: transmittance T = 1 - alpha); FrameOpaque is the frame before them.
// With it (CHAIN_MAIN, CHAIN_GLASS): FramePost is the translucent target (glass premultiplied, alpha its cover),
//   FrameOpaque the main target (the opaque world). CHAIN_MAIN writes the main target: the world with the smoke
//   behind the glass over it. CHAIN_GLASS writes the translucent target: the smoke in front of the glass over it.
//   The chain then lays the glass over the main target as before.
// With a shader pack (PACK): blended over the pack's finished picture, premultiplied; Depth1 is the depth with
//   everything in it, the hand too.
// With NTM's fire laid over that picture (PACK_FIRE): FrameOpaque is the picture, FramePost the picture with the fire, Depth1
//   the depth with the fire and the hand in it. The fire is light, it covers nothing: T is 1.
#moj_import <minecraft:projection.glsl>
#moj_import <ntmarms:smoke_info.glsl>
#moj_import <ntmarms:smoke_ray.glsl>

// each variant declares and reads only the samplers its layout has (SmokeRender): Vulkan's compiler keeps every
// one declared and read, and a pipeline whose shader has one its layout lacks does not load
#if !defined(CHAIN_MAIN) && !defined(PACK)
uniform sampler2D FramePost;
#endif
#if !defined(CHAIN_GLASS) && !defined(PACK)
uniform sampler2D FrameOpaque;
#endif
#if !defined(PACK)
uniform sampler2D SmokeFront;
#endif
uniform sampler2D SmokeFull;
uniform sampler2D Depth0;
uniform sampler2D Depth1;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <ntmarms:smoke_laid.glsl>

#if defined(PACK) || defined(PACK_FIRE)
// Iris draws the hand and the gun with the level, their depth pressed into an eighth of the range round its middle: from
// here on. The world comes that near only within a tenth of a block of the eye.
const float HAND = 0.43;
#endif

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
#if !defined(CHAIN_MAIN) && !defined(PACK)
    vec4 p = texelFetch(FramePost, px, 0);
#endif
    vec4 full = Extra.y > 0.5 ? fullByDepth(texCoord, texelFetch(Depth0, px, 0).r) : texture(SmokeFull, texCoord);
#if defined(PACK)
    if (texelFetch(Depth1, px, 0).r > HAND) discard;
    fragColor = full;
#else
    float d1 = texelFetch(Depth1, px, 0).r;
#ifdef PACK_FIRE
    if (d1 > HAND) discard;
#endif
    bool glass = nearer(d1, texelFetch(Depth0, px, 0).r);
#if defined(CHAIN_MAIN)
    vec3 world = texelFetch(FrameOpaque, px, 0).rgb;
    vec3 rgb = full.rgb + (1.0 - full.a) * world;
    if (glass) {
        // the chain lays front-over-glass over this: so this is the smoke behind the glass over the world, the share
        // the smoke in front lets through taken out again
        vec4 front = frontAt(texCoord);
        full = fullBehind(texCoord, texelFetch(Depth0, px, 0).r, texelFetch(Depth1, px, 0).r, front);
        float left = 1.0 - front.a;
        rgb = left < 1e-3 ? world : ((full.rgb - front.rgb) + (1.0 - full.a) * world) / left;
    }
    fragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
#elif defined(CHAIN_GLASS)
    vec4 outc = p;
    if (glass) {
        vec4 front = frontAt(texCoord);
        outc = front + (1.0 - front.a) * p;
    }
    fragColor = clamp(outc, 0.0, 1.0);
#else
    vec3 rgb;
    if (!glass) {
        rgb = full.rgb + (1.0 - full.a) * p.rgb;
    } else {
        // glass over (smoke behind it over the world), then the smoke in front of it over all: the frame is
        // T * world + glass, so the smoke behind the glass is taken off the world's share of it
        vec4 front = frontAt(texCoord);
        full = fullBehind(texCoord, texelFetch(Depth0, px, 0).r, texelFetch(Depth1, px, 0).r, front);
        vec3 world = texelFetch(FrameOpaque, px, 0).rgb;
#ifdef PACK_FIRE
        float t = 1.0;
#else
        float t = 1.0 - p.a;
#endif
        rgb = front.rgb + (1.0 - front.a) * p.rgb + t * ((full.rgb - front.rgb) - (full.a - front.a) * world);
    }
    fragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
#endif
#endif
}
