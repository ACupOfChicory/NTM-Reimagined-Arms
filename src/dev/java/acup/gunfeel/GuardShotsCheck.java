package acup.gunfeel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import com.hbm.blockentity.turret.BlockEntityTurretSentry;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.ai.AiBots;
import acup.gunfeel.ai.AiSpawn;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.PlayerBody;
import acup.gunfeel.guard.PoseCheck;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Do turrets and bots hit a player as often with the guard as without it, and a player whose client lies of its own
 * body as often as an honest one: ./gradlew runCheckGuard -PnoAssets. The server decides these hits by the poses kept
 * for the player, and a pose comes from a client: of the player itself, or of another who sees it.
 *
 * <p>Three of NTM's sentries and three AI soldiers with carbines fire by their own aim at a player who stands, at
 * one who sprints to and fro, one who lies, one who crouches, one who looks aside and down. Those very bullets are then flown again for each case, on the same ticks at the same
 * places, each with its own seed: what differs between two cases is the poses and the guard alone.
 *
 * <p>With the guard on, a player whom no other client draws has the body the server builds (PlayerBody): it is to be hit
 * as often as the one its own honest client draws. The one who lies and the one who crouches are drawn as a client drew
 * them on BodyStand, whose file -PguardDrawn names; without it, and for the one who looks aside, by PlayerBody itself:
 * then only the way from the player to the shot is tried.
 */
final class GuardShotsCheck {
    static final String PROPERTY = "ntmgunfeel.checkGuard";
    private static final int Y = 120, TICKS = 1200, WARM = 40, AFTER = 60;
    private static final Vec3 AT = new Vec3(0.5, Y, 40.5);
    /** the shooters' distances, and where each stands from the player, degrees off straight ahead */
    private static final double[] TURRETS = {8, 15, 22}, BOTS = {10, 20, 30}, TURRET_WAYS = {-55, -35, -15}, BOT_WAYS = {15, 35, 55};
    /** the design's: as often as at an honest one, give or take this share */
    private static final double CLOSE = 0.05;
    private static final float ASIDE = 45, DOWN = 40;
    private static final java.lang.reflect.Method LIE_DOWN = lieDown();
    /** the body's turn after its way, as the game turns it */
    private static BodyTurn turn = new BodyTurn(BodyTurn.Rules.NOW);

    private enum Motion {
        STAND("stands"), RUN("sprints"), LIE("lies"), CROUCH("crouches"), LOOK("looks aside and down");

        final String what;

        Motion(String what) {
            this.what = what;
        }

        Vec3 at(int t) {
            int k = Math.floorMod(t, 40);
            return this != RUN ? AT : AT.add(0.28 * ((k < 20 ? k : 40 - k) - 10), 0, 0);
        }
    }

    /** who tells the server of the player's body; {@code lies}: of those, who lies */
    private enum Poses {
        NONE("nobody", false), OWN("its own client", false), OTHER("another player's client", false),
        SMALL("its own, shrunk to a twentieth", true), ASIDE("its own, three blocks up", true),
        SMALL_OTHER("its own, shrunk, and another's", true);

        final String what;
        final boolean lies;

        Poses(String what, boolean lies) {
            this.what = what;
            this.lies = lies;
        }

        /** the honest drawing it is held against, the guard off */
        Poses honest() {
            return this == OTHER || this == SMALL_OTHER ? OTHER : OWN;
        }
    }

    private record Shot(int t, boolean bot, int place, LivingEntity owner, BulletConfig config, float damage, Vec3 at, Vec3 way) {
    }

    private record Case(Motion motion, Poses poses, boolean guard) {
    }

    /** the shots and the hits of a case: the turrets' by distance, then the bots' */
    private static final class Count {
        final int[] shots = new int[6], hits = new int[6];
        /** the poses found false, by why */
        Map<String, Integer> refused = Map.of();

        double share(boolean bots) {
            int s = 0, h = 0;
            for (int i = bots ? 3 : 0, end = i + 3; i < end; i++) {
                s += shots[i];
                h += hits[i];
            }
            return s == 0 ? 0 : h / (double) s;
        }

        String text(boolean bots) {
            var out = new StringBuilder();
            double[] far = bots ? BOTS : TURRETS;
            for (int i = 0; i < 3; i++) out.append(String.format(Locale.ROOT, " %.0f blocks %d/%d", far[i], hits[(bots ? 3 : 0) + i], shots[(bots ? 3 : 0) + i]));
            return out.toString();
        }
    }

    private static final List<String> LINES = new ArrayList<>();
    private static final Map<String, List<ModelBox>> KEPT = new TreeMap<>();
    private static final Map<Motion, List<Shot>> SHOTS = new EnumMap<>(Motion.class);
    private static final Map<Case, Count> COUNTS = new java.util.LinkedHashMap<>();
    private static final List<Case> CASES = new ArrayList<>();
    private static final List<EntityBulletBaseMK4> FLYING = new ArrayList<>();
    private static final List<Shot> THEIRS = new ArrayList<>();
    private static final BlockEntityTurretSentry[] turrets = new BlockEntityTurretSentry[3];
    private static final Mob[] bots = new Mob[3];
    private static ServerLevel level;
    private static FakePlayer target, other;
    private static Motion recording;
    private static int step, t, next, firing;
    private static boolean ok = true;

    private GuardShotsCheck() {
    }

    static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        int[] loading = {0};
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            level = started.getServer().overworld();
            started.getServer().tickRateManager().requestGameToSprint(1_000_000_000);
            // as far as a bullet flies in the ticks it is given
            for (int x = -4; x <= 4; x++) for (int z = -1; z <= 9; z++) level.setChunkForced(x, z, true);
            for (int x = -40; x <= 40; x++) for (int z = 0; z <= 60; z++) level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.BEDROCK.defaultBlockState());
        });
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (recording == null || t < WARM || e.getLevel() != level || !(e.getEntity() instanceof EntityBulletBaseMK4 b)) return;
            int bot = -1;
            for (int i = 0; i < 3; i++) if (bots[i] == b.getOwner()) bot = i;
            SHOTS.get(recording).add(new Shot(t, bot >= 0, bot >= 0 ? bot : firing, bot >= 0 ? bots[bot] : null, b.getBulletConfig(), b.damage, b.position(), b.getDeltaMovement()));
            // only its way is wanted
            e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            try {
                if (target == null) {
                    // (by the clock: the chunks load beside the ticks, which the sprint hurries)
                    if (!level.isPositionEntityTicking(BlockPos.containing(AT)) || !level.isPositionEntityTicking(new BlockPos(0, Y, 4))) {
                        if (++loading[0] > 1000) throw new IllegalStateException("the stage does not tick");
                        Thread.sleep(10);
                        return;
                    }
                    stage();
                }
                tick(file);
            } catch (Throwable x) {
                ok = false;
                LINES.add("FAIL\tcrashed: " + x);
                for (StackTraceElement s : x.getStackTrace()) LINES.add("    at " + s);
                finish(file);
            }
        });
    }

    private static void finish(String file) {
        LINES.add(ok ? "ALL OK" : "SOME FAILED");
        try {
            Files.createDirectories(Path.of(file).getParent());
            Files.write(Path.of(file), LINES, StandardCharsets.UTF_8);
        } catch (Exception e) {
            ok = false;
        }
        LINES.forEach(System.out::println);
        Runtime.getRuntime().halt(ok ? 0 : 1);
    }

    // ---------------------------------------------------------------- the stage

    private static Vec3 place(double far, double way) {
        double a = Math.toRadians(way);
        return AT.add(far * Math.sin(a), 0, -far * Math.cos(a));
    }

    private static void stage() throws Exception {
        target = player("guardTarget");
        other = player("guardOther");
        put(target, AT);
        put(other, AT.add(-30, 0, 5));
        var block = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("hbm", "turret_sentry"));
        for (int i = 0; i < 3; i++) {
            turrets[i] = new BlockEntityTurretSentry(BlockPos.containing(place(TURRETS[i], TURRET_WAYS[i])), block.defaultBlockState());
            turrets[i].setLevel(level);
        }
        var gun = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("hbm", "gun_carbine"));
        for (int i = 0; i < 3; i++) {
            Vec3 at = place(BOTS[i], BOT_WAYS[i]);
            var made = AiSpawn.spawn(level, at, AiSpawn.Kind.DUMMY, 1, gun);
            if (made.isEmpty()) throw new IllegalStateException("no bot");
            bots[i] = made.getFirst();
            bots[i].setPos(at.x, at.y, at.z);
            var bot = AiBots.get(bots[i]);
            bot.brain = null;
            bot.gunner.ammo.setInfinite();
        }
        target.addTag(AiBots.TARGET_TAG);
        AiBots.refreshTargets(level);
        for (Motion m : Motion.values()) {
            SHOTS.put(m, new ArrayList<>());
            for (Poses p : Poses.values()) if (!p.lies || m.ordinal() <= Motion.LIE.ordinal()) for (boolean guard : new boolean[] {false, true}) CASES.add(new Case(m, p, guard));
        }
    }

    // a player whom others may hurt, in the world, who does not die of it
    private static FakePlayer player(String name) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name)) {
            @Override
            public boolean canHarmPlayer(net.minecraft.world.entity.player.Player by) {
                return true;
            }
        };
        p.setGameMode(GameType.SURVIVAL);
        level.addNewPlayer(p);
        p.connection.markClientLoaded();
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        return p;
    }

    private static void stand(Motion m) {
        Pose pose = m == Motion.LIE ? Pose.SWIMMING : m == Motion.CROUCH ? Pose.CROUCHING : Pose.STANDING;
        if (target.getPose() != pose) {
            target.setPose(pose);
            target.refreshDimensions();
        }
        put(target, m.at(t));
        if (t == 0) {
            turn = new BodyTurn(BodyTurn.Rules.NOW);
            PlayerBodies.forget();
        }
        // (turned once its body has its way: the head alone turns then)
        if (m == Motion.LOOK && t > 4) {
            target.setYRot(ASIDE);
            target.setYHeadRot(ASIDE);
            target.setXRot(DOWN);
        }
        turn.tick(target.getX(), target.getZ(), target.getYRot(), Float.NaN, false);
        // a fake player does not tick: how far it has lain down is counted there
        try {
            LIE_DOWN.invoke(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static java.lang.reflect.Method lieDown() {
        try {
            var m = LivingEntity.class.getDeclaredMethod("updateSwimAmount");
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void put(LivingEntity e, Vec3 at) {
        e.snapTo(at.x, at.y, at.z, 0, 0);
        e.setYHeadRot(0);
        e.setYBodyRot(0);
        e.setDeltaMovement(Vec3.ZERO);
        e.setOnGround(true);
        e.setHealth(e.getMaxHealth());
    }

    // ---------------------------------------------------------------- the ticks

    // first each motion's shots are fired, then each case flies them again
    private static void tick(String file) {
        int records = Motion.values().length;
        if (step == records + CASES.size()) {
            judge();
            finish(file);
            return;
        }
        if (step < records) record(Motion.values()[step]);
        else fly(CASES.get(step - records));
        if (++t < TICKS + AFTER) return;
        recording = null;
        FLYING.clear();
        THEIRS.clear();
        level.getEntitiesOfClass(EntityBulletBaseMK4.class, new AABB(BlockPos.containing(AT)).inflate(200)).forEach(Entity::discard);
        if (step >= records) COUNTS.get(CASES.get(step - records)).refused = new TreeMap<>(PoseCheck.WHY);
        t = next = 0;
        step++;
    }

    private static void record(Motion m) {
        recording = m;
        stand(m);
        for (int i = 0; i < 3; i++) {
            bots[i].setHealth(bots[i].getMaxHealth());
            var bot = AiBots.get(bots[i]);
            // the hand's error and the gun's spread the same in every run
            if (t == 0) {
                bots[i].getRandom().setSeed(1000L * m.ordinal() + i);
                bot.gunner.loadFree();
            }
            var stack = bots[i].getMainHandItem();
            if (stack.getItem() instanceof ItemGunBaseNT gun && !ItemGunBaseNT.getIsAiming(stack)) gun.handleKeybind(bots[i], null, stack, EnumKeybind.GUN_TERTIARY, true);
            bot.gunner.track(target.getId(), target.position().add(0, target.getBbHeight() * 0.6, 0), level.getGameTime());
            bot.gunner.fire(t < TICKS);
            firing = i;
            turrets[i].isOn = t < TICKS;
            turrets[i].setPower(turrets[i].getMaxPower());
            turrets[i].setItem(1, XFactory9mm.p9_sp.ammoStack().copyWithCount(64));
            // handed its target: NTM's search passes a fake player over
            turrets[i].target = target;
            turrets[i].tickServer();
        }
    }

    private static void fly(Case c) {
        if (t == 0) {
            var d = GuardSettings.DEFAULTS;
            GuardSettings.fix(new GuardSettings(c.guard ? GuardSettings.Mode.ON : GuardSettings.Mode.OFF, d.pathMargin(), d.targetMargin(), d.headMargin(), d.maxRewindMs()));
            ModelHits.clear(level);
            PoseCheck.WHY.clear();
            COUNTS.put(c, new Count());
        }
        stand(c.motion);
        for (Mob bot : bots) {
            bot.setHealth(bot.getMaxHealth());
            AiBots.get(bot).gunner.fire(false);
        }
        if (t % ModelHits.INTERVAL == 0) poses(c);
        var shots = SHOTS.get(c.motion);
        var count = COUNTS.get(c);
        for (; next < shots.size() && shots.get(next).t == t; next++) {
            Shot s = shots.get(next);
            var b = new EntityBulletBaseMK4(level, s.config, s.damage, 0F, 0F, 0F);
            if (s.owner != null) b.setThrower(s.owner);
            b.setPos(s.at);
            b.setDeltaMovement(s.way);
            b.getRandom().setSeed(next);
            level.addFreshEntity(b);
            count.shots[(s.bot ? 3 : 0) + s.place]++;
            FLYING.add(b);
            THEIRS.add(s);
        }
        if (t == TICKS + AFTER - 1) for (int i = 0; i < FLYING.size(); i++) {
            Shot s = THEIRS.get(i);
            if (((ClientHits.Holder) FLYING.get(i)).gunfeel$hits().used.contains(target.getId())) count.hits[(s.bot ? 3 : 0) + s.place]++;
        }
    }

    // as the network hands them over
    private static void poses(Case c) {
        double swing = c.motion == Motion.RUN ? 0.7 * Math.sin(t * 0.6) : 0;
        List<ModelBox> own = switch (c.poses) {
            case NONE, OTHER -> null;
            case OWN -> drawn(c.motion, swing);
            case SMALL, SMALL_OTHER -> body(swing, 0.05, 0);
            case ASIDE -> body(swing, 1, 3);
        };
        if (c.poses == Poses.OTHER || c.poses == Poses.SMALL_OTHER) send(other, drawn(c.motion, swing));
        if (c.motion == Motion.LIE && own != null && c.poses.lies) own = lying(own);
        // the liar's last: the latest is the one kept
        if (own != null) send(target, own);
    }

    // what an honest client draws
    private static List<ModelBox> drawn(Motion m, double swing) {
        return switch (m) {
            case STAND -> body(0, 1, 0);
            case RUN -> turned(body(swing, 1, 0), turn.yaw());
            case LIE -> kept("LIES", PlayerBody.Stance.LIE);
            case CROUCH -> kept("CROUCHES", PlayerBody.Stance.CROUCH);
            case LOOK -> PlayerBody.boxes(look(PlayerBody.Stance.STAND, ASIDE, DOWN));
        };
    }

    // the pose a client drew on BodyStand
    private static List<ModelBox> kept(String what, PlayerBody.Stance stance) {
        return KEPT.computeIfAbsent(what, k -> {
            String file = System.getProperty("ntmgunfeel.guardDrawn");
            if (file == null) return PlayerBody.boxes(look(stance, 0, 0));
            List<ModelBox> out = new ArrayList<>();
            try {
                for (String line : Files.readAllLines(Path.of(file))) {
                    String[] f = line.split("\t");
                    if (!f[0].equals(k)) continue;
                    double[] n = java.util.Arrays.stream(f, 2, 14).mapToDouble(Double::parseDouble).toArray();
                    out.add(new ModelBox(f[1], n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8], n[9], n[10], n[11]));
                }
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            if (out.size() < 6) throw new IllegalStateException(file + " has no " + k);
            LINES.add("# drawn by a client: " + k + ", parts " + out.size());
            return out;
        });
    }

    private static PlayerBody.Look look(PlayerBody.Stance stance, float aside, float down) {
        return new PlayerBody.Look(stance, 0, aside, down, 0, 0, stance == PlayerBody.Stance.LIE ? 1 : 0, false, 0, 0, 0, 0, false, PlayerBody.Arm.EMPTY, PlayerBody.Arm.EMPTY, 1);
    }

    private static List<ModelBox> turned(List<ModelBox> boxes, float yaw) {
        double c = Math.cos(Math.toRadians(yaw)), s = Math.sin(Math.toRadians(yaw));
        return boxes.stream().map(b -> new ModelBox(b.part(), b.x() * c - b.z() * s, b.y(), b.x() * s + b.z() * c, b.ux() * c - b.uz() * s, b.uy(), b.ux() * s + b.uz() * c,
                b.vx() * c - b.vz() * s, b.vy(), b.vx() * s + b.vz() * c, b.wx() * c - b.wz() * s, b.wy(), b.wx() * s + b.wz() * c)).toList();
    }

    private static void send(FakePlayer from, List<ModelBox> boxes) {
        ModelHits.receive(from, new ModelPosePayload(target.getId(), target.getUUID(), target.getX(), target.getY(), target.getZ(), turn.yaw(), boxes));
    }

    /** a player's body as it is kept (HeadProfiles), its limbs swung by {@code swing} radians, of this size, {@code up} blocks up */
    private static List<ModelBox> body(double swing, double scale, double up) {
        List<ModelBox> out = new ArrayList<>();
        for (var p : HeadProfiles.get("minecraft:player").parts()) {
            boolean limb = p.name().contains("_arm") || p.name().contains("_leg");
            boolean first = p.name().contains("right_arm") || p.name().contains("left_leg");
            double a = !limb ? 0 : first ? swing : -swing, c = Math.cos(a), s = Math.sin(a);
            double w = p.size()[0] * scale, h = p.size()[1] * scale, d = p.size()[2] * scale;
            double x = p.center().x() * scale, y = p.center().y() * scale + h / 2 + up, z = p.center().z() * scale;
            // edges w along x, h down and d aside, turned in the plane y z about the top's middle
            double vy = -h * c, vz = h * s, ty = d * s, tz = d * c;
            out.add(new ModelBox(p.name(), x - w / 2, y - ty / 2, z - tz / 2, w, 0, 0, 0, vy, vz, 0, ty, tz));
        }
        return out;
    }

    // as the game draws a crawling player: the body turned face down about its feet, a block back and 0.3 up
    private static List<ModelBox> lying(List<ModelBox> boxes) {
        return boxes.stream().map(b -> new ModelBox(b.part(), b.x(), 0.3 - b.z(), b.y() - 1, b.ux(), -b.uz(), b.uy(), b.vx(), -b.vz(), b.vy(), b.wx(), -b.wz(), b.wy())).toList();
    }

    // ---------------------------------------------------------------- the result

    private static void judge() {
        LINES.add("# who fires, at whom\tthe player's poses come from\tguard\thits/shots\tshare\tagainst an honest drawing with no guard\tposes found false");
        for (Case c : CASES) for (boolean bot : new boolean[] {false, true}) {
            Count n = COUNTS.get(c), honest = COUNTS.get(new Case(c.motion, c.poses.honest(), false));
            double share = n.share(bot), whole = honest.share(bot), off = whole == 0 ? Double.NaN : share / whole - 1;
            boolean good;
            // a stand on which the honest one is not hit, or the lie helps nobody without the guard, tells nothing
            // and no honest pose of another is refused
            if (c.guard) good = Math.abs(off) <= CLOSE && (c.poses != Poses.OTHER || n.refused.isEmpty());
            // (nobody's, no guard: the plain box, only for the eye)
            else good = c.poses.lies ? share <= whole / 2 : java.util.Arrays.stream(n.shots, bot ? 3 : 0, bot ? 6 : 3).sum() >= 200
                    // one lying is a small mark: enough of the hits themselves
                    && (c.motion == Motion.LIE ? java.util.Arrays.stream(n.hits, bot ? 3 : 0, bot ? 6 : 3).sum() >= 100 : share >= 0.2);
            ok &= good;
            LINES.add(String.format(Locale.ROOT, "%s\t%s, it %s\t%s\t%s\t%s\t%.4f\t%+.1f %%\t%s", good ? "OK" : "FAIL", bot ? "bots" : "turrets", c.motion.what, c.poses.what,
                    c.guard ? "on" : "off", n.text(bot).trim(), share, 100 * off, n.refused));
        }
    }
}
