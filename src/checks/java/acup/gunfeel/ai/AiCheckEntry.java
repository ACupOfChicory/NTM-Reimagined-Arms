package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * The AI check's way into a building (AiEntry, stage 4.5c): two of one team in a house of stone bricks with a roof and one way
 * in, four of another outside who know where they are. Rounds by twos, aiEntry off (before) and on; the first half
 * with an open doorway, the second with a shut wooden door. Counted: who is left, when the house was cleared, how
 * many got in and when the first did, those of the four that fell in the doorway or just before it, grenades thrown,
 * entries begun. Those in the house stand in its corners by the wall with the way in, not seen from outside, and hold it
 * (they do not walk).
 */
final class AiCheckEntry {
    static final int X0 = 840, Z0 = 4, SIZE = 48, RUN = 1200, ROUNDS = 36, SQUAD = 4, INSIDE = 2;
    /** the house: walls at x 859 and 869, z 10 and 18; the way in in the south wall */
    static final int WX0 = 859, WX1 = 869, WZ0 = 10, WZ1 = 18, DOOR_X = 864;
    /** in the corners by the wall with the way in: not seen from outside */
    static final double[][] DEFENDERS = {{860.5, 16.5}, {868.5, 16.5}};
    static final double[] START_X = {858.5, 862.5, 866.5, 870.5};
    static final double START_Z = 40.5;
    /** low blocks in the house and pillars before it */
    static final int[][] LOW = {{862, 13}, {866, 13}}, PILLARS = {{857, 30}, {861, 30}, {867, 30}, {871, 30}, {860, 24}, {868, 24}};
    static final Identifier GUN = Identifier.fromNamespaceAndPath("hbm", "gun_carbine");

    private final AiCheck check;
    private final ServerLevel level;
    private final int y;
    private boolean started;
    /** AiEntry's count of those in before their own grenade burst, and its grenades thrown, at the stand's start */
    private int early0, earlyFrags0, off0;
    private int round = -1, ticks, firstIn, entriesBefore, fragsBefore, noThrowBefore, ownBlast, blastKills;
    private final float[] health = new float[SQUAD];
    /** the shed: its floor under the roof, between its two walls; how long the four are left to it */
    static final int SHED_X0 = 863, SHED_X1 = 864, SHED_Z0 = 13, SHED_Z1 = 15, SHED_RUN = 500;
    /** the pocket the one under the roof goes into, this far under the floor */
    static final int POCKET = 8;
    private boolean shed;
    private int faultsBefore, shedEntries, shedFaults, shedSearch, shedUnder;
    private int stackSeen, doorSeen, signSeen;
    private final List<Mob> squad = new ArrayList<>(), inside = new ArrayList<>();
    private final boolean[] gotIn = new boolean[SQUAD], atDoor = new boolean[SQUAD], fellAtDoor = new boolean[SQUAD];
    private final int[] threw = new int[SQUAD];
    private final java.util.Set<Integer> noted = new java.util.HashSet<>();
    /** per round: {arm, door, defenders left, squad left, ticks, got in, first in at, fell at the doorway, grenades, entries, grenades in before one, stepped out and threw none, the squad's hurt by a blast, those in the house down by one} */
    private final List<int[]> results = new ArrayList<>();

    AiCheckEntry(AiCheck check, ServerLevel level, int y) {
        this.check = check;
        this.level = level;
        this.y = y;
    }

    /** AiBots.friendlyHits when the stage began: its bullets (and blasts) into its own counted at its end */
    private int friendly0;

    /** the trace of a blast into its own: the grenades of this round (id: how it was thrown, where it was last), the squad tick by tick (the last TRACE_KEEP) */
    private final java.util.Map<Integer, String[]> nades = new java.util.LinkedHashMap<>();
    private final java.util.ArrayDeque<String> history = new java.util.ArrayDeque<>();
    static final int TRACE_KEEP = 90;

    private void traceTick() {
        var box = new net.minecraft.world.phys.AABB(X0, y - 4, Z0, X0 + SIZE, y + 12, Z0 + SIZE);
        for (var g : level.getEntitiesOfClass(com.hbm.entity.grenade.EntityGrenadeUniversal.class, box)) {
            Vec3 b = AiGrenades.predicted(level, g);
            String now = String.format(Locale.ROOT, "last seen round tick %d, age %d, at %.2f %.2f %.2f moving %.2f %.2f %.2f, to burst at %s", ticks, ((net.minecraft.world.entity.Entity) g).tickCount, g.getX(), g.getY() - y,
                    g.getZ(), g.getDeltaMovement().x, g.getDeltaMovement().y, g.getDeltaMovement().z, b == null ? "?" : String.format(Locale.ROOT, "%.2f %.2f %.2f", b.x, b.y - y, b.z));
            String[] s = nades.get(g.getId());
            if (s != null) {
                s[1] = now;
                continue;
            }
            var o = g.getOwner();
            String who = o == null ? "none" : String.format(Locale.ROOT, "#%d at %.2f %.2f %.2f %s", o.getId(), o.getX(), o.getY() - y, o.getZ(),
                    o instanceof Mob om && AiBots.get(om) instanceof AiBot ob ? soldier(ob) : o.getType().toShortString());
            nades.put(g.getId(), new String[] {String.format(Locale.ROOT, "grenade #%d first seen round tick %d, age %d, at %.2f %.2f %.2f, %s %s %s %s timer %d, by %s", g.getId(), ticks, ((net.minecraft.world.entity.Entity) g).tickCount,
                    g.getX(), g.getY() - y, g.getZ(), g.getShell(), g.getFilling(), g.getFuze(), g.getExtra(), g.getTimer(), who), now});
        }
        StringBuilder sb = new StringBuilder(String.format(Locale.ROOT, "t%d:", ticks));
        for (Mob m : squad) {
            if (!m.isAlive()) continue;
            AiBot b = AiBots.get(m);
            sb.append(String.format(Locale.ROOT, " #%d %.1f %.1f %s;", m.getId(), m.getX(), m.getZ(), b == null ? "-" : soldier(b)));
        }
        history.addLast(sb.toString());
        while (history.size() > TRACE_KEEP) history.removeFirst();
    }

    private String soldier(AiBot b) {
        if (!(b.brain instanceof AiSoldier s)) return "?";
        Vec3 d = s.dodgeFrom();
        return s.mode() + "/" + s.why + (d == null ? "" : String.format(Locale.ROOT, " dodging %.1f %.1f", d.x, d.z)) + " " + AiEntry.describe(level, b);
    }

    private void traceDump(Mob hurt) {
        check.out(String.format(Locale.ROOT, "       trace: hurt #%d; grenades this round:", hurt.getId()));
        for (String[] s : nades.values()) check.out("       " + s[0] + "; " + s[1]);
        int k = 0, n = history.size();
        for (String h : history) {
            if (k % 5 == 0 || k >= n - 6) check.out("       " + h);
            k++;
        }
        for (String f : AiEntryBase.fates) check.out("       fate: " + f);
    }

    boolean tick() {
        if (!started) {
            started = true;
            early0 = AiEntryBase.inBeforeBlast;
            off0 = AiEntryBase.offBeforeBlast;
            earlyFrags0 = AiEntryBase.frags;
            friendly0 = AiBots.friendlyHits;
            AiBots.friendlyWhy.clear();
            for (int cx = X0 >> 4; cx <= (X0 + SIZE) >> 4; cx++)
                for (int cz = Z0 >> 4; cz <= (Z0 + SIZE) >> 4; cz++) level.setChunkForced(cx, cz, true);
            AiBots.awake = true;
            start(0);
            return false;
        }
        ticks++;
        if (shed) return shedTick();
        traceTick();
        int left = 0, foes = 0;
        for (int i = 0; i < squad.size(); i++) {
            Mob m = squad.get(i);
            // hurt by anything but a bullet: a blast (its own side's grenades are the only ones here)
            float h = m.isAlive() ? m.getHealth() : 0;
            if (h < health[i]) {
                var by = m.getLastDamageSource();
                if (by == null || by.getDirectEntity() == null || !by.getDirectEntity().getType().toShortString().contains("bullet")) {
                    ownBlast++;
                    check.out(String.format(Locale.ROOT, "     entry, round %d, tick %d: one of the squad hurt %.1f at %.1f %.1f by %s", round + 1, ticks, health[i] - h, m.getX(), m.getZ(),
                            by == null ? "?" : by.type().msgId()));
                    traceDump(m);
                }
            }
            health[i] = h;
            boolean door = Math.abs(m.getX() - (DOOR_X + 0.5)) < 1.5 && m.getZ() > WZ1 - 0.5 && m.getZ() < WZ1 + 3;
            if (!m.isAlive()) {
                if (atDoor[i]) fellAtDoor[i] = true;
                atDoor[i] = false;
                continue;
            }
            left++;
            AiPose pose = AiPose.of(m);
            if (pose.arms() == AiPose.STACK) stackSeen++;
            if (pose.action() == AiPose.DOOR) doorSeen++;
            if (pose.action() == AiPose.SIGNAL_POINT || pose.action() == AiPose.SIGNAL_COME || pose.action() == AiPose.SIGNAL_HALT) signSeen++;
            atDoor[i] = door;
            if (AiBots.get(m) instanceof AiBot b && b.brain instanceof AiSoldier so) threw[i] = so.thrown;
            if (!gotIn[i] && m.getX() > WX0 + 1 && m.getX() < WX1 && m.getZ() > WZ0 + 1 && m.getZ() < WZ1) {
                gotIn[i] = true;
                if (firstIn < 0) firstIn = ticks;
            }
        }
        for (Mob m : inside) {
            if (m.isAlive()) foes++;
            else if (noted.add(m.getId())) {
                var src = m.getLastDamageSource();
                if (src == null || src.getDirectEntity() == null || !src.getDirectEntity().getType().toShortString().contains("bullet")) blastKills++;
                check.out(String.format(Locale.ROOT, "     entry, round %d, tick %d: one in the house down at %.1f %.1f %.1f, by %s (%s) from %s", round + 1, ticks, m.getX(), m.getY() - y, m.getZ(),
                        src == null ? "?" : src.type().msgId(), src == null || src.getDirectEntity() == null ? "-" : src.getDirectEntity().getType().toShortString(),
                        src == null || src.getEntity() == null ? "-" : String.format(Locale.ROOT, "%.1f %.1f", src.getEntity().getX(), src.getEntity().getZ())));
            }
        }
        if (ticks < RUN && left > 0 && foes > 0) return false;
        int in = 0, fell = 0, thrown = 0;
        for (int i = 0; i < SQUAD; i++) {
            if (gotIn[i]) in++;
            if (fellAtDoor[i]) fell++;
        }
        for (int t : threw) thrown += t;
        results.add(new int[] {round % 3, round >= ROUNDS / 2 ? 1 : 0, foes, left, ticks, in, firstIn, fell, thrown, AiEntryBase.entries - entriesBefore, AiEntryBase.frags - fragsBefore,
                AiEntryBase.noThrow - noThrowBefore, ownBlast, blastKills});
        for (Mob m : squad) m.discard();
        for (Mob m : inside) m.discard();
        squad.clear();
        inside.clear();
        if (round + 1 >= ROUNDS) {
            startShed();
            return false;
        }
        start(round + 1);
        return false;
    }

    /**
     * After the rounds, a roof with an open side two wide (a shed: a wall either side, open to the south and the north)
     * and a target lost under it: the way in there is an open side, not a doorway in a wall (X1038 stopped the server
     * on one). The four go after it as they will; nothing is caught as a fault.
     */
    private void startShed() {
        shed = true;
        ticks = 0;
        AiEntryBase.on = AiEntryBase.frag = true;
        AiSquads.forget(level);
        AiEntry.forget(level);
        AiClearing.forget(level);
        build(false);
        BlockState air = Blocks.AIR.defaultBlockState(), brick = Blocks.STONE_BRICKS.defaultBlockState();
        for (int x = WX0; x <= WX1; x++)
            for (int z = WZ0; z <= WZ1; z++)
                for (int h = 0; h <= 3; h++) set(x, y + h, z, air);
        for (int[] p : LOW) set(p[0], y, p[1], air);
        for (int z = SHED_Z0; z <= SHED_Z1; z++) {
            for (int h = 0; h < 3; h++) {
                set(SHED_X0 - 1, y + h, z, brick);
                set(SHED_X1 + 1, y + h, z, brick);
            }
            for (int x = SHED_X0 - 1; x <= SHED_X1 + 1; x++) set(x, y + 3, z, brick);
        }
        TacticalMap.of(level).want(X0 + SIZE / 2, y, Z0 + SIZE / 2, SIZE / 2 + 4, 6);
        inside.add(spawn(SHED_X0 + 0.5, SHED_Z0 + 0.5, "entry_in", 0F));
        for (int i = 0; i < SQUAD; i++) squad.add(spawn(START_X[i], START_Z, "entry_out", 180F));
        AiBots.refreshTargets(level);
        entriesBefore = AiEntryBase.entries;
        faultsBefore = AiRooms.faults;
        long now = level.getGameTime();
        for (Mob m : squad) {
            AiBot b = AiBots.get(m);
            for (Mob f : inside) if (b != null) b.memory.seen(f.getId(), f.getX(), f.getY(), f.getZ(), now, 0);
        }
    }

    private boolean shedTick() {
        // the one under the roof is gone at once: lost there, the four go after it. Into a pocket sealed in stone under
        // the floor, held there: none sees it where it went (high in the air, one glimpse there made the sky the place it
        // was lost, and none searched), it does not fall (down, those who saw it would forget it, aiDownTold)
        if (ticks == 2) {
            BlockState stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
            int px = SHED_X0, pz = SHED_Z0, py = y - POCKET;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    for (int dy = -1; dy <= 2; dy++) set(px + dx, py + dy, pz + dz, dx == 0 && dz == 0 && (dy == 0 || dy == 1) ? air : stone);
            for (Mob m : inside) {
                m.setNoGravity(true);
                m.setDeltaMovement(Vec3.ZERO);
                m.setPos(px + 0.5, py, pz + 0.5);
            }
        }
        for (Mob m : squad) {
            AiBot b = AiBots.get(m);
            if (m.isAlive() && b != null && b.brain instanceof AiSoldier so && so.mode() == AiSoldier.Mode.SEARCH) shedSearch++;
            if (m.isAlive() && m.getX() > SHED_X0 - 1 && m.getX() < SHED_X1 + 2 && m.getZ() > SHED_Z0 - 1 && m.getZ() < SHED_Z1 + 2) shedUnder++;
        }
        if (ticks < SHED_RUN) return false;
        shedEntries = AiEntryBase.entries - entriesBefore;
        shedFaults = AiRooms.faults - faultsBefore;
        for (Mob m : squad) m.discard();
        for (Mob m : inside) m.discard();
        squad.clear();
        inside.clear();
        return finish();
    }

    private void set(int x, int yy, int z, BlockState st) {
        level.setBlock(new BlockPos(x, yy, z), st, Block.UPDATE_CLIENTS);
    }

    private void build(boolean door) {
        BlockState stone = Blocks.STONE.defaultBlockState(), brick = Blocks.STONE_BRICKS.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int x = X0; x < X0 + SIZE; x++)
            for (int z = Z0; z < Z0 + SIZE; z++) {
                set(x, y - 1, z, stone);
                boolean in = x >= WX0 && x <= WX1 && z >= WZ0 && z <= WZ1, wall = in && (x == WX0 || x == WX1 || z == WZ0 || z == WZ1);
                for (int h = 0; h < 3; h++) set(x, y + h, z, wall ? brick : air);
                set(x, y + 3, z, in ? brick : air);
                set(x, y + 4, z, air);
            }
        for (int[] p : LOW) set(p[0], y, p[1], stone);
        for (int[] p : PILLARS) {
            set(p[0], y, p[1], stone);
            set(p[0], y + 1, p[1], stone);
        }
        if (door) {
            BlockState d = Blocks.OAK_DOOR.defaultBlockState();
            set(DOOR_X, y, WZ1, d.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            set(DOOR_X, y + 1, WZ1, d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        } else {
            set(DOOR_X, y, WZ1, air);
            set(DOOR_X, y + 1, WZ1, air);
        }
        TacticalMap.of(level).want(X0 + SIZE / 2, y, Z0 + SIZE / 2, SIZE / 2 + 4, 6);
    }

    private Mob spawn(double x, double z, String team, float yaw) {
        List<Mob> made = AiSpawn.spawn(level, new Vec3(x, y, z), AiSpawn.Kind.DUMMY, 1, BuiltInRegistries.ITEM.getValue(GUN));
        Mob m = made.get(0);
        m.setPos(x, y, z);
        m.setYRot(yaw);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        AiTeams.join(level, m, team);
        AiBot bot = AiBots.get(m);
        if (bot != null) bot.gunner.ammo.setInfinite();
        // those in the house hold it: they turn, crouch and fire where they stand
        if (team.equals("entry_in")) {
            var speed = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(0);
        }
        return m;
    }

    private void start(int r) {
        round = r;
        ticks = 0;
        firstIn = -1;
        java.util.Arrays.fill(gotIn, false);
        java.util.Arrays.fill(atDoor, false);
        java.util.Arrays.fill(fellAtDoor, false);
        AiEntryBase.on = r % 3 != 0;
        AiEntryBase.frag = r % 3 == 2;
        AiSquads.on = true;
        AiSquads.offTeams.clear();
        AiSquads.forget(level);
        AiEntry.forget(level);
        build(r >= ROUNDS / 2);
        for (double[] p : DEFENDERS) inside.add(spawn(p[0], p[1], "entry_in", 0F));
        for (int i = 0; i < SQUAD; i++) squad.add(spawn(START_X[i], START_Z, "entry_out", 180F));
        AiBots.refreshTargets(level);
        java.util.Arrays.fill(threw, 0);
        entriesBefore = AiEntryBase.entries;
        fragsBefore = AiEntryBase.frags;
        noThrowBefore = AiEntryBase.noThrow;
        ownBlast = blastKills = 0;
        nades.clear();
        AiEntryBase.fates.clear();
        history.clear();
        for (int i = 0; i < SQUAD; i++) health[i] = squad.get(i).getHealth();
        long now = level.getGameTime();
        for (Mob m : squad) {
            AiBot b = AiBots.get(m);
            if (b == null) continue;
            for (Mob f : inside) {
                b.memory.seen(f.getId(), f.getX(), f.getY(), f.getZ(), now, 0);
                AiBot fb = AiBots.get(f);
                if (fb != null) fb.memory.seen(m.getId(), m.getX(), m.getY(), m.getZ(), now, 0);
            }
        }
    }

    private boolean finish() {
        AiEntryBase.on = AiEntryBase.frag = true;
        String[] names = {"aiEntry off (before)", "aiEntry on, no grenade", "aiEntry on, a grenade in first"}, ways = {"an open doorway", "a shut door"};
        double[][] sum = new double[3][14];
        int[] n = new int[3], cleared = new int[3];
        for (int i = 0; i < results.size(); i++) {
            int[] r = results.get(i);
            n[r[0]]++;
            for (int k = 2; k < r.length; k++) sum[r[0]][k] += r[k];
            if (r[2] == 0) cleared[r[0]]++;
            check.out(String.format(Locale.ROOT, "     entry, round %d, %s, %s: in the house %d of %d left, of the squad %d of %d, %d ticks; got in %d, the first %s;"
                    + " fell in the doorway %d; grenades %d; entries %d, a grenade in first %d, stepped out and threw none %d; the squad hurt by a blast %d, in the house down by one %d",
                    i + 1, ways[r[1]], names[r[0]], r[2], INSIDE, r[3], SQUAD, r[4], r[5], r[6] < 0 ? "never" : "at tick " + r[6], r[7], r[8], r[9], r[10], r[11], r[12], r[13]));
        }
        for (int arm = 0; arm < 3; arm++)
            check.out(String.format(Locale.ROOT, "     entry, %s, %d rounds: the house cleared in %d; left in the house %.0f of %d, of the squad %.0f of %d; mean %.0f ticks;"
                    + " got in %.0f, fell in the doorway %.0f; grenades %.0f; entries %.0f, a grenade in first %.0f, stepped out and threw none %.0f; the squad hurt by a blast %.0f,"
                    + " in the house down by one %.0f", names[arm], n[arm], cleared[arm], sum[arm][2], n[arm] * INSIDE, sum[arm][3], n[arm] * SQUAD,
                    n[arm] == 0 ? 0 : sum[arm][4] / n[arm], sum[arm][5], sum[arm][7], sum[arm][8], sum[arm][9], sum[arm][10], sum[arm][11], sum[arm][12], sum[arm][13]));
        check.check("entry: all rounds ran", results.size() == ROUNDS);
        for (String w : AiBots.friendlyWhy) check.out("     a hit on one of its own: " + w);
        check.check("entry: close in rooms, no AI mob hits one of its own (" + (AiBots.friendlyHits - friendly0) + ")", AiBots.friendlyHits == friendly0);
        check.out(String.format(Locale.ROOT, "     entry, a roof with an open side two wide, a target lost under it, %d ticks: entries begun %d, mob ticks searching %d, under the roof %d, faults caught %d",
                SHED_RUN, shedEntries, shedSearch, shedUnder, shedFaults));
        check.check("entry: a target lost under a roof with an open side two wide is gone after, and nothing in the reading of it fails", shed && shedSearch > 0 && shedFaults == 0);
        check.out(String.format(Locale.ROOT, "     entry, poses of the squad, mob ticks: gun held close beside the way in %d, a hand to a door %d, a sign with a hand %d", stackSeen, doorSeen, signSeen));
        check.check("entry: those waiting beside the way in hold their guns close (AiPose.STACK)", stackSeen > 0);
        check.check("entry: a hand goes to the door it opens (AiPose.DOOR)", doorSeen > 0);
        check.check("entry: a sign with a hand goes with a call-out", signSeen > 0);
        check.out(String.format(Locale.ROOT, "     entry, throws not found: none lands in the room %d, one of the entry not behind the wall %d, another of its side in reach %d, a player %d",
                AiEntry.why[0], AiEntry.why[1], AiEntry.why[2], AiEntry.why[3]));
        check.check("entry: a grenade thrown in before an entry hurts none of the squad", sum[2][12] == 0);
        check.out(String.format(Locale.ROOT, "     entry: those of an entry, its grenade out, in the room %d, off their place beside the way in %d; grenades thrown in %d",
                AiEntryBase.inBeforeBlast - early0, AiEntryBase.offBeforeBlast - off0, AiEntryBase.frags - earlyFrags0));
        // a trap (X1212): the code before it kept them so here too; its one fault, 1 trench run in 52, was not seen again
        check.check(String.format(Locale.ROOT, "entry: an entry keeps its places beside the way in till its own grenade has burst (in the room %d, off them %d; %d grenades thrown in, 1 at least)",
                AiEntryBase.inBeforeBlast - early0, AiEntryBase.offBeforeBlast - off0, AiEntryBase.frags - earlyFrags0),
                AiEntryBase.inBeforeBlast == early0 && AiEntryBase.offBeforeBlast == off0 && AiEntryBase.frags > earlyFrags0);
        return true;
    }
}
