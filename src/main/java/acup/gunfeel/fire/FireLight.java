package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.util.Optional;

import org.joml.Matrix4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * The fires' light on the world. The fires are gathered into lights (those within {@link #MERGE} blocks of each other
 * one light), each a block light level 0..15 by how much burns there. With LambDynamicLights in the game they light
 * through it ({@link FireLdl}: whole levels, no flicker); without it our own pass (from the fire prototype of 11-18)
 * lights the opaque world from the frame's depth as a block light of that level would: a level a block, vanilla's
 * curve, block light's warm white with a little of the fire's colour. As block light does, it shows where the sky does
 * not light: each light as strong as the dark at its place (none outdoors at noon, full at night, in a cave, indoors).
 * No shadows: a light reaches through a wall (lights are short).
 */
final class FireLight {
    static final int MAX = 8;
    /** The own pass's strength where it is dark (the frame times up to 1 + this): matched to LDL's by the stand. */
    static final float GAIN = 5F;
    /** Fires this close (blocks) are one light. */
    static final double MERGE = 4.0;

    // the lights picked this frame: x, y, z (world), level, r, g, b, seed
    private static final double[] LIGHTS = new double[MAX * 8];
    private static int count;
    // candidates this frame: x, y, z, strength, ramp
    private static double[] cand = new double[64 * 5];
    private static int candidates;
    // the lights near the camera (inside their reach) first: one square over the whole screen for them
    private static int near;
    // a light somewhere dark enough to be seen (outdoors at noon none is: the own pass is not run)
    private static boolean seen;

    private FireLight() {
    }

    /** A burning place this frame: {@code strength} as blocks of full fuel (a burning mob 1.5). */
    static void candidate(double x, double y, double z, double strength, int ramp) {
        if (strength <= 0.01) return;
        if ((candidates + 1) * 5 > cand.length) cand = java.util.Arrays.copyOf(cand, cand.length * 2);
        int o = candidates++ * 5;
        cand[o] = x;
        cand[o + 1] = y;
        cand[o + 2] = z;
        cand[o + 3] = strength;
        cand[o + 4] = ramp;
    }

    /** A light's block level from its strength: a small fire a torch (14), a big one a fire block (15). */
    static int level(double strength) {
        return (int) Math.max(1, Math.min(15, Math.round(11 + 2 * Math.log(1 + strength) / Math.log(2))));
    }

    /** The candidates gathered into at most {@link #MAX} lights, the strongest (for the camera) first. */
    static void pick(net.minecraft.client.multiplayer.ClientLevel level, Vec3 cam) {
        float night = Math.max(0F, Math.min(1F, level.getSkyDarken() / 11F));
        count = 0;
        // strongest first, a far one counting for less
        Integer[] order = new Integer[candidates];
        for (int i = 0; i < candidates; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Double.compare(weight(b, cam), weight(a, cam)));
        double[] sum = new double[MAX * 5];
        for (int idx : order) {
            int o = idx * 5;
            int k = 0;
            for (; k < count; k++) {
                double dx = sum[k * 5] / sum[k * 5 + 3] - cand[o], dy = sum[k * 5 + 1] / sum[k * 5 + 3] - cand[o + 1], dz = sum[k * 5 + 2] / sum[k * 5 + 3] - cand[o + 2];
                if (dx * dx + dy * dy + dz * dz < MERGE * MERGE) break;
            }
            if (k == count) {
                if (count == MAX) continue;
                count++;
                sum[k * 5 + 4] = cand[o + 4];
            }
            double s = cand[o + 3];
            sum[k * 5] += cand[o] * s;
            sum[k * 5 + 1] += cand[o + 1] * s;
            sum[k * 5 + 2] += cand[o + 2] * s;
            sum[k * 5 + 3] += s;
        }
        candidates = 0;
        for (int k = 0; k < count; k++) {
            int o = k * 8;
            double s = sum[k * 5 + 3];
            LIGHTS[o] = sum[k * 5] / s;
            LIGHTS[o + 1] = sum[k * 5 + 1] / s;
            LIGHTS[o + 2] = sum[k * 5 + 2] / s;
            LIGHTS[o + 3] = level(s);
            int ramp = (int) sum[k * 5 + 4];
            double[] rgb = ramp == FireCubes.BALEFIRE ? new double[] {0.3, 1.0, 0.25} : ramp == FireCubes.BLACK ? new double[] {0.45, 0.2, 0.55}
                    : new double[] {1.0, 0.55, 0.2};
            // the own pass's light as strong as the dark there (the colour's size: fire_light.fsh)
            int sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY,
                    net.minecraft.core.BlockPos.containing(LIGHTS[o], LIGHTS[o + 1], LIGHTS[o + 2]));
            double dark = 1.0 - sky / 15.0 * (1.0 - night);
            LIGHTS[o + 4] = rgb[0] * dark;
            LIGHTS[o + 5] = rgb[1] * dark;
            LIGHTS[o + 6] = rgb[2] * dark;
            LIGHTS[o + 7] = Math.floorMod((long) Math.floor(LIGHTS[o] * 31 + LIGHTS[o + 2] * 17), 100) * 0.37;
        }
        seen = false;
        for (int k = 0; k < count; k++) seen |= LIGHTS[k * 8 + 4] > 0.02;
        // the lights whose reach holds the camera first
        near = 0;
        for (int k = 0; k < count; k++) {
            int o = k * 8;
            double dx = LIGHTS[o] - cam.x, dy = LIGHTS[o + 1] - cam.y, dz = LIGHTS[o + 2] - cam.z;
            if (Math.sqrt(dx * dx + dy * dy + dz * dz) >= LIGHTS[o + 3] * 1.15 + 0.5) continue;
            if (k != near) for (int j = 0; j < 8; j++) {
                double t = LIGHTS[near * 8 + j];
                LIGHTS[near * 8 + j] = LIGHTS[o + j];
                LIGHTS[o + j] = t;
            }
            near++;
        }
    }

    private static double weight(int i, Vec3 cam) {
        int o = i * 5;
        double dx = cand[o] - cam.x, dy = cand[o + 1] - cam.y, dz = cand[o + 2] - cam.z;
        return cand[o + 3] / (1 + (dx * dx + dy * dy + dz * dz) * 0.002);
    }

    /** The lights picked last (FireLdl reads them on the client tick): x, y, z, level, r, g, b, seed. */
    static double[] lights() {
        return java.util.Arrays.copyOf(LIGHTS, count * 8);
    }

    static int count() {
        return count;
    }

    static void clear() {
        count = 0;
        candidates = 0;
        near = 0;
    }

    // ---------------------------------------------------------------- our own pass

    static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform("FireInfo", UniformType.UNIFORM_BUFFER).withSampler("SceneDepth").build();
    static final RenderPipeline PIPELINE = RenderPipeline.builder().withLocation(id("pipeline/fire_light")).withVertexShader(id("core/fire_light"))
            .withFragmentShader(id("core/fire_light")).withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ONE)), GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_COLOR))
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    // std140: mat4 View, vec4 Screen, vec4 Look, vec4 Cam, vec4 Lights[16]
    static final int UBO = 64 + 16 * 3 + 16 * 16;

    private static MappableRingBuffer ubo;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    /** The own pass over the opaque world (AfterOpaqueFeatures): nothing without lights. */
    static void draw(Matrix4f view, Vec3 cam, float seconds) {
        if (count == 0 || !seen) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (main.getDepthTextureView() == null || mc.level == null) return;
        var device = RenderSystem.getDevice();
        if (ubo == null) ubo = new MappableRingBuffer(() -> "NTM fire light", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, UBO);
        try {
            GpuBuffer buffer = ubo.currentBuffer();
            try (var mapped = buffer.map(false, true)) {
                ByteBuffer data = mapped.data().order(java.nio.ByteOrder.nativeOrder());
                Std140Builder s = Std140Builder.intoBuffer(data);
                s.putMat4f(view);
                s.putVec4(seconds % 160F, device.getDeviceInfo().isZZeroToOne() ? 1F : 0F, count, 0F);
                s.putVec4(near, 0F, GAIN, count);
                s.putVec4((float) (cam.x - 256 * Math.floor(cam.x / 256)), (float) (cam.y - 256 * Math.floor(cam.y / 256)),
                        (float) (cam.z - 256 * Math.floor(cam.z / 256)), 0F);
                for (int k = 0; k < MAX; k++) {
                    int o = k * 8;
                    if (k < count) {
                        s.putVec4((float) (LIGHTS[o] - cam.x), (float) (LIGHTS[o + 1] - cam.y), (float) (LIGHTS[o + 2] - cam.z), (float) LIGHTS[o + 3]);
                        s.putVec4((float) LIGHTS[o + 4], (float) LIGHTS[o + 5], (float) LIGHTS[o + 6], (float) LIGHTS[o + 7]);
                    } else {
                        s.putVec4(0F, 0F, 0F, 0F);
                        s.putVec4(0F, 0F, 0F, 0F);
                    }
                }
            }
            var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "NTM fire light", main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(PIPELINE);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("FireInfo", buffer);
                pass.bindTexture("SceneDepth", main.getDepthTextureView(), nearest);
                pass.draw(6 * (count - near) + (near > 0 ? 6 : 0), 1, 0, 0);
            }
        } finally {
            ubo.rotate();
        }
    }
}
