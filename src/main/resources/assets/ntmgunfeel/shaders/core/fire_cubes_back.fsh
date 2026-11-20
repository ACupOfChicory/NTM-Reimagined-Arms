#version 330

// NTM's fire as cubes (VoxelFire): its depth put back before its colour (FireDraw.BACK), so that a dense fire hides
// the fire further behind it. Only a cube of some strength (its colour, times its alpha, a fifth or more; black fire's
// alpha) is kept: the flames' thin tips hide nothing. No colour is written.
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    if (max(vertexColor.r, max(vertexColor.g, vertexColor.b)) < 0.2 && vertexColor.a < 0.2) {
        discard;
    }
    fragColor = vec4(0.0);
}
