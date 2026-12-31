#version 330

// a depth turned round, as the smoke's shaders read it (near 1, the sky 0)
uniform sampler2D In;

out vec4 fragColor;

void main() {
    fragColor = vec4(1.0 - texelFetch(In, ivec2(gl_FragCoord.xy), 0).r);
}
