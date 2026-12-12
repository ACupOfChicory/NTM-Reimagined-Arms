#version 330

// a texture as it is, filtered (26.2's core/blit_screen)
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    fragColor = texture(InSampler, texCoord);
}
