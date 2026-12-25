#version 150

// The ribbons' second pass (RibbonPasses): the game's position_color, only where a ribbon is nearer than what was drawn
// over it since the first.
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform sampler2D Before;
uniform sampler2D Now;
uniform sampler2D Cloud;

out vec4 fragColor;

// CoverOrder.GLSL, word for word
bool drawnAgain(float mine, float before, float now, float cloud) {
    float front = min(now, cloud);
    return front < before && mine < front;
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    if (vertexColor.a == 0.0
            || !drawnAgain(gl_FragCoord.z, texelFetch(Before, at, 0).r, texelFetch(Now, at, 0).r, texelFetch(Cloud, at, 0).r)) {
        discard;
    }
    fragColor = vertexColor * ColorModulator;
}
