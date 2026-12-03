#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// NTM's fire as cubes (VoxelFire): one instance a cube, its centre from the camera and its colour (already times its
// alpha); the cube's 36 corners from gl_VertexID, its 12 triangles counter-clockwise seen from outside (the back ones
// culled: three faces at most). A sixteenth of a block, square to the world.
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
    // as bright as its size layers of cubes one behind another (each laid over the last by its alpha; added, at 0)
    float a = Color.a, k = a > 0.002 ? (1.0 - pow(1.0 - a, size)) / a : size;
    vertexColor = vec4(Color.rgb * k, a * k);
}
