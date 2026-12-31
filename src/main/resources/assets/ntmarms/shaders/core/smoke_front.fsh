#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// The depth of what is before the smoke and wrote none (SmokeFront). No colour is written.
#ifdef HOLE
in vec4 vertexPerFaceColorBack;
in vec4 vertexPerFaceColorFront;
in vec2 texCoord0;

uniform sampler2D Sampler0;
#else
in vec4 vertexColor;
#endif

// the depth before glass and water, the depth and the frame now; the frame's alpha is the cover of all that is
// see-through (SmokeRender.afterOpaque clears it)
uniform sampler2D Opaque;
uniform sampler2D Now;
uniform sampler2D Frame;

out vec4 fragColor;

// CoverOrder.LEADS_GLSL, word for word
bool leads(float mine, float cover) {
    return mine * 2.0 + 0.004 >= cover;
}

void main() {
#ifdef HOLE
    // as the hole is drawn: the game's entity.fsh
    float mine = texture(Sampler0, texCoord0).a;
    if (mine < ALPHA_CUTOUT) discard;
    mine *= (gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack).a;
#else
    float mine = vertexColor.a;
#endif
    mine *= ColorModulator.a;
    if (mine == 0.0) discard;
    ivec2 at = ivec2(gl_FragCoord.xy);
    // the depth is reversed (near 1, far 0). Something see-through behind it; else all the cover is their own, of
    // however many layers
    bool more = texelFetch(Now, at, 0).r > texelFetch(Opaque, at, 0).r;
    if (more && !leads(mine, texelFetch(Frame, at, 0).a)) discard;
    fragColor = vec4(0.0);
}
