#version 330

// The smoke at a point: smoke_march.fsh marches through it, light_over_smoke.fsh asks how much of it is before a light.
// Needs smoke_info.glsl imported and the sampler SmokeAtlas declared before it.

// the atlas (SmokeAtlas): a cloud a row of 27x27 tiles, a tile a layer of cells with a border of open, empty air
const float TILE = 27.0;
const float LAYERS = 13.0;
const float CELLS_XZ = 25.0;

// one layer of a cloud, filtered between the cell centres; c: cell coordinates (a cell's centre at its index)
vec4 layer(vec2 c, float y, float slot) {
    if (y < 0.0 || y > LAYERS - 1.0) return vec4(0.0, 0.0, -1.0, 1.0);
    c = clamp(c, vec2(-1.0), vec2(CELLS_XZ));
    vec2 uv = vec2(y * TILE + c.x + 1.5, slot * TILE + c.y + 1.5) * Atlas.xy;
    return texture(SmokeAtlas, uv);
}

// density and light at a point of the grid (in cells); the closed cells' share is left out, so a wall neither thins
// the smoke next to it nor lets it through
vec2 smokeAt(vec3 g, float slot) {
    vec3 c = g - 0.5;
    float y0 = floor(c.y);
    float fy = c.y - y0;
    vec4 a = layer(c.xz, y0, slot);
    vec4 b = layer(c.xz, y0 + 1.0, slot);
    float da = mix(a.r, a.g, Atlas.z), db = mix(b.r, b.g, Atlas.z);
    float open = mix(a.a, b.a, fy);
    float d = open > 0.02 ? mix(da, db, fy) / open * 1.25 : 0.0;
    float light = a.b < 0.0 ? b.b : (b.b < 0.0 ? a.b : mix(a.b, b.b, fy));
    return vec2(d, light);
}

// whether a point of the grid (in cells) is in one of the cloud's bricks with smoke near (Clouds' fifth vec4): out of
// them every texel smokeAt filters from has no smoke, a tick ago or now, so its density there is 0 and the atlas need
// not be read. A brick is marked when a cell within one cell of it has smoke, so a point a little off its brick (the
// division's rounding, the clamp at the edges) still has its texels in it.
bool bricked(vec3 g, vec4 bricks) {
    ivec3 b = clamp(ivec3(floor(g / 5.0)), ivec3(0), ivec3(4, 2, 4));
    int bit = b.x + 5 * (b.z + 5 * b.y);
    int word = bit / 24;
    float w = word == 0 ? bricks.x : (word == 1 ? bricks.y : (word == 2 ? bricks.z : bricks.w));
    return ((int(w) >> (bit - word * 24)) & 1) != 0;
}

// the noise's lattice repeats every PERIOD cells: 0.9 a block, so every 1000 blocks, the step of the Anchor's lattice,
// and the noise does not jump when the camera takes the Anchor to its next point (one octave; a finer one would need
// a whole-number scale for the same reason)
const float PERIOD = 900.0;

float hash(vec3 p) {
    p = mod(p, PERIOD);
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float valueNoise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float x00 = mix(hash(i), hash(i + vec3(1, 0, 0)), f.x);
    float x10 = mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x);
    float x01 = mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x);
    float x11 = mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x);
    return mix(mix(x00, x10, f.y), mix(x01, x11, f.y), f.z);
}
