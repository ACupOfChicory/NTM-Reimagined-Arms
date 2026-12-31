#version 330

// the game's fog (EntityRenderer.setupFog), which a program of the mod's has to do itself; GlGpu.fog sets it
uniform int FogMode;    // 0 linear, 1 exp, 2 exp2
uniform int FogRadial;  // 1: by the distance (GL_NV_fog_distance), 0: by the depth
uniform vec3 FogRange;  // start, end, density
uniform vec4 FogColor;

// how far along the fog a point is, from its place before the eye
float fog_distance(vec3 eye) {
    return FogRadial == 1 ? length(eye) : abs(eye.z);
}

vec3 fogged(vec3 color, float distance) {
    float f = FogMode == 0 ? (FogRange.y - distance) / (FogRange.y - FogRange.x)
            : FogMode == 1 ? exp(-FogRange.z * distance) : exp(-pow(FogRange.z * distance, 2.0));
    return mix(FogColor.rgb, color, clamp(f, 0.0, 1.0));
}
