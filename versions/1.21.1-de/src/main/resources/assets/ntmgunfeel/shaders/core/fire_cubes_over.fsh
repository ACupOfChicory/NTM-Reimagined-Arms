#version 330

// fire_cubes.fsh for the fire drawn after NTM's clouds, water and glass (FireDraw.late): a cube behind them in the part
// they let through. No discard, no depth written: the GPU keeps its early depth test.
in vec4 vertexColor;

uniform sampler2D Now;
uniform sampler2D Cloud;
uniform sampler2D Cover;
uniform sampler2D CloudCover;
// 1: the colour is already times its alpha (glowing cubes), 0: not yet (black fire's)
uniform float Times;
// whether there are clouds, whether CloudCover holds anything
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
    float cloud = Clouds.x > 0.5 ? texelFetch(Cloud, at, 0).r : 2.0;
    float seen = share(gl_FragCoord.z, texelFetch(Now, at, 0).r, cloud, texelFetch(Cover, at, 0).a, texelFetch(CloudCover, at, 0).a * Clouds.y);
    fragColor = vertexColor * vec4(vec3(mix(1.0, seen, Times)), seen);
}
