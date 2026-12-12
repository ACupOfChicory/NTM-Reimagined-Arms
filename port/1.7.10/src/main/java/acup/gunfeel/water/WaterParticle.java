package acup.gunfeel.water;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import acup.gunfeel.GunFeel;
import acup.gunfeel.GameMath;
import acup.gunfeel.GameRandom;
import acup.gunfeel.host.render.Blend;
import acup.gunfeel.host.render.CameraFrame;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.host.render.VertexWriter;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.world.World;

// The particles of the water effects (WaterFx), on vanilla sprites: drops (the splash's four), water dust (generic, low
// alpha), bubbles that rise and pop at the surface, foam that rides the flow, the muzzle's and a blast's gas bubble
// (one bubble sprite, only its scale changes), a blast's flash. Speeds are in blocks per second, worked out per client
// tick (0.05 s), as the sandbox (notes/water/water-splash.tpl.html) has them.
// The version's side: a WaterBit (core: where it is, how it moves and looks), its sprite by the bit's frame, its tick
// handed to the bit with this level's water (WaterLevelView) and the effects' output (WaterFx).
// Not the game's EntityFX: 1.7.10 draws those before its water, and draws them four to a layer at most 4000 each. They
// are kept, ticked and drawn here: what is opaque with the solid world, the rest after the water, as 26.2 does it.
public final class WaterParticle implements GameRandom {
    static final double FLOW_SPEED = WaterBit.FLOW_SPEED;
    static final double FALL_SPEED = WaterBit.FALL_SPEED;

    // the game's sheet: 16 by 16 sprites, a sprite drawn a hair short of its side as EntityFX does
    private static final String SHEET = "minecraft:textures/particle/particles.png";
    private static final float CELL = 1F / 16F, SIDE = 0.0624375F, HALF_TEXEL = 1F / 256F;
    static final int SPLASH = 19, GENERIC = 0, BUBBLE = 32;
    /** a firework's flash, four sprites a side */
    static final int FLASH = 36;

    private static final List<WaterParticle> ALIVE = new ArrayList<>(), ADDED = new ArrayList<>();

    final WaterBit bit;
    private final World level;
    private final int sprite;
    private final Random random = new Random();

    /** {@code sprite}: the first frame's place on the sheet, {@code frames} how many follow */
    WaterParticle(World level, WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha,
            int sprite, int frames) {
        this.level = level;
        this.sprite = sprite;
        this.bit = new WaterBit(kind, x, y, z, vx, vy, vz, life, size, alpha, frames, this);
    }

    /** alive from the next tick on, as the game's particles are */
    static void add(WaterParticle p) {
        ADDED.add(p);
    }

    static int alive() {
        return ALIVE.size() + ADDED.size();
    }

    static void clear() {
        ALIVE.clear();
        ADDED.clear();
    }

    static void tickAll() {
        int kept = 0;
        for (int i = 0, n = ALIVE.size(); i < n; i++) {
            WaterParticle p = ALIVE.get(i);
            p.tick();
            if (!p.bit.removed) ALIVE.set(kept++, p);
        }
        ALIVE.subList(kept, ALIVE.size()).clear();
        ALIVE.addAll(ADDED);
        ADDED.clear();
    }

    private void tick() {
        WaterLevelView view = WaterLevelView.with(level);
        try {
            bit.tick(WaterLevelView.world(level), view, view, this, WaterFx.FX_RANDOM);
        } finally {
            WaterLevelView.done();
        }
        if (WaterFx.audit && !bit.removed) WaterFx.audit(bit, level);
    }

    // ---- the drawing: a quad turned to the camera, as EntityFX.renderParticle lays it ----

    private static final int[] MATERIALS = new int[2], PARTS = new int[2];
    private static double camX, camY, camZ;
    private static float partial;
    private static boolean broken;

    /** once, the first world entered: the particles' two places in the frame */
    static void wire() {
        var port = RenderFrame1710.PORT;
        for (int i = 0; i < 2; i++) {
            boolean opaque = i == 0;
            MATERIALS[i] = port.material(new MaterialSpec(opaque ? "ntmgunfeel_water_opaque" : "ntmgunfeel_water_bits", "particle", Layouts.PARTICLE,
                    opaque ? Blend.OPAQUE : Blend.TRANSLUCENT, 0.1F, true, true, 0, 0, false, SHEET, true, false));
            PARTS[i] = port.part(out -> write(out, opaque));
            int at = i;
            port.drawer(opaque ? Intent.QUEUE : Intent.AFTER_TERRAIN, sink -> queue(sink, at));
        }
    }

    private static void queue(RenderSink sink, int i) {
        if (broken || ALIVE.isEmpty() || !WaterFx.drawn()) return;
        CameraFrame frame = sink.frame();
        camX = frame.camX();
        camY = frame.camY();
        camZ = frame.camZ();
        partial = RenderFrame1710.partial();
        sink.queue(MATERIALS[i], PARTS[i], ALIVE.size() * 4);
    }

    private static void write(VertexWriter out, boolean opaque) {
        if (broken) return;
        try {
            for (WaterParticle p : ALIVE) if (p.bit.opaque() == opaque && !p.bit.removed) p.write(out, partial);
        } catch (RuntimeException e) {
            // it would take the game with it: the particles are off till the game is started anew
            broken = true;
            GunFeel.LOGGER.error("water particles failed, off", e);
        }
    }

    private void write(VertexWriter out, float a) {
        bit.fade(a);
        if (bit.hidden(a)) return;
        float size = bit.quadSize(a), alpha = bit.alpha;
        if (bit.kind == WaterBit.Kind.POP) {
            // 1.7.10 has no frames of a bubble that pops (26.2: bubble_pop_0-4): the bubble swells and goes
            float t = Math.min(1F, (bit.age + a) / Math.max(1, bit.lifetime));
            size *= popSize(t);
            alpha *= popAlpha(t);
        }
        int cells = bit.kind == WaterBit.Kind.FLASH ? 4 : 1, cell = sprite + (cells > 1 || bit.kind == WaterBit.Kind.POP ? 0 : bit.frame);
        float u0 = cell % 16 * CELL, v0 = cell / 16 * CELL, side = cells > 1 ? cells * CELL : SIDE;
        float u1 = u0 + side, v1 = v0 + side;
        if (bit.kind == WaterBit.Kind.GAS) {
            // half a texel inside the sprite: at a big scale its neighbours would show as thin stripes along its edges
            u0 += HALF_TEXEL;
            v0 += HALF_TEXEL;
            u1 -= HALF_TEXEL;
            v1 -= HALF_TEXEL;
        }
        float x = (float) (bit.xo + (bit.x - bit.xo) * a - camX), y = (float) (bit.yo + (bit.y - bit.yo) * a - camY),
                z = (float) (bit.zo + (bit.z - bit.zo) * a - camZ);
        float rx = ActiveRenderInfo.rotationX * size, rxz = ActiveRenderInfo.rotationXZ * size, rz = ActiveRenderInfo.rotationZ * size;
        float ryz = ActiveRenderInfo.rotationYZ * size, rxy = ActiveRenderInfo.rotationXY * size;
        int argb = channel(alpha) << 24 | channel(bit.r) << 16 | channel(bit.g) << 8 | channel(bit.b), light = light();
        out.particle(x - rx - ryz, y - rxz, z - rz - rxy, argb, u1, v1, light);
        out.particle(x - rx + ryz, y + rxz, z - rz + rxy, argb, u1, v0, light);
        out.particle(x + rx + ryz, y + rxz, z + rz + rxy, argb, u0, v0, light);
        out.particle(x + rx - ryz, y - rxz, z + rz - rxy, argb, u0, v1, light);
    }

    static float popSize(float t) {
        return 1F + 0.6F * t;
    }

    static float popAlpha(float t) {
        return Math.min(1F, (1F - t) * 2F);
    }

    private static int channel(float c) {
        return c <= 0F ? 0 : c >= 1F ? 255 : (int) (c * 255F);
    }

    private int light() {
        if (bit.fullBright()) return 0xF000F0;
        int x = GameMath.floor(bit.x), y = GameMath.floor(bit.y), z = GameMath.floor(bit.z);
        return level.blockExists(x, 0, z) ? level.getLightBrightnessForSkyBlocks(x, y, z, 0) : 0;
    }

    // ---- the particle's own generator, for the bit ----

    @Override
    public long nextLong() {
        return random.nextLong();
    }

    @Override
    public int nextInt(int bound) {
        return random.nextInt(bound);
    }

    @Override
    public double nextDouble() {
        return random.nextDouble();
    }

    @Override
    public boolean nextBoolean() {
        return random.nextBoolean();
    }

    @Override
    public float nextFloat() {
        return random.nextFloat();
    }

    @Override
    public double nextGaussian() {
        return random.nextGaussian();
    }
}
