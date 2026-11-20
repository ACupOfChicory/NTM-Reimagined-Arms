#version 330

// NTM's fire as cubes (VoxelFire): its depth after its colour (FireDraw.DEPTH), so that translucent things drawn later
// (CrankShaft's OIT layers, translucent terrain, particles) are hidden behind it. A cube all but out (its colour, times
// its alpha, under a tenth; black fire's alpha) writes none: a bright pixel of the fire is many faint cubes, each of
// them is kept. No colour is written.
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    if (max(vertexColor.r, max(vertexColor.g, vertexColor.b)) < 0.1 && vertexColor.a < 0.1) {
        discard;
    }
    fragColor = vec4(0.0);
}
