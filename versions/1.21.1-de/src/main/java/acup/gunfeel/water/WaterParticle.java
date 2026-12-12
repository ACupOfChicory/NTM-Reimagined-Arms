package acup.gunfeel.water;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

// The particles of the water effects (WaterFx), on vanilla sprites: drops (splash_0-3), water dust (generic, low
// alpha), bubbles that rise and pop at the surface (bubble, bubble_pop_0-4), foam that rides the flow, the muzzle's
// and a blast's gas bubble (one bubble sprite, only its scale changes), a blast's flash. Speeds are in blocks per
// second, worked out per client tick (0.05 s), as the sandbox (notes/water/water-splash.tpl.html) has them.
// The version's side: a WaterBit (core: where it is, how it moves and looks) in the particle engine, its sprite by the
// bit's frame, its tick handed to the bit with this level's water (WaterLevelView) and the effects' output (WaterFx).
// 1.21.1's copy: a TextureSheetParticle drawn by render (no render states there), its sheet (opaque or translucent)
// taken once, as the engine sorts it in; a bit keeps its kind, so its sheet stays right.
public final class WaterParticle extends TextureSheetParticle implements acup.gunfeel.GameRandom {
    static final double FLOW_SPEED = WaterBit.FLOW_SPEED;
    static final double FALL_SPEED = WaterBit.FALL_SPEED;

    final WaterBit bit;
    private final String[] frames;
    private int shown;

    // the stand's frame log (WaterFxStand): the first particle of this kind spawned, each frame drawn: the time in
    // ticks, its size, alpha, the drawn centre and the gas bubble's origin
    public static volatile WaterBit.Kind watchKind;
    public static WaterBit watched;
    public static final java.util.List<double[]> WATCH = new java.util.ArrayList<>();

    WaterParticle(ClientLevel level, WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size,
            float alpha, String... frames) {
        super(level, x, y, z);
        setSprite(sprite(frames[0]));
        this.frames = frames;
        this.xd = this.yd = this.zd = 0;
        this.hasPhysics = false;
        this.gravity = 0;
        this.friction = 1;
        // after the engine's own draws in super (its quad size): the phase, as before
        this.bit = new WaterBit(kind, x, y, z, vx, vy, vz, life, size, alpha, frames.length, this);
        this.lifetime = bit.lifetime;
        this.quadSize = bit.quadSize;
        this.alpha = bit.alpha;
    }

    static TextureAtlasSprite sprite(String name) {
        ResourceLocation id = name.indexOf(':') >= 0 ? ResourceLocation.parse(name) : ResourceLocation.withDefaultNamespace(name);
        return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(id);
    }

    // the bit's place, age and look into the engine's fields
    private void sync() {
        xo = bit.xo;
        yo = bit.yo;
        zo = bit.zo;
        x = bit.x;
        y = bit.y;
        z = bit.z;
        age = bit.age;
        if (bit.frame != shown) {
            shown = bit.frame;
            setSprite(sprite(frames[shown]));
        }
        if (bit.removed && !removed) super.remove();
    }

    @Override
    public void remove() {
        bit.remove();
        super.remove();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return bit.opaque() ? ParticleRenderType.PARTICLE_SHEET_OPAQUE : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float a) {
        return bit.fullBright() ? 0xF000F0 : super.getLightColor(a);
    }

    // the gas bubble's texture is sampled half a texel inside the sprite: at a big scale the atlas' neighbours would
    // show as thin stripes along its edges (the demo's repeat wrapping)
    private float inset(float a, float b) {
        int w = Math.max(1, sprite.contents().width());
        return (b - a) / (2F * w);
    }

    @Override
    protected float getU0() {
        return bit.kind == WaterBit.Kind.GAS ? sprite.getU0() + inset(sprite.getU0(), sprite.getU1()) : sprite.getU0();
    }

    @Override
    protected float getU1() {
        return bit.kind == WaterBit.Kind.GAS ? sprite.getU1() - inset(sprite.getU0(), sprite.getU1()) : sprite.getU1();
    }

    @Override
    protected float getV0() {
        return bit.kind == WaterBit.Kind.GAS ? sprite.getV0() + inset(sprite.getV0(), sprite.getV1()) : sprite.getV0();
    }

    @Override
    protected float getV1() {
        return bit.kind == WaterBit.Kind.GAS ? sprite.getV1() - inset(sprite.getV0(), sprite.getV1()) : sprite.getV1();
    }

    @Override
    public float getQuadSize(float a) {
        return bit.quadSize(a);
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float a) {
        // what WaterFx set after the bit was made (gas, colour, a frame) or the bit's last tick
        sync();
        bit.fade(a);
        alpha = bit.alpha;
        rCol = bit.r;
        gCol = bit.g;
        bCol = bit.b;
        if (bit.hidden(a)) return;
        if (bit == watched) WATCH.add(new double[] {age + a, getQuadSize(a), alpha, xo + (x - xo) * a, yo + (y - yo) * a, zo + (z - zo) * a, bit.gas == null ? 0 : bit.gas.originX,
                bit.gas == null ? 0 : bit.gas.originY, bit.gas == null ? 0 : bit.gas.originZ});
        super.render(out, camera, a);
    }

    @Override
    public void tick() {
        sync();
        WaterLevelView view = WaterLevelView.with(level);
        try {
            bit.tick(WaterLevelView.world(level), view, view, this, WaterFx.FX_RANDOM);
        } finally {
            WaterLevelView.done();
        }
        sync();
        if (WaterFx.audit && !removed) WaterFx.audit(bit, level);
    }

    // ---- the particle's own generator, for the bit (the same calls on the same RandomSource) ----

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
