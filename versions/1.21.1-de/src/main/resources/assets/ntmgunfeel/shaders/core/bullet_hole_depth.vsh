#version 150

// bullet_hole.vsh without the light: the holes' place and how much they hide.
in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 ModelOffset;

out float alpha;
out vec2 texCoord0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position + ModelOffset, 1.0);
    alpha = Color.a;
    texCoord0 = UV0;
}
