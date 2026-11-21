package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.GameMath;
import acup.gunfeel.PosLong;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.WorldEdit;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;

/**
 * Doors on an AI mob's way. A shut door, gate or trapdoor (a hatch) that a hand opens (wooden doors, fence gates,
 * wooden trapdoors and NTM's steel one; not iron doors, not NTM's doors) is a cell of the map like any other
 * (CellBuilder; the voxel still hides and stops as the shut door does), a path goes through it (PathSearch), and the
 * mob opens it as it comes up to it ({@link #ahead}). It is left open. The block's door bits are the block table's
 * (BlockTable.doorState), the write the version's (WorldEdit.openDoor); the path is read through one token of the
 * game's path, held only while {@link #ahead} runs.
 */
public final class AiDoorsBase {
    /** the server setting: AI mobs open doors and gates on their way */
    public static final String KEY = "aiDoors";
    /** off only for the stands' "before" */
    public static boolean on = true;
    /** within this of a shut door on its path, blocks, it opens it */
    static final double REACH = 2.0;
    /** its hand goes to the door and back in this many ticks (PoseAction.DOOR) */
    static final int HAND_TICKS = 10;
    /** the stands: doors and gates opened */
    public static int opened;

    static final BodyControl CONTROL = CoreServices.load(BodyControl.class, BodyControl.MISSING);
    static final WorldEdit EDIT = CoreServices.load(WorldEdit.class, WorldEdit.MISSING);
    /** a level's world view (core's tests: their own) */
    interface Views {
        WorldView of(Object level);
    }
    static final Views VIEWS = Worlds::of;

    private static final int KINDS = BlockTable.DOOR | BlockTable.GATE | BlockTable.HATCH;

    private AiDoorsBase() {
    }

    /** every server tick (AiBots.tick) */
    public static void tick() {
        PathSearch.doors = on && ReaimTimes.flag(KEY, true);
    }

    /** a door or a gate a hand opens, shut or open, by the state's door bits */
    public static boolean byHand(int doorState) {
        return (doorState & BlockTable.BY_HAND) != 0;
    }

    /** a shut door in the next steps of its path, near enough: opened */
    public static void ahead(Object level, Body mob) {
        ahead(VIEWS, CONTROL, EDIT, level, mob);
    }

    static void ahead(Views views, BodyControl control, WorldEdit edit, Object level, Body mob) {
        if (!PathSearch.doors) return;
        // the game's path, one token held to the end of this call (as the former local p): read again after the doors
        // it opens, not taken anew
        @Nullable Object p = control.path(mob);
        if (p == null || control.pathDone(p)) return;
        WorldView view = views.of(level);
        int from = control.pathIndex(p);
        for (int i = from; i < Math.min(control.pathSize(p), from + 2); i++) {
            long at = control.pathCell(p, i);
            int ax = PosLong.blockX(at), ay = PosLong.blockY(at), az = PosLong.blockZ(at);
            // the way goes down: a hatch shut under its feet (it stands on it) is lifted (the next point under the
            // hatch may be further than REACH: a shaft's top rung)
            // (straight down: the next point in its own column, a ladder or open air under the hatch)
            if (ay < mob.blockY() && ax == mob.blockX() && az == mob.blockZ()) {
                int ux = GameMath.floor(mob.x()), uy = GameMath.floor(mob.y() - 0.1), uz = GameMath.floor(mob.z());
                if ((view.doorState(view.state(ux, uy, uz)) & BlockTable.HATCH) != 0 && shaftUnder(view, ux, uy, uz))
                    open(view, edit, level, mob, ux, uy, uz);
            }
            // the way goes up out of a shaft: a hatch shut over its head is lifted
            if (ay > mob.blockY() && mob.climbing())
                for (int up = 1; up <= 2; up++) {
                    int ox = mob.blockX(), oy = mob.blockY() + up, oz = mob.blockZ();
                    if ((view.doorState(view.state(ox, oy, oz)) & BlockTable.HATCH) != 0) open(view, edit, level, mob, ox, oy, oz);
                }
            if (distToCenterSqr(ax, ay, az, mob.x(), mob.y() + 0.5, mob.z()) > REACH * REACH) continue;
            open(view, edit, level, mob, ax, ay, az);
            // a hatch over the top rung of a ladder: at the head of the cell (climbing up to it, or going down into it)
            if ((view.doorState(view.state(ax, ay + 1, az)) & BlockTable.HATCH) != 0 && shaftUnder(view, ax, ay + 1, az))
                open(view, edit, level, mob, ax, ay + 1, az);
        }
    }

    /** the game's Vec3i.distToCenterSqr: the squared distance of the block's centre from the point */
    static double distToCenterSqr(int bx, int by, int bz, double x, double y, double z) {
        double dx = bx + 0.5 - x;
        double dy = by + 0.5 - y;
        double dz = bz + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** under a hatch a shaft goes down: a ladder (or vines) or open air, not a floor it is a lid on for show */
    private static boolean shaftUnder(WorldView view, int x, int y, int z) {
        int below = view.state(x, y - 1, z);
        return view.climbable(below) || view.collisionEmpty(below, x, y - 1, z);
    }

    /** the shut door or gate a hand opens here: opened by the mob; whether there was one */
    public static boolean open(Object level, Body mob, int x, int y, int z) {
        return open(VIEWS.of(level), EDIT, level, mob, x, y, z);
    }

    static boolean open(WorldView view, WorldEdit edit, Object level, Body mob, int x, int y, int z) {
        if (!PathSearch.doors) return false;
        int state = view.state(x, y, z);
        int door = view.doorState(state);
        if (!byHand(door)) return false;
        if ((door & BlockTable.OPEN) != 0) return false;
        edit.openDoor(level, mob, x, y, z, state, door & KINDS);
        opened++;
        AiBotBase bot = AiBotsBase.of(mob);
        if (bot != null) bot.gesture(PoseAction.DOOR, HAND_TICKS, view.gameTime());
        return true;
    }
}
