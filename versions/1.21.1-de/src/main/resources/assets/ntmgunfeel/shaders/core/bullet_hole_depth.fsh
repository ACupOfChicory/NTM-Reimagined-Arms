#version 150

// The depth of the holes on glass for the smoke (HoleDepths).
in float alpha;
in vec2 texCoord0;

uniform sampler2D Sampler0;
// the opaque world's depth turned round (SmokeRender: 1 - depth); the depth and the frame now
uniform sampler2D Opaque;
uniform sampler2D Now;
uniform sampler2D Frame;

out vec4 fragColor;

// CoverOrder.LEADS_GLSL, word for word
bool leads(float mine, float cover) {
    return mine * 2.0 + 0.004 >= cover;
}

void main() {
    float mine = texture(Sampler0, texCoord0).a;
    // as bullet_hole.fsh
    if (mine < 0.1) discard;
    mine *= alpha;
    if (mine == 0.0) discard;
    ivec2 at = ivec2(gl_FragCoord.xy);
    // something see-through behind it; else all the cover is the holes' own, of however many layers
    bool more = 1.0 - texelFetch(Now, at, 0).r > texelFetch(Opaque, at, 0).r;
    if (more && !leads(mine, texelFetch(Frame, at, 0).a)) discard;
    fragColor = vec4(mine);
}
