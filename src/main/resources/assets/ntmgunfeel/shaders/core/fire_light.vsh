#version 330

#moj_import <minecraft:projection.glsl>
#moj_import <ntmgunfeel:fire_light_info.glsl>

// NTM's fire's own light (FireLight, from the fire prototype of 11-18): the lights near the camera (Look.x of them,
// first in Lights) all in one square over the whole screen, then six vertices for each other light: a square round
// its sphere as the camera sees it, so a pixel no light reaches is never drawn
out vec3 vRay;
flat out int vLight;

const vec2 CORNERS[6] = vec2[6](vec2(-1, -1), vec2(1, -1), vec2(1, 1), vec2(-1, -1), vec2(1, 1), vec2(-1, 1));

void main() {
    int near = int(Look.x + 0.5);
    int v = gl_VertexID;
    vec2 c = CORNERS[v % 6];
    if (near > 0 && v < 6) {
        vLight = -1;
        gl_Position = vec4(c, 0.0, 1.0);
    } else {
        int k = near + (v - (near > 0 ? 6 : 0)) / 6;
        vec4 a = Lights[k * 2];
        float d = length(a.xyz);
        vLight = k;
        vec3 camRight = vec3(View[0][0], View[1][0], View[2][0]);
        vec3 camUp = vec3(View[0][1], View[1][1], View[2][1]);
        // the square at the sphere's middle that holds its outline: radius * d / sqrt(d^2 - radius^2)
        float s = a.w * d / sqrt(max(d * d - a.w * a.w, 1e-4));
        gl_Position = ProjMat * View * vec4(a.xyz + camRight * c.x * s + camUp * c.y * s, 1.0);
    }
    vec4 w = inverse(ProjMat * View) * vec4(gl_Position.xy / gl_Position.w, 0.5, 1.0);
    vRay = w.xyz / w.w;
}
