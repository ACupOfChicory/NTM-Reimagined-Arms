#version 150

// bullet_hole.fsh, only where water or glass is before the hole.
#moj_import <fog.glsl>

uniform sampler2D Sampler0;
// the nearest of the solid world, water and glass (GlassAhead)
uniform sampler2D Near;
// their depth is written only where they hide at least this much (HolePasses.STOPS); their colour everywhere (0)
uniform float Stops;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColorFront;
in vec4 vertexColorBack;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    if (gl_FragCoord.z <= texelFetch(Near, ivec2(gl_FragCoord.xy), 0).r) {
        discard;
    }
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) {
        discard;
    }
    color *= (gl_FrontFacing ? vertexColorFront : vertexColorBack) * ColorModulator;
    if (color.a < Stops) {
        discard;
    }
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
