#version 150

// The ribbons' depth for the smoke (RibbonPasses.beforeSmoke).
in vec4 vertexColor;

uniform sampler2D Before;
uniform sampler2D Now;
uniform sampler2D Frame;

out vec4 fragColor;

// CoverOrder.LEADS_GLSL, word for word
bool leads(float mine, float cover) {
    return mine * 2.0 + 0.004 >= cover;
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    if (vertexColor.a == 0.0) discard;
    // something see-through behind it; else all the cover is the ribbons' own, of however many layers
    bool more = texelFetch(Now, at, 0).r < texelFetch(Before, at, 0).r;
    if (more && !leads(vertexColor.a, texelFetch(Frame, at, 0).a)) discard;
    fragColor = vertexColor;
}
