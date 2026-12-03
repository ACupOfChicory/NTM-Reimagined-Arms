#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// NTM's fire as cubes (VoxelFire), their depth (FireDraw.DEPTH): fire_cubes.vsh, but a cube all but out (its colour,
// times its alpha, under a tenth; black fire's alpha) put outside the view whole, so it writes no depth. Decided here a
// cube at once (its colour is one for its 36 corners), not by discard in the fragment shader: so the GPU keeps its
// early depth test.
in vec3 Center;
in vec4 Color;

out vec4 vertexColor;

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
    // a lump of size³ cubes as one cube that big (its size in x's two lowest bits: FireCubes.size)
    float size = float((floatBitsToInt(Center.x) & 3) + 1);
    vec3 pos = Center + corner * (size / 32.0);
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    if (max(Color.r, max(Color.g, Color.b)) < 0.1 && Color.a < 0.1) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    }
    vertexColor = Color;
}
