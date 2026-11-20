#version 330

// NTM's fire as cubes (VoxelFire): its depth (FireDraw.DEPTH), after its colour. Only a bright cube (or a dense one
// by day, or black fire's) is kept: translucent things drawn later (CrankShaft's OIT layers, translucent terrain,
// particles) are hidden behind it, not behind its faint edges. No colour is written.
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    if (max(vertexColor.r, max(vertexColor.g, vertexColor.b)) < 0.35 && vertexColor.a < 0.5) {
        discard;
    }
    fragColor = vec4(0.0);
}
