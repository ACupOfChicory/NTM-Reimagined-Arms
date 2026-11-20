#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// NTM's fire as cubes (VoxelFire), their depth put back (FireDraw.BACK): as fire_cubes.vsh, each cube moved BACK
// blocks further from the eye, so that its depth hides only the fire more than BACK blocks behind it, not its own
// (a fire's own cubes, one behind another, still all add up).
in vec3 Center;
in vec4 Color;

out vec4 vertexColor;

// blocks
const float BACK = 1.5;

// corner i: x from bit 0, y from bit 1, z from bit 2 (-1 or 1)
const int FACES[36] = int[36](
    0, 4, 6, 0, 6, 2,   // -x
    1, 3, 7, 1, 7, 5,   // +x
    0, 1, 5, 0, 5, 4,   // -y
    2, 6, 7, 2, 7, 3,   // +y
    0, 2, 3, 0, 3, 1,   // -z
    4, 5, 7, 4, 7, 6);  // +z

void main() {
    int c = FACES[gl_VertexID];
    vec3 corner = vec3(float(c & 1), float((c >> 1) & 1), float((c >> 2) & 1)) * 2.0 - 1.0;
    // the whole cube scaled from the eye: as big on the screen as it is drawn
    vec3 pos = (Center + corner * (1.0 / 32.0)) * (1.0 + BACK / max(length(Center), 0.01));
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexColor = Color;
}
