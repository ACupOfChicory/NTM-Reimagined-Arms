#version 330

// NTM's fire as cubes (VoxelFire): the cube's colour as it is. Glowing cubes are added to the frame (colour already
// times alpha); black fire's are laid over it by their alpha.
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    fragColor = vertexColor;
}
