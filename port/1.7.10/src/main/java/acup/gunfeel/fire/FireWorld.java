package acup.gunfeel.fire;

import acup.gunfeel.BlockHit;
import acup.gunfeel.PassableClip;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.block.Block;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/**
 * 1.7.10's world as the fire reads it (26.2 asks its level): rays, shapes, water, the open sky. Read on the cubes'
 * thread too (CpuCubes), but only where that is safe: {@link #threaded}.
 */
public final class FireWorld {
    // (more room made for a block of many boxes)
    private static final ThreadLocal<double[]> BOXES = ThreadLocal.withInitial(() -> new double[6 * 8]);

    final World level;
    private final WorldView view;

    private static volatile FireWorld last;

    private FireWorld(World level) {
        this.level = level;
        view = Worlds.of(level);
    }

    /** one per level; only the last is kept */
    static FireWorld of(World level) {
        FireWorld w = last;
        if (w == null || w.level != level) last = w = new FireWorld(level);
        return w;
    }

    /** no level is kept past its leaving */
    static void forget() {
        last = null;
    }

    static int floor(double v) {
        return MathHelper.floor_double(v);
    }

    /** the first collision shape met (and, with {@code fluid} ANY, fluid); {@link RayHit#block} false: none */
    RayHit clip(double fx, double fy, double fz, double tx, double ty, double tz, int fluid) {
        RayHit out = new RayHit();
        view.clip(fx, fy, fz, tx, ty, tz, WorldView.COLLIDER, fluid, null, out);
        return out;
    }

    /** the first block stopping a bullet (PassableClip) */
    BlockHit bullet(Vec3d from, Vec3d to) {
        return PassableClip.clip(level, mc(from), mc(to));
    }

    static Vec3 mc(Vec3d v) {
        return Vec3.createVectorHelper(v.x(), v.y(), v.z());
    }

    static Vec3d of(Vec3 v) {
        return new Vec3d(v.xCoord, v.yCoord, v.zCoord);
    }

    /** {@link #bullet} for the cubes ({@link FireCubes.Walls}) */
    FireCubes.Walls walls() {
        return (fx, fy, fz, tx, ty, tz, hit) -> {
            BlockHit h = bullet(new Vec3d(fx, fy, fz), new Vec3d(tx, ty, tz));
            return !h.miss() && met(hit, h.hitVec.xCoord, h.hitVec.yCoord, h.hitVec.zCoord, h.sideHit, h.inside);
        };
    }

    /** the collision shapes alone for a lump falling ({@link FireDrawnLump#advance}) */
    FireCubes.Walls solids() {
        return (fx, fy, fz, tx, ty, tz, hit) -> {
            RayHit h = clip(fx, fy, fz, tx, ty, tz, WorldView.FLUID_NONE);
            return h.block && met(hit, h.x, h.y, h.z, h.face, h.inside);
        };
    }

    private static boolean met(FireCubes.Hit hit, double x, double y, double z, int face, boolean inside) {
        hit.x = x;
        hit.y = y;
        hit.z = z;
        hit.stepX = stepX(face);
        hit.stepY = stepY(face);
        hit.stepZ = stepZ(face);
        hit.inside = inside;
        return true;
    }

    // a face's way out: down, up, north (-z), south (+z), west (-x), east (+x), 26.2's and 1.7.10's order
    static int stepX(int face) {
        return face == 4 ? -1 : face == 5 ? 1 : 0;
    }

    static int stepY(int face) {
        return face == 0 ? -1 : face == 1 ? 1 : 0;
    }

    static int stepZ(int face) {
        return face == 2 ? -1 : face == 3 ? 1 : 0;
    }

    // ---- shapes

    /**
     * Whether the blocks' shapes may be read on another thread while the game's draws. 1.7.10's blocks keep their bounds
     * in the one Block and set them anew to tell a shape: read there meanwhile, the game's own thread would build a
     * chunk's faces, or look for the block under the crosshair, with another's bounds. Angelica, which builds chunks on
     * threads, gives each thread its own (ThreadedBlockData); without it the cubes move on the game's thread.
     */
    static boolean threaded() {
        try {
            return Class.forName("com.gtnewhorizons.angelica.client.rendering.ThreadedBlockData$Getter").isAssignableFrom(Block.class);
        } catch (ClassNotFoundException | LinkageError ex) {
            return false;
        }
    }

    // the block's boxes from its corner into BOXES; how many
    private int shape(int x, int y, int z, int kind) {
        int n = view.boxes(x, y, z, kind, null, BOXES.get());
        if (n < 0) {
            BOXES.set(new double[-n * 6]);
            n = view.boxes(x, y, z, kind, null, BOXES.get());
        }
        return n;
    }

    /** the block's collision boxes now, its corner 0 (FireBlockWatch) */
    double[] collision(int x, int y, int z) {
        int n = shape(x, y, z, WorldView.COLLIDER);
        return java.util.Arrays.copyOf(BOXES.get(), 6 * n);
    }

    /** whether a place is inside its block's collision shape */
    boolean inside(double x, double y, double z) {
        int bx = floor(x), by = floor(y), bz = floor(z);
        double lx = x - bx, ly = y - by, lz = z - bz;
        int n = shape(bx, by, bz, WorldView.COLLIDER);
        double[] b = BOXES.get();
        for (int i = 0; i < n * 6; i += 6)
            if (lx >= b[i] && lx < b[i + 3] && ly >= b[i + 1] && ly < b[i + 4] && lz >= b[i + 2] && lz < b[i + 5]) return true;
        return false;
    }

    /** whether any block's collision shape meets the box (26.2: FireBlockWatch.touches) */
    boolean touches(double x0, double y0, double z0, double x1, double y1, double z1) {
        for (int x = floor(x0); x <= floor(x1); x++) for (int y = floor(y0); y <= floor(y1); y++) for (int z = floor(z0); z <= floor(z1); z++) {
            int n = shape(x, y, z, WorldView.COLLIDER);
            double[] b = BOXES.get();
            for (int i = 0; i < n * 6; i += 6)
                if (x0 < b[i + 3] + x && x1 > b[i] + x && y0 < b[i + 4] + y && y1 > b[i + 1] + y && z0 < b[i + 5] + z && z1 > b[i + 2] + z) return true;
        }
        return false;
    }

    /**
     * The top of what a column met at {@code y} in a block, lowered to the top of the block's outline where that is lower
     * (a fence's or a wall's collision stands half a block over what is seen).
     */
    double surface(int bx, int by, int bz, double x, double y, double z) {
        double lx = x - bx, lz = z - bz, from = y + 0.01 - by, top = Double.NaN;
        int n = shape(bx, by, bz, WorldView.OUTLINE);
        double[] b = BOXES.get();
        for (int i = 0; i < n * 6; i += 6) {
            if (lx < b[i] || lx >= b[i + 3] || lz < b[i + 2] || lz >= b[i + 5] || b[i + 1] > from) continue;
            // the column starts inside it: what was met stands
            if (b[i + 4] > from) return y;
            if (Double.isNaN(top) || b[i + 4] > top) top = b[i + 4];
        }
        return !Double.isNaN(top) && top >= -0.01 && by + top < y ? by + top : y;
    }

    // ---- blocks

    boolean air(int x, int y, int z) {
        return view.air(view.state(x, y, z));
    }

    boolean fluid(int x, int y, int z) {
        return view.fluidKind(view.state(x, y, z)) != BlockTable.NO_FLUID;
    }

    boolean water(double x, double y, double z) {
        return view.fluidKind(view.state(floor(x), floor(y), floor(z))) == BlockTable.WATER_FLUID;
    }

    boolean hasChunk(int cx, int cz) {
        return view.hasChunk(cx, cz);
    }

    int minY() {
        return view.minY();
    }

    /** the open sky over a place, 0..1 (its sky light) */
    float sky(double x, double y, double z) {
        return level.getSavedLightValue(EnumSkyBlock.Sky, floor(x), floor(y), floor(z)) / 15F;
    }

    /** the sky's light, 0 at night to 1 at noon (rain dims it); the client's level does not keep its own count */
    float daylight() {
        return 1F - Math.max(0F, Math.min(1F, level.calculateSkylightSubtracted(1F) / 11F));
    }

    long time() {
        return level.getTotalWorldTime();
    }
}
