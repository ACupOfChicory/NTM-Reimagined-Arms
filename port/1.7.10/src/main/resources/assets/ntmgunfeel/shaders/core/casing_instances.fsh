#version 330

#moj_import <ntmgunfeel:fog.glsl>

uniform sampler2D Sampler0;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) discard;
    color *= vertexColor;
    fragColor = vec4(fogged(color.rgb, vertexDistance), color.a);
}
