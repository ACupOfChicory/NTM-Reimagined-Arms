package acup.gunfeel;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.hbm.entity.effect.FalloutRainEntity;
import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.logic.NukeExplosionMK3Entity;
import com.hbm.entity.logic.NukeExplosionMK5Entity;

import acup.gunfeel.ai.AiBlockKinds;
import acup.gunfeel.ai.AiTerrain;
import acup.gunfeel.ai.BlockClasses;
import acup.gunfeel.ai.TacticalMap;
import acup.gunfeel.fire.FireLumps;
import acup.gunfeel.fire.StickyFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * NTM's nukes against what the mod keeps of the blocks, on a dedicated server with no client (a dev run only:
 * ./gradlew runCheckCrater -PnoAssets). -Dntmgunfeel.checkCrater=<file>: a MK5 with its fallout, then a Fleija go off on
 * a plateau of stone in a flat world. They write their craters past LevelChunk.setBlockState (MixinCarvedBlock). After
 * each, the mob AI's map and its terrain must say of every block round the crater what the level says; a lingering fire
 * and a lump of thick fuel lying in the crater must have gone, the same outside it must not. Exit 1 if a check failed.
 */
public final class CraterCheck {
    public static final String PROPERTY = "ntmgunfeel.checkCrater";
    /** Blocks round the middle looked at, and up and down from the plateau's top. */
    private static final int HALF = 40, UP = 8, DOWN = 14;
    private static final int PLATEAU = 20, THICK = 12;
    /** From the middle: what lies in the crater, what lies out of every blast's reach. */
    private static final int NEAR = 3, FAR = 46;
    /** Ticks: for the maps to be right before and after, for a blast to end. */
    private static final int SETTLE = 1200, BLAST = 12000;
    /** Blocks a crater must have at least for the check to say anything. */
    private static final int CRATER = 500;

    private enum Phase { LOAD, BEFORE, BLAST, AFTER }

    /** One nuke, on its own place. */
    private static final class Site {
        final String name;
        final int x, z;
        int top;
        BlockState[] was;
        FireLingeringEntity near, far;
        Entity nuke;
        int start, nearGone = -1, supportGone = -1, nearLump = -1, farLump = -1;

        Site(String name, int x, int z) {
            this.name = name;
            this.x = x;
            this.z = z;
        }
    }

    private static final List<String> OUT = new ArrayList<>();
    private static final Site[] SITES = {new Site("mk5", 8, 8), new Site("fleija", 408, 8)};
    private static int tick, since, at;
    private static Phase phase = Phase.LOAD;
    private static boolean failed;

    private CraterCheck() {
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            ServerLevel level = started.getServer().overworld();
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                try {
                    tick++;
                    if (at < SITES.length) step(level, SITES[at]);
                    else {
                        OUT.add(failed ? "SOME FAILED" : "ALL OK");
                        BulletCheck.finish(file, OUT, failed ? 1 : 0);
                    }
                } catch (Throwable ex) {
                    OUT.add("FAIL\tcrashed: " + ex);
                    for (StackTraceElement s : ex.getStackTrace()) OUT.add("    at " + s);
                    BulletCheck.finish(file, OUT, 1);
                }
            });
        });
    }

    private static void to(Phase next) {
        phase = next;
        since = tick;
    }

    private static void judge(boolean ok, Site s, String what) {
        OUT.add((ok ? "PASS\t" : "FAIL\t") + s.name + "\t" + what);
        if (!ok) failed = true;
    }

    private static void step(ServerLevel level, Site s) throws ReflectiveOperationException {
        int in = tick - since;
        switch (phase) {
            case LOAD -> {
                if (in == 1) force(level, s, true);
                if (in < 100) return;
                build(level, s);
                to(Phase.BEFORE);
            }
            case BEFORE -> {
                want(level, s);
                if (in % 10 != 0) return;
                String wrong = wrong(level, s);
                if (wrong != null && in < SETTLE) return;
                judge(wrong == null, s, "before the blast the map and the terrain are the level's" + (wrong == null ? ", after " + in + " ticks" : ": " + wrong));
                blast(level, s);
                to(Phase.BLAST);
            }
            case BLAST -> {
                want(level, s);
                watch(level, s);
                boolean going = !s.nuke.isRemoved();
                for (Entity e : level.getAllEntities()) if (e instanceof FalloutRainEntity) going = true;
                if (in < 340 || going && in < BLAST) return;
                judge(!going, s, "the blast is over after " + in + " ticks");
                to(Phase.AFTER);
            }
            case AFTER -> {
                want(level, s);
                watch(level, s);
                if (in % 10 != 0) return;
                String wrong = wrong(level, s);
                if (wrong != null && in < SETTLE) return;
                int carved = 0, other = 0, i = 0;
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (int x = s.x - HALF; x <= s.x + HALF; x++) for (int z = s.z - HALF; z <= s.z + HALF; z++) for (int y = s.top - DOWN; y <= s.top + UP; y++) {
                    BlockState now = level.getBlockState(p.set(x, y, z)), was = s.was[i++];
                    if (now == was) continue;
                    if (now.isAir()) carved++;
                    else other++;
                }
                judge(carved >= CRATER, s, "a crater of " + carved + " blocks, " + other + " turned into others");
                judge(wrong == null, s, "after the blast the map and the terrain are the level's" + (wrong == null ? ", " + in + " ticks after it" : ": " + wrong));
                judge(s.supportGone >= 0 && s.nearGone >= 0, s, "the fire in the crater: its ground gone at tick " + s.supportGone + ", it at " + s.nearGone);
                judge(!s.far.isRemoved(), s, "the fire outside lies on");
                // both lumps burn out by themselves at the same tick: the one in the crater has to go before
                judge(s.nearLump >= 0 && (s.farLump < 0 || s.nearLump < s.farLump - 20), s, "the lump in the crater went at tick " + s.nearLump + ", the one outside at " + s.farLump);
                s.far.discard();
                if (!s.near.isRemoved()) s.near.discard();
                FireLumps.clear();
                TacticalMap.forget(level);
                AiTerrain.forget(level);
                force(level, s, false);
                at++;
                to(Phase.LOAD);
            }
        }
    }

    private static void force(ServerLevel level, Site s, boolean on) {
        for (int cx = (s.x >> 4) - 4; cx <= (s.x >> 4) + 4; cx++) for (int cz = (s.z >> 4) - 4; cz <= (s.z >> 4) + 4; cz++) level.setChunkForced(cx, cz, on);
    }

    private static void build(ServerLevel level, Site s) {
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.x, s.z);
        s.top = ground + THICK;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = s.x - PLATEAU; x <= s.x + PLATEAU; x++) for (int z = s.z - PLATEAU; z <= s.z + PLATEAU; z++) for (int y = ground; y < s.top; y++)
            level.setBlock(p.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
        // what lies outside lies as high, on solid ground: the fallout drops blocks with air under them, far past the crater
        for (int x = s.x + FAR - 4; x <= s.x + FAR + 4; x++) for (int z = s.z - 8; z <= s.z + 8; z++) for (int y = ground; y < s.top; y++)
            level.setBlock(p.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
    }

    private static void want(ServerLevel level, Site s) {
        if (tick % 20 != 0) return;
        TacticalMap.of(level).want(s.x, s.top, s.z, HALF, Math.max(UP, DOWN));
        AiTerrain terrain = AiTerrain.of(level);
        for (int x = s.x - HALF; x <= s.x + HALF; x += 16) for (int z = s.z - HALF; z <= s.z + HALF; z += 16) terrain.want(x, z);
    }

    /** What the map or the terrain says otherwise than the level, or null. */
    private static String wrong(ServerLevel level, Site s) {
        TacticalMap map = TacticalMap.peek(level);
        AiTerrain terrain = AiTerrain.peek(level);
        if (map == null || terrain == null) return "no map yet";
        int cells = 0, columns = 0;
        String first = null;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = s.x - HALF; x <= s.x + HALF; x++) for (int z = s.z - HALF; z <= s.z + HALF; z++) {
            int feet = level.getMinY();
            for (int y = s.top + UP; y >= level.getMinY(); y--) {
                BlockState state = level.getBlockState(p.set(x, y, z));
                if (feet == level.getMinY() && Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(state)) feet = y + 1;
                if (y < s.top - DOWN) {
                    if (feet != level.getMinY()) break;
                    continue;
                }
                if (map.voxel(x, y, z) == BlockClasses.of(state) && map.kind(x, y, z) == AiBlockKinds.of(state)) continue;
                cells++;
                if (first == null) first = "map at " + p.toShortString() + " is " + map.voxel(x, y, z) + "/" + map.kind(x, y, z) + ", the level has " + state;
            }
            int ground = terrain.ground(x, z);
            if (ground == feet) continue;
            columns++;
            if (first == null) first = "terrain at " + x + ", " + z + " is " + ground + ", the level's " + feet;
        }
        return first == null ? null : cells + " blocks and " + columns + " columns wrong, " + first;
    }

    private static void blast(ServerLevel level, Site s) throws ReflectiveOperationException {
        s.was = new BlockState[(2 * HALF + 1) * (2 * HALF + 1) * (UP + DOWN + 1)];
        int i = 0;
        for (int x = s.x - HALF; x <= s.x + HALF; x++) for (int z = s.z - HALF; z <= s.z + HALF; z++) for (int y = s.top - DOWN; y <= s.top + UP; y++)
            s.was[i++] = level.getBlockState(new BlockPos(x, y, z));
        s.near = fire(level, s.x + NEAR, s.top, s.z);
        s.far = fire(level, s.x + FAR, s.top, s.z - 4);
        lump(level, s.x - NEAR, s.top, s.z);
        lump(level, s.x + FAR, s.top, s.z + 4);
        judge(lies(level, s.x - NEAR, s.top, s.z) && lies(level, s.x + FAR, s.top, s.z + 4) && !s.near.isRemoved() && !s.far.isRemoved(), s, "two fires and two lumps lie");
        s.start = tick;
        double x = s.x + 0.5, y = s.top + 0.5, z = s.z + 0.5;
        s.nuke = s.name.equals("mk5") ? NukeExplosionMK5Entity.statFac(level, 30, x, y, z) : NukeExplosionMK3Entity.statFacFleija(level, x, y, z, 20);
        level.addFreshEntity(s.nuke);
    }

    private static FireLingeringEntity fire(ServerLevel level, int x, int y, int z) {
        FireLingeringEntity f = new FireLingeringEntity(level).setArea(3F, 1F).setDuration(1_000_000).setType(FireLingeringEntity.TYPE_DIESEL);
        f.setPos(x + 0.5, y, z + 0.5);
        level.addFreshEntity(f);
        return f;
    }

    /** Balefire's: it burns the longest, and the fires laid here are not its. */
    private static void lump(ServerLevel level, int x, int y, int z) throws ReflectiveOperationException {
        Method state = FireLumps.class.getDeclaredMethod("state", ServerLevel.class);
        state.setAccessible(true);
        for (Method m : FireLumps.class.getDeclaredMethods()) {
            if (!m.getName().equals("lie") || m.getParameterCount() != 9 || m.getParameterTypes()[0] != ServerLevel.class) continue;
            m.setAccessible(true);
            try {
                m.invoke(null, level, state.invoke(null, level), null, (int) StickyFuel.BALEFIRE, x + 0.5, (double) y, z + 0.5, new BlockPos(x, y - 1, z), Direction.UP);
            } catch (InvocationTargetException e) {
                throw new IllegalStateException(e.getCause());
            }
            return;
        }
        throw new NoSuchMethodException("FireLumps.lie");
    }

    private static boolean lies(ServerLevel level, int x, int y, int z) {
        return FireLumps.standLying(level, new AABB(x, y - 1, z, x + 1, y + 1, z + 1))[0] > 0;
    }

    private static void watch(ServerLevel level, Site s) {
        int t = tick - s.start;
        if (s.supportGone < 0) {
            boolean held = false;
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                BlockPos p = new BlockPos(s.x + NEAR + x, s.top - 1, s.z + z);
                held |= !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
            }
            if (!held) s.supportGone = t;
        }
        if (s.nearGone < 0 && s.near.isRemoved()) s.nearGone = t;
        if (s.nearLump < 0 && !lies(level, s.x - NEAR, s.top, s.z)) s.nearLump = t;
        if (s.farLump < 0 && !lies(level, s.x + FAR, s.top, s.z + 4)) s.farLump = t;
    }
}
