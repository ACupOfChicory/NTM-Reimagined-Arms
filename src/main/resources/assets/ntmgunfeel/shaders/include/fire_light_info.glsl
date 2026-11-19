#version 330

// NTM's fire's own light (FireLight): what is written each frame.
layout(std140) uniform FireInfo {
    mat4 View;       // the level's view rotation (the camera at 0)
    vec4 Screen;     // x: seconds (wrapping at 160), y: 1 when depth goes 0..1, z: lights, w: unused
    vec4 Look;       // x: lights near the camera (first, all in one full-screen square), y: unused, z: gain, w: lights
    vec4 Cam;        // xyz: the camera's world position modulo 256 (the pixels' grid is the world's), w: unused
    vec4 Lights[16]; // per light two: xyz point from the camera, w its level (blocks it reaches); rgb colour times the
                     // dark at its place, w seed
};

// the world along this pixel's ray, in blocks from the camera (1e9: the sky); the same as smoke_march.fsh
float rayDepth(sampler2D depth, vec3 dir, ivec2 px) {
    float raw = texelFetch(depth, px, 0).r;
    if (raw <= 0.0) return 1e9;
    float s = Screen.y > 0.5 ? raw : raw * 2.0 - 1.0;
    mat4 pv = ProjMat * View;
    vec4 c0 = pv[3];
    vec4 c1 = pv * vec4(dir, 0.0);
    float den = c1.z - s * c1.w;
    if (abs(den) < 1e-9) return 1e9;
    float t = (s * c0.w - c0.z) / den;
    return t > 0.0 ? t : 1e9;
}
