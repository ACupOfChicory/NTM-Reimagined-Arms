package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.PlayerBody;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Is the body the server builds of a player (PlayerBody) the one the game draws (-PbodyStand=<file>, runBlastStand):
 * the player's own client draws it in the third person in each stance and sends its pose, the guard off; on the server
 * that pose is held against the built one, part by part, and the same shots are tried at both and at the plain box.
 * How far the body's turn is from the client's is told apart: both are held at the server's.
 */
final class BodyStand {
    static final String FILE = System.getProperty("ntmgunfeel.bodyStand", "");
    static final boolean ON = !FILE.isEmpty();
    private static final int Y = 100, SETTLE = 40, SAMPLES = 90, SHOTS = 80;
    /** as often as at the drawn one, give or take: the design's for turrets and bots; and how far off the head and trunk may be, blocks */
    private static final double CLOSE = 0.05, OFF = 0.1;

    private enum Case {
        STANDS("стоит"), GUN("стоит с оружием"), DOWN("смотрит вниз"), ASIDE("голова вбок"), RUNS("бежит вперёд"), STRAFES("идёт боком"), CROUCHES("присел"),
        SNEAKS("идёт присев"), LIES("лежит"), CRAWLS("ползёт"), SWIMS("плывёт"), GLIDES("на элитрах"), SLEEPS("спит"), RIDES("верхом");

        final String what;

        Case(String what) {
            this.what = what;
        }
    }

    private static final List<String> LINES = new ArrayList<>(), DRAWN = new ArrayList<>();
    private static final Random RANDOM = new Random(11);
    private static int at = -1, t;
    private static volatile Case now;
    private static volatile boolean done;
    private static volatile Throwable broken;
    // the case's: samples, the most and the sum of how far off the head, the trunk and the limbs are; shots that hit
    private static int samples, shots, drawnHits, allHits, builtHits, boxHits;
    private static double turnSum, turnMost;
    private static String parts, none;
    private static final double[] SUM = new double[3], MOST = new double[3];
    private static final int[] COUNT = new int[3];

    private BodyStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.framerateLimit().set(120);
        mc.options.pauseOnLostFocus = false;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        LINES.add("стойка\tзамеров\tголова: в среднем\tхудшее\tтуловище\tхудшее\tруки и ноги\tхудшее\tповорот тела, градусов\tхудшее\tвыстрелов\tпопало в нарисованное\tс крыльями и бронёй\tв построенное\tв коробку\tпостроенное к нарисованному, %\tкоробка, %\tчасти нарисованного\tнет позы");
        PlayerBodies.stand = true;
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            var d = GuardSettings.DEFAULTS;
            GuardSettings.fix(new GuardSettings(GuardSettings.Mode.OFF, d.pathMargin(), d.targetMargin(), d.headMargin(), d.maxRewindMs()));
            build(server.overworld());
            NeoForge.EVENT_BUS.addListener((CanContinueSleepingEvent e) -> e.setContinueSleeping(true));
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
                if (done) return;
                try {
                    tick(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                } catch (Throwable x) {
                    broken = x;
                    done = true;
                }
            });
        });
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        Case c = now;
        if (!done && c != null && mc.player != null) {
            mc.options.keyUp.setDown(c == Case.RUNS || c == Case.SNEAKS || c == Case.CRAWLS || c == Case.SWIMS);
            mc.options.keyLeft.setDown(c == Case.STRAFES);
            mc.options.keyShift.setDown(c == Case.CROUCHES || c == Case.SNEAKS);
            mc.options.keySprint.setDown(c == Case.RUNS || c == Case.SWIMS);
            mc.player.setForcedPose(c == Case.LIES || c == Case.CRAWLS ? Pose.SWIMMING : null);
            return;
        }
        if (!done) return;
        if (broken != null) {
            GunFeel.LOGGER.error("[body] the stand broke", broken);
            ClientSmoke.check(false, "тело игрока: " + broken);
        }
        try {
            Files.write(Path.of(FILE), LINES);
            Files.write(Path.of(FILE + ".drawn"), DRAWN);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "тело игрока: " + e);
        }
        ClientSmoke.finish();
    }

    private static void build(ServerLevel level) {
        for (int x = -4; x <= 12; x++) for (int z = -6; z <= 60; z++) for (int y = -5; y <= 6; y++) {
            boolean pool = x >= 6 && x <= 10 && z > -5 && z < 59 && y >= -4;
            set(level, x, y, z, y >= 0 ? Blocks.AIR.defaultBlockState() : pool ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState());
        }
        var bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        set(level, -3, 0, 0, bed.setValue(BedBlock.PART, BedPart.FOOT));
        set(level, -2, 0, 0, bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, Y + y, z), state, 2 | 16);
    }

    private static void tick(ServerLevel level, ServerPlayer p) {
        if (at < 0 || t == SETTLE + SAMPLES) {
            if (at >= 0) judge(Case.values()[at]);
            if (++at == Case.values().length) {
                done = true;
                return;
            }
            t = 0;
            begin(level, p, Case.values()[at]);
        }
        Case c = Case.values()[at];
        PlayerBodies.step(p);
        // quick turns of the head, the body catching up
        if (c == Case.ASIDE && t % 20 == 0) p.connection.teleport(p.getX(), p.getY(), p.getZ(), t % 40 == 0 ? 40 : -40, 0);
        if (t++ >= SETTLE) sample(p);
    }

    private static void begin(ServerLevel level, ServerPlayer p, Case c) {
        samples = shots = drawnHits = allHits = builtHits = boxHits = 0;
        turnSum = turnMost = 0;
        parts = none = "";
        java.util.Arrays.fill(SUM, 0);
        java.util.Arrays.fill(MOST, 0);
        java.util.Arrays.fill(COUNT, 0);
        if (p.isSleeping()) p.stopSleeping();
        p.stopRiding();
        p.stopFallFlying();
        level.getEntitiesOfClass(net.minecraft.world.entity.animal.equine.Horse.class, new AABB(new BlockPos(0, Y, 0)).inflate(100)).forEach(net.minecraft.world.entity.Entity::discard);
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(true);
        p.setForcedPose(c == Case.LIES || c == Case.CRAWLS ? Pose.SWIMMING : null);
        p.setItemSlot(EquipmentSlot.CHEST, c == Case.GLIDES ? new ItemStack(Items.ELYTRA) : ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, c == Case.GUN ? gun() : ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        double x = c == Case.SWIMS ? 8.5 : c == Case.STRAFES ? -3.5 : 0.5, y = Y + (c == Case.SWIMS ? -2 : c == Case.GLIDES ? 90 : 0);
        // strafing to the left of -90 is along +z
        p.teleportTo(level, x, y, 0.5, Set.of(), c == Case.STRAFES ? -90 + 180 : 0, c == Case.DOWN ? 60 : c == Case.GLIDES ? 15 : 0, true);
        if (c == Case.GLIDES) {
            p.startFallFlying();
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().player.startFallFlying());
        }
        if (c == Case.SLEEPS) p.startSleeping(new BlockPos(-2, Y, 0));
        if (c == Case.RIDES) {
            var horse = EntityTypes.HORSE.create(level, EntitySpawnReason.COMMAND);
            horse.snapTo(0.5, Y, 0.5, 30, 0);
            horse.setNoAi(true);
            level.addFreshEntity(horse);
            p.startRiding(horse, true, false);
        }
        now = c;
    }

    private static ItemStack gun() {
        return BuiltInRegistries.ITEM.stream().filter(i -> i instanceof ItemGunBaseNT).findFirst().orElseThrow().getDefaultInstance();
    }

    private static void sample(ServerPlayer p) {
        // from the place, along the world's axes: what the client drew, as the server keeps it, and what the server builds
        List<ModelBox> all = ModelHits.worldBoxes(p), built = new ArrayList<>();
        if (all.isEmpty()) {
            var c = Minecraft.getInstance().player;
            none = "сервер: " + p.getPose() + " " + p.getBbWidth() + "x" + p.getBbHeight() + " спит " + p.isSleeping() + ", клиент: " + c.getPose() + " " + c.getBbWidth() + "x"
                    + c.getBbHeight() + " спит " + c.isSleeping() + ", до него " + String.format(Locale.ROOT, "%.2f", c.position().distanceTo(p.position())) + ", экран " + Minecraft.getInstance().gui.screen();
            return;
        }
        // the body alone: no wings, no armour
        List<ModelBox> drawn = all.stream().filter(b -> b.part().matches("root/(head|body|(right|left)_(arm|leg))(/[a-z]+(_[a-z]+)?)?")).toList();
        StringBuilder names = new StringBuilder();
        for (ModelBox b : all) names.append(String.format(Locale.ROOT, "%s %.3f %.3f %.3f; ", b.part(), length(b.ux(), b.uy(), b.uz()), length(b.vx(), b.vy(), b.vz()), length(b.wx(), b.wy(), b.wz())));
        parts = names.toString();
        if (samples == SAMPLES / 2) keep(p, drawn);
        double turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(Minecraft.getInstance().player.yBodyRot - ModelHits.standTurn(p)));
        turnSum += turn;
        turnMost = Math.max(turnMost, turn);
        for (ModelBox b : PlayerBody.boxes(PlayerBodies.look(p)))
            built.add(new ModelBox(b.part(), b.x() + p.getX(), b.y() + p.getY(), b.z() + p.getZ(), b.ux(), b.uy(), b.uz(), b.vx(), b.vy(), b.vz(), b.wx(), b.wy(), b.wz()));
        samples++;
        for (ModelBox b : built) {
            int k = b.part().equals("root/head") ? 0 : b.part().equals("root/body") ? 1 : 2;
            if (k == 2 && b.part().indexOf('/', 5) >= 0) continue;
            var same = drawn.stream().filter(o -> o.part().equals(b.part())).findFirst();
            if (same.isEmpty()) continue;
            double off = same.get().point(.5, .5, .5).distanceTo(b.point(.5, .5, .5));
            SUM[k] += off;
            MOST[k] = Math.max(MOST[k], off);
            COUNT[k]++;
        }
        // (a new one: the creature's own is clipped by its model, ModelAABB)
        AABB b0 = p.getBoundingBox().inflate(0.3), box = new AABB(b0.minX, b0.minY, b0.minZ, b0.maxX, b0.maxY, b0.maxZ);
        Vec3d middle = Vecs.of(b0.getCenter());
        for (int i = 0; i < SHOTS; i++) {
            // from ten blocks off, about level, as wide as a burst goes
            double way = RANDOM.nextDouble() * 2 * Math.PI, up = RANDOM.nextDouble() * 4 - 1;
            Vec3d from = middle.add(new Vec3d(10 * Math.cos(way), up, 10 * Math.sin(way)));
            Vec3d aim = middle.add(new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).scale(0.25));
            Vec3d to = from.add(aim.subtract(from).scale(2));
            shots++;
            if (hit(drawn, from, to)) drawnHits++;
            if (hit(all, from, to)) allHits++;
            if (hit(built, from, to)) builtHits++;
            if (box.clip(Vecs.mc(from), Vecs.mc(to)).isPresent()) boxHits++;
        }
    }

    /** a drawn pose of the case for GuardShotsCheck, turned to face straight ahead: the case, the part, its corner and edges */
    private static void keep(ServerPlayer p, List<ModelBox> drawn) {
        double a = Math.toRadians(ModelHits.standTurn(p)), c = Math.cos(a), s = Math.sin(a);
        for (ModelBox b : drawn) {
            double x = b.x() - p.getX(), z = b.z() - p.getZ();
            DRAWN.add(String.format(Locale.ROOT, "%s\t%s\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f", now, b.part(),
                    x * c + z * s, b.y() - p.getY(), z * c - x * s, b.ux() * c + b.uz() * s, b.uy(), b.uz() * c - b.ux() * s,
                    b.vx() * c + b.vz() * s, b.vy(), b.vz() * c - b.vx() * s, b.wx() * c + b.wz() * s, b.wy(), b.wz() * c - b.wx() * s));
        }
    }

    private static double length(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static boolean hit(List<ModelBox> boxes, Vec3d a, Vec3d b) {
        for (ModelBox box : boxes) {
            double t = box.clip(a.x(), a.y(), a.z(), b.x(), b.y(), b.z());
            if (t >= 0 && t <= 1) return true;
        }
        return false;
    }

    private static void judge(Case c) {
        double built = drawnHits == 0 ? Double.NaN : (double) builtHits / drawnHits - 1, box = drawnHits == 0 ? Double.NaN : (double) boxHits / drawnHits - 1;
        StringBuilder s = new StringBuilder(c.what + "\t" + samples);
        for (int k = 0; k < 3; k++) s.append(String.format(Locale.ROOT, "\t%.3f\t%.3f", COUNT[k] == 0 ? Double.NaN : SUM[k] / COUNT[k], MOST[k]));
        s.append(String.format(Locale.ROOT, "\t%.1f\t%.1f\t%d\t%d\t%d\t%d\t%d\t%+.1f\t%+.1f\t%s\t%s", samples == 0 ? Double.NaN : turnSum / samples, turnMost, shots, drawnHits, allHits, builtHits, boxHits, 100 * built, 100 * box, parts, none));
        LINES.add(s.toString());
        // the stand's client draws nobody asleep (0 samples in the row): that pose is not compared
        if (c == Case.SLEEPS && samples == 0) return;
        boolean near = COUNT[0] > 0 && COUNT[1] > 0 && SUM[0] / COUNT[0] <= OFF && SUM[1] / COUNT[1] <= OFF;
        ClientSmoke.check(samples >= SAMPLES / 2 && near && Math.abs(built) <= CLOSE, "тело игрока, " + s.toString().replace('\t', ' '));
    }
}
