#version 330

// the world's two lights on a face (RenderHelper.enableStandardItemLighting; Shade has the same for the decals)
float world_light(vec3 normal) {
    const vec3 A = normalize(vec3(0.2, 1.0, -0.7)), B = normalize(vec3(-0.2, 1.0, 0.7));
    return min(1.0, (max(0.0, dot(normal, A)) + max(0.0, dot(normal, B))) * 0.6 + 0.4);
}
