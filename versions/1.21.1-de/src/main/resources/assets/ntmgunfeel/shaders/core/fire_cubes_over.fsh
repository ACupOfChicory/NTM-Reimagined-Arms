#version 330

// fire_cubes.fsh for the fire drawn after NTM's clouds, water and glass (FireDraw.late): a cube behind them in the part
// they let through. The frame there is their own colour and that part of what is behind them. A cube hides of it only what
// is behind, so with its own colour it brings back theirs, times its alpha: cube upon cube then comes to what the cubes
// without them would be, seen through them. The alpha itself stays whole, or many cubes one behind another would add up
// to a fire no water dims. No discard, no depth written: the GPU keeps its early depth test.
in vec4 vertexColor;

uniform sampler2D Now;
uniform sampler2D Cloud;
uniform sampler2D Cover;
uniform sampler2D Glass;
uniform sampler2D First;
// 1: the colour is already times its alpha (glowing cubes), 0: not yet (black fire's)
uniform float Times;
// The frame, thrice. The alphas are covers: Cover all that is see-through so far, Glass the same without NTM's clouds, First
// what was drawn before water and glass. Whether there are clouds, whether First holds anything
uniform vec2 Clouds;

out vec4 fragColor;

// CoverOrder.SHARE_GLSL, word for word
float share(float mine, float now, float cloud, float cover, float cloudCover) {
    float through = 1.0 - cloudCover;
    float rest = through > 0.004 ? min(1.0, (1.0 - cover) / through) : 1.0;
    return (mine < cloud ? 1.0 : through) * (mine < now ? 1.0 : rest);
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    vec4 glass = texelFetch(Glass, at, 0), first = texelFetch(First, at, 0);
    float now = texelFetch(Now, at, 0).r;
    float seen = share(gl_FragCoord.z, now, 2.0, glass.a, first.a * Clouds.y);
    // the frame with all that is before the cube, and the one without it
    vec3 frame = glass.rgb, behind = gl_FragCoord.z < now ? glass.rgb : first.rgb;
    // behind the clouds: the part they let through, their cover told from the glass's
    if (Clouds.x > 0.5 && gl_FragCoord.z >= texelFetch(Cloud, at, 0).r) {
        vec4 cover = texelFetch(Cover, at, 0);
        seen *= share(1.0, 0.0, 2.0, cover.a, glass.a);
        frame = cover.rgb;
    }
    vec3 before = max(frame - seen * behind, 0.0);
    fragColor = vec4(seen * vertexColor.rgb + before * mix(1.0, vertexColor.a, Times), vertexColor.a);
}
