#version 330

// NTM's beams and flares once more (SmokeLights), as its own shaders place and light them.
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#ifdef FOG
#moj_import <minecraft:fog.glsl>
#endif
#ifdef SIDED
#moj_import <minecraft:light.glsl>
#endif
#ifdef LIGHTMAP
#moj_import <minecraft:sample_lightmap.glsl>
#endif

in vec3 Position;
in vec4 Color;
#ifdef TEXTURED
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
#endif

#ifdef LIGHTMAP
uniform sampler2D Sampler2;
#endif

out vec3 vPos;
out vec4 vColor;
#ifdef TURNED
out vec4 vBack;
#endif
#ifdef TEXTURED
out vec2 vUv;
#endif
#ifdef FOG
out float vSpherical;
out float vCylindrical;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vPos = Position;
    vColor = Color;
#ifdef SIDED
    vColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
#endif
#ifdef TURNED
    // Flywheel lights a face seen from behind as one turned to the camera
    vBack = minecraft_mix_light(Light0_Direction, Light1_Direction, -Normal, Color);
#endif
#ifdef LIGHTMAP
    vColor *= sample_lightmap(Sampler2, UV2);
#ifdef TURNED
    vBack *= sample_lightmap(Sampler2, UV2);
#endif
#endif
#ifdef TEXTURED
    vUv = UV0;
#endif
#ifdef FOG
    vSpherical = fog_spherical_distance(Position);
    vCylindrical = fog_cylindrical_distance(Position);
#endif
}
