package acup.gunfeel.water;

import acup.gunfeel.GameRandom;
import acup.gunfeel.host.WorldView;

/**
 * Client: a bit of water the water's effects make (a drop, water dust, a bubble, its pop at the surface, foam, the gas
 * bubble of a shot or a blast, a blast's flash and bits): where it is, how it moves each tick and how it looks at a
 * frame's time. The version's particle holds one and draws it (26.2: WaterParticle in the particle engine); the
 * sandbox's numbers (notes/water/water-splash.tpl.html, bubble-demo.tpl.html).
 */
public final class WaterBit {
    public enum Kind {
        DROP, MIST, BUBBLE, RISE, POP, FOAM, GAS, FLASH, DEBRIS
    }

    /** seconds a tick */
    public static final double DT = 0.05;
    /** the flow's speed for foam and drifting rings, blocks per second per unit of the flow */
    public static final double FLOW_SPEED = 1.6;
    /** a waterfall's speed, blocks per second */
    public static final double FALL_SPEED = 8;

    /** the bits alive now (the effects' cap) */
    public static int live;
    // bumped by forget(): a bit of an older world does not count down when it goes
    private static int epoch;
    private final int born = epoch;

    /** another world: what is alive is not counted any more */
    public static void forget() {
        epoch++;
        live = 0;
    }

    public final Kind kind;
    /** where it is, where it was a tick ago (the frame draws between them) */
    public double x, y, z, xo, yo, zo;
    /** velocity, blocks per second */
    public double vx, vy, vz;
    public float size0, alpha0, grav, drag;
    /** foam: 0 rides the surface, 1 falls off an edge or along a stream; a drop: 1 makes a little ring where it lands */
    public int mode;
    public double phase;
    /** the gas bubble's numbers, a GAS bit's only (null for the rest: they do not pay for them) */
    public final Gas gas;

    /** the gas bubble: its full radius, the bubbles it breaks into, a blast's (still), where it started, forward (unit or 0) */
    public static final class Gas {
        public double r;
        public int n;
        public boolean still;
        public double originX, originY, originZ, forwardX, forwardY, forwardZ;
    }
    /** ticks lived, ticks it lives */
    public int age, lifetime;
    /** the drawn size (half the size given), the alpha drawn, the colour */
    public float quadSize, alpha, r = 1F, g = 1F, b = 1F;
    /** the sprite's frame, of frames */
    public int frame;
    public final int frames;
    public boolean removed;

    /**
     * {@code own}: the version's particle's own generator, after its constructor drew from it (26.2: SingleQuadParticle's
     * quad size); one draw here, the wobble's phase
     */
    public WaterBit(Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha, int frames,
            GameRandom own) {
        this.kind = kind;
        this.frames = frames;
        this.x = xo = x;
        this.y = yo = y;
        this.z = zo = z;
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.lifetime = Math.max(1, (int) Math.round(life / DT));
        this.size0 = (float) size;
        this.quadSize = (float) size * 0.5F;
        this.alpha0 = alpha;
        this.alpha = alpha;
        this.phase = own.nextDouble() * 6.283;
        this.gas = kind == Kind.GAS ? new Gas() : null;
        live++;
    }

    public void frame(int i) {
        frame = Math.clamp(i, 0, frames - 1);
    }

    public void setColor(float r, float g, float b) {
        this.r = r;
        this.g = g;
        this.b = b;
    }

    /** gone: counted down once, if of this world */
    public void remove() {
        if (!removed && born == epoch) live--;
        removed = true;
    }

    /** drawn among the solid particles (bubbles), else the translucent ones */
    public boolean opaque() {
        return kind == Kind.BUBBLE || kind == Kind.RISE || kind == Kind.POP;
    }

    /** lit by itself (the flash), else by the light where it is */
    public boolean fullBright() {
        return kind == Kind.FLASH;
    }

    /** the size drawn at the frame's time a (0..1 into the tick) */
    public float quadSize(float a) {
        if (kind == Kind.GAS) return (float) Math.max(0, gasRadius((age + a) * DT, gas.r));
        // water dust swells as it goes
        if (kind == Kind.MIST) return quadSize + size0 * 0.35F * (float) DT * 0.5F * (age + a);
        return quadSize;
    }

    /**
     * fading in and out by the frame's time, not once a tick: set on a tick, the water dust's alpha stood at its full value
     * until the first tick and then fell to a fifth of it (the owner's blinking at a shot, 2026-11-06)
     */
    public void fade(float a) {
        float t = age + a, f = 1F - t / lifetime;
        alpha = Math.max(0F, switch (kind) {
            case DROP -> alpha0 * Math.min(1F, f * 5F);
            case MIST -> alpha0 * Math.min(1F, (1 - f) * 6F) * f;
            case FOAM -> alpha0 * Math.min(1F, f * 3F);
            case DEBRIS -> Math.min(1F, (lifetime - t) * (float) DT * 2F) * alpha0;
            case FLASH -> (float) (alpha0 * (1 - t * DT / 0.05));
            default -> alpha;
        });
    }

    /** not drawn at the frame's time a: the gas bubble once it broke up */
    public boolean hidden(float a) {
        return kind == Kind.GAS && gasRadius((age + a) * DT, gas.r) <= 0;
    }

    /** the gas bubble's radius at t seconds (ticks 0-2 it grows to R, tick 3 shrinks to 0.4R, tick 4 bounces to 0.7R; then it breaks up: -1) */
    public static double gasRadius(double t, double r) {
        double tk = t * 20;
        if (tk < 2) return r * (1 - Math.pow(1 - tk / 2, 2));
        if (tk < 3) return r * (1 - 0.6 * (tk - 2));
        if (tk < 4) return r * (0.4 + 0.3 * (tk - 3));
        return -1;
    }

    private void moveBy(double dx, double dy, double dz) {
        x += dx;
        y += dy;
        z += dz;
    }

    private static boolean solidAt(WaterView w, double px, double py, double pz) {
        return w.blocksMotion((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz));
    }

    /**
     * A tick: moved, aged, gone ({@link #removed}) when its life is out or it lands. {@code own}: the particle's generator,
     * {@code fx}: the effects' (26.2: ThreadLocalRandom, as WaterFx.rnd).
     */
    public void tick(WorldView world, WaterView w, WaterFxSink sink, GameRandom own, GameRandom fx) {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        float f = 1F - (float) age / lifetime;
        switch (kind) {
            case DROP -> drop(world, w, sink, own);
            case MIST -> mist(f);
            case BUBBLE, RISE -> bubble(w, sink);
            case POP -> {
                // its water gone (drained, flowed away): gone with it
                if (!w.top((int) Math.floor(x), (int) Math.floor(z), y + 0.4, 3)) {
                    remove();
                    return;
                }
                frame(Math.min(4, age * 5 / Math.max(1, lifetime)));
            }
            case FOAM -> foam(world, w, own);
            case GAS -> gas(sink, own, fx);
            case FLASH -> {
            }
            case DEBRIS -> {
                vy -= 1.2 * DT;
                vx *= 1 - DT;
                vz *= 1 - DT;
                moveBy(vx * DT, vy * DT, vz * DT);
                if (solidAt(w, x, y, z)) remove();
            }
        }
    }

    private void drop(WorldView world, WaterView w, WaterFxSink sink, GameRandom own) {
        double df = Math.max(0, 1 - drag * DT);
        vx *= df;
        vy *= df;
        vz *= df;
        vy -= grav * DT;
        moveBy(vx * DT, vy * DT, vz * DT);
        if (y < world.minY() - 1 || solidAt(w, x, y, z)) {
            remove();
            return;
        }
        if (vy < 0 && nearWater(w)) {
            WaterView.Surface s = w.surface(x, y + 0.3, z);
            if (s != null && y <= s.y()) {
                if (mode == 1 && own.nextFloat() < 0.25F) sink.ring(x, s.y(), z, 0, 0.9, 0.1, 0.5, 0.5F, !s.still());
                remove();
            }
        }
    }

    // the cell or the one under it has water: only then a surface can be near
    private boolean nearWater(WaterView w) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        return w.wet(bx, by, bz) || w.wet(bx, by - 1, bz);
    }

    private void mist(float f) {
        double df = Math.max(0, 1 - drag * DT);
        vx *= df;
        vy *= df;
        vz *= df;
        vy += 0.25 * DT;
        moveBy(vx * DT, vy * DT, vz * DT);
        frame(Math.clamp(7 - (int) Math.floor(8 * (1 - f)), 0, 7));
    }

    // bubbles under water: RISE (the muzzle's and a blast's, the trail) eases to 1.6 blocks per second and wobbles;
    // BUBBLE (a splash's) rises at its own speed and drifts with the flow. Both pop at the surface.
    private void bubble(WaterView w, WaterFxSink sink) {
        if (kind == Kind.RISE) {
            vx *= Math.max(0, 1 - 2.5 * DT);
            vz *= Math.max(0, 1 - 2.5 * DT);
            vy += (1.6 - vy) * Math.min(1, DT * 2.2);
            phase += DT * 9;
            moveBy(vx * DT + Math.sin(phase) * 0.18 * DT, vy * DT, vz * DT + Math.cos(phase * 0.8) * 0.12 * DT);
        } else {
            phase += DT * 9;
            moveBy(vx * DT + Math.sin(phase) * 0.004, vy * DT, vz * DT);
        }
        int px = (int) Math.floor(x), py = (int) Math.floor(y), pz = (int) Math.floor(z);
        if (!w.wet(px, py, pz)) {
            // came up through the top of its cell: pops where the water ends
            // the cell's y plus the liquid's height in float, as the game's int + float
            if (w.wet(px, py - 1, pz) && !w.falling(px, py - 1, pz)) pop(sink, (py - 1) + w.fluidHeight(px, py - 1, pz));
            else remove();
            return;
        }
        if (w.falling(px, py, pz)) return;
        if (w.wet(px, py + 1, pz)) return;
        double top = py + w.fluidHeight(px, py, pz);
        if (y >= top - 0.05) pop(sink, top);
    }

    private void pop(WaterFxSink sink, double top) {
        sink.bit(Kind.POP, x, top + 0.03, z, 0, 0, 0, 0.25, kind == Kind.RISE ? size0 * 1.6 : 0.22, 0.95F);
        remove();
    }

    private void foam(WorldView world, WaterView w, GameRandom own) {
        if (mode == 0) {
            WaterView.Surface s = w.surface(x, y + 0.4, z);
            if (s == null) {
                remove();
                return;
            }
            double tx = s.fx() * FLOW_SPEED, tz = s.fz() * FLOW_SPEED, kk = Math.min(1, DT * (s.still() ? 0.8 : 3));
            vx += (tx - vx) * kk;
            vz += (tz - vz) * kk;
            double nx = x + vx * DT, nz = z + vz * DT;
            WaterView.Surface s2 = w.surface(nx, y + 0.4, nz);
            if (s2 != null && s2.y() > y - 0.35) {
                x = nx;
                z = nz;
                y = s2.y() + 0.02;
            } else {
                // off the edge: down along the stream, onto the water below
                double ox = Math.floor(x), oz = Math.floor(z);
                x = Math.clamp(nx, ox - 0.04, ox + 1.04);
                z = Math.clamp(nz, oz - 0.04, oz + 1.04);
                vx *= 0.15;
                vz *= 0.15;
                vy = 0;
                mode = 1;
            }
        } else {
            vy = Math.max(vy - 22 * DT, -FALL_SPEED);
            moveBy(vx * DT, vy * DT, vz * DT);
            if (y < world.minY() || solidAt(w, x, y, z)) {
                remove();
                return;
            }
            WaterView.Surface s = w.surface(x, y + 0.3, z);
            if (s != null && y <= s.y() + 0.02) {
                mode = 0;
                y = s.y() + 0.02;
                double a = own.nextDouble() * 6.283;
                vx = Math.cos(a) * 0.4;
                vz = Math.sin(a) * 0.4;
            } else if (s == null && !w.wet((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
                    && !w.wet((int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z)) && !nearStream(w)) {
                // fell off into the air away from any stream: foam does not hang there
                remove();
            }
        }
    }

    // a falling stream next to it (foam sticks to the stream and falls with it)
    private boolean nearStream(WaterView w) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (w.wet(bx + dx, by, bz + dz)) return true;
        return false;
    }

    // the gas bubble's centre at tk ticks: ahead of its origin by 0.85 of its radius (over it by 0.6 for a blast), rising
    // slowly; into c (x, y, z)
    private void gasCentre(double tk, double[] c) {
        Gas g = gas;
        boolean still = g.still;
        double r = Math.max(0, gasRadius(Math.min(tk, 3.999) * DT, g.r));
        // as Vec3: origin + (still ? 0 : forward × 0.85r), then + (0, rise, 0)
        double k = r * 0.85;
        c[0] = g.originX + (still ? 0.0 : g.forwardX * k) + 0.0;
        c[1] = g.originY + (still ? 0.0 : g.forwardY * k) + (tk * DT * 0.4 + (still ? r * 0.6 : 0));
        c[2] = g.originZ + (still ? 0.0 : g.forwardZ * k) + 0.0;
    }

    private static final double[] C = new double[3];

    /**
     * drawn between this tick's centre and the next one's, as its size is drawn at the frame's time: set to this tick's
     * centre, it lagged a tick behind the size and stood still at its origin while it swelled to full
     */
    public void placeGas() {
        gasCentre(age, C);
        xo = C[0];
        yo = C[1];
        zo = C[2];
        gasCentre(age + 1, C);
        x = C[0];
        y = C[1];
        z = C[2];
    }

    private void gas(WaterFxSink sink, GameRandom own, GameRandom fx) {
        Gas g = gas;
        if (gasRadius(age * DT, g.r) > 0) {
            placeGas();
            return;
        }
        // breaks up into bubbles that rise and pop
        double big = g.r * 0.7;
        int n = sink.scaled(g.n);
        if (!g.still) n = WaterSplash.share(n); // a shot's; a blast's cloud is the same at every quality step
        for (int j = 0; j < n; j++) {
            double dx = own.nextDouble() * 2 - 1, dy = own.nextDouble() * 2 - 1, dz = own.nextDouble() * 2 - 1;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l < 1e-6) continue;
            dx /= l;
            dy /= l;
            dz /= l;
            double rr = own.nextDouble() * big;
            sink.bit(Kind.RISE, x + dx * rr, y + dy * rr, z + dz * rr, dx * rnd(fx, 0.3, 1.2), dy * rnd(fx, 0.3, 1.2) + 0.3, dz * rnd(fx, 0.3, 1.2), 12,
                    rnd(fx, 0.07, 0.16) * (0.7 + g.r), 1F);
        }
        remove();
    }

    /** a + a draw of [0, 1) × (b - a), as WaterFx.rnd */
    public static double rnd(GameRandom r, double a, double b) {
        return a + r.nextDouble() * (b - a);
    }
}
