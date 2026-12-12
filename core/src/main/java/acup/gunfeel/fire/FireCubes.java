package acup.gunfeel.fire;

import acup.gunfeel.GameMath;
import acup.gunfeel.PosLong;

/**
 * NTM's fire as cubes (the owner's pick 11-19, notes/owner-web/voxel-fire.html, look 2 "glowing"): cubes a sixteenth
 * of a block, square to the world, never shrinking, moving smoothly, dying out by their alpha. Each moves as the demo
 * moves its cubes: rising faster and faster, swirled sideways by the place it is at, slowed by the air, bouncing off
 * the ground it was born on. Its colour cools from white through yellow, orange and red to soot as it ages.
 * <p>
 * Positions are kept against an anchor near the camera (floats stay exact); {@link #write} gives each living cube to
 * the frame: its centre from the camera and its colour, already times its alpha (the cubes add their light, no sorting).
 * Plain arrays and arithmetic, nothing of the game's or the GPU's: the blocks a cube meets come through {@link Walls}
 * and {@link Open}, the frame's instances go out an int at a time to the version's {@link Memory}.
 */
final class FireCubes {
    /** A cube's edge: a sixteenth of a block. */
    static final float SIZE = 1F / 16F;
    /**
     * A cube's size (its edge in {@link #SIZE}s) as a byte kept with it and drawn in its centre's lowest bits (x's
     * three, y's three, z's two: a millionth of its distance, under a pixel): 2 to the code/24 - 4, a sixteenth to ten
     * and a half, 3% a step (12-04: the far fire's LOD grows its cubes smoothly, FireLod; the shell's cubes smaller).
     */
    static int code(float size) {
        return GameMath.clamp(Math.round(((float) (Math.log(Math.max(size, 1e-3F)) / Math.log(2)) + 4F) * 24F), 0, 255);
    }

    /** A code's size (fire_cubes.vsh's). */
    static float sizeOf(int code) {
        return (float) Math.pow(2, (code & 255) / 24.0 - 4.0);
    }

    /** One cube's size, 1. */
    static final byte ONE = (byte) 96;

    /** A centre with its size's code in its lowest bits (fire_cubes.vsh reads them), and its colour: an instance. */
    /**
     * A frame's memory, written an int at an address in the native order: the version's (on 26.2 LWJGL's
     * MemoryUtil.memPutInt, the one kind in the game, so the JIT inlines it: straight into the mapped buffer).
     */
    interface Memory {
        void putInt(long address, int value);
    }

    static void put(Memory m, long to, float px, float py, float pz, int code, int rgba) {
        m.putInt(to, Float.floatToRawIntBits(px) & ~7 | code & 7);
        m.putInt(to + 4, Float.floatToRawIntBits(py) & ~7 | code >> 3 & 7);
        m.putInt(to + 8, Float.floatToRawIntBits(pz) & ~3 | code >> 6 & 3);
        m.putInt(to + 12, rgba);
    }
    /**
     * Colour ramps: NTM's fire (and phosphorus), balefire (green), black fire (dark, drawn over the frame, not added),
     * the flamethrower's gas (blue at the nozzle, then yellow and orange) and diesel (yellow, sooty).
     */
    static final int FIRE = 0, BALEFIRE = 1, BLACK = 2, GAS = 3, DIESEL = 4;
    /**
     * Bytes a cube takes in the frame's buffer (FireCubeSim's instance): its centre from the camera (3 floats, the
     * size's code in their lowest bits) and its colour (RGBA8), each an int in the native order.
     */
    static final int STRIDE = 16;
    /** The ints of an instance. */

    // the demo's numbers (its defaults: height 1, speed 1, opacity 0.75)
    static final float RISE = 2.2F, SWIRL = 1.4F, DRAG = 1.6F, DRAG_UP = 0.6F, ALPHA = 0.75F, GLOW = 1.4F;
    /** By day a cube's colour is this much less bright (laid over the world it need not outshine it). */
    static final float DAY_DIM = 0.4F;
    /** A lump of burning fuel lying where it fell smoulders this long at least (s), up to twice it. */
    static final float LUMP = 1.5F;
    /** How far over the ground a cube is held (the demo's 0.03). */
    static final float LIFT = 0.03F;

    // the demo's ramp: age 0..1 to colour (white, yellow, orange, red, dark red, soot)
    private static final float[][] RAMP_FIRE = {{0F, 1F, 1F, 0.92F}, {0.12F, 1F, 0.92F, 0.45F}, {0.32F, 1F, 0.58F, 0.13F}, {0.55F, 0.9F, 0.24F, 0.05F},
            {0.8F, 0.32F, 0.1F, 0.06F}, {1F, 0.12F, 0.09F, 0.08F}};
    // NTM's balefire is green (its particle's hue 65..100 of 255): the same steps in green
    private static final float[][] RAMP_BALEFIRE = {{0F, 0.88F, 1F, 0.82F}, {0.12F, 0.62F, 1F, 0.4F}, {0.32F, 0.3F, 0.95F, 0.12F}, {0.55F, 0.12F, 0.75F, 0.05F},
            {0.8F, 0.05F, 0.28F, 0.05F}, {1F, 0.08F, 0.11F, 0.08F}};
    // NTM's black fire goes from white through purple to a dark navy (its particle's colour as it ages)
    private static final float[][] RAMP_BLACK = {{0F, 0.75F, 0.6F, 0.85F}, {0.2F, 0.45F, 0.25F, 0.6F}, {0.5F, 0.2F, 0.08F, 0.3F}, {0.8F, 0.06F, 0.02F, 0.1F},
            {1F, 0.02F, 0.01F, 0.03F}};
    // the demo's gas torch and diesel
    private static final float[][] RAMP_GAS = {{0F, 0.55F, 0.75F, 1F}, {0.15F, 0.35F, 0.55F, 1F}, {0.35F, 1F, 0.85F, 0.45F}, {0.65F, 1F, 0.5F, 0.12F},
            {1F, 0.4F, 0.12F, 0.04F}};
    private static final float[][] RAMP_DIESEL = {{0F, 1F, 0.95F, 0.7F}, {0.15F, 1F, 0.75F, 0.25F}, {0.35F, 0.95F, 0.42F, 0.08F}, {0.55F, 0.45F, 0.14F, 0.05F},
            {0.75F, 0.12F, 0.08F, 0.07F}, {1F, 0.05F, 0.05F, 0.05F}};
    private static final float[][][] RAMPS = {RAMP_FIRE, RAMP_BALEFIRE, RAMP_BLACK, RAMP_GAS, RAMP_DIESEL};
    /**
     * The ramps' colours and the alpha by age, worked out once: {@link #LUT_N} steps of a cube's life, per step r, g, b,
     * alpha (a step is a 256th of a second of a 1 s cube: no step to be seen).
     */
    static final int LUT_N = 256;
    static final float[][] LUT = new float[RAMPS.length][];

    /**
     * The glowing cubes' colours worked out once (write's own sums on the same numbers, so the same bytes): by the LUT's
     * step, a cube neither fading (a lying lump's end, near the eye) nor between night and day: {@link #NIGHT} at day 0,
     * {@link #DAY} at 1; {@link #RGB} any cube's colour without its alpha (black fire's as it is).
     */
    private static final int[][] NIGHT = new int[RAMPS.length][], DAY = new int[RAMPS.length][], RGB = new int[RAMPS.length][];

    static {
        float[] c = new float[3];
        for (int r = 0; r < RAMPS.length; r++) {
            float[] l = new float[LUT_N * 4];
            for (int k = 0; k < LUT_N; k++) {
                float t = k / (float) (LUT_N - 1);
                colour(r, t, c);
                l[k * 4] = c[0];
                l[k * 4 + 1] = c[1];
                l[k * 4 + 2] = c[2];
                l[k * 4 + 3] = alpha(t);
            }
            LUT[r] = l;
        }
        for (int r = 0; r < RAMPS.length; r++) {
            float[] lut = LUT[r];
            int[] night = new int[LUT_N], day = new int[LUT_N], rgb = new int[LUT_N];
            for (int k = 0; k < LUT_N; k++) {
                int k4 = k << 2;
                float a = lut[k4 + 3] * 1F;
                night[k] = glow(lut, k4, a, 0F);
                day[k] = glow(lut, k4, a, 1F);
                rgb[k] = unit(lut[k4]) | unit(lut[k4 + 1]) << 8 | unit(lut[k4 + 2]) << 16;
            }
            NIGHT[r] = night;
            DAY[r] = day;
            RGB[r] = rgb;
        }
    }

    // a glowing cube's colour (write's)
    private static int glow(float[] lut, int k4, float a, float d) {
        float k = a * (GLOW - DAY_DIM * d);
        return unit(lut[k4] * k) | unit(lut[k4 + 1] * k) << 8 | unit(lut[k4 + 2] * k) << 16 | unit(a * d) << 24;
    }

    final int capacity;
    int count;
    /**
     * A frame's snapshots (held over 0, still: the stream's shell and lumps, the lying lumps' glow), apart from the moving
     * cubes (12-03: 6 000 a frame under many streams, each 19 fields set, killed one by one at the next step, a tenth of
     * the frame's main thread): where (to the anchor), colour (held), ramp, day, size; drawn once, gone at the next step.
     */
    static final int SNAP_CAPACITY = 16384;
    final float[] sx = new float[SNAP_CAPACITY], sy = new float[SNAP_CAPACITY], sz = new float[SNAP_CAPACITY], sheld = new float[SNAP_CAPACITY],
            sday = new float[SNAP_CAPACITY];
    // sseen: drawn, or through a step undrawn (out of sight): gone at the next step (as the moving cubes' held ones were)
    final byte[] stype = new byte[SNAP_CAPACITY], ssize = new byte[SNAP_CAPACITY], sseen = new byte[SNAP_CAPACITY];
    int snaps;
    // the last spawn (sized() sizes it): 0 none (it failed), 1 a moving cube, 2 a snapshot
    private int last;
    // position from the anchor, speed (blocks a second), age and life (seconds), seed, the ground it bounces off
    final float[] x, y, z, vx, vy, vz, age, life, seed, floor;
    // its rise (the demo's "height": buoyancy times it), its day (0 in the dark: its light added to the frame; 1 under
    // the open noon sky: laid over the frame by its alpha, its colours read against the bright world; the owner 11-19)
    final float[] rise, day;
    // A stream tongue uses its fuel's distance clock; all other cubes use real seconds.
    final float[] timeScale;
    // burning fuel (FireCubeSim's spawn): above 0 an externally managed render snapshot; below 0 a falling drop
    final float[] held;
    final byte[] type;
    /**
     * Its edge in cubes (1, 2 or 3): a lump of size³ cubes drawn as one cube that big (FireMuzzleLook's ragged lumps,
     * 12-03: as bright as the lump's layers, fire_cubes.vsh), carried to the frame in its centre's x's two lowest bits.
     */
    final byte[] size;
    final boolean[] stream;
    /** The blocks a stream's cube or a drop meets (null: none). */
    Walls obstacles;
    private final Hit hit = new Hit();

    /** The blocks the cubes meet (26.2: PassableClip's, the stream's own rule what a flame goes through). */
    interface Walls {
        /** The first block's face met going from one point to the other: true with {@code hit} set, false when none. */
        boolean clip(double fx, double fy, double fz, double tx, double ty, double tz, Hit hit);
    }

    /** A block's face met: where, the face's normal (a step of 1 along one axis) and whether it began inside. */
    static final class Hit {
        double x, y, z;
        int stepX, stepY, stepZ;
        boolean inside;
    }

    /** Whether a block is air (null: never asked, every step clipped). */
    interface Open {
        boolean air(int x, int y, int z);
    }

    Open open;
    /**
     * The view's cone (cos² of its corner's angle and a margin; 0: none, only those behind the eye left out): a cube
     * past it 2 blocks or more from the eye not drawn (12-03: those aside, off the screen, were written and sent too).
     */
    float cone2;
    // the last block asked this step
    private int openX, openY, openZ;
    private boolean openAsked, openAir;

    // a step within one block of air: nothing to meet there (12-03: the clip's walk for each stream cube, each frame,
    // was three fifths of the cubes' thread under a stream; a cube goes a few hundredths of a block a frame)
    private boolean inAir(double fx, double fy, double fz, double tx, double ty, double tz) {
        if (open == null) return false;
        int bx = GameMath.floor(fx), by = GameMath.floor(fy), bz = GameMath.floor(fz);
        if (bx != GameMath.floor(tx) || by != GameMath.floor(ty) || bz != GameMath.floor(tz)) return false;
        if (!openAsked || bx != openX || by != openY || bz != openZ) {
            openAsked = true;
            openX = bx;
            openY = by;
            openZ = bz;
            openAir = open.air(bx, by, bz);
        }
        return openAir;
    }

    /** The anchor (whole blocks): positions are from it. */
    double ax, ay, az;

    FireCubes(int capacity) {
        this.capacity = capacity;
        x = new float[capacity];
        y = new float[capacity];
        z = new float[capacity];
        vx = new float[capacity];
        vy = new float[capacity];
        vz = new float[capacity];
        age = new float[capacity];
        life = new float[capacity];
        seed = new float[capacity];
        floor = new float[capacity];
        rise = new float[capacity];
        day = new float[capacity];
        timeScale = new float[capacity];
        held = new float[capacity];
        type = new byte[capacity];
        size = new byte[capacity];
        stream = new boolean[capacity];
    }

    /**
     * A new cube at a world point; false when full. {@code floor}: the world height it bounces off; {@code up} its rise
     * (1 the demo's); {@code dayK} its day (0..1).
     */
    boolean spawn(double wx, double wy, double wz, float sx, float sy, float sz, float lifeS, double floorY, int ramp, float s, float up, float dayK, float hold) {
        last = 0;
        if (hold > 0F && sx == 0F && sy == 0F && sz == 0F) {
            if (snaps >= SNAP_CAPACITY || lifeS <= 0F) return false;
            int i = snaps++;
            this.sx[i] = (float) (wx - ax);
            this.sy[i] = (float) (wy - ay);
            this.sz[i] = (float) (wz - az);
            sheld[i] = hold;
            sday[i] = dayK;
            stype[i] = (byte) ramp;
            ssize[i] = ONE;
            sseen[i] = 0;
            last = 2;
            return true;
        }
        if (count >= capacity || lifeS <= 0F) return false;
        last = 1;
        int i = count++;
        x[i] = (float) (wx - ax);
        y[i] = (float) (wy - ay);
        z[i] = (float) (wz - az);
        vx[i] = sx;
        vy[i] = sy;
        vz[i] = sz;
        age[i] = 0F;
        life[i] = lifeS;
        seed[i] = s;
        floor[i] = (float) (floorY - ay);
        rise[i] = up;
        day[i] = dayK;
        held[i] = hold;
        type[i] = (byte) ramp;
        size[i] = ONE;
        stream[i] = false;
        timeScale[i] = 1F;
        return true;
    }

    /** The anchor moved to (whole blocks) near the camera, the cubes kept where they are in the world. */
    void anchor(double nx, double ny, double nz) {
        float dx = (float) (ax - nx), dy = (float) (ay - ny), dz = (float) (az - nz);
        for (int i = 0; i < count; i++) {
            x[i] += dx;
            y[i] += dy;
            z[i] += dz;
            floor[i] += dy;
        }
        for (int i = 0; i < snaps; i++) {
            sx[i] += dx;
            sy[i] += dy;
            sz[i] += dz;
        }
        ax = nx;
        ay = ny;
        az = nz;
    }

    /** The last spawned cube's size (its edge in cubes: 1 one, 2 a lump of 2³ as one; FireLod's, between). */
    void sized(float s) {
        byte b = (byte) code(s);
        if (last == 2) ssize[snaps - 1] = b;
        else if (last == 1) size[count - 1] = b;
    }

    void clear() {
        count = 0;
        snaps = 0;
    }

    /**
     * The demo's step: {@code dt} seconds on, {@code t} the fire's clock (seconds) for the swirl. A cube past its life
     * goes (the last one takes its place).
     */
    void step(float dt, float t) {
        if (dt <= 0F) return;
        // a frame's snapshots drawn (or one step undrawn): gone; one put since the frame drawn kept for the next
        int kept = 0;
        for (int k = 0; k < snaps; k++) {
            if (sseen[k] != 0) continue;
            if (kept != k) {
                sx[kept] = sx[k];
                sy[kept] = sy[k];
                sz[kept] = sz[k];
                sheld[kept] = sheld[k];
                sday[kept] = sday[k];
                stype[kept] = stype[k];
                ssize[kept] = ssize[k];
            }
            sseen[kept++] = 1;
        }
        snaps = kept;
        // (the blocks may have changed since the last step)
        openAsked = false;
        float drag = (float) Math.exp(-DRAG * dt), dragUp = (float) Math.exp(-DRAG_UP * dt);
        float lift = RISE * dt, swirl = SWIRL * dt, tx = t * 3F, tz = t * 2.6F;
        int i = 0;
        while (i < count) {
            float step = dt * timeScale[i];
            float a = age[i] + step, h = held[i];
            // External snapshots are drawn once (write marks them drawn: 12-03, put before this step on the worker,
            // they lived to its next and were drawn a second frame where they had been); their owner advances the
            // persistent particle.
            if (h > 0F && age[i] > 0F || a >= life[i]) {
                kill(i);
                continue;
            }
            age[i] = a;
            if (h > 0F) {
                i++;
                continue;
            }
            if (h < 0F) {
                drop(i, dt);
                i++;
                continue;
            }
            if (timeScale[i] == 1F) move(i, dt, drag, dragUp, lift, swirl, tx, tz);
            else move(i, step, (float) Math.exp(-DRAG * step), (float) Math.exp(-DRAG_UP * step),
                    RISE * step, SWIRL * step, tx * timeScale[i], tz * timeScale[i]);
            i++;
        }
    }

    // the demo's motion of a burning cube over dt (drag, dragUp, lift, swirl its numbers for dt; tx, tz the swirl's phase)
    private void move(int i, float dt, float drag, float dragUp, float lift, float swirl, float tx, float tz) {
        float s = seed[i];
        float ux = vx[i] + GameMath.sin(y[i] * 4F + tx + s) * swirl;
        float uy = vy[i] + lift * rise[i];
        float uz = vz[i] + GameMath.cos(x[i] * 4F + tz + s * 1.7F) * swirl;
        ux *= drag;
        uz *= drag;
        uy *= dragUp;
        float px = x[i] + ux * dt, py = y[i] + uy * dt, pz = z[i] + uz * dt;
        float ground = floor[i] + LIFT;
        if (stream[i] && obstacles != null && !inAir(ax + x[i], ay + y[i], az + z[i], ax + px, ay + py, az + pz)) {
            var h = hit;
            if (obstacles.clip(ax + x[i], ay + y[i], az + z[i], ax + px, ay + py, az + pz, h)) {
                px = (float) (h.x - ax) + h.stepX * 0.02F;
                py = (float) (h.y - ay) + h.stepY * 0.02F;
                pz = (float) (h.z - az) + h.stepZ * 0.02F;
                if (h.stepX != 0) ux = -ux * 0.15F;
                if (h.stepZ != 0) uz = -uz * 0.15F;
                if (h.stepY != 0) uy = Math.abs(uy) * 0.3F * h.stepY;
                else uy += 1F;
            }
        }
        if (py < ground) {
            py = ground;
            uy = Math.abs(uy) * 0.3F;
        }
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        vx[i] = ux;
        vy[i] = uy;
        vz[i] = uz;
    }

    // a 30th of a second's step for an aged cube
    private static final float AGED = 1F / 30F, AGED_DRAG = (float) Math.exp(-DRAG * AGED), AGED_UP = (float) Math.exp(-DRAG_UP * AGED);

    /**
     * A burning cube {@code ageS} seconds into its life already, moved as the step would have moved it (in steps of a
     * 30th of a second; {@code t} the fire's clock now); false when full.
     */
    boolean spawnAged(double wx, double wy, double wz, float sx, float sy, float sz, float lifeS, double floorY, int ramp, float s, float up, float dayK, float ageS,
            float t) {
        if (!spawn(wx, wy, wz, sx, sy, sz, lifeS, floorY, ramp, s, up, dayK, 0F)) return false;
        int i = count - 1;
        float left = Math.min(ageS, lifeS * 0.98F), at = t - left;
        while (left > 1e-4F) {
            float dt = Math.min(AGED, left);
            boolean whole = dt == AGED;
            move(i, dt, whole ? AGED_DRAG : (float) Math.exp(-DRAG * dt), whole ? AGED_UP : (float) Math.exp(-DRAG_UP * dt), RISE * dt, SWIRL * dt, at * 3F, at * 2.6F);
            age[i] += dt;
            at += dt;
            left -= dt;
        }
        return true;
    }

    // a drop of burning fuel: falls by its gravity (its rise), no swirl, no drag; on the ground a lump of it lies there
    // smouldering a while (rise 0: the owner 11-19, napalm's hot bits stay seen, not gone at once into flame)
    /** The stand's: falling fuel come to lie, and of those with no block under them (counted when {@link #standCount}). */
    static long standFallLanded, standFallInAir;
    /** The particle stand's on (26.2: ParticleStandHooks.ON, set by CpuCubes). */
    static boolean standCount;

    private void drop(int i, float dt) {
        if (rise[i] == 0F) return;
        float uy = vy[i] - rise[i] * dt;
        float px = x[i] + vx[i] * dt, py = y[i] + uy * dt, pz = z[i] + vz[i] * dt;
        // through no block (the owner 11-21: lobbed, they lay in the air where the ground under where they broke off
        // was): it lies on the top it meets, falls on down a wall it meets, a ceiling stops its rise
        if (obstacles != null && !inAir(ax + x[i], ay + y[i], az + z[i], ax + px, ay + py, az + pz)) {
            var at = hit;
            if (obstacles.clip(ax + x[i], ay + y[i], az + z[i], ax + px, ay + py, az + pz, at) && !at.inside) {
                px = (float) (at.x - ax) + at.stepX * 0.02F;
                pz = (float) (at.z - az) + at.stepZ * 0.02F;
                if (at.stepY > 0) {
                    floor[i] = (float) (at.y - ay);
                    py = floor[i];
                } else if (at.stepY < 0) {
                    py = (float) (at.y - ay) - 0.02F;
                    uy = Math.min(uy, 0F);
                } else {
                    py = (float) (at.y - ay);
                    if (at.stepX != 0) vx[i] = 0F;
                    if (at.stepZ != 0) vz[i] = 0F;
                }
            }
        }
        x[i] = px;
        z[i] = pz;
        float ground = floor[i] + LIFT;
        if (py < ground) {
            y[i] = ground;
            if (standCount && obstacles != null) {
                standFallLanded++;
                double ux = ax + px, uy0 = ay + ground + 0.05, uz = az + pz;
                if (!obstacles.clip(ux, uy0, uz, ux + 0, uy0 + -0.25, uz + 0, hit)) standFallInAir++;
            }
            age[i] = 0F;
            life[i] = LUMP + (seed[i] % 1F) * LUMP;
            vx[i] = 0F;
            vy[i] = 0F;
            vz[i] = 0F;
            rise[i] = 0F;
            return;
        }
        y[i] = py;
        vy[i] = uy;
    }

    /**
     * The cubes off one of {@code blocks}: risen off its ground (their floor on or in it, they over it), or on its face
     * (a wall's fire's, a tenth of a block out at most): gone (the block changed: the owner 11-20, a broken burning
     * block's fire burnt on in the air); how many.
     */
    int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks) {
        int n = 0, i = 0;
        while (i < count) {
            if (held[i] <= 0F) {
                double wx = ax + x[i], wy = ay + y[i], wz = az + z[i], f = ay + floor[i];
                int bx = (int) Math.floor(wx), by = (int) Math.floor(wy), bz = (int) Math.floor(wz);
                if (blocks.contains(PosLong.block(bx, (int) Math.floor(f - 1e-3), bz))
                        || blocks.contains(PosLong.block(bx, (int) Math.floor(f + 1e-3), bz))
                        || blocks.contains(PosLong.block((int) Math.floor(wx + 0.1), by, bz))
                        || blocks.contains(PosLong.block((int) Math.floor(wx - 0.1), by, bz))
                        || blocks.contains(PosLong.block(bx, by, (int) Math.floor(wz + 0.1)))
                        || blocks.contains(PosLong.block(bx, by, (int) Math.floor(wz - 0.1)))) {
                    kill(i);
                    n++;
                    continue;
                }
            }
            i++;
        }
        return n;
    }

    /** The cubes of a ramp in the box (none held: the stream's own are a frame's), killed; how many. */
    int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp) {
        int n = 0, i = 0;
        while (i < count) {
            double wx = ax + x[i], wy = ay + y[i], wz = az + z[i];
            if (held[i] <= 0F && type[i] == ramp && wx >= x0 && wx <= x1 && wy >= y0 && wy <= y1 && wz >= z0 && wz <= z1) {
                kill(i);
                n++;
                continue;
            }
            i++;
        }
        return n;
    }

    private void kill(int i) {
        int last = --count;
        if (i == last) return;
        x[i] = x[last];
        y[i] = y[last];
        z[i] = z[last];
        vx[i] = vx[last];
        vy[i] = vy[last];
        vz[i] = vz[last];
        age[i] = age[last];
        life[i] = life[last];
        seed[i] = seed[last];
        floor[i] = floor[last];
        rise[i] = rise[last];
        day[i] = day[last];
        held[i] = held[last];
        type[i] = type[last];
        size[i] = size[last];
        stream[i] = stream[last];
        timeScale[i] = timeScale[last];
    }

    /** The demo's alpha at age 0..1: in over the first 5 %, out (squared) over the last 45 %. */
    static float alpha(float t) {
        float in = Math.min(1F, t / 0.05F), out = 1F - Math.max(0F, (t - 0.55F) / 0.45F);
        return ALPHA * in * out * out;
    }

    /** A ramp's colour at age 0..1 into {@code out} (r, g, b). */
    static void colour(int ramp, float t, float[] out) {
        float[][] r = RAMPS[ramp];
        for (int k = 1; k < r.length; k++) {
            if (t > r[k][0]) continue;
            float[] a = r[k - 1], b = r[k];
            float f = (t - a[0]) / (b[0] - a[0]);
            out[0] = a[1] + (b[1] - a[1]) * f;
            out[1] = a[2] + (b[2] - a[2]) * f;
            out[2] = a[3] + (b[3] - a[3]) * f;
            return;
        }
        float[] last = r[r.length - 1];
        out[0] = last[1];
        out[1] = last[2];
        out[2] = last[3];
    }

    static int unit(float v) {
        return v <= 0F ? 0 : v >= 1F ? 255 : (int) (v * 255F + 0.5F);
    }

    /**
     * The living cubes into the frame's two buffers (native order), {@code cx, cy, cz} the camera, {@code fx, fy, fz}
     * the way it looks: glowing cubes to {@code glow} (premultiplied: colour times alpha times the demo's 1.4, its alpha
     * times its day, so in the dark it is added to the frame and by day laid over it), black fire's (colour and alpha,
     * laid over the frame) to {@code dark}. A cube behind the camera is left out, one
     * within {@code near} blocks of the eye fades out. At most {@code glowRoom} and {@code darkRoom} cubes, {@link #STRIDE}
     * bytes each from {@code glowAt} and {@code darkAt}, written through {@code m}. Returns the glowing count in the low
     * 32 bits, the dark in the high.
     */
    long write(Memory m, long glowAt, int glowRoom, long darkAt, int darkRoom, double cx, double cy, double cz, float fx, float fy, float fz, float near) {
        return write(m, 0, count, true, glowAt, glowRoom, darkAt, darkRoom, cx, cy, cz, fx, fy, fz, near);
    }

    /**
     * {@link #write} of the living cubes {@code from} to {@code until} only, and the snapshots with {@code snapsToo}: a
     * part of the frame's, in its order. The whole is the parts one after another, each cut to the room the ones before
     * it left (two threads writing a frame: each part's cubes and snapshots alone touched).
     */
    long write(Memory m, int from, int until, boolean snapsToo, long glowAt, int glowRoom, long darkAt, int darkRoom, double cx, double cy, double cz, float fx, float fy,
            float fz, float near) {
        float ox = (float) (ax - cx), oy = (float) (ay - cy), oz = (float) (az - cz);
        int nGlow = 0, nDark = 0;
        // (straight to the mapped memory: the buffers' own puts cost a third of the frame's fire at 13 000 cubes, and
        // arrays copied in after it a sixth more, lod-perf 12-04)
        float near2 = near * near, last = LUT_N - 1;
        for (int i = from; i < until; i++) {
            float h = held[i];
            // a frame's snapshot drawn (or not, out of sight): gone at the next step
            if (h > 0F && age[i] == 0F) age[i] = Float.MIN_VALUE;
            float px = x[i] + ox, py = y[i] + oy, pz = z[i] + oz;
            // behind the eye (a cube's half diagonal of slack), out of the view's cone
            float dot = px * fx + py * fy + pz * fz, d2 = px * px + py * py + pz * pz;
            if (dot < -0.06F || d2 > 4F && cone2 > 0F && (dot <= 0F || dot * dot < cone2 * d2)) continue;
            int ramp = type[i];
            float[] lut = LUT[ramp];
            float at, fade = 1F;
            if (h == 0F) at = Math.min(1F, age[i] / life[i]);
            else if (h < 0F && rise[i] == 0F) {
                // a lump lying: its colour going from the fuel's to a dull red as it smoulders, out over its last 0.4 s
                at = -h + (0.6F + h) * Math.min(1F, age[i] / life[i]);
                fade = Math.min(1F, (life[i] - age[i]) / 0.4F);
            } else at = Math.abs(h);
            int step = (int) (at * last + 0.5F), k4 = step << 2;
            float a = lut[k4 + 3] * fade;
            boolean plain = fade == 1F;
            if (d2 < near2) {
                a *= Math.max(0F, (float) Math.sqrt(d2) / near * 2F - 1F);
                plain = false;
            }
            if (a <= 0.004F) continue;
            int rgba;
            long to;
            if (ramp == BLACK) {
                if (nDark >= darkRoom) continue;
                rgba = RGB[ramp][step] | unit(a) << 24;
                to = darkAt + (long) nDark++ * STRIDE;
            } else {
                if (nGlow >= glowRoom) continue;
                float d = day[i];
                rgba = plain && d == 0F ? NIGHT[ramp][step] : plain && d == 1F ? DAY[ramp][step] : glow(lut, k4, a, d);
                to = glowAt + (long) nGlow++ * STRIDE;
            }
            // (its size in the lowest bits: a millionth of its distance)
            put(m, to, px, py, pz, size[i] & 255, rgba);
        }
        // the frame's snapshots: held at a colour, never fading but by the eye
        for (int i = 0, n = snapsToo ? snaps : 0; i < n; i++) {
            sseen[i] = 1;
            float px = sx[i] + ox, py = sy[i] + oy, pz = sz[i] + oz;
            float dot = px * fx + py * fy + pz * fz, d2 = px * px + py * py + pz * pz;
            if (dot < -0.06F || d2 > 4F && cone2 > 0F && (dot <= 0F || dot * dot < cone2 * d2)) continue;
            int ramp = stype[i];
            float[] lut = LUT[ramp];
            int step = (int) (sheld[i] * last + 0.5F), k4 = step << 2;
            float a = lut[k4 + 3];
            boolean plain = true;
            if (d2 < near2) {
                a *= Math.max(0F, (float) Math.sqrt(d2) / near * 2F - 1F);
                plain = false;
            }
            if (a <= 0.004F) continue;
            int rgba;
            long to;
            if (ramp == BLACK) {
                if (nDark >= darkRoom) continue;
                rgba = RGB[ramp][step] | unit(a) << 24;
                to = darkAt + (long) nDark++ * STRIDE;
            } else {
                if (nGlow >= glowRoom) continue;
                float d = sday[i];
                rgba = plain && d == 0F ? NIGHT[ramp][step] : plain && d == 1F ? DAY[ramp][step] : glow(lut, k4, a, d);
                to = glowAt + (long) nGlow++ * STRIDE;
            }
            put(m, to, px, py, pz, ssize[i] & 255, rgba);
        }
        return (long) nDark << 32 | nGlow;
    }
}
