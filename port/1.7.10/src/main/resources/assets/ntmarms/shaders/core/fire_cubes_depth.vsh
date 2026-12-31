#version 330

// 26.2's shader: its matrices as plain uniforms (26.2: its uniform blocks); 330 for floatBitsToInt
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

// NTM's fire as cubes (VoxelFire), their depth (FireDraw.DEPTH): fire_cubes.vsh, but a cube all but out (its colour,
// times its alpha, under a tenth; black fire's alpha) put outside the view whole, so it writes no depth. Decided here a
// cube at once (its colour is one for its 36 corners), not by discard in the fragment shader: so the GPU keeps its
// early depth test.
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
    if (max(Color.r, max(Color.g, Color.b)) < 0.1 && Color.a < 0.1) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    }
    vertexColor = Color;
}
