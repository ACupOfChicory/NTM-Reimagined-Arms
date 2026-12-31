#version 330

// F3+B: a mob's shape, a unit box's triangles put in place by its matrix
layout(location = 0) in vec3 Position;

uniform mat4 ProjMat;
uniform mat4 ModelViewMat;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
