#version 330

// NTM's clouds over the frame, water and glass drawn (CloudsOver).
uniform sampler2D Picture;
uniform sampler2D Front;
uniform sampler2D Now;
uniform sampler2D Before;
uniform sampler2D Glass;
uniform sampler2D First;
// 0: laid over the frame, 1: once more over what was drawn behind them since, 2: the dense parts' depth, 3: all their depth, for the smoke;
// Glass is then the frame as it is, its alpha all of the cover
uniform float Part;
// whether First holds anything: the cover of what was drawn before water and glass
uniform float Firsts;

out vec4 fragColor;

// CoverOrder.GLSL, word for word
bool drawnAgain(float mine, float before, float now, float cloud) {
    float front = min(now, cloud);
    return front < before && mine < front;
}

// CoverOrder.SHARE_GLSL, word for word
float share(float mine, float now, float cloud, float cover, float cloudCover) {
    float through = 1.0 - cloudCover;
    float rest = through > 0.004 ? min(1.0, (1.0 - cover) / through) : 1.0;
    return (mine < cloud ? 1.0 : through) * (mine < now ? 1.0 : rest);
}

// CoverOrder.LEADS_GLSL, word for word
bool leads(float mine, float cover) {
    return mine * 2.0 + 0.004 >= cover;
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    vec4 cloud = texelFetch(Picture, at, 0);
    float mine = texelFetch(Front, at, 0).r;
    if (cloud.a == 0.0) discard;
    if (Part > 1.5) {
        // the dense: as good as nothing is seen through them
        if (Part < 2.5 ? cloud.a < 0.998 : !leads(cloud.a, texelFetch(Glass, at, 0).a)) discard;
    } else {
        float now = texelFetch(Now, at, 0).r;
        if (Part > 0.5) {
            if (!drawnAgain(mine, texelFetch(Before, at, 0).r, now, now)) discard;
        } else {
            vec4 frame = texelFetch(Glass, at, 0), world = texelFetch(First, at, 0);
            // behind water and glass the frame is their colour and a part of the world: only that part is hidden
            vec3 hidden = mine < now ? frame.rgb : world.rgb;
            float seen = share(mine, now, 2.0, frame.a, world.a * Firsts);
            cloud = vec4(frame.rgb + seen * (cloud.rgb - cloud.a * hidden), 1.0 - (1.0 - frame.a) * (1.0 - cloud.a));
        }
    }
    fragColor = cloud;
    gl_FragDepth = mine;
}
