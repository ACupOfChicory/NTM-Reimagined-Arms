package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.mixins.early.EntityRendererAccess;
import acup.gunfeel.render.HandGl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

/**
 * The gun at a wall: a player standing close to a block with a gun in hand (first person) holds it back and the muzzle
 * up instead of pushing the barrel into the block (26.2: GunAtWall, where the rules are told in full; the sums and the
 * numbers are its).
 *
 * <p>What is 1.7.10's: the hands' modelview starts at the eye, so a point of it is turned by the player's view to be in
 * the world; a gun's scale in the world is in its renderer's setupThirdPerson (26.2's item models have the same times
 * {@link #HAND}); the hands' field of view is read off GL's projection.
 */
public final class GunAtWall {
    /** The eyes are never nearer a wall than this (the player's half width): there the gun is all the way back. */
    static final float NEAR = 0.3F;
    /** The muzzle up at most (degrees), and how far before the wall it stays (blocks). */
    static final float MAX_PITCH = 75F, MARGIN = 0.05F;
    /** Drawn back toward the eye at full, in the gun's length L, but no more than a share of the middle's distance. */
    static final float BACK = 0.15F, BACK_OF_MIDDLE = 0.35F;
    /** A ledge no higher than this over where the gun meets it (blocks) is not a wall. */
    static final float STEP = 0.55F;
    /** Seconds to come in and to go out; a fire key or aiming lowers the muzzle quicker. */
    static final float IN = 0.15F, OUT = 0.25F, LOWER = 0.1F;
    /** 26.2's third person scale of a gun's item model over the scale NTM 1.7.10's renderer gives the same gun. */
    static final float HAND = 0.5625F;

    // the gun's back and muzzle at rest, in the eye's space in blocks by the world's field of view (x right, y up, z
    // back); the muzzle in the space WalkSprint turns the gun in, blocks per its unit, and the gun they belong to
    private static final Vector3f BACK_END = new Vector3f(), MUZZLE = new Vector3f(), FRONT_LOCAL = new Vector3f();
    private static float blocksPerUnit;
    private static @Nullable Item measured;
    // the muzzle as drawn the last frame (with every pose), in blocks; when it was
    private static final Vector3f DRAWN = new Vector3f();
    private static long drawnAt;
    // the last frame's: how far into the wall, and how far forward the muzzle may reach (blocks, infinite: no wall)
    private static float lastInto, lastLimit = Float.POSITIVE_INFINITY;
    // each gun's third person scale, NaN where there is none
    private static final Map<Item, Float> SCALES = new HashMap<>();
    private static final RayHit HIT = new RayHit();
    private static double[] boxes = new double[48];

    private GunAtWall() {
    }

    /** On joining a world: no gun measured. */
    public static void reset() {
        SCALES.clear();
        measured = null;
    }

    static float thirdPersonScale(Item item) {
        return SCALES.computeIfAbsent(item, GunAtWall::readScale);
    }

    // the renderer's own transform, run on a matrix of its own; nothing is drawn
    private static float readScale(Item item) {
        ItemStack stack = new ItemStack(item);
        if (!(MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON) instanceof ItemRenderWeaponBase r)) return Float.NaN;
        GL11.glPushMatrix();
        try {
            GL11.glLoadIdentity();
            r.setupThirdPerson(stack);
            float s = HandGl.pose().transformDirection(new Vector3f(0F, 0F, 1F)).length() * HAND;
            return s > 0F && Float.isFinite(s) ? s : Float.NaN;
        } catch (RuntimeException e) {
            GunFeel.LOGGER.debug("gun at a wall: no third person scale for {}", item, e);
            return Float.NaN;
        } finally {
            GL11.glPopMatrix();
        }
    }

    /**
     * After NTM placed the gun (WalkSprint.gunPlaced), in the eye's space: the ends at rest and the muzzle as drawn; and,
     * in the space WalkSprint turns the gun in, the muzzle. The hands' projection is GL's now.
     */
    static void placed(Item item, Vector3f back, Vector3f front, Vector3f drawnFront, Vector3f frontLocal, float localLength) {
        // only at rest: while an NTM animation moves the gun the last measure at rest stands
        if (HbmAnimations.getRelevantAnim(0) != null) return;
        measured = null;
        GunGeometry g = Arms.geometry(item);
        float scale = thirdPersonScale(item);
        if (g == null || !(localLength > 1e-4F)) return;
        float c = blocksPerUnit(g.length(), scale, localLength);
        if (!(c > 0F)) return;
        float world = ((EntityRendererAccess) Minecraft.getMinecraft().entityRenderer).gunfeel$fov(ItemRenderWeaponBase.interp, true);
        float hud = (float) Math.toDegrees(2.0 * Math.atan(1.0 / HandGl.projection().m11()));
        float k = TracerGeometry.fovScale(world, hud);
        Vector3f b = wide(back, k).mul(c), f = wide(front, k).mul(c);
        DRAWN.set(wide(drawnFront, k).mul(c));
        drawnAt = DRAWN.isFinite() ? GunClock.nanos() : 0L;
        if (!b.isFinite() || !f.isFinite() || !(-f.z() > 1e-3F)) return;
        // the part of the gun before the eyes: a back end behind them may be in a wall behind the player or in the floor
        if (-b.z() < 0F) b.lerp(f, -b.z() / (f.z() - b.z()));
        BACK_END.set(b);
        MUZZLE.set(f);
        FRONT_LOCAL.set(frontLocal);
        blocksPerUnit = c;
        measured = item;
    }

    /** Blocks per unit of the hands' space: the model's length in the world over its length drawn. */
    static float blocksPerUnit(float modelLength, float scale, float drawnLength) {
        if (!(modelLength > 0F) || !(scale > 0F) || !(drawnLength > 0F)) return Float.NaN;
        return modelLength * scale / drawnLength;
    }

    // the hands have their own field of view: a point at x, y shows where x·k, y·k would in the world's
    private static Vector3f wide(Vector3f p, float k) {
        return new Vector3f(p.x * k, p.y * k, p.z);
    }

    /**
     * How far into the wall the gun would go, 0..1, along a ray from depth a to depth b (forward of the eyes) whose wall
     * is at the share t of the way (t ≥ 1: no wall): 0 at the muzzle, 1 where the wall is once the eyes are NEAR it.
     */
    static float into(float t, float depthA, float depthB) {
        if (!(t < 1F)) return 0F;
        float full = depthB > depthA ? Math.clamp((NEAR - depthA) / (depthB - depthA), 0F, 0.95F) : 0F;
        return Math.clamp((1F - t) / (1F - full), 0F, 1F);
    }

    /** Each frame before NTM places the gun drawn: how far into a wall it would go, 0..1; its muzzle's limit is kept. */
    static float into(@Nullable EntityPlayerSP player, Item item) {
        lastInto = 0F;
        lastLimit = Float.POSITIVE_INFINITY;
        if (measured != item || player == null || player.worldObj == null) return 0F;
        Vector3d eye = eye(player), back = world(player, BACK_END), muzzle = world(player, MUZZLE);
        // depths forward of the eyes (the eye looks down -z)
        float db = -BACK_END.z(), df = -MUZZLE.z();
        WorldView level = Worlds.of(player.worldObj);
        Body by = EntityBody.of(player);
        float ta = ray(level, by, back, muzzle, 2), te = ray(level, by, eye, muzzle, 2);
        lastInto = Math.max(into(ta, db, df), into(te, 0F, df));
        if (ta < 1F) lastLimit = Math.min(lastLimit, db + ta * (df - db));
        if (te < 1F) lastLimit = Math.min(lastLimit, te * df);
        return lastInto;
    }

    static float limitNow() {
        return lastLimit;
    }

    // the eye, as the game's camera has it in first person (EntityRenderer.orientCamera)
    private static Vector3d eye(EntityPlayerSP p) {
        float t = ItemRenderWeaponBase.interp;
        return new Vector3d(p.prevPosX + (p.posX - p.prevPosX) * t, p.prevPosY + (p.posY - p.prevPosY) * t - (p.yOffset + ProneCamera.down(t) - 1.62F),
                p.prevPosZ + (p.posZ - p.prevPosZ) * t);
    }

    /** A point of the eye's space (x right, y up, z back) in the world, by the player's view. */
    private static Vector3d world(EntityPlayerSP p, Vector3f v) {
        Vector3f w = turn(p.rotationYaw, p.rotationPitch).transform(new Vector3f(v));
        return eye(p).add(w.x, w.y, w.z);
    }

    /** The eye's axes in the world: the game turns the world by pitch, then yaw + 180. */
    static Quaternionf turn(float yaw, float pitch) {
        return new Quaternionf().rotationY((float) Math.toRadians(-yaw - 180F)).rotateX((float) Math.toRadians(-pitch));
    }

    // the share of the way from a to b where the first block's collision is, or 1 for none; over `ledges` at most
    private static float ray(WorldView level, Body by, Vector3d a, Vector3d b, int ledges) {
        double len = a.distance(b);
        if (len < 1e-4) return 1F;
        if (!level.clip(a.x, a.y, a.z, b.x, b.y, b.z, WorldView.COLLIDER, WorldView.FLUID_NONE, by, HIT)) return 1F;
        Vector3d at = new Vector3d(HIT.x, HIT.y, HIT.z);
        boolean inside = HIT.inside, ceiling = HIT.face == 0;
        float t = (float) (at.distance(a) / len);
        // a ceiling met from below, a ray starting inside a block: a wall; but a ceiling only the ray gone a step higher
        // over a ledge meets is not where the gun goes (stairs in a low passage)
        if (ceiling && ledges < 2 && !inside) return 1F;
        if (ledges <= 0 || inside || ceiling || !ledge(level, by, at, b.sub(a, new Vector3d()).div(len))) return t;
        return t + (1F - t) * ray(level, by, at.add(0, STEP, 0), b.add(0, STEP, 0, new Vector3d()), ledges - 1);
    }

    // whether the block met at p going dir is a ledge: a step above, just inside it, no block's collision
    private static boolean ledge(WorldView level, Body by, Vector3d p, Vector3d dir) {
        double qx = p.x + dir.x * 0.02, qy = p.y + dir.y * 0.02 + STEP, qz = p.z + dir.z * 0.02;
        int x = MathHelper.floor_double(qx), y = MathHelper.floor_double(qy), z = MathHelper.floor_double(qz);
        int n = level.boxes(x, y, z, WorldView.COLLIDER, by, boxes);
        if (n < 0) {
            boxes = new double[-n * 6];
            n = level.boxes(x, y, z, WorldView.COLLIDER, by, boxes);
        }
        qx -= x;
        qy -= y;
        qz -= z;
        for (int i = 0; i < n * 6; i += 6)
            if (qx >= boxes[i] && qx < boxes[i + 3] && qy >= boxes[i + 1] && qy < boxes[i + 4] && qz >= boxes[i + 2] && qz < boxes[i + 5]) return false;
        return true;
    }

    /** The drawing back at the weight w, in L: BACK, but no more than BACK_OF_MIDDLE of the middle's distance. */
    static float back(float w, float length, float middle) {
        if (w <= 0F || !(length > 1e-6F)) return 0F;
        return w * Math.min(BACK, BACK_OF_MIDDLE * middle / length);
    }

    /**
     * The muzzle's turn up (degrees, 0..MAX_PITCH) that keeps it MARGIN before a wall limit blocks forward of the eyes:
     * the muzzle at f and the turn's middle at p (the space WalkSprint turns in; y up, z back), drawn back by back
     * units, c blocks a unit, and its rest depth in blocks.
     */
    static float pitch(float limit, Vector3f f, Vector3f p, float back, float c, float restDepth) {
        if (!Float.isFinite(limit) || !(c > 0F)) return 0F;
        float ry = f.y() - p.y(), rz = f.z() - p.z();
        float goal = limit - MARGIN;
        if (depth(0F, ry, rz, p.z(), back, c, restDepth, f.z()) <= goal) return 0F;
        float lo = 0F, hi = MAX_PITCH;
        if (depth(hi, ry, rz, p.z(), back, c, restDepth, f.z()) > goal) return MAX_PITCH;
        for (int i = 0; i < 24; i++) {
            float mid = (lo + hi) / 2F;
            if (depth(mid, ry, rz, p.z(), back, c, restDepth, f.z()) > goal) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    // the muzzle's depth in blocks turned up by deg around the middle and drawn back
    private static float depth(float deg, float ry, float rz, float pz, float back, float c, float restDepth, float fz) {
        double a = Math.toRadians(deg);
        float z = pz + (float) (ry * Math.sin(a) + rz * Math.cos(a)) + back;
        return restDepth + (fz - z) * c;
    }

    /** The pose: the muzzle up by deg, lowered by low (0..1, a fire key or aiming), drawn back by back (in L). */
    static WalkSprint.Pose pose(float deg, float low, float back) {
        return new WalkSprint.Pose(deg * (1F - low), 0F, 0F, 0F, 0F, back);
    }

    /** An NTM animation the gun at a wall gives way to: all but a shot's, a dry click's and a barrel spinning. */
    static boolean givesWay(@Nullable GunAnimation type) {
        if (type == null) return true;
        return switch (type) {
            case CYCLE, CYCLE_EMPTY, CYCLE_DRY, ALT_CYCLE, SPINUP, SPINDOWN -> false;
            default -> true;
        };
    }

    /** The walk's and the sprint's poses' share beside the wall's at its weight w. */
    static float others(float w) {
        return 1F - WalkSprint.ease(Math.clamp(w, 0F, 1F));
    }

    /** The muzzle's turn up for the gun drawn now, for the limit of the last into (WalkSprint.apply). */
    static float pitchNow(Item item, Vector3f pivot, float backUnits) {
        return measured == item ? pitch(lastLimit, FRONT_LOCAL, pivot, backUnits, blocksPerUnit, -MUZZLE.z()) : 0F;
    }

    static @Nullable Vector3f muzzle(Item item) {
        return measured == item ? new Vector3f(MUZZLE) : null;
    }

    static @Nullable Vector3f backEnd(Item item) {
        return measured == item ? new Vector3f(BACK_END) : null;
    }

    static float blocksPerUnitNow() {
        return blocksPerUnit;
    }

    /** The muzzle of the gun the player holds, in the world, as first person draws it, or null: none drawn just now. */
    public static @Nullable Vector3d drawnMuzzleWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || drawnAt == 0L || GunClock.nanos() - drawnAt > 250_000_000L || mc.gameSettings.thirdPersonView != 0) return null;
        return world(mc.thePlayer, DRAWN);
    }
}
