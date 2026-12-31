#version 330

// F3+B: the line is hidden by the solid world and by another mob's shape before it; its own mob's shape, which it lies
// on, leaves it a margin. The depth is 1 at the far plane: 1 - depth goes as one over the distance.
uniform sampler2D Terrain;
uniform sampler2D Owners;
uniform sampler2D Shapes;
uniform vec4 Owner;
uniform vec4 Colour;

out vec4 fragColor;

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    float z = gl_FragCoord.z;
    float near = 1.0 - z;
    float margin = max(1.2e-7, near * 1.0e-5);
    if (z > texelFetch(Terrain, at, 0).r + margin) discard;
    vec4 owner = texelFetch(Owners, at, 0);
    bool own = all(lessThan(abs(owner.rgb - Owner.rgb), vec3(0.5 / 255.0)));
    if (z > texelFetch(Shapes, at, 0).r + (own ? max(margin, near * 5.0e-4) : margin)) discard;
    fragColor = Colour;
}
