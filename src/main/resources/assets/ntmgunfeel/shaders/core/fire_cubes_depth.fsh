#version 330

// NTM's fire as cubes (VoxelFire): its depth after its colour (FireDraw.DEPTH), so that translucent things drawn later
// (CrankShaft's OIT layers, translucent terrain, particles) are hidden behind it. The cubes all but out are left out in
// fire_cubes_depth.vsh. No colour is written.
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    fragColor = vec4(0.0);
}
