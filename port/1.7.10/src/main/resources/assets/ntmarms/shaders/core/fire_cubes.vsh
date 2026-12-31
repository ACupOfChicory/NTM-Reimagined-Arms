#version 330

// 26.2's shader: its matrices as plain uniforms (26.2: its uniform blocks); 330 for floatBitsToInt
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

// NTM's fire as cubes (VoxelFire): one instance a cube, its centre from the camera and its colour (already times its
// alpha); the cube's 36 corners from gl_VertexID, its 12 triangles counter-clockwise seen from outside (the back ones
// culled: three faces at most). A sixteenth of a block, square to the world.
layout(location = 0) in vec3 Center;
layout(location = 1) in vec4 Color;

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
    // a lump of size³ cubes as one cube that big; its size's code in the centre's lowest bits (x's three, y's three,
    // z's two: FireCubes.code), 2 to the code/24 - 4 (the centre is from the camera: a millionth of its distance off)
    int code = (floatBitsToInt(Center.x) & 7) | (floatBitsToInt(Center.y) & 7) << 3 | (floatBitsToInt(Center.z) & 3) << 6;
    float size = exp2(float(code) / 24.0 - 4.0);
    vec3 pos = Center + corner * (size / 32.0);
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    // as bright as its size layers of cubes one behind another (each laid over the last by its alpha; added, at 0);
    // a cube under one (the shell's smaller ones, F10) as bright as one
    float a = Color.a, layers = max(size, 1.0), k = a > 0.002 ? (1.0 - pow(1.0 - a, layers)) / a : layers;
    vertexColor = vec4(Color.rgb * k, a * k);
}
