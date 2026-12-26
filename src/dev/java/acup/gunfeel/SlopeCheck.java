package acup.gunfeel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * NTM's bullets at the sloping faces of its big machines, on a dedicated server with no client (a dev run only:
 * ./gradlew runCheckSlope -PnoAssets, 26.2 and 1.21.1). -Dntmgunfeel.checkSlope=<file>. Rays along the axes at each side of a machine; at
 * every one that ends on a face whose side lies along the ray (a slope of more than half a right angle) a weak plain
 * bullet, which is to stop there, and at as many that end on a face across it. Then bullets grazing its flat walls and an
 * iron block, which are to bounce. And a strong round (.50 armour piercing) at slopes and at the flat wall nearest to each,
 * with bulletPierceMachines off and on: pierced or held, and what is left of it, as for the wall. Exit 1 if a bullet went through or did not bounce.
 */
public final class SlopeCheck {
    public static final String PROPERTY = "ntmgunfeel.checkSlope";
    private static final String[] MACHINES = {"hbm:machine_chemical_plant", "hbm:machine_refinery"};
    private static final int Y = 150, GRID = 32, REACH = 12;
    private static final Direction[] WAYS = {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST, Direction.DOWN};
    private static final double GRAZING = Math.toRadians(3);
    /** an anti-materiel rifle's damage with it */
    private static final float STRONG = 62.5F;

    private static final List<String> OUT = new ArrayList<>();
    private static boolean failed;
    private static int tick;

    private SlopeCheck() {
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            ServerLevel level = started.getServer().overworld();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(x, z, true);
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                if (++tick < 100 || !ShapePack.ready() && tick < 1200) return;
                try {
                    run(level);
                    OUT.add(failed ? "SOME FAILED" : "ALL OK");
                } catch (Throwable ex) {
                    failed = true;
                    OUT.add("FAIL\tcrashed: " + ex);
                    for (StackTraceElement s : ex.getStackTrace()) OUT.add("    at " + s);
                }
                finish(file, failed ? 1 : 0);
            });
        });
    }

    // the check is 1.21.1's too, which has nothing else of src/dev's server checks: it writes its own result
    private static void finish(String file, int code) {
        try {
            Path f = Path.of(file);
            Files.createDirectories(f.getParent());
            Files.write(f, OUT, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            ex.printStackTrace();
            code = 1;
        }
        OUT.forEach(System.out::println);
        Runtime.getRuntime().halt(code);
    }

    private static void judge(boolean ok, String what) {
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what);
        if (!ok) failed = true;
    }

    private static void run(ServerLevel level) throws InterruptedException, IOException {
        BulletConfig round = com.hbm.items.weapon.sedna.factory.XFactory357.m357_bp;
        judge(round != null && round.onImpact == null && round.onRicochet == BulletConfig.LAMBDA_STANDARD_RICOCHET && round.ricochetAngle <= 5F && round.velocity >= 5F,
                "the round XFactory357.m357_bp is an ordinary bullet");
        judge(ShapePack.ready(), "the jar's shapes are read: " + ShapePack.machines() + " machines");
        if (failed) return;
        for (String name : MACHINES) machine(level, name, round);
        clear(level);
        BlockPos iron = new BlockPos(8, Y + 3, 8);
        level.setBlock(iron, Blocks.IRON_BLOCK.defaultBlockState(), 2);
        int bounced = 0, shots = 0;
        for (Direction side : Direction.values()) for (Direction along : Direction.values()) {
            if (along.getAxis() == side.getAxis()) continue;
            shots++;
            if (bounces(level, round, Vec3.atCenterOf(iron).add(Vec3.atLowerCornerOf(vec(side)).scale(.5)), side.getOpposite(), along) == 1) bounced++;
        }
        judge(bounced == shots, "an iron block: " + bounced + " of " + shots + " grazing bullets bounced");
    }

    private static Item item(String name) {
        //? if >=26 {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(name));
        //?} else {
        /*return BuiltInRegistries.ITEM.get(Identifier.parse(name));
        *///?}
    }

    private static net.minecraft.core.Vec3i vec(Direction d) {
        return new net.minecraft.core.Vec3i(d.getStepX(), d.getStepY(), d.getStepZ());
    }

    private static void clear(ServerLevel level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int pass = 0; pass < 2; pass++) for (int x = 8 - REACH; x <= 8 + REACH; x++) for (int z = 8 - REACH; z <= 8 + REACH; z++) for (int y = Y; y <= Y + 24; y++)
            if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
    }

    private static void machine(ServerLevel level, String name, BulletConfig round) throws InterruptedException, IOException {
        clear(level);
        BlockPos floor = new BlockPos(8, Y - 1, 8);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) level.setBlock(floor.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.setPos(8.5, Y, 2.5);
        player.setYRot(0F);
        ItemStack stack = new ItemStack(item(name));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(new Vec3(8.5, Y, 8.5), Direction.UP, floor, false)));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        int[] from = {999, 999, 999}, to = {-999, -999, -999};
        int blocks = 0, shaped = 0;
        for (int x = 8 - REACH; x <= 8 + REACH; x++) for (int z = 8 - REACH; z <= 8 + REACH; z++) for (int y = Y; y <= Y + 24; y++) {
            BlockPos p = new BlockPos(x, y, z);
            if (level.getBlockState(p).isAir()) continue;
            blocks++;
            // its shape is unpacked behind the game: asked for till it is there
            for (int i = 0; i < 400 && Structures.cells(level, p, level.getBlockState(p)) == null; i++) Thread.sleep(5);
            if (Structures.cells(level, p, level.getBlockState(p)) != null) shaped++;
            int[] at = {x, y, z};
            for (int i = 0; i < 3; i++) {
                from[i] = Math.min(from[i], at[i]);
                to[i] = Math.max(to[i], at[i]);
            }
        }
        judge(blocks > 0 && shaped == blocks, name + ": placed (" + result + "), " + shaped + " of " + blocks + " blocks with their shape");
        if (blocks == 0) return;
        // it stands without the floor: a bullet that went through the machine downwards meets nothing past it
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) level.setBlock(floor.offset(x, 0, z), Blocks.AIR.defaultBlockState(), 2);
        int slopes = 0, slopesHeld = 0, across = 0, acrossHeld = 0, walls = 0, wallsBounced = 0;
        List<String> through = new ArrayList<>();
        List<OnSlope> met = new ArrayList<>();
        List<OnWall> flat = new ArrayList<>();
        for (Direction way : WAYS) {
            BlockHitResult[] hits = new BlockHitResult[GRID * GRID];
            Vec3[] starts = new Vec3[GRID * GRID];
            Vec3 d = Vec3.atLowerCornerOf(vec(way));
            double length = 0;
            for (int i = 0; i < GRID * GRID; i++) {
                // off the middle, so that no ray runs along an edge of the model
                double a = (i % GRID + .5137) / GRID, b = (i / GRID + .4871) / GRID;
                double[] at = new double[3];
                int axis = way.getAxis().ordinal(), u = axis == 0 ? 2 : 0, v = axis == 1 ? 2 : 1;
                at[u] = from[u] + a * (to[u] + 1 - from[u]);
                at[v] = from[v] + b * (to[v] + 1 - from[v]);
                boolean up = way.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                at[axis] = up ? from[axis] - 1.5 : to[axis] + 2.5;
                length = to[axis] + 1 - from[axis] + 1.5;
                starts[i] = new Vec3(at[0], at[1], at[2]);
                hits[i] = PassableClip.clip(level, starts[i], starts[i].add(d.scale(length)));
            }
            int straight = 0, sloping = 0;
            for (BlockHitResult h : hits) if (sloping(h, way)) sloping++;
            if (way != Direction.DOWN) slopes(met, hits, starts, way, length, sloping);
            for (int i = GRID + 1; i < GRID * (GRID - 1) - 1; i++)
                if (i % GRID != 0 && i % GRID != GRID - 1 && flat(hits, starts, i, way)) flat.add(new OnWall(way, length, starts[i], hits[i].getLocation()));
            for (int i = 0; i < hits.length; i++) {
                if (hits[i].getType() == HitResult.Type.MISS) continue;
                boolean slope = sloping(hits[i], way);
                if (!slope && straight++ >= sloping) continue;
                double far = hits[i].getLocation().distanceTo(starts[i]), flew = fly(level, round, starts[i], way, length);
                boolean held = Math.abs(flew - far) < .1;
                if (slope) {
                    slopes++;
                    if (held) slopesHeld++;
                } else {
                    across++;
                    if (held) acrossHeld++;
                }
                if (!held && through.size() < 12) through.add(String.format(Locale.ROOT, "     %s %s: ray %.3f on its %s side, bullet %.3f, %s",
                        name, way, far, hits[i].getDirection(), flew, slope ? "slope" : "across"));
            }
            // its flat walls: where the rays about end just as far
            Direction along = way.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
            for (int i = GRID + 1; i < GRID * (GRID - 1) - 1 && walls < 200; i++) {
                if (i % GRID == 0 || i % GRID == GRID - 1 || !flat(hits, starts, i, way)) continue;
                int got = bounces(level, round, hits[i].getLocation(), way, along);
                if (got < 0) continue;
                walls++;
                wallsBounced += got;
            }
        }
        judge(slopes > 0 && slopesHeld == slopes, name + ": of " + slopes + " bullets at slopes over 45 degrees " + (slopes - slopesHeld) + " went through");
        judge(across > 0 && acrossHeld == across, name + ": of " + across + " bullets at faces across their way " + (across - acrossHeld) + " did not end where the ray does");
        judge(walls > 0 && wallsBounced == walls, name + ": " + wallsBounced + " of " + walls + " bullets grazing its flat walls bounced");
        OUT.addAll(through);
        for (boolean pierce : new boolean[] {false, true}) strong(level, name, pairs(met, flat), pierce);
    }

    /** a ray that ends on a slope, and where */
    private record OnSlope(Direction way, double length, Vec3 from, Vec3 at) {
    }

    /** a ray that ends on a flat wall across it, and where */
    private record OnWall(Direction way, double length, Vec3 from, Vec3 at) {
    }

    private record Pair(OnSlope slope, OnWall wall) {
    }

    /** ten slopes a way at most, spread over all of them */
    private static void slopes(List<OnSlope> out, BlockHitResult[] hits, Vec3[] starts, Direction way, double length, int slopes) {
        int every = Math.max(1, slopes / 10), met = 0;
        for (int i = 0; i < hits.length; i++)
            if (sloping(hits[i], way) && met++ % every == 0) out.add(new OnSlope(way, length, starts[i], hits[i].getLocation()));
    }

    /** each slope with the nearest flat wall met the same way; a machine with none that way (the refinery): its nearest of all */
    private static List<Pair> pairs(List<OnSlope> slopes, List<OnWall> walls) {
        List<Pair> out = new ArrayList<>();
        for (OnSlope s : slopes) {
            OnWall best = null;
            for (OnWall w : walls) if (w.way == s.way && (best == null || w.from.distanceToSqr(s.from) < best.from.distanceToSqr(s.from))) best = w;
            if (best == null) for (OnWall w : walls) if (best == null || w.at.distanceToSqr(s.at) < best.at.distanceToSqr(s.at)) best = w;
            if (best != null) out.add(new Pair(s, best));
        }
        return out;
    }

    /** what the rules say of the strong round on one ray, and what became of the bullet */
    private record Strong(String material, boolean glass, double path, float first, float asWall, double end, float left, double flew, float kept) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s, path %.4f, left %.4f (a wall as thick %.4f), rules: end %.3f damage %.4f", material + (glass ? " window" : ""),
                    path, first, asWall, end, left);
        }

        /** the bullet did as the rules say */
        boolean done() {
            return Math.abs(flew - end) < .1 && Math.abs(kept - left) < .1;
        }
    }

    private static Strong strong(ServerLevel level, BulletConfig round, Vec3 from, Direction way, double length) {
        Vec3 d = Vec3.atLowerCornerOf(vec(way)), to = from.add(d.scale(length));
        BlockHitResult in = PassableClip.clip(level, from, to), out = PassableClip.exit(level, in, d);
        BlockHitResult wall = new BlockHitResult(in.getLocation(), way.getOpposite(), in.getBlockPos(), false);
        float first = out == null ? -1 : PassableClip.pierced(level, in, out, STRONG, round), asWall = out == null ? -1 : PassableClip.pierced(level, wall, out, STRONG, round);
        Shot b = shot(level, round, from, d, STRONG);
        BlockHitResult end = BulletServer.clip(b, level, from, to, new PaidBlocks());
        double at = end.getType() == HitResult.Type.MISS ? -1 : end.getLocation().distanceTo(from);
        float left = b.damage;
        b.discard();
        b = shot(level, round, from, d, STRONG);
        for (int i = 0; i < 3 && !b.isRemoved() && b.position().distanceTo(from) < length; i++) b.tick();
        // downwards the ray ends right on the underside of the machine: that is an end too, as it is to the rules
        double got = b.stopped(from);
        b.discard();
        BulletServer.forgetWear();
        return new Strong(WorldLog.material(level, in), !PassableClip.paidOnce(in), out == null ? -1 : in.getLocation().distanceTo(out.getLocation()),
                first, asWall, at, left, got < length + 1e-3 ? got : -1, b.damage);
    }

    private static void strong(ServerLevel level, String name, List<Pair> pairs, boolean pierce) throws InterruptedException, IOException {
        BulletConfig round = com.hbm.items.weapon.sedna.factory.XFactory50.bmg50_ap;
        Path settings = FMLPaths.CONFIGDIR.get().resolve(ReaimTimes.FILE);
        Files.writeString(settings, BulletRules.MACHINES_KEY + " = " + pierce + "\n");
        Thread.sleep(2100); // the file is looked at every two seconds
        int casings = 0, asWall = 0, held = 0, pierced = 0, done = 0, n = 0;
        for (Pair p : pairs) {
            Strong s = strong(level, round, p.slope.from, p.slope.way, p.slope.length), w = strong(level, round, p.wall.from, p.wall.way, p.wall.length);
            // the part before the bullet's own is the same with and without a change of the ricochet
            OUT.add("STRONG\t" + name + " " + p.slope.way + " " + n++ + " pierce " + pierce + "\tslope " + s + "; wall " + (p.wall.way == p.slope.way ? "" : p.wall.way + " ") + w + String.format(Locale.ROOT,
                    "\tbullets: %.3f damage %.4f; %.3f damage %.4f", s.flew, s.kept, w.flew, w.kept));
            if (s.done()) done++;
            if (w.done()) done++;
            if (s.glass) continue;
            casings++;
            if (s.first == s.asWall && (w.glass || p.wall.way != p.slope.way || !w.material.equals(s.material) || Math.signum(s.first) == Math.signum(w.first))) asWall++;
            if (s.first < 0) held++;
            else pierced++;
        }
        String what = name + ", .50 armour piercing, bulletPierceMachines " + pierce + ": ";
        judge(casings > 0 && asWall == casings, what + asWall + " of " + casings + " slopes pierced or held as the wall, with as much left");
        judge(pierce ? pierced > 0 : pierced == 0, what + pierced + " slopes pierced, " + held + " held");
        judge(done == 2 * n, what + done + " of " + 2 * n + " bullets ended as the rules say");
        Files.writeString(settings, BulletRules.MACHINES_KEY + " = false\n");
    }

    private static boolean sloping(BlockHitResult hit, Direction way) {
        return hit.getType() != HitResult.Type.MISS && hit.getDirection().getAxis() != way.getAxis();
    }

    private static boolean flat(BlockHitResult[] hits, Vec3[] starts, int i, Direction way) {
        double at = hits[i].getLocation().distanceTo(starts[i]);
        for (int n : new int[] {i, i - 1, i + 1, i - GRID, i + GRID}) {
            if (hits[n].getType() == HitResult.Type.MISS || hits[n].getDirection() != way.getOpposite()
                    || Math.abs(hits[n].getLocation().distanceTo(starts[n]) - at) > 1e-6) return false;
        }
        return true;
    }

    /** a bullet that keeps where it was taken away: on 1.21.1 NTM's tick goes on after that and moves it past the block it hit */
    private static final class Shot extends BulletBaseMK4Entity {
        private Vec3 gone;

        Shot(ServerLevel level, BulletConfig round) {
            super(level, round, 1F, 0F, 0F, 0F);
        }

        @Override
        public void remove(RemovalReason reason) {
            if (gone == null) gone = position();
            super.remove(reason);
        }

        /** how far it got before it was stopped, or -1: it flies on */
        double stopped(Vec3 from) {
            return gone == null ? -1 : gone.distanceTo(from);
        }
    }

    private static Shot shot(ServerLevel level, BulletConfig round, Vec3 from, Vec3 way, float damage) {
        BulletServer.forgetWear();
        Shot b = new Shot(level, round);
        b.setPos(from.x, from.y, from.z);
        b.setThrowableHeading(way.x, way.y, way.z, round.velocity, 0F);
        b.damage = damage;
        return b;
    }

    /** how far it got before it stopped, or -1: past the end */
    private static double fly(ServerLevel level, BulletConfig round, Vec3 from, Direction way, double length) {
        Shot b = shot(level, round, from, Vec3.atLowerCornerOf(vec(way)), 1F);
        for (int i = 0; i < 3 && !b.isRemoved(); i++) b.tick();
        double got = b.stopped(from);
        b.discard();
        return got < length ? got : -1;
    }

    /** a bullet at the point, going into the wall by a few degrees: 1 it bounced, 0 it did not, -1 something else is in its way */
    private static int bounces(ServerLevel level, BulletConfig round, Vec3 at, Direction into, Direction along) {
        Vec3 way = Vec3.atLowerCornerOf(vec(along)).scale(Math.cos(GRAZING)).add(Vec3.atLowerCornerOf(vec(into)).scale(Math.sin(GRAZING)));
        Vec3 from = at.subtract(way);
        BlockHitResult hit = PassableClip.clip(level, from, at.add(way.scale(.5)));
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != into.getOpposite() || hit.getLocation().distanceTo(at) > 1e-3) return -1;
        Shot b = shot(level, round, from, way, 1F);
        b.tick();
        int bounced = b.ricochets > 0 ? 1 : 0;
        b.discard();
        return bounced;
    }
}
