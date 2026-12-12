package acup.gunfeel.fire;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.GunFeel;
import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.render.ShaderPacks;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

/**
 * NTM's fire drawn as glowing cubes, only the look: NTM's damage and burning are its own.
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
 * The cubes ({@link FireCubes}) move on the CPU and are drawn in one instanced draw, adding their light to the frame with
 * no sorting, after the solid world and the mobs and before everything laid over the frame later (water and glass, the
 * particles and NTM's clouds among them, the weather, the smoke): those in front cover it as they cover NTM's flames.
 * The fires light the world ({@link FireLight}) through our own block light ({@link FireBlockLight}). With a shader pack
 * on, NTM's own look (our cubes are not the pack's), and so on a card without OpenGL 3.3 (FireDraw).
 */
public final class VoxelFire {
    /** {@code new} this, {@code ntm} NTM's own, {@code off} none at all. */
    public static volatile String look = System.getProperty("ntmgunfeel.fireLook", "new");
    /** {@code auto}, {@code own} our own block light; {@code none}. (26.2's others, its GPU's and LambDynamicLights', are not here.) */
    public static volatile String light = System.getProperty("ntmgunfeel.fireLight", "auto");

    /** NTM's look taken away: ours drawn, or none; never with a shader pack. */
    public static boolean replacing() {
        return Feature.NTM_FIRE.on() && !"ntm".equals(look) && FireDraw.can() && !ShaderPacks.inUse();
    }

    static boolean drawing() {
        return replacing() && "new".equals(look);
    }

    /** Ours drawn (MixinFireLinger hands over the lingering fires only then). */
    public static boolean drawingCubes() {
        return drawing();
    }
    /** No fire at all: every NTM flame particle hidden. */
    public static boolean hideAll() {
        return "off".equals(look);
    }

    /** Our own block light (FireBlockLight). */
    static boolean ownLight() {
        return drawing() && !"none".equals(light);
    }

    /** Cubes at most: the demo's puddle is some 2000, a 6x6 phosphorus fire some 12000. */
    static final int MAX_CUBES = 65536, MAX_DARK = 8192;
    /** Cubes a second off a burning mob the size of the demo's (0.6 x 1.8: its sides and top 4.68 square blocks). */
    static final float MOB_CUBES = FireBurning.MOB_CUBES, MOB_AREA = FireBurning.MOB_AREA;
    /** Ticks a mob burns on after NTM's last flame in it (the server sends one a tick). */
    static final int MOB_TICKS = 10;

    /** The cubes: born here, moved and handed to the frame behind FireCubeSim (on the CPU now), drawn by FireDraw. */
    static final FireCubeSim SIM = new CpuCubes(MAX_CUBES, MAX_DARK);
    static final FireFuel FUEL = new FireFuel();
    static final FireRng RNG = new FireRng(0x5EEDL);
    /** The burning ground's own (ground() runs on the cubes' thread, while RNG is the render thread's). */
    private static final FireRng GROUND_RNG = new FireRng(0x6A0DL);
    /** The stream's (FireStreamClient's, FireStreamDrops', FireMuzzleLook's: on the cubes' thread too). */
    static final FireRng STREAM_RNG = new FireRng(0x57AEL);
    // the frame's stream begun on the cubes' thread (frameStart): not run again after the world is drawn
    private static boolean streamBegun;

    /** The fire's clock: seconds on screen, stopped while the game is paused. */
    static float clock;
    private static long lastNs;

    /** Inside FlameCreator.composeEffectClient (the flame is the client's own: the flamethrower's bullets). */
    public static int composing;
    /** Inside a flame bullet's client tick (MixinFireBullet): its flame is the stream's, FireStream's while ours is drawn. */
    public static int streaming;

    /** A client tick of NTM's bullet (MixinFireBullet): true if it is a flamethrower's (FireStream knows it then). */
    public static boolean bulletTick(EntityBulletBaseMK4 b) {
        return replacing() && FireStream.tick(b);
    }

    private VoxelFire() {
    }

    // ---------------------------------------------------------------- NTM's flames burning on mobs

    // a mob NTM's fire (or vanilla's) burns, its fire's cubes due (FireBurning.Fire)
    private static final class Burn extends FireBurning.Fire {
        // the game time each ramp was last seen in it (NTM's burning)
        final long[] seen = {Long.MIN_VALUE / 2, Long.MIN_VALUE / 2, Long.MIN_VALUE / 2};
        // vanilla's fire on it last seen (it burns as NTM's fire does)
        long vanilla = Long.MIN_VALUE / 2;
        // it died burning: its fire left where it lies; the entry kept (and not drawn) till the body goes, so that its
        // death's frames (vanilla's fire still on it) leave no more
        boolean died;
    }

    private static final Int2ObjectOpenHashMap<Burn> BURNING = new Int2ObjectOpenHashMap<>();

    /** NTM's flame particle type to a ramp: 1 balefire, 4 black fire, the rest NTM's fire. */
    static int ramp(int ntmType) {
        return ntmType == 1 ? FireCubes.BALEFIRE : ntmType == 4 ? FireCubes.BLACK : FireCubes.FIRE;
    }

    // how many of its last ticks' ways on from where it is a mob's flames may be (serverFlame)
    private static final double FLAME_LEAD = 6;

    /**
     * A flame particle the server sent (NTM's burning puts one a tick into a burning mob, at a random point of its
     * box where the server has it): if it is in a living thing, that thing burns with cubes and the particle is not to
     * be drawn (true). The thing's box here and where the server has it now (its client copy goes there over a few
     * ticks: a running, falling or thrown one is a block and more behind, and NTM's flames off it were drawn).
     */
    public static boolean serverFlame(World level, double x, double y, double z, int ntmType) {
        EntityLivingBase best = null;
        double bestD = Double.MAX_VALUE, m = 0.4;
        for (Object o : level.getEntitiesWithinAABB(EntityLivingBase.class, AxisAlignedBB.getBoundingBox(x - 4, y - 4, z - 4, x + 4, y + 4, z + 4))) {
            EntityLivingBase e = (EntityLivingBase) o;
            AxisAlignedBB b = e.boundingBox;
            // where it is going to
            if (e instanceof FireLerpTarget to && to.gunfeel$lerping())
                b = b.func_111270_a(b.getOffsetBoundingBox(to.gunfeel$lerpX() - e.posX, to.gunfeel$lerpY() - e.posY, to.gunfeel$lerpZ() - e.posZ));
            // and a tick on (the flame is sent in the server's tick of it, its new place after that tick)
            b = b.addCoord(e.motionX, e.motionY, e.motionZ);
            // and on the way it went here the last tick, so many ticks: the server's copy is ahead of where this one
            // goes to as well (its places are sent some ticks apart)
            b = b.func_111270_a(b.getOffsetBoundingBox((e.posX - e.prevPosX) * FLAME_LEAD, (e.posY - e.prevPosY) * FLAME_LEAD, (e.posZ - e.prevPosZ) * FLAME_LEAD));
            if (!(x > b.minX - m && x < b.maxX + m && y > b.minY - m && y < b.maxY + m && z > b.minZ - m && z < b.maxZ + m)) continue;
            double dx = e.posX - x, dz = e.posZ - z, d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best == null) return false;
        Burn b = BURNING.get(best.getEntityId());
        if (b == null) BURNING.put(best.getEntityId(), b = new Burn());
        b.seen[ramp(ntmType)] = level.getTotalWorldTime();
        return true;
    }

    /**
     * Vanilla's fire on an entity about to be drawn (MixinEntityFireLook): it burns with cubes instead; true when
     * vanilla's is then not to be drawn.
     */
    public static boolean vanillaBurning(Entity e) {
        World level = e.worldObj;
        // (a mob drawn in a screen, with the level not its own, or none)
        if (level == null || level != Minecraft.getMinecraft().theWorld || !replacing()) return false;
        // a look with no fire: none
        if (!drawing()) return hideAll();
        Burn b = BURNING.get(e.getEntityId());
        if (b == null) BURNING.put(e.getEntityId(), b = new Burn());
        b.vanilla = level.getTotalWorldTime();
        return true;
    }

    private static final boolean[] on = new boolean[3];

    // ---------------------------------------------------------------- lumps of burning fuel stuck on bodies (StickyFuel)

    /** Cubes a second off a lump: a sixth of the demo's burning mob. */
    static final float LUMP_CUBES = MOB_CUBES / 6F;
    /** A body with lumps on it burns all over at this much of its rate (the fire is where the lumps are). */
    static final float LUMPED_BODY = FireBurning.LUMPED_BODY;

    private static final class Lumps {
        // per lump (L floats): x, y, z in the body's frame (StickyFuel's), its ramp, its part (an index in parts, -1
        // none), which of the parts so named, its place along the part's edges
        static final int L = 9;
        float[] at = new float[0];
        String[] parts = new String[0];
        int n;
        float carry;
    }

    // ---------------------------------------------------------------- bodies as drawn (FireBody)

    private static final Int2ObjectOpenHashMap<Object> BODIES = new Int2ObjectOpenHashMap<>();
    private static final Object NO_BODY = new Object();
    private static final double[] PT = new double[6], MID = new double[3];

    // a body's parts this frame (once for its burning and its lumps); null: its hitbox
    private static FireBody body(EntityLivingBase e) {
        Object b = BODIES.get(e.getEntityId());
        if (b == null) {
            FireBody fb = FireBody.of(acup.gunfeel.ModelHits.worldBoxes(e));
            BODIES.put(e.getEntityId(), b = fb == null ? NO_BODY : fb);
        }
        return b == NO_BODY ? null : (FireBody) b;
    }

    private static final Int2ObjectOpenHashMap<Lumps> STUCK = new Int2ObjectOpenHashMap<>();

    /** The server told the lumps on a body now (StickyFuelPayload); none: it has none left. */
    public static void stuck(StickyFuelPayload p) {
        // with a shader pack no lumps are drawn and lumps() never drops the bodies gone: none kept
        if (ShaderPacks.inUse()) return;
        int w = StickyFuelPayload.BYTES, n = p.lumps().length / w;
        if (n == 0) {
            STUCK.remove(p.entity());
            return;
        }
        Lumps l = STUCK.get(p.entity());
        if (l == null) STUCK.put(p.entity(), l = new Lumps());
        l.at = new float[n * Lumps.L];
        l.parts = p.parts().toArray(new String[0]);
        l.n = n;
        byte[] b = p.lumps();
        for (int i = 0; i < n; i++) {
            int o = i * w, j = i * Lumps.L;
            l.at[j] = b[o] / 127F;
            l.at[j + 1] = (b[o + 1] + 128) / 255F;
            l.at[j + 2] = b[o + 2] / 127F;
            l.at[j + 3] = b[o + 3] == StickyLumps.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE;
            l.at[j + 4] = b[o + 4] >= 0 && b[o + 4] < l.parts.length ? b[o + 4] : -1;
            l.at[j + 5] = b[o + 5];
            for (int k = 0; k < 3; k++) l.at[j + 6 + k] = (b[o + 6 + k] & 0xFF) / 255F;
        }
    }

    // each lump a small fire of its own on the body: cubes off it outwards and up; on the model's part it hit when the
    // body's pose is known (it goes with that arm or leg), else on the body's frame
    private static void lumps(World level, float dt, float partial) {
        if (dt <= 0F) return;
        Minecraft mc = Minecraft.getMinecraft();
        boolean firstPerson = mc.gameSettings.thirdPersonView == 0;
        for (var it = STUCK.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var en = it.next();
            Lumps l = en.getValue();
            if (!(level.getEntityByID(en.getIntKey()) instanceof EntityLivingBase e) || !e.isEntityAlive()) {
                it.remove();
                continue;
            }
            if (firstPerson && e == mc.renderViewEntity) continue;
            Vec3d p = feet(e, partial);
            float yaw = lerpDegrees(partial, e.prevRenderYawOffset, e.renderYawOffset), w = e.width, h = e.height;
            if (!inView(p.x(), p.y() + h * 0.5, p.z(), Math.max(w, h))) continue;
            float day = sky(level, p.x(), p.y() + h * 0.9, p.z()) * daylight;
            // (the LOD: far off bigger and fewer, FireLod)
            float lod = FireLod.size(FireLod.LUMP, p.x(), p.y() + h * 0.5, p.z());
            l.carry += LUMP_CUBES * l.n * dt * density() / (lod * lod);
            int k = (int) l.carry;
            l.carry -= k;
            FireBody body = drawing() ? body(e) : null;
            // the lumps of fuel themselves, seen under their flames
            for (int i = 0; i < l.n; i++) {
                int j = i * Lumps.L, part = body != null && l.at[j + 4] >= 0 ? body.find(l.parts[(int) l.at[j + 4]], (int) l.at[j + 5]) : -1;
                if (part >= 0) body.at(part, l.at[j + 6], l.at[j + 7], l.at[j + 8], PT);
                else {
                    Vec3d at = StickyLumps.world(l.at[j], l.at[j + 1], l.at[j + 2], p.x(), p.y(), p.z(), yaw, w, h);
                    PT[0] = at.x();
                    PT[1] = at.y();
                    PT[2] = at.z();
                }
                // (far off one in lod² kept, bigger, the rest shrunk away each at its distance)
                float held = FireLod.held(lod, FireMuzzleLook.hash(en.getIntKey(), i, 7));
                if (held > 0F) sized(SIM.spawn(PT[0], PT[1], PT[2], 0F, 0F, 0F, 1F, p.y(), (int) l.at[j + 3], 0F, 0F, day, LUMP_HELD), held);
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
                    Vec3d at = StickyLumps.world(l.at[j], l.at[j + 1], l.at[j + 2], p.x(), p.y(), p.z(), yaw, w, h);
                    ax = at.x();
                    ay = at.y();
                    az = at.z();
                    cx = p.x();
                    cz = p.z();
                }
                // out from the body's (the part's) axis
                double ox = ax - cx, oz = az - cz, r = Math.sqrt(ox * ox + oz * oz);
                float nx = r > 1e-3 ? (float) (ox / r) : 0F, nz = r > 1e-3 ? (float) (oz / r) : 0F;
                sized(SIM.spawn(ax + RNG.range(-0.05F, 0.05F), ay + RNG.range(-0.05F, 0.05F), az + RNG.range(-0.05F, 0.05F), nx * 0.3F,
                        RNG.range(0.5F, 1.0F) + Math.max(0F, up), nz * 0.3F, RNG.range(0.35F, 0.8F), p.y(), (int) l.at[j + 3], RNG.next() * 100F, 1F, day), lod);
            }
        }
    }

    // the demo's burning mob: evenly over its model's outer skin when its pose is known (FireBody.even), else off its
    // hitbox's four sides and top; outwards and up
    private static void mobs(World level, float dt, float partial) {
        long now = level.getTotalWorldTime();
        Minecraft mc = Minecraft.getMinecraft();
        boolean firstPerson = mc.gameSettings.thirdPersonView == 0;
        for (var it = BURNING.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var en = it.next();
            Burn b = en.getValue();
            Entity e = level.getEntityByID(en.getIntKey());
            // vanilla's fire burns as NTM's fire
            int active = 0;
            for (int t = 0; t < 3; t++) on[t] = now - b.seen[t] <= MOB_TICKS;
            on[FireCubes.FIRE] |= now - b.vanilla <= MOB_TICKS;
            for (boolean o : on) if (o) active++;
            if (e == null || !e.isEntityAlive() || active == 0) {
                // a body that died burning: its fire burns down where it lies a second or two
                if (e instanceof EntityLivingBase le && !le.isEntityAlive() && active > 0 && !b.died && drawing() && !(firstPerson && e == mc.renderViewEntity)) {
                    int r = on[FireCubes.FIRE] ? FireCubes.FIRE : on[FireCubes.BALEFIRE] ? FireCubes.BALEFIRE : FireCubes.BLACK;
                    Corpse c = new Corpse();
                    Vec3d p = feet(e, partial);
                    c.x = p.x();
                    c.y = p.y();
                    c.z = p.z();
                    c.w = e.width;
                    c.h = e.height;
                    c.ramp = r;
                    c.life = RNG.range(1F, 2F);
                    CORPSES.add(c);
                    impact(c.x, c.y, c.z);
                    b.died = true;
                }
                if (!b.died || e == null) it.remove();
                continue;
            }
            Vec3d p = feet(e, partial);
            float w = e.width, h = e.height;
            if (firstPerson && e == mc.renderViewEntity) continue;
            float day = sky(level, p.x(), p.y() + h * 0.9, p.z()) * daylight;
            // vanilla's fire on an entity lights through ours too
            FireLight.candidate(p.x(), p.y() + h * 0.6, p.z(), 1.5, on[FireCubes.FIRE] || !on[FireCubes.BALEFIRE] ? FireCubes.FIRE : FireCubes.BALEFIRE);
            // out of the view and its margin no cubes; back in it, those a second's fire would have now (aged)
            if (!inView(p.x(), p.y() + h * 0.5, p.z(), Math.max(w, h))) {
                b.inView = false;
                continue;
            }
            double ex = p.x() - FireLod.viewX, ey = p.y() + h * 0.5 - FireLod.viewY, ez = p.z() - FireLod.viewZ;
            float size = FireLod.size(FireLod.BODY, ex * ex + ey * ey + ez * ez);
            FireBurning.due(b, w, h, size, density(), STUCK.containsKey(en.getIntKey()), dt);
            FireBody body = b.due + b.aged > 0 && e instanceof EntityLivingBase le ? body(le) : null;
            FireBurning.emit(b, on, active, p.x(), p.y(), p.z(), w, h, day, size, body, e.getEntityId(), now, SIM, RNG, clock,
                    null);
        }
    }

    /** where a body stands as it is drawn now: its feet */
    private static Vec3d feet(Entity e, float partial) {
        return new Vec3d(e.lastTickPosX + (e.posX - e.lastTickPosX) * partial, e.lastTickPosY + (e.posY - e.lastTickPosY) * partial - e.yOffset + e.ySize,
                e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partial);
    }

    private static float lerpDegrees(float t, float a, float b) {
        return a + t * net.minecraft.util.MathHelper.wrapAngleTo180_float(b - a);
    }

    // a flame cube: new ({@code age} below 0), or {@code age} seconds into its life (warmed up)
    private static void cube(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float day, float age) {
        cube(x, y, z, vx, vy, vz, life, floor, ramp, day, age, 1);
    }

    // (size: cubes a side, FireLod's: a day's burning zombies were a third of the fire's cubes)
    private static void cube(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float day, float age, float size) {
        boolean put = age < 0F ? SIM.spawn(x, y, z, vx, vy, vz, life, floor, ramp, RNG.next() * 100F, 1F, day)
                : SIM.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, RNG.next() * 100F, 1F, day, age, clock);
        sized(put, size);
    }

    /** The last cube born sized {@code s} (FireLod's), if it was born and is not one. */
    static void sized(boolean born, float s) {
        SIM.sized(born, s);
    }

    // ---------------------------------------------------------------- the view

    // the view this frame and how wide it is computed: its corners and 25° more all round (no fire's
    // cubes made out of sight; one coming into it has those it would have by now at once, the budget allowing, and the
    // margin warms it a little before it is on the screen)
    // (where the eye is: FireLod's viewX, viewY, viewZ, core's distances)
    static final double MARGIN = Math.toRadians(25);

    private static void view(Minecraft mc, double x, double y, double z, Vector3f look) {
        FireLod.viewX = x;
        FireLod.viewKnown = true;
        FireLod.viewY = y;
        FireLod.viewZ = z;
        FireLod.lookX = look.x;
        FireLod.lookY = look.y;
        FireLod.lookZ = look.z;
        double v = Math.toRadians(mc.gameSettings.fovSetting) * 0.5;
        double aspect = mc.displayHeight <= 0 ? 16.0 / 9.0 : (double) mc.displayWidth / mc.displayHeight;
        // (a sprint's or a bow's wider view is within the margin)
        double corner = Math.atan(Math.tan(v) * Math.sqrt(1 + aspect * aspect));
        FireLod.viewCos = Math.cos(Math.min(Math.PI, corner + MARGIN));
        // the cubes' cone: the corner and 12° (a sprint's wider view); none from a right angle on
        double cone = corner + Math.toRadians(12);
        if (SIM instanceof CpuCubes c) c.cubes().cone2 = cone >= Math.PI / 2 ? 0F : (float) (Math.cos(cone) * Math.cos(cone));
    }

    /** Whether a thing {@code r} across at a place is in the view or its margin this frame (FireLod.inView). */
    static boolean inView(double x, double y, double z, double r) {
        return FireLod.inView(x, y, z, r);
    }

    // a body that died burning: where it lay, its fire burning down (no damage: the look only)
    private static final class Corpse {
        double x, y, z;
        float w, h, age, life, carry;
        int ramp;
    }

    private static final java.util.List<Corpse> CORPSES = new java.util.ArrayList<>();

    private static void corpses(World level, float dt) {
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
                sized(SIM.spawn(c.x + RNG.range(-half, half), c.y + FireCubes.LIFT + RNG.range(0F, top), c.z + RNG.range(-half, half), RNG.range(-0.15F, 0.15F),
                        RNG.range(0.4F, 1.0F), RNG.range(-0.15F, 0.15F), RNG.range(0.35F, 0.8F) * (0.5F + 0.5F * k), c.y, c.ramp, RNG.next() * 100F, 1F, day), lod);
        }
    }

    // ---------------------------------------------------------------- NTM's lingering fires

    // a lingering fire of NTM's, as the client draws it (FirePuddle, core's)
    private static final class Puddle extends FirePuddle {
    }

    /** Seconds a lingering fire takes to burn up from where it was laid to its full size, hit once. */
    static final float SPREAD = FirePuddle.SPREAD;

    static float spread(float out, float tau) {
        return FirePuddle.spread(out, tau);
    }

    static float smooth(float x) {
        return FirePuddle.smooth(x);
    }

    // a lingering fire's time into it, seconds (its hits bring it on)
    private static float tau(Puddle p, long now) {
        return p.tau(now);
    }

    /** A bullet of the stream hit there (FireStream): the lingering fires it is in burn up the faster. */
    static void fed(double x, double y, double z) {
        for (Puddle p : PUDDLES.values()) {
            double r = p.w / 2.0 + 0.5;
            if (Math.abs(x - p.x) <= r && Math.abs(z - p.z) <= r && Math.abs(y - p.y) <= p.h / 2.0 + 1.5) p.hits++;
        }
    }

    private static final Int2ObjectOpenHashMap<Puddle> PUDDLES = new Int2ObjectOpenHashMap<>();

    static int puddleRamp(int type) {
        return FirePuddle.ramp(type);
    }

    static float firstFuel(float width) {
        return FirePuddle.firstFuel(width);
    }

    static float puddleRise(float width) {
        return FirePuddle.rise(width);
    }

    /** The open sky over a place, 0..1 (its sky light), for its cubes' day. */
    static float sky(World level, double x, double y, double z) {
        return FireWorld.of(level).sky(x, y, z);
    }

    /** The sky's light this frame, 0 at night to 1 at noon (rain dims it): times a place's sky, its cubes' day. */
    static float daylight = 1F;

    // ---------------------------------------------------------------- out of sight, first seen

    // NTM's lingering fires and bullets the client knows of. A mod skipping the client ticks of what is out of sight would
    // skip theirs: a fire off screen went out (its puddle let go two ticks on) and grew back from nothing when it was seen
    // again, a stream's bullet was first seen mid-flight. Each client tick those whose own tick did not run are ticked
    // here, so a fire burns on out of sight as in it.
    private static final Int2ObjectOpenHashMap<Entity> KNOWN = new Int2ObjectOpenHashMap<>();
    /** The sweeps of KNOWN so far: a puddle or bullet ticked since the last has this. */
    static int sweep;

    /** A client tick of NTM's lingering fire: its own (MixinFireLinger) or, out of sight, ours (unseen). */
    public static void linger(EntityFireLingering e) {
        KNOWN.putIfAbsent(e.getEntityId(), e);
        // (NTM's own watched numbers: 10 its type, 11 and 12 its square's width and height)
        puddle(e, e.getDataWatcher().getWatchableObjectFloat(11), e.getDataWatcher().getWatchableObjectFloat(12), e.getType());
        Puddle p = PUDDLES.get(e.getEntityId());
        if (p != null) p.swept = sweep;
    }

    private static void joined(EntityJoinWorldEvent e) {
        if (!e.world.isRemote || !replacing()) return;
        Entity en = e.entity;
        if (en instanceof EntityFireLingering || en instanceof EntityBulletBaseMK4) KNOWN.put(en.getEntityId(), en);
    }

    // the client tick's end: those of KNOWN whose own tick did not run since the last sweep (out of sight)
    private static void unseen(World level) {
        for (var it = KNOWN.values().iterator(); it.hasNext();) {
            Entity e = it.next();
            // A spawn and its removal can arrive before the first client tick (a close flame hit). The stream
            // still needs that flight; forgetting it here left the nozzle empty for gas within one server step.
            if (e.isDead && e.worldObj == level && e instanceof EntityBulletBaseMK4 b && !FireStream.ticked(b))
                FireStream.tick(b);
            if (e.isDead || e.worldObj != level) {
                it.remove();
                continue;
            }
            if (e instanceof EntityFireLingering f) {
                Puddle p = PUDDLES.get(e.getEntityId());
                if (p == null || p.swept != sweep) linger(f);
            } else if (e instanceof EntityBulletBaseMK4 b && !FireStream.ticked(b)) {
                // not a flame bullet (its kind known): not followed
                if (!FireStream.tick(b) && b.getBulletConfig() != null) it.remove();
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

    // the burning ground of fires first seen already burning: each cell's cubes as they would be by now (its births a
    // second times their life, each that far into it), WARM a frame at most
    private static void warmUp() {
        FireGround.warmLeft = FireGround.WARM;
        float inv = 1F / FireFuel.PER_BLOCK;
        for (Puddle p : PUDDLES.values()) {
            if (!p.warm) continue;
            for (; p.warmed < p.ground && FireGround.warmLeft > 0; p.warmed++) {
                int i = FUEL.find(p.keys[p.warmed]);
                // (out of the view: warmed as it comes into it, ground)
                if (i < 0 || FUEL.fuel[i] <= 0.02F || !inView((FUEL.cx[i] + 0.5) * inv, FUEL.y[i], (FUEL.cz[i] + 0.5) * inv, 0.2)) continue;
                warmCell(i, RNG);
                FUEL.seen[i] = 1;
            }
            if (p.warmed >= p.ground) p.warm = false;
        }
    }

    // a cell's cubes as they are while it burns (FireGround.warmCell)
    private static void warmCell(int i, FireRng rng) {
        FireGround.warmCell(FUEL, i, SIM, rng, daylight, clock);
    }

    /** A client tick of NTM's lingering fire (its own is not run: MixinFireLinger). */
    public static void puddle(Entity e, float width, float height, int type) {
        World level = e.worldObj;
        Puddle p = PUDDLES.get(e.getEntityId());
        if (p == null) PUDDLES.put(e.getEntityId(), p = new Puddle());
        long now = level.getTotalWorldTime();
        p.tick = now;
        if (p.putOut) return;
        boolean fresh = p.ramp < 0 && p.n == 0 && p.laid == 0;
        if (fresh) p.born = now;
        // first seen already burning (no bullet or body ended near it just now: it came into the client's sight, the
        // game was joined): burnt up at once, its cubes as they would be by now (warmUp), not grown from nothing
        if (fresh && !impactNear(e.posX, e.posY, e.posZ)) {
            p.born = now - 40;
            p.warm = true;
            p.wallWarm = true;
            p.warmed = 0;
        }
        if (fresh || Math.abs(p.ex - e.posX) + Math.abs(p.ez - e.posZ) > 0.05 || now - p.laid >= 20 || p.w != width) {
            p.ramp = puddleRamp(type);
            if (p.ramp >= 0) lay(p, e, level, width, height, fresh);
            p.laid = now;
        }
        if (p.ramp < 0) return;
        p.burn(FUEL, clock, now);
    }

    // its cells: the ground under each block of its square (NTM's flames go down to it the same way), not on water,
    // not over a drop; the first time, its fuel
    private static void lay(Puddle p, Entity e, World level, float width, float height, boolean fresh) {
        p.x = p.ex = e.posX;
        p.y = e.posY;
        p.z = p.ez = e.posZ;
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
        wall(p, level, width);
        double hi = p.y + reach, lo = p.broken ? p.y - 0.25 : p.y - reach;
        for (int bx = bx0; bx <= bx1; bx++) for (int bz = bz0; bz <= bz1; bz++) {
            double g0 = groundAt(level, bx + 0.5, bz + 0.5, hi, lo);
            // a column whose top is not one flat face (a stair's, a fence's, a pane's, the side of a slab or of a
            // machine): the ground under each cell of it
            boolean uneven = false;
            for (int q = 0; q < 4 && !uneven; q++) {
                double g = groundAt(level, bx + ((q & 1) == 0 ? 0.0625 : 0.9375), bz + ((q & 2) == 0 ? 0.0625 : 0.9375), hi, lo);
                uneven = Double.isNaN(g) != Double.isNaN(g0) || !Double.isNaN(g) && Math.abs(g - g0) > 1e-3;
            }
            if (!uneven && Double.isNaN(g0)) continue;
            float open = sky(level, bx + 0.5, (Double.isNaN(g0) ? p.y : g0) + 0.5, bz + 0.5);
            for (int i = 0; i < c; i++) for (int j = 0; j < c; j++) {
                int cx = bx * c + i, cz = bz * c + j;
                double ux = (cx + 0.5) / c - p.x, uz = (cz + 0.5) / c - p.z;
                float weight = FireFuel.blot(ux, uz, half, cx, cz, seed);
                if (weight < 0F) continue;
                double ground = uneven ? groundAt(level, (cx + 0.5) / c, (cz + 0.5) / c, hi, lo) : g0;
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
        if (!p.held) p.held = holds(level, p);
    }

    /** How far round its square a block still holds a fire up (the server's: FireSupport.TOUCH). */
    private static final double TOUCH = 0.05;

    // whether a block holds it up: NTM's square of it (x and z width/2 round it, y to y + height), TOUCH round
    private static boolean holds(World level, Puddle p) {
        double w = p.w / 2.0 + TOUCH;
        return FireWorld.of(level).touches(p.ex - w, p.y - TOUCH, p.ez - w, p.ex + w, p.y + p.h + TOUCH, p.ez + w);
    }

    // a lingering fire whose ground or wall was broken: its cells and the cubes off them gone at once (the server puts
    // NTM's out: FireSupport)
    private static void putOut(Puddle p) {
        p.putOut = true;
        FUEL.dropKeys(p.keys, p.n);
        double r = p.w / 2.0 + 0.3;
        // (and the rest of its colour there: a wall's foot, cells laid before it was last laid)
        FUEL.dropIn(Math.min(p.x, p.ex) - r, Math.min(p.y, p.foot) - Math.max(1.0, p.h) - 0.1, Math.min(p.z, p.ez) - r, Math.max(p.x, p.ex) + r,
                Math.max(p.top, p.y) + 0.5, Math.max(p.z, p.ez) + r, p.ramp);
        SIM.killIn(Math.min(p.x, p.ex) - r, Math.min(p.y, p.foot) - Math.max(1.0, p.h) - 0.1, Math.min(p.z, p.ez) - r, Math.max(p.x, p.ex) + r,
                Math.max(p.top, p.y) + 3, Math.max(p.z, p.ez) + r, p.ramp);
        p.n = p.ground = 0;
    }

    private static float jitter(int cx, int cz, long seed) {
        return FirePuddle.jitter(cx, cz, seed);
    }

    private static int wallCells(float width) {
        return FirePuddle.wallCells(width);
    }

    // whether a lingering fire is at a wall: a side face of a block's collision shape where it is (a ray across it from
    // outside meets one there: a full block's, a fence's, a pane's, a machine's of NTM whose sides sit in from its
    // block's); then the way out of it and the ground under it there
    private static void wall(Puddle p, World level, float width) {
        p.wall = false;
        FireWorld world = FireWorld.of(level);
        int face = -1;
        double ax = p.x, ay = p.y + 0.05, az = p.z, onX = 0, onZ = 0;
        // NTM's put inside a shape (a machine of NTM's: the first bullet's hit, before its cells took bullets): on the
        // face nearest it
        boolean in = world.inside(ax, ay, az);
        double out = in ? 0.8 : 0.3, best = in ? 0.8 * 0.8 : 0.15 * 0.15;
        for (int d : SIDES) {
            int sx = FireWorld.stepX(d), sz = FireWorld.stepZ(d);
            RayHit h = world.clip(ax - sx * out, ay, az - sz * out, ax + sx * 0.3, ay, az + sz * 0.3, WorldView.FLUID_NONE);
            if (!h.block || h.inside || h.face != (d ^ 1)) continue;
            double q = (h.x - ax) * (h.x - ax) + (h.y - ay) * (h.y - ay) + (h.z - az) * (h.z - az);
            if (q <= best) {
                best = q;
                face = h.face;
                onX = h.x;
                onZ = h.z;
            }
        }
        if (face >= 0) {
            p.wall = true;
            p.nx = FireWorld.stepX(face);
            p.nz = FireWorld.stepZ(face);
            if (in) {
                p.x = onX + p.nx * 0.01;
                p.z = onZ + p.nz * 0.01;
            }
            double ox = p.x + p.nx * 0.3, oz = p.z + p.nz * 0.3;
            RayHit h = world.clip(ox, p.y + 0.05, oz, ox, p.y - 6, oz, WorldView.FLUID_ANY);
            p.foot = h.block && !h.inside ? h.y : p.y - 6;
            faceMask(p, level);
            // NTM's napalm (2.5 wide) and balefire (3) stick; diesel (2) runs off; the big ones (the Daybreaker's) are blasts
            p.sticky = width >= 2.4F && width < 5F;
        }
    }

    // the sides looked to, in 26.2's order: north, east, south, west
    private static final int[] SIDES = {2, 5, 3, 4};

    // the ground down a column (NaN: none, the column's top inside a block, as a fire at a wall: never in the wall; or water)
    private static double groundAt(World level, double x, double z, double hi, double lo) {
        FireWorld world = FireWorld.of(level);
        RayHit hit = world.clip(x, hi, z, x, lo, z, WorldView.FLUID_ANY);
        if (!hit.block || hit.inside || world.fluid(hit.bx, hit.by, hit.bz)) return Double.NaN;
        // (fire on what is seen)
        return world.surface(hit.bx, hit.by, hit.bz, x, hit.y, z);
    }

    // a fire at a wall: its fuel run down to the foot burns there, along the wall (more for diesel, which does not stick)
    private static void footCells(Puddle p, World level, float width, boolean fresh, float base, float rise, long seed) {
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
            if (FireWorld.of(level).inside(wx, p.foot + 0.05, wz)) continue;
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
    private static void walls(World level, float dt) {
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
            float g = smooth(tau(p, level.getTotalWorldTime()) / SPREAD), wide = 0.3F + 0.7F * g;
            float rate = (p.sticky ? 220F : 70F) * p.w * (0.15F + 0.85F * g) * density();
            // first seen already burning: its cubes as they are a while into it (warm)
            if (p.wallWarm && FireGround.warmLeft > 0) {
                p.wallWarm = false;
                int n = (int) (rate * WALL_LIFE);
                for (int i = 0; i < n && FireGround.warmLeft > 0; i++, FireGround.warmLeft--) wallCube(p, wide, g, day, RNG.next());
            }
            p.carry += rate * dt;
            int k = (int) p.carry;
            p.carry -= k;
            for (int i = 0; i < k; i++) wallCube(p, wide, g, day, -1F);
            // Thick fuel's drops come from FireLumps; another client source would leave unburning, harmless lumps.
        }
    }

    /** The colour (its ramp's age) a lump of thick fuel is drawn in: yellow going orange. */
    static final float LUMP_HELD = FireDrawnLump.HELD;
    /** Cubes a second off a lump lying: its own small fire. */
    static final float LUMP_FIRE = FireDrawnLump.FIRE;
    /** Lumps kept at most. */
    static final int LUMPS_MOST = 600;

    // a lump of thick fuel the server told of (FireLumps), as drawn (FireDrawnLump, core's): the block it lies on and the
    // one it is in
    static final class Lump extends FireDrawnLump {
        long on, in;
    }

    private static final Int2ObjectOpenHashMap<Lump> LUMPS = new Int2ObjectOpenHashMap<>();
    private static World lumpsLevel;

    /**
     * The server told what became of the lumps of thick fuel the player sees this tick (FireLumpsPayload;
     * the lumps were the client's own picture, hurting nothing, outliving the fire, left on a broken block): born
     * (falling, or lying where a piece of the stream hit), landed, gone.
     */
    public static void lumps(FireLumpsPayload p) {
        World level = Minecraft.getMinecraft().theWorld;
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
            l.ramp = e.kind() == StickyLumps.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE;
            if (l.face >= 0 && !l.sliding) {
                l.on = block(e.x() - FireWorld.stepX(l.face) * 0.05, e.y() - FireWorld.stepY(l.face) * 0.05, e.z() - FireWorld.stepZ(l.face) * 0.05);
                l.in = block(e.x(), e.y() + 0.01, e.z());
                // (told again: as new)
                l.born = clock;
            }
            l.day = sky(level, l.x, l.y + 0.1, l.z) * daylight;
        }
    }

    private static long block(double x, double y, double z) {
        return PosLong.block(FireWorld.floor(x), FireWorld.floor(y), FireWorld.floor(z));
    }

    // a word from the server on a lump (FireDrawnLump.event)
    static void lumpEvent(Lump l, FireLumpsPayload.Event e, boolean fresh) {
        l.event(e.x(), e.y(), e.z(), e.vx(), e.vy(), e.vz(), e.face(), e.type() == FireLumpsPayload.SLIDING, fresh);
    }

    // a lump's colour flickering about {@code held} (FireDrawnLump.glow)
    private static float lumpGlow(float seed, float held) {
        return FireDrawnLump.glow(seed, held, clock);
    }

    // the lumps of thick fuel the server told of: falling as its do (FireLumps.fall) till it says where they landed;
    // lying, each seen under its own small fire (its hot bits stay seen, not only flame), flickering,
    // redder as it burns on, till the server says it is gone (with the lingering fire it lies in at the latest)
    private static void fuelLumps(World level, float dt) {
        if (dt <= 0F) return;
        if (level != lumpsLevel) {
            LUMPS.clear();
            lumpsLevel = level;
        }
        FireWorld world = FireWorld.of(level);
        FireCubes.Walls solids = world.solids();
        for (var it = LUMPS.values().iterator(); it.hasNext();) {
            Lump l = it.next();
            if (clock < l.born || !world.hasChunk(FireWorld.floor(l.motion.x) >> 4, FireWorld.floor(l.motion.z) >> 4)) {
                it.remove();
                continue;
            }
            l.advance(dt, solids);
            if (l.face < 0 || l.sliding) {
                if (inView(l.x, l.y, l.z, 0.5))
                    sized(SIM.spawn(l.x, l.y, l.z, 0F, 0F, 0F, 1F, l.y - 1, l.ramp, 0F, 0F, l.day, lumpGlow(l.seed, LUMP_HELD)), FireLod.size(FireLod.LUMP, l.x, l.y, l.z));
                lumpFlames(l, dt);
                continue;
            }
            if (!inView(l.x, l.y, l.z, 1.0)) continue;
            boolean up = l.face == 1;
            float nx = 0F, nz = 0F;
            if (!up) {
                nx = FireWorld.stepX(l.face);
                nz = FireWorld.stepZ(l.face);
            }
            double ly = up ? l.y + FireCubes.LIFT : l.y, floor = up ? l.y : l.y - 2;
            float burnt = Math.min(1F, (clock - l.born) / 20F);
            sized(SIM.spawn(l.x, ly, l.z, 0F, 0F, 0F, 1F, floor, l.ramp, 0F, 0F, l.day, lumpGlow(l.seed, LUMP_HELD + 0.12F * burnt)),
                    FireLod.size(FireLod.LUMP, l.x, ly, l.z));
            lumpFlames(l, dt);
        }
    }

    // a lump's own small fire into the pool, far off bigger and fewer (FireDrawnLump.flames)
    private static void lumpFlames(Lump l, float dt) {
        l.flames(SIM, RNG, dt, density(), true);
    }

    // ---------------------------------------------------------------- blocks changed (FireBlockWatch)

    private static final it.unimi.dsi.fastutil.longs.LongArrayList CHANGED = new it.unimi.dsi.fastutil.longs.LongArrayList();
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet CHANGED_SET = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

    // blocks changed since the last frame (the game's packets, before it): the lumps lying on or in one go, the fire on
    // it at once (its cells, its cubes), the lingering fires over it laid again on what is there now (a
    // broken burning block's fire burnt on in the air)
    private static void changed(World level) {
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
            int bx = PosLong.blockX(at), by = PosLong.blockY(at), bz = PosLong.blockZ(at);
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
        FUEL.dropOn(CHANGED_SET);
        SIM.killOver(CHANGED_SET);
        for (var it = PUDDLES.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var en = it.next();
            Puddle p = en.getValue();
            if (p.ramp < 0) continue;
            double r = p.w / 2.0 + 1.5, lo = Math.min(p.y, p.foot) - Math.max(1.0, p.h) - 1, hi = Math.max(p.top, p.y) + 1;
            if (x1 + 1 < p.x - r || x0 > p.x + r || z1 + 1 < p.z - r || z0 > p.z + r || y1 + 1 < lo || y0 > hi) continue;
            boolean near = false;
            for (long at : CHANGED_SET) {
                int x = PosLong.blockX(at), y = PosLong.blockY(at), z = PosLong.blockZ(at);
                if (x + 1 >= p.x - r && x <= p.x + r && z + 1 >= p.z - r && z <= p.z + r && y + 1 >= lo && y <= hi) {
                    near = true;
                    break;
                }
            }
            if (!near || p.putOut) continue;
            if (p.held && !holds(level, p)) {
                putOut(p);
                continue;
            }
            if (KNOWN.get(en.getIntKey()) instanceof EntityFireLingering e && !e.isDead) {
                p.broken = true;
                lay(p, e, level, p.w, p.h, false);
                p.laid = level.getTotalWorldTime();
            }
        }
    }

    /** A wall fire's cubes' mean life (s). */
    private static final float WALL_LIFE = 0.7F;

    // a cube of a wall's fire, on its face only (where the wall is behind it: none past a hanging block's sides or
    // under it), a few tries; {@code age} below 0 a new one, else that much (0..1) into its life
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
            sized(age < 0F ? SIM.spawn(px, y, pz, vx, vy, vz, life, p.foot, p.ramp, RNG.next() * 100F, 1F, day)
                    : SIM.spawnAged(px, y, pz, vx, vy, vz, life, p.foot, p.ramp, RNG.next() * 100F, 1F, day, age * life, clock), lod);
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
    private static void faceMask(Puddle p, World level) {
        int cols = (int) Math.ceil(p.w * 8) + 1;
        if (p.mask == null || p.mask.length < cols) {
            p.mask = new long[cols];
            p.bottom = new double[cols];
            p.footOk = new boolean[cols];
        }
        p.cols = cols;
        p.maskTop = p.y + 0.5;
        int rows = (int) Math.max(1, Math.min(64, Math.ceil((p.maskTop - p.foot) * 8))), hit = 4;
        FireWorld world = FireWorld.of(level);
        for (int c = 0; c < cols; c++) {
            double u = (c + 0.5) / 8 - p.w / 2.0;
            double bx = p.x - p.nx * 0.06 + p.nz * u, bz = p.z - p.nz * 0.06 - p.nx * u;
            long m = 0;
            for (int r = 0; r < rows; r++) if (world.inside(bx, p.maskTop - (r + 0.5) / 8, bz)) m |= 1L << r;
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

    private static void puddles(World level) {
        long now = level.getTotalWorldTime();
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
    private static void ground(float dt, FireRng rng) {
        FireGround.ground(FUEL, SIM, rng, dt, daylight, clock, null);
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
        }
    }

    /** Fewer cubes born as the pool fills (from three quarters full to full). */
    static float density() {
        return SIM.density();
    }

    // ---------------------------------------------------------------- the frame

    private static boolean failed;

    public static void init() {
        VoxelFire events = new VoxelFire();
        FMLCommonHandler.instance().bus().register(events);
        FireDraw.init();
        MinecraftForge.EVENT_BUS.register(events);
        // the player's stream settings by fuel, if he set any
        FireTuneFile.load();
        FireBlockWatch.onClient = at -> {
            // (no frame drawn for long: those since forgotten)
            if (CHANGED.size() < 65536) CHANGED.add(at);
        };
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent e) {
        joined(e);
    }

    /** the connection is gone: on its own thread */
    @SubscribeEvent
    public void left(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        Minecraft.getMinecraft().func_152344_a(VoxelFire::clear);
    }

    /** the client's tick's end (GunFeelClient) */
    public static void tick() {
        FireBlockLight.tick(ownLight() && !failed);
        Minecraft mc = Minecraft.getMinecraft();
        boolean runs = mc.theWorld != null && !mc.isGamePaused();
        // the shooters' aims a tick (the stream drawn on the aim it was fired at)
        if (runs && replacing()) FireStream.aims(mc.theWorld);
        if (runs && !failed && replacing() && drawingCubes()) unseen(mc.theWorld);
        else if (!replacing()) KNOWN.clear();
    }

    /** Everything gone (leaving a world). */
    public static void clear() {
        clearView();
        STUCK.clear();
        LUMPS.clear();
        lumpsLevel = null;
        CHANGED.clear();
        FireStream.clear();
    }

    // what is drawn gone; the lumps the server told of kept (they are its, told only when they change)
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
        FireBlockLight.drop(true);
        FireWorld.forget();
    }

    // the frame's way of looking, kept (the view itself is made anew: the frame's transform holds it)
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f LOOK = new Vector3f();

    // the frame's time, taken at its start (frameStart), and whether the cubes' motion was begun then
    private static float frameDt;
    // the cubes moved on this thread: where another may not read the blocks (FireWorld.threaded), or asked for
    private static final boolean SYNC = Boolean.getBoolean("ntmgunfeel.fireSync") || !FireWorld.threaded();
    private static boolean begun;
    // whether this frame's burning ground was begun on the cubes' thread with their motion
    private static boolean groundBegun;

    // the frame's start: its time, and the cubes' motion begun on their thread while the world is drawn (spawned this
    // frame, they are drawn where they are born and move from the next)
    public static void frameStart(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        long nowNs = System.nanoTime();
        frameDt = lastNs == 0 ? 0F : Math.min(0.05F, (nowNs - lastNs) / 1e9F);
        lastNs = nowNs;
        begun = true;
        groundBegun = false;
        streamBegun = false;
        if (failed || mc.theWorld == null || !replacing() || mc.isGamePaused() || SYNC) return;
        try {
            float dt = frameDt;
            groundBegun = drawing() && FUEL.count > 0;
            // (the last frame's run done: a frame whose world was not drawn never waited for it)
            SIM.sync();
            Runnable ground = groundBegun ? () -> ground(dt, GROUND_RNG) : null;
            // the stream after the cubes' step there: its cubes drawn where they are born, as when it ran here
            Runnable stream = drawing() && dt > 0F ? FireStreamClient.begin(mc.theWorld, dt, partial) : null;
            streamBegun = stream != null;
            SIM.begin(dt, clock + dt, mc.theWorld, ground, stream);
        } catch (RuntimeException ex) {
            fail(ex);
        }
    }

    /** The solid world and the mobs drawn: the fires' frame, seen from {@code x, y, z} (RenderFrame1710). */
    public static void frame(double camX, double camY, double camZ, float partial, Matrix4f view, Matrix4f projection) {
        // the cubes' thread done before anything of the fire's is touched (it reads FUEL and the view, and spawns)
        try {
            SIM.sync();
        } catch (RuntimeException ex) {
            fail(ex);
        }
        Minecraft mc = Minecraft.getMinecraft();
        long nowNs = System.nanoTime();
        if (!begun) {
            frameDt = lastNs == 0 ? 0F : Math.min(0.05F, (nowNs - lastNs) / 1e9F);
            lastNs = nowNs;
        }
        if (!begun) groundBegun = streamBegun = false;
        boolean streamDone = streamBegun;
        streamBegun = begun = false;
        float dt = frameDt;
        if (failed || mc.theWorld == null || !replacing()) {
            if (SIM.count() > 0 || FUEL.count > 0) clearView();
            FireBlockWatch.client = 0;
            CHANGED.clear();
            return;
        }
        if (mc.isGamePaused()) dt = 0F;
        clock += dt;
        daylight = FireWorld.of(mc.theWorld).daylight();
        Vector3f look = INVERSE.set(view).invert().transformDirection(LOOK.set(0F, 0F, -1F)).normalize();
        view(mc, camX, camY, camZ, look);
        try {
            changed(mc.theWorld);
            FUEL.step(dt, clock);
            puddles(mc.theWorld);
            if (drawing()) {
                warmUp();
                if (!groundBegun) ground(dt, RNG);
                fuelLumps(mc.theWorld, dt);
                walls(mc.theWorld, dt);
                BODIES.clear();
                FireBody.frame(mc.theWorld.getTotalWorldTime());
                mobs(mc.theWorld, dt, partial);
                corpses(mc.theWorld, dt);
                lumps(mc.theWorld, dt, partial);
            }
            FireStream.frame(mc.theWorld, dt, partial, drawing(), streamDone);
            FireStreamClient.smoke(mc.theWorld);
            FireLight.pick(camX, camY, camZ, false);
            FireCubeSim.Batch b = SIM.frame(dt, clock, camX, camY, camZ, look.x, look.y, look.z, drawing());
            if (b.total() > 0) FireDraw.draw(b, view, projection);
        } catch (RuntimeException ex) {
            fail(ex);
        }
        // (the blocks changing looked at while there is fire on them)
        FireBlockWatch.client = LUMPS.isEmpty() && FUEL.count == 0 && SIM.count() == 0 ? 0 : 1;
    }

    private static void fail(RuntimeException ex) {
        failed = true;
        GunFeel.LOGGER.error("[fire] NTM's fire's passes failed: NTM's own look until restart", ex);
        look = "ntm";
        clear();
    }
}
