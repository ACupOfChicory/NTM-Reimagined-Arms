#version 330

// F3+B: a line of the same width in pixels at any distance, as 26.2's model_hit_lines
layout(location = 0) in vec3 From;
layout(location = 1) in vec3 To;
// which end the corner is at, which side of the line
layout(location = 2) in vec2 Corner;

uniform mat4 ProjMat;
uniform mat4 ModelViewMat;
uniform vec2 ScreenSize;
uniform float LineWidth;

const float NEAR = 0.01;

void main() {
    vec4 a = ProjMat * ModelViewMat * vec4(From, 1.0);
    vec4 b = ProjMat * ModelViewMat * vec4(To, 1.0);
    // an end behind the eye is brought before it along the line; both behind: off the screen
    if (a.w < NEAR && b.w < NEAR) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }
    vec4 p = a, q = b;
    if (a.w < NEAR) p = mix(a, b, (NEAR - a.w) / (b.w - a.w));
    if (b.w < NEAR) q = mix(b, a, (NEAR - b.w) / (a.w - b.w));
    vec2 direction = (q.xy / q.w - p.xy / p.w) * ScreenSize;
    float lengthSquared = dot(direction, direction);
    vec2 perpendicular = lengthSquared > 0.000001
        ? vec2(-direction.y, direction.x) * inversesqrt(lengthSquared)
        : vec2(1.0, 0.0);
    vec4 at = Corner.x < 0.5 ? p : q;
    at.xy += perpendicular * LineWidth / ScreenSize * at.w * Corner.y;
    gl_Position = at;
}
