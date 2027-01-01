#version 330

// The smoke of the two marches as it is laid on a pixel: smoke_composite.fsh lays it, light_over_smoke.fsh asks how much
// was laid. Needs projection.glsl, smoke_info.glsl, smoke_ray.glsl imported and SmokeFront, SmokeFull, Depth0, Depth1
// declared before it (with PACK no SmokeFront: over a shader pack's picture no smoke is told to be before glass).

// depth is reversed (near 1, far and the sky 0): a surface nearer than the opaque one is a translucent one.
// The same test as in smoke_march.fsh (FRONT).
bool nearer(float d1, float d0) {
    return d1 > d0 + max(1e-7, d0 * 2e-4);
}

#ifndef PACK
// SmokeFront filtered as texture() would, but a texel whose own pixel has no glass (the march skipped it, so it is
// empty) is left out: the smoke there ends at what is behind the glass, and taken for the smoke in front it covered the
// edges of a pane and much of what is thin (a hole's cracks, a tracer). Where none of the four has any (the march is up to
// five times coarser than the screen, a small hole lies between its points) it is the share of SmokeFull that is before
// this pixel's own glass (smokeBefore). A texel whose glass lies beyond all the smoke (smokeEndsBefore, with a smaller margin
// than the march's: what it left out is taken here) has it in SmokeFull too, and there it is right.
vec4 frontAt(vec2 uv) {
    ivec2 low = textureSize(SmokeFront, 0);
    vec2 size = vec2(textureSize(Depth0, 0));
    vec2 scale = size / vec2(low);
    mat4 pv = ProjMat * View;
    vec2 c = uv * vec2(low) - 0.5;
    ivec2 i0 = ivec2(floor(c));
    vec2 f = c - vec2(i0);
    vec4 sum = vec4(0.0), other = vec4(0.0);
    float own = 0.0;
    for (int k = 0; k < 4; k++) {
        ivec2 o = ivec2(k & 1, k >> 1);
        ivec2 t = clamp(i0 + o, ivec2(0), low - 1);
        // the pixel the march read the depth at (smoke_march.fsh: gl_FragCoord times the scale)
        vec2 at = (vec2(t) + 0.5) * scale;
        ivec2 dpx = ivec2(at);
        float d1 = texelFetch(Depth1, dpx, 0).r;
        vec2 w2 = mix(1.0 - f, f, vec2(o));
        float w = w2.x * w2.y;
        vec4 full = texelFetch(SmokeFull, t, 0);
        if (!nearer(d1, texelFetch(Depth0, dpx, 0).r)) {
            other += full * w;
            continue;
        }
        sum += (smokeEndsBefore(at, size, d1, 0.15, pv) ? full : texelFetch(SmokeFront, t, 0)) * w;
        own += w;
    }
    if (own > 0.0) return sum / own;
    if (other.a < 1e-4) return vec4(0.0);
    vec2 pos = uv * size;
    float part = smokeBefore(pos, size, texelFetch(Depth1, ivec2(pos), 0).r, pv);
    return other * ((1.0 - pow(max(1.0 - other.a, 1e-6), part)) / other.a);
}

// SmokeFull for a pixel seen through glass, whose opaque surface is at depth here, the glass at depth d1 and the smoke
// before it front. The march may have read the depth beside a small thing behind the glass (a bullet hole on its far side):
// its smoke goes on past that thing and covered it. Of the smoke such a texel has behind the glass only the share of the
// way up to here is taken. A texel whose own surface is nearer counts for little: its smoke ended there.
vec4 fullBehind(vec2 uv, float here, float d1, vec4 front) {
    ivec2 low = textureSize(SmokeFull, 0);
    vec2 size = vec2(textureSize(Depth0, 0));
    vec2 scale = size / vec2(low);
    vec2 c = uv * vec2(low) - 0.5;
    ivec2 i0 = ivec2(floor(c));
    vec2 f = c - vec2(i0);
    float zh = 1.0 / max(here, 1e-7);
    float through = max(1.0 - front.a, 1e-4);
    vec2 pos = uv * size;
    mat4 pv = ProjMat * View;
    float toGlass = -1.0;
    float toHere = 0.0;
    vec4 sum = vec4(0.0);
    float wsum = 0.0;
    for (int k = 0; k < 4; k++) {
        ivec2 o = ivec2(k & 1, k >> 1);
        ivec2 t = clamp(i0 + o, ivec2(0), low - 1);
        float raw = texelFetch(Depth0, ivec2((vec2(t) + 0.5) * scale), 0).r;
        float zt = 1.0 / max(raw, 1e-7);
        vec2 w2 = mix(1.0 - f, f, vec2(o));
        float w = w2.x * w2.y;
        vec4 full = texelFetch(SmokeFull, t, 0);
        if (zt < zh) {
            float rel = (zh - zt) / zt;
            w /= 1.0 + rel * rel * 400.0;
        } else if (zt > zh * 1.02 && full.a > front.a) {
            if (toGlass < 0.0) {
                toGlass = smokeBefore(pos, size, d1, pv);
                toHere = smokeBefore(pos, size, here, pv);
            }
            float way = smokeBefore(pos, size, raw, pv) - toGlass;
            float part = way > 1e-4 ? clamp((toHere - toGlass) / way, 0.0, 1.0) : 1.0;
            // what the smoke behind the glass hides by itself, and what its share up to here does
            float all = clamp((full.a - front.a) / through, 0.0, 1.0);
            if (all > 1e-4) full = front + (full - front) * ((1.0 - pow(max(1.0 - all, 1e-6), part)) / all);
        }
        sum += full * w;
        wsum += w;
    }
    return wsum > 0.0 ? sum / wsum : texture(SmokeFull, uv);
}
#endif

// with the camera in a cloud (Extra.y, the march coarser then): SmokeFull upscaled by depth, a texel whose depth is
// far from this pixel's counts for little, so the smoke does not bleed over the edge of a wall
vec4 fullByDepth(vec2 uv, float here) {
    ivec2 low = textureSize(SmokeFull, 0);
    vec2 scale = vec2(textureSize(Depth0, 0)) / vec2(low);
    vec2 c = uv * vec2(low) - 0.5;
    ivec2 i0 = ivec2(floor(c));
    vec2 f = c - vec2(i0);
    float zh = 1.0 / max(here, 1e-7);
    vec4 sum = vec4(0.0);
    float wsum = 0.0;
    for (int k = 0; k < 4; k++) {
        ivec2 o = ivec2(k & 1, k >> 1);
        ivec2 t = clamp(i0 + o, ivec2(0), low - 1);
        float zt = 1.0 / max(texelFetch(Depth0, ivec2((vec2(t) + 0.5) * scale), 0).r, 1e-7);
        vec2 w2 = mix(1.0 - f, f, vec2(o));
        // a slope's next texel is a few % off in depth and still counts about fully, a wall's edge (tens of %) hardly
        float rel = abs(zt - zh) / min(zt, zh);
        float w = w2.x * w2.y / (1.0 + rel * rel * 400.0);
        sum += texelFetch(SmokeFull, t, 0) * w;
        wsum += w;
    }
    return wsum > 0.0 ? sum / wsum : texture(SmokeFull, uv);
}
