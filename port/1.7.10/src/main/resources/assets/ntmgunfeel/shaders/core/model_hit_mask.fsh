#version 330

// F3+B: whose shape is nearest at the pixel; what the solid world hides is none
uniform sampler2D Terrain;
uniform vec4 Owner;

out vec4 fragColor;

void main() {
    float terrain = texelFetch(Terrain, ivec2(gl_FragCoord.xy), 0).r;
    if (gl_FragCoord.z > terrain + max(1.2e-7, (1.0 - terrain) * 1.0e-5)) discard;
    fragColor = Owner;
}
