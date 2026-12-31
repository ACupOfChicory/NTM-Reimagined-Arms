#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// The ribbons' second pass (RibbonPasses26): the game's position_color, only where a ribbon is nearer than what was
// drawn over it since the first.
in vec4 vertexColor;

uniform sampler2D Before;
uniform sampler2D Now;

out vec4 fragColor;

// CoverOrder.GLSL, word for word
bool drawnAgain(float mine, float before, float now, float cloud) {
    float front = min(now, cloud);
    return front < before && mine < front;
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    // the depth is reversed (near 1, far 0): all of it negated. NTM's clouds leave theirs in the frame: no edge apart
    float before = -texelFetch(Before, at, 0).r;
    if (vertexColor.a == 0.0 || !drawnAgain(-gl_FragCoord.z, before, -texelFetch(Now, at, 0).r, before)) {
        discard;
    }
    fragColor = vertexColor * ColorModulator;
}
