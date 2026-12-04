package acup.gunfeel.fire;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.gunfeel.GunFeel;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.smoke.client.SmokeRender;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * NTM's fire drawn as glowing cubes (the owner's pick 11-19: notes/owner-web/voxel-fire.html, look 2), only the look:
 * NTM's damage and burning are its own.
 * <ul>
 * <li>NTM's lingering fires (napalm, phosphorus, the flamethrower's): they make no flame particles on the client
 * (MixinFireLinger); each lays fuel on the ground under its square ({@link FireFuel}) and the fuel burns as cubes.
 * <li>NTM's burning on living things (fire, phosphorus, balefire, black fire) and vanilla's fire on entities: the
 * server's flame particles inside a mob are not drawn (MixinFireFlame), nor vanilla's fire (MixinEntityFireLook); the
 * body burns with cubes off its model's parts (FireBody), its hitbox's sides and top when its pose is not known.
 * <li>Napalm and balefire stuck on a body (StickyFuel) burn where they hit, on that part of its model.
 * <li>The flamethrowers' stream on NTM's flame bullets ({@link FireStream}): its core where the bullets fly, tongues
 * off it, drops, fuel stuck on walls; NTM's flame particles off them not drawn.
 * </ul>
 * The cubes ({@link FireCubes}) move on the CPU as the demo moves them and are drawn in one instanced draw, adding their
 * light to the frame with no sorting and no depth written, after the opaque and the translucent features (mobs, the
 * opaque particles) and before everything laid over the frame later: translucent terrain, Flywheel's order-independent
 * transparency (NTM's explosions' clouds, translucent instances, its translucent terrain), the translucent particles,
 * the weather and the smoke (SmokeRender's, AfterWeather). So an explosion's smoke and flash before a fire are laid
 * over it and it shows through them (drawn after them it was hidden whole behind any in front, by the depth they and
 * the OIT's composite write: the owner 11-19); a smoke cloud in front covers it as it covers NTM's flames. What is laid
 * over the frame later is laid over the fire behind it too (glass, water, a cloud), as "Fabulous!"'s vanilla
 * transparency chain lays it.
 * The fires light the world ({@link FireLight}): through LambDynamicLights when it is there, else our own block light
 * ({@link FireBlockLight}). With an Iris shader pack on, NTM's own look (our cubes are not the pack's).
 */
public final class VoxelFire {
    /** {@code new} this, {@code ntm} NTM's own, {@code off} none at all (the stand's frame with no fire). */
    public static volatile String look = System.getProperty("ntmgunfeel.fireLook", "new");
    /**
     * {@code auto} on the GPU when it can (FireGpuLight), else LambDynamicLights when it is there, else our own block
     * light; {@code gpu}; {@code ldl}; {@code own}; {@code none}.
     */
    public static volatile String light = System.getProperty("ntmgunfeel.fireLight", "auto");
    /** The stand's hidden frames: nothing drawn, everything still moving. */
    public static volatile boolean skip;

    /** NTM's look taken away: ours drawn, or none (the stand's X); never with a shader pack. */
    public static boolean replacing() {
        return Feature.NTM_FIRE.on() && !"ntm".equals(look) && !SmokeRender.irisPack();
    }

    static boolean drawing() {
        return replacing() && "new".equals(look);
    }

    /** The stand: LambDynamicLights' light changes made so far. */
    public static int ldlChanges() {
        return FireLdl.changes;
    }

    /** The stand: the blocks the fires' LDL lights light otherwise than at the last call (FireLdl.fieldChanges). */
    public static int lightFieldChanges(int x0, int z0, int x1, int z1, int y) {
        return FireLdl.fieldChanges(x0, z0, x1, z1, y);
    }

    /** The stand: the fires' lights' grid (FireLight.grid). */
    public static int lightGrid() {
        return FireLight.grid();
    }

    /** Ours drawn (MixinFireLinger hands over the lingering fires only then). */
    public static boolean drawingCubes() {
        return drawing();
    }

    /** No fire at all (the stand's frame with none): every NTM flame particle hidden. */
    public static boolean hideAll() {
        return "off".equals(look);
    }

    /** The fires' light on the GPU (FireGpuLight): the world's shaders took it. */
    static boolean gpuLight() {
        return drawing() && ("gpu".equals(light) || "auto".equals(light)) && FireGpuLight.on();
    }

    static boolean ldlLight() {
        return drawing() && ("ldl".equals(light) || "auto".equals(light) && !FireGpuLight.on() && FireLdl.available());
    }

    /** Without LambDynamicLights: our own block light (FireBlockLight). */
    static boolean ownLight() {
        return drawing() && ("own".equals(light) || "auto".equals(light) && !FireGpuLight.on() && !FireLdl.available());
    }

    /** The stand: sections our light marked to be built again; rebuilds Sodium was asked for (everyone's). */
    public static long lightMarks() {
        return FireBlockLight.marked;
    }

    public static long rebuilds() {
        return FireBlockLight.rebuilds;
    }

    /** Cubes at most: the demo's puddle is some 2000, a 6x6 phosphorus fire some 12000. */
    static final int MAX_CUBES = 65536, MAX_DARK = 8192;
    /** Cubes a second off a burning mob the size of the demo's (0.6 x 1.8: its sides and top 4.68 square blocks). */
    static final float MOB_CUBES = 1800F, MOB_AREA = 4.68F;
    /** Ticks a mob burns on after NTM's last flame in it (the server sends one a tick). */
    static final int MOB_TICKS = 10;

    /** The cubes: born here, moved and handed to the frame behind FireCubeSim (on the CPU now), drawn by FireDraw. */
    static final FireCubeSim SIM = new CpuCubes(MAX_CUBES, MAX_DARK);
    static final FireFuel FUEL = new FireFuel();
    static final Rng RNG = new Rng(0x5EEDL);
    /** The burning ground's own (ground() runs on the cubes' thread, while RNG is the render thread's). */
    private static final Rng GROUND_RNG = new Rng(0x6A0DL);
    /** The stream's (FireStreamClient's, FireStreamDrops', FireMuzzleLook's: on the cubes' thread too). */
    static final Rng STREAM_RNG = new Rng(0x57AEL);
    // the frame's stream begun on the cubes' thread (frameStart): not run again after the world is drawn
    private static boolean streamBegun;

    /** The fire's clock: seconds on screen, stopped while the game is paused. */
    static float clock;
    private static long lastNs;

    // the stand's numbers, last frame
    public static int cubesLast, cellsLast, lightsLast, mobsLast;
    /** The stand: bodies burning this frame on their model's parts (the rest on their hitbox). */
    public static int modelLast;
    public static long buildNs;
    /** The stand's: the frames' build lately (ms, a running mean over about ten). */
    public static float buildMsAvg;

    /** Inside FlameCreator.composeEffectClient (the flame is the client's own: the flamethrower's bullets). */
    public static int composing;
    /** Inside a flame bullet's client tick (MixinFireBullet): its flame is the stream's, FireStream's while ours is drawn. */
    public static int streaming;

    /** A client tick of NTM's bullet (MixinFireBullet): true if it is a flamethrower's (FireStream knows it then). */
    public static boolean bulletTick(com.hbm.entity.projectile.EntityBulletBaseMK4 b) {
        return replacing() && FireStream.tick(b);
    }

    /** The stand's: the Daybreaker's fireballs' cubes (FireStream's), cubes born by ramp, the burning ground by ramp. */
    public static long ballCubes;

    public static long[] spawnedByRamp() {
        return CpuCubes.BORN.clone();
    }

    public static String fuelReport() {
        SIM.sync();
        int[] cells = new int[8];
        double[] fuel = new double[8];
        for (int i = 0; i < FUEL.count; i++) {
            cells[FUEL.ramp[i] & 7]++;
            fuel[FUEL.ramp[i] & 7] += FUEL.fuel[i];
        }
        StringBuilder b = new StringBuilder("cells");
        for (int r = 0; r < 5; r++) b.append(String.format(java.util.Locale.ROOT, " %d:%d/%.0f", r, cells[r], fuel[r]));
        return b.toString();
    }

    /** The stand: independent stream drops drawn last frame. */
    public static int streamShots() {
        return FireStream.shotsLast;
    }

    /** The stand's player fires even when its camera is detached. */
    public static void standStream(boolean firing, com.hbm.items.weapon.sedna.BulletConfig config, Vec3 muzzle) {
        if (!acup.gunfeel.ParticleStandHooks.ON) return;
        FireStreamClient.standFiring = firing;
        FireStreamClient.standConfig = config;
        FireStreamClient.standMuzzle = muzzle;
    }

    /** The stand's demo scenes move their bullets to the demo's muzzle: the stream joins them there, not at NTM's start. */
    public static void standBulletsAtMuzzle(boolean at) {
        if (acup.gunfeel.ParticleStandHooks.ON) FireStreamClient.standBulletsAtMuzzle = at;
    }

    /** The stand makes its stream scenes' bullets itself, at this offset (EntityBulletBaseMK4's: aside, up, on). */
    public static void standBulletOffset(Vec3 offset) {
        if (acup.gunfeel.ParticleStandHooks.ON) FireStreamClient.standOffset = offset;
    }

    /**
     * The stand's: the lingering fires drawn, each where it is (y over {@code y0}), at a wall or not, its cells, the lowest
     * and highest ground of them and how burnt up it is.
     */
    public static String puddleReport(double y0) {
        StringBuilder b = new StringBuilder();
        for (Puddle p : PUDDLES.values()) {
            if (p.ramp < 0) continue;
            double lo = 1e9, hi = -1e9;
            for (int k = 0; k < p.n; k++) {
                lo = Math.min(lo, p.ky[k]);
                hi = Math.max(hi, p.ky[k]);
            }
            b.append(String.format(java.util.Locale.ROOT, " (%.2f %.2f %.2f %s n %d ground %.3f..%.3f str %.2f)", p.x, p.y - y0, p.z,
                    p.wall ? "wall" + (p.nx != 0 ? (p.nx > 0 ? "+x" : "-x") : p.nz > 0 ? "+z" : "-z") : "floor" + probes(p), p.n, lo - y0, hi - y0, p.strength));
        }
        return b.toString();
    }

    // the stand's: NTM's flame particles let be drawn in the new look (MixinFireFlame)
    static int ntmFlames;

    /** The stand's: NTM's flame particle born and drawn in the new look (MixinFireFlame). */
    public static void ntmFlameShown() {
        if (drawing()) ntmFlames++;
    }

    /** The stand's: NTM's flame particles drawn in the new look since last asked. */
    public static int ntmFlamesShown() {
        int n = ntmFlames;
        ntmFlames = 0;
        return n;
    }

    /** The stand's: the stream's core side to side since last asked (FireStream.wobbleReport). */
    public static String streamWobble() {
        return FireStream.wobbleReport();
    }

    /** The stand's: the streams' ends against the server's hits, by the bullet (FireStream.hitsReport). */
    public static String streamHits(long now) {
        return FireStream.hitsReport(now);
    }

    /** The stand's: where the streams ended since last asked (FireStream.ends). */
    public static String streamEnds() {
        return FireStream.ends();
    }

    public static int streamSpots() {
        return FireStream.spotsLast;
    }

    private VoxelFire() {
    }

    // ---------------------------------------------------------------- NTM's flames burning on mobs

    private static final class Burn {
        // the game time each ramp was last seen in it (NTM's burning)
        final long[] seen = {Long.MIN_VALUE / 2, Long.MIN_VALUE / 2, Long.MIN_VALUE / 2};
        // vanilla's fire on it last seen (it burns as NTM's fire does)
        long vanilla = Long.MIN_VALUE / 2;
        float carry;
        // it died burning: its fire left where it lies; the entry kept (and not drawn) till the body goes, so that its
        // death's frames (vanilla's fire still on it) leave no more
        boolean died;
        // in the view last frame (inView): coming into it, its fire's cubes as they are by now
        boolean inView = true;
    }

    private static final Int2ObjectOpenHashMap<Burn> BURNING = new Int2ObjectOpenHashMap<>();

    /** NTM's flame particle type to a ramp: 1 balefire, 4 black fire, the rest NTM's fire. */
    static int ramp(int ntmType) {
        return ntmType == 1 ? FireCubes.BALEFIRE : ntmType == 4 ? FireCubes.BLACK : FireCubes.FIRE;
    }

    /**
     * A flame particle the server sent (NTM's burning puts one a tick into a burning mob, at a random point of its
     * box where the server has it): if it is in a living thing, that thing burns with cubes and the particle is not to
     * be drawn (true). The thing's box here and where the server has it now (its client copy goes there over a few
     * ticks: a running, falling or thrown one is a block and more behind, and NTM's flames off it were drawn, the owner
     * 11-19).
     */
    private static final double FLAME_LEAD = 6;

    public static boolean serverFlame(ClientLevel level, double x, double y, double z, int ntmType) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE, m = 0.4;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(x - 4, y - 4, z - 4, x + 4, y + 4, z + 4))) {
            AABB b = e.getBoundingBox();
            var lerp = e.getInterpolation();
            if (lerp != null && lerp.hasActiveInterpolation()) {
                Vec3 to = lerp.position();
                b = b.minmax(b.move(to.x - e.getX(), to.y - e.getY(), to.z - e.getZ()));
            }
            // and a tick on (the flame is sent in the server's tick of it, its new place after that tick)
            b = b.expandTowards(e.getDeltaMovement());
            // and on the way it went here the last tick, so many ticks: the server's copy is ahead of where this one
            // goes to as well (its places are sent some ticks apart: the stand's running husk's flames were up to 1.1
            // blocks past that)
            double vx = e.getX() - e.xo, vy = e.getY() - e.yo, vz = e.getZ() - e.zo;
            b = b.minmax(b.move(vx * FLAME_LEAD, vy * FLAME_LEAD, vz * FLAME_LEAD));
            // compared by hand (the prototype found AABB.inflate().contains() saying no inside the box in the stand's client)
            if (!(x > b.minX - m && x < b.maxX + m && y > b.minY - m && y < b.maxY + m && z > b.minZ - m && z < b.maxZ + m)) continue;
            double dx = e.getX() - x, dz = e.getZ() - z, d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best == null) return false;
        Burn b = BURNING.get(best.getId());
        if (b == null) BURNING.put(best.getId(), b = new Burn());
        b.seen[ramp(ntmType)] = level.getGameTime();
        return true;
    }

    /**
     * Vanilla's fire on an entity about to be drawn (MixinEntityFireLook): it burns with cubes instead; true when
     * vanilla's is then not to be drawn.
     */
    public static boolean vanillaBurning(Entity e) {
        if (!replacing() || !(e.level() instanceof ClientLevel level)) return false;
        // the stand's frame with no fire: none
        if (!drawing()) return hideAll();
        Burn b = BURNING.get(e.getId());
        if (b == null) BURNING.put(e.getId(), b = new Burn());
        b.vanilla = level.getGameTime();
        return true;
    }

    private static final boolean[] on = new boolean[3];

    // ---------------------------------------------------------------- lumps of burning fuel stuck on bodies (StickyFuel)

    /** Cubes a second off a lump: a sixth of the demo's burning mob. */
    static final float LUMP_CUBES = MOB_CUBES / 6F;
    /** A body with lumps on it burns all over at this much of its rate (the fire is where the lumps are). */
    static final float LUMPED_BODY = 0.3F;

    private static final class Lumps {
        // per lump (L floats): x, y, z in the body's frame (StickyFuel's), its ramp, its part (an index in parts, -1
        // none), which of the parts so named, its place along the part's edges
        static final int L = 9;
        float[] at = new float[0];
        String[] parts = new String[0];
        int n;
        float carry;
    }

    /** The stand: lumps on a body the client knows of ({@code onParts}: of them those on a part of its model). */
    public static int lumps(int entity, boolean onParts) {
        Lumps l = STUCK.get(entity);
        if (l == null) return 0;
        if (!onParts) return l.n;
        int k = 0;
        for (int i = 0; i < l.n; i++) if (l.at[i * Lumps.L + 4] >= 0) k++;
        return k;
    }

    // ---------------------------------------------------------------- bodies as drawn (FireBody)

    private static final Int2ObjectOpenHashMap<Object> BODIES = new Int2ObjectOpenHashMap<>();
    private static final Object NO_BODY = new Object();
    private static final double[] PT = new double[6], MID = new double[3];

    // a body's parts this frame (once for its burning and its lumps); null: its hitbox
    private static FireBody body(LivingEntity e) {
        Object b = BODIES.get(e.getId());
        if (b == null) {
            FireBody fb = FireBody.of(e);
            BODIES.put(e.getId(), b = fb == null ? NO_BODY : fb);
        }
        return b == NO_BODY ? null : (FireBody) b;
    }

    private static final Int2ObjectOpenHashMap<Lumps> STUCK = new Int2ObjectOpenHashMap<>();

    /** The server told the lumps on a body now (StickyFuelPayload); none: it has none left. */
    public static void stuck(StickyFuelPayload p) {
        // with a shader pack no lumps are drawn and lumps() never drops the bodies gone: none kept
        if (SmokeRender.irisPack()) return;
        int w = StickyFuelPayload.BYTES, n = p.lumps().length / w;
        if (n == 0) {
            STUCK.remove(p.entity());
            return;
        }
        Lumps l = STUCK.get(p.entity());
        if (l == null) STUCK.put(p.entity(), l = new Lumps());
        l.at = new float[n * Lumps.L];
        l.parts = p.parts().toArray(String[]::new);
        l.n = n;
        byte[] b = p.lumps();
        for (int i = 0; i < n; i++) {
            int o = i * w, j = i * Lumps.L;
            l.at[j] = b[o] / 127F;
            l.at[j + 1] = (b[o + 1] + 128) / 255F;
            l.at[j + 2] = b[o + 2] / 127F;
            l.at[j + 3] = b[o + 3] == StickyFuel.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE;
            l.at[j + 4] = b[o + 4] >= 0 && b[o + 4] < l.parts.length ? b[o + 4] : -1;
            l.at[j + 5] = b[o + 5];
            for (int k = 0; k < 3; k++) l.at[j + 6 + k] = (b[o + 6 + k] & 0xFF) / 255F;
        }
    }

    // each lump a small fire of its own on the body: cubes off it outwards and up; on the model's part it hit when the
    // body's pose is known (it goes with that arm or leg), else on the body's frame
    private static void lumps(ClientLevel level, float dt, float partial) {
        if (dt <= 0F) return;
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        for (var it = STUCK.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var en = it.next();
            Lumps l = en.getValue();
            if (!(level.getEntity(en.getIntKey()) instanceof LivingEntity e) || !e.isAlive()) {
                it.remove();
                continue;
            }
            if (firstPerson && e == mc.getCameraEntity()) continue;
            Vec3 p = e.getPosition(partial);
            float yaw = net.minecraft.util.Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), w = e.getBbWidth(), h = e.getBbHeight();
            if (!inView(p.x, p.y + h * 0.5, p.z, Math.max(w, h))) continue;
            float day = sky(level, p.x, p.y + h * 0.9, p.z) * daylight;
            // (the LOD: far off bigger and fewer, FireLod)
            float lod = FireLod.size(FireLod.LUMP, p.x, p.y + h * 0.5, p.z);
            l.carry += LUMP_CUBES * l.n * dt * density() / (lod * lod);
            int k = (int) l.carry;
            l.carry -= k;
            FireBody body = drawing() ? body(e) : null;
            // the lumps of fuel themselves, seen under their flames (the owner 11-19)
            for (int i = 0; i < l.n; i++) {
                int j = i * Lumps.L, part = body != null && l.at[j + 4] >= 0 ? body.find(l.parts[(int) l.at[j + 4]], (int) l.at[j + 5]) : -1;
                if (part >= 0) body.at(part, l.at[j + 6], l.at[j + 7], l.at[j + 8], PT);
                else {
                    Vec3 at = StickyFuel.world(l.at[j], l.at[j + 1], l.at[j + 2], p.x, p.y, p.z, yaw, w, h);
                    PT[0] = at.x;
                    PT[1] = at.y;
                    PT[2] = at.z;
                }
                // (far off one in lod² kept, bigger, the rest shrunk away each at its distance)
                float held = FireLod.held(lod, FireMuzzleLook.hash(en.getIntKey(), i, 7));
                if (held > 0F) FireLod.sized(SIM.spawn(PT[0], PT[1], PT[2], 0F, 0F, 0F, 1F, p.y, (int) l.at[j + 3], 0F, 0F, day, LUMP_HELD), held);
            }
            for (int i = 0; i < k; i++) {
                int j = RNG.nextInt(l.n) * Lumps.L, part = -1;
                if (body != null && l.at[j + 4] >= 0) part = body.find(l.parts[(int) l.at[j + 4]], (int) l.at[j + 5]);
                double ax, ay, az, cx, cz;
                float up = 0F;
                if (part >= 0) {
                    body.at(part, l.at[j + 6], l.at[j + 7], l.at[j + 8], PT);
                    body.centre(part, MID);
                    ax = PT[0];
                    ay = PT[1];
                    az = PT[2];
                    cx = MID[0];
                    cz = MID[2];
                    // out from the part's middle (up off its top)
                    double oy = ay - MID[1], ox = ax - cx, oz = az - cz, len = Math.sqrt(ox * ox + oy * oy + oz * oz);
                    if (len > 1e-3) up = (float) (oy / len) * 0.3F;
                } else {
                    Vec3 at = StickyFuel.world(l.at[j], l.at[j + 1], l.at[j + 2], p.x, p.y, p.z, yaw, w, h);
                    ax = at.x;
                    ay = at.y;
                    az = at.z;
                    cx = p.x;
                    cz = p.z;
                }
                // out from the body's (the part's) axis
                double ox = ax - cx, oz = az - cz, r = Math.sqrt(ox * ox + oz * oz);
                float nx = r > 1e-3 ? (float) (ox / r) : 0F, nz = r > 1e-3 ? (float) (oz / r) : 0F;
                FireLod.sized(SIM.spawn(ax + RNG.range(-0.05F, 0.05F), ay + RNG.range(-0.05F, 0.05F), az + RNG.range(-0.05F, 0.05F), nx * 0.3F,
                        RNG.range(0.5F, 1.0F) + Math.max(0F, up), nz * 0.3F, RNG.range(0.35F, 0.8F), p.y, (int) l.at[j + 3], RNG.next() * 100F, 1F, day), lod);
            }
        }
    }

    // the demo's burning mob: evenly over its model's outer skin when its pose is known (FireBody.even), else off its
    // hitbox's four sides and top; outwards and up
    private static void mobs(ClientLevel level, float dt, float partial) {
        long now = level.getGameTime();
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        mobsLast = 0;
        modelLast = 0;
        for (var it = BURNING.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var en = it.next();
            Burn b = en.getValue();
            Entity e = level.getEntity(en.getIntKey());
            // vanilla's fire burns as NTM's fire
            int active = 0;
            for (int t = 0; t < 3; t++) on[t] = now - b.seen[t] <= MOB_TICKS;
            on[FireCubes.FIRE] |= now - b.vanilla <= MOB_TICKS;
            for (boolean o : on) if (o) active++;
            if (e == null || !e.isAlive() || active == 0) {
                // a body that died burning: its fire burns down where it lies a second or two (the owner 11-19)
                if (e instanceof LivingEntity le && !le.isAlive() && active > 0 && !b.died && drawing() && !(firstPerson && e == mc.getCameraEntity())) {
                    int r = on[FireCubes.FIRE] ? FireCubes.FIRE : on[FireCubes.BALEFIRE] ? FireCubes.BALEFIRE : FireCubes.BLACK;
                    Corpse c = new Corpse();
                    Vec3 p = e.getPosition(partial);
                    c.x = p.x;
                    c.y = p.y;
                    c.z = p.z;
                    c.w = e.getBbWidth();
                    c.h = e.getBbHeight();
                    c.ramp = r;
                    c.life = RNG.range(1F, 2F);
                    CORPSES.add(c);
                    impact(c.x, c.y, c.z);
                    b.died = true;
                }
                if (!b.died || e == null) it.remove();
                continue;
            }
            mobsLast++;
            Vec3 p = e.getPosition(partial);
            float w = e.getBbWidth(), h = e.getBbHeight();
            if (firstPerson && e == mc.getCameraEntity()) continue;
            float day = sky(level, p.x, p.y + h * 0.9, p.z) * daylight;
            // vanilla's fire on an entity lights through ours too (the owner's LambDynamicLights does not light it: stand 11-19)
            FireLight.candidate(p.x, p.y + h * 0.6, p.z, 1.5, on[FireCubes.FIRE] || !on[FireCubes.BALEFIRE] ? FireCubes.FIRE : FireCubes.BALEFIRE);
            // out of the view and its margin no cubes; back in it, those a second's fire would have now (aged)
            if (!inView(p.x, p.y + h * 0.5, p.z, Math.max(w, h))) {
                b.inView = false;
                continue;
            }
            double ex = p.x - viewX, ey = p.y + h * 0.5 - viewY, ez = p.z - viewZ;
            float size = FireLod.size(FireLod.BODY, ex * ex + ey * ey + ez * ez);
            float area = 4F * w * h + w * w, rate = MOB_CUBES * Math.min(4F, area / MOB_AREA) * density() * (STUCK.containsKey(en.getIntKey()) ? LUMPED_BODY : 1F)
                    / (size * size);
            b.carry += rate * dt;
            int k = (int) b.carry, aged = 0;
            b.carry -= k;
            if (!b.inView && warmLeft > 0) {
                aged = Math.min(warmLeft, (int) (rate * MOB_LIFE));
                warmLeft -= aged;
            }
            b.inView = true;
            float half = w * 0.5F;
            FireBody body = k + aged > 0 && e instanceof LivingEntity le ? body(le) : null;
            if (body != null) modelLast++;
            for (int i = 0; i < k + aged; i++) {
                float life = RNG.range(0.35F, 0.8F), age = i >= k ? RNG.next() * life : -1F;
                // a ramp among those burning in it
                int r = 0, pick = RNG.nextInt(active);
                for (int t = 0; t < 3; t++) if (on[t] && pick-- == 0) r = t;
                if (body != null) {
                    // evenly over its outer skin (FireBody.even), by its faces' area its first frame
                    if (!body.even(e.getId(), now, RNG, PT)) body.sample(RNG.next(), RNG.next(), RNG.next(), PT);
                    // as the demo's off its sides: out across the face a fifth of a block a second, along it as much
                    float sx = (float) PT[3] * 0.2F + RNG.range(-0.1F, 0.1F), sz = (float) PT[5] * 0.2F + RNG.range(-0.1F, 0.1F);
                    cube(PT[0] + PT[3] * 0.02, PT[1] + PT[4] * 0.02, PT[2] + PT[5] * 0.02, sx, RNG.range(0.5F, 1.0F) + (float) Math.max(0, PT[4]) * 0.2F, sz, life,
                            p.y, r, day, age, size);
                    if (acup.gunfeel.ParticleStandHooks.ON) standCube(e, true, p, PT[0], PT[1], PT[2]);
                    continue;
                }
                int face = RNG.nextInt(5);
                float u = RNG.range(-half, half), yy = RNG.range(0.05F, h);
                float px, py = yy, pz;
                switch (face) {
                    case 0 -> {
                        px = half;
                        pz = u;
                    }
                    case 1 -> {
                        px = -half;
                        pz = u;
                    }
                    case 2 -> {
                        px = u;
                        pz = half;
                    }
                    case 3 -> {
                        px = u;
                        pz = -half;
                    }
                    default -> {
                        px = u;
                        py = h;
                        pz = RNG.range(-half, half);
                    }
                }
                cube(p.x + px, p.y + py, p.z + pz, px * 0.6F, RNG.range(0.5F, 1.0F), pz * 0.6F, life, p.y, r, day, age, size);
                if (acup.gunfeel.ParticleStandHooks.ON) standCube(e, false, p, p.x + px, p.y + py, p.z + pz);
            }
        }
    }

    /** A body's fire's cubes' mean life (s). */
    private static final float MOB_LIFE = 0.575F;

    // a flame cube: new ({@code age} below 0), or {@code age} seconds into its life (warmed up)
    private static void cube(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float day, float age) {
        cube(x, y, z, vx, vy, vz, life, floor, ramp, day, age, 1);
    }

    // (size: cubes a side, FireLod's: 12-03 a day's burning zombies were a third of the fire's cubes)
    private static void cube(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float day, float age, float size) {
        boolean put = age < 0F ? SIM.spawn(x, y, z, vx, vy, vz, life, floor, ramp, RNG.next() * 100F, 1F, day)
                : SIM.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, RNG.next() * 100F, 1F, day, age, clock);
        FireLod.sized(put, size);
    }

    // ---------------------------------------------------------------- the view

    // the view this frame and how wide it is computed: its corners and 25° more all round (the owner 11-19: no fire's
    // cubes made out of sight; one coming into it has those it would have by now at once, the budget allowing, and the
    // margin warms it a little before it is on the screen)
    static double viewX, viewY, viewZ;
    /** Whether the view above is the game's (a frame's been drawn): FireLod's distances (none with no game: the tests'). */
    static boolean viewKnown;
    private static double lookX, lookY, lookZ, viewCos = -1;
    static final double MARGIN = Math.toRadians(25);

    private static void view(Minecraft mc, Vec3 cam, Vector3f look) {
        viewX = cam.x;
        viewKnown = true;
        viewY = cam.y;
        viewZ = cam.z;
        lookX = look.x;
        lookY = look.y;
        lookZ = look.z;
        double v = Math.toRadians(mc.options.fov().get()) * 0.5;
        var win = mc.getWindow();
        double aspect = win.getHeight() <= 0 ? 16.0 / 9.0 : (double) win.getWidth() / win.getHeight();
        // (a sprint's or a bow's wider view is within the margin)
        double corner = Math.atan(Math.tan(v) * Math.sqrt(1 + aspect * aspect));
        viewCos = Math.cos(Math.min(Math.PI, corner + MARGIN));
        // the cubes' cone: the corner and 12° (a sprint's wider view); none from a right angle on
        double cone = corner + Math.toRadians(12);
        if (SIM instanceof CpuCubes c) c.cubes().cone2 = cone >= Math.PI / 2 ? 0F : (float) (Math.cos(cone) * Math.cos(cone));
    }

    /** Whether a thing {@code r} across at a place is in the view or its margin this frame (near the eye: always). */
    static boolean inView(double x, double y, double z, double r) {
        double dx = x - viewX, dy = y - viewY, dz = z - viewZ, d2 = dx * dx + dy * dy + dz * dz, near = r + 3;
        if (d2 < near * near) return true;
        double d = Math.sqrt(d2);
        return (dx * lookX + dy * lookY + dz * lookZ) / d >= viewCos - r / d;
    }

    // ---------------------------------------------------------------- the stand's: fire on nothing

    // cubes born on a surface since last asked: the burning ground's, a wall's fire's, fuel stuck on a wall's (FireStream's
    // spots); all and those with nothing under them (the ground's) or behind them (a wall's)
    private static final int[] STAND_SUPPORT = new int[6];

    /** The stand's: a cube born at a surface, {@code kind} 0 on the ground at {@code y}, 1 a wall's, 2 a spot's (n its face's way out). */
    static void standSupport(int kind, double x, double y, double z, double nx, double nz) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        boolean held = kind == 0 ? inside(level, new Vec3(x, y - 0.06, z)) : inside(level, new Vec3(x - nx * 0.08, y, z - nz * 0.08));
        STAND_SUPPORT[kind * 2]++;
        if (!held) STAND_SUPPORT[kind * 2 + 1]++;
    }

    /** The stand's: cubes born on a surface with nothing under or behind them since last asked, by kind (none/all). */
    public static String supportReport() {
        int[] s = STAND_SUPPORT;
        String r = String.format(java.util.Locale.ROOT, "unheld ground %d/%d wall %d/%d spot %d/%d", s[1], s[0], s[3], s[2], s[5], s[4]);
        java.util.Arrays.fill(s, 0);
        return r;
    }

    /** The stand's: cubes alive now. */
    public static int cubesAlive() {
        return SIM.count();
    }

    /** The stand's: the burning fuel's own cubes alive now (the stream's core, drops falling, lumps lying). */
    public static String fuelCubes() {
        int[] h = SIM.fuel();
        return String.format(java.util.Locale.ROOT, "core %d falling %d lying %d", h[0], h[1], h[2]);
    }

    // ---------------------------------------------------------------- the stand's: how evenly a body burns

    // per body: its cubes born per cell (an eighth of a block, from its place), whether off its model
    private static final Int2ObjectOpenHashMap<it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap> STAND_CELLS = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectOpenHashMap<String> STAND_KIND = new Int2ObjectOpenHashMap<>();

    private static void standCube(Entity e, boolean model, Vec3 p, double x, double y, double z) {
        var m = STAND_CELLS.computeIfAbsent(e.getId(), k -> new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap());
        long cx = (long) Math.floor((x - p.x) * 8) & 0xFFFFF, cy = (long) Math.floor((y - p.y) * 8) & 0xFFFFF, cz = (long) Math.floor((z - p.z) * 8) & 0xFFFFF;
        m.addTo(cx << 40 | cy << 20 | cz, 1);
        STAND_KIND.put(e.getId(), net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath() + (model ? " model" : " box"));
    }

    /**
     * The stand's: how evenly each burning body's cubes were born on it since last asked, by cells of an eighth of a
     * block: its cubes, cells, the most in a cell and the 90th percentile over the mean, the share of its cubes in its
     * busiest tenth of cells (an even fire: about a tenth and a half; a fountain: much more).
     */
    public static String bodyReport() {
        StringBuilder b = new StringBuilder();
        for (var en : STAND_CELLS.int2ObjectEntrySet()) {
            int[] c = en.getValue().values().toIntArray();
            if (c.length == 0) continue;
            java.util.Arrays.sort(c);
            long sum = 0;
            for (int v : c) sum += v;
            double mean = sum / (double) c.length;
            int top = Math.max(1, c.length / 10);
            long topSum = 0;
            for (int i = c.length - top; i < c.length; i++) topSum += c[i];
            b.append(String.format(java.util.Locale.ROOT, " [%s cubes %d cells %d max/mean %.1f p90/mean %.2f top10 %.0f%%]", STAND_KIND.get(en.getIntKey()), sum, c.length,
                    c[c.length - 1] / mean, c[(int) (c.length * 0.9)] / mean, 100.0 * topSum / sum));
        }
        STAND_CELLS.clear();
        return b.toString();
    }

    // a body that died burning: where it lay, its fire burning down (no damage: the look only)
    private static final class Corpse {
        double x, y, z;
        float w, h, age, life, carry;
        int ramp;
    }

    private static final java.util.List<Corpse> CORPSES = new java.util.ArrayList<>();

    private static void corpses(ClientLevel level, float dt) {
        for (int i = CORPSES.size() - 1; i >= 0; i--) {
            Corpse c = CORPSES.get(i);
            c.age += dt;
            float k = 1F - c.age / c.life;
            if (k <= 0F) {
                CORPSES.remove(i);
                continue;
            }
            float day = sky(level, c.x, c.y + 0.5, c.z) * daylight, half = c.w * 0.7F + 0.2F;
            FireLight.candidate(c.x, c.y + 0.5, c.z, 1.5 * k, c.ramp);
            float lod = FireLod.size(FireLod.BODY, c.x, c.y + 0.5, c.z);
            c.carry += MOB_CUBES * Math.min(4F, (4F * c.w * c.h + c.w * c.w) / MOB_AREA) * 0.8F * k * dt * density() / (lod * lod);
            int n = (int) c.carry;
            c.carry -= n;
            // the body down on the ground: lower and wider as it burns out
            float top = c.h * 0.5F * k + 0.1F;
            for (int j = 0; j < n; j++)
                FireLod.sized(SIM.spawn(c.x + RNG.range(-half, half), c.y + FireCubes.LIFT + RNG.range(0F, top), c.z + RNG.range(-half, half), RNG.range(-0.15F, 0.15F),
                        RNG.range(0.4F, 1.0F), RNG.range(-0.15F, 0.15F), RNG.range(0.35F, 0.8F) * (0.5F + 0.5F * k), c.y, c.ramp, RNG.next() * 100F, 1F, day), lod);
        }
    }

    // ---------------------------------------------------------------- NTM's lingering fires

    private static final class Puddle {
        // where it is drawn (on the face of what it is at), NTM's entity's place when laid
        double x, y, z, top, ex, ez;
        float w, h;
        // a lingering fire at a wall (NTM's puts it where the bullet hit, half in the block): it burns on the wall's face,
        // its fuel run down (sticky: napalm, balefire) to its foot; the way out of the wall, the foot's height
        boolean wall, sticky;
        float nx, nz;
        double foot;
        float carry;
        int ramp = -1;
        long tick, laid;
        // a wall's face (faceMask): its columns' eighths of a block with the wall behind them (bit r: r eighths down from
        // maskTop), how far down each goes unbroken from where it hit (NaN: no wall there), whether to the foot
        long[] mask;
        double[] bottom;
        boolean[] footOk;
        int cols;
        double maskTop;
        // its own client tick's sweep (unseen); first seen already burning: its cubes put as they would be by now (from
        // cell warmed on), its wall's too
        int swept = -1;
        boolean warm, wallWarm, wallSeen = true;
        // something solid touched its square once (FireBlockWatch.touches); put out (it no longer does: the server's
        // FireSupport puts NTM's out the same tick), its cells and cubes gone then
        boolean held, putOut;
        // a block under it was broken (it still stands on the rest): its fire laid no lower than it is, not down into
        // the hole (NTM's fire burns where it is)
        boolean broken;
        int warmed;
        // its cells: key, column (eighths of a block) and ground, how far out from its middle (0 there, 1 at its edge);
        // those from ground on are at a wall's foot
        long[] keys = new long[0];
        int[] kx = new int[0], kz = new int[0];
        double[] ky = new double[0];
        float[] out = new float[0];
        // the fuel it laid in each (FireFuel.hold: fires over one cell add up)
        float[] fuel = new float[0];
        int n, ground;
        double strength;
        // when it was first seen (game ticks), the stream's bullets that hit in it since (it burns up the faster)
        long born;
        int hits;
    }

    /** Seconds a lingering fire takes to burn up from where it was laid to its full size, hit once. */
    static final float SPREAD = 0.7F;
    /** Seconds sooner it is full for each bullet of the stream that hits in it. */
    static final float SPREAD_HIT = 0.04F;

    /**
     * How far burnt up a cell of a lingering fire is (0..1 of its laid fuel), {@code out} of the way from its middle to
     * its edge, {@code tau} seconds into it (the owner 11-19: the fire grows over half a second or so where the stream
     * hits, not all there at once): the burning reaches out from the middle, and burns harder, over SPREAD.
     */
    static float spread(float out, float tau) {
        float r = smooth(tau / SPREAD), reach = 0.2F + 0.9F * r;
        float c = Math.max(0F, Math.min(1F, (reach - out) / 0.25F));
        return c * (0.3F + 0.7F * r);
    }

    static float smooth(float x) {
        x = Math.max(0F, Math.min(1F, x));
        return x * x * (3F - 2F * x);
    }

    // a lingering fire's time into it, seconds (its hits bring it on)
    private static float tau(Puddle p, long now) {
        return (now - p.born) / 20F + SPREAD_HIT * p.hits;
    }

    /** A bullet of the stream hit there (FireStream): the lingering fires it is in burn up the faster. */
    static void fed(double x, double y, double z) {
        for (Puddle p : PUDDLES.values()) {
            double r = p.w / 2.0 + 0.5;
            if (Math.abs(x - p.x) <= r && Math.abs(z - p.z) <= r && Math.abs(y - p.y) <= p.h / 2.0 + 1.5) p.hits++;
        }
    }

    private static final Int2ObjectOpenHashMap<Puddle> PUDDLES = new Int2ObjectOpenHashMap<>();

    /** NTM's lingering fire's type to a ramp, or -1 (oxy: NTM shows nothing for it). */
    static int puddleRamp(int type) {
        return type == 3 ? -1 : type == 1 ? FireCubes.BALEFIRE : type == 4 ? FireCubes.BLACK : FireCubes.FIRE;
    }

    /** Fuel a lingering fire lays when it is first seen: the wide ones (grenades, rockets) more than the stream's. */
    static float firstFuel(float width) {
        // (the Daybreaker's blasts, 6 and 7.5 wide: thinner, so no dearer to draw than NTM's own)
        return width >= 5F ? 0.7F : 0.6F;
    }

    /**
     * A lingering fire's tongues' rise (the demo's "height"): taller the wider it is, the demo's at a 2 block one, half
     * as tall again at 6 (the owner 11-19: taller tongues over the fire, not a carpet of sparks).
     */
    static float puddleRise(float width) {
        return Math.max(1F, Math.min(1.7F, 0.8F + 0.12F * width));
    }

    /** The open sky over a place, 0..1 (its sky light), for its cubes' day. */
    static float sky(ClientLevel level, double x, double y, double z) {
        return level.getBrightness(net.minecraft.world.level.LightLayer.SKY, BlockPos.containing(x, y, z)) / 15F;
    }

    /** The sky's light this frame, 0 at night to 1 at noon (rain dims it): times a place's sky, its cubes' day. */
    static float daylight = 1F;

    // ---------------------------------------------------------------- out of sight, first seen

    // NTM's lingering fires and bullets the client knows of. A mod skipping the client ticks of what is out of sight
    // (EntityCulling's tickCulling, on in the owner's game) skipped theirs: a fire off screen went out (its puddle let go
    // two ticks on) and grew back from nothing when it was seen again, a stream's bullet was first seen mid-flight (the
    // owner 11-19). Each client tick those whose own tick did not run are ticked here, so a fire burns on out of sight
    // as in it.
    private static final Int2ObjectOpenHashMap<Entity> KNOWN = new Int2ObjectOpenHashMap<>();
    /** The sweeps of KNOWN so far: a puddle or bullet ticked since the last has this. */
    static int sweep;

    /** A client tick of NTM's lingering fire: its own (MixinFireLinger) or, out of sight, ours (unseen). */
    public static void linger(com.hbm.entity.effect.EntityFireLingering e) {
        KNOWN.putIfAbsent(e.getId(), e);
        puddle(e, e.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$width()), e.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$height()),
                e.getFireType());
        Puddle p = PUDDLES.get(e.getId());
        if (p != null) p.swept = sweep;
    }

    private static void joined(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide() || !replacing()) return;
        Entity en = e.getEntity();
        if (en instanceof com.hbm.entity.effect.EntityFireLingering || en instanceof com.hbm.entity.projectile.EntityBulletBaseMK4) KNOWN.put(en.getId(), en);
    }

    // the client tick's end: those of KNOWN whose own tick did not run since the last sweep (out of sight)
    private static void unseen(ClientLevel level) {
        for (var it = KNOWN.values().iterator(); it.hasNext();) {
            Entity e = it.next();
            // A spawn and its removal can arrive before the first client tick (a close flame hit). The stream
            // still needs that flight; forgetting it here left the nozzle empty for gas within one server step.
            if (e.isRemoved() && e.level() == level && e instanceof com.hbm.entity.projectile.EntityBulletBaseMK4 b && !FireStream.ticked(b))
                FireStream.tick(b);
            if (e.isRemoved() || e.level() != level) {
                it.remove();
                continue;
            }
            if (e instanceof com.hbm.entity.effect.EntityFireLingering f) {
                Puddle p = PUDDLES.get(e.getId());
                if (p == null || p.swept != sweep) linger(f);
            } else if (e instanceof com.hbm.entity.projectile.EntityBulletBaseMK4 b && !FireStream.ticked(b)) {
                // not a flame bullet (its kind known): not followed
                if (!FireStream.tick(b) && b.config != null) it.remove();
            }
        }
        sweep++;
    }

    // where bullets and burning bodies ended lately (x, y, z, the fire's clock): a lingering fire first seen near one
    // was just made there, and grows (puddle)
    private static final double[] IMPACTS = new double[32 * 4];
    private static int impacts;

    static void impact(double x, double y, double z) {
        int o = (impacts++ & 31) * 4;
        IMPACTS[o] = x;
        IMPACTS[o + 1] = y;
        IMPACTS[o + 2] = z;
        IMPACTS[o + 3] = clock;
    }

    private static boolean impactNear(double x, double y, double z) {
        if (FireStream.hitsNear(x, y, z, 4, 3)) return true;
        for (int i = 0, n = Math.min(impacts, 32); i < n; i++) {
            int o = i * 4;
            if (clock - IMPACTS[o + 3] <= 2.0 && Math.abs(IMPACTS[o] - x) <= 4 && Math.abs(IMPACTS[o + 2] - z) <= 4 && Math.abs(IMPACTS[o + 1] - y) <= 3) return true;
        }
        return false;
    }

    /** Cubes put at most a frame for fires first seen already burning (warmUp, wall fires'): theirs over two or three frames. */
    private static final int WARM = 2000;
    private static int warmLeft;

    // the burning ground of fires first seen already burning: each cell's cubes as they would be by now (its births a
    // second times their life, each that far into it), WARM a frame at most
    private static void warmUp() {
        warmLeft = WARM;
        float inv = 1F / FireFuel.PER_BLOCK;
        for (Puddle p : PUDDLES.values()) {
            if (!p.warm) continue;
            for (; p.warmed < p.ground && warmLeft > 0; p.warmed++) {
                int i = FUEL.find(p.keys[p.warmed]);
                // (out of the view: warmed as it comes into it, ground)
                if (i < 0 || FUEL.fuel[i] <= 0.02F || !inView((FUEL.cx[i] + 0.5) * inv, FUEL.y[i], (FUEL.cz[i] + 0.5) * inv, 0.2)) continue;
                warmCell(i, RNG);
                FUEL.seen[i] = 1;
            }
            if (p.warmed >= p.ground) p.warm = false;
        }
    }

    // a cell's cubes as they are while it burns (their ages even over their lives), within the frame's budget
    private static void warmCell(int i, Rng rng) {
        float inv = 1F / FireFuel.PER_BLOCK, f = FUEL.fuel[i];
        float h = FUEL.rise[i], lifeK = (0.6F + 0.4F * Math.min(f, FireFuel.CAP + FireFuel.FLARE)) * h, day = FUEL.sky[i] * daylight;
        float e = FireFuel.CUBES * density() * f * 0.9F * lifeK;
        int m = (int) e;
        if (rng.next() < e - m) m++;
        double y = FUEL.y[i];
        for (int k = 0; k < m && warmLeft > 0; k++, warmLeft--) {
            float life = rng.range(0.5F, 1.3F) * lifeK;
            double x = (FUEL.cx[i] + rng.next()) * inv, z = (FUEL.cz[i] + rng.next()) * inv;
            float lod = FireLod.thin(FireLod.GROUND, x, y, z, rng);
            if (lod == 0F) continue;
            FireLod.sized(SIM.spawnAged(x, y + FireCubes.LIFT, z, rng.range(-0.15F, 0.15F), rng.range(0.4F, 1.0F),
                    rng.range(-0.15F, 0.15F), life, y, FUEL.ramp[i], rng.next() * 100F, h, day, rng.next() * life, clock), lod);
        }
    }

    /** A client tick of NTM's lingering fire (its own is not run: MixinFireLinger). */
    public static void puddle(Entity e, float width, float height, int type) {
        ClientLevel level = (ClientLevel) e.level();
        Puddle p = PUDDLES.get(e.getId());
        if (p == null) PUDDLES.put(e.getId(), p = new Puddle());
        long now = level.getGameTime();
        p.tick = now;
        if (p.putOut) return;
        boolean fresh = p.ramp < 0 && p.n == 0 && p.laid == 0;
        if (fresh) p.born = now;
        // first seen already burning (no bullet or body ended near it just now: it came into the client's sight, the
        // game was joined): burnt up at once, its cubes as they would be by now (warmUp), not grown from nothing
        if (fresh && !impactNear(e.getX(), e.getY(), e.getZ())) {
            p.born = now - 40;
            p.warm = true;
            p.wallWarm = true;
            p.warmed = 0;
        }
        if (fresh || Math.abs(p.ex - e.getX()) + Math.abs(p.ez - e.getZ()) > 0.05 || now - p.laid >= 20 || p.w != width) {
            p.ramp = puddleRamp(type);
            if (p.ramp >= 0) lay(p, e, level, width, height, fresh);
            p.laid = now;
        }
        if (p.ramp < 0) return;
        double sum = 0;
        float tau = tau(p, now), drop = p.wall ? (float) Math.max(0.0, p.y - p.foot) : 0F;
        for (int k = 0; k < p.n; k++) {
            int i = FUEL.find(p.keys[k]);
            if (i < 0) i = FUEL.touch(p.kx[k], p.kz[k], p.ky[k], p.ramp);
            // a wall's foot burns once its fuel has run down there
            float t = k >= p.ground ? tau - 0.25F - 0.3F * drop : tau;
            FUEL.hold(i, clock, p.fuel[k], spread(p.out[k], t), now);
            sum += FUEL.fuel[i];
        }
        p.strength = sum / (FireFuel.PER_BLOCK * FireFuel.PER_BLOCK);
    }

    // its cells: the ground under each block of its square (NTM's flames go down to it the same way), not on water,
    // not over a drop; the first time, its fuel
    private static void lay(Puddle p, Entity e, ClientLevel level, float width, float height, boolean fresh) {
        p.x = p.ex = e.getX();
        p.y = e.getY();
        p.z = p.ez = e.getZ();
        p.w = width;
        p.h = height;
        double half = Math.max(0.5, width / 2.0), reach = Math.max(1.0, height);
        int c = FireFuel.PER_BLOCK;
        int bx0 = (int) Math.floor(p.x - half), bx1 = (int) Math.floor(p.x + half), bz0 = (int) Math.floor(p.z - half), bz1 = (int) Math.floor(p.z + half);
        int most = (bx1 - bx0 + 1) * (bz1 - bz0 + 1) * c * c + wallCells(width);
        if (p.keys.length < most) {
            p.keys = new long[most];
            p.kx = new int[most];
            p.kz = new int[most];
            p.ky = new double[most];
            p.out = new float[most];
            p.fuel = new float[most];
        }
        p.n = 0;
        p.top = p.y;
        float base = firstFuel(width), rise = puddleRise(width);
        long seed = (long) Math.floor(p.x * 8) * 31 + (long) Math.floor(p.z * 8) * 1_000_003L + (long) Math.floor(p.y * 2);
        wall(p, level, e, width);
        double hi = p.y + reach, lo = p.broken ? p.y - 0.25 : p.y - reach;
        for (int bx = bx0; bx <= bx1; bx++) for (int bz = bz0; bz <= bz1; bz++) {
            double g0 = groundAt(level, e, bx + 0.5, bz + 0.5, hi, lo);
            // a column whose top is not one flat face (a stair's, a fence's, a pane's, the side of a slab or of a
            // machine): the ground under each cell of it
            boolean uneven = false;
            for (int q = 0; q < 4 && !uneven; q++) {
                double g = groundAt(level, e, bx + ((q & 1) == 0 ? 0.0625 : 0.9375), bz + ((q & 2) == 0 ? 0.0625 : 0.9375), hi, lo);
                uneven = Double.isNaN(g) != Double.isNaN(g0) || !Double.isNaN(g) && Math.abs(g - g0) > 1e-3;
            }
            if (!uneven && Double.isNaN(g0)) continue;
            float open = sky(level, bx + 0.5, (Double.isNaN(g0) ? p.y : g0) + 0.5, bz + 0.5);
            for (int i = 0; i < c; i++) for (int j = 0; j < c; j++) {
                int cx = bx * c + i, cz = bz * c + j;
                double ux = (cx + 0.5) / c - p.x, uz = (cz + 0.5) / c - p.z;
                float weight = FireFuel.blot(ux, uz, half, cx, cz, seed);
                if (weight < 0F) continue;
                double ground = uneven ? groundAt(level, e, (cx + 0.5) / c, (cz + 0.5) / c, hi, lo) : g0;
                if (Double.isNaN(ground)) continue;
                p.top = Math.max(p.top, ground);
                int idx = FUEL.touch(cx, cz, ground, p.ramp);
                // (its fuel comes as it burns up: puddle)
                p.fuel[p.n] = base * weight * jitter(cx, cz, seed);
                FUEL.rise[idx] = rise;
                FUEL.sky[idx] = open;
                p.keys[p.n] = FUEL.key[idx];
                p.kx[p.n] = cx;
                p.kz[p.n] = cz;
                p.out[p.n] = (float) (Math.sqrt(ux * ux + uz * uz) / half);
                p.ky[p.n++] = ground;
            }
        }
        p.ground = p.n;
        if (p.wall) footCells(p, level, width, fresh, base, rise, seed);
        if (!p.held) p.held = FireBlockWatch.touches(level, square(p), null, null);
    }

    // NTM's square of a lingering fire (x and z width/2 round it, y to y + height), FireSupport.TOUCH round
    private static AABB square(Puddle p) {
        double w = p.w / 2.0 + FireSupport.TOUCH;
        return new AABB(p.ex - w, p.y - FireSupport.TOUCH, p.ez - w, p.ex + w, p.y + p.h + FireSupport.TOUCH, p.ez + w);
    }

    // a lingering fire whose ground or wall was broken: its cells and the cubes off them gone at once (the server puts
    // NTM's out: FireSupport)
    private static void putOut(Puddle p) {
        p.putOut = true;
        changedCells += FUEL.dropKeys(p.keys, p.n);
        double r = p.w / 2.0 + 0.3;
        // (and the rest of its colour there: a wall's foot, cells laid before it was last laid)
        changedCells += FUEL.dropIn(Math.min(p.x, p.ex) - r, Math.min(p.y, p.foot) - Math.max(1.0, p.h) - 0.1, Math.min(p.z, p.ez) - r, Math.max(p.x, p.ex) + r,
                Math.max(p.top, p.y) + 0.5, Math.max(p.z, p.ez) + r, p.ramp);
        changedCubes += SIM.killIn(Math.min(p.x, p.ex) - r, Math.min(p.y, p.foot) - Math.max(1.0, p.h) - 0.1, Math.min(p.z, p.ez) - r, Math.max(p.x, p.ex) + r,
                Math.max(p.top, p.y) + 3, Math.max(p.z, p.ez) + r, p.ramp);
        p.n = p.ground = 0;
        standOut++;
    }

    /** The stand's: lingering fires the client put out (putOut). */
    public static int standOut;

    // a cell's share of a fire's fuel, 0.7..1.3: its own for the fire (laid again the same)
    private static float jitter(int cx, int cz, long seed) {
        return 0.7F + 0.6F * (float) FireFuel.rnd(seed, (cx * 31 + cz) * 8 + 7);
    }

    // cells along a wall's foot at most (FireFuel's per block, its width along, 0.75 out)
    private static int wallCells(float width) {
        int c = FireFuel.PER_BLOCK;
        return (int) Math.ceil(width * c + 2) * (int) Math.ceil(0.75 * c + 1);
    }

    // whether a lingering fire is at a wall: a side face of a block's collision shape where it is (a ray across it from
    // outside meets one there: a full block's, a fence's, a pane's, a machine's of NTM whose sides sit in from its
    // block's); then the way out of it and the ground under it there
    private static void wall(Puddle p, ClientLevel level, Entity e, float width) {
        p.wall = false;
        net.minecraft.core.Direction face = null;
        Vec3 at = new Vec3(p.x, p.y + 0.05, p.z), on = null;
        // NTM's put inside a shape (a machine of NTM's: the first bullet's hit, before its cells took bullets): on the
        // face nearest it
        boolean in = inside(level, at);
        double out = in ? 0.8 : 0.3, best = in ? 0.8 * 0.8 : 0.15 * 0.15;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            Vec3 a = at.subtract(d.getStepX() * out, 0, d.getStepZ() * out), b = at.add(d.getStepX() * 0.3, 0, d.getStepZ() * 0.3);
            BlockHitResult h = level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (h.getType() != HitResult.Type.BLOCK || h.isInside() || h.getDirection() != d.getOpposite()) continue;
            double q = h.getLocation().distanceToSqr(at);
            if (q <= best) {
                best = q;
                face = h.getDirection();
                on = h.getLocation();
            }
        }
        if (face != null) {
            p.wall = true;
            p.nx = face.getStepX();
            p.nz = face.getStepZ();
            if (in) {
                p.x = on.x + p.nx * 0.01;
                p.z = on.z + p.nz * 0.01;
            }
            double ox = p.x + p.nx * 0.3, oz = p.z + p.nz * 0.3;
            BlockHitResult h = level.clip(new ClipContext(new Vec3(ox, p.y + 0.05, oz), new Vec3(ox, p.y - 6, oz), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, e));
            p.foot = h.getType() == HitResult.Type.BLOCK && !h.isInside() ? h.getLocation().y : p.y - 6;
            faceMask(p, level);
            // NTM's napalm (2.5 wide) and balefire (3) stick; diesel (2) runs off; the big ones (the Daybreaker's) are blasts
            p.sticky = width >= 2.4F && width < 5F;
        }
    }

    // a place inside a block's collision shape
    private static boolean inside(ClientLevel level, Vec3 at) {
        BlockPos b = BlockPos.containing(at);
        var shape = level.getBlockState(b).getCollisionShape(level, b);
        if (shape.isEmpty()) return false;
        double x = at.x - b.getX(), y = at.y - b.getY(), z = at.z - b.getZ();
        for (var box : shape.toAabbs()) if (box.contains(x, y, z)) return true;
        return false;
    }

    /** The stand's: what the wall probes of a lingering fire not at a wall meet (why not). */
    private static String probes(Puddle p) {
        ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return "";
        StringBuilder b = new StringBuilder();
        Vec3 at = new Vec3(p.x, p.y + 0.05, p.z);
        b.append(inside(level, at) ? " in" : " out");
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            Vec3 a = at.subtract(d.getStepX() * 0.3, 0, d.getStepZ() * 0.3), c = at.add(d.getStepX() * 0.3, 0, d.getStepZ() * 0.3);
            BlockHitResult h = level.clip(new ClipContext(a, c, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            b.append(String.format(java.util.Locale.ROOT, " %s:%s", d.getSerializedName().charAt(0), h.getType() != HitResult.Type.BLOCK ? "-"
                    : h.getDirection().getSerializedName().charAt(0) + (h.isInside() ? "i" : "") + String.format(java.util.Locale.ROOT, "%.3f", Math.sqrt(h.getLocation().distanceToSqr(at)))));
        }
        BlockPos bp = BlockPos.containing(at);
        b.append(" ").append(level.getBlockState(bp).getBlock()).append(" ").append(level.getBlockState(bp).getCollisionShape(level, bp).toAabbs());
        return b.toString();
    }

    // the ground down a column (NaN: none, the column's top inside a block, as a fire at a wall: never in the wall; or water)
    private static double groundAt(ClientLevel level, Entity e, double x, double z, double hi, double lo) {
        BlockHitResult hit = level.clip(new ClipContext(new Vec3(x, hi, z), new Vec3(x, lo, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
        if (hit.getType() != HitResult.Type.BLOCK || hit.isInside()) return Double.NaN;
        if (!level.getFluidState(hit.getBlockPos()).isEmpty()) return Double.NaN;
        return surface(level, hit, x, z);
    }

    // the top of what a column met (its collision shape's), lowered to its shape drawn where that is lower (a fence's or
    // a wall's collision stands half a block over it): fire on what is seen
    private static double surface(ClientLevel level, BlockHitResult hit, double x, double z) {
        double y = hit.getLocation().y;
        BlockPos at = hit.getBlockPos();
        var shape = level.getBlockState(at).getShape(level, at);
        if (shape.isEmpty()) return y;
        BlockHitResult s = shape.clip(new Vec3(x, y + 0.01, z), new Vec3(x, at.getY() - 0.01, z), at);
        return s != null && s.getLocation().y < y ? s.getLocation().y : y;
    }

    // a fire at a wall: its fuel run down to the foot burns there, along the wall (more for diesel, which does not stick)
    private static void footCells(Puddle p, ClientLevel level, float width, boolean fresh, float base, float rise, long seed) {
        if (p.y - p.foot > 6) return;
        int c = FireFuel.PER_BLOCK;
        double half = width / 2.0;
        float share = p.sticky ? 0.5F : 0.9F, open = sky(level, p.x + p.nx * 0.5, p.foot + 0.5, p.z + p.nz * 0.5);
        int along = (int) Math.ceil(width * c), out = (int) Math.ceil(0.75 * c);
        for (int i = -along / 2; i <= along / 2; i++) for (int j = 0; j < out; j++) {
            double u = (i + 0.5) / c, o = (j + 0.5) / c;
            double wx = p.x + p.nx * o + p.nz * u, wz = p.z + p.nz * o - p.nx * u;
            int cx = (int) Math.floor(wx * c), cz = (int) Math.floor(wz * c);
            // not in what stands there (a fence's foot cells beside its post, not none in its block)
            if (inside(level, new Vec3(wx, p.foot + 0.05, wz))) continue;
            // only where its face goes down to the foot (none under a hanging block: its fuel drips off it)
            int col = column(p, u);
            if (col < 0 || !p.footOk[col]) continue;
            // thickest under the hit, thinning along the wall and out from it, ragged
            float weight = FireFuel.blot(u * 0.75, o * 1.6, half * 0.75, cx, cz, seed);
            if (weight < 0F) continue;
            int idx = FUEL.touch(cx, cz, p.foot, p.ramp);
            FUEL.rise[idx] = rise;
            FUEL.sky[idx] = open;
            if (p.n >= p.keys.length) return;
            p.fuel[p.n] = base * share * weight * jitter(cx, cz, seed);
            p.keys[p.n] = FUEL.key[idx];
            p.kx[p.n] = cx;
            p.kz[p.n] = cz;
            p.out[p.n] = (float) Math.min(1.0, Math.abs(u) / Math.max(0.25, half));
            p.ky[p.n++] = p.foot;
        }
    }

    // the fires at walls: on the wall's face where it hit, a trail of it run down, drips (the demo's wallFuel)
    private static void walls(ClientLevel level, float dt) {
        if (dt <= 0F) return;
        for (Puddle p : PUDDLES.values()) {
            if (!p.wall || p.ramp < 0) continue;
            // out of the view and its margin: none; coming back into it, warmed up as one first seen
            if (!inView(p.x, p.y, p.z, p.w * 0.5 + 1)) {
                p.wallSeen = false;
                continue;
            }
            if (!p.wallSeen) {
                p.wallSeen = true;
                p.wallWarm = true;
            }
            float day = sky(level, p.x + p.nx * 0.5, p.y, p.z + p.nz * 0.5) * daylight;
            // burning up where it hit: wider, harder, its trail further down as it does (spread)
            float g = smooth(tau(p, level.getGameTime()) / SPREAD), wide = 0.3F + 0.7F * g;
            float rate = (p.sticky ? 220F : 70F) * p.w * (0.15F + 0.85F * g) * density();
            // first seen already burning: its cubes as they are a while into it (warm)
            if (p.wallWarm && warmLeft > 0) {
                p.wallWarm = false;
                int n = (int) (rate * WALL_LIFE);
                for (int i = 0; i < n && warmLeft > 0; i++, warmLeft--) wallCube(p, wide, g, day, RNG.next());
            }
            p.carry += rate * dt;
            int k = (int) p.carry;
            p.carry -= k;
            for (int i = 0; i < k; i++) wallCube(p, wide, g, day, -1F);
            // Thick fuel's drops come from FireLumps; another client source would leave unburning, harmless lumps.
        }
    }

    /** The colour (its ramp's age) a lump of thick fuel is drawn in: yellow going orange. */
    static final float LUMP_HELD = 0.22F;
    /** Cubes a second off a lump lying: its own small fire. */
    static final float LUMP_FIRE = 40F;
    /** Lumps kept at most. */
    static final int LUMPS_MOST = 600;

    // a lump of thick fuel the server told of (FireLumps): its drawn place, its way (a second) while it falls, the face it lies
    // on (a Direction's ordinal; -1 falling), the block it lies on and the one it is in, its ramp, its day; when it was
    // told of, its own beat, its fire's cubes owed
    static final class Lump {
        double x, y, z;
        float vx, vy, vz;
        int face = -1;
        boolean sliding, standWallDrop;
        long on, in;
        int ramp;
        float day, born, seed, carry;
        final FireLumpsMotion.Body motion = new FireLumpsMotion.Body(), next = new FireLumpsMotion.Body();
        double phase, errorX, errorY, errorZ;
        float correcting;
        boolean nextReady;
    }

    private static final Int2ObjectOpenHashMap<Lump> LUMPS = new Int2ObjectOpenHashMap<>();
    private static ClientLevel lumpsLevel;

    /**
     * The server told what became of the lumps of thick fuel the player sees this tick (FireLumpsPayload; the owner 11-20:
     * the lumps were the client's own picture, hurting nothing, outliving the fire, left on a broken block): born
     * (falling, or lying where a piece of the stream hit), landed, gone.
     */
    public static void lumps(FireLumpsPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (level != lumpsLevel) {
            LUMPS.clear();
            lumpsLevel = level;
        }
        for (FireLumpsPayload.Event e : p.events()) {
            if (e.type() == FireLumpsPayload.GONE) {
                LUMPS.remove(e.id());
                continue;
            }
            Lump l = LUMPS.get(e.id());
            boolean fresh = l == null;
            if (l == null) {
                if (LUMPS.size() >= LUMPS_MOST) continue;
                LUMPS.put(e.id(), l = new Lump());
                l.seed = RNG.next();
                l.born = clock;
            }
            lumpEvent(l, e, fresh);
            if (acup.gunfeel.ParticleStandHooks.ON && e.type() == FireLumpsPayload.SLIDING) l.standWallDrop = true;
            l.ramp = e.kind() == StickyFuel.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE;
            if (l.face >= 0 && !l.sliding) {
                var d = net.minecraft.core.Direction.from3DDataValue(l.face);
                l.on = BlockPos.containing(e.x() - d.getStepX() * 0.05, e.y() - d.getStepY() * 0.05, e.z() - d.getStepZ() * 0.05).asLong();
                l.in = BlockPos.containing(e.x(), e.y() + 0.01, e.z()).asLong();
                // (told again: as new)
                l.born = clock;
            }
            l.day = sky(level, l.x, l.y + 0.1, l.z) * daylight;
        }
    }

    // A state event replaces prediction; its old drawn place is kept as an offset, then eased to the new path.
    static void lumpEvent(Lump l, FireLumpsPayload.Event e, boolean fresh) {
        l.errorX = fresh ? 0 : l.x - e.x();
        l.errorY = fresh ? 0 : l.y - e.y();
        l.errorZ = fresh ? 0 : l.z - e.z();
        l.correcting = fresh ? 0 : FireLumpsMotion.CORRECT_SECONDS;
        l.motion.x = e.x(); l.motion.y = e.y(); l.motion.z = e.z();
        l.motion.vx = e.vx(); l.motion.vy = e.vy(); l.motion.vz = e.vz();
        l.motion.face = e.face();
        l.motion.sliding = e.type() == FireLumpsPayload.SLIDING;
        l.face = l.motion.face;
        l.sliding = l.motion.sliding;
        l.phase = 0;
        l.nextReady = false;
        if (fresh) { l.x = e.x(); l.y = e.y(); l.z = e.z(); }
    }

    // Fixed server ticks, with the next tick interpolated for any frame rate; collision queries are the same sweeps.
    static void lumpAdvance(Lump l, float dt, FireLumpsMotion.Clip world) {
        l.phase += dt * FireLumpsMotion.TICKS;
        for (;;) {
            if (!l.nextReady) {
                l.next.set(l.motion);
                if (l.next.face < 0 || l.next.sliding) FireLumpsMotion.step(l.next, world);
                l.nextReady = true;
            }
            if (l.phase < 1) break;
            l.motion.set(l.next);
            l.phase -= 1;
            l.nextReady = false;
        }
        double length = Math.sqrt(l.errorX * l.errorX + l.errorY * l.errorY + l.errorZ * l.errorZ);
        if (length > 0) {
            double share = l.correcting > 0 ? Math.min(1, dt / l.correcting) : 1;
            // A large discrepancy takes longer rather than moving the correction more than a tenth in one frame.
            share = Math.min(share, FireLumpsMotion.CORRECT_STEP / length);
            l.errorX *= 1 - share; l.errorY *= 1 - share; l.errorZ *= 1 - share;
        }
        l.correcting = Math.max(0, l.correcting - dt);
        l.x = l.motion.x + (l.next.x - l.motion.x) * l.phase + l.errorX;
        l.y = l.motion.y + (l.next.y - l.motion.y) * l.phase + l.errorY;
        l.z = l.motion.z + (l.next.z - l.motion.z) * l.phase + l.errorZ;
        l.vx = (float) (l.motion.vx * FireLumpsMotion.TICKS);
        l.vy = (float) (l.motion.vy * FireLumpsMotion.TICKS);
        l.vz = (float) (l.motion.vz * FireLumpsMotion.TICKS);
        l.face = l.motion.face;
        l.sliding = l.motion.sliding;
    }

    /**
     * The stand's: in a box (blocks, the far corner out), {the cells of fire, the cubes (not the stream's core), the
     * lumps lying}.
     */
    public static int[] standIn(double x0, double y0, double z0, double x1, double y1, double z1) {
        SIM.sync();
        int[] n = new int[3];
        float inv = 1F / FireFuel.PER_BLOCK;
        for (int i = 0; i < FUEL.count; i++) {
            double x = (FUEL.cx[i] + 0.5) * inv, z = (FUEL.cz[i] + 0.5) * inv, y = FUEL.y[i];
            if (x >= x0 && x < x1 && z >= z0 && z < z1 && y >= y0 - 1e-3 && y <= y1 + 1e-3) n[0]++;
        }
        if (SIM instanceof CpuCubes c) {
            FireCubes q = c.cubes();
            for (int i = 0; i < q.count; i++) {
                if (q.held[i] > 0F) continue;
                double x = q.ax + q.x[i], y = q.ay + q.y[i], z = q.az + q.z[i];
                if (x >= x0 && x < x1 && z >= z0 && z < z1 && y >= y0 && y < y1 + 1.5) n[1]++;
            }
        }
        for (Lump l : LUMPS.values()) if (l.face >= 0 && !l.sliding && l.x >= x0 && l.x < x1 && l.z >= z0 && l.z < z1 && l.y >= y0 - 0.1 && l.y <= y1 + 0.1) n[2]++;
        return n;
    }

    /** The stand's: the fire's depth passes drawn or not (FireDraw: what they cost). */
    public static void standDepth(boolean on) {
        FireDraw.standNoDepth = !on;
    }

    /** The stand's: lumps lying the client knows of. */
    public static int lumpsLying() {
        int n = 0;
        for (Lump l : LUMPS.values()) if (l.face >= 0 && !l.sliding) n++;
        return n;
    }

    /** The stand's: the lumps the client knows of, lying and falling, and how long the oldest has lain (s). */
    public static String lumpReport() {
        float oldest = 0F;
        int lying = 0;
        for (Lump l : LUMPS.values())
            if (l.face >= 0 && !l.sliding) {
                lying++;
                oldest = Math.max(oldest, clock - l.born);
            }
        return String.format(java.util.Locale.ROOT, "lumps %d oldest %.1f falling %d", lying, oldest, LUMPS.size() - lying);
    }

    // a lump's colour flickering about {@code held} (yellow to orange, its own beat), as burning fuel's glow does (the
    // owner 11-19: they did not change colour as the fire round them does)
    private static float lumpGlow(float seed, float held) {
        float beat = 3F + seed * 4F, phase = (seed * 7.31F) % 1F * 6.2832F;
        return held + 0.05F * net.minecraft.util.Mth.sin(clock * beat + phase);
    }

    // the lumps of thick fuel the server told of: falling as its do (FireLumps.fall) till it says where they landed;
    // lying, each seen under its own small fire (the owner 11-19: its hot bits stay seen, not only flame), flickering,
    // redder as it burns on, till the server says it is gone (with the lingering fire it lies in at the latest)
    private static void fuelLumps(ClientLevel level, float dt) {
        if (dt <= 0F) return;
        if (level != lumpsLevel) {
            LUMPS.clear();
            lumpsLevel = level;
        }
        for (var it = LUMPS.values().iterator(); it.hasNext();) {
            Lump l = it.next();
            if (clock < l.born || !level.hasChunk(net.minecraft.util.Mth.floor(l.motion.x) >> 4, net.minecraft.util.Mth.floor(l.motion.z) >> 4)) {
                it.remove();
                continue;
            }
            lumpAdvance(l, dt, (from, to) -> level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())));
            if (l.face < 0 || l.sliding) {
                if (inView(l.x, l.y, l.z, 0.5))
                    FireLod.sized(SIM.spawn(l.x, l.y, l.z, 0F, 0F, 0F, 1F, l.y - 1, l.ramp, 0F, 0F, l.day, lumpGlow(l.seed, LUMP_HELD)), FireLod.size(FireLod.LUMP, l.x, l.y, l.z));
                int emitted = lumpFlames(l, dt, density(), true);
                if (acup.gunfeel.ParticleStandHooks.ON) FireDripProbe.sample(l.sliding ? FireDripProbe.WALL : FireDripProbe.FLIGHT, emitted);
                continue;
            }
            if (!inView(l.x, l.y, l.z, 1.0)) {
                if (acup.gunfeel.ParticleStandHooks.ON) FireDripProbe.sample(l.face == 1 ? FireDripProbe.GROUND : FireDripProbe.WALL, 0);
                continue;
            }
            boolean up = l.face == 1;
            float nx = 0F, nz = 0F;
            if (!up) {
                var d = net.minecraft.core.Direction.from3DDataValue(l.face);
                nx = d.getStepX();
                nz = d.getStepZ();
            }
            double ly = up ? l.y + FireCubes.LIFT : l.y, floor = up ? l.y : l.y - 2;
            float burnt = Math.min(1F, (clock - l.born) / 20F);
            FireLod.sized(SIM.spawn(l.x, ly, l.z, 0F, 0F, 0F, 1F, floor, l.ramp, 0F, 0F, l.day, lumpGlow(l.seed, LUMP_HELD + 0.12F * burnt)),
                    FireLod.size(FireLod.LUMP, l.x, ly, l.z));
            int emitted = lumpFlames(l, dt, density(), true);
            if (acup.gunfeel.ParticleStandHooks.ON) {
                FireDripProbe.sample(up ? FireDripProbe.GROUND : FireDripProbe.WALL, emitted);
                if (up && l.standWallDrop) standWallDropFloorCubes += emitted;
            }
        }
    }

    // The shared emitter, used both in a frame and by the probe with no game world.
    static int lumpFlames(Lump l, float dt, float density) {
        return lumpFlames(l, dt, density, false);
    }

    // (lod: its flames far off bigger and fewer, FireLod; the probe's without)
    static int lumpFlames(Lump l, float dt, float density, boolean lod) {
        float size = lod ? FireLod.size(FireLod.LUMP, l.x, l.y, l.z) : 1F;
        boolean moving = l.face < 0 || l.sliding;
        boolean up = l.face == 1;
        var d = net.minecraft.core.Direction.from3DDataValue(Math.max(0, l.face));
        float nx = up ? 0 : d.getStepX(), nz = up ? 0 : d.getStepZ();
        double ly = up ? l.y + FireCubes.LIFT : l.y, floor = up ? l.y : l.y - 2;
        l.carry += (moving ? LUMP_FIRE * 0.5F : LUMP_FIRE) * dt * density / (size * size);
        int k = (int) l.carry;
        l.carry -= k;
        int emitted = 0;
        for (int i = 0; i < k; i++)
            if (SIM.spawn(l.x + nx * 0.04 + RNG.range(-0.06F, 0.06F), ly + RNG.range(0F, 0.05F), l.z + nz * 0.04 + RNG.range(-0.06F, 0.06F),
                    (moving ? -l.vx * 0.08F : nx * 0.25F) + RNG.range(-0.1F, 0.1F),
                    RNG.range(0.5F, 1.0F) + (moving ? Math.min(0.4F, -l.vy * 0.04F) : 0F),
                    (moving ? -l.vz * 0.08F : nz * 0.25F) + RNG.range(-0.1F, 0.1F),
                    moving ? RNG.range(0.2F, 0.4F) : RNG.range(0.35F, 0.8F), floor, l.ramp,
                    RNG.next() * 100F, 1F, l.day)) {
                emitted++;
                FireLod.sized(true, size);
            }
        return emitted;
    }

    /** The stand: tongues emitted on the floor by drops first observed sliding off a wall. */
    public static long standWallDropFloorCubes;

    // ---------------------------------------------------------------- blocks changed (FireBlockWatch)

    private static final it.unimi.dsi.fastutil.longs.LongArrayList CHANGED = new it.unimi.dsi.fastutil.longs.LongArrayList();
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet CHANGED_SET = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    /** The stand's: blocks changed under the fire so far, the cells and cubes they took. */
    public static int changedBlocks, changedCells, changedCubes;

    // blocks changed since the last frame (the game's packets, before it): the lumps lying on or in one go, the fire on
    // it at once (its cells, its cubes), the lingering fires over it laid again on what is there now (the owner 11-20: a
    // broken burning block's fire burnt on in the air)
    private static void changed(ClientLevel level) {
        if (CHANGED.isEmpty()) return;
        CHANGED_SET.clear();
        // where fire is: its cells (their cubes risen up to some blocks over them), its lumps, its lingering fires (a
        // wall's up its face); a block changed elsewhere (a crop grown, a door, a machine lit) left at once
        double fx0 = Double.MAX_VALUE, fy0 = Double.MAX_VALUE, fz0 = Double.MAX_VALUE, fx1 = -Double.MAX_VALUE, fy1 = -Double.MAX_VALUE, fz1 = -Double.MAX_VALUE;
        float inv = 1F / FireFuel.PER_BLOCK;
        for (int i = 0; i < FUEL.count; i++) {
            double x = FUEL.cx[i] * inv, z = FUEL.cz[i] * inv, y = FUEL.y[i];
            fx0 = Math.min(fx0, x);
            fx1 = Math.max(fx1, x);
            fz0 = Math.min(fz0, z);
            fz1 = Math.max(fz1, z);
            fy0 = Math.min(fy0, y);
            fy1 = Math.max(fy1, y);
        }
        for (Lump l : LUMPS.values()) {
            fx0 = Math.min(fx0, l.x);
            fx1 = Math.max(fx1, l.x);
            fz0 = Math.min(fz0, l.z);
            fz1 = Math.max(fz1, l.z);
            fy0 = Math.min(fy0, l.y);
            fy1 = Math.max(fy1, l.y);
        }
        for (Puddle p : PUDDLES.values()) {
            double r = p.w / 2.0;
            fx0 = Math.min(fx0, p.x - r);
            fx1 = Math.max(fx1, p.x + r);
            fz0 = Math.min(fz0, p.z - r);
            fz1 = Math.max(fz1, p.z + r);
            fy0 = Math.min(fy0, p.y - Math.max(1.0, p.h));
            fy1 = Math.max(fy1, Math.max(p.top, p.y));
        }
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (int i = 0; i < CHANGED.size(); i++) {
            long at = CHANGED.getLong(i);
            int bx = BlockPos.getX(at), by = BlockPos.getY(at), bz = BlockPos.getZ(at);
            if (bx + 2 < fx0 || bx - 1 > fx1 || bz + 2 < fz0 || bz - 1 > fz1 || by + 3 < fy0 || by - 4 > fy1) continue;
            CHANGED_SET.add(at);
            x0 = Math.min(x0, bx);
            y0 = Math.min(y0, by);
            z0 = Math.min(z0, bz);
            x1 = Math.max(x1, bx);
            y1 = Math.max(y1, by);
            z1 = Math.max(z1, bz);
        }
        CHANGED.clear();
        if (CHANGED_SET.isEmpty()) return;
        for (var it = LUMPS.values().iterator(); it.hasNext();) {
            Lump l = it.next();
            if (l.face >= 0 && !l.sliding && (CHANGED_SET.contains(l.on) || CHANGED_SET.contains(l.in))) it.remove();
        }
        FireStream.blocksChanged(CHANGED_SET);
        int cells = FUEL.dropOn(CHANGED_SET), cubes = SIM.killOver(CHANGED_SET);
        if (cells > 0 || cubes > 0) changedBlocks += CHANGED_SET.size();
        changedCells += cells;
        changedCubes += cubes;
        for (var it = PUDDLES.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var en = it.next();
            Puddle p = en.getValue();
            if (p.ramp < 0) continue;
            double r = p.w / 2.0 + 1.5, lo = Math.min(p.y, p.foot) - Math.max(1.0, p.h) - 1, hi = Math.max(p.top, p.y) + 1;
            if (x1 + 1 < p.x - r || x0 > p.x + r || z1 + 1 < p.z - r || z0 > p.z + r || y1 + 1 < lo || y0 > hi) continue;
            boolean near = false;
            for (long at : CHANGED_SET) {
                int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
                if (x + 1 >= p.x - r && x <= p.x + r && z + 1 >= p.z - r && z <= p.z + r && y + 1 >= lo && y <= hi) {
                    near = true;
                    break;
                }
            }
            if (!near || p.putOut) continue;
            if (p.held && !FireBlockWatch.touches(level, square(p), null, null)) {
                putOut(p);
                continue;
            }
            if (KNOWN.get(en.getIntKey()) instanceof com.hbm.entity.effect.EntityFireLingering e && !e.isRemoved()) {
                p.broken = true;
                lay(p, e, level, p.w, p.h, false);
                p.laid = level.getGameTime();
            }
        }
    }

    /** A wall fire's cubes' mean life (s). */
    private static final float WALL_LIFE = 0.7F;

    // a cube of a wall's fire, on its face only (where the wall is behind it: none past a hanging block's sides or
    // under it, the owner 11-19), a few tries; {@code age} below 0 a new one, else that much (0..1) into its life
    private static void wallCube(Puddle p, float wide, float g, float day, float age) {
        for (int tries = 0; tries < 4; tries++) {
            double u = Math.max(-p.w / 2, Math.min(p.w / 2, (RNG.next() + RNG.next() + RNG.next() - 1.5) * p.w / 2.5)) * wide, v;
            int c = column(p, u);
            if (c < 0 || Double.isNaN(p.bottom[c])) continue;
            // its trail runs down this column's face as far as it goes unbroken
            double drop = Math.max(0.1, p.y - p.bottom[c]) * (0.15 + 0.85 * g);
            float x = RNG.next();
            // sticky: a blot where it hit and a trail down; diesel: a thin trail, most of it near the foot
            if (p.sticky) v = x < 0.55F ? (RNG.next() + RNG.next() - 1F) * 0.3 * wide : -drop * x * x;
            else v = -drop * Math.sqrt(x);
            double y = Math.max(p.bottom[c] + 0.03, p.y + v);
            int r = (int) Math.floor((p.maskTop - y) * 8);
            if (r < 0 || r >= 64 || (p.mask[c] >>> r & 1) == 0) continue;
            double px = p.x + p.nx * 0.03 + p.nz * u, pz = p.z + p.nz * 0.03 - p.nx * u;
            float lat = RNG.range(-0.15F, 0.15F), life = RNG.range(0.4F, 1.0F);
            float vx = p.nx * RNG.range(0.1F, 0.4F) + p.nz * lat, vy = RNG.range(0.3F, 0.8F), vz = p.nz * RNG.range(0.1F, 0.4F) - p.nx * lat;
            float lod = FireLod.thin(FireLod.GROUND, px, y, pz, RNG);
            if (lod == 0F) return;
            FireLod.sized(age < 0F ? SIM.spawn(px, y, pz, vx, vy, vz, life, p.foot, p.ramp, RNG.next() * 100F, 1F, day)
                    : SIM.spawnAged(px, y, pz, vx, vy, vz, life, p.foot, p.ramp, RNG.next() * 100F, 1F, day, age * life, clock), lod);
            if (acup.gunfeel.ParticleStandHooks.ON) standSupport(1, px, y, pz, p.nx, p.nz);
            return;
        }
    }

    // a wall fire's column (an eighth of a block along its face) at {@code u} from where it hit, or -1
    private static int column(Puddle p, double u) {
        if (p.mask == null) return -1;
        int c = (int) Math.floor((u + p.w / 2.0) * 8);
        return c < 0 || c >= p.cols ? -1 : c;
    }

    // a wall fire's face: which eighths of a block (along the wall, down from half a block over where it hit to its
    // foot) have the wall behind them; how far down each column goes unbroken from where it hit (NaN: no wall there),
    // and whether it goes down to the foot (its fuel pools there) or ends over the ground (a hanging block: it drips)
    private static void faceMask(Puddle p, ClientLevel level) {
        int cols = (int) Math.ceil(p.w * 8) + 1;
        if (p.mask == null || p.mask.length < cols) {
            p.mask = new long[cols];
            p.bottom = new double[cols];
            p.footOk = new boolean[cols];
        }
        p.cols = cols;
        p.maskTop = p.y + 0.5;
        int rows = (int) Math.max(1, Math.min(64, Math.ceil((p.maskTop - p.foot) * 8))), hit = 4;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int c = 0; c < cols; c++) {
            double u = (c + 0.5) / 8 - p.w / 2.0;
            double bx = p.x - p.nx * 0.06 + p.nz * u, bz = p.z - p.nz * 0.06 - p.nx * u;
            long m = 0;
            for (int r = 0; r < rows; r++) if (solid(level, at, bx, p.maskTop - (r + 0.5) / 8, bz)) m |= 1L << r;
            p.mask[c] = m;
            if (hit >= rows || (m >>> hit & 1) == 0) {
                p.bottom[c] = Double.NaN;
                p.footOk[c] = false;
                continue;
            }
            int r = hit;
            while (r + 1 < rows && (m >>> (r + 1) & 1) != 0) r++;
            p.bottom[c] = Math.max(p.foot, p.maskTop - (r + 1) / 8.0);
            p.footOk[c] = p.bottom[c] <= p.foot + 0.13;
        }
    }

    /**
     * How far down a wall's face goes unbroken from a place on it ({@code nx, nz} its way out), to {@code foot} at most:
     * a hanging block's bottom.
     */
    static double faceBottom(ClientLevel level, double x, double y, double z, double nx, double nz, double foot) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        double bx = x - nx * 0.09, bz = z - nz * 0.09, b = y;
        while (b - 0.0625 > foot && solid(level, at, bx, b - 0.0625, bz)) b -= 0.0625;
        return b - 0.0625 <= foot ? foot : b;
    }

    // a place within a block's collision shape (a full block's at once)
    private static boolean solid(ClientLevel level, BlockPos.MutableBlockPos b, double x, double y, double z) {
        b.set(net.minecraft.util.Mth.floor(x), net.minecraft.util.Mth.floor(y), net.minecraft.util.Mth.floor(z));
        var shape = level.getBlockState(b).getCollisionShape(level, b);
        if (shape.isEmpty()) return false;
        if (shape == net.minecraft.world.phys.shapes.Shapes.block()) return true;
        double lx = x - b.getX(), ly = y - b.getY(), lz = z - b.getZ();
        for (AABB box : shape.toAabbs()) if (box.contains(lx, ly, lz)) return true;
        return false;
    }

    private static void puddles(ClientLevel level) {
        long now = level.getGameTime();
        for (var it = PUDDLES.values().iterator(); it.hasNext();) {
            Puddle p = it.next();
            // gone (its cells burn away by themselves: FireFuel's drain)
            if (now - p.tick > 2 || now < p.tick) {
                it.remove();
                continue;
            }
            if (p.ramp >= 0 && p.n > 0) FireLight.candidate(p.x, p.top + 0.6, p.z, p.strength, p.ramp);
            if (p.ramp >= 0 && p.wall) FireLight.candidate(p.x + p.nx * 0.6, p.y, p.z + p.nz * 0.6, p.w * 0.3, p.ramp);
        }
    }

    // the cubes off the burning ground: as the demo's, more where more fuel is
    private static void ground(float dt, Rng rng) {
        float per = FireFuel.CUBES * dt * density(), inv = 1F / FireFuel.PER_BLOCK;
        for (int i = 0; i < FUEL.count; i++) {
            float f = FUEL.fuel[i];
            if (f <= 0.02F) continue;
            // out of the view and its margin: none; coming into it (not new): its cubes as they are by now, the frame's
            // budget allowing (else the next frame's)
            if (!inView((FUEL.cx[i] + 0.5) * inv, FUEL.y[i], (FUEL.cz[i] + 0.5) * inv, 0.2)) {
                FUEL.seen[i] = 0;
                continue;
            }
            if (FUEL.seen[i] == 0) {
                if (warmLeft <= 0) continue;
                warmCell(i, rng);
            }
            FUEL.seen[i] = 1;
            float e = per * f;
            int m = (int) e;
            if (rng.next() < e - m) m++;
            if (m == 0) continue;
            double y = FUEL.y[i];
            // the demo's: life by the fuel there, rise and life by the fire's height
            float h = FUEL.rise[i], lifeK = (0.6F + 0.4F * Math.min(f, FireFuel.CAP + FireFuel.FLARE)) * h, day = FUEL.sky[i] * daylight;
            for (int s = 0; s < m; s++) {
                double x = (FUEL.cx[i] + rng.next()) * inv, z = (FUEL.cz[i] + rng.next()) * inv;
                float lod = FireLod.thin(FireLod.GROUND, x, y, z, rng);
                if (lod == 0F) continue;
                FireLod.sized(SIM.spawn(x, y + FireCubes.LIFT, z, rng.range(-0.15F, 0.15F), rng.range(0.4F, 1.0F), rng.range(-0.15F, 0.15F), rng.range(0.5F, 1.3F) * lifeK, y,
                        FUEL.ramp[i], rng.next() * 100F, h, day), lod);
                if (acup.gunfeel.ParticleStandHooks.ON) standSupport(0, x, y, z, 0, 0);
            }
        }
    }

    // the stand's: the stream's shape, frame by frame (the owner 11-20: the gas a flat sheet, out in blocks): its cubes of
    // a ramp in the aim's frame, in quarter blocks on from the eye to 12; across it level (h) and up (v), the core's
    // (held, drawn a frame) and all; along it, bins between the first and the last with three cubes or more under a
    // quarter of their median (a gap), and how uneven they are (spread over mean); behind a plane (z, a glass wall's far
    // face), the cubes there by kind: the core, a drop, the free ones (tongues, puffs)
    private static final int SHAPE_BINS = 48;
    private static final int[] SH_N = new int[SHAPE_BINS];
    private static double shCoreH, shCoreV, shAllH, shAllV;
    private static long shCoreN, shAllN, shFrames, shPast, shPastCore, shPastDrop, shPastFree, shPastMost;
    private static double shGaps, shUneven;

    /** The stand's: the ramp of a fuel's stream by its scene name's word (gas, diesel, napalm, bale, topaz). */
    public static int rampOf(String fuel) {
        return switch (fuel) {
            case "gas" -> FireCubes.GAS;
            case "diesel" -> FireCubes.DIESEL;
            case "bale" -> FireCubes.BALEFIRE;
            default -> FireCubes.FIRE;
        };
    }

    public static void shapeSample(double ex, double ey, double ez, float yaw, float pitch, int ramp, double plane) {
        if (!(SIM instanceof CpuCubes cpu)) return;
        FireCubes c = cpu.cubes();
        double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
        double dx = -Math.sin(ry) * Math.cos(rp), dy = -Math.sin(rp), dz = Math.cos(ry) * Math.cos(rp);
        double ux = Math.cos(ry), uz = Math.sin(ry);
        double wx = dy * uz, wy = dz * ux - dx * uz, wz = -dy * ux;
        double[] cH = new double[SHAPE_BINS], cH2 = new double[SHAPE_BINS], cV = new double[SHAPE_BINS], cV2 = new double[SHAPE_BINS];
        double[] aH = new double[SHAPE_BINS], aH2 = new double[SHAPE_BINS], aV = new double[SHAPE_BINS], aV2 = new double[SHAPE_BINS];
        int[] cn = new int[SHAPE_BINS];
        java.util.Arrays.fill(SH_N, 0);
        long past = 0;
        for (int i = 0; i < c.count; i++) {
            if (c.type[i] != ramp) continue;
            double x = c.ax + c.x[i], y = c.ay + c.y[i], z = c.az + c.z[i];
            float h = c.held[i];
            if (plane > 0 && z > plane) {
                past++;
                if (h > 0F) shPastCore++;
                else if (h < 0F) shPastDrop++;
                else shPastFree++;
            }
            double px = x - ex, py = y - ey, pz = z - ez, on = px * dx + py * dy + pz * dz;
            int b = (int) Math.floor(on * 4);
            if (b < 0 || b >= SHAPE_BINS) continue;
            double hh = px * ux + pz * uz, vv = px * wx + py * wy + pz * wz;
            SH_N[b]++;
            aH[b] += hh;
            aH2[b] += hh * hh;
            aV[b] += vv;
            aV2[b] += vv * vv;
            if (h > 0F) {
                cn[b]++;
                cH[b] += hh;
                cH2[b] += hh * hh;
                cV[b] += vv;
                cV2[b] += vv * vv;
            }
        }
        shPast += past;
        shPastMost = Math.max(shPastMost, past);
        int first = -1, last = -1;
        for (int b = 0; b < SHAPE_BINS; b++) {
            if (SH_N[b] >= 3) {
                if (first < 0) first = b;
                last = b;
            }
            if (SH_N[b] > 0) {
                shAllH += aH2[b] - aH[b] * aH[b] / SH_N[b];
                shAllV += aV2[b] - aV[b] * aV[b] / SH_N[b];
                shAllN += SH_N[b];
            }
            if (cn[b] > 0) {
                shCoreH += cH2[b] - cH[b] * cH[b] / cn[b];
                shCoreV += cV2[b] - cV[b] * cV[b] / cn[b];
                shCoreN += cn[b];
            }
        }
        if (first < 0 || last - first < 4) return;
        int[] in = java.util.Arrays.copyOfRange(SH_N, first, last + 1);
        int[] sorted = in.clone();
        java.util.Arrays.sort(sorted);
        double median = sorted[sorted.length / 2], mean = 0, sq = 0;
        int gaps = 0;
        for (int v : in) {
            if (v < 0.25 * median) gaps++;
            mean += v;
            sq += (double) v * v;
        }
        mean /= in.length;
        shGaps += gaps / (double) in.length;
        shUneven += mean > 0 ? Math.sqrt(Math.max(0, sq / in.length - mean * mean)) / mean : 0;
        shFrames++;
    }

    /**
     * For the stand: the stream's side view in numbers, its cubes of a ramp (cores, tongues, glow) seen from the eye along
     * its look every half block 0.5..10 out (each ±0.25): "out:count,up" with up their mean height over the look's line.
     */
    public static String profileSample(double ex, double ey, double ez, float yaw, float pitch, int ramp) {
        if (!(SIM instanceof CpuCubes cpu)) return "";
        FireCubes c = cpu.cubes();
        double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
        double dx = -Math.sin(ry) * Math.cos(rp), dy = -Math.sin(rp), dz = Math.cos(ry) * Math.cos(rp);
        double ux = Math.cos(ry), uz = Math.sin(ry);
        double wx = dy * uz, wy = dz * ux - dx * uz, wz = -dy * ux;
        double[] n = new double[20], v = new double[20];
        for (int i = 0; i < c.count; i++) {
            if (c.type[i] != ramp) continue;
            double px = c.ax + c.x[i] - ex, py = c.ay + c.y[i] - ey, pz = c.az + c.z[i] - ez, on = px * dx + py * dy + pz * dz;
            int k = (int) Math.round(on * 2) - 1;
            if (k < 0 || k >= 20) continue;
            n[k]++;
            v[k] += px * wx + py * wy + pz * wz;
        }
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < 20; k++) sb.append(k > 0 ? " " : "").append(String.format(java.util.Locale.ROOT, "%.1f:%d,%.3f", (k + 1) / 2.0, (int) n[k], v[k] / Math.max(1, n[k])));
        return sb.toString();
    }

    /**
     * The stand's: the stream's cross-sections 1.5, 3, 5 and 7 blocks on from the eye along its aim: the cubes of a ramp
     * in a slab half a block thick, how many, their middle across (h level, v up) and their spread round it (rms), each
     * {@code d:n,h,v,w} (fire-p-gas-*'s burst: how the stream at one distance goes from frame to frame).
     */
    public static String sliceSample(double ex, double ey, double ez, float yaw, float pitch, int ramp) {
        if (!(SIM instanceof CpuCubes cpu)) return "";
        FireCubes c = cpu.cubes();
        double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
        double dx = -Math.sin(ry) * Math.cos(rp), dy = -Math.sin(rp), dz = Math.cos(ry) * Math.cos(rp);
        double ux = Math.cos(ry), uz = Math.sin(ry);
        double wx = dy * uz, wy = dz * ux - dx * uz, wz = -dy * ux;
        double[] at = {1.5, 3, 5, 7};
        double[] n = new double[4], h = new double[4], v = new double[4], h2 = new double[4], v2 = new double[4];
        for (int i = 0; i < c.count; i++) {
            if (c.type[i] != ramp) continue;
            double px = c.ax + c.x[i] - ex, py = c.ay + c.y[i] - ey, pz = c.az + c.z[i] - ez, on = px * dx + py * dy + pz * dz;
            for (int k = 0; k < 4; k++) {
                if (Math.abs(on - at[k]) >= 0.25) continue;
                double hh = px * ux + pz * uz, vv = px * wx + py * wy + pz * wz;
                n[k]++;
                h[k] += hh;
                v[k] += vv;
                h2[k] += hh * hh;
                v2[k] += vv * vv;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < 4; k++) {
            if (k > 0) sb.append(' ');
            double m = Math.max(1, n[k]), mh = h[k] / m, mv = v[k] / m;
            double w = Math.sqrt(Math.max(0, h2[k] / m - mh * mh + v2[k] / m - mv * mv));
            sb.append(String.format(java.util.Locale.ROOT, "%.1f:%d,%.3f,%.3f,%.3f", at[k], (int) n[k], mh, mv, w));
        }
        return sb.toString();
    }

    public static String shapeReport() {
        String r = String.format(java.util.Locale.ROOT,
                "shape core_h %.3f core_v %.3f core_v/h %.2f all_h %.3f all_v %.3f all_v/h %.2f gaps %.3f uneven %.3f frames %d past %.1f past_most %d past_core %d past_drop %d past_free %d",
                shCoreN == 0 ? 0 : Math.sqrt(shCoreH / shCoreN), shCoreN == 0 ? 0 : Math.sqrt(shCoreV / shCoreN), shCoreH <= 0 ? 0 : Math.sqrt(shCoreV / shCoreH),
                shAllN == 0 ? 0 : Math.sqrt(shAllH / shAllN), shAllN == 0 ? 0 : Math.sqrt(shAllV / shAllN), shAllH <= 0 ? 0 : Math.sqrt(shAllV / shAllH),
                shFrames == 0 ? 0 : shGaps / shFrames, shFrames == 0 ? 0 : shUneven / shFrames, shFrames, shFrames == 0 ? 0 : shPast / (double) shFrames, shPastMost,
                shPastCore, shPastDrop, shPastFree);
        shCoreH = shCoreV = shAllH = shAllV = shGaps = shUneven = 0;
        shCoreN = shAllN = shFrames = shPast = shPastCore = shPastDrop = shPastFree = shPastMost = 0;
        return r;
    }

    /** The stand's: the streams' lights as before the one a stream (fire-lt-30-so). */
    public static void standOldStreamLight(boolean old) {
        FireStreamClient.standOldLight = old;
    }

    /** The stand's: {still fires' lights put out or lit while their cells stayed, the light grid's changes, still lights moved} since last asked. */
    public static long[] standLightFlicker() {
        long[] r = {FireLight.standFlickers, FireLight.standGridChanges, FireLight.standMovedLights};
        FireLight.standFlickers = FireLight.standGridChanges = FireLight.standMovedLights = 0;
        return r;
    }

    /** The stand's: {falling fuel come to lie, of those with no block under them} since last asked (FireCubes'). */
    public static long[] standFallLanded() {
        long[] r = {FireCubes.standFallLanded, FireCubes.standFallInAir};
        FireCubes.standFallLanded = FireCubes.standFallInAir = 0;
        return r;
    }

    /** The stand's: {Daybreaker shells burst here, the most bursts of one} since the scene began (FireStream's). */
    public static int[] standBursts() {
        return FireStream.standBursts();
    }

    /** The stand's: cells a Daybreaker's shell flared up (FireFuel.FLARE), all told. */
    public static long flaredCells;

    /** The stand's: a Daybreaker shell's flare's cap over the fuel's (FireFuel.FLARE; 1 the one before). */
    public static void standFlare(float cap) {
        FireFuel.flare = cap;
    }

    /**
     * A Daybreaker's shell bursting at a place: the burning ground of its fire's ramp within {@code reach} of it flares
     * up (FireFuel.flare), most in the middle, half at the edge: fire on fire is seen at every shot, the spot's
     * lingering fires laid out or not (FireOver).
     */
    static void flare(double x, double y, double z, float reach, int ramp) {
        float inv = 1F / FireFuel.PER_BLOCK;
        for (int i = 0; i < FUEL.count; i++) {
            if (FUEL.ramp[i] != ramp || FUEL.fuel[i] <= 0.02F || Math.abs(FUEL.y[i] - y) > 1.5) continue;
            double dx = (FUEL.cx[i] + 0.5) * inv - x, dz = (FUEL.cz[i] + 0.5) * inv - z, d2 = dx * dx + dz * dz;
            if (d2 > reach * reach) continue;
            FUEL.flare(i, FireFuel.flare * (1F - 0.5F * (float) Math.sqrt(d2) / reach));
            flaredCells++;
        }
    }

    /** Fewer cubes born as the pool fills (from three quarters full to full). */
    static float density() {
        float fill = SIM.count() / (float) SIM.capacity();
        return fill < 0.75F ? 1F : Math.max(0F, (1F - fill) * 4F);
    }

    // ---------------------------------------------------------------- the frame

    private static boolean failed;

    /** The stand: GPU timestamps round the cubes (ParticleStand's). */
    public static Runnable cubesBegin = () -> {}, cubesEnd = () -> {};

    public static void init(IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent.class, e -> {
            e.registerPipeline(FireDraw.GLOW);
            e.registerPipeline(FireDraw.DARK);
            e.registerPipeline(FireDraw.DEPTH);
        });
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> {
            FireLdl.tick(ldlLight());
            FireBlockLight.tick(ownLight() && !failed);
            FireFlywheelLight.register();
            Minecraft mc = Minecraft.getInstance();
            // the shooters' aims a tick (the stream drawn on the aim it was fired at)
            if (mc.level != null && !mc.isPaused() && replacing()) FireStream.aims(mc.level);
            if (mc.level != null && !mc.isPaused() && !failed && replacing() && drawingCubes()) unseen(mc.level);
            else if (!replacing()) KNOWN.clear();
        });
        bus.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, VoxelFire::joined);
        // TEMPORARY, the owner's test jar (11-19): F9 switches the fire's look between NTM's and the new one, to compare
        // in play; goes once he has chosen
        // and F10 (11-21) opens the stream's sliders by fuel (FireTuneScreen)
        FireTuneScreen.load();
        bus.addListener(net.neoforged.neoforge.client.event.InputEvent.Key.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (e.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS && e.getKey() == org.lwjgl.glfw.GLFW.GLFW_KEY_F10 && mc.gui.screen() == null && mc.level != null) {
                mc.gui.setScreen(new FireTuneScreen());
                return;
            }
            if (e.getAction() != org.lwjgl.glfw.GLFW.GLFW_PRESS || e.getKey() != org.lwjgl.glfw.GLFW.GLFW_KEY_F9 || mc.gui.screen() != null) return;
            toggleLook();
            String shown = !Feature.NTM_FIRE.on() ? "как в NTM (новый выключен в настройках)" : SmokeRender.irisPack() ? "как в NTM (с шейдерами Iris новый не рисуется)"
                    : "ntm".equals(look) ? "как в NTM" : "новый, кубиками";
            mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Огонь NTM: " + shown + " (F9 — переключить)"), false);
        });
        // before the translucent terrain (with it Flywheel's OIT composite), the translucent particles and the smoke: they
        // go over the fire
        bus.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, e -> frameStart());
        // the fires' light on the GPU from this frame's eye, before the world's blocks are drawn
        bus.addListener(RenderLevelStageEvent.AfterSky.class, e -> {
            FireGpuLight.frame(e.getLevelRenderState().cameraRenderState.pos, gpuLight() && !failed);
        });
        bus.addListener(EventPriority.HIGH, false, RenderLevelStageEvent.AfterTranslucentFeatures.class, VoxelFire::afterFeatures);
        bus.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> clear());
        FireBlockWatch.onClient = at -> {
            // (no frame drawn for long: those since forgotten)
            if (CHANGED.size() < 65536) CHANGED.add(at);
        };
    }

    /** Everything gone (leaving a world; the stand between runs). */
    public static void clear() {
        standWallDropFloorCubes = 0;
        FireCubes.standFallLanded = FireCubes.standFallInAir = 0;
        clearView();
        STUCK.clear();
        LUMPS.clear();
        lumpsLevel = null;
        CHANGED.clear();
        FireStream.clear();
    }

    // what is drawn gone; the lumps the server told of kept (they are its, told only when they change)
    /** F9's switch (the stand's fire-course-f9 presses it as he did). */
    public static void toggleLook() {
        look = "ntm".equals(look) ? "new" : "ntm";
        clearView();
    }

    /** The stand: the lights given to LambDynamicLights now. */
    public static int ldlLive() {
        return FireLdl.live();
    }

    private static void clearView() {
        SIM.clear();
        FUEL.clear();
        PUDDLES.clear();
        BURNING.clear();
        CORPSES.clear();
        FireBody.clearSkins();
        KNOWN.clear();
        FireStream.clearView();
        FireLight.clear();
        FireLdl.clear();
        FireBlockLight.drop(true);
    }


    // the frame's way of looking, kept (the view itself is made anew: the frame's transform holds it)
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f LOOK = new Vector3f();

    // the frame's time, taken at its start (frameStart), and whether the cubes' motion was begun then
    private static float frameDt;
    /** The stand's: the cubes moved on this thread, as before (-Dntmgunfeel.fireSync=true). */
    private static final boolean SYNC = Boolean.getBoolean("ntmgunfeel.fireSync");
    private static boolean begun;
    // whether this frame's burning ground was begun on the cubes' thread with their motion
    private static boolean groundBegun;

    // the frame's start: its time, and the cubes' motion begun on their thread while the world is drawn (spawned this
    // frame, they are drawn where they are born and move from the next)
    private static void frameStart() {
        Minecraft mc = Minecraft.getInstance();
        long nowNs = System.nanoTime();
        frameDt = lastNs == 0 ? 0F : Math.min(0.05F, (nowNs - lastNs) / 1e9F);
        lastNs = nowNs;
        begun = true;
        groundBegun = false;
        streamBegun = false;
        if (failed || mc.level == null || !replacing() || mc.isPaused() || SYNC) return;
        try {
            float dt = frameDt;
            groundBegun = drawing() && FUEL.count > 0;
            // (the last frame's run done: a frame whose world was not drawn never waited for it)
            SIM.sync();
            Runnable ground = groundBegun ? () -> ground(dt, GROUND_RNG) : null;
            // the stream after the cubes' step there: its cubes drawn where they are born, as when it ran here
            Runnable stream = drawing() && SIM instanceof CpuCubes && dt > 0F
                    ? FireStreamClient.begin(mc.level, dt, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) : null;
            streamBegun = stream != null;
            if (SIM instanceof CpuCubes c) c.begin(dt, clock + dt, mc.level, ground, stream);
            else SIM.begin(dt, clock + dt, mc.level, ground);
        } catch (RuntimeException ex) {
            fail(ex);
        }
    }

    private static void afterFeatures(RenderLevelStageEvent.AfterTranslucentFeatures e) {
        // the cubes' thread done before anything of the fire's is touched (it reads FUEL and the view, and spawns)
        try {
            SIM.sync();
        } catch (RuntimeException ex) {
            fail(ex);
        }
        Minecraft mc = Minecraft.getInstance();
        long nowNs = System.nanoTime();
        if (!begun) {
            frameDt = lastNs == 0 ? 0F : Math.min(0.05F, (nowNs - lastNs) / 1e9F);
            lastNs = nowNs;
        }
        if (!begun) groundBegun = streamBegun = false;
        boolean streamDone = streamBegun;
        streamBegun = begun = false;
        float dt = frameDt;
        cubesLast = cellsLast = lightsLast = 0;
        buildNs = 0;
        if (failed || mc.level == null || !replacing()) {
            if (SIM.count() > 0 || FUEL.count > 0) clearView();
            FireBlockWatch.client = 0;
            CHANGED.clear();
            return;
        }
        if (mc.isPaused()) dt = 0F;
        clock += dt;
        Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
        daylight = 1F - Math.max(0F, Math.min(1F, mc.level.getSkyDarken() / 11F));
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Matrix4f view = new Matrix4f(e.getModelViewMatrix());
        Vector3f look = INVERSE.set(view).invert().transformDirection(LOOK.set(0F, 0F, -1F)).normalize();
        view(mc, cam, look);
        try {
            changed(mc.level);
            FUEL.step(dt, clock);
            puddles(mc.level);
            if (drawing()) {
                warmUp();
                if (!groundBegun) ground(dt, RNG);
                fuelLumps(mc.level, dt);
                walls(mc.level, dt);
                BODIES.clear();
                FireBody.frame(mc.level.getGameTime());
                mobs(mc.level, dt, partial);
                corpses(mc.level, dt);
                lumps(mc.level, dt, partial);
            }
            FireStream.frame(mc.level, dt, partial, drawing(), streamDone);
            FireLight.pick(cam);
            cellsLast = FUEL.count;
            lightsLast = FireLight.count();
            FireCubeSim.Batch b = SIM.frame(dt, clock, cam.x, cam.y, cam.z, look.x, look.y, look.z, drawing() && !skip);
            cubesLast = b.total();
            if (b.total() > 0) {
                cubesBegin.run();
                FireDraw.draw(b, view);
                cubesEnd.run();
            }
        } catch (RuntimeException ex) {
            fail(ex);
        }
        // (the blocks changing looked at while there is fire on them)
        FireBlockWatch.client = LUMPS.isEmpty() && FUEL.count == 0 && SIM.count() == 0 ? 0 : 1;
        buildNs = System.nanoTime() - nowNs;
        buildMsAvg += (buildNs / 1e6F - buildMsAvg) * 0.1F;
    }

    private static void fail(RuntimeException ex) {
        failed = true;
        GunFeel.LOGGER.error("[fire] NTM's fire's passes failed: NTM's own look until restart", ex);
        look = "ntm";
        clear();
    }

    // ---------------------------------------------------------------- a cheap random (xorshift64*)

    static final class Rng {
        private long s;

        Rng(long seed) {
            s = seed == 0 ? 1 : seed;
        }

        long nextLong() {
            s ^= s >>> 12;
            s ^= s << 25;
            s ^= s >>> 27;
            return s * 0x2545F4914F6CDD1DL;
        }

        /** 0..1 */
        float next() {
            return (nextLong() >>> 40) * 0x1.0p-24F;
        }

        float range(float a, float b) {
            return a + next() * (b - a);
        }

        int nextInt(int n) {
            return (int) ((nextLong() >>> 33) % n);
        }
    }
}
