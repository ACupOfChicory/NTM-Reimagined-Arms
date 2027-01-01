#version 330

// NTM's fire over a shader pack's finished picture (FireDraw): the depth the cubes are drawn by, which is the world's
// before the translucent things. HAND_ONLY: the hand and the gun put into it, by the depth with everything in it: Iris draws
// them with the level, their depth pressed into an eighth of the range round its middle (smoke_composite.fsh). Else all of
// it, one depth into another. DEPTH_FORWARD: the depth is not reversed (1.21.1). No colour is written.
uniform sampler2D Depth;

out vec4 fragColor;

const float HAND = 0.43;

void main() {
    float d = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
#ifdef HAND_ONLY
#ifdef DEPTH_FORWARD
    if (1.0 - d <= HAND) discard;
#else
    if (d <= HAND) discard;
#endif
#endif
    gl_FragDepth = d;
    fragColor = vec4(0.0);
}
